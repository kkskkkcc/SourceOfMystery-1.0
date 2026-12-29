package com.sourceofmystery.client;

/** Stateless per-entity performance. Slots correspond to the local PMX vertex table. */
final class DragonSoulFace {
    static final int CHANNELS=22;
    final float[] weights=new float[CHANNELS];
    float yaw,tilt,nod;
    private static float unit(float x){return Math.min(1,Math.max(0,x));}
    private static float ease(float x){float u=unit(x);return u*u*(3-2*u);}
    private static float beat(float t,float a,float b,float c,float d){
        return ease((t-a)/(b-a))*(1-ease((t-c)/(d-c)));
    }
    void solve(float time,int seed,float focus,float pain,float blink,float speech,float width,float brow,float challenge){
        float t=(time+(seed&31)*11)%241;
        float idle=(1-focus)*(1-pain);
        float aside=beat(t,12,14,33,36)-.88f*beat(t,116,118,133,137);
        float follow=beat(t,14,25,32,44)-.88f*beat(t,118,128,135,145);
        float lift=beat(t,19,26,40,58)*idle;
        float smirk=Math.max(beat(t,30,45,56,80)*idle,challenge*(1-pain));
        float narrow=beat(t,86,95,105,118)+.74f*beat(t,168,186,201,213);
        float alert=beat(t,136,140,147,161)*idle;
        float accent=unit(Math.abs(brow)*4.5f);
        float intensity=unit(.52f+.39f*focus+.38f*narrow+.2f*accent-.24f*lift-.25f*alert);
        float close=Math.max(ease((blink-.31f)/.66f),ease(pain));
        float extra=beat(t,149,150.65f,151.2f,154.2f);
        float[] v=weights;
        v[0]=Math.max(close,extra);
        v[1]=Math.max(close,beat(t,149.22f,150.72f,151.42f,154.55f));
        float open=1-Math.max(v[0],v[1]);
        v[2]=intensity*open;
        v[3]=(.055f+.23f*narrow+.13f*accent)*open;
        v[4]=(.34f*alert+.11f*lift+.15f*speech)*open;
        v[5]=(.06f+.28f*focus+.13f*narrow)*open;
        v[6]=(aside-.39f*follow)*idle*open;
        v[7]=(.48f*alert-.62f*beat(t,78,81,92,94))*idle*open;
        v[8]=intensity*(1-.9f*lift)*(1-pain);
        v[9]=intensity*(1-.62f*smirk)*(1-pain);
        v[10]=.55f*lift+.17f*speech+.14f*alert;
        v[11]=.28f*smirk+.2f*alert;
        // Preserve the authored syllable envelope. Width selects spread vs rounded vowels.
        float round=1-ease((width-.14f)/.62f);
        float wide=ease((speech-.19f)/.48f);
        float jaw=speech*(1-pain);
        v[12]=jaw*wide*(1-round);
        v[13]=jaw*(1-wide)*(1-round)*.6f+.31f*pain;
        v[14]=jaw*(1-wide)*round;
        v[15]=jaw*(1-wide)*(1-round)*.4f;
        v[16]=jaw*wide*round;
        v[17]=(.83f*smirk+.12f*lift)*(1-.72f*speech);
        v[18]=(.28f*smirk+.1f*alert)*(1-speech);
        v[19]=(.15f+.28f*intensity)*(1-smirk)*(1-speech);
        v[20]=.7f*pain;
        v[21]=.39f*intensity;
        yaw=-4.8f*follow*idle;
        tilt=(2.9f*lift-2.3f*smirk-1.3f*alert)*idle;
        nod=1.7f*alert-2.35f*narrow-1.2f*speech;
    }
}