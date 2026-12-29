package com.sourceofmystery.cinematic;

import com.sourceofmystery.entity.LegendaryBlackDragon;
import com.sourceofmystery.entity.LegendaryBlackDragon.Move;
import net.minecraft.world.phys.Vec3;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;

/** A planted three-foot stance. Time runs from the rear leg drive to the
 * shoulder, wrist and finally the wing fingers, with a delayed recoil. */
public record BlackDragonRake(float mix,float lift,float reach,float twist,float drive,float counter,
                              float wristX,float wristY,float wristZ,float curl) {
    public static final int RETURN_HIT=82;
    public static float twist(Move move,double t){
        boolean back=move==Move.REND;
        double a=pulse(t,2,16,35,45),b=pulse(t,36,49,back?69:52,back?80:74);
        double c=back?pulse(t,70,84,87,110):0;
        return (float)(.33*a-.37*b+.34*c+.078*pulse(t,14,31,32,43));
    }
    public static BlackDragonRake at(Move move,float t){
        boolean back=move==Move.REND;
        float mix=(float)pulse(t,0,9,move.duration-13,move.duration-1);
        float inhale=(float)pulse(t,14,29,32,41);
        float lift=(float)pulse(t,2,15,42,46);
        float cross=(float)pulse(t,41,51,back?75:53,back?85:72);
        float ret=back?(float)pulse(t,76,86,88,111):0;
        float charge=back?(float)pulse(t,51,62,76,82):0;
        float pull=(float)pulse(t,1,14,36,44);
        float push=(float)pulse(t,36,46,49,back?65:73);
        float counter=back?(float)pulse(t,70,81,85,110):0;
        float plant=(float)pulse(t,40,46,50,59)+(back?(float)pulse(t,77,82,86,96):0);
        float reset=back?(float)pulse(t,89,97,98,109):(float)pulse(t,53,60,61,72);
        float dx=-.46f*pull-.15f*inhale+.87f*push+.16f*charge+.61f*counter;
        float rig=twist(move,t);
        float wristX=6.74f-.81f*lift-.19f*inhale+.30f*plant+.77f*cross+.20f*reset;
        float wristY=4.02f+1.42f*lift+.23f*inhale-2.92f*cross+.92f*ret;
        float wristZ=2.16f+3.61f*lift+.47f*inhale+.64f*charge+1.18f*reset;
        float curl=(float)pulse(t,9,19,43,49)+charge-.25f*plant;
        return new BlackDragonRake(mix,lift,plant,rig,dx,counter,wristX,wristY,wristZ,curl);
    }
    public Vec3 wrist(Vec3 center,float yaw){
        Vec3 f=LegendaryBlackDragon.forward(yaw);
        double s=LegendaryBlackDragon.SCALE;
        return center.add(f.scale(wristX*s)).add(f.z*wristY*s,wristZ*s,-f.x*wristY*s);
    }
}
