package com.sourceofmystery.cinematic;

import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;
import static java.lang.Math.*;

/** Angular springs in the entry's flight plane. Sample a fixed clock so a late
 * observer, the depth pass and a high-FPS client all see the same trailing pose. */
public final class BlackDragonEntranceMotion {
    private BlackDragonEntranceMotion(){}
    private static final int STEPS=8, COUNT=(IMPACT+32-RISE)*STEPS+1;
    private static final int HIP=0, LINKS=BlackDragonTurn.LINKS;
    private static final float[][] pitch=new float[LINKS+1][COUNT], yaw=new float[LINKS+1][COUNT];

    static {
        double[] v=new double[LINKS+1], w=new double[LINKS+1];
        for(float[] link:pitch)link[0]=(float)toRadians(verticalPitch(RISE));
        for(int k=1;k<COUNT;k++){
            double t=RISE+k/(double)STEPS;
            double roll=toRadians(1080*(revolution(t)-1));
            double rollSpeed=toRadians(1080*(revolution(t)-revolution(t-1)));
            double turning=toRadians(verticalPitch(t-1)-verticalPitch(t));
            // Countersteer while the chest pitches over, unload when the dive straightens.
            double steer=.30*rollSpeed*cos(roll*.5)*pulse(t,RISE,RISE+5,ALIGN-5,ALIGN)
                    -.43*pulse(t,SPIRAL-4,ALIGN-2,ALIGN+1,ALIGN+11)
                    +1.66*turning-.26*pulse(t,DIVE-5,DIVE+3,IMPACT-4,IMPACT+5);
            for(int j=0;j<=LINKS;j++){
                double u=j/(double)LINKS;
                double freq=j==HIP?1.15:3.65-1.13*u;
                double damping=j==HIP?.84:.78;
                double p=j==HIP?toRadians(verticalPitch(t)):pitch[j-1][k];
                double y=j==HIP?steer:yaw[j-1][k];
                if(j>0){
                    // Lateral slip grows towards the free end. Keep it off the ground after contact.
                    y+=.043*sin((t-RISE)*.251-j*.20)*pulse(t,RISE,RISE+6,IMPACT,IMPACT+13);
                    p-=.014*pulse(t,IMPACT-3,IMPACT,IMPACT+3,IMPACT+11);
                }
                double h=pitch[j][k-1], a=yaw[j][k-1];
                v[j]+=(freq*freq*(p-h)-2*damping*freq*v[j])/STEPS;
                w[j]+=(freq*freq*(y-a)-2*damping*freq*w[j])/STEPS;
                pitch[j][k]=(float)(h+v[j]/STEPS);
                yaw[j][k]=(float)(a+w[j]/STEPS);
            }
        }
    }

    private static float sample(float[] a,float t){
        float at=max(0,min(COUNT-1,(t-RISE)*STEPS));
        int i=min(COUNT-2,(int)at);
        return a[i]+(a[i+1]-a[i])*(at-i);
    }
    public static float hipYaw(float t){return sample(yaw[HIP],t);}
    public static float hipPitch(float t){return sample(pitch[HIP],t)-(float)toRadians(verticalPitch(t));}
    public static float tailYaw(float t,int link){return sample(yaw[link+1],t);}
    public static float tailLag(float t,int link){
        return sample(pitch[link+1],t)-(float)toRadians(verticalPitch(t));
    }
}
