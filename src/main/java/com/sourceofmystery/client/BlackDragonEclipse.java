package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sourceofmystery.entity.LegendaryBlackDragon;
import com.sourceofmystery.cinematic.BlackDragonCast;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.ease;

/** Local geometry only. The server sends the actual clipped endpoint relative to the dragon. */
final class BlackDragonEclipse {
    private BlackDragonEclipse() {}
    private static final int SIDES=20;
    private static final Vec3 UP=new Vec3(0,1,0), EAST=new Vec3(1,0,0);
    private static final Vec3[][] BALL=new Vec3[13][SIDES];
    static {
        for(int i=0;i<BALL.length;i++){
            double a=Math.PI*(i/12.0-.5);
            for(int j=0;j<SIDES;j++){
                double b=2*Math.PI*j/SIDES;
                BALL[i][j]=new Vec3(Math.cos(a)*Math.cos(b),Math.sin(a),Math.cos(a)*Math.sin(b));
            }
        }
    }
    static void render(LegendaryBlackDragon dragon,float t,BlackDragonCast cast,PoseStack ps,MultiBufferSource buffers){
        if(t<0||t>=260)return;
        Matrix4f m=ps.last().pose();
        Vec3 mouth=cast.lips;
        Vec3 end=dragon.beamEnd();
        double charge=ease(t,0,195),drop=ease(t,180,200);
        double radius=(.28+3.55*charge)*(1-.90*ease(t,184,200))*(1-ease(t,255,260));
        Vec3 center=mouth.add(0,(radius+.48)*(1-drop),0);
        VertexConsumer dark=OutsiderShaderCompat.translucentGlow(buffers);
        for(int i=0;i<12;i++)for(int j=0;j<SIDES;j++){
            int k=(j+1)%SIDES;
            point(dark,m,center,BALL[i][j],radius,0x060307,255);
            point(dark,m,center,BALL[i][k],radius,0x060307,255);
            point(dark,m,center,BALL[i+1][k],radius,0x060307,255);
            point(dark,m,center,BALL[i+1][j],radius,0x060307,255);
        }
        if(t<200){
            for(int i=0;i<54;i++){
                double u=(t/31.0+EffectGeometry.hash(dragon.getId(),i))%1;
                double a=i*2.4+t*.09+u*2.9;
                double h=EffectGeometry.hash(47,i)*1.94-.97;
                double r=Math.sqrt(1-h*h);
                Vec3 dir=new Vec3(r*Math.cos(a),h,r*Math.sin(a));
                Vec3 tip=center.add(dir.scale(radius+14*(1-u)*(1-u)));
                Vec3 tail=tip.add(dir.scale(.48+1.4*(1-u))).add(-dir.z*.8,0,dir.x*.8);
                tube(dark,m,tip,tail,.10+.12*u,0x090408,240,4);
            }
        }
        VertexConsumer glow=OutsiderShaderCompat.glow(buffers,RenderType.lightning());
        for(int i=0;i<3;i++){
            double a=t*.044*(i==1?-1:1)+i*2.1;
            Vec3 x=new Vec3(Math.cos(a),0,Math.sin(a));
            Vec3 y=x.cross(UP).scale(.45).add(UP.scale(.893));
            Vec3 prev=center.add(x.scale(radius*1.06));
            for(int j=1;j<=24;j++){
                double k=j*Math.PI/12;
                Vec3 next=center.add(x.scale(radius*1.06*Math.cos(k))).add(y.scale(radius*1.06*Math.sin(k)));
                tube(glow,m,prev,next,.035+.04*charge,0xc41008,160,3);
                prev=next;
            }
        }
        if(t<180||end.lengthSqr()<.01)return;
        if(t<200){
            Vec3 start=mouth.lerp(end,1-ease(t,191,199));
            if(t>191)tube(glow,m,start,end,.075,0xff3822,210,6);
            // The horizontal cross at the contact point stays visible from the line of fire.
            tube(glow,m,end.add(-1,0,0),end.add(1,0,0),.09,0xff3210,220,5);
            tube(glow,m,end.add(0,0,-1),end.add(0,0,1),.09,0xff3210,220,5);
        }else{
            Vec3 jet=mouth.lerp(end,Math.min(1,2.65/Math.max(.01,end.distanceTo(mouth))));
            double flare=.92+.06*Math.sin(t*2);
            tube(glow,m,mouth,jet,.24,flare,0xcf0603,80,12);
            tube(glow,m,mouth,jet,.22,.59,0xff1d07,165,12);
            tube(glow,m,jet,end,flare,0xcf0603,80,12);
            tube(glow,m,jet,end,.59,0xff1d07,165,12);
            tube(glow,m,mouth,end,.20,0xffb88e,235,8);
        }
    }
    private static void tube(VertexConsumer out,Matrix4f mat,Vec3 a,Vec3 b,double r,int rgb,int alpha,int sides){
        tube(out,mat,a,b,r,r,rgb,alpha,sides);
    }
    private static void tube(VertexConsumer out,Matrix4f mat,Vec3 a,Vec3 b,double r,double endRadius,int rgb,int alpha,int sides){
        Vec3 dir=b.subtract(a).normalize();
        Vec3 x=dir.cross(Math.abs(dir.y)>.98?EAST:UP).normalize(),y=dir.cross(x);
        Vec3 u=x;
        for(int j=1;j<=sides;j++){
            double k=j*2*Math.PI/sides;
            Vec3 v=x.scale(Math.cos(k)).add(y.scale(Math.sin(k)));
            point(out,mat,a,u,r,rgb,alpha);point(out,mat,a,v,r,rgb,alpha);
            point(out,mat,b,v,endRadius,rgb,alpha);point(out,mat,b,u,endRadius,rgb,alpha);
            u=v;
        }
    }
    private static void point(VertexConsumer out,Matrix4f mat,Vec3 origin,Vec3 unit,double radius,int rgb,int alpha){
        out.vertex(mat,(float)(origin.x+radius*unit.x),(float)(origin.y+radius*unit.y),(float)(origin.z+radius*unit.z))
                .color(rgb>>16,(rgb>>8)&255,rgb&255,alpha).endVertex();
    }
}
