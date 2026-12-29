package com.sourceofmystery.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.pipeline.TextureTarget;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import com.mojang.blaze3d.vertex.*;
import com.sourceofmystery.cinematic.BlackDragonTimeline;
import com.sourceofmystery.cinematic.BlackDragonFlight;
import com.sourceofmystery.sound.ModSounds;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.sounds.SoundSource;
import com.sourceofmystery.entity.LegendaryBlackDragon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** View-relative pressure from an on-screen roar. No world scan or camera control. */
@Mod.EventBusSubscriber(modid="sourceofmystery",value=Dist.CLIENT)
public final class BlackDragonPressure {
    static ShaderInstance shader;
    private static LegendaryBlackDragon roaring;
    private record Landing(ClientLevel level,Vec3 at,long start,float strength){}
    private static Landing landing;

    public static void land(LegendaryBlackDragon dragon,byte event){
        var mc=Minecraft.getInstance();
        ClientLevel level=mc.level;
        if(level==null || level!=dragon.level() || mc.player==null || !mc.player.isAlive())return;
        Vec3 at=dragon.position();
        float strength=BlackDragonFlight.strength(event);
        double distance=mc.player.position().distanceTo(at);
        if(strength==0 || distance>=BlackDragonFlight.TREMOR_RANGE)return;
        long now=level.getGameTime();
        if(landing==null || landing.level!=level ||
                landing.strength*BlackDragonFlight.tremor(now-landing.start,mc.player.position().distanceTo(landing.at))
                        <=strength*BlackDragonFlight.tremor(0,distance))
            landing=new Landing(level,at,now,strength);
        if(!dragon.isSilent())level.playLocalSound(at.x,at.y,at.z,ModSounds.BLACK_LANDING.get(),
                SoundSource.HOSTILE,8f,1.09f-.14f*strength,false);
        // Use the surface material at each contact. Skip unloaded chunks and gaps in the island.
        int count=distance<64?48:24;
        for(int i=0;i<count;i++){
            double angle=i*2.39996323,r=5+level.random.nextDouble()*12;
            double dx=Math.cos(angle),dz=Math.sin(angle);
            double x=at.x+dx*r,z=at.z+dz*r;
            var pos=BlockPos.containing(x,at.y+1,z);
            if(!level.hasChunkAt(pos))continue;
            for(int j=0;j<7;j++,pos=pos.below()){
                var state=level.getBlockState(pos);
                if(!state.blocksMotion())continue;
                double y=pos.getY()+1.1;
                level.addParticle(ParticleTypes.CLOUD,true,x,y,z,dx*.51*strength,.085+level.random.nextDouble()*.14,dz*.51*strength);
                if(distance<64)level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK,state),true,
                        x,y,z,dx*.42,.24+level.random.nextDouble()*.38,dz*.42);
                break;
            }
        }
    }
    private static void shakeLanding(ViewportEvent.ComputeCameraAngles e){
        var hit=landing;
        if(hit==null)return;
        var mc=Minecraft.getInstance();
        double age=hit.level.getGameTime()-hit.start+e.getPartialTick();
        if(hit.level!=mc.level || mc.player==null || !mc.player.isAlive() || age<0 || age>=BlackDragonFlight.TREMOR_TICKS){
            landing=null;
            return;
        }
        double power=hit.strength*mc.options.screenEffectScale().get()
                *BlackDragonFlight.tremor(age,mc.player.position().distanceTo(hit.at));
        if(power<=0)return;
        // Short downward kick followed by slower lateral aftershocks, independent of gaze.
        double kick=BlackDragonTimeline.impactKick(age);
        e.setPitch(e.getPitch()+(float)(power*(4.9*kick+1.68*Math.cos(age*2.16)+.86*Math.sin(age*.96))));
        e.setYaw(e.getYaw()+(float)(power*(.96*Math.sin(age*1.79)+.42*Math.sin(age*.81))));
        e.setRoll(e.getRoll()+(float)(power*(-2.28*kick+.92*Math.sin(age*1.33))));
    }
    private static double fov=70;
    private static TextureTarget sceneCopy;
    private record Wave(float age,float weight,float x,float y,boolean impact){}
    static void report(LegendaryBlackDragon dragon){roaring=dragon;}
    @SubscribeEvent public static void disconnect(ClientPlayerNetworkEvent.LoggingOut e){
        roaring=null;landing=null;
        if(sceneCopy!=null){sceneCopy.destroyBuffers();sceneCopy=null;}
    }
    @SubscribeEvent public static void lens(ViewportEvent.ComputeFov e){
        if(e.usedConfiguredFov())fov=e.getFOV();
    }
    private static Wave sample(float partial){
        var mc=Minecraft.getInstance();
        if(mc.level==null || mc.player==null || !mc.player.isAlive())return null;
        Vec3 origin=BlackDragonDirector.roarPosition();
        float age=BlackDragonDirector.roarAge();
        boolean entrance=origin!=null;
        float contact=BlackDragonDirector.impactAge();
        boolean impact=contact>=0 && contact<9;
        if(impact){
            age=contact;
            origin=BlackDragonDirector.impactPosition();
        }else if(origin==null){
            var d=roaring;
            if(d==null)return null;
            if(d.level()!=mc.level || !d.isAlive() || d.move()!=LegendaryBlackDragon.Move.ROAR){
                roaring=null;
                return null;
            }
            float t=d.age(partial);
            age=t-d.move().hit;
            if(age<0 || age>=BlackDragonTimeline.ATTACK_END){roaring=null;return null;}
            origin=com.sourceofmystery.cinematic.BlackDragonStance.combat(d.move(),t)
                    .point(d.getPosition(partial),d.getYRot(),7.82,11.23);
        }
        var camera=mc.gameRenderer.getMainCamera();
        Vec3 delta=origin.subtract(camera.getPosition());
        double dist=delta.length();
        if(dist<.01 || dist>128)return null;
        var dir=delta.normalize().toVector3f();
        float dot=dir.dot(camera.getLookVector());
        double power=impact?BlackDragonTimeline.ease(dot,.48,.89)*(1-BlackDragonTimeline.ease(dist,70,128))
                *(1-BlackDragonTimeline.ease(age,1,9)):BlackDragonTimeline.pressure(dot,dist,age,entrance);
        power*=mc.options.screenEffectScale().get();
        if(power<=0)return null;
        double aperture=Math.tan(Math.toRadians(fov)*.5)*dot;
        if(aperture<.001)return null;
        double aspect=(double)mc.getWindow().getWidth()/Math.max(1,mc.getWindow().getHeight());
        double x=-dir.dot(camera.getLeftVector())/(aspect*aperture);
        double y=dir.dot(camera.getUpVector())/aperture;
        power*=1-BlackDragonTimeline.ease(Math.max(Math.abs(x),Math.abs(y)),.78,1.02);
        if(power<=0)return null;
        return new Wave(age,(float)power,(float)(.5+.5*x),(float)(.5+.5*y),impact);
    }
    @SubscribeEvent public static void tremor(ViewportEvent.ComputeCameraAngles e){
        shakeLanding(e);
        Wave wave=sample((float)e.getPartialTick());
        if(wave==null || wave.impact)return;
        float amp=wave.weight*(.61f+2.0f*(float)Math.exp(-wave.age*.29));
        e.setPitch(e.getPitch()+amp*(float)Math.sin(wave.age*2.12));
        e.setYaw(e.getYaw()+amp*.42f*(float)Math.sin(wave.age*1.38));
        e.setRoll(e.getRoll()+amp*.56f*(float)Math.sin(wave.age*1.51));
    }
    // Copy the scene on the GPU before HUD rendering. Sampling the active attachment
    // would feed the distorted pixels back into the same pass.
    @SubscribeEvent public static void shock(RenderLevelStageEvent e){
        if(shader==null || e.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL || OutsiderShaderCompat.shadowPass())return;
        // Allocate and warm the full-screen pass behind the opaque void hold.
        Wave wave=sceneCopy==null && BlackDragonDirector.voidHold()
                ?new Wave(0,0,.5f,.5f,false):sample(e.getPartialTick());
        if(wave==null)return;
        var scene=Minecraft.getInstance().getMainRenderTarget();
        int w=scene.width,h=scene.height;
        if(w<=0 || h<=0 || GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)!=scene.frameBufferId)return;
        var previous=RenderSystem.getShader();
        int tex=RenderSystem.getShaderTexture(0);
        boolean depth=GL11.glIsEnabled(GL11.GL_DEPTH_TEST),blend=GL11.glIsEnabled(GL11.GL_BLEND);
        boolean mask=GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        try{
            if(sceneCopy==null)sceneCopy=new TextureTarget(w,h,false,Minecraft.ON_OSX);
            else if(sceneCopy.width!=w || sceneCopy.height!=h)sceneCopy.resize(w,h,Minecraft.ON_OSX);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,scene.frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,sceneCopy.frameBufferId);
            GL30.glBlitFramebuffer(0,0,w,h,0,0,w,h,GL11.GL_COLOR_BUFFER_BIT,GL11.GL_NEAREST);
            scene.bindWrite(false);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableBlend();
            RenderSystem.setShader(()->shader);
            RenderSystem.setShaderTexture(0,sceneCopy.getColorTextureId());
            shader.safeGetUniform("Origin").set(wave.x,wave.y);
            shader.safeGetUniform("Pulse").set((float)w/h,wave.age/20f,wave.weight,wave.impact?1f:0f);
            var b=Tesselator.getInstance().getBuilder();
            b.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
            b.vertex(-1,-1,0).endVertex();b.vertex(1,-1,0).endVertex();
            b.vertex(1,1,0).endVertex();b.vertex(-1,1,0).endVertex();
            BufferUploader.drawWithShader(b.end());
        }finally{
            scene.bindWrite(false);
            if(blend)RenderSystem.enableBlend();else RenderSystem.disableBlend();
            RenderSystem.depthMask(mask);
            if(depth)RenderSystem.enableDepthTest();else RenderSystem.disableDepthTest();
            RenderSystem.setShaderTexture(0,tex);
            RenderSystem.setShader(()->previous);
        }
    }
}
