package com.sourceofmystery.cinematic;

import com.sourceofmystery.entity.LegendaryBlackDragon.Move;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;

/** Five weighted cervical joints, numbered from the shoulders to the skull.
 * Keep the Prime skin palette, including the small joint under the occiput. */
public final class BlackDragonNeck {
    private BlackDragonNeck(){}
    private static final float[] SHARE={.29f,.23f,.205f,.165f,.11f};
    private static final float[] FLEX={-.095f,-.046f,.037f,.072f,.032f};

    public static float yaw(int i,BlackDragonTurn history,float partial,float sweep){
        // A new target leads at the skull and propagates down to the neck base.
        float steer=history==null?0:history.steer(partial,4-i);
        return SHARE[i]*(sweep-.39f*steer);
    }
    public static float flex(int i,Move m,float t,float clock){
        // Shoulder impulse travels towards the head. A smaller opposite
        // wave follows after contact, without snapping back to the idle arc.
        float lag=t-.93f*i;
        float force=switch(m){
            case BITE,DOUBLE_BITE -> BlackDragonCombatMotion.draw(m,lag)
                    -1.26f*BlackDragonCombatMotion.snap(m,lag)+.47f*BlackDragonCombatMotion.recoil(m,lag);
            case ROAR -> (float)(1.34*pulse(lag,12,32,37,44)-1.05*pulse(lag,37,45,53,67));
            case SLAM -> BlackDragonCombatMotion.lift(lag)-BlackDragonCombatMotion.brace(lag);
            case RUSH -> (float)(.76*pulse(lag,4,26,30,40)-.52*pulse(lag,33,41,49,60)+BlackDragonCombatMotion.brake(lag));
            case SWOOP,TALONS,SKY_BITE,SKY_TAIL -> BlackDragonCombatMotion.dive(m,lag)
                    -(float)pulse(lag,70,79,83,101);
            case BREATH,VOLLEY,HOVER_FIRE,ECLIPSE,CROSS -> m.windup(lag)-BlackDragonFlight.fire(m,lag);
            default -> m.windup(lag)-m.weight(lag);
        };
        float idle=m==Move.REST?1:(float)(1-ease(t,0,10)+ease(t,m.duration-10,m.duration));
        float settle=m==Move.REST?1:(float)(ease(t,0,6)*(1-ease(t,m.duration-9,m.duration)));
        return FLEX[i]*force*settle+(.014f+.008f*idle)*(float)Math.sin(.123*clock-.72*i);
    }
    // Distribute the two original pitch hinges over the intervening links.
    // Sum of the angles is preserved so the skull can solve the aim independently.
    public static float pitch(int i,float base,float upper){
        return switch(i){
            case 0 -> .74f*base;
            case 1 -> .26f*base+.15f*upper;
            case 2 -> .58f*upper;
            case 3 -> .21f*upper;
            default -> .06f*upper;
        };
    }
}
