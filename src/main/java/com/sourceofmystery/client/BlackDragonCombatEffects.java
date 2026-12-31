package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import com.sourceofmystery.cinematic.BlackDragonSweep;
import com.sourceofmystery.cinematic.BlackDragonCast;
import com.sourceofmystery.cinematic.BlackDragonFlight;
import com.sourceofmystery.entity.LegendaryBlackDragon;
import com.sourceofmystery.entity.LegendaryBlackDragon.Move;
import com.sourceofmystery.network.BlackFlamePacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.ArrayDeque;

import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;

@Mod.EventBusSubscriber(modid="sourceofmystery",value=Dist.CLIENT)
public final class BlackDragonCombatEffects {
    private BlackDragonCombatEffects(){}
    private static final ResourceLocation SMOKE=new ResourceLocation("sourceofmystery","textures/effect/weather/normal_cloud.png");
    private record Jet(Vec3 a,Vec3 b,long tick){}
    private static final ArrayDeque<Jet> jets=new ArrayDeque<>();
    private static ClientLevel world;
    // Client entity interpolation trails the server by several blocks at strafing speed.
    // Use the rendered lips only at the nozzle. Keep the server contact point fixed.
    private static final ArrayDeque<Vec3> mouths=new ArrayDeque<>();
    private static Vec3 nozzle(Vec3 origin){
        double best=16*16;
        Vec3 result=origin;
        for(Vec3 p:mouths){
            double d=p.distanceToSqr(origin);
            if(d<best){best=d;result=p;}
        }
        return result;
    }

    // One packet describes one clipped flame. Keep only a brief turbulent wake
    // instead of spawning thousands of long-lived particles during a pass.
    public static void flame(BlackFlamePacket p){
        ClientLevel level=Minecraft.getInstance().level;
        if(level==null)return;
        if(world!=level){jets.clear();world=level;}
        if(p.impact()){
            BlackDragonDirector.flame(p);
            return;
        }
        if(jets.size()>=5)jets.removeFirst();
        jets.addLast(new Jet(p.from(),p.to(),level.getGameTime()));
        for(int i=0;i<3;i++){
            Vec3 q=p.from().lerp(p.to(),level.random.nextDouble());
            level.addParticle(ParticleTypes.LARGE_SMOKE,q.x,q.y,q.z,0,.12,0);
        }
    }
    @SubscribeEvent public static void disconnect(ClientPlayerNetworkEvent.LoggingOut e){jets.clear();mouths.clear();world=null;}
    @SubscribeEvent public static void draw(RenderLevelStageEvent e){
        if(OutsiderShaderCompat.shadowPass())return;
        if(e.getStage()==RenderLevelStageEvent.Stage.AFTER_SKY){mouths.clear();return;}
        if(jets.isEmpty() || e.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES)return;
        Minecraft mc=Minecraft.getInstance();
        if(world!=mc.level){jets.clear();world=null;return;}
        long now=world.getGameTime();
        while(!jets.isEmpty() && now-jets.getFirst().tick>=5)jets.removeFirst();
        if(jets.isEmpty())return;
        var ps=e.getPoseStack();
        var out=mc.renderBuffers().bufferSource();
        var type=RenderType.entityTranslucentEmissive(SMOKE);
        var vc=out.getBuffer(type);
        Vec3 eye=e.getCamera().getPosition();
        for(Jet jet:jets){
            double age=now-jet.tick+e.getPartialTick();
            // The landing fan expands from the clipped endpoint, leaving the mouth narrow.
            if(age>0 && age<5){
                double spread=BlackDragonSweep.RADIUS*(1-Math.pow(1-age/5,2));
                for(int i=0;i<12;i++){
                    double a=i*Math.PI/6+jet.tick*.37;
                    Vec3 p=jet.b.subtract(eye).add(Math.cos(a)*spread,.45+age*.24,Math.sin(a)*spread);
                    if(p.lengthSqr()<1)continue;
                    ps.pushPose();ps.translate(p.x,p.y,p.z);ps.mulPose(e.getCamera().rotation());
                    float size=(float)(1.3+age*.45+.33*Math.sin(a*4));
                    puff(ps,vc,size*1.3f,0x1d0309,(int)(186*(1-age/5)));
                    puff(ps,vc,size*.88f,i%3==0?0xff5509:0xc70a04,(int)(215*(1-age/5)));
                    ps.popPose();
                }
            }
            // Thin the fading wake, keeping the leading jet and its exact contact point.
            Vec3 source=nozzle(jet.a);
            int count=Math.min(44,7+(int)(source.distanceTo(jet.b)*(age<1.5?.84:age<3?.54:.32)));
            float fade=(float)(1-ease(age,.5,4.9));
            if(fade<.04f)continue;
            for(int i=0;i<count;i++){
                double u=(i+.5)/count;
                double a=i*2.4+jet.tick*.83+age*.58;
                double dist=(.18+.58*u)*(.52+age*.36);
                Vec3 p=source.lerp(jet.b,u).subtract(eye).add(dist*Math.cos(a),.17*age+dist*Math.sin(a),dist*Math.sin(a*.73));
                if(p.lengthSqr()<.65 || (age>1.5 && p.lengthSqr()<9))continue;
                float size=(float)((1.1+u*1.38+age*.14)*(.95+.25*Math.sin(3*a)));
                ps.pushPose();ps.translate(p.x,p.y,p.z);ps.mulPose(e.getCamera().rotation());
                ps.mulPose(Axis.ZP.rotation((float)a));
                puff(ps,vc,size*1.37f,0x0b030e,(int)(213*fade));
                // Off-centre tongues reveal the hot interior through breaks in the soot.
                ps.translate(size*.31*Math.sin(a),size*.24*Math.cos(a*2),.027);
                ps.scale(.56f,1.27f,1);
                puff(ps,vc,size*.97f,i%3==0?0xff3610:0xdd050b,(int)(250*fade));
                if(i%3==0)puff(ps,vc,size*.49f,0xff731e,(int)(217*fade));
                else puff(ps,vc,size*.65f,0x120209,(int)(238*fade));
                ps.popPose();
            }
        }
        out.endBatch(type);
    }
    private static void puff(PoseStack ps,VertexConsumer vc,float r,int rgb,int alpha){
        for(int k=0;k<4;k++){
            int u=k==1||k==2?1:0,v=k<2?1:0;
            vc.vertex(ps.last().pose(),(2*u-1)*r,(1-2*v)*r,0).color(rgb>>16,(rgb>>8)&255,rgb&255,alpha)
                    .uv(u,v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(0,1,0).endVertex();
        }
    }

    static void anticipation(LegendaryBlackDragon dragon,Move m,float t,float partial,float yaw,BlackDragonCast cast,PoseStack ps,MultiBufferSource out){
        if(m==Move.REST || t<0 || OutsiderShaderCompat.shadowPass())return;
        if(m==Move.CROSS && BlackDragonFlight.fire(m,t)>.02f){
            if(mouths.size()>=16)mouths.removeFirst();
            mouths.addLast(dragon.getPosition(partial).add(cast.lips));
        }
        if(m==Move.TAIL && t>=30 && t<59){
            Vec3[] tip=BlackDragonSweep.chain(Vec3.ZERO,yaw,t);
            Vec3[] last=BlackDragonSweep.chain(Vec3.ZERO,yaw,Math.max(30,t-1.2));
            var vc=OutsiderShaderCompat.translucentGlow(out);
            for(int i=4;i<tip.length-1;i++){
                int alpha=(int)(104*pulse(t,38,43,51,58)*i/17);
                strip(ps,vc,tip[i],alpha);strip(ps,vc,tip[i+1],alpha);
                strip(ps,vc,last[i+1],0);strip(ps,vc,last[i],0);
            }
            return;
        }
        if(m!=Move.BREATH && m!=Move.VOLLEY && m!=Move.HOVER_FIRE && m!=Move.CROSS)return;
        float pulse=(float)pulse(t,4,m.hit-9,m.hit-2,m.hit+2);
        if(m==Move.VOLLEY || m==Move.HOVER_FIRE){
            for(int shot=1;shot<=2;shot++){
                int at=m.hit+19*shot;
                pulse=Math.max(pulse,(float)pulse(t,at-12,at-4,at-1,at+2));
            }
        }else if(m==Move.CROSS){
            for(int pass=1;pass<=2;pass++){
                int at=m.hit+BlackDragonFlight.PERIOD*pass;
                pulse=Math.max(pulse,(float)pulse(t,at-16,at-5,at-1,at+2));
            }
        }
        if(pulse<=0)return;
        var mc=Minecraft.getInstance();
        Vec3 mouth=cast.lips;
        var vc=out.getBuffer(RenderType.entityTranslucentEmissive(SMOKE));
        ps.pushPose();ps.translate(mouth.x,mouth.y,mouth.z);ps.mulPose(mc.gameRenderer.getMainCamera().rotation());
        puff(ps,vc,1.6f+1.8f*pulse,0xbf0408,(int)(224*pulse));
        for(int i=0;i<15;i++){
            double u=(i*.618+t*.061)%1,a=i*2.4+t*.09;
            ps.pushPose();ps.translate(Math.sin(a)*u*4,Math.cos(a)*u*4,u*.6);
            puff(ps,vc,.46f,i%3==0?0xff6017:0xe30904,(int)(pulse*(1-u)*255));
            ps.popPose();
        }
        ps.popPose();
    }
    private static void strip(PoseStack ps,VertexConsumer v,Vec3 p,int alpha){
        v.vertex(ps.last().pose(),(float)p.x,(float)p.y,(float)p.z).color(154,97,231,alpha).endVertex();
    }
}
