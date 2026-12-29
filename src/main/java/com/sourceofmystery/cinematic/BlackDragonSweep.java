package com.sourceofmystery.cinematic;

import com.sourceofmystery.entity.LegendaryBlackDragon;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import static java.lang.Math.*;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;

/** Prime's tail pivots in bind space. Both the visible chain and its swept
 * collision capsules use the same bearings, lengths and travelling delay. */
public final class BlackDragonSweep {
    private BlackDragonSweep(){}
    private static final double[][] JOINTS={
        {-1.760,0,4.890},{-3.497,0,4.126},{-5.198,-.068,3.173},{-6.876,-.169,2.032},
        {-8.498,-.299,.929},{-10.084,-.552,-.086},{-11.989,-1.143,-1.229},
        {-13.634,-2.195,-2.088},{-15.050,-3.952,-2.577},{-16.217,-5.970,-2.822},
        {-16.696,-8.053,-3.038},{-16.552,-10.108,-3.162},{-15.747,-12.120,-3.246},
        {-14.711,-13.643,-3.308},{-13.374,-15.097,-3.344},{-11.518,-16.359,-3.369},
        {-9.678,-16.948,-3.336},{-7.70,-17.02,-3.14}
    };
    public static final int COUNT=17;
    public static final int RADIUS=16;
    /** A horizontal capsule with independent vertical reach. This keeps a
     * low shock wave from hitting someone sixteen blocks above the stroke. */
    public static boolean band(Vec3 a,Vec3 b,AABB box,double radius,double below,double above){
        double x=(box.minX+box.maxX)*.5,z=(box.minZ+box.maxZ)*.5;
        double dx=b.x-a.x,dz=b.z-a.z,d2=dx*dx+dz*dz;
        double u=d2<1e-8?0:max(0,min(1,((x-a.x)*dx+(z-a.z)*dz)/d2));
        double y=a.y+(b.y-a.y)*u;
        if(box.maxY<y-below || box.minY>y+above)return false;
        double px=max(0,abs(x-a.x-u*dx)-(box.maxX-box.minX)*.5);
        double pz=max(0,abs(z-a.z-u*dz)-(box.maxZ-box.minZ)*.5);
        return px*px+pz*pz<=radius*radius;
    }
    public static final int START=39, END_SWEEP=57;
    private static final double[] LENGTH=new double[COUNT];
    private static final Quaternionf[] REST=new Quaternionf[COUNT];
    static {
        for(int i=0;i<COUNT;i++){
            double[] a=JOINTS[i],b=JOINTS[i+1];
            double x=b[0]-a[0],y=b[1]-a[1],z=b[2]-a[2],r=hypot(x,y);
            LENGTH[i]=hypot(r,z)*LegendaryBlackDragon.SCALE;
            REST[i]=new Quaternionf().rotationY((float)-atan2(z,r)).rotateZ((float)atan2(y,-x));
        }
    }
    public static float load(float t){return (float)pulse(t,0,26,59,82);}
    // The root leads by four ticks. A slight residual curl keeps the tip trailing.
    private static double bearing(int i,double t){
        double clock=t-i*.34;
        double wave=ease(clock,START,52);
        // A shallow S at full extension. The heavy root never swings as far as the whip tip.
        double bow=.40*Math.sin(i*.33-.52)*(.73+.27*Math.cos(t*.19));
        return (-1.35+2.74*wave)*(.68+.32*ease(i,0,5))+bow-.32*ease(i,11,17)
                +.15*pulse(clock,50,54,57,64);
    }
    private static double elevation(int i,double t){
        return (i<4?-.345:i<8?-.045:0)+.055*pulse(t-i*.25,7,26,31,39);
    }
    private static Quaternionf absolute(Quaternionf q,int i,float t){
        return q.rotationZ((float)-bearing(i,t)).rotateY((float)elevation(i,t)).mul(REST[i]);
    }
    public static void local(Quaternionf out,Quaternionf scratch,int i,float t){
        absolute(out,i,t);
        if(i>0)out.premul(absolute(scratch,i-1,t).conjugate());
    }
    public static Vec3[] chain(Vec3 origin,float yaw,double t){
        Vec3 d=LegendaryBlackDragon.forward(yaw),side=new Vec3(d.z,0,-d.x);
        Vec3[] points=new Vec3[COUNT+1];
        double s=LegendaryBlackDragon.SCALE;
        points[0]=origin.add(d.scale(-1.76*s)).add(0,(4.89-.91)*s,0);
        for(int i=0;i<COUNT;i++){
            double a=bearing(i,t),v=elevation(i,t),r=LENGTH[i]*cos(v);
            points[i+1]=points[i].add(d.scale(-r*cos(a))).add(side.scale(r*sin(a))).add(0,LENGTH[i]*sin(v),0);
        }
        return points;
    }
    public static boolean touches(Vec3[] chain,AABB box){
        for(int i=1;i<COUNT;i++){
            if(band(chain[i],chain[i+1],box,RADIUS,8,5))return true;
        }
        return false;
    }
}
