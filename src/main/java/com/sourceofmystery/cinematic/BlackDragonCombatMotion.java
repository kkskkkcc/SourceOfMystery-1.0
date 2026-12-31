package com.sourceofmystery.cinematic;

import com.sourceofmystery.entity.LegendaryBlackDragon.Move;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;

/** Combat-only envelopes in server ticks. Keep the hit clocks and the intro independent. */
public final class BlackDragonCombatMotion {
    private BlackDragonCombatMotion(){}

    // The second bite starts from the first bite's recoil, on the opposite side.
    private static float bite(Move m,float t,int start,int peak,int fall,int end){
        float u=t-m.hit;
        return (float)(pulse(u,start,peak,fall,end)
                +(m==Move.DOUBLE_BITE?pulse(u-32,Math.max(start,-20),peak,fall,end):0));
    }
    public static float draw(Move m,float t){return bite(m,t,-34,-13,-7,0);}
    public static float snap(Move m,float t){return bite(m,t,-7,0,2,13);}
    public static float recoil(Move m,float t){return bite(m,t,2,9,10,21);}
    public static float gape(Move m,float t){
        return .19f*draw(m,t)+.54f*bite(m,t,-14,-4,-2,0)+.115f*recoil(m,t);
    }
    public static float lift(float t){
        return (float)(.67*pulse(t,4,23,31,38)+.33*pulse(t,17,30,32,38));
    }
    public static float brace(float t){
        return (float)(pulse(t,30,39,42,60)-.21*pulse(t,44,54,56,73));
    }
    public static float brake(float t){return (float)pulse(t,52,59,61,76);}
    public static float push(Move m,float t){
        return switch(m){
            case BITE,DOUBLE_BITE -> -.36f*draw(m,t)+.55f*snap(m,t)-.10f*recoil(m,t);
            case SLAM -> -.42f*lift(t)+.43f*brace(t);
            case RUSH -> (float)(-.46*pulse(t,2,26,31,39)+.46*pulse(t,31,39,52,59)+.52*brake(t));
            default -> 0;
        };
    }
    // Four beats over the committed dash. The feet finish their last step
    // even after the entity has stopped, with weight coming onto the forelegs.
    public static float stride(float t){
        double u=ramp(t,37,58);
        return (float)(pulse(t,31,39,55,65)*Math.sin(8*Math.PI*(u-.55*Math.sin(2*Math.PI*u)/(2*Math.PI))
                +2.3*ease(t,31,38)+3.9*ease(t,56,65)));
    }
    public static float land(Move m,float t){
        if(!m.airborne())return 0;
        float u=t-m.duration;
        return (float)(pulse(u,-13,-6,-5,0)-.21*pulse(u,-6,-2,-2,0));
    }
    public static float dive(Move m,float t){
        return m.swoop()?(float)pulse(t,47,66,71,85):0;
    }
    public static float extend(Move m,float t){
        return switch(m){
            case TALONS -> (float)pulse(t,65,78,82,96);
            case SKY_BITE -> (float)(.42*pulse(t,69,78,82,94));
            case SWOOP -> (float)(.22*pulse(t,68,77,80,92));
            default -> 0;
        };
    }
    // Counter-sweep is propagated from the shoulder to the wing fingers.
    public static float wing(Move m,float t){
        return switch(m){
            case SLAM -> .19f*lift(t)-.27f*brace(t)+.11f*(float)pulse(t,47,59,60,76);
            case RUSH -> (float)(-.21*pulse(t,11,34,50,59)+.34*brake(t));
            case BITE,DOUBLE_BITE -> .16f*draw(m,t)-.20f*snap(m,t)+.07f*recoil(m,t);
            case TAIL -> (float)(.18*pulse(t,6,33,39,53)-.16*pulse(t,40,53,56,72));
            case VOLLEY,HOVER_FIRE -> (float)(.10*pulse(t,m.hit-16,m.hit-5,m.hit-4,m.hit+6)
                    +.09*pulse(t,m.hit+6,m.hit+15,m.hit+16,m.hit+24)
                    +.08*pulse(t,m.hit+25,m.hit+34,m.hit+35,m.hit+44));
            default -> 0;
        };
    }
}
