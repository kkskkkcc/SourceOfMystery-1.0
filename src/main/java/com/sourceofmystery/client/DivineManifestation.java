package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.*;
import com.sourceofmystery.cinematic.DivineCGTimeline;
import net.minecraft.client.renderer.*;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import static com.sourceofmystery.cinematic.DivineCGTimeline.ramp;
import static java.lang.Math.*;

/** Stage-local luminous geometry. One additive batch, depth-tested against the body and planet. */
final class DivineManifestation extends RenderType {
    private static final RenderType LIGHT=RenderType.create("som_sky_ink",DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,524288,false,false,CompositeState.builder()
            .setShaderState(RENDERTYPE_LIGHTNING_SHADER).setTransparencyState(LIGHTNING_TRANSPARENCY)
            .setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    // Kenney Particle Pack 1.1 (CC0). Queue the textured passes rather than
    // switching the shared vertex buffer for every light in the orbit.
    private enum Fx {
        AURA("light_01"), WAKE("twirl_03"), FLASH("flare_01"), ARC("spark_02"), SEAL("magic_01"),
        NEBULA("light_03"), CURL("twirl_01");
        final net.minecraft.resources.ResourceLocation texture;
        final RenderType type;
        Fx(String name){
            texture=new net.minecraft.resources.ResourceLocation("sourceofmystery","textures/cinematic/divine/"+name+".png");
            type=RenderType.create("som_ascension_"+name,DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,4096,false,false,
                CompositeState.builder().setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                .setTextureState(new TextureStateShard(texture,true,false)).setTransparencyState(LIGHTNING_TRANSPARENCY)
                .setCullState(NO_CULL).setLightmapState(LIGHTMAP).setOverlayState(OVERLAY)
                .setWriteMaskState(COLOR_WRITE).createCompositeState(false));
        }
    }
    static void prepareTextures(net.minecraft.client.renderer.texture.TextureManager textures){
        for(var fx:FX)textures.bindForSetup(fx.texture);
    }
    private static final Fx[] FX=Fx.values();
    private record Sprite(Fx kind,Vec3 center,double radius,double rotation,int color,double alpha){}
    private final java.util.ArrayList<Sprite> sprites=new java.util.ArrayList<>(24);
    private void sprite(Fx kind,Vec3 center,double radius,double rotation,int color,double alpha){
        if(alpha>.008 && radius>.001)sprites.add(new Sprite(kind,center,radius,rotation,color,alpha));
    }
    private void drawSprites(MultiBufferSource.BufferSource b){
        if(sprites.isEmpty())return;
        for(Fx kind:FX){
            VertexConsumer v=null;
            for(Sprite s:sprites){
                if(s.kind!=kind)continue;
                if(v==null)v=b.getBuffer(kind.type);
                Vec3 x=radial(right,up,s.rotation).scale(s.radius);
                Vec3 y=radial(up,right,-s.rotation).scale(s.radius);
                for(int k=0;k<4;k++){
                    int u=(k==1||k==2)?1:0, w=k<2?0:1;
                    Vec3 pt=s.center.add(x.scale(2*u-1)).add(y.scale(1-2*w));
                    v.vertex(matrix,(float)pt.x,(float)pt.y,(float)pt.z)
                        .color(s.color>>16&255,s.color>>8&255,s.color&255,(int)(255*min(1,s.alpha)))
                        .uv(u,w).overlayCoords(net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY)
                        .uv2(LightTexture.FULL_BRIGHT).normal(0,1,0).endVertex();
                }
            }
            if(v!=null)b.endBatch(kind.type);
        }
        sprites.clear();
    }
    private static final int GOLD=0xffc15f, ICE=0x91ceff, PEARL=0xfff4ca;
    private static final int[] INK={0x309fff,0x43ff95,0xff4820,0xf48b35,0xffeb85};
    private static final Vec3 UP=new Vec3(0,1,0), X=new Vec3(1,0,0), Z=new Vec3(0,0,1);
    private static final double TAU=PI*2;
    private static final Vec3[] STARS=new Vec3[560], SOURCES=new Vec3[5];
    private Matrix4f matrix;
    private VertexConsumer out;
    private Vec3 eye,right,up;
    static {
        for(int i=0;i<STARS.length;i++){
            double y=1-2*(i+.5)/STARS.length,r=sqrt(1-y*y),a=i*2.399963;
            STARS[i]=new Vec3(r*cos(a),y,r*sin(a)).scale(105);
        }
        // Points on the facing hemisphere, projected from the moving spectator's side of Earth.
        double[] h={-.56,.49,-.32,.28,-.04},v={.12,.2,-.12,-.18,.32};
        Vec3 axis=new Vec3(0,1.5,4.2).subtract(DivineCGTimeline.EARTH).normalize();
        Vec3 east=UP.cross(axis).normalize(),north=axis.cross(east);
        for(int i=0;i<5;i++){
            Vec3 n=axis.add(east.scale(.38*h[i])).add(north.scale(.15+.34*v[i])).normalize();
            SOURCES[i]=DivineCGTimeline.EARTH.add(n.scale(93.5));
        }
    }
    DivineManifestation(){super("som_ink",DefaultVertexFormat.POSITION_COLOR,VertexFormat.Mode.QUADS,256,false,false,()->{},()->{});}
    private void begin(PoseStack p,MultiBufferSource b,Vec3 camera){
        matrix=p.last().pose();
        out=b.getBuffer(LIGHT);
        eye=camera;
        var q=net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation();
        var x=q.transform(new org.joml.Vector3f(1,0,0));
        var y=q.transform(new org.joml.Vector3f(0,1,0));
        right=new Vec3(x.x,x.y,x.z);
        up=new Vec3(y.x,y.y,y.z);
    }
    private void vertex(Vec3 v,int color,double a){
        out.vertex(matrix,(float)v.x,(float)v.y,(float)v.z)
                .color(color>>16&255,color>>8&255,color&255,(int)(255*max(0,min(1,a)))).endVertex();
    }
    private void beam(Vec3 a,Vec3 b,double w,double end,int col,double alpha,double fade){
        Vec3 n=b.subtract(a).cross(eye.subtract(a)).normalize();
        Vec3 dx=n.scale(w),dy=n.scale(end);
        vertex(a.subtract(dx),col,alpha);vertex(a.add(dx),col,alpha);
        vertex(b.add(dy),col,fade);vertex(b.subtract(dy),col,fade);
    }
    private void glow(Vec3 o,double r,int col,double opacity){
        if(opacity<.004||r<.0001)return;
        Vec3 prev=o.add(right.scale(r));
        for(int k=1;k<=16;k++){
            double a=TAU*k/16;
            Vec3 next=o.add(right.scale(r*cos(a))).add(up.scale(r*sin(a)));
            vertex(o,col,opacity);vertex(prev,col,0);vertex(next,col,0);vertex(o,col,opacity);
            prev=next;
        }
    }
    private void star(Vec3 o,double r,int c,double a){
        glow(o,r*2.7,c,a*.15);glow(o,r,c,a*.65);glow(o,r*.24,PEARL,a);
        for(int i=-1;i<=1;i+=2){
            beam(o,o.add(right.scale(i*r*2.65)),r*.045,0,c,a,0);
            beam(o,o.add(up.scale(i*r*1.2)),r*.026,0,PEARL,a,0);
        }
    }
    private static Vec3 radial(Vec3 x,Vec3 y,double a){return x.scale(cos(a)).add(y.scale(sin(a)));}
    private void ring(Vec3 center,Vec3 x,Vec3 y,double r,double w,int color,double alpha,double turn,int marks){
        if(alpha<.005||r<.01)return;
        int n=marks>0?120:64;
        Vec3 prev=center.add(radial(x,y,turn).scale(r));
        for(int k=1;k<=n;k++){
            Vec3 dir=radial(x,y,k*TAU/n+turn),point=center.add(dir.scale(r));
            if(marks==0||k%15!=0)beam(prev,point,w,w,color,alpha,alpha);
            if(marks>0 && k%2==0){
                boolean major=k%10==0;
                beam(point,point.add(dir.scale(r*(major?.16:.038))),major?w*2:w,0,color,alpha,alpha*.22);
            }
            prev=point;
        }
    }
    void sky(PoseStack p,MultiBufferSource.BufferSource b,float stars,float t){
        if(stars<.005)return;
        begin(p,b,Vec3.ZERO);
        for(int i=0;i<STARS.length;i++){
            Vec3 o=STARS[i];
            double l=stars*(.54+.24*sin(i*77.12+t*.93));
            if(i%17==1)star(o,.41,i%3==0?PEARL:ICE,l);
            else {
                double s=.045+i%4*.019;
                beam(o.add(0,-s,0),o.add(0,s,0),s,s,i%3==0?PEARL:ICE,l,l);
            }
        }
        b.endBatch(LIGHT);
    }
    // Project the limb from the actual camera distance. Place the gradient on
    // the eye side of the surface so it can scatter over the last few degrees of ocean.
    void atmosphere(PoseStack p,MultiBufferSource.BufferSource b,Vec3 center,Vec3 camera,float t){
        Vec3 ray=center.subtract(camera);
        double d=ray.length(),r=92.28;
        if(d<=r+.3)return;
        begin(p,b,camera);
        Vec3 axis=ray.normalize(),east=axis.cross(UP).normalize(),north=east.cross(axis);
        double z=(d-r)*.91,projected=z*r/sqrt(d*d-r*r);
        Vec3 base=camera.add(axis.scale(z));
        double[] band={0,.52,.81,.92,.967,.991,.998,1.002,1.008,1.019,1.046,1.09};
        double[] fade={.058,.086,.135,.25,.47,.69,.89,.67,.34,.12,.031,0};
        int[] rgb={0x205890,0x2766a3,0x2a6ec6,0x428be8,0x4ca5ff,0x73c8ff,0xa7e1ff,0x61baff,0x459cff,0x3177ff,0x1b5eea,0x124add};
        Vec3 last=east;
        for(int i=1;i<=256;i++){
            double angle=i*TAU/256;
            Vec3 dir=radial(east,north,angle);
            double intensity=.16+.84*max(0,.58-.54*cos(angle)+.44*sin(angle));
            for(int k=1;k<band.length;k++){
                int q=k-1;
                vertex(base.add(last.scale(projected*band[q])),rgb[q],fade[q]*intensity);
                vertex(base.add(dir.scale(projected*band[q])),rgb[q],fade[q]*intensity);
                vertex(base.add(dir.scale(projected*band[k])),rgb[k],fade[k]*intensity);
                vertex(base.add(last.scale(projected*band[k])),rgb[k],fade[k]*intensity);
            }
            last=dir;
        }
        double rise=ramp(t,4.28f,4.52f)*(1-ramp(t,4.79f,5.15f));
        if(rise>.001){
            Vec3 sun=base.add(radial(east,north,2.18).scale(projected*(.998+.018*rise)));
            glow(sun,projected*.62,0xff8543,.30*rise);
            glow(sun,projected*.27,0xffb573,.54*rise);
            star(sun,projected*.144,PEARL,rise);
        }
        b.endBatch(LIGHT);
    }
    private void arc(Vec3 from,Vec3 to,double seed,double scale,double width,int color,double alpha){
        Vec3 prev=from;
        for(int k=1;k<=29;k++){
            double u=k/29.,noise=sin(u*PI)*scale;
            Vec3 pt=from.lerp(to,u).add(sin(seed*2+k*48.5)*noise,sin(seed+k*11.1)*noise*.27,cos(seed*6+k*5.33)*noise);
            beam(prev,pt,width*4,width*4,color,alpha*.18,alpha*.18);
            beam(prev,pt,width,width,0xf1f4ff,alpha,alpha);
            if(k%7==0)beam(pt,pt.add(noise*2,-noise*3,noise),width,0,color,alpha*.7,0);
            prev=pt;
        }
    }
    private static Vec3 path(Vec3 start,Vec3 dest,double u,int i,double t){
        double sway=sin(PI*u),side=i%2==0?-1:1;
        return start.lerp(dest,u).add(side*(4.2+sin(u*11+t*2+i)*.72)*sway,
                (4.6+cos(u*6+i))*sway,-2.9*sway);
    }
    private void element(int i,double age,Vec3 core,float t){
        if(age<-.10||age>1.0)return;
        Vec3 source=SOURCES[i];
        int color=INK[i];
        double alpha=ramp((float)age,-.1f,.04f)*(1-ramp((float)age,.54f,.87f))
                *(1-ramp(t,7.94f,8));
        star(source,3.0,color,alpha);
        Vec3 normal=source.subtract(DivineCGTimeline.EARTH).normalize(),east=UP.cross(normal).normalize();
        ring(source,east,normal.cross(east),1+max(0,age)*8,.082,color,alpha*.84,0,0);
        double head=max(0,min(1,age/.54)),tail=max(0,(age-.43)/.42);
        if(head<=tail)return;
        Vec3 prev=path(source,core,tail,i,t);
        for(int k=1;k<=48;k++){
            double u=tail+(head-tail)*k/48;
            Vec3 tip=path(source,core,u,i,t);
            double r=(1.11-.99*u)*(.26+.74*k/48.);
            double a=alpha*(.4+.6*k/48.);
            beam(prev,tip,r*1.6,r*1.6,color,.22*a,.22*a);
            beam(prev,tip,r*.42,r*.42,color,.86*a,.86*a);
            beam(prev,tip,r*.092,r*.092,PEARL,.87*a,.87*a);
            for(int q=0;q<2;q++){
                double angle=u*(16+i*2)+q*PI-t*7;
                Vec3 shift=radial(right,up,angle).scale(r*(.72+.24*q));
                Vec3 end=tip.add(shift);
                beam(prev.add(radial(right,up,angle-(head-tail)*(16+i*2)/48).scale(r*(.72+.24*q))),end,r*.06,r*.06,color,a,a);
                if((k+q)%5==1){
                    Vec3 seed=tip.add(shift.scale(1.35+sin(19*k+t*7)));
                    if(i==1)beam(seed,seed.add(shift.scale(.8)),r*.2,0,color,a,0);
                    else if(i==3)beam(seed,seed.add(0,r*.38,0),r*.21,r*.18,color,a,a);
                    else if(i==4)beam(seed,seed.lerp(core,.08),r*.04,0,PEARL,a,0);
                    else glow(seed,r*(i==2?.45:.24),color,a);
                }
            }
            prev=tip;
        }
        star(prev,.16+1.4*(1-head),color,alpha);
    }
    private static Vec3 orbit(Vec3 core,double angle,double open,double r){
        Vec3 around=core.add(radial(X,Z,angle).scale(1.05)).add(0,sin(angle*2)*.41,0);
        return around.lerp(core.add(radial(X,UP,angle).scale(r)).add(0,0,.35),open);
    }
    private static Vec3 collect(Vec3 core,Vec3 palm,Vec3 axis,double phase,double handAngle,
                                double open,double wheel,double radius,double pull,int i){
        Vec3 start=orbit(core,phase,open,wheel);
        Vec3 end=palm.add(radial(X,axis,handAngle).scale(radius));
        // Fold the wheel around the outside of the shoulder before turning
        // inward. Crossing the torso would make the light vanish in mid-flight.
        double arch=sin(pull*PI);
        return start.lerp(end,pull).add(.52*arch,arch*(.42+.26*cos(i*1.3)),-.91*arch);
    }
    private void trial(Vec3 feet,float t,float real,DivineCGPlayer player){
        Vec3 heart=feet.add(0,1.20,-.15);
        Vec3 palm=feet.add(player.palm(true)),left=feet.add(player.palm(false));
        double close=ramp(t,8.53f,9.02f);
        double tighten=ramp(t,8.79f,9.31f);
        double merge=ramp(t,9.25f,9.39f);
        double enter=ramp(t,9.405f,9.545f);
        double release=ramp(t,9.54f,10);
        Vec3 center=feet.add(player.focus(t)).lerp(heart,enter)
                .add(0,.079*sin(PI*enter),0);
        double radius=(.14+.006*close-.073*tighten)*(1-merge);
        double spin=max(0,min(1,(real-49.5)/8.5));
        Vec3 core=feet.add(0,1.16,0);
        double open=ramp(t,7.98f,8.115f);
        double wheel=1.68-.42*ramp(t,8.12f,8.32f);
        double charge=ramp(t,8.0f,8.24f);
        // Integrate angular velocity: no phase jump as the palms close.
        double theta=real*1.66+spin*spin*spin*42;
        Vec3 axis=new Vec3(0,.385+.6*close,.923-.99*close).normalize();
        for(int i=0;i<5;i++){
            float age=t-(5+i*.6f);
            if(t>5.08f && t<8){
                double aura=ramp(t,5.08f,5.23f)*(1-ramp(t,7.82f,8));
                star(SOURCES[i],1.25+.30*sin(real*2+i),INK[i],aura*(age<0?.41:.74));
            }
            // One second of flight plus a beat for the last trail to settle.
            float depart=42.5f+1.24f*i;
            double pull=ramp(real,depart,depart+1);
            double before=i*TAU/5+real*.51+charge*1.35;
            double phase=i*TAU/5+theta;
            Vec3 point=collect(core,center,axis,before,phase,open,wheel,radius,pull,i);
            if(t<8)element(i,age,point,t);
            double a=ramp(age,.50f,.565f)*(1-merge);
            if(a<.001)continue;
            double size=(.25+.14*open)*(1-pull)+(.061-.006*close-.020*tighten)*pull;
            jewel(point,INK[i],size,a,phase);
            if(pull>0 && pull<1)
                sprite(Fx.WAKE,point,size*2.25,phase*2,INK[i],a*sin(PI*pull));
            float arrived=real-depart-1;
            if(arrived>0 && arrived<.34f){
                double pulse=sin(PI*arrived/.34);
                glow(center,.16,INK[i],.52*pulse);
                sprite(Fx.FLASH,center,.57,0,INK[i],pulse);
            }
            for(int k=1;k<=24;k++){
                double angle=phase-k*(.033+.044*spin);
                double delayed=ramp(real-k*.006f,depart,depart+1);
                Vec3 pt=collect(core,center,axis,before-k*.02,angle,open,wheel,radius,delayed,i);
                double fade=a*(1-k/25.);
                beam(point,pt,size*(.06+.18*pull),size*(.05+.17*pull),INK[i],fade,fade);
                beam(point,pt,size*(.19+.46*pull),size*(.19+.46*pull),INK[i],.26*fade,.26*fade);
                point=pt;
            }
            double hit=ramp(age,.505f,.55f)*(1-ramp(age,.55f,.73f));
            if(hit>.001){
                ring(core,right,up,(age-.49)*6,.019,INK[i],hit,0,0);
                glow(core,.88,INK[i],hit*.58);
            }
        }
        if(t<8)return;
        double visible=open*(1-ramp(t,8.145f,8.204f));
        if(visible>0){
            Vec3 wheelCenter=core.add(0,0,.55);
            sprite(Fx.SEAL,wheelCenter,wheel*1.62,theta*.15,GOLD,visible*.85);
            sprite(Fx.ARC,core,2.4,theta*.37,0xb395ff,visible*.67);
            ring(wheelCenter,X,UP,wheel,.009,GOLD,visible,real*.15,1);
            ring(wheelCenter,X,UP,wheel*1.095,.006,ICE,visible*.63,-real*.12,0);
        }
        for(int i=0;i<3;i++){
            double age=real-(i==0?36.67:i==1?37.91:39.23);
            if(age>0&&age<.61){
                sprite(Fx.FLASH,core,5.1,.1*(i-1),ICE,exp(-6*age));
                Vec3 from=core.add((i-1)*3,4.7,1.45);
                arc(from,core,i*7+floor(age*11),.28,.023,0x9682ff,exp(-6*age));
            }
        }
        double a=ramp(t,8.66f,9.32f)*(1-ramp(t,9.55f,9.75f));
        if(a>.001){
            sprite(Fx.WAKE,center,.34-.17*merge,-theta,GOLD,.9*a);

            sprite(Fx.FLASH,center,1.62,0,PEARL,a*merge);
            glow(center,.42+.22*merge,GOLD,.48*a);
            sprite(Fx.NEBULA,center,.068+.135*merge,theta*.16,PEARL,a);
            sprite(Fx.CURL,center,.18+.15*enter,-theta*.64,GOLD,a*merge*(1-enter));
            if(enter>0 && enter<1){
                Vec3 origin=palm.lerp(left,.5).add(0,.068,-.04);
                for(int i=1;i<=4;i++){
                    double lag=.15*i;
                    sprite(Fx.AURA,center.lerp(origin,lag),.15-.12*lag,theta,PEARL,a*(1-lag));
                }
            }
        }
        if(release>0 && release<1)blast(heart,release,1-release);
    }
    private void afterglow(Vec3 feet,float t,float real){
        Vec3 heart=feet.add(0,1.23,-.16);
        double a=ramp(t,9.48f,9.6f)*(1-ramp(t,9.83f,10.78f));
        glow(heart,.82,GOLD,a*.55);
        glow(heart,.31+.04*sin(real*4),PEARL,a*.69);
        sprite(Fx.FLASH,heart,2.1,0,PEARL,a*.91);
        // The five colours survive the flash, curve down to the platform and
        // travel toward the stairs in the same order as the stair lights.
        for(int i=0;i<5;i++){
            float start=9.6f+.024f*i;
            double fly=ramp(t,start,10.53f+.025f*i);
            double opacity=ramp(t,start,start+.11f)*(1-ramp(t,10.62f+i*.18f,10.93f+i*.18f));
            if(opacity<.002)continue;
            double lift=sin(fly*PI),angle=TAU*i/5+fly*4.7;
            double r=fly*1.31+lift*1.01;
            Vec3 pt=heart.lerp(new Vec3(0,.12,4.32),fly)
                    .add(cos(angle)*r,lift*(.83+.27*cos(i)),sin(angle)*r);
            double path=ramp(t,10.63f+i*.04f,10.8f+i*.21f);
            pt=pt.lerp(new Vec3(i%2==0?1.55:-1.55,(i+1)*.36+.07,3.35-1.4*i),path);
            sprite(Fx.AURA,pt,.31,angle,INK[i],opacity);
            sprite(Fx.CURL,pt,.32+.13*lift,angle-real*2,INK[i],opacity);
            sprite(Fx.FLASH,pt,.74,0,PEARL,opacity*.79);
        }
        double land=ramp(t,10.6f,11.15f);
        if(land>0&&land<1){

            glow(new Vec3(0,.06,4.36),1.47,GOLD,.42*(1-land));
        }
    }
    private void jewel(Vec3 point,int color,double size,double alpha,double phase){
        glow(point,size*2.2,color,alpha*.31);
        sprite(Fx.AURA,point,size*1.48,phase*.37,color,alpha);
        sprite(Fx.WAKE,point,size*.97,-phase*1.22,color,alpha);
        ring(point,right,up,size*.69,.019*size,color,alpha*.68,phase,0);
        star(point,size*.46,color,alpha);
        glow(point,size*.29,PEARL,alpha*.88);
    }
    // Order of the live server ring is wood, metal, water, fire, earth.
    private static final int[] LIVE_INK={INK[1],INK[4],INK[0],INK[2],INK[3]};
    void satellites(PoseStack p,MultiBufferSource.BufferSource b,Vec3 camera,Vec3[] points,Vec3[][] history,
                    double time,float partial){
        begin(p,b,Vec3.ZERO);
        for(int i=0;i<5;i++){
            Vec3 world=points[i];
            if(world==null)continue;
            double d=world.distanceToSqr(camera);
            if(d>4096||d<.42)continue;
            Vec3 point=world.subtract(camera);
            int color=LIVE_INK[i];
            double phase=time*.073+i*TAU/5;
            Vec3[] path=history[i];
            boolean flying=path[0]!=null;
            double size=(flying?.175:.135)*(1+.06*sin(phase*2));
            // The live lights keep the cinematic textures. Replace the 64-sided
            // ring and multiple radial fans with two batched, rotating masks.
            sprite(Fx.AURA,point,size*1.72,phase*.37,color,1);
            if(d<640){
                sprite(Fx.WAKE,point,size*1.08,-phase*1.22,color,1);
                beam(point.subtract(right.scale(size*.88)),point.add(right.scale(size*.88)),
                        .003,.003,color,.66,.66);
                glow(point,size*.31,PEARL,.88);
            }
            if(!flying||d>1600)continue;
            Vec3 last=point,strand=point;
            double remaining=1,travel=0;
            for(int k=1;k<path.length && path[k]!=null;k++){
                Vec3 next=path[k].lerp(path[k-1],partial).subtract(camera);
                double length=last.distanceTo(next);
                if(length<.001)continue;
                if(length>4 || next.lengthSqr()<.18)break;
                travel+=length;
                double fade=max(0,1-max(k/9.,travel/5.8));
                // Coloured envelope, pearl core and a thin winding filament.
                beam(last,next,.087*remaining,.087*fade,color,.45*remaining,.45*fade);
                beam(last,next,.022*remaining,.022*fade,PEARL,.84*remaining,.84*fade);
                if(d<400){
                    Vec3 tip=next.add(radial(right,up,phase+travel*5).scale(.105*sin(PI*fade)));
                    beam(strand,tip,.019*remaining,.019*fade,color,remaining,fade);
                    strand=tip;
                }
                if(fade==0)break;
                remaining=fade;
                last=next;
            }
        }
        finish(b);
    }
    private void blast(Vec3 o,double u,double a){
        // Expand a rippled, three-dimensional shell. Each fragment leaves
        // on its own trajectory and cools as it crosses the shock front.
        double radius=.17+4.8*(1-pow(1-u,2.1));
        glow(o,.4+radius,ICE,.43*a*a);
        glow(o,.28+radius*.46,GOLD,.66*a);
        sprite(Fx.FLASH,o,2.4+radius*2.3,0,PEARL,.85*a);
        for(int i=0;i<3;i++){
            Vec3 tilt=new Vec3(.21*cos(i*2.1),1,.28*sin(i*2.1)).normalize();
            Vec3 east=tilt.cross(Z).normalize(),north=east.cross(tilt);
            Vec3 last=null,inner=null;
            double offset=u*(2.1+i*.33);
            int color=i==0?PEARL:i==1?ICE:GOLD;
            for(int j=0;j<=176;j++){
                double angle=j*TAU/176,flow=angle*5+offset+i*2;
                Vec3 ray=radial(east,north,angle);
                double dist=radius*(1-.12*i+.05*sin(flow)+.025*sin(3*flow));
                Vec3 tip=o.add(ray.scale(dist)).add(tilt.scale(radius*.084*sin(flow)));
                Vec3 wake=tip.lerp(o,.21+.095*cos(flow));
                if(j>0){
                    double light=a*(.13+.31*pow(.5+.5*sin(flow*2),2));
                    vertex(last,color,light);vertex(tip,color,light);vertex(wake,color,0);vertex(inner,color,0);
                }
                last=tip;inner=wake;
            }
        }
        for(int i=0;i<128;i++){
            double y=(i+.5)/64-1,angle=2.399963*i+u*(.18+.02*(i%11)),r=sqrt(1-y*y);
            Vec3 n=new Vec3(cos(angle)*r,y,sin(angle)*r);
            double len=radius*(.44+.082*(i%13));
            Vec3 tip=o.add(n.scale(len)).add(0,-u*u*(i%7)*.17,0);
            if(eye.distanceToSqr(tip)<.38)continue;
            int color=i%3==0?PEARL:i%3==1?ICE:GOLD;
            glow(tip,.018+.009*(i%5),color,a);
            if(i%7==0)sprite(Fx.FLASH,tip,.31,angle,color,.85*a);
        }
    }
    void render(PoseStack p,MultiBufferSource.BufferSource b,Vec3 camera,float t,float real,DivineCGPlayer player){
        if(t<4.7)return;
        begin(p,b,camera);
        var sample=DivineCGTrack.body(t);
        Vec3 feet=sample==null?DivineCGTimeline.player(t):new Vec3(sample.values[1],sample.values[2],sample.values[3]);
        Vec3 core=feet.add(0,1.16,0);
        if(t<10)trial(feet,t,real,player);
        if(t>=9.48f && t<11.7f)afterglow(feet,t,real);
        if(t>=10&&t<24.7){
            double appear=ramp(t,10.15f,11.9f)*(1-ramp(t,24,24.66f));
            Vec3 relic=new Vec3(0,3.07,-4.91);
            glow(relic,1.92,GOLD,.34*appear);
            ring(relic,X,UP,1.24,.007,GOLD,.88*appear,t*.32,1);
            for(int i=0;i<5;i++){
                float age=t-(10.8f+i*.21f);
                double hit=ramp(age,-.3f,0)*(1-ramp(age,0,.47f));
                if(hit>0)for(int side=-1;side<=1;side+=2)
                    star(new Vec3(side*1.55,(i+1)*.36+.07,3.35-1.4*i),.49,INK[i],hit);
                float land=t-(12.5f+i);
                if(land>0&&land<.72)ring(new Vec3(.119,(i+1)*.36+.018,3.74-1.4*i),X,Z,.09+land*.56,.012,INK[i],1-land/.72,0,0);
            }
            for(int i=0;i<2;i++){
                float age=t-(22.1f+i*.4f);
                if(age>0&&age<1.62){
                    Vec3 hand=new Vec3(i==0?.32:-.32,3.04,-4.32);
                    star(hand,.19+.085*sin(age*4),PEARL,1-age/1.62);
                    ring(hand,X,UP,age*.63,.008,GOLD,1-age/1.62,0,0);
                }
            }
        }
        if(t>=24.08&&t<27){
            double alpha=ramp(t,24.08f,24.66f)*(1-ramp(t,25.25f,26.9f));
            for(int i=0;i<5;i++){
                double a=TAU*i/5+t*.8;
                Vec3 pos=core.add(radial(X,Z,a).scale(1.23));
                beam(pos.add(0,-1.9,0),pos.add(0,6,0),.126,.012,INK[i],alpha*.36,0);
                star(pos.add(0,sin(a)*.83,0),.21,INK[i],alpha);
            }
            double u=ramp(t,24.57f,25.45f);
            if(u>0)blast(core,u,1-u);
        }
        if(t>=33.58f){
            double pulse=ramp(t,33.58f,34.36f);
            if(pulse>0 && pulse<1){
                // Keep the traveling shock on the landing; it cannot cross either face.
                ring(feet.add(0,.08,0),X,Z,.18+2.4*pulse,.026,GOLD,.82*(1-pulse),0,0);
                glow(core.add(0,.06,.35),.58,PEARL,.63*sin(PI*pulse));
            }
        }
        finish(b);
    }
    void backdrop(PoseStack p,MultiBufferSource.BufferSource b,Vec3 camera,float t,float real){
        begin(p,b,camera);
        if(t>=32.04){
            double open=ramp(t,32.67f,34.04f);
            Vec3 center=new Vec3(0,14.56,-26.5);

            glow(center,11.8,0xffffff,.16*open);
            sprite(Fx.FLASH,center.add(-4.34,4.45,0),7.9,0,0xffffff,.91*open);
            for(int i=0;i<48;i++){
                double x=sin(35.19*i)*10,y=(i*1.733+real*(.7+.17*(i%5)))%16;
                Vec3 point=new Vec3(x,y,-14+.97*(i%5));
                glow(point,.041+.023*(i%4),i%3==0?0xffffff:0xbdbdbd,open*.82*sin(y*PI/16));
            }
        }
        finish(b);
    }
    private void finish(MultiBufferSource.BufferSource b){
        b.endBatch(LIGHT);
        drawSprites(b);
        matrix=null;out=null;
    }
}
