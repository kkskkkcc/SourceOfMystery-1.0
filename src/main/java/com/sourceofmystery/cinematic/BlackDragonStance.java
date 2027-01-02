package com.sourceofmystery.cinematic;

import com.sourceofmystery.entity.LegendaryBlackDragon;
import com.sourceofmystery.entity.LegendaryBlackDragon.Move;
import net.minecraft.world.phys.Vec3;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;
import static java.lang.Math.*;
import static com.sourceofmystery.cinematic.BlackDragonCombatMotion.*;

/** Sagittal skeleton in Prime bind coordinates. Shared by skinning, head hitboxes and breath. */
public record BlackDragonStance(float weight,float sink,float lumbar,float thorax,float look) {
    public static BlackDragonStance landing(float clock,float look){
        float load=settle(clock)+(float)(.11*pulse(clock-BELLOW,-21,-7,-7,1)
                -.13*pulse(clock-BELLOW,0,6,12,34)
                -.14*resonance(clock-BELLOW-2));
        return low(plant(clock),load,look);
    }
    public static BlackDragonStance combat(Move m,float t){
        float w=1-LegendaryBlackDragon.flight(m,t);
        if(m==Move.TALONS)w+=(1-w)*(float)pulse(t,66,78,81,95);
        if(m==Move.ECLIPSE)w=1-(float)pulse(t,0,26,267,299);
        float look=switch(m){
            case BITE,DOUBLE_BITE -> .28f-.24f*draw(m,t)+.62f*snap(m,t)-.055f*recoil(m,t);
            case CLAW,REND -> .28f-.15f*m.windup(t)+.22f*m.weight(t);
            case RUSH -> .28f+.27f*(float)pulse(t,2,28,31,40)+.33f*m.weight(t)+.07f*brake(t);
            case BREATH,VOLLEY -> .28f-.26f*m.windup(t)+.24f*m.weight(t);
            case ROAR -> .28f+.18f*m.windup(t)-.48f*voice(t-m.hit,false);
            case SLAM -> .28f-.54f*lift(t)+.35f*brace(t);
            default -> .28f;
        };
        float load=switch(m){
            case SLAM -> .67f*brace(t)-.28f*lift(t)+.28f*(float)pulse(t,0,5,6,16);
            case BITE,DOUBLE_BITE -> .24f*snap(m,t)-.12f*draw(m,t)+.08f*recoil(m,t);
            case CLAW,REND -> .53f*m.weight(t)-.31f*m.windup(t);
            case RUSH -> (float)(.46*pulse(t,3,28,31,40)+.18*pulse(t,37,42,53,58)+.5*brake(t));
            case ROAR -> (float)(.22*pulse(t,10,32,35,44)-.18*pulse(t,38,46,51,71));
            case VOLLEY -> .15f*LegendaryBlackDragon.recoil(t)-.13f*m.windup(t);
            case BREATH -> (float)(-.19*pulse(t,5,28,32,39)+.21*pulse(t,31,40,77,98));
            case TALONS -> (float)(.46*pulse(t,71,80,81,92));
            case STOMP -> (float)(-.15*pulse(t,1,10,13,18)+.38*pulse(t,14,19,21,34));
            case WING -> (float)(.18*pulse(t,2,16,19,25)+.26*pulse(t,22,28,29,46));
            default -> 0;
        };
        if(m.airborne())load+=.45f*(float)pulse(t,0,5,6,14)+.70f*land(m,t);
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
