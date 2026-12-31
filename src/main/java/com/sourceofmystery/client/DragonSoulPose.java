package com.sourceofmystery.client;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.util.HashMap;
import java.util.Map;

/** Retarget animation channels in model space. All pivots in this file are in sixteenths. */
final class DragonSoulPose {
    private static final float D=(float)Math.PI/180;
    private final Map<String,Vector3f> tracks=new HashMap<>();
    final Map<String,Matrix4f> joints=new HashMap<>();
    private final Matrix4f identity=new Matrix4f();
    float slide,gripOffset;
    final Matrix4f spear=new Matrix4f();
    final Vector3f grip=new Vector3f(),axis=new Vector3f();
    private final Vector3f point=new Vector3f();

    private final org.joml.Quaternionf swing=new org.joml.Quaternionf(),full=new org.joml.Quaternionf();
    private final Vector3f humerus=new Vector3f(),direction=new Vector3f();
    private final Vector3f zero=new Vector3f();
    private final Vector3f palmAxis=new Vector3f(),upVector=new Vector3f();
    private final org.joml.Quaternionf correction=new org.joml.Quaternionf();
    private static final float GRIP_X=11.435f,GRIP_Y=23.54f,GRIP_Z=.925f;
    void channel(String name,float x,float y,float z){
        tracks.computeIfAbsent(name,key->new Vector3f()).set(x/D,y/D,z/D);
    }
    private Vector3f angle(String name){return tracks.getOrDefault(name,zero);}
    private static float clamp(float x,float lo,float hi){return Math.max(lo,Math.min(hi,x));}
    private static float smooth(float v){float u=clamp(v,0,1);return u*u*(3-2*u);}
    private Matrix4f bind(String key,Matrix4f parent,float x,float y,float z,float rx,float ry,float rz){
        return joints.computeIfAbsent(key,k->new Matrix4f()).set(parent).translate(x,y,z)
                .rotateZYX(rz*D,ry*D,rx*D).translate(-x,-y,-z);
    }
    // Finger pivots in the bind space of the skinned hands, thumb to little finger.
    private static final float[][] KNUCKLES={
            {-10.94988f,24.50904f,0.49570f},
            {-11.08734f,23.97723f,-0.05470f},
            {-11.41934f,23.56735f,-0.27633f},
            {-11.98008f,23.82320f,0.42284f},
            {-12.48879f,23.39826f,0.47973f},
            {-12.85906f,23.09859f,0.52148f},
            {-12.03046f,23.87498f,0.83833f},
            {-12.58049f,23.41134f,0.85400f},
            {-13.00497f,23.06360f,0.86584f},
            {-11.93377f,23.86224f,1.26050f},
            {-12.49634f,23.45213f,1.26387f},
            {-12.97804f,23.12410f,1.24942f},
            {-11.71202f,23.85791f,1.56197f},
            {-12.12568f,23.53225f,1.58772f},
            {-12.45020f,23.29156f,1.58259f},
            {10.94987f,24.50907f,0.49570f},
            {11.08732f,23.97725f,-0.05470f},
            {11.41933f,23.56738f,-0.27633f},
            {11.98007f,23.82324f,0.42284f},
            {12.48878f,23.39828f,0.47973f},
            {12.85905f,23.09861f,0.52148f},
            {12.03044f,23.87501f,0.83833f},
            {12.58048f,23.41136f,0.85399f},
            {13.00497f,23.06365f,0.86583f},
            {11.93376f,23.86228f,1.26050f},
            {12.49633f,23.45217f,1.26386f},
            {12.97803f,23.12412f,1.24941f},
            {11.71201f,23.85794f,1.56197f},
            {12.12567f,23.53227f,1.58771f},
            {12.45020f,23.29159f,1.58259f}};
    private static final String[] DIGITS=new String[30];
    static {for(int i=0;i<30;i++)DIGITS[i]="Digit"+(77+i);}
    private static final float[] CURL={58,76,43};
    private final org.joml.Quaternionf sealRotation=new org.joml.Quaternionf();
    // Local rotations from a two-link solve in chest space (model units).
    // The left wrist stays in front of the sternum, with the palm turned inward.
    // The right elbow leads the grip back instead of twisting the wrist to reach it.
    // Wrist targets L (-1.35,28.1,-5.4), R (6.95,22.65,4.60).
    // The bind lengths remain fixed while each parent-relative joint blends.
    private static final org.joml.Quaternionf SIGN_ARM=new org.joml.Quaternionf(0.1872259f,-0.2261638f,0.2369478f,0.9260951f).normalize();
    private static final org.joml.Quaternionf SIGN_ELBOW=new org.joml.Quaternionf(0.2218324f,-0.7312141f,-0.0131881f,0.6449359f).normalize();
    private static final org.joml.Quaternionf SIGN_WRIST=new org.joml.Quaternionf(0.1254798f,-0.1462121f,-0.3503063f,0.9166037f).normalize();
    private static final org.joml.Quaternionf CARRY_ARM=new org.joml.Quaternionf(-0.0809368f,-0.1295723f,-0.2498793f,0.9561488f);
    private static final org.joml.Quaternionf CARRY_ELBOW=new org.joml.Quaternionf(-0.0735693f,-0.0680797f,0.0834898f,0.9914546f);
    private void fingers(boolean right,Matrix4f palm,float curl,float sign){
        int start=right?15:0;
        float s=right?1:-1;
        for(int i=0;i<15;i+=3){
            Matrix4f parent=palm;
            for(int j=0;j<3;j++){
                int k=start+i+j;
                float[] p=KNUCKLES[k];
                // The left forearm auxiliary channel articulates the index for a beckon.
                float flex=!right && i==3 ? clamp(curl+angle("LeftForeArm").y/90,0,1) : curl;
                // Index and middle extended together. Curl the last two fingers
                // and oppose the thumb across them instead of closing a fist.
                flex+=((i<9?0:.93f)-flex)*sign;
                float bend=flex*CURL[j]*(.91f+i*.008f);
                parent=bind(DIGITS[k],parent,p[0],p[1],p[2],i==0?-curl*14*(1-sign)-sign*(j==0?48:18):0,
                        i==0?-s*curl*19*(1-sign)-s*sign*30:0,-s*(i==0?curl*12*(1-sign)+sign*(j==0?32:45):bend));
            }
        }
    }
    // On the way out of the back carry, clear the hip before turning the point forward.
    private static float drawArc(float u){
        return 16*u*u*(1-u)*(1-u);
    }
    // The back carry blends into the ordinary forward polearm rig.
    // Keep the midpoint grip through either direction of the idle transition.
    private float seal,forwardGuard;
    private void limb(boolean right,Matrix4f chest,Matrix4f hips){
        int s=right?1:-1;
        String arm=right?"RightArm":"LeftArm",fore=right?"RightForeArm":"LeftForeArm";
        String upper=right?"RightLeg":"LeftLeg",lower=right?"RightLowerLeg":"LeftLowerLeg";
        var a=angle(arm);
        float lift=clamp(a.x,-39,109);
        // Lift in the scapular plane. Above shoulder level, roll alone would drive the hand into the face.
        float up=smooth((lift-38)/67);
        // The left arm holds a two-finger sign while the right carries the lance.
        // The two weights release independently when a combat action starts.
        float sign=right?0:smooth(seal);
        float carry=right?seal:0;
        float clearance=33*drawArc(carry)+16*smooth(carry*11)*smooth((24-80*carry)/15);
        float spread=clamp(a.z*s+clearance,14,60);
        float yaw=-s*clamp(10+up*16+a.y*s,-26,40);
        float roll=s*spread*(1-up*.94f);
        // PMX bind pose is abducted 52.9 degrees. Resolve flexion in the arm's
        // local plane before mapping the original surface to the posed chain.
        float rest=-s*48.5f;
        var shoulder=joints.computeIfAbsent(arm,k->new Matrix4f()).set(chest)
                .translate(s*(2.72f-.11f*up),31.0f+.21f*up,.64f+.06f*up)
                .rotateZYX(roll*D,yaw*D,lift*D).rotateZ(rest*D)
                .translate(-s*2.411f,-30.978f,-.712f);
        // Save the distal humeral frame before reducing twist near the shoulder.
        var twistBone=joints.computeIfAbsent(right?"RightTwist":"LeftTwist",k->new Matrix4f()).set(shoulder);
        float bend=clamp(angle(fore).x,3,100);
        var forearm=joints.computeIfAbsent(fore,k->new Matrix4f()).set(shoulder)
                .translate(s*6.732f,27.710f,1.007f)
                .rotateZ(-rest*D).rotateX(bend*D).rotateZ(rest*D)
                .translate(-s*6.732f,-27.710f,-1.007f);
        // Keep the elbow and palm in the action plane, but remove most axial
        // roll at the socket. The distal transition returns it along the humerus.
        humerus.set(s*4.321f,-3.268f,.295f).normalize();
        full.rotationZYX(roll*D,yaw*D,lift*D).rotateZ(rest*D);
        full.transform(humerus,direction);
        swing.rotationTo(humerus,direction).slerp(full,.16f);
        float weight=smooth(seal);
        if(weight>0)swing.slerp(right?CARRY_ARM:SIGN_ARM,weight);
        shoulder.set(chest).translate(s*(2.72f-.11f*up),31.0f+.21f*up,.64f+.06f*up)
                .rotate(swing).translate(-s*2.411f,-30.978f,-.712f);
        String palm=right?"RightHand":"LeftHand";
        var wrist=angle(palm);
        float wristWeight=right?1-forwardGuard:1;
        float flexion=clamp(wrist.x,-16,16)*wristWeight;
        float deviation=clamp(wrist.z,-16,16)*wristWeight;
        var hand=bind(palm,forearm,s*10.542f,24.814f,.851f,flexion,0,deviation);
        if(weight>0){
            // Express the normal elbow relative to the untwisted upper arm.
            swing.rotationTo(humerus,direction).slerp(full,.16f).conjugate().mul(full)
                    .rotateZ(-rest*D).rotateX(bend*D).rotateZ(rest*D).slerp(right?CARRY_ELBOW:SIGN_ELBOW,weight);
            forearm.set(shoulder).translate(s*6.732f,27.710f,1.007f).rotate(swing)
                    .translate(-s*6.732f,-27.710f,-1.007f);
            sealRotation.rotationZYX(deviation*D,0,flexion*D).slerp(SIGN_WRIST,sign);
            hand.set(forearm).translate(s*10.542f,24.814f,.851f).rotate(sealRotation)
                    .translate(-s*10.542f,-24.814f,-.851f);
        }
        support(right?"RightDeltoid":"LeftDeltoid",chest,shoulder,s*2.411f,30.978f,.712f,.67f,0);
        support(right?"RightTwist":"LeftTwist",twistBone,shoulder,s*6.732f,27.710f,1.007f,.35f+.65f*weight,0);
        support(right?"RightElbow":"LeftElbow",twistBone,forearm,s*6.732f,27.710f,1.007f,.5f,.12f*smooth(bend/93));
        float closure=clamp(wrist.y/90,0,1);
        if(right)alignSpear(hand,closure,carry);
        fingers(right,hand,closure,sign);
        var h=angle(upper);
        float abduction=17+(right?17:54)*sideKick;
        var thigh=bind(upper,hips,s*1.68f,21.85f,-.24f,clamp(h.x,-17,96),
                clamp(h.y,-12,12),s*clamp(h.z*s,-8,abduction));
        var shin=bind(lower,thigh,s*1.63f,12.44f,-.12f,clamp(angle(lower).x,-108,-1),0,0);
        String ankle=right?"RightFoot":"LeftFoot";
        var foot=bind(ankle,shin,s*1.51f,2.72f,.68f,clamp(angle(ankle).x,-28,16),0,clamp(angle(ankle).z,-8,8));
        float contact=right?plantWeight():0;
        if(contact>0)plant(hips,thigh,shin,foot,contact);
        support(right?"RightKnee":"LeftKnee",thigh,shin,s*1.63f,12.44f,-.12f,.5f,-.16f*smooth(-angle(lower).x/96)*(1-contact));
    }
    // The kick's RightLowerLeg.z curve is a contact weight, not axial twist.
    // Work in model sixteenths, removing the animated root from the fixed
    // support point before solving. Keep all scratch state on the render rig.
    static final float PLANT_X=.2f,PLANT_Z=-33.75f;
    float plantWeight(){return clamp(angle("RightLowerLeg").z,0,1);}
    final Vector3f rootOffset=new Vector3f(),hipPoint=new Vector3f(),kneePoint=new Vector3f();
    private final Vector3f legDir=new Vector3f(),pole=new Vector3f(),segment=new Vector3f();
    private final org.joml.Quaternionf soleRotation=new org.joml.Quaternionf().rotationY(-90*D);
    private static final float THIGH2=.05f*.05f+9.41f*9.41f+.12f*.12f;
    private static final float SHIN2=.12f*.12f+9.72f*9.72f+.8f*.8f;
    private static final float MAX_LEG=(float)(Math.sqrt(THIGH2)+Math.sqrt(SHIN2))-.001f;

    private void plant(Matrix4f hips,Matrix4f thigh,Matrix4f shin,Matrix4f foot,float weight){
        hips.transformPosition(1.68f,21.85f,-.24f,hipPoint);
        // Right boot's lowest vertices are at y=.0277 in bind space.
        legDir.set(PLANT_X,2.6923f,PLANT_Z).sub(rootOffset).sub(hipPoint);
        float distance=legDir.length();
        if(distance<.001f)return;
        legDir.div(distance);
        distance=clamp(distance,12,MAX_LEG);
        float along=(THIGH2-SHIN2+distance*distance)/(2*distance);
        float bend=(float)Math.sqrt(Math.max(0,THIGH2-along*along));
        // Pole follows the toes, perpendicular to the hip-to-ankle axis.
        pole.set(1,0,0).fma(-legDir.x,legDir);
        if(pole.lengthSquared()<1e-6f)return;
        pole.normalize();
        segment.set(legDir).mul(along).fma(bend,pole);
        // Bind offsets below are pre-rotated into the planted boot's frame.
        qb.rotationTo(-.12f,-9.41f,-.05f,segment.x,segment.y,segment.z).mul(soleRotation);
        pivot(thigh,hipPoint,1.68f,21.85f,-.24f,weight);
        thigh.transformPosition(1.63f,12.44f,-.12f,kneePoint);
        segment.set(legDir).mul(distance-along).fma(-bend,pole);
        qb.rotationTo(-.8f,-9.72f,-.12f,segment.x,segment.y,segment.z).mul(soleRotation);
        pivot(shin,kneePoint,1.63f,12.44f,-.12f,weight);
        shin.transformPosition(1.51f,2.72f,.68f,socket);
        qb.set(soleRotation);
        pivot(foot,socket,1.51f,2.72f,.68f,weight);
    }
    private void pivot(Matrix4f bone,Vector3f origin,float x,float y,float z,float weight){
        bone.getNormalizedRotation(qa).slerp(qb,weight);
        bone.translation(origin).rotate(qa).translate(-x,-y,-z);
    }

    private final org.joml.Quaternionf qa=new org.joml.Quaternionf(),qb=new org.joml.Quaternionf();
    private final Vector3f socket=new Vector3f();
    // Slerp about the actual joint centre. Linear matrix blending would
    // shrink the bent elbow and pull the knee guard into the shin.
    private void support(String name,Matrix4f proximal,Matrix4f distal,float x,float y,float z,float amount,float bulge){
        proximal.getNormalizedRotation(qa);
        distal.getNormalizedRotation(qb);
        distal.transformPosition(x,y,z,socket);
        qa.slerp(qb,amount);
        joints.computeIfAbsent(name,k->new Matrix4f()).translation(socket)
                .rotate(qa).translate(-x,-y,bulge-z);
    }

    float[] motion=new float[SoulInertia.SIZE];
    void follow(SoulInertia inertia,float time,float x,float y,float forward){
        rootOffset.set(x,y,-forward);
        var a=angle("AllBody");var u=angle("UpBody");var v=angle("UpperBody");
        float pelvis=angle("Facing").y+a.y;
        inertia.update(time,pelvis,pelvis+u.y+v.y,a.x+u.x+v.x,a.z+u.z+v.z,x,y,forward);
        motion=inertia.angles;
    }
    private static final String[][] PANELS={
            {"RightMantle0","RightMantle1","RightMantle2","RightMantle3"},
            {"LeftMantle0","LeftMantle1","LeftMantle2","LeftMantle3"}};
    private static final float[][] ANCHORS={{5,25,7},{8.7f,19.6f,8.4f},{14.5f,13.8f,9.6f},{21.5f,8.7f,13.7f}};
    private void mantle(Matrix4f collar,float tucked){
        for(int side=0;side<2;side++){
            int sign=side==0?1:-1;
            Matrix4f panel=collar;
            for(int i=0;i<4;i++){
                int j=side*12+i*3;
                float[] p=ANCHORS[i];
                // Sweep the leading panel behind the hip, away from the heel.
                float trail=(sign<0?sideKick:-sideKick*.91f)*(1-i*.22f);
                float free=(1-.83f*tucked)*(.66f+i*.15f);
                panel=bind(PANELS[side][i],panel,sign*p[0],p[1],p[2],
                        motion[j]*free,motion[j+1]*free+trail*19,motion[j+2]*free+trail*17);
            }
        }
    }

    private static float wave(float phase,float amplitude){return amplitude*(float)Math.sin(phase);}
    void solve(float time){solve(time,0,0,0);}
    // The pelvis takes over the roll as the striking thigh straightens.
    // Follow interpolated channels so interruptions unwind smoothly.
    private float sideKick, horizontal;
    void solve(float time,float gaze,float nod,float tiltHead){
        float carried=clamp(-angle("RightForeArm").z/80,0,1);
        seal=clamp(angle("LeftForeArm").z,0,carried);
        forwardGuard=smooth((carried-seal)*8);
        var a=angle("AllBody");var u=angle("UpBody");var v=angle("UpperBody");var h=angle("Head");
        sideKick=Math.max(smooth((-angle("LeftLeg").z-16)/23),smooth((-a.z-10)/20));
        // Fold the lower wing at its outer joint as the airborne body
        // banks. Keep the wing root clear of the hair and lift the tail.
        horizontal=smooth((-a.z-18)/52);
        float tilt=clamp(a.x,-19,31);
        identity.rotationY(angle("Facing").y*D);
        var hips=bind("DownBody",identity,0,21.85f,-.24f,tilt,clamp(a.y,-17,17),clamp(a.z,-9-78*sideKick,9));
        float twist=clamp(u.y+v.y,-51,51);
        var spine=bind("Waist",hips,0,23.7f,-.24f,clamp(u.x,-6,6),twist*.43f,clamp(u.z,-5,5));
        var chest=bind("UpperBody",spine,0,26.35f,-.32f,clamp(v.x,-8,8),twist*.57f,clamp(v.z,-7,7));
        bind("Head",chest,0,33.58f,.39f,clamp(h.x+nod,-20-16*sideKick,28),clamp(h.y+gaze,-35,35+10*sideKick),clamp(h.z+tiltHead,-10,10));
        // Settle the hair and mantle against the spine before closing the grip.
        float tucked=smooth(seal*(2.5f+6*forwardGuard));
        bind("LongHair",chest,0,35,2,-5+7*tucked+clamp(angle("LongHair").x*.22f,-6,5),h.y*(.16f-.16f*sideKick),h.z*.12f-7*sideKick);
        var collar=bind("Cape",chest,0,30,1.3f,-7f+(2-1.65f*tucked)*(float)Math.sin(time*.11f)+8.5f*tucked,-twist*.84f,-16*tucked);
        mantle(collar,tucked);
        for(int s=-1;s<=1;s+=2){
            String name=s>0?"fly":"fly2";var wing=angle(name);
            float stroke=clamp(wing.z*s,-11,23);
            var base=bind(name,chest,s*4.87f,30.88f,2.47f,clamp(wing.x,-6,7),s*clamp(wing.y*s,-18,-12)-(s>0?6:0)*horizontal,s*stroke);
            bind(s>0?"WingR":"WingL",base,s*13.5f,37.4f,5.2f,0,-s*4-(s>0?39:0)*horizontal,s*(stroke*.17f+2*(float)Math.sin(time*.14f-.7f)));
        }
        // Travelling bend in pelvis space. Keep phase across action changes,
        // with the heavy root leading and the tip trailing in two planes.
        float phase=time*.061f;
        float lift=time*.092f;
        float free=1-.85f*tucked;
        int j=SoulInertia.TAIL;
        var tail=bind("DragonTailDetail",hips,0,23.25f,1.38f,
                -tilt*.1f-8-39*horizontal+wave(lift,1.1f)+5*smooth(9*seal)*forwardGuard+motion[j]*free,
                clamp(angle("DragonTailDetail").y+wave(phase,2.6f)+motion[j+1]*free,-14,14),0);
        tail=bind("TailFlex1",tail,-.23f,19.2f,7.4f,motion[j+2]*free,motion[j+3]*free,0);
        tail=bind("DragonTailMid",tail,-.4f,15.4f,13.4f,
                wave(lift-.96f,2.1f)-14*horizontal+motion[j+4]*free,clamp(angle("DragonTailMid").y*.63f+wave(phase-.91f,5)+motion[j+5]*free,-18,18),0);
        tail=bind("TailFlex2",tail,-3.84f,10.65f,17.05f,motion[j+6]*free,motion[j+7]*free,0);
        tail=bind("DragonTailTip",tail,-7.28f,5.9f,20.7f,
                -3+wave(lift-1.9f,3.6f)+motion[j+8]*free,clamp(angle("DragonTailTip").y*.52f+wave(phase-1.84f,8)+motion[j+9]*free,-22,22),0);
        tail=bind("TailFlex3",tail,-5.45f,4.15f,26.55f,motion[j+10]*free,motion[j+11]*free,0);
        bind("DragonTailEnd",tail,-3.61f,2.4f,32.4f,
                -1+wave(lift-2.94f,5)+motion[j+12]*free,clamp(angle("DragonTailEnd").y*.43f+wave(phase-2.9f,12)+motion[j+13]*free,-26,26),0);
        limb(true,chest,hips);limb(false,chest,hips);
    }

    // Centre line of the tunnel between the folded phalanges. The little
    // finger sits slightly higher and closer to the wrist than the index.
    private static Vector3f gripAxis(Matrix4f hand, Vector3f v){
        return hand.transformDirection(-.149f,.112f,.98246f,v).normalize();
    }
    private void alignSpear(Matrix4f hand,float closure,float carry){
        var a=angle("longspear");
        float sweep=smooth((1-carry)*6)*smooth((carry-.18f)*2);
        // Roll the butt out past the mantle before lifting the blade into guard.
        float pitch=(a.x+9*drawArc(carry)+46*forwardGuard*smooth(12*carry)*smooth((.47f-carry)*4))*D;
        float arc=(a.y-66*forwardGuard*drawArc(smooth(1.7f*carry))-23*smooth(carry)-28*sweep-24*smooth(carry*9)*smooth((.38f-carry)*7))*D;
        float sn=(float)Math.sin(pitch),cs=(float)Math.cos(pitch);
        float sa=(float)Math.sin(arc),ca=(float)Math.cos(arc);
        axis.set(-sn*sa,cs,sn*ca);
        identity.transformDirection(axis);
        gripAxis(hand,palmAxis);
        float delta=(float)Math.acos(clamp(palmAxis.dot(axis),-1,1));
        // Respect wrist limits. The shaft follows the resulting fist exactly,
        // including during blends. Never redirect the spear through the fingers.
        if(delta>1.e-5f){
            // Ease into the wrist stop. A hard min() changes tip velocity
            // instantaneously whenever the requested aim crosses the limit.
            float limit=43*D,band=5*D;
            float excess=clamp(delta-limit+band,0,2*band);
            float turn=delta>limit+band?limit:delta-excess*excess/(4*band);
            float amount=turn/delta*smooth(closure*1.25f);
            swing.rotationTo(palmAxis,axis);
            correction.identity().slerp(swing,amount);
            hand.transformPosition(10.542f,24.814f,.851f,point);
            hand.translateLocal(-point.x,-point.y,-point.z).rotateLocal(correction).translateLocal(point);
        }
        gripAxis(hand,axis);
        hand.transformPosition(GRIP_X,GRIP_Y,GRIP_Z,grip);
        // Keep the legacy spear transform separate. The optional shaft extends
        // from -36.25 to +10.25 in bind space, so +13 centres it in the palm.
        gripOffset=clamp(angle("RightForeArm").y-13*(1-forwardGuard)*smooth(carry*16)*smooth((.35f-carry)*5),0,13);
        slide=13.75f;
        hand.transformDirection(.61f,.79f,0,upVector);
        spear.translation(grip).rotateTowards(axis,upVector).rotateZ(a.z*D)
                .translate(0,0,-slide).scale(.51f,.51f,.75f)
                .translate(-4.5f,-20.5f,0);
    }
    static void world(Matrix4f root, Matrix4f local,Matrix4f out){
        root.mul(local,out);
        out.m30((out.m30()-root.m30())*.0625f+root.m30());
        out.m31((out.m31()-root.m31())*.0625f+root.m31());
        out.m32((out.m32()-root.m32())*.0625f+root.m32());
    }
}