package com.sourceofmystery.client;

/** Inertial follow-through in the moving shoulder and pelvis frames.
 * State belongs to one entity and survives every attack/guard transition.
 * Time is in game ticks, distances in model sixteenths, angles in degrees. */
final class SoulInertia {
    // Four links per side of the mantle, seven along the tail.
    static final int TAIL=24, SIZE=38;
    final float[] angles=new float[SIZE];
    private final float[] rate=new float[SIZE];
    private float last=Float.NaN, pelvis, shoulder, lean, bank, x, y, z;
    private float worldTurn, travel, strafe, climb, yaw, pitch, roll, drive, sway, heave, spin;
    private float previousYaw=Float.NaN;

    void travel(float facing,float lateral,float vertical,float forward){
        if(Float.isFinite(previousYaw))worldTurn=degrees(facing-previousYaw);
        previousYaw=facing;
        travel=limit(forward,6);strafe=limit(lateral,6);climb=limit(vertical,6);
    }

    private static float limit(float v,float maximum){return Math.max(-maximum,Math.min(maximum,v));}
    private static float degrees(float v){return v-360*Math.round(v/360);}
    private void spring(int i,float target,float omega,float damping,float dt){
        float acceleration=omega*(omega*(target-angles[i])-2*damping*rate[i]);
        rate[i]+=acceleration*dt;
        angles[i]+=rate[i]*dt;
    }

    void update(float time,float hipYaw,float chestYaw,float bend,float bankAngle,
                float right,float high,float forward){
        float dt=time-last;
        if(dt==0)return; // shadow, outline and other passes share the pose
        if(!(dt>0) || dt>3){
            java.util.Arrays.fill(angles,0);
            java.util.Arrays.fill(rate,0);
            yaw=pitch=roll=drive=sway=heave=spin=0;
        }else{
            float inv=1/Math.max(dt,.001f);
            float turn=limit((degrees(hipYaw-pelvis)+worldTurn)*inv,38);
            float twist=limit((degrees(chestYaw-shoulder)+worldTurn)*inv,40);
            float nod=limit((bend-lean)*inv,20);
            float bankSpeed=limit((bankAngle-bank)*inv,10);
            float dx=limit((right-x)*inv+strafe,6);
            float dy=limit((high-y)*inv+climb,6);
            float dz=limit((forward-z)*inv+travel,6);
            // Bounded substeps keep spring response stable even on slow clients.
            int steps=(int)Math.ceil(dt*8);
            float h=dt/steps,filter=1-(float)Math.exp(-h*1.8f);
            for(int k=0;k<steps;k++){
                yaw+=(twist-yaw)*filter;spin+=(turn-spin)*filter;
                pitch+=(nod-pitch)*filter;roll+=(bankSpeed-roll)*filter;
                drive+=(dz-drive)*filter;sway+=(dx-sway)*filter;heave+=(dy-heave)*filter;
                for(int side=0;side<2;side++){
                    int s=side==0?1:-1;
                    // Outside panel flares on a turn. Descent and forward
                    // thrust lift the train, then gravity pulls it back down.
                    float lift=limit(1.9f*drive-2.7f*heave-.48f*pitch+.25f*Math.abs(yaw)-s*.26f*yaw,13);
                    float drag=limit(-.62f*yaw-2*sway,14);
                    float fan=limit(-roll-1.8f*sway+s*(.31f*Math.abs(spin)+.85f*drive),11);
                    for(int i=0;i<4;i++){
                        int j=side*12+i*3;
                        float w=1.26f-.17f*i;
                        spring(j,-lift,w,.66f,h);
                        spring(j+1,drag,w,.69f,h);
                        spring(j+2,fan,w,.68f,h);
                        lift=-angles[j]*.76f;
                        drag=angles[j+1]*.76f;
                        fan=angles[j+2]*.72f;
                    }
                }
                // The massive root resists angular acceleration. Transfer its
                // curvature toward the lighter tip with a delayed rebound.
                float lateral=limit(-.42f*spin-.16f*yaw-1.5f*sway,8.5f);
                float vertical=Math.min(2.8f,limit(-1.9f*drive+1.45f*heave+.22f*pitch-.07f*Math.abs(spin),6.5f));
                for(int i=0;i<7;i++){
                    int j=TAIL+2*i;
                    float w=1.25f-.075f*i;
                    spring(j,vertical,w,.68f,h);
                    spring(j+1,lateral,w,.68f,h);
                    vertical=limit(.92f*angles[j]-.17f*rate[j],7);
                    lateral=limit(.94f*angles[j+1]-.14f*rate[j+1],9);
                }
            }
        }
        last=time;pelvis=hipYaw;shoulder=chestYaw;lean=bend;bank=bankAngle;
        x=right;y=high;z=forward;worldTurn=0;
    }
}
