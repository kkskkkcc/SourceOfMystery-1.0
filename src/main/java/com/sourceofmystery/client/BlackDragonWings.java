package com.sourceofmystery.client;

import com.sourceofmystery.entity.LegendaryBlackDragon.Move;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;
import static com.sourceofmystery.cinematic.BlackDragonCombatMotion.wing;

/** Rotations in the dragon's bind axes. One continuous chain per digit, mirrored across Y. */
final class BlackDragonWings {
    // Phase, humerus elevation, elbow sweep, forearm elevation, wrist extension.
    // The broad downstroke lasts 37% of a beat. Fold on recovery, then unfurl from the leading edge.
    private static final float[][] KEYS={
        {0,    .06f, .05f, .13f,.42f},
        {.13f,-.28f,-.03f, .24f,.70f},
        {.30f,-.94f,-.27f,-.08f,.93f},
        {.37f,-1.02f,-.32f,-.19f,.81f},
        {.51f,-.80f,-.04f,-.32f,.42f},
        {.72f,-.35f, .32f,-.26f,.09f},
        {.89f,-.04f, .23f,-.04f,.18f},
        {1,    .06f, .05f, .13f,.42f}
    };
    private static float key(float phase,int lane){
        float u=phase-(float)Math.floor(phase);
        int i=0;
        while(i<KEYS.length-2 && u>KEYS[i+1][0])i++;
        float[] a=KEYS[i],b=KEYS[i+1],p=KEYS[i==0?KEYS.length-2:i-1],n=KEYS[i+2==KEYS.length?1:i+2];
        float k=(u-a[0])/(b[0]-a[0]);
        float m0=.5f*(b[lane]-p[lane]),m1=.5f*(n[lane]-a[lane]);
        return a[lane]+k*(m0+k*(3*(b[lane]-a[lane])-2*m0-m1+k*(2*(a[lane]-b[lane])+m0+m1)));
    }
    private static float mix(float a,float b,float t){return a+(b-a)*t;}
    final float root,elbow,wrist,sweep,web,fan,drive;
    final float[] rays=new float[5];
    BlackDragonWings(Move m,float t,float clock,float air,float crush,float bank,float side,float turn,boolean entrance){
        boolean intro=entrance && air>0;
        // The axial spin is a body rotation, not 360 degrees of bending at the shoulder.
        if(intro)bank=0;
        float phase=intro?(clock-RISE-13)/23f:(t-8)/24f;
        float idle=(float)Math.sin(clock*.079f);
        float glide=intro?0f:
                m==Move.CROSS?com.sourceofmystery.cinematic.BlackDragonFlight.fire(m,t):0;
        float inside=entrance?0:air*Math.max(-1,Math.min(1,side*bank/47f));
        // Folded ascent uses the rig's closed pose. Unfurl once, then hold a loaded glide.
        float dive=intro?0:
                m.swoop()?(float)(ease(m.passTime(t),28,43)*(1-ease(m.passTime(t),56,69))):0;
        float brake=intro?(float)ease(clock,IMPACT-4,IMPACT-1):
                m.airborne()?(float)ease(t,m.duration-29,m.duration-10):0;
        float takeoff=m.airborne()?(float)(ease(t,0,8)*(1-ease(t,8,17))):0;
        // Hold an extended glide along the lane and power out on the climb.
        float amplitude=intro?0:(1-.83f*glide-.85f*dive);
        phase+=side*(.012f+.0013f*bank);
        // The lowered wing shortens its stroke and sweeps back. The high
        // wing carries more load. Delay the load through the outer fingers.
        float load=entrance?0:-inside*(1-brake)*(1-dive);
        amplitude*=1-.20f*load;
        float beat=mix(-.55f,key(phase,1),amplitude);
        float hit=m.weight(t);
        float wind=m.windup(t);
        float strike=m==Move.WING?(.27f*wind-.78f*hit)*(1+.21f*side):
                m==Move.ROAR?.33f*hit-.19f*wind:m.claw()?-.15f*side*wind:0;
        float follow=entrance?0:wing(m,t-2);
        if(!entrance)strike+=wing(m,t);
        float rest=-.105f+.124f*idle+.034f*(float)Math.sin(clock*.20f)+strike+takeoff*.24f;
        float lift=mix(intro?-.16f-.14f*(float)ease(clock,DIVE-4,IMPACT-4):beat,.04f,brake);
        // Independent humerus, elbow and wrist timing instead of a rigid wing tilt.
        float land=entrance?flare(clock):0;
        float spread=entrance?(float)pulse(clock,IMPACT-4,IMPACT-1,IMPACT+3,IMPACT+14):0;
        root=mix(rest,lift,air)-.19f*crush+.16f*land+side*(.11f*turn-.0038f*bank);
        elbow=air*(key(phase-.036f,3)*amplitude-.20f*dive+.13f*brake)+.048f*idle-.08f*crush-.31f*land-.16f*inside+.53f*follow+.11f*load;
        sweep=air*(key(phase-.038f,2)*amplitude+.45f*dive-.30f*brake)+.08f*idle+.23f*crush-.44f*land-(intro?.26f:0)*air+.17f*inside-.68f*follow+.32f*load;
        wrist=air*(mix(.69f,key(phase-.072f,4),amplitude)-.48f*dive+.14f*brake)+.57f*spread+(intro?.20f:0)*air-.19f*inside-.13f*load+(entrance?0:.51f*wing(m,t-3.5f));
        web=.22f*elbow+.09f*(float)Math.sin(clock*.12f);
        fan=.066f*idle+air*(.24f*dive+(intro?0:.11f*key(phase-.12f,2)))-.1f*crush+.16f*spread;
        drive=air*(1-brake)*amplitude*key(phase-.09f,1);
        for(int i=0;i<5;i++){
            float lag=phase-.12f-.041f*i-.008f*i*load;
            rays[i]=.054f*(float)Math.sin(clock*.12f-.57f*i)
                    +air*(.074f+amplitude*.19f*(key(lag,1)-beat))
                    +(entrance?.12f*flare(clock-i*.72f):.13f*wing(m,t-4-i*.84f));
        }
    }
}
