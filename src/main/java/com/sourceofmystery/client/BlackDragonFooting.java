package com.sourceofmystery.client;

import com.sourceofmystery.cinematic.BlackDragonRake;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Prime bind coordinates: X forward, Y left, Z up. All rotations below are
 * absolute bind-to-pose rotations. One workspace per rig, reused in tree order. */
final class BlackDragonFooting {
    private final Vector3f root=new Vector3f(),mid=new Vector3f(),end=new Vector3f();
    private final Vector3f dir=new Vector3f(),pole=new Vector3f(),tmp=new Vector3f();
    private final Quaternionf upper=new Quaternionf(),lower=new Quaternionf(),tip=new Quaternionf(),blend=new Quaternionf();
    private final Quaternionf desired=new Quaternionf(),digit=new Quaternionf();

    // Interior angle stops. A straight or completely folded limb has no stable bend plane.
    private static float span(float a,float b,float degrees){
        return (float)Math.sqrt(a*a+b*b-2*a*b*Math.cos(Math.toRadians(degrees)));
    }
    private static final class Chain {
        final Vector3f a,b,tip;
        final float min,max;
        final boolean front;
        private static Vector3f pivot(BlackDragonRig.Bone[] bones,String key){
            for(var bone:bones)if(bone.name().equals(key))return new Vector3f(bone.x(),bone.y(),bone.z());
            throw new IllegalArgumentException("Missing Prime joint "+key);
        }
        Chain(BlackDragonRig.Bone[] bones,String side,boolean front){
            this.front=front;
            var root=pivot(bones,(front?"arm":"thigh")+side);
            var mid=pivot(bones,(front?"forearm":"shin")+side);
            var end=pivot(bones,(front?"hand":"hock")+side);
            tip=front?end:pivot(bones,"foot"+side).sub(end);
            a=new Vector3f(mid).sub(root);
            b=new Vector3f(end).sub(mid);
            min=span(a.length(),b.length(),front?32:36);
            max=span(a.length(),b.length(),front?157:153);
        }
    }
    private final Chain leftArm,rightArm,leftLeg,rightLeg;
    BlackDragonFooting(BlackDragonRig.Bone[] bones){
        leftArm=new Chain(bones,".L",true);
        rightArm=new Chain(bones,".R",true);
        leftLeg=new Chain(bones,".L",false);
        rightLeg=new Chain(bones,".R",false);
    }
    private void solve(Chain chain,float side){
        boolean front=chain.front;
        float min=chain.min,max=chain.max;
        Vector3f a=chain.a,b=chain.b;
        float aa=a.lengthSquared(),bb=b.lengthSquared();
        end.sub(root,dir);
        // Preserve contact height before horizontal reach. Retract the step at a ledge.
        dir.z=Math.max(-max,Math.min(max,dir.z));
        float planar=dir.x*dir.x+dir.y*dir.y;
        float radius=Math.max(0,Math.min(max*max-dir.z*dir.z,Math.max(min*min-dir.z*dir.z,planar)));
        if(planar<1e-7f)dir.set((float)Math.sqrt(radius),0,dir.z);
        else if(radius!=planar){
            float k=(float)Math.sqrt(radius/planar);
            dir.x*=k;dir.y*=k;
        }
        end.set(root).add(dir);
        float d=dir.length();
        dir.div(d);
        float along=(d*d+aa-bb)/(2*d);
        float high=(float)Math.sqrt(Math.max(0,aa-along*along));
        // Elbows trail the shoulder. Knees point forward. Both open away from the rib cage.
        pole.set(front?-1.24f:1.6f,side*(front?1.20f:.78f),front?-.48f:.24f);
        pole.fma(-pole.dot(dir),dir);
        if(pole.lengthSquared()<1e-5f){
            pole.set(0,side,0);
            pole.fma(-pole.dot(dir),dir);
        }
        mid.set(root).fma(along,dir).fma(high,pole.normalize());
        upper.rotationTo(a,mid.sub(root,tmp));
        lower.rotationTo(b,end.sub(mid,tmp));
    }
    private void wrist(){
        // Cap the carpal rotation relative to the moving forearm at 98 degrees.
        float dot=Math.min(1,Math.abs(lower.dot(desired)));
        if(dot>=.656059f)tip.set(desired);
        else tip.set(lower).slerp(desired,(float)(.85521133/Math.acos(dot)));
    }
    private float pad(float x,float y,float z,float px,float py,float pz,float side){
        tmp.set(x-px,side*(y-py),z-pz);
        digit.transform(tmp).add(px,side*py,pz).sub(side>0?leftArm.tip:rightArm.tip);
        return -tip.transform(tmp).z;
    }
    // Extremal points on the two long Prime claws, in their own phalange frames.
    private float sole(float side){
        if(side<0){
            float a=pad(2.7021f,4.1531f,3.3275f,3.6945f,4.0775f,4.7594f,side);
            float b=pad(3.0231f,4.2962f,3.2159f,3.6945f,4.0775f,4.7594f,side);
            float c=pad(3.3647f,4.3968f,3.2424f,3.6945f,4.0775f,4.7594f,side);
            float d=pad(3.9428f,3.3616f,3.0781f,3.9780f,3.7255f,4.6314f,side);
            return .025f+Math.max(Math.max(a,b),Math.max(c,d));
        }
        float a=pad(2.7382f,3.9138f,3.6295f,3.8151f,3.9424f,4.9639f,side);
        float b=pad(3.0699f,4.1269f,3.4318f,3.8151f,3.9424f,4.9639f,side);
        float c=pad(3.5086f,4.2112f,3.4722f,3.8151f,3.9424f,4.9639f,side);
        float d=pad(4.0546f,3.2373f,3.2543f,4.0997f,3.5888f,4.8359f,side);
        return .025f+Math.max(Math.max(a,b),Math.max(c,d));
    }
    private void place(Matrix4f m,Quaternionf q,float x,float y,float z,float weight){
        m.transformPosition(x,y,z,tmp);
        if(weight<1)q=m.getUnnormalizedRotation(blend).slerp(q,weight);
        m.translation(tmp).rotate(q).translate(-x,-y,-z);
    }
    // A diagonal pair holds the ground as the other steps around it. During
    // stance, counter-rotate the footprint at the rate the body is turning.
    private float angle,lift;
    private void pivotStep(float clock,float turn,float diagonal){
        float phase=clock/13f+(diagonal<0?.5f:0);
        phase-=(float)Math.floor(phase);
        float u=Math.max(0,(phase-.54f)/.46f);
        angle=.77f*turn*(phase-.27f-u*u*(3-2*u));
        lift=.63f*Math.abs(turn)*16*u*u*(1-u)*(1-u);
    }
    void apply(String name,Matrix4f m,float x,float y,float z,float side,float terrain,float knee,
               BlackDragonRake motion,float w,float step,float slam,float stomp,float turn,float clock){
        boolean strike=side>0 && motion!=null;
        switch(name){
            case "arm.L","arm.R" -> {
                m.transformPosition(x,y,z,root);
                float lift=strike?motion.lift():slam;
                float curl=strike?motion.curl():0;
                float targetX=strike?motion.wristX():6.52f+.22f*side-.89f*step*side;
                float targetY=strike?motion.wristY():side*4.02f;
                pivotStep(clock,strike?0:turn,side);
                float dx=targetX;
                targetX-=angle*targetY;
                targetY+=angle*dx;
                float floor=terrain*(1-lift);
                float height=strike?motion.wristZ()-2.16f:3.38f*slam+Math.max(0,step*side)*.45f+this.lift;
                // In front of the brisket the forepaw can cross inward, never through it.
                targetY=side*Math.max(side*targetY,Math.min(3.02f,1.02f+1.7f*(7.36f-targetX)));
                desired.rotationXYZ(-.27f*curl,-.49f+.41f*curl+.42f*slam,
                        strike?-.17f*motion.mix()+.55f*motion.twist():angle);
                digit.rotationY(strike?.40f*curl-.13f*motion.reach():0);
                tip.set(desired);
                for(int i=0;i<2;i++){
                    end.set(targetX,targetY,floor+sole(side)+Math.max(0,height));
                    solve(side>0?leftArm:rightArm,side);
                    wrist();
                }
                place(m,upper,x,y,z,w);
            }
            case "forearm.L","forearm.R" -> place(m,lower,x,y,z,w);
            case "hand.L","hand.R" -> place(m,tip,x,y,z,w);
            case "thigh.L","thigh.R" -> {
                m.transformPosition(x,y,z,root);
                Chain leg=side>0?leftLeg:rightLeg;
                pivotStep(clock,turn,-side);
                tip.rotationZ(angle).rotateY(-.50f*knee-(motion==null?0:.13f*side*motion.twist()));
                tip.transform(tmp.set(leg.tip));
                end.set((side>0?-.218f:-.6064f)+.77f*step*side-angle*side*3.712f,side*3.712f,(side>0?.335f:.456f)+terrain+lift+.42f*Math.max(0,-step*side)+(side>0?1.36f*stomp:0)).sub(tmp);
                solve(leg,side);
                place(m,upper,x,y,z,w);
            }
            case "shin.L","shin.R" -> place(m,lower,x,y,z,w);
            case "hock.L","hock.R" -> place(m,tip,x,y,z,w);
            case "foot.L","foot.R" -> place(m,tip.rotationZ(angle),x,y,z,w);
        }
    }
}
