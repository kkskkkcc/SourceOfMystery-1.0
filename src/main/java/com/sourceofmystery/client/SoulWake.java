package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.sourceofmystery.entity.DragonSoulBoss;
import com.sourceofmystery.entity.SoulStrike;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** World-space trail history. Only the main pass advances it. */
final class SoulWake extends RenderType {
    private SoulWake(){super("som_lance",DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,256,false,false,()->{},()->{});}
    // All layers test the scene depth. No ribbon occludes its own soft fringe.
    private static final RenderType LIGHT=RenderType.create("som_lance_wake",DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,65536,false,false,CompositeState.builder()
            .setShaderState(RENDERTYPE_LIGHTNING_SHADER).setTransparencyState(LIGHTNING_TRANSPARENCY)
            .setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    private static final WeakHashMap<Entity,SoulWake> history=new WeakHashMap<>();
    private static final int N=48;
    private final Vec3[] ends=new Vec3[N],roots=new Vec3[N];
    private final float[] ages=new float[N];
    private int head,count;
    private float last=-100;
    private static final int ICE=0xf2e8ff,ORCHID=0xb372ff,VIOLET=0x6730e8;
    private static final Vec3 UP=new Vec3(0,1,0);

    private static float clamp(double f){return (float)Math.max(0,Math.min(f,1));}
    private static float pulse(float t,float attack,float release){
        return clamp((t+attack)/attack)*clamp((release-t)/release);
    }
    private static Vec3 point(Matrix4f local,float z){
        var v=local.transformPosition(0,0,z,new Vector3f());
        return new Vec3(v.x,v.y,v.z);
    }
    static void draw(DragonSoulBoss actor,DragonSoulSkin skin,Matrix4f view,MultiBufferSource buffers,float partial){
        String key=actor.soulAction();
        if(key==null||!skin.usesMotionPlayer()||OutsiderShaderCompat.shadowPass())return;
        float now=actor.tickCount+partial,t=now-actor.soulActionStart();
        boolean sweep=key.startsWith("slash"),stab=key.startsWith("thrust");
        boolean foot=key.equals("kick"),magic=key.equals("magic"),palm=magic||key.startsWith("grab");
        int hit=switch(key){
            case "cleave"->17;case "thrust"->SoulStrike.PIERCE;case "slash"->SoulStrike.SWEEP;
            case "slash_fast"->SoulStrike.CHAIN_SWEEP;
            case "kick","grab"->12;case "grab_throw"->5;
            case "cleave_fast","thrust_fast","grab_fast"->SoulStrike.QUICK;
            case "spear_throw"->15;case "spear_catch"->3;
            case "magic"->16+4*Mth.clamp(Math.round((t-16)/4),0,4);
            case "ultimate"->nearestBeat(t);
            default->-100;
        };
        float dt=t-hit;
        var wake=history.computeIfAbsent(actor,k->new SoulWake());
        if(hit<0||dt< -12||dt>11){
            if(now-wake.last>4)return;
        }
        var out=buffers.getBuffer(LIGHT);
        Vec3 pos=actor.getPosition(partial);
        float yaw=Mth.rotLerp(partial,actor.yBodyRotO,actor.yBodyRot)*Mth.DEG_TO_RAD;
        Vec3 forward=new Vec3(-Mth.sin(yaw),0,Mth.cos(yaw));
        Vec3 side=new Vec3(-forward.z,0,forward.x);
        Vec3 center=new Vec3(0,1.48,0);
        boolean blade=!foot&&!palm;
        boolean visible=!blade||skin.spear!=null && skin.spear.getScaleX()>.25f && !skin.spear.isHidden();
        if(visible&&hit>=0&&dt>=-(sweep?5:3.5f)&&dt<=(sweep?5:magic?1.65f:3.1f)){
            Matrix4f inv=new Matrix4f(view).invert();
            Vec3 tip,heel;
            if(blade){
                inv.mul(skin.gripFrame);
                tip=point(inv,-36.25f/16);heel=point(inv,-21f/16);
            }else{
                inv.mul(skin.effectFrame);
                tip=point(inv,0);heel=tip.lerp(center,.4);
            }
            wake.add(now,pos.add(tip),pos.add(heel));
            if(sweep){
                float f=pulse(dt,5,5);
                shock(out,view,tip,tip.subtract(heel).normalize(),dt,f,.61);
            }else{
                float a=pulse(dt,2.6f,3.5f);
                Vec3 dir=tip.subtract(heel).normalize();
                if(stab||magic||foot)dir=forward;
                shock(out,view,tip,dir,dt,a,stab?.43:magic?.39:foot?.67:.52);
                flecks(out,view,tip,dir,dt,a,foot||palm?8:14);
            }
        }
        wake.ribbon(out,view,pos,now,sweep?4.4f:stab?2.25f:3.1f);
        if(sweep&&dt>=-11&&dt<9){
            double progress=clamp((dt+3.5)/7);
            float fade=clamp((9-dt)/5);
            // The inner wake lags the cutting edge; vary height as well as
            // radius so the crescent is visible from a player's eye height.
            for(int lane=0;lane<3;lane++){
                int steps=lane==0?62:38;
                double outer=SoulStrike.REACH-lane*.83;
                for(int i=0;i<steps;i++){
                    double a=(double)i/steps,b=(i+1.)/steps;
                    float F=band(a,progress,dt)*fade,G=band(b,progress,dt)*fade;
                    if(F+G<=.001)continue;
                    Vec3 va=arc(forward,side,a),vb=arc(forward,side,b);
                    Vec3 p=center.add(va.scale(outer)).add(0,.61-1.09*a+.2*lane+.13*Math.sin(a*9+lane),0);
                    Vec3 q=center.add(vb.scale(outer)).add(0,.61-1.09*b+.2*lane+.13*Math.sin(b*9+lane),0);
                    double w=lane==0?1.48:.53;
                    Vec3 xp=va.scale(-w).add(0,.78*w,0),xq=vb.scale(-w).add(0,.78*w,0);
                    float f=F*(lane==0?.59f:.30f),g=G*(lane==0?.59f:.30f);
                    quad(out,view,p,q,q.add(xq.scale(G)),p.add(xp.scale(F)),VIOLET,f,g,0,0);
                    quad(out,view,p,q,q.add(xq.scale(.48*G)),p.add(xp.scale(.48*F)),ORCHID,f,g,0,0);
                    quad(out,view,p,q,q.add(xq.scale(-.21*G)),p.add(xp.scale(-.21*F)),ORCHID,f*.83f,g*.83f,0,0);
                    quad(out,view,p,q,q.add(xq.scale(.115*G)),p.add(xp.scale(.115*F)),0xffe3be,f,g,.1f*g,.1f*f);
                    if(lane==0&&dt>=-3.5&&i%3==0){
                        double d=(progress-a)*2;
                        Vec3 slash=p.add(va.scale(.08+Math.sin(i)*.11)).add(0,.28+.28*Math.cos(i),0);
                        Vec3 drift=slash.add(va.scale(.34+d)).add(0,Math.sin(i)*.62,0);
                        quad(out,view,slash,drift,drift.add(0,.006,0),slash.add(0,.08*F,0),ICE,F,0,0,F);
                    }
                }
            }
            if(dt>=-3.5f){
                Vec3 axis=arc(forward,side,progress);
                flecks(out,view,center.add(axis.scale(5.91)),axis,dt,pulse(dt,4,7),19);
            }
        }
        if(stab&&dt>=-2&&dt<=4){
            float strength=pulse(dt,2,4);
            Vec3 end=center.add(forward.scale(2.35+1.25*clamp((dt+2)/2)));
            for(int i=0;i<4;i++){
                Vec3 v=(i%2==0?UP:side).scale(i<2?.12:-.12);
                Vec3 begin=center.add(forward.scale(1.08));
                quad(out,view,begin,end,end.add(v.scale(.12)),begin.add(v),ORCHID,.05f,strength,0,0);
            }
            // Two tapering counter-lit curls around a very narrow thrust.
            for(int j=0;j<2;j++){
                Vec3 prev=null,edge=null,core=null;
                float prevFade=0;
                for(int i=0;i<=26;i++){
                    double u=i/26.,theta=j*Math.PI+u*8.4-dt*1.46;
                    double radius=(.37+.11*Math.sin(5*u))*(1-u*u);
                    Vec3 v=side.scale(Math.cos(theta)).add(0,Math.sin(theta),0);
                    Vec3 p=center.lerp(end,u).add(v.scale(radius));
                    float f=strength*clamp(u*6)*clamp((1-u)*9);
                    Vec3 nextEdge=p.add(v.scale(.18*f)),nextCore=p.subtract(v.scale(.058*f));
                    if(prev!=null){
                        quad(out,view,prev,p,nextEdge,edge,ORCHID,prevFade,f,0,0);
                        quad(out,view,prev,p,nextCore,core,ICE,prevFade,f,0,0);
                    }
                    edge=nextEdge;core=nextCore;prevFade=f;
                    prev=p;
                }
            }
            shock(out,view,end.subtract(forward.scale(.28)),forward,dt,strength,.48);
        }
    }
    private static int nearestBeat(float t){
        if(t>=110)return 116;
        int cycle=Mth.clamp((int)((t-10)/20),0,4);
        int start=10+cycle*20;
        return start+(t-start<6.5?3:t-start<13?10:16);
    }
    private static Vec3 arc(Vec3 f,Vec3 s,double u){
        double r=Math.toRadians(SoulStrike.HALF_ANGLE*(1-2*u));
        return f.scale(Math.cos(r)).add(s.scale(Math.sin(r)));
    }
    private static float band(double u,double front,float dt){
        float tell=.18f*clamp((dt+11)/6)*clamp((1-u)*5)*clamp((-2.1-dt)/1.4);
        float x=clamp((front-u+.032)*1.58);
        float edge=(float)Math.pow(Math.max(0,Math.sin(Math.PI*Math.pow(x,.52))),.78);
        return Math.max(tell,edge*clamp((dt+3.7)*2.5));
    }
    static void projectile(Entity actor,Matrix4f view,MultiBufferSource buffers,float partial){
        if(OutsiderShaderCompat.shadowPass())return;
        float time=actor.tickCount+partial;
        var wake=history.computeIfAbsent(actor,k->new SoulWake());
        Vec3 pos=actor.getPosition(partial),v=actor.getDeltaMovement().normalize();
        var out=buffers.getBuffer(LIGHT);
        wake.add(time,pos,pos.add(0,.14,0));
        wake.ribbon(out,view,pos,time,3.25f);
        shock(out,view,v.scale(1.56),v,0,.85f,.35);
    }
    private void add(float t,Vec3 tip,Vec3 heel){
        if(t-last>1.3f||t<last||count>0&&ends[head].distanceToSqr(tip)>15)count=0;
        // Keep the head live at any refresh rate. Decimate history only.
        if(count==0 || t>last && (count==1 || last-ages[(head+N-1)%N]>=.10f)){
            head=(head+1)%N;count=Math.min(N,count+1);
        }
        last=t;
        ends[head]=tip;roots[head]=heel;ages[head]=t;
    }
    private void ribbon(VertexConsumer out,Matrix4f m,Vec3 pos,float time,float life){
        for(int i=0;i<count-1;i++){
            int a=(head+N-i)%N,b=(a+N-1)%N;
            float f=clamp(1-(time-ages[a])/life),g=clamp(1-(time-ages[b])/life);
            if(f<=0)break;
            Vec3 p=ends[a].subtract(pos),q=ends[b].subtract(pos);
            Vec3 r=roots[a].subtract(pos),s=roots[b].subtract(pos);
            quad(out,m,p,q,s,r,VIOLET,.92f*f,.92f*g,0,0);
            quad(out,m,p,q,q.lerp(s,.34*g),p.lerp(r,.34*f),ORCHID,.94f*f,.94f*g,0,0);
            quad(out,m,p,q,q.lerp(s,.065),p.lerp(r,.065),ICE,.88f*f,.88f*g,.22f*g,.22f*f);
        }
    }
    private static void flecks(VertexConsumer out,Matrix4f m,Vec3 tip,Vec3 dir,float t,float f,int count){
        if(f<.04f)return;
        Vec3 x=dir.cross(Math.abs(dir.y)>.92?new Vec3(1,0,0):UP).normalize(),y=dir.cross(x);
        for(int i=0;i<count;i++){
            double theta=2.39996*i;
            Vec3 axis=x.scale(Math.cos(theta)).add(y.scale(Math.sin(theta)));
            double seed=(i*.618034+.5)%1,age=Math.max(0,t+2.4)*.14;
            Vec3 p=tip.add(axis.scale((.25+seed*.55)*(.46+age))).subtract(dir.scale(.06+seed*age*1.26));
            Vec3 h=axis.scale((.035+.064*seed)*f),v=dir.scale((.08+.21*seed)*f);
            quad(out,m,p.add(v),p.add(h),p.subtract(v.scale(1.6)),p.subtract(h),i%3==0?0xffdda1:ORCHID,0,f,.04f,f);
            if(i%4==0)quad(out,m,p.add(h),p.add(v.scale(.22)),p.subtract(h),p.subtract(v.scale(.22)),ICE,.1f,f,.1f,f);
        }
    }
    private static void shock(VertexConsumer out,Matrix4f m,Vec3 tip,Vec3 dir,float t,float f,double size){
        if(f<=0||dir.lengthSqr()<.1)return;
        Vec3 x=dir.cross(Math.abs(dir.y)>.91?new Vec3(1,0,0):UP).normalize(),y=dir.cross(x);
        Vec3 center=tip.subtract(dir.scale(.21+.16*t));
        double radius=size*(.84+.15*t);
        for(int blade=0;blade<3;blade++){
            Vec3 last=null,edge=null;
            float prevFade=0;
            for(int i=0;i<=10;i++){
                double a=blade*2.0944+i*.16+t*.17;
                Vec3 axis=x.scale(Math.cos(a)).add(y.scale(Math.sin(a)));
                Vec3 p=center.add(axis.scale(radius));
                float w=f*(float)Math.sin(i*Math.PI/10);
                Vec3 nextEdge=p.add(axis.scale(-.105*w)).subtract(dir.scale(.17*w));
                if(last!=null){
                    quad(out,m,last,p,nextEdge,edge,ICE,prevFade*.76f,w*.76f,0,0);
                    if(i==4||i==8)quad(out,m,last,p,p.subtract(dir.scale(.92)),last.subtract(dir.scale(.52)),ORCHID,.32f*w,.2f*w,0,0);
                }
                last=p;edge=nextEdge;prevFade=w;
            }
        }
    }
    private static void quad(VertexConsumer out,Matrix4f m,Vec3 a,Vec3 b,Vec3 c,Vec3 d,int color,float i,float j,float k,float l){
        vert(out,m,a,color,i);vert(out,m,b,color,j);vert(out,m,c,color,k);vert(out,m,d,color,l);
    }
    private static void vert(VertexConsumer out,Matrix4f m,Vec3 p,int c,float alpha){
        out.vertex(m,(float)p.x,(float)p.y,(float)p.z).color(c>>16,c>>8&255,c&255,(int)(255*alpha)).endVertex();
    }
}