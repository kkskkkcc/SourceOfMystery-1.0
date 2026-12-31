package com.sourceofmystery.cinematic;

public final class BlackDragonTimeline {
    private BlackDragonTimeline() {}
    public static final int DARK=100, EYES=140, RETURN=170, QUAKE=230, LOCK=290,
            RISE=330, RELEASE=338, SPIRAL=350, DIVE=388, ALIGN=DIVE-20, IMPACT=DIVE+12, OPEN=IMPACT+7, STARE=IMPACT+22, BELLOW=IMPACT+32, END=BELLOW+58;
    public static final int CLEAR=BELLOW+10;
    // The chest coils briefly during the reversal.
    public static float threat(double t){return (float)pulse(t,ALIGN-4,ALIGN+10,DIVE-3,DIVE+5);}
    public static double impactKick(double age){
        if(age<0 || age>=14)return 0;
        return (1-ease(age,8,14))*Math.exp(-age*.245)*Math.sin(1.36*age+.64);
    }
    // Roll about the straightened spine. Only the reversal and contact open the limbs.
    public static double revolution(double t){
        double u=ramp(t,RISE,ALIGN);
        return u*(1.3-.30*u);
    }
    public static float streamlined(double t){
        return (float)(1-ease(t,ALIGN,ALIGN+8)+pulse(t,DIVE-9,DIVE,IMPACT-3,IMPACT));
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
    private static final float[] LONG_VOICE={-5,0,-2,.32f,0,1,5,.99f,12,.92f,18,.81f,
            24,.67f,30,.39f,36,.15f,42,0};
    private static final float[] SHORT_VOICE={-4,0,-2,.31f,0,1,5,.94f,11,.67f,16,.8f,
            22,.55f,29,.32f,37,.05f,39,0};
    public static float voice(float age,boolean intro){
        float[] keys=intro?LONG_VOICE:SHORT_VOICE;
        if(age<keys[0] || age>=keys[keys.length-2])return 0;
        for(int i=2;i<keys.length;i+=2)if(age<=keys[i])
            return keys[i-1]+(keys[i+1]-keys[i-1])*(float)ease(age,keys[i-2],keys[i]);
        return 0;
    }
    public static double eyes(double t){return ease(t,OPEN,STARE);}
    public static double cloud(double t){
        return t<IMPACT?0:(1-.28*ease(t,STARE,BELLOW))*(1-ease(t,BELLOW,CLEAR));
    }
    public static final int ROAR_END=42, ATTACK_END=39;
    public static double pressure(double dot,double distance,double age,boolean entrance){
        int duration=entrance?ROAR_END:ATTACK_END;
        if(age<0 || age>=duration || distance>128)return 0;
        double strength=voice((float)age,entrance);
        double envelope=(.29+.71*strength)*(1-ease(age,duration-12,duration));
        return ease(dot,.67,.937)*(1-ease(distance,75,128))*envelope;
    }
    public static double plunge(double t){
        // The wing flare changes the pose without killing the speed of the last few metres.
        double u=ramp(t,DIVE,IMPACT);
        return u*(.69+.31*u);
    }
    public static double corkscrew(double t){
        // One axial roll. Level the wrists in the final two ticks before impact.
        double u=ramp(t,DIVE,IMPACT-2);
        return u+.13*Math.sin(Math.PI*u);
    }
    public static float crouch(double t){
        return (float)pulse(t,IMPACT-3,IMPACT,OPEN+6,BELLOW+19);
    }
    public static float landingLook(double t){
        double age=t-BELLOW;
        return (float)(.28+.41*crouch(t)+.028*pulse(t,IMPACT,IMPACT+2,IMPACT+3,OPEN)
                -.42*pulse(age,-6,2,8,27)+.056*pulse(age,23,32,33,49));
    }
    public static double pulse(double t,double start,double peak,double fall,double end){
        return ease(t,start,peak)*(1-ease(t,fall,end));
    }
    public static float fold(double t){return (float)pulse(t,DIVE-4,DIVE+1,IMPACT-4,IMPACT-1);}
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
        return 7.5*pulse(t,RISE+4,SPIRAL,ALIGN+8,DIVE+6);
    }
    public static double inhaleCharge(double t){
        return pulse(t,BELLOW-20,BELLOW-3,BELLOW,BELLOW+4);
    }
    public static double roarBlast(double t){
        return t<BELLOW||t>BELLOW+24?0:ease(t,BELLOW,BELLOW+2)*(1-ease(t,BELLOW+6,BELLOW+24));
    }
    public static double titleAlpha(double t){
        return pulse(t,BELLOW+2,BELLOW+10,END-14,END);
    }
    public static boolean free(double t) { return (t>=RETURN && t<LOCK) || t>=RELEASE; }
    public static double ramp(double t,double a,double b) { return Math.min(1,Math.max(0,(t-a)/(b-a))); }
    public static double ease(double t,double a,double b) {
        double u=ramp(t,a,b);
        return u*u*(3-2*u);
    }
}
