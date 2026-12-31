package com.sourceofmystery.cinematic;

import com.sourceofmystery.entity.LegendaryBlackDragon;
import com.sourceofmystery.entity.LegendaryBlackDragon.Move;
import net.minecraft.world.phys.Vec3;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;
import static java.lang.Math.*;

/** Three constant-speed strafing runs connected by climbing banked orbits. */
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
    // Run time is measured from the first live flame sample. Keep the mouth
    // behind the ground target even at full neck extension (Prime is 80 blocks long).
    public static final int FIRST=72, RUN=20, GAP=108, PERIOD=RUN+GAP;
    public static final int LAST=FIRST+2*PERIOD+RUN, DURATION=LAST+76;
    public static final double SPEED=54.0/RUN, LEAD=42, HEIGHT=18;
    private static final double IN=-27-LEAD, OUT=27-LEAD;
    public static int pass(double t){return max(0,min(2,(int)floor((t-FIRST+24)/PERIOD)));}
    public static double cycle(double t){return t-FIRST-PERIOD*pass(t);}
    public static Vec3 line(float yaw,int pass){return LegendaryBlackDragon.forward(yaw-120*pass);}
    public static double along(double phase){return -27+phase*SPEED;}
    public static Vec3 mark(Vec3 lock,float yaw,double t){
        return lock.add(line(yaw,pass(t)).scale(along(cycle(t))));
    }

    // Two tangent arcs and their common tangent. Local X is across the lane,
    // Z is forward. The combined heading change is a full orbit plus the 120
    // degrees needed to line up with the next pass. No backwards interpolation.
    private static final double R=20, EXIT=30, ENTRY=16, ROT=8*PI/3;
    private static final double DX=(IN-ENTRY)*sin(ROT)-R*(1-cos(ROT));
    private static final double DZ=(IN-ENTRY)*cos(ROT)-OUT-EXIT-R*sin(ROT);
    private static final double STRAIGHT=hypot(DX,DZ), FIRST_ARC=R*(2*PI+atan2(DX,DZ));
    private static final double LENGTH=EXIT+ROT*R+STRAIGHT+ENTRY;
    private static double distance(double elapsed){
        double u=ramp(elapsed,0,GAP);
        // Match the speed at both seams and gain speed only after leaving the run.
        return SPEED*elapsed+(LENGTH-SPEED*GAP)*(u-sin(2*PI*u)/(2*PI));
    }
    private static double tangent(double s){
        double d=s-EXIT;
        return (max(0,min(d,FIRST_ARC))+max(0,min(d-FIRST_ARC-STRAIGHT,ROT*R-FIRST_ARC)))/R;
    }
    private static double coord(double s,boolean across){
        double a=tangent(s),v=ramp(s,EXIT+FIRST_ARC,EXIT+FIRST_ARC+STRAIGHT);
        double finish=max(0,s-(LENGTH-ENTRY));
        return across ? R*(1-cos(a))+DX*v+finish*sin(ROT)
                : OUT+min(s,EXIT)+R*sin(a)+DZ*v+finish*cos(ROT);
    }
    // Round the change in curvature over a few ticks without altering the
    // tangent or speed on either straight section.
    private static double smoothCoord(double s,boolean across){
        return .25*(coord(s-6,across)+2*coord(s,across)+coord(s+6,across));
    }
    private static double bearing(double s){
        return .25*(tangent(s-6)+2*tangent(s)+tangent(s+6));
    }
    private static Vec3 arc(Vec3 a,Vec3 b,Vec3 tangentA,Vec3 tangentB,double u){
        double v=1-u;
        return a.lerp(b,u*u*(3-2*u)).add(tangentA.scale(u*v*v)).subtract(tangentB.scale(u*u*v));
    }
    public static Vec3 position(Vec3 base,Vec3 lock,float yaw,double t){
        Vec3 first=line(yaw,0);
        if(t<FIRST){
            double u=ramp(t,5,FIRST);
            // Take off under load, then accelerate into a forward tangent.
            double v=u*u*(2-u);
            Vec3 start=lock.add(first.scale(IN)).add(0,HEIGHT,0);
            return arc(base,start,new Vec3(first.z,0,-first.x).scale(174),first.scale(SPEED*(FIRST-5)),v)
                    .add(0,32*pow(sin(PI*u),2),0);
        }
        if(t>LAST){
            double u=ramp(t,LAST,DURATION),v=u+u*u*(1-u);
            Vec3 d=line(yaw,2);
            Vec3 end=lock.add(d.scale(OUT)).add(0,HEIGHT,0);
            return arc(end,base,d.scale(SPEED*(DURATION-LAST)),first.scale(138),v)
                    .add(0,26*pow(sin(PI*u),2),0);
        }
        // The warning for the next lane begins while the old turn is still in progress.
        int lane=min(2,(int)((t-FIRST)/PERIOD));
        Vec3 d=line(yaw,lane);
        double elapsed=t-FIRST-lane*PERIOD-RUN;
        if(elapsed<=0)return lock.add(d.scale(OUT+SPEED*elapsed)).add(0,HEIGHT,0);
        double s=distance(elapsed);
        double climb=30*pulse(elapsed,0,30,GAP-32,GAP);
        return lock.add(d.scale(smoothCoord(s,false))).add(new Vec3(d.z,0,-d.x).scale(smoothCoord(s,true)))
                .add(0,HEIGHT+climb,0);
    }
    public static float heading(float yaw,double t){
        double elapsed=max(0,min(t,LAST)-FIRST);
        int lane=min(2,(int)(elapsed/PERIOD));
        return yaw-480*lane-(float)toDegrees(bearing(distance(elapsed-lane*PERIOD-RUN)));
    }
    private static double linkTime(double t){
        if(t<FIRST || t>=LAST)return 0;
        return max(0,(t-FIRST)%PERIOD-RUN);
    }
    private static float roll(double t){
        double u=linkTime(t);
        if(u<=0)return 0;
        double rate=toDegrees(bearing(distance(u+3))-bearing(distance(u-3)))/6;
        return (float)-min(44,rate*5.7);
    }
    public static float fire(Move m,float t){
        if(m==Move.CROSS)return (float)pulse(cycle(t),-10,0,RUN,RUN+8);
        if(m==Move.HOVER_FIRE || m==Move.VOLLEY){
            float a=0;
            for(int i=0;i<3;i++)a+=pulse(t-m.hit-i*19,-10,-1,2,9);
            return a;
        }
        return m==Move.BREATH?(float)pulse(t,m.hit-11,m.hit,82,96):0;
    }
    public static float banking(Move m,float t){
        if(m==Move.CROSS)return (float)(-27*pulse(t,9,25,46,FIRST-4)+roll(t)
                +29*pulse(t,LAST+5,LAST+26,LAST+52,DURATION-6));
        if(m==Move.HOVER_FIRE)return (float)(8*sin(t*.071)*LegendaryBlackDragon.flight(m,t));
        if(m.swoop())return (float)(32*pulse(m.passTime(t),72,83,103,116)
                +(m==Move.SKY_TAIL?24*pulse(m.passTime(t),36,44,47,54):0));
        return 0;
    }
    public static float pitch(Move m,float t){
        double flight=LegendaryBlackDragon.flight(m,t);
        if(m==Move.HOVER_FIRE)return (float)(flight*(8+4*sin(.19*t)-15*fire(m,t)));
        double u=linkTime(t);
        return (float)(flight*(19*pulse(t,5,17,25,41)-16*pulse(t,36,47,56,FIRST)
                +29*pulse(u,0,11,19,30)-26*pulse(u,GAP-32,GAP-21,GAP-11,GAP)
                +21*pulse(t,LAST,LAST+12,LAST+20,LAST+36)
                -17*pulse(t,LAST+34,LAST+45,LAST+54,LAST+65)
                +11*pulse(t,DURATION-15,DURATION-9,DURATION-6,DURATION)));
    }
}
