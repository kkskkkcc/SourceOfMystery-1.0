package com.sourceofmystery.client;

import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.cinematic.*;
import com.sourceofmystery.network.*;
import net.minecraft.client.*;
import net.minecraft.Util;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.util.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.resources.ResourceLocation;
import java.util.*;

@Mod.EventBusSubscriber(modid="sourceofmystery",value=Dist.CLIENT)
public final class DivineCGDirector {
    private static ClientLevel world;
    private static Entity savedCamera;
    private static Marker camera;
    private static CameraType savedType;
    private static boolean savedGui,running,returned,achievementShown;
    // Take one timestamp per rendered frame. Server time packets can correct
    // world.getGameTime() mid-shot, but must never seek the film or its cues.
    private static long lastFrameNanos,elapsedNanos;
    private static UUID token;
    private static Vec3 eye,look,origin;
    private static float eyeHeight,savedYaw,savedPitch;
    private static ItemStack armor=ItemStack.EMPTY;
    private static final DivineCGScene SCENE=new DivineCGScene();
    private static final com.mojang.blaze3d.vertex.PoseStack cinematicView=new com.mojang.blaze3d.vertex.PoseStack();
    private static final org.joml.Matrix4f cinematicProjection=new org.joml.Matrix4f();
    private static Vec3 deferredEye;
    private static float deferredFrame;
    private static int nextCue;
    private static final List<SoundInstance> sounds=new ArrayList<>();
    private static long tailStart;
    private static final ResourceLocation CLOUDS=new ResourceLocation("sourceofmystery","textures/cinematic/divine/ascent_clouds.png");
    private DivineCGDirector(){}
    public static boolean active(){return running;}
    public static float seconds(){return running ? elapsedNanos*1.0e-9f : 0;}
    public static void receive(DivineCinematicPacket packet){
        var mc=Minecraft.getInstance();
        if(!packet.start()){if(running&&packet.token().equals(token))stop(false);return;}
        if(running || mc.level==null || mc.player==null || OfferingIntroDirector.active()){
            ModNetwork.CHANNEL.sendToServer(new DivineCinematicDonePacket(packet.token()));return;
        }
        SCENE.prepare();
        world=mc.level;token=packet.token();elapsedNanos=0;eye=mc.player.getEyePosition();look=mc.player.getLookAngle();
        origin=new Vec3(eye.x,eye.y+8192,eye.z);eyeHeight=mc.player.getEyeHeight();savedYaw=mc.player.getYRot();savedPitch=mc.player.getXRot();
        savedCamera=mc.getCameraEntity();savedType=mc.options.getCameraType();savedGui=mc.options.hideGui;
        armor=packet.armor().copy();nextCue=0;sounds.clear();returned=false;achievementShown=false;tailStart=0;
        camera=new Marker(EntityType.MARKER,world){@Override protected float getEyeHeight(Pose pose,EntityDimensions size){return eyeHeight;}};
        position(eye,eye.add(look));mc.player.closeContainer();mc.setScreen(null);
        mc.options.hideGui=false;mc.options.setCameraType(CameraType.FIRST_PERSON);mc.setCameraEntity(camera);running=true;
        mc.getMusicManager().stopPlaying();
        lastFrameNanos=System.nanoTime();
        cue("ascent",1);SourceOfMystery.LOGGER.info("DIVINE_CG_START local camera, vanilla body, 125 seconds with surface-to-orbit ascent");
    }
    private static void returnCamera(){
        var mc=Minecraft.getInstance();
        if(!returned){
            returned=true;mc.setCameraEntity(savedCamera!=null&&savedCamera.level()==mc.level&&!savedCamera.isRemoved()?savedCamera:mc.player);
            mc.options.setCameraType(savedType);mc.options.hideGui=savedGui;
            mc.mouseHandler.setIgnoreFirstMove();
        }
        if(mc.player!=null){mc.player.setYRot(savedYaw);mc.player.yRotO=savedYaw;mc.player.setXRot(savedPitch);mc.player.xRotO=savedPitch;}
    }
    public static void stop(boolean notify){
        if(!running)return;returnCamera();var mc=Minecraft.getInstance();
        if(mc.player!=null&&mc.level==world)achievement();
        for(var sound:sounds)mc.getSoundManager().stop(sound);sounds.clear();
        UUID receipt=token;running=false;world=null;camera=null;armor=ItemStack.EMPTY;SCENE.clear();deferredEye=null;tailStart=Util.getMillis();
        if(notify&&mc.getConnection()!=null)ModNetwork.CHANNEL.sendToServer(new DivineCinematicDonePacket(receipt));
        SourceOfMystery.LOGGER.info("DIVINE_CG_END restored camera and input");
    }
    private static void position(Vec3 p,Vec3 target){
        Vec3 feet=p.subtract(0,eyeHeight,0),d=target.subtract(p);camera.setPos(feet);
        camera.xo=camera.xOld=feet.x;camera.yo=camera.yOld=feet.y;camera.zo=camera.zOld=feet.z;
        float yaw=(float)(Mth.atan2(d.z,d.x)*Mth.RAD_TO_DEG)-90,pitch=(float)(-Mth.atan2(d.y,d.horizontalDistance())*Mth.RAD_TO_DEG);
        camera.setYRot(yaw);camera.yRotO=yaw;camera.setXRot(pitch);camera.xRotO=pitch;
    }
    @SubscribeEvent public static void quietMusic(TickEvent.ClientTickEvent event){
        if(running && event.phase==TickEvent.Phase.END && world.getGameTime()%20==0)
            Minecraft.getInstance().getMusicManager().stopPlaying();
    }
    @SubscribeEvent public static void frame(TickEvent.RenderTickEvent event){
        if(event.phase!=TickEvent.Phase.START)return;
        var mc=Minecraft.getInstance();if(!running)return;
        if(mc.player==null || mc.level!=world || !mc.player.isAlive()){stop(true);return;}

        long now=System.nanoTime();
        if(!mc.isPaused())elapsedNanos+=now-lastFrameNanos;
        lastFrameNanos=now;
        float real=seconds(),t=DivineCGTimeline.storyTime(real);
        if(real>=DivineCGTimeline.END){stop(true);return;}
        if(t>=35.35f){returnCamera();return;}
        if(real<DivineCGTimeline.SPACE_START){
            float u=real/DivineCGTimeline.SPACE_START;
            Vec3 horizontal=new Vec3(look.x,0,look.z).normalize();
            if(horizontal.lengthSqr()<.001)horizontal=new Vec3(-Math.sin(savedYaw*Mth.DEG_TO_RAD),0,Math.cos(savedYaw*Mth.DEG_TO_RAD));
            Vec3 pos=eye.add(horizontal.scale(real*.6)).add(0,u*u*u*u*u*900,0);
            float pitch=DivineCGTimeline.mix(savedPitch,74,DivineCGTimeline.ramp(real,.55f,2.4f))*Mth.DEG_TO_RAD;
            Vec3 direction=horizontal.scale(Mth.cos(pitch)).add(0,-Mth.sin(pitch),0);
            position(pos,pos.add(direction));
        } else {
            var sample=real>=DivineCGTimeline.ORBIT_START?DivineCGTrack.camera(t):null;
            if(sample!=null){
                var v=sample.values;position(origin.add(v[1],v[2],v[3]),origin.add(v[4],v[5],v[6]));
            } else {
                var shot=real<DivineCGTimeline.ORBIT_START?DivineCGTimeline.ascentShot(real):DivineCGTimeline.shot(t);
                position(origin.add(shot.eye()),origin.add(shot.look()));
            }
        }
        if(mc.getCameraEntity()!=camera)mc.setCameraEntity(camera);
        var authored=DivineCGTrack.cues();
        while(nextCue<authored.size() && t>=authored.get(nextCue).time()){
            var c=authored.get(nextCue++);
            if(real-DivineCGTimeline.realTime(c.time())<.56f || !c.sound().startsWith("step"))
                cue(c.sound(),c.volume());
        }
        if(t>=DivineCGTimeline.EQUIP)achievement();
    }
    private static void achievement(){if(!achievementShown){achievementShown=true;Minecraft.getInstance().getToasts().addToast(new DivineAscensionToast());}}
    private static void cue(String name,float volume){
        if(DivineCGSounds.event(name)==null)return;
        var s=new SimpleSoundInstance(DivineCGSounds.event(name).getLocation(),net.minecraft.sounds.SoundSource.PLAYERS,volume,1,RandomSource.create(),false,0,SoundInstance.Attenuation.NONE,0,0,0,true);
        sounds.add(s);Minecraft.getInstance().getSoundManager().play(s);
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent e){
        // AFTER_ENTITIES carries the world-view pose; AFTER_LEVEL in this Forge
        // version carries a projection stack and would project the scene twice.
        if(!running || returned || seconds()<DivineCGTimeline.SPACE_START || e.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES || OutsiderShaderCompat.shadowPass())return;
        var view=e.getPoseStack();
        Vec3 at=e.getCamera().getPosition();
        if(OutsiderShaderCompat.active()){
            // Preserve Forge's actual view (including roll and shake), then composite
            // after the shader pack has finished fog and exposure on the real world.
            cinematicProjection.set(RenderSystem.getProjectionMatrix());
            cinematicView.last().pose().set(view.last().pose());
            cinematicView.last().normal().set(view.last().normal());
            deferredFrame=e.getPartialTick();deferredEye=at;
        }else{
            SCENE.render(view,at,e.getPartialTick(),origin,DivineCGTimeline.storyTime(seconds()),armor);
        }
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void afterShaders(RenderGuiEvent.Pre e){
        Vec3 at=deferredEye;deferredEye=null;
        if(at==null||!running||returned)return;
        e.getGuiGraphics().flush();
        var mv=RenderSystem.getModelViewStack();
        RenderSystem.backupProjectionMatrix();
        mv.pushPose();
        float near=RenderSystem.getShaderFogStart(),far=RenderSystem.getShaderFogEnd();
        try{
            mv.setIdentity();RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(cinematicProjection,com.mojang.blaze3d.vertex.VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.setShaderFogStart(500);RenderSystem.setShaderFogEnd(4096);
            RenderSystem.depthMask(true);RenderSystem.enableDepthTest();
            RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT,Minecraft.ON_OSX);
            SCENE.render(cinematicView,at,deferredFrame,origin,DivineCGTimeline.storyTime(seconds()),armor);
        }finally{
            RenderSystem.setShaderFogStart(near);RenderSystem.setShaderFogEnd(far);
            mv.popPose();RenderSystem.applyModelViewMatrix();RenderSystem.restoreProjectionMatrix();
            RenderSystem.setShaderColor(1,1,1,1);
            RenderSystem.defaultBlendFunc();RenderSystem.enableDepthTest();
        }
    }
    @SubscribeEvent public static void input(MovementInputUpdateEvent e){if(running){var i=e.getInput();i.forwardImpulse=i.leftImpulse=0;i.up=i.down=i.left=i.right=i.jumping=i.shiftKeyDown=false;}}
    @SubscribeEvent public static void hand(RenderHandEvent e){if(running)e.setCanceled(true);}
    @SubscribeEvent public static void scroll(InputEvent.MouseScrollingEvent e){if(running)e.setCanceled(true);}
    @SubscribeEvent public static void screen(ScreenEvent.Opening e){if(running&&e.getNewScreen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)e.setCanceled(true);}
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){if(running)stop(false);tailStart=0;}
    @SubscribeEvent public static void interact(InputEvent.InteractionKeyMappingTriggered e){if(running){e.setCanceled(true);e.setSwingHand(false);}}
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void key(InputEvent.Key e){if(running&&e.getKey()==GLFW.GLFW_KEY_ESCAPE&&e.getAction()==GLFW.GLFW_PRESS)stop(true);}
    @SubscribeEvent public static void overlay(RenderGuiOverlayEvent.Pre e){if(running)e.setCanceled(true);}
    @SubscribeEvent public static void name(RenderNameTagEvent e){if(running)e.setResult(Event.Result.DENY);}
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void player(RenderPlayerEvent.Pre e){if(running&&e.getEntity()==Minecraft.getInstance().player)e.setCanceled(true);}
    @SubscribeEvent public static void fov(ViewportEvent.ComputeFov e){if(running&&!returned){float real=seconds(),t=DivineCGTimeline.storyTime(real);var sample=real>=DivineCGTimeline.ORBIT_START?DivineCGTrack.camera(t):null;e.setFOV(real<DivineCGTimeline.SPACE_START?DivineCGTimeline.mix((float)e.getFOV(),80,DivineCGTimeline.ramp(real,0,DivineCGTimeline.SPACE_START)):real<DivineCGTimeline.ORBIT_START?DivineCGTimeline.ascentShot(real).fov():sample!=null?sample.values[7]:DivineCGTimeline.shot(t).fov());}}
    @SubscribeEvent public static void bank(ViewportEvent.ComputeCameraAngles e) {
        if(!running||returned)return;
        float r=seconds(),t=DivineCGTimeline.storyTime(r);
        double roll=-5.5*Math.sin(Math.PI*DivineCGTimeline.ramp(r,1,6.9f))
                +6.5*Math.sin(2*Math.PI*DivineCGTimeline.ramp(t,4,8));
        for(int i=0;i<5;i++){
            float age=r-DivineCGTimeline.realTime(5.54f+i*.6f);
            if(age>=0 && age<.55)roll+=Math.sin(age*27)*Math.exp(-age*8)*1.32;
        }
        float effects=Minecraft.getInstance().options.screenEffectScale().get().floatValue();
        if(t>=8.46f && t<9.54f && effects>0){
            // A deterministic frequency sweep, independent of render rate.
            // Hard stop at absorption. Honour the vanilla screen effects slider.
            double u=Mth.clamp((r-49.5)/8.5,0,1),p=2*Math.PI*(3.25*(r-49.5)+3.1*u*u*8.5);
            double force=u*u*(1-DivineCGTimeline.ramp(t,9.40f,9.54f));
            e.setYaw(e.getYaw()+(float)(effects*force*(1.14*Math.sin(p)+.45*Math.sin(p*1.72))));
            e.setPitch(e.getPitch()+(float)(effects*force*(.94*Math.cos(p*1.16)+.32*Math.sin(p*1.79))));
            roll+=force*(2.34*Math.sin(.67*p)+.67*Math.cos(p*1.41));
        }
        e.setRoll(e.getRoll()+(float)roll*effects);
    }
    @SubscribeEvent public static void fog(ViewportEvent.ComputeFogColor e){if(running&&seconds()>=DivineCGTimeline.SPACE_START&&!returned){e.setRed(0);e.setGreen(0);e.setBlue(0);}}
    @SubscribeEvent public static void fogRange(ViewportEvent.RenderFog e){if(running&&seconds()>=DivineCGTimeline.SPACE_START&&!returned){e.setNearPlaneDistance(500);e.setFarPlaneDistance(4096);e.setCanceled(true);}}
    @SubscribeEvent public static void gui(RenderGuiEvent.Post e){
        var mc=Minecraft.getInstance();int w=mc.getWindow().getGuiScaledWidth(),h=mc.getWindow().getGuiScaledHeight();
        if(!running){if(tailStart>0){
            float a=1-DivineCGTimeline.ramp((Util.getMillis()-tailStart)*.001f,0,.57f);
            if(a<=0)tailStart=0;
            else e.getGuiGraphics().fill(0,0,w,h,(int)(a*255)<<24);
        }return;}
        float real=seconds(),t=DivineCGTimeline.storyTime(real);ascentClouds(e.getGuiGraphics(),w,h,real);
        int bar=(int)(h*.095f*DivineCGTimeline.ramp(real,0,.6f));
        e.getGuiGraphics().fill(0,0,w,bar,0xff000000);e.getGuiGraphics().fill(0,h-bar,w,h,0xff000000);
        float flash=.34f*DivineCGTimeline.ramp(t,9.48f,9.56f)*(1-DivineCGTimeline.ramp(t,9.56f,9.75f))
                +.64f*DivineCGTimeline.ramp(t,24.48f,24.69f)*(1-DivineCGTimeline.ramp(t,24.69f,24.89f));
        if(flash>.002)e.getGuiGraphics().fill(0,0,w,h,((int)(flash*255)<<24)|0xfff7df);
        float end=DivineCGTimeline.ramp(t,35,35.35f);
        float black=end;
        if(black>.002)e.getGuiGraphics().fill(0,0,w,h,((int)(black*255)<<24));
        float title=DivineCGTimeline.ramp(real,.32f,.86f)*(1-DivineCGTimeline.ramp(real,1.9f,2.46f));
        if(title>.035f)e.getGuiGraphics().drawCenteredString(mc.font,"神 威   ·   天 佑",w/2,h-bar-19,((int)(title*255)<<24)|0xf4e2b7);
    }
    private static void ascentClouds(net.minecraft.client.gui.GuiGraphics g,int w,int h,float real){
        if(real>7)return;
        // Atmospheric light thins continuously as the planet's limb comes into view.
        if(real>=DivineCGTimeline.SPACE_START){
            int haze=(int)(110*(1-DivineCGTimeline.ramp(real,4.6f,6.8f)));
            if(haze>0)g.fillGradient(0,0,w,h,(haze<<24)|0x648ebc,(haze<<24)|0xa3c6e5);
        }
        float cloud=DivineCGTimeline.ramp(real,2.35f,3.4f)*(1-DivineCGTimeline.ramp(real,3.95f,5.35f));
        if(cloud<.002)return;
        // Opaque inside the cloud bank across the coordinate handoff, never a black cut.
        int alpha=(int)(cloud*255);
        g.fillGradient(0,0,w,h,(alpha<<24)|0xcad9e6,(alpha<<24)|0xf2f6fa);
        g.flush();RenderSystem.enableBlend();RenderSystem.defaultBlendFunc();
        try {
            RenderSystem.setShaderColor(1,1,1,cloud*.83f);
            g.blit(CLOUDS,0,0,w,h,real*28,-real*96,512,512,512,512);
            RenderSystem.setShaderColor(1,1,1,cloud*.34f);
            g.blit(CLOUDS,0,0,w,h,-real*39+150,real*125,384,384,512,512);
            g.flush();
        } finally {RenderSystem.setShaderColor(1,1,1,1);RenderSystem.disableBlend();}
    }
}
