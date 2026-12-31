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
    private final Matrix4f pelvis,lumbar,thorax,breast,neck,second,middle,fourth,upper,skull,jaw,body;
    private final Vec3 facing;
    private final BlackDragonTurn.Air curve;
    private void steer(Matrix4f mat,String bone,float x,float z,float angle){
        if(curve==null)BlackDragonTurn.pivot(mat,x,0,z,angle);
        else curve.joint(mat,bone,x,0,z,angle);
    }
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
        this(m,t,yaw,aim,null,1);
    }
    public BlackDragonCast(Move m,float t,float yaw,Vec3 aim,BlackDragonTurn history,float partial){
        float steer=history==null?0:history.steer(partial);
        float hip=history==null?0:history.hips(partial);
        facing=LegendaryBlackDragon.forward(yaw);
        curve=m.airborne()?new BlackDragonTurn.Air(m,t,history,partial):null;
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
        // The beam pushes the body back on release, then vents in stages.
        // Keep the server muzzle and client skeleton on this same transform.
        float pressure=beam?(float)(.09*ease(t,36,176)*pulse(t,28,50,180,200)
                -.33*pulse(t,195,201,204,226)-.09*pulse(t,219,232,255,274)):0;
        float flex=beam?LegendaryBlackDragon.lean(m,t):.11f+.78f*fire-.21f*draw-.10f*recoil;
        // For a strafe the thorax and wing sockets stay on the flight line.
        // Only the cervical chain pitches forward and down to meet the mark.
        boolean strafe=m==Move.CROSS;
        if(strafe)flex=.17f;
        float sway=m==Move.BREATH?LegendaryBlackDragon.breathYaw(t):-.42f*bank;
        float rise=air*(float)(.14*sin(t*.27)-(strafe?0:.14*fire));
        pelvis=new Matrix4f().translation(pressure,0,-low*stance.sink()+rise+.065f*breathe*(air+lift)+.35f*pressure);
        steer(pelvis,"pelvis",-1.94f,4.94f,hip);
        float back=low*stance.lumbar()+(1-low)*(.028f*breathe-.08f*draw+.11f*pulse);
        float chest=low*stance.thorax()+(1-low)*(.38f*flex+.04f*pulse);
        if(strafe){
            // Unfold the upright bind pose into a horizontal flying silhouette.
            // This tilt belongs to flight itself, independent of the jaw envelope.
            back+=air*(.34f+.08f*draw);
            chest+=air*.32f;
        }
        lumbar=bend(pelvis,-.205198f,5.228009f,back,0);
        steer(lumbar,"spine.01",-.205198f,5.228009f,BlackDragonTurn.yaw("spine.01",steer,hip));
        thorax=bend(lumbar,.482244f,6.395661f,chest,0);
        steer(thorax,"spine.02",.482244f,6.395661f,BlackDragonTurn.yaw("spine.02",steer,hip)-.045f*steer);
        float lower=low*(stance.lowerNeck()-stance.trunk())+(1-low)*(.32f*flex+.14f*fire-.055f*breathe);
        float high=low*(stance.upperNeck()-stance.lowerNeck())+(1-low)*(.30f*flex+.026f*breathe);
        if(strafe){
            lower+=.07f*air-.07f*fire;
            high+=.10f*fire-.30f*air;
        }
        breast=curve==null?thorax:new Matrix4f(thorax);
        if(curve!=null)steer(breast,"chest",1.237121f,7.728373f,0);
        neck=link(breast,0,2.314182f,9.043965f,m,t,lower,high,sway,history,partial);
        second=link(neck,1,2.481644f,10.007643f,m,t,lower,high,sway,history,partial);
        middle=link(second,2,2.642401f,11.259053f,m,t,lower,high,sway,history,partial);
        fourth=link(middle,3,3.209362f,12.499098f,m,t,lower,high,sway,history,partial);
        upper=link(fourth,4,4.269665f,13.137226f,m,t,lower,high,sway,history,partial);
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
        if(curve!=null)steer(skull,"head",5.791991f,12.748827f,0);
        jaw=bend(skull,6.223448f,12.023364f,opening,0);
        top=point(skull,7.43f,11.62f);
        bottom=point(jaw,7.53f,11.34f);
        lips=top.lerp(bottom,.51);
    }
    private static final String[] CERVICAL={"neck.01","neck.02","neck.03","neck.04","neck.05"};
    private Matrix4f link(Matrix4f parent,int i,float x,float z,Move m,float t,
                                 float lower,float high,float sway,BlackDragonTurn history,float partial){
        float pitch=BlackDragonNeck.pitch(i,lower,high)+BlackDragonNeck.flex(i,m,t,t);
        Matrix4f joint=bend(parent,x,z,pitch,0);
        steer(joint,CERVICAL[i],x,z,BlackDragonNeck.yaw(i,history,partial,sway));
        return joint;
    }
    private Vec3 point(Matrix4f frame,float x,float z){
        Vector3f p=new Vector3f(x,0,z);
        frame.transformPosition(p);body.transformPosition(p);
        return new Vec3(facing.x*p.x+facing.z*p.y,p.z,facing.z*p.x-facing.x*p.y).scale(LegendaryBlackDragon.SCALE);
    }
    public BlackDragonTurn.Air curve(){return curve;}
    public Vec3 head(){return point(skull,7,12.45f);}
    public Vec3 throat(){return point(middle,3.5f,10.9f);}
    public void apply(String bone,Matrix4f pose){
        Matrix4f frame=switch(bone){
            case "pelvis" -> pelvis;
            case "spine.01" -> lumbar;
            case "spine.02" -> thorax;
            case "chest" -> breast;
            case "neck.01" -> neck;
            case "neck.02" -> second;
            case "neck.03" -> middle;
            case "neck.04" -> fourth;
            case "neck.05" -> upper;
            case "head" -> skull;
            case "jaw" -> jaw;
            default -> null;
        };
        if(frame!=null)pose.set(frame);
    }
}
