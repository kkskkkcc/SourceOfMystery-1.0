package com.sourceofmystery.client;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.joml.Vector3f;

/** Standalone rig regression. Compare 60 and 180 Hz at shared sample times. Run from the project root. */
public final class SoulRigCheck {
    private static final String[] MOVES={"cleave","slash_fast","thrust_fast","kick","taunt","ultimate","pant"};
    private static final int[] START={20,54,86,103,127,159,285};

    private static float[][] sample(DragonSoulMotion motion,int steps) {
        DragonSoulMotion.Player player=motion.new Player();
        DragonSoulPose rig=new DragonSoulPose();
        Vector3f point=new Vector3f();
        float[][] rows=new float[345*3][9];
        int action=-1;
        for(int frame=0;frame<345*steps;frame++){
            float t=frame/(float)steps;
            if(action+1<START.length && t>=START[action+1])action++;
            player.update(t,"stance",action<0?null:MOVES[action],action+1,action<0?0:START[action]);
            player.apply(rig);
            rig.solve(t);
            if(!rig.grip.isFinite() || !rig.axis.isFinite())throw new AssertionError(t);
            if(frame%(steps/3)!=0)continue;
            float[] row=rows[frame/(steps/3)];
            rig.joints.get("RightMantle3").transformPosition(34,3,19,point); row[0]=point.x;row[1]=point.y;row[2]=point.z;
            rig.joints.get("DragonTailEnd").transformPosition(-4,2,37,point); row[3]=point.x;row[4]=point.y;row[5]=point.z;
            row[6]=rig.grip.x;row[7]=rig.grip.y;row[8]=rig.grip.z;
            for(var joint:rig.joints.values())
                if(!joint.isFinite() || Math.abs(joint.determinant3x3()-1)>.001f)
                    throw new AssertionError("Non-rigid bone at "+t);
            float[] first=rig.motion.clone();
            player.apply(rig);
            if(!Arrays.equals(first,rig.motion))throw new AssertionError("Duplicate integration");
        }
        return rows;
    }

    // Use the actual skinned pivots and root offset. The left heel should
    // reach its furthest forward position as the server applies knockback.
    private static void checkKick(DragonSoulMotion motion) {
        var player=motion.new Player();
        var rig=new DragonSoulPose();
        var heel=new Vector3f();
        var knee=new Vector3f();
        var contact=new Vector3f();
        var shoulder=new Vector3f();
        var hip=new Vector3f();
        float fastest=0;
        float reach=0,peakTick=0,previous=0,turn=0;
        var toe=new Vector3f();
        var back=new Vector3f();
        var plantedToe=new Vector3f();
        var plantedBack=new Vector3f();
        float slip=0;
        for(int frame=-12;frame<=24*12;frame++){
            float t=frame/12f;
            player.update(24+t,"stance",t<0?null:"kick",1,24);
            player.apply(rig);
            rig.solve(24+t);
            rig.joints.get("LeftFoot").transformPosition(-1.5f,1,1.3f,heel);
            rig.joints.get("LeftLowerLeg").transformPosition(-1.63f,12.44f,-.12f,knee);
            // A side kick folds across the torso, not straight down.
            if((t==10 || t==20) && knee.x-heel.x<6)
                throw new AssertionError("Side kick missing chamber or recoil at "+t);
            heel.add(-player.pose[0],player.pose[1],player.pose[2]);
            if(t>=10 && t<=18){
                var right=rig.joints.get("RightFoot");
                right.transformPosition(.319f,.0277f,-1.627f,toe).add(-player.pose[0],player.pose[1],player.pose[2]);
                right.transformPosition(1.51f,.0277f,2.1f,back).add(-player.pose[0],player.pose[1],player.pose[2]);
                if(t==10){plantedToe.set(toe);plantedBack.set(back);}
                slip=Math.max(slip,Math.max(toe.distance(plantedToe),back.distance(plantedBack)));
                if(slip>.001f || Math.abs(toe.y)>.001f || Math.abs(back.y)>.001f)
                    throw new AssertionError("Support foot slipped at "+t+" "+toe+" "+back);
            }
            if(-heel.z>reach){reach=-heel.z;peakTick=t;}
            if(t==12 && (Math.abs(heel.x)>1.5f || heel.y<20 || heel.y>26 || -heel.z<54 || -heel.z>60.8f))
                throw new AssertionError("Heel off target "+heel);
            var pelvis=rig.joints.get("DownBody");
            float yaw=(float)Math.toDegrees(Math.atan2(pelvis.m20(),pelvis.m22()));
            // The turn should still be braking just before the kick. Reject
            // a static sideways wait followed by a separate leg animation.
            if(t==9 && !(yaw<-102 && yaw>-135))
                throw new AssertionError("Turn finished too early "+yaw);
            if(t==10 && (Math.abs(yaw+90)>7 || -heel.z>46))
                throw new AssertionError("Pelvis must lead the heel");
            if(t==11 && (-heel.z<48 || -heel.z>53))
                throw new AssertionError("No drive out of the turn");
            if(t==12)contact.set(heel);
            rig.joints.get("UpperBody").transformPosition(0,31,.64f,shoulder);
            rig.joints.get("LeftLeg").transformPosition(-1.68f,21.85f,-.24f,hip);
            if(t==10 && shoulder.y-hip.y<3)
                throw new AssertionError("Bank finished before extension");
            if(t>=12 && t<=16){
                // The kick is horizontal through the whole hold. The torso
                // and leg extend in opposite directions from the hip socket.
                if(Math.abs(yaw+90)>3 || rig.joints.get("Head").m22()<.5f)
                    throw new AssertionError("Hip or gaze off axis at "+t);
                if(Math.abs(shoulder.y-hip.y)>.3f || Math.abs(knee.y-hip.y)>.3f
                        || Math.abs(hip.y+player.pose[1]-heel.y)>.3f
                        || Math.abs(shoulder.x-hip.x)>.65f || shoulder.z-hip.z<9f
                        || hip.z-knee.z<9f)
                    throw new AssertionError("Shoulder, hip, knee and heel out of line at "+t);
                if(heel.distance(contact)>.15f)
                    throw new AssertionError("Heel drift during extension at "+t+" "+heel);
                if(Math.abs(knee.y+player.pose[1]-heel.y)>.6f ||
                        Math.abs(knee.x-player.pose[0]-heel.x)>1.2f)
                    throw new AssertionError("Leg not extended at "+t);
            }
            if(t==17 && (heel.z-contact.z<.1f || heel.z-contact.z>1.5f))
                throw new AssertionError("Abrupt heel return");
            if(frame>0){
                float step=(float)Math.IEEEremainder(yaw-previous,360);
                if(t<10)fastest=Math.max(fastest,12*step);
                turn+=step;
            }
            previous=yaw;
        }
        if(Math.abs(peakTick-12)>.25f || Math.abs(turn-360)>10)
            throw new AssertionError("Kick timing or rotation: "+peakTick+" / "+turn);
        if(fastest<70 || fastest>110)throw new AssertionError("Spin speed "+fastest);
        System.out.printf("Right sole peak drift %.8f blocks%n",slip/16);
        System.out.printf("Kick peak tick %.2f, yaw %.1f, peak %.1f deg/tick, reach %.3f blocks%n",
                peakTick,turn,fastest,reach/16);
    }

    // Measure the visible lance head after wrist limits, grip travel and
    // body rotation. Local keyframe angles alone miss most tracking errors.
    private static void checkLance(DragonSoulMotion motion,String action,int hit){
        var player=motion.new Player();
        var rig=new DragonSoulPose();
        var tip=new Vector3f();
        float lastYaw=180,peak=0;
        for(int i=-12;i<=(hit+5)*12;i++){
            float t=i/12f,dt=t-hit;
            player.update(24+t,"stance",t<0?null:action,1,24);
            player.apply(rig);
            rig.solve(24+t);
            tip.set(rig.grip).fma(rig.gripOffset-36.25f,rig.axis)
                    .add(-player.pose[0],player.pose[1],player.pose[2]);
            if(!tip.isFinite())throw new AssertionError(action+" invalid tip");
            if(action.startsWith("slash") && dt>=-3 && dt<=3){
                float yaw=(float)Math.toDegrees(Math.atan2(tip.x,-tip.z));
                if(yaw>=lastYaw || Math.abs(yaw+30*dt)>12 || Math.hypot(tip.x,tip.z)<39)
                    throw new AssertionError(action+" sweep misses sector at "+t+" yaw "+yaw);
                lastYaw=yaw;
            }else if(action.startsWith("thrust")){
                if(dt>=-1 && dt<=3 && (Math.abs(tip.x)>3.6f || Math.abs(tip.y-22.5f)>2.5f))
                    throw new AssertionError(action+" off centre line "+t+" "+tip);
                if(dt==0 && -tip.z<49 || dt==5 && peak+tip.z<6)
                    throw new AssertionError(action+" missing extension or withdrawal "+t);
                peak=Math.max(peak,-tip.z);
            }else if(action.startsWith("cleave")){
                if(dt==-2 && tip.y<45 || dt==0 && (tip.y>6 || -tip.z<38)
                        || dt>=0 && tip.y<0 || dt==5 && tip.y<10)
                    throw new AssertionError(action+" drop or recovery "+t+" "+tip);
            }
        }
    }

    public static void main(String[] args)throws Exception{
        try(var input=new DataInputStream(new BufferedInputStream(Files.newInputStream(Path.of("src/main/resources/assets/sourceofmystery/animations/entity/coralie.animation.bin"))))){
            var motion=new DragonSoulMotion(input);
            checkKick(motion);
            checkLance(motion,"thrust",7);
            checkLance(motion,"thrust_fast",5);
            checkLance(motion,"slash",24);
            checkLance(motion,"slash_fast",15);
            checkLance(motion,"cleave",17);
            checkLance(motion,"cleave_fast",5);
            System.out.println("PASS normal and chained spear trajectories");
            var low=sample(motion,3);
            var high=sample(motion,9);
            String[] labels={"mantle","tail","grip"};
            for(int j=0;j<9;j+=3){
                double peak=0,total=0;
                for(int i=0;i<low.length;i++){
                    double d=0;
                    for(int k=j;k<j+3;k++)d+=Math.pow(low[i][k]-high[i][k],2);
                    peak=Math.max(peak,Math.sqrt(d));total+=d;
                }
                String label=labels[j/3];
                System.out.printf("%s peak %.4f rms %.4f%n",label,peak,Math.sqrt(total/low.length));
                // The free tips can lag by a fraction of a model unit. The hand must stay locked.
                if(!(peak <= (j==6 ? .001 : .12)))throw new AssertionError("Frame-rate drift in "+label);
            }
        }
    }
}
