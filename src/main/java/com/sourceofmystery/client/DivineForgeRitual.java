package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.*;
import com.sourceofmystery.item.ModItems;
import net.minecraft.client.renderer.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;

import static com.sourceofmystery.client.AltarLight.*;
import static com.sourceofmystery.client.AltarRitualRenderer.ease;
import static com.sourceofmystery.network.AltarRitualPacket.BURST;
import static java.lang.Math.*;

/** Shared by Divine Punishment and Divine Blessing. The three ingredients and the ink streams share the same spiral. */
@Mod.EventBusSubscriber(modid="sourceofmystery",value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
public final class DivineForgeRitual extends RenderType {
    private static ShaderInstance shader;
    private static final RenderType VOID=create("som_altar_void",DefaultVertexFormat.POSITION_TEX,
            VertexFormat.Mode.QUADS,1024,false,false,CompositeState.builder()
            .setShaderState(new ShaderStateShard(()->shader)).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
            .setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    private static final RenderType FLARE=texture("cinematic/divine/flare_01");
    private static final Vec3 CENTER=new Vec3(0,1.90,0);
    private static final int PEARL=0xeaf4ff, SILVER=0x91a6c4, BLACK=0x020205;

    private DivineForgeRitual(){
        super("som_blessing",DefaultVertexFormat.POSITION_TEX,VertexFormat.Mode.QUADS,256,false,false,()->{},()->{});
    }

    @SubscribeEvent public static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),new ResourceLocation("sourceofmystery",
                "altar_void"),DefaultVertexFormat.POSITION_TEX),s->shader=s);
    }

    static void draw(AltarRitualRenderer.Rite rite,PoseStack pose,AltarLight fx,MultiBufferSource.BufferSource batch,double t) {
        double facing=atan2(fx.eye.x,fx.eye.z);
        double birth=ease(t,0,20), wind=ease(t,28,91);
        double spin=.032*t+.0026*pow(max(0,t-56),2);
        double collapse=1-ease(t,103,115);
        double radius=(.20+.42*birth+.46*wind+.035*sin(t*.28))*collapse;
        Vec3 normal=fx.right.cross(fx.up);
        int count=0, core=-1;
        for(int i=0;i<rite.items.length;i++){
            if(rite.items[i].is(ModItems.CHAOS_CORE.get()))core=i;
            else count++;
        }
        Vec3 origin=core<0?CENTER:rite.packet.offerings().get(core).offset();
        Vec3 center=origin.lerp(CENTER,birth).add(0,.23*sin(birth*PI),0);
        if(t<BURST){
            double reach=ease(t,17,32)*collapse;
            int index=0;
            for(int i=0;i<rite.items.length;i++){
                if(i==core)continue;
                double offset=count==1?0:index*28./(count-1);
                double intake=ease(t,31+offset,53+offset);
                double angle=TAU*index++/count+.14+spin;
                Vec3 target=arc(fx,normal,angle,1-intake,1);
                Vec3 source=rite.packet.offerings().get(i).offset();
                Vec3 p=source.lerp(target,ease(t,4,27)).add(0,.30*sin(PI*ease(t,4,27)),0);
                rite.display(pose,rite.items[i],p,facing+.32*sin(.13*t+i),
                        1.20*(1-ease(intake,.62,1)));
            }
            batch.endBatch();
            if(reach>.001){
                fx.ink();
                for(int i=0;i<max(3,count);i++){
                    double angle=TAU*i/max(3,count)+.14+spin;
                    double length=reach*(1-.15*ease(t,79,103));
                    plume(fx,normal,angle,length,t);
                }
                fx.finishInk();
            }
            fx.begin();
            double pull=reach*ease(t,14,34);
            if(pull>0)for(int i=0;i<76;i++){
                double u=1-((t*(.009+(i%7)*.0015)+i*.618)%1);
                double theta=spin+i*2.40;
                Vec3 p=arc(fx,normal,theta,u,collapse);
                Vec3 q=arc(fx,normal,theta,u+.061,collapse);
                fx.ray(p,q,.018,0,PEARL,pull*sin(PI*u));
            }
            double floor=ease(t,0,22)*collapse;
            fx.ring(new Vec3(0,.53,0),EAST,SOUTH,1.45*floor,.045,SILVER,.44*floor);
            for(int i=0;i<3;i++){
                double a=(t-31-14*i)/17;
                if(a>=0 && a<1)fx.ring(center,fx.right,fx.up,2.35-1.64*a,.052,PEARL,.51*sin(PI*a));
            }
            fx.finish();
            if(shader!=null && radius>.002)hole(pose,fx,batch,center,radius,t);
            else if(core>=0 && radius>.002)rite.display(pose,rite.items[core],center,facing,radius*7.8);
            double pinch=ease(t,106,115);
            fx.stamp(FLARE,CENTER,fx.right,fx.up,0,1.62*pinch,PEARL,pinch);
        } else {
            double age=t-BURST;
            if(!rite.released && age>2){
                double scale=3.24*ease(age,2,7)*(1-.67*ease(age,9,12));
                rite.display(pose,rite.result,CENTER.add(0,-.45*ease(age,8,12),0),facing+.22*sin(age*.27),scale);
                batch.endBatch();
            }
            if(shader!=null && age<22)hole(pose,fx,batch,CENTER,1.38,t);
            shock(fx,age);
        }
    }

    private static void hole(PoseStack pose,AltarLight fx,MultiBufferSource.BufferSource batch,Vec3 center,double radius,double t){
        shader.safeGetUniform("Age").set((float)t);
        var buf=batch.getBuffer(VOID);
        for(int i=0;i<4;i++){
            float x=(i==1||i==2)?3.8f:-3.8f, y=i<2?-3.8f:3.8f;
            Vec3 p=center.add(fx.right.scale(x*radius)).add(fx.up.scale(y*radius));
            buf.vertex(pose.last().pose(),(float)p.x,(float)p.y,(float)p.z).uv(x,y).endVertex();
        }
        batch.endBatch(VOID);
    }

    private static Vec3 arc(AltarLight fx,Vec3 normal,double angle,double u,double scale){
        double a=angle+3.58*(1-u),r=(.36+2.28*u)*scale;
        return CENTER.add(fx.right.scale(r*cos(a))).add(fx.up.scale(.65*r*sin(a)))
                .add(normal.scale(.43*r*sin(a+.68)));
    }

    private static void plume(AltarLight fx,Vec3 normal,double angle,double length,double t){
        Vec3 prev=arc(fx,normal,angle,0,length),off=Vec3.ZERO;
        for(int j=1;j<=54;j++){
            double u=j/54., wave=sin(PI*u);
            Vec3 p=arc(fx,normal,angle,u,length);
            Vec3 side=p.subtract(prev).cross(normal).normalize();
            double width=length*(.19+.056*sin(15*u+.37*t+angle))*sqrt(wave);
            Vec3 next=side.scale(width);
            fx.strip(prev.subtract(off),prev.add(off),p.add(next),p.subtract(next),BLACK,.97,.97);
            fx.ribbon(prev.add(off.scale(.68)),p.add(next.scale(.68)),off.scale(.48),next.scale(.48),PEARL,.98);
            fx.ribbon(prev.subtract(off),p.subtract(next),off.scale(.15),next.scale(.15),SILVER,.76);
            fx.ribbon(prev.add(off),p.add(next),off.scale(.91),next.scale(.91),WHITE,.25);
            prev=p;off=next;
        }
    }

    private static void shock(AltarLight fx,double age){
        double shock=1-ease(age,0,19),after=1-ease(age,6,37);
        double wave=1-exp(-age*.149);
        fx.stamp(FLARE,CENTER,fx.right,fx.up,0,3.65+wave*5.5,PEARL,shock);
        fx.begin();
        fx.ring(CENTER,fx.right,fx.up,4.82*wave,.16*shock+.025,PEARL,.62*shock);
        fx.ring(CENTER,fx.right,fx.up,4.29*wave,.035,WHITE,.32*shock);
        fx.ring(new Vec3(0,.53,0),EAST,SOUTH,6.23*wave,.18,PEARL,shock);
        fx.ring(new Vec3(0,.53,0),EAST,SOUTH,1.63+wave*.31,.05,SILVER,after);
        for(int i=0;i<108;i++){
            double z=1-2*(i+.5)/108, r=sqrt(1-z*z),a=2.39996*i;
            Vec3 delta=new Vec3(r*cos(a),z,r*sin(a)).scale((2.43+2.14*abs(sin(i*31.53)))*wave);
            Vec3 tip=CENTER.add(delta).add(0,-age*age*.0023,0);
            fx.ray(tip,tip.subtract(delta.scale((.19+.33*abs(sin(i*10.)))*shock)),.012,.04*shock,PEARL,shock*.78);
            if(i%2==0)fx.star(tip,.043+.045*shock,WHITE,after);
        }
        fx.star(CENTER,2.57*(1-ease(age,0,6)),WHITE,shock);
        fx.finish();
    }
}
