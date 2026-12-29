package com.sourceofmystery.cinematic;

import com.sourceofmystery.entity.LegendaryBlackDragon;
import com.sourceofmystery.entity.LegendaryBlackDragon.Move;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;
import static java.lang.Math.*;

/** Authoritative breathing chain, in Prime bind coordinates. Each matrix
 * transforms the original vertices directly, including the hinged lower jaw. */
public final class BlackDragonCast {
    private final Matrix4f pelvis,lumbar,thorax,neck,upper,skull,jaw,body;
    private final Vec3 facing;
    public final Vec3 lips,top,bottom;
    public final float opening;
    public static boolean uses(Move move){
        return move==Move.ECLIPSE || move==Move.CROSS || move==Move.HOVER_FIRE
                || move==Move.BREATH || move==Move.VOLLEY;
    }
    private static Matrix4f bend(Matrix4f parent,float x,float z,float angle,float turn){
        return new Matrix4f(parent).translate(x,0,z).rotateZ(turn).rotateY(angle).translate(-x,0,-z);
    }
    public BlackDragonCast(Move m,float t,float yaw,Vec3 aim){
        facing=LegendaryBlackDragon.forward(yaw);
        var stance=BlackDragonStance.combat(m,t);
        float low=stance.weight(),air=LegendaryBlackDragon.flight(m,t);
        boolean beam=m==Move.ECLIPSE;
        float bank=BlackDragonFlight.banking(m,t)*Mth.DEG_TO_RAD;
        float pitch=LegendaryBlackDragon.pitch(m,t)*Mth.DEG_TO_RAD;
        body=new Matrix4f().translation(0,0,6).rotateY(-pitch).rotateX(bank).translate(0,0,-6);
        float fire=BlackDragonFlight.fire(m,t);
        float lift=beam?m.weight(t):0;
        float draw=beam?(float)pulse(t,0,36,174,200):m.windup(t);
        float pulse=beam?(float)pulse(t,196,200,203,218):0;
        float breathe=(float)sin(t*.17);
        float recoil=(m==Move.HOVER_FIRE||m==Move.VOLLEY)?LegendaryBlackDragon.recoil(t-m.hit+38):0;
        float flex=beam?LegendaryBlackDragon.lean(m,t):.11f+.78f*fire-.21f*draw-.10f*recoil;
        float sway=m==Move.BREATH?LegendaryBlackDragon.breathYaw(t):-.42f*bank;
        float rise=air*(float)(.14*sin(t*.27)-.14*fire);
        pelvis=new Matrix4f().translation(0,0,-low*stance.sink()+rise+.065f*breathe*(air+lift));
        float back=low*stance.lumbar()+(1-low)*(.028f*breathe-.08f*draw+.11f*pulse);
        float chest=low*stance.thorax()+(1-low)*(.38f*flex+.04f*pulse);
        lumbar=bend(pelvis,-.205198f,5.228009f,back,0);
        thorax=bend(lumbar,.482244f,6.395661f,chest,0);
        float lower=low*(stance.lowerNeck()-stance.trunk())+(1-low)*(.32f*flex+.14f*fire-.055f*breathe);
        float high=low*(stance.upperNeck()-stance.lowerNeck())+(1-low)*(.30f*flex+.026f*breathe);
        neck=bend(thorax,2.314182f,9.043965f,lower,.61f*sway);
        upper=bend(neck,2.642401f,11.259053f,high,.39f*sway);
        opening=.046f+(beam?.69f*lift:.51f*fire+.13f*draw+.12f*recoil);
        float rest=low*(stance.skull()-stance.upperNeck())+(1-low)*(.06f-.11f*draw);
        float weight=beam?(float)pulse(t,180,200,260,285):fire;
        float turn=0,tilt=rest-(beam?LegendaryBlackDragon.headLift(t):0);
        if(weight>0 && aim.lengthSqr()>.01){
            double scale=LegendaryBlackDragon.SCALE;
            Vector3f local=new Vector3f((float)(aim.dot(facing)/scale),
                    (float)((aim.x*facing.z-aim.z*facing.x)/scale),(float)(aim.y/scale));
            new Matrix4f(body).mul(upper).invertAffine().transformPosition(local);
            local.sub(5.791991f,0,12.748827f);
            // Aim the gap between the jaws, not the top of the skull.
            float target=(float)atan2(-local.z,hypot(local.x,local.y))-.38f;
            tilt=Mth.lerp(weight,tilt,Mth.clamp(target,-1.12f,1.12f));
            turn=weight*Mth.clamp((float)atan2(local.y,local.x),-.84f,.84f);
        }
        skull=bend(upper,5.791991f,12.748827f,tilt,turn);
        jaw=bend(skull,6.223448f,12.023364f,opening,0);
        top=point(skull,7.43f,11.62f);
        bottom=point(jaw,7.53f,11.34f);
        lips=top.lerp(bottom,.51);
    }
    private Vec3 point(Matrix4f frame,float x,float z){
        Vector3f p=new Vector3f(x,0,z);
        frame.transformPosition(p);body.transformPosition(p);
        return new Vec3(facing.x*p.x+facing.z*p.y,p.z,facing.z*p.x-facing.x*p.y).scale(LegendaryBlackDragon.SCALE);
    }
    public Vec3 head(){return point(skull,7,12.45f);}
    public Vec3 throat(){return point(upper,3.5f,10.9f);}
    public void apply(String bone,Matrix4f pose){
        Matrix4f frame=switch(bone){
            case "pelvis" -> pelvis;
            case "spine.01" -> lumbar;
            case "spine.02","chest" -> thorax;
            case "neck.01","neck.02" -> neck;
            case "neck.03","neck.04","neck.05" -> upper;
            case "head" -> skull;
            case "jaw" -> jaw;
            default -> null;
        };
        if(frame!=null)pose.set(frame);
    }
}
