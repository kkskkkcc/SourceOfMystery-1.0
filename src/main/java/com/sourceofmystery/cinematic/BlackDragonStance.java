package com.sourceofmystery.cinematic;

import com.sourceofmystery.entity.LegendaryBlackDragon;
import com.sourceofmystery.entity.LegendaryBlackDragon.Move;
import net.minecraft.world.phys.Vec3;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;
import static java.lang.Math.*;

/** Sagittal skeleton in Prime bind coordinates. Shared by skinning, head hitboxes and breath. */
public record BlackDragonStance(float weight,float sink,float lumbar,float thorax,float look) {
    public static BlackDragonStance landing(float clock,float look){
        float load=settle(clock)+(float)(.11*pulse(clock-BELLOW,-21,-7,-7,1)
                -.13*pulse(clock-BELLOW,0,6,12,34));
        return low(plant(clock),load,look);
    }
    public static BlackDragonStance combat(Move m,float t){
        float w=1-LegendaryBlackDragon.flight(m,t);
        if(m==Move.ECLIPSE)w=1-(float)pulse(t,0,26,267,299);
        float look=switch(m){
            case BITE,DOUBLE_BITE -> .28f-.24f*m.windup(t)+.62f*m.weight(t);
            case CLAW,REND -> .28f-.15f*m.windup(t)+.22f*m.weight(t);
            case RUSH -> .28f+.27f*m.windup(t)+.33f*m.weight(t);
            case BREATH,VOLLEY -> .28f-.26f*m.windup(t)+.24f*m.weight(t);
            case ROAR -> .28f+.18f*m.windup(t)-.48f*voice(t-m.hit,false);
            case SLAM -> .28f-.54f*m.windup(t)+.35f*m.weight(t);
            default -> .28f;
        };
        float load=switch(m){
            case SLAM -> .67f*m.weight(t)-.28f*m.windup(t);
            case BITE,DOUBLE_BITE -> .24f*m.weight(t)-.12f*m.windup(t);
            case CLAW,REND -> .53f*m.weight(t)-.31f*m.windup(t);
            case RUSH -> .38f*m.windup(t);
            default -> 0;
        };
        return low(w,load,look);
    }
    private static BlackDragonStance low(float w,float load,float look){
        return new BlackDragonStance(w,.91f+.38f*load,.52f+.07f*load,.56f+.085f*load,look);
    }
    public float trunk(){return lumbar+thorax;}
    public float lowerNeck(){return .46f+look;}
    public float upperNeck(){return .12f+.70f*look;}
    public float skull(){return .13f+.72f*look;}
    private static double along(double x,double z,double angle){return x*cos(angle)+z*sin(angle);}
    private static double up(double x,double z,double angle){return z*cos(angle)-x*sin(angle);}
    public double spineX(){return -.21+along(.69,1.17,lumbar);}
    public double spineZ(){return 5.23-sink+up(.69,1.17,lumbar);}
    public Vec3 point(Vec3 origin,float yaw,double x,double z){
        double a=spineX()+along(1.83,2.64,trunk())+along(.33,2.22,lowerNeck());
        double b=spineZ()+up(1.83,2.64,trunk())+up(.33,2.22,lowerNeck());
        if(x>=5.79){
            a+=along(3.15,1.49,upperNeck())+along(x-5.79,z-12.75,skull());
            b+=up(3.15,1.49,upperNeck())+up(x-5.79,z-12.75,skull());
        }else{
            a+=along(x-2.64,z-11.26,upperNeck());
            b+=up(x-2.64,z-11.26,upperNeck());
        }
        return origin.add(LegendaryBlackDragon.forward(yaw).scale(a*LegendaryBlackDragon.SCALE))
                .add(0,b*LegendaryBlackDragon.SCALE,0);
    }
}
