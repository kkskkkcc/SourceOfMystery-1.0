package com.sourceofmystery.cinematic;

import net.minecraft.world.phys.Vec3;

public final class BlackDragonTimeline {
    private BlackDragonTimeline() {}
    public static final int PULLBACK=32, DROP=PULLBACK+40, DARK=DROP+68, EYES=DARK+40,
            RETURN=EYES+30, QUAKE=RETURN+60, LOCK=QUAKE+60, RISE=LOCK+40, RELEASE=RISE+8,
            SPIRAL=RISE+20, ALIGN=SPIRAL+18, DIVE=ALIGN+20, IMPACT=DIVE+12,
            OPEN=IMPACT+7, STARE=IMPACT+22, BELLOW=IMPACT+32;
    public static double descent(double t){
        double u=ramp(t,DROP,DARK);
        return u*u*u;
    }
    // intro_roar.ogg is 252000 samples at 48 kHz. The last ten ticks are silent recovery.
    public static final int INTRO_VOICE_TICKS=105, RECOVERY_TICKS=10, END=BELLOW+INTRO_VOICE_TICKS+RECOVERY_TICKS;
    public static final int CLEAR=BELLOW+10;
    // The chest coils briefly during the reversal.
    public static float threat(double t){return (float)pulse(t,ALIGN-4,ALIGN+10,DIVE-3,DIVE+5);}
    public static double impactKick(double age){
        if(age<0 || age>=14)return 0;
        return (1-ease(age,8,14))*Math.exp(-age*.245)*Math.sin(1.36*age+.64);
    }
    // Bleed off the last roll before the wings spread. Keep the legs tucked until touchdown.
    public static double revolution(double t){
        double u=ramp(t,RISE,ALIGN);
        return u*(1.35+u*(.30-.65*u));
    }
    public static float streamlined(double t){
        return 1-plant(t);
    }
    public static float verticalPitch(double t){
        return (float)(90-180*ease(t,ALIGN,DIVE)+90*ease(t,IMPACT-3,IMPACT));
    }
    public static double wake(double t){return pulse(t,DIVE,DIVE+2,IMPACT-2,IMPACT);}

    public static double ascent(double t){
        double u=ramp(t,RISE,SPIRAL);
        return 1-Math.pow(1-u,4);
    }
    // One attack, one sustained exhalation. The jaw never reopens on the decay.
    private static final float[] LONG_VOICE={-5,0,-2,.32f,0,1,7,.98f,22,.92f,44,.89f,
            62,.86f,82,.82f,96,.77f,102,.71f,INTRO_VOICE_TICKS,.56f,INTRO_VOICE_TICKS+8,0};
    private static final float[] SHOCK={-5,0,-2,.32f,0,1,5,.99f,12,.92f,18,.81f,
            24,.67f,30,.39f,36,.15f,42,0};
    private static final float[] SHORT_VOICE={-4,0,-2,.31f,0,1,5,.94f,11,.67f,16,.8f,
            22,.55f,29,.32f,37,.05f,39,0};
    public static float voice(float age,boolean intro){
        return sample(age,intro?LONG_VOICE:SHORT_VOICE);
    }
    private static float sample(float age,float[] keys){
        if(age<keys[0] || age>=keys[keys.length-2])return 0;
        for(int i=2;i<keys.length;i+=2)if(age<=keys[i])
            return keys[i-1]+(keys[i+1]-keys[i-1])*(float)ease(age,keys[i-2],keys[i]);
        return 0;
    }
    public static double eyes(double t){return ease(t,OPEN,STARE);}
    public static double cloud(double t){
        return t<IMPACT?0:(1-.28*ease(t,STARE,BELLOW))*(1-ease(t,BELLOW,CLEAR));
    }
    public static final int PRESSURE_END=42, ATTACK_END=39;
    public static double pressure(double dot,double distance,double age,boolean entrance){
        int duration=entrance?PRESSURE_END:ATTACK_END;
        if(age<0 || age>=duration || distance>128)return 0;
        double strength=sample((float)age,entrance?SHOCK:SHORT_VOICE);
        double envelope=(.29+.71*strength)*(1-ease(age,duration-12,duration));
        return ease(dot,.67,.937)*(1-ease(distance,75,128))*envelope;
    }
    public static double plunge(double t){
        // The wing flare changes the pose without killing the speed of the last few metres.
        double u=ramp(t,DIVE,IMPACT);
        return u*(.69+.31*u);
    }
    public static float crouch(double t){
        return (float)pulse(t,IMPACT-3,IMPACT,OPEN+6,BELLOW+19);
    }
    public static float landingLook(double t){
        double age=t-BELLOW;
        return (float)(.28+.41*crouch(t)+.028*pulse(t,IMPACT,IMPACT+2,IMPACT+3,OPEN)
                -.42*pulse(age,-6,2,8,27)+.056*pulse(age,23,32,33,49)
                -.31*resonance(age)+.044*pulse(age,INTRO_VOICE_TICKS-1,INTRO_VOICE_TICKS+5,INTRO_VOICE_TICKS+5,END-BELLOW));
    }
    // The first thrust opens into one sustained call. The neck leads the chest
    // through a shallow arc, without closing the jaw between the loud harmonics.
    public static float resonance(double age){
        return (float)(pulse(age,8,28,INTRO_VOICE_TICKS-4,INTRO_VOICE_TICKS+5)
                *(.82+.12*Math.sin((age-33)*.116)+.06*Math.sin((age-8)*.29)));
    }
    public static double pulse(double t,double start,double peak,double fall,double end){
        return ease(t,start,peak)*(1-ease(t,fall,end));
    }
    public static float fold(double t){return (float)(1-ease(t,ALIGN,ALIGN+9));}
    public static float flare(double t){return (float)pulse(t,IMPACT-4,IMPACT-.5,IMPACT+1,IMPACT+9);}
    public static float plant(double t){return (float)ease(t,IMPACT-3,IMPACT);}
    public static float settle(double t){
        return (float)((.8*crouch(t)+.32*pulse(t,IMPACT-.5,IMPACT+2,IMPACT+3,IMPACT+10))
                +.10*pulse(t,IMPACT+9,IMPACT+12,IMPACT+12,IMPACT+16));
    }
    public static double veilOut(double t){
        return t<RETURN?0:1-ease(t,RETURN,RETURN+18);
    }
    public static float cinemaBars(double t){
        if(t<RETURN)return .093f*(float)ease(t,0,16);
        if(t<RETURN+16)return .093f*(float)(1-ease(t,RETURN,RETURN+16));
        if(t>=LOCK && t<RELEASE+26)return .082f*(float)pulse(t,LOCK,LOCK+16,RELEASE+4,RELEASE+26);
        return 0;
    }
    public static double omen(double t){
        return pulse(t,RETURN,QUAKE+10,RISE+2,RISE+18);
    }
    public static double implode(double t){
        return pulse(t,RISE-12,RISE-1,RISE,RISE+4);
    }
    public static double eruption(double t){
        return t<RISE+2||t>SPIRAL+12?0:pulse(t,RISE+2,RISE+6,RISE+9,SPIRAL+12);
    }
    public static double spiralRadius(double t){
        return 7.5*pulse(t,RISE+4,SPIRAL,SPIRAL+3,ALIGN);
    }
    public static double inhaleCharge(double t){
        return pulse(t,BELLOW-20,BELLOW-3,BELLOW,BELLOW+4);
    }
    public static double roarBlast(double t){
        return t<BELLOW||t>BELLOW+24?0:ease(t,BELLOW,BELLOW+2)*(1-ease(t,BELLOW+6,BELLOW+24));
    }
    // Follow the reverse of the landing gaze to a point over the outer void.
    // Both ends derive it from the existing packet, including on a mid-scene join.
    public static Vec3 offshore(Vec3 ground,float yaw){
        double a=Math.toRadians(yaw),dx=Math.sin(a),dz=-Math.cos(a);
        double along=ground.x*dx+ground.z*dz;
        double distance=Math.sqrt(Math.max(0,along*along+116*116-ground.horizontalDistanceSqr()))-along;
        return ground.add(dx*distance,0,dz*distance);
    }
    public static double inbound(double t){
        // Clear the island at altitude before moving inland. Stop over the crater before diving.
        return ease(t,SPIRAL-7,ALIGN+8);
    }
    public static boolean free(double t) { return (t>=RETURN && t<LOCK) || t>=RELEASE; }
    public static double ramp(double t,double a,double b) { return Math.min(1,Math.max(0,(t-a)/(b-a))); }
    public static double ease(double t,double a,double b) {
        double u=ramp(t,a,b);
        return u*u*(3-2*u);
    }
}
