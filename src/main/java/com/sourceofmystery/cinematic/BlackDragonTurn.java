package com.sourceofmystery.cinematic;

import com.sourceofmystery.entity.LegendaryBlackDragon;
import com.sourceofmystery.entity.LegendaryBlackDragon.Move;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import java.util.Arrays;

/** One history per dragon, advanced by simulation ticks only. Prime's Y points
 * left, so positive Minecraft yaw is a negative local rotation about Z. */
public final class BlackDragonTurn {
    private static final float RAD=(float)(Math.PI/180);
    private final float[] velocity=new float[32];
    private int cursor;
    private float last;
    private boolean initialized;

    // Angular state lives on the entity. Frames and shadow passes only sample it.
    public static final int LINKS=17;
    private final float[] azimuth=new float[LINKS], elevation=new float[LINKS];
    private final float[] oldAz=new float[LINKS], oldEl=new float[LINKS];
    private final float[] spin=new float[LINKS], lift=new float[LINKS];
    private Vec3 previous;
    private boolean flying;
    private float climb,accel,oldAccel,vertical;
    public void record(float yaw,Vec3 pos,boolean airborne){
        float change=(yaw-last)%360;
        if(change>180)change-=360;
        if(change< -180)change+=360;
        record(yaw);
        if(!airborne || !flying || Math.abs(change)>52 || pos.distanceToSqr(previous)>144){
            if(airborne || flying){
                Arrays.fill(azimuth,0);Arrays.fill(elevation,0);
                Arrays.fill(oldAz,0);Arrays.fill(oldEl,0);
                Arrays.fill(spin,0);Arrays.fill(lift,0);
                climb=accel=oldAccel=vertical=0;
            }
            flying=airborne;previous=pos;return;
        }
        double speed=Math.hypot(pos.x-previous.x,pos.z-previous.z);
        float slope=(float)Math.atan2(pos.y-previous.y,Math.max(1.6,speed));
        float dy=(float)(pos.y-previous.y);
        oldAccel=accel;
        accel+=.27f*(limit((dy-vertical)*5,1)-accel);
        vertical=dy;
        previous=pos;
        float start=climb;
        climb+=.32f*(limit(slope,.40f)-climb);
        System.arraycopy(azimuth,0,oldAz,0,LINKS);
        System.arraycopy(elevation,0,oldEl,0,LINKS);
        // Damped angular springs. Integrate in the inertial frame, retaining the
        // change of heading as the base rotates underneath the trailing links.
        float response=.92f+.12f*(float)Math.min(3,speed);
        for(int step=1;step<=4;step++){
            float a=.81f*lumbarTurn(step*.25f,1);
            float h=start+(climb-start)*step*.25f;
            for(int i=0;i<LINKS;i++){
                float w=response*(1.35f-.019f*i);
                float x=azimuth[i]+change*RAD*.25f;
                float z=elevation[i];
                spin[i]+=.25f*w*(w*(a-x)-1.65f*spin[i]);
                lift[i]+=.25f*w*(w*(h-z)-1.74f*lift[i]);
                float y=x+.25f*spin[i],p=z+.25f*lift[i];
                // Bound local curvature even on a sudden reversal. A tip stop
                // releases angular momentum rather than winding up a full loop.
                float next=a+clamp(y-a,.185f);
                float up=h+clamp(p-h,.105f);
                if(Math.abs(y-a)>.185f && (y-next)*spin[i]>0)spin[i]=0;
                if(Math.abs(p-h)>.105f && (p-up)*lift[i]>0)lift[i]=0;
                a=azimuth[i]=next;
                h=elevation[i]=up;
            }
        }
    }
    private static float clamp(float x,float cap){return Math.max(-cap,Math.min(cap,x));}
    public float trailing(int i,float partial){
        float a=oldAz[i]+partial*(azimuth[i]-oldAz[i]);
        // Keep the end clear of the head on tight loops.
        float mag=Math.abs(a);
        return mag<1.7f?a:Math.copySign(1.7f+limit(mag-1.7f,.86f),a);
    }
    public float slope(int i,float partial){
        return oldEl[i]+partial*(elevation[i]-oldEl[i]);
    }
    // A broader response at the waist lets the chest roll out first.
    // Match the tail socket to the same history, even on a reversal.
    private float lumbarTurn(float partial,int lag){
        float sum=0;
        for(int i=0;i<11;i++)sum+=speed(lag+i,partial)*(6-Math.abs(5-i));
        return limit(sum/(36*6*RAD),1.07f);
    }
    public float airTurn(float partial,int lag){
        float sum=0;
        for(int i=0;i<5;i++)sum+=speed(lag+i,partial)*(i==2?3:i==0||i==4?1:2);
        return limit(sum/(9*6*RAD),1.07f);
    }

    public void record(float yaw){
        float delta=initialized?(yaw-last)%360:0;
        initialized=true;
        last=yaw;
        if(delta>180)delta-=360;
        if(delta< -180)delta+=360;
        if(Math.abs(delta)>52){ // Teleport, spawn correction or dimension change.
            Arrays.fill(velocity,0);
            delta=0;
        }
        cursor=(cursor+1)&31;
        velocity[cursor]=delta*RAD;
    }
    private float speed(int delay,float partial){
        float a=velocity[(cursor-delay-1)&31];
        return a+partial*(velocity[(cursor-delay)&31]-a);
    }
    private static float limit(float x,float cap){
        return cap*(float)Math.tanh(x/cap);
    }
    public float steer(float partial){return steer(partial,0);}
    float steer(float partial,int lag){
        // Smooth network yaw quantization without delaying the head by a gait cycle.
        return limit((.41f*speed(lag,partial)+.32f*speed(lag+1,partial)
                +.19f*speed(lag+2,partial)+.08f*speed(lag+3,partial))/(4*RAD),1.24f);
    }
    public float hips(float partial){
        float a=0;
        for(int j=0;j<8;j++)a+=speed(j,partial)*(8-j);
        return limit(a*.088f,.34f);
    }
    // Each link sees a later piece of the same turn. A smaller returning wave
    // lets the tip continue through a stop or a reversal without winding up.
    public float tail(int link,float partial){
        float delay=link*1.14f;
        int i=(int)delay;
        float f=delay-i;
        float a=speed(i,partial),b=speed(i+1,partial),c=speed(i+2,partial);
        float v=.5f*(a+b+f*(c-a));
        float echo=speed(i+6,partial);
        return limit((1.18f*v-.24f*echo)*(.60f+.027f*link),.107f);
    }

    /** Turn about a joint in posed space. A local Z rotation on the sloping
     * spine would also roll the muzzle and tip the shoulders into the floor. */
    public static void pivot(Matrix4f m,float x,float y,float z,float angle){
        if(angle==0)return;
        float px=m.m00()*x+m.m10()*y+m.m20()*z+m.m30();
        float py=m.m01()*x+m.m11()*y+m.m21()*z+m.m31();
        float c=(float)Math.cos(angle),s=(float)Math.sin(angle);
        m.rotateLocalZ(angle).translateLocal(px*(1-c)+py*s,py*(1-c)-px*s,0);
    }
    /** Relative joint angles, shared between the damage origin and the visible rig. */
    public static final class Air {
        private final float pitch,roll,head,ribs,hips,bow;
        private final float waist,arc;
        private final Quaternionf toFlight=new Quaternionf();
        public final float weight;
        private final org.joml.Vector3f axis=new org.joml.Vector3f();
        private final Quaternionf rotation=new Quaternionf();
        public Air(Move m,float t,BlackDragonTurn history,float partial){
            pitch=LegendaryBlackDragon.pitch(m,t)*RAD;
            roll=BlackDragonFlight.banking(m,t)*RAD;
            toFlight.rotationY(-pitch).rotateX(roll);
            float w=LegendaryBlackDragon.flight(m,t);
            // Keep the authored low pass and its impact pose intact.
            if(m.swoop())w*=1-(float)BlackDragonTimeline.pulse(t,52,69,85,101);
            weight=w;
            float look=history==null?0:history.airTurn(partial,0);
            float mid=history==null?0:history.airTurn(partial,2);
            float lag=history==null?0:history.lumbarTurn(partial,1);
            if(m==Move.CROSS){
                float lead=(BlackDragonFlight.heading(0,t+6)-BlackDragonFlight.heading(0,t))/36;
                // Lead the roll with the eyes before entering the scripted arcs.
                float known=(float)BlackDragonTimeline.pulse(t,BlackDragonFlight.FIRST,BlackDragonFlight.FIRST+12,
                        BlackDragonFlight.LAST-12,BlackDragonFlight.LAST);
                look+=known*.82f*(limit(lead,1.07f)-look);
                mid+=known*.44f*(roll/.81f-mid);
            }
            float free=1-BlackDragonFlight.fire(m,t);
            head=look*free;ribs=mid*free;hips=lag;
            float follow=history==null?0:history.lumbarTurn(partial,0);
            waist=.60f*follow+.40f*lag;
            // The chest aligns with the new firing lane before the pelvis.
            float load=Math.max(Math.abs(hips),Math.max(Math.abs(waist),Math.abs(ribs)));
            arc=weight*(float)BlackDragonTimeline.ease(load,0,.38);
            // The shoulder rises on the loaded downstroke. Absorb the lift at
            // the lumbar joint and stabilize the gaze independently of the ribs.
            float lift=history==null?0:history.oldAccel+partial*(history.accel-history.oldAccel);
            bow=free*(.108f*lift+.048f*(float)Math.sin((t-8)*Math.PI/12-.63));
        }
        public void joint(Matrix4f mat,String name,float x,float y,float z,float old){
            float angle,twist;
            float dx=0,dz=0,tangent=0;
            switch(name){
                // Each tangent belongs to the outgoing bind segment. The
                // high lumbar links project sideways under bank, so summing
                // local yaw alone can leave all three links nearly parallel.
                case "pelvis" -> {
                    angle=.43f*hips;twist=-.28f*roll-.43f*arc*roll;
                    dx=-.205198f-x;dz=5.228009f-z;tangent=.86f*hips;
                }
                case "spine.01" -> {
                    angle=-.235f*hips-.055f*ribs;twist=(.10f+.075f*arc)*roll;
                    dx=.482244f-x;dz=6.395661f-z;tangent=.37f*waist;
                }
                case "spine.02" -> {
                    angle=-.195f*hips-.135f*ribs;twist=(.16f+.18f*arc)*roll;
                    dx=1.237121f-x;dz=7.728373f-z;tangent=-.18f*ribs;
                }
                case "chest" -> {
                    angle=-.135f*ribs;twist=(.08f+.175f*arc)*roll;
                    dx=2.314182f-x;dz=9.043965f-z;tangent=-.56f*ribs-.09f*head;
                }
                case "neck.01","neck.02","neck.03","neck.04","neck.05" -> {
                    int i=name.charAt(6)-'1';
                    float lead=.16f+.21f*i;
                    angle=-(.12f-.009f*i)*(ribs+(head-ribs)*lead);
                    twist=-.09f*roll;
                }
                case "head" -> {angle=-.09f*head;twist=-.19f*roll;}
                default -> {return;}
            }
            float bend=switch(name){
                case "pelvis" -> .68f*bow;
                case "spine.01" -> -.81f*bow;
                case "spine.02" -> -.63f*bow;
                case "neck.01","neck.02" -> .24f*bow;
                case "head" -> .28f*bow;
                default -> 0;
            };
            if(bend!=0)mat.translate(x,y,z).rotateY(bend*weight).translate(-x,-y,-z);
            pivot(mat,x,y,z,old*(1-weight));
            float yaw=angle*weight;
            if(arc>0 && dx!=0){
                float vx=mat.m00()*dx+mat.m20()*dz;
                float vy=mat.m01()*dx+mat.m21()*dz;
                float vz=mat.m02()*dx+mat.m22()*dz;
                // Project the posed segment into the horizontal flight plane
                // after the bank and axial twist, before its new yaw.
                rotation.rotationX(twist*weight).mul(toFlight);
                rotation.transform(vx,vy,vz,axis);
                float planar=axis.x*axis.x+axis.y*axis.y;
                float correction=(float)Math.atan2(axis.x*Math.sin(tangent)-axis.y*Math.cos(tangent),
                        axis.x*Math.cos(tangent)+axis.y*Math.sin(tangent));
                float max=name.equals("pelvis")?1.02f:.61f;
                float influence=arc*(float)BlackDragonTimeline.ease(planar,.12,.62);
                yaw+=influence*(clamp(correction,max)-yaw);
            }
            airbornePivot(mat,x,y,z,yaw,twist*weight,pitch,roll,rotation);
        }
    }

    // Conjugate the pivot into the banked skeleton. This keeps the bend in
    // the flight plane even when one wing is almost vertically below the other.
    private static void airbornePivot(Matrix4f m,float x,float y,float z,float yaw,float twist,
                                     float pitch,float roll,Quaternionf q){
        if(yaw==0 && twist==0)return;
        float px=m.m00()*x+m.m10()*y+m.m20()*z+m.m30();
        float py=m.m01()*x+m.m11()*y+m.m21()*z+m.m31();
        float pz=m.m02()*x+m.m12()*y+m.m22()*z+m.m32();
        q.rotationX(-roll).rotateY(pitch).rotateZ(yaw).rotateX(twist).rotateY(-pitch).rotateX(roll);
        m.translateLocal(-px,-py,-pz).rotateLocal(q).translateLocal(px,py,pz);
    }
    public static float yaw(String name,float steer,float hip){
        return switch(name){
            case "pelvis" -> hip;
            case "spine.01" -> -.53f*hip-.058f*steer;
            case "spine.02" -> -.47f*hip-.10f*steer;
            case "chest" -> -.045f*steer;
            case "head" -> -.081f*steer;
            default -> 0;
        };
    }
}
