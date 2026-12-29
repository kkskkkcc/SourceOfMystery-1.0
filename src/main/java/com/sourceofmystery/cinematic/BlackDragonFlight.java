package com.sourceofmystery.cinematic;

import com.sourceofmystery.entity.LegendaryBlackDragon;
import com.sourceofmystery.entity.LegendaryBlackDragon.Move;
import net.minecraft.world.phys.Vec3;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;
import static java.lang.Math.*;

/** Three intersecting runs. Reverse the second heading so a turn joins
 * adjacent ends of the lanes instead of cutting backwards over the island. */
public final class BlackDragonFlight {
    private BlackDragonFlight(){}
    public static final int TREMOR_TICKS=21, TREMOR_RANGE=128;
    public static final byte LAND=87, LAND_HOVER=88, LAND_CROSS=89;
    public static byte contact(Move move,int age){
        if(!move.airborne() || age!=move.duration)return 0;
        return move==Move.HOVER_FIRE?LAND_HOVER:move==Move.CROSS?LAND_CROSS:LAND;
    }
    public static float strength(byte event){
        return switch(event){
            case LAND_HOVER -> .78f;
            case LAND -> 1f;
            case LAND_CROSS -> 1.15f;
            default -> 0;
        };
    }
    public static double tremor(double age,double distance){
        if(age<0 || age>=TREMOR_TICKS || distance>=TREMOR_RANGE)return 0;
        return (1-ease(distance,32,TREMOR_RANGE))*(1-ease(age,12,TREMOR_TICKS))
                *(.76*exp(-age*.18)+.24*exp(-age*.044));
    }
    public static int pass(double t){return max(0,min(2,(int)((t-36)/74)));}
    public static double cycle(double t){return t-36-74*pass(t);}
    public static Vec3 line(float yaw,int pass){return LegendaryBlackDragon.forward(yaw-120*pass);}
    public static double along(double u){
        double x=ramp(u,24,73);
        return 54*(x-.065*sin(2*PI*x)) - 27;
    }
    public static Vec3 mark(Vec3 lock,float yaw,double t){
        return lock.add(line(yaw,pass(t)).scale(along(cycle(t))));
    }
    private static Vec3 arc(Vec3 a,Vec3 b,Vec3 tangentA,Vec3 tangentB,double u){
        double v=1-u;
        return a.lerp(b,u*u*(3-2*u)).add(tangentA.scale(u*v*v)).subtract(tangentB.scale(u*u*v));
    }
    public static Vec3 position(Vec3 base,Vec3 lock,float yaw,double t){
        int pass=pass(t);
        Vec3 d=line(yaw,pass);
        double phase=cycle(t);
        Vec3 start=lock.add(d.scale(-36)).add(0,22,0);
        Vec3 end=lock.add(d.scale(18)).add(0,22,0);
        if(t<60){
            double u=ramp(t,5,60);
            return arc(base,start,new Vec3(d.z,0,-d.x).scale(45),d.scale(35.86),u).add(0,12*pow(sin(PI*u),2),0);
        }
        if(t>=257){
            double u=ramp(t,257,306);
            return arc(end,base,d.scale(31.95),line(yaw,0).scale(14),u).add(0,14*pow(sin(PI*u),2),0);
        }
        if(phase<24){
            Vec3 prev=line(yaw,pass-1);
            double u=(phase+1)/25;
            return arc(lock.add(prev.scale(18)).add(0,22,0),start,prev.scale(16.30),d.scale(16.30),u)
                    .add(0,10*pow(sin(PI*u),2),0);
        }
        double run=(phase-24)/49;
        return mark(lock,yaw,t).subtract(d.scale(9)).add(0,22-9*pow(sin(PI*run),2)+.84*sin(run*4*PI)*sin(run*PI),0);
    }
    public static float fire(Move m,float t){
        if(m==Move.CROSS)return (float)(pulse(t,49,60,109,117)+pulse(t,123,134,183,191)+pulse(t,197,208,257,265));
        if(m==Move.HOVER_FIRE || m==Move.VOLLEY){
            float a=0;
            for(int i=0;i<3;i++)a+=pulse(t-m.hit-i*19,-10,-1,2,9);
            return a;
        }
        return m==Move.BREATH?(float)pulse(t,m.hit-11,m.hit,82,96):0;
    }
    public static float banking(Move m,float t){
        if(m==Move.CROSS)return (float)(-19*pulse(t,8,23,31,53)+
                47*(pulse(t,101,115,123,138)+pulse(t,175,189,197,212))
                +31*pulse(t,250,267,275,296)+4.5*sin((t-60)*.123)*fire(m,t));
        if(m==Move.HOVER_FIRE)return (float)(8*sin(t*.071)*LegendaryBlackDragon.flight(m,t));
        if(m.swoop())return (float)(-32*pulse(m.passTime(t),70,82,98,115));
        return 0;
    }
    public static float pitch(Move m,float t){
        double flight=LegendaryBlackDragon.flight(m,t);
        if(m==Move.HOVER_FIRE)return (float)(flight*(8+4*sin(.19*t)-15*fire(m,t)));
        return (float)(flight*(14*pulse(t,5,14,22,40)-12*pulse(t,35,51,57,75)
                +19*(pulse(t,92,109,114,127)+pulse(t,166,183,188,201)+pulse(t,240,257,266,278))
                -15*(pulse(t,115,127,133,151)+pulse(t,189,201,207,225)+pulse(t,268,280,283,296))
                +10*pulse(t,284,294,298,306)+2.2*sin(t*.26)));
    }
}
