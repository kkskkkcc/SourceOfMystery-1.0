package com.sourceofmystery.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import com.sourceofmystery.entity.LegendaryBlackDragon;
import com.sourceofmystery.network.BlackDragonPacket;
import com.sourceofmystery.network.BlackFlamePacket;
import net.minecraft.client.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.core.particles.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;
import java.util.*;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;

@Mod.EventBusSubscriber(modid="sourceofmystery",value=Dist.CLIENT)
public final class BlackDragonDirector {
    private static final ResourceLocation CLOUD=new ResourceLocation("sourceofmystery","textures/effect/weather/normal_cloud.png");
    private static final int[] TIMES={0,DARK,EYES,RETURN,RISE,SPIRAL,DIVE-8,IMPACT,BELLOW-20,BELLOW};
    private static final String[] CLIPS={"descent","pulse","sting","quake","rise","hover","plunge","landing","inhale","disperse"};
    private static final List<SoundInstance> sounds=new ArrayList<>();
    private static final DustParticleOptions RED=new DustParticleOptions(new Vector3f(.96f,.008f,.004f),2.6f);
    private static final DustParticleOptions COAL=new DustParticleOptions(new Vector3f(.018f,.002f,.005f),3.3f);
    private static ClientLevel world;
    private static BlackDragonPacket scene;
    private static Marker cam;
    private static Entity previous;
    private static CameraType view;
    private static boolean hud,owned,prepared;
    private static float time,clock,fov;
    private static int cue,heartbeat;
    private static Vec3 radial,side,launch,initialLook;
    private record Shot(Vec3 pos,float yaw,float pitch,float bank,float flight,float bend,float crush,float roar){}
    private static Shot shot;
    private static boolean locked(){return world!=null && !free(time);}
    public static void receive(BlackDragonPacket p) {
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null||mc.level.dimension()!=Level.END)return;
        if(p.tick()>=END){if(scene!=null && scene.start()==p.start())stop();return;}
        if(world==mc.level && scene!=null && scene.start()==p.start()) {
            heartbeat=0;
            if(Math.abs(clock-p.tick())>3)clock=p.tick();
            return;
        }
        if(DivineCGDirector.active() || OfferingIntroDirector.active() || ClientCinematicCache.active())return;
        stop();
        world=mc.level; prepared=false; fov=0; scene=p; clock=time=p.tick();cue=heartbeat=0;
        while(cue<TIMES.length && TIMES[cue]<p.tick()-2)cue++;
        cam=new Marker(EntityType.MARKER,world);
        radial=horizontal(p.landing()).normalize();
        side=new Vec3(-radial.z,0,radial.x);
        launch=p.landing();
        initialLook=mc.player.getLookAngle();
        mc.getMusicManager().stopPlaying();
    }
    private static Vec3 horizontal(Vec3 v){return new Vec3(v.x,0,v.z);}
    private static void release(){
        if(!owned)return;
        var mc=Minecraft.getInstance();owned=false;
        if((mc.getCameraEntity()==cam || mc.getCameraEntity()==mc.player) && mc.player!=null)
            mc.setCameraEntity(previous!=null && previous.level()==mc.level && !previous.isRemoved()?previous:mc.player);
        mc.options.setCameraType(view);mc.options.hideGui=hud;mc.mouseHandler.setIgnoreFirstMove();
        previous=null;
    }
    private static void stop(){
        release();
        var mc=Minecraft.getInstance();
        for(var sound:sounds)mc.getSoundManager().stop(sound);
        sounds.clear();world=null;scene=null;cam=null;shot=null;
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){stop();}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(world==null||e.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();
        if(mc.level!=world || mc.player==null || !mc.player.isAlive() || mc.player.position().horizontalDistanceSqr()>160*160){
            stop();return;
        }
        if(!mc.isPaused()){
            clock++;
            if(++heartbeat>100 || clock>END+5)stop();
        }
    }
    @SubscribeEvent public static void frame(TickEvent.RenderTickEvent e){
        var mc=Minecraft.getInstance();
        if(world==null||e.phase!=TickEvent.Phase.START)return;
        if(mc.level!=world||mc.player==null||!mc.player.isAlive()){stop();return;}
        if(!mc.isPaused())time=Math.min(END,clock+e.renderTickTime);
        while(cue<TIMES.length && time>=TIMES[cue]){
            var sound=new SimpleSoundInstance(new ResourceLocation("sourceofmystery","black_dragon."+CLIPS[cue]),
                    SoundSource.HOSTILE,1,1,RandomSource.create(),false,0,SoundInstance.Attenuation.NONE,0,0,0,true);
            sounds.add(sound);mc.getSoundManager().play(sound);cue++;
        }
        shot=time<RISE?null:dragon(time);
        if(free(time)){release();initialLook=mc.player.getLookAngle();return;}
        if(!owned) {
            previous=mc.getCameraEntity();view=mc.options.getCameraType();hud=mc.options.hideGui;
            mc.options.hideGui=false;mc.options.setCameraType(CameraType.FIRST_PERSON);owned=true;
        }
        if(time>=LOCK){
            if(mc.getCameraEntity()!=mc.player)mc.setCameraEntity(mc.player);
        }else if(mc.getCameraEntity()!=cam)mc.setCameraEntity(cam);
        camera(mc,time);
    }
    private static float yaw(Vec3 d){return (float)Math.toDegrees(Math.atan2(-d.x,d.z));}
    private static void aim(Vec3 at,Vec3 target,double lens){
        Vec3 d=target.subtract(at);
        cam.setPos(at);cam.xo=cam.xOld=at.x;cam.yo=cam.yOld=at.y;cam.zo=cam.zOld=at.z;
        cam.setYRot(cam.yRotO=yaw(d));cam.setXRot(cam.xRotO=(float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
        fov=(float)lens;
    }
    private static Shot dragon(float t){
        Vec3 ground=scene.landing();
        if(t<IMPACT){
            // Both passes share a fixed vertical axis through the landing point.
            // Pitch rotates the bind-space spine onto Y, bank twists around that spine.
            double rise=-158+218*ascent(t)+77*ease(t,RISE+6,ALIGN);
            double altitude=rise*(1-plunge(t));
            float roll=(float)(1080*(revolution(t)-1)+360*corkscrew(t));
            float arch=(float)(.35+.36*ease(t,ALIGN,DIVE));
            return new Shot(launch.add(0,altitude,0),scene.yaw(),verticalPitch(t),roll,1-plant(t),
                    arch,settle(t),(float)(.19*pulse(t,ALIGN,ALIGN+6,ALIGN+10,DIVE)));
        }
        return new Shot(ground,scene.yaw(),0,0,0,landingLook(t),settle(t),voice(t-BELLOW,true));
    }
    private static void camera(Minecraft mc,float t){
        Vec3 eye=mc.player.getEyePosition();
        if(t<RETURN){
            double u=ramp(t,0,DARK),drop=u*u*u;
            Vec3 at=radial.scale(74+35*ease(u,0,.69)-52*ease(u,.71,1)).add(side.scale(-30+30*u)).add(0,109-188*drop,0);
            aim(at,at.add(radial.scale(-34)).add(0,-29+36*ease(u,.53,1),0),63+24*drop);return;
        }
        // Keep the real player camera at eye height. Only the gaze turns, never the viewpoint.
        Vec3 look=launch.add(0,31,0).subtract(eye);
        float u=(float)ease(t,LOCK,RISE-3);
        float fromPitch=(float)-Math.toDegrees(Math.atan2(initialLook.y,initialLook.horizontalDistance()));
        float toPitch=(float)-Math.toDegrees(Math.atan2(look.y,look.horizontalDistance()));
        mc.player.setYRot(mc.player.yRotO=Mth.rotLerp(u,yaw(initialLook),yaw(look)));
        mc.player.setXRot(mc.player.xRotO=Mth.lerp(u,fromPitch,toPitch));
        fov=Mth.lerp(u,mc.options.fov().get().floatValue(),58f);
    }

    @SubscribeEvent public static void draw(RenderLevelStageEvent e){
        if(world==null||e.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES||OutsiderShaderCompat.shadowPass())return;
        // Warm up both vertex buffers and lazy textures under the opaque void hold.
        // The first draw must not swallow the brief emergence on a cold driver.
        if(time>=RETURN && time<CLEAR)
            BlackDragonStorm.sky(e.getCamera(),time,radial,scene.landing(),shot==null?null:shot.pos);
        boolean warm=!prepared && time>=DARK && time<EYES-8;
        if(shot==null && !warm)return;
        Vec3 eye=e.getCamera().getPosition();
        Vec3 d=warm?new Vec3(0,-256,0):shot.pos.subtract(eye);
        var ps=e.getPoseStack();var out=Minecraft.getInstance().renderBuffers().bufferSource();
        ps.pushPose();
        try{
            ps.translate(d.x,d.y,d.z);
            if(warm){
                BlackDragonRig.draw(ps,out,0,0,0,0,LegendaryBlackDragon.Move.REST,0,0,0,0,0,
                        false,LightTexture.FULL_BRIGHT,0,0,0,0,null);
                out.endBatch();
                prepared=true;
                return;
            }
            boolean launchFlash=time>=RISE && time<RELEASE+1;
            if(launchFlash || wake(time)>0){
                // Sample two points on the actual flight path, even at low frame rates.
                float lag=launchFlash?.50f:1.12f;
                BlackDragonRig.streak(dragon(Math.max(RISE,time-lag)).pos.subtract(shot.pos),
                        dragon(Math.max(RISE,time-2*lag)).pos.subtract(shot.pos));
            }
            BlackDragonRig.drawIntro(ps,out,shot.yaw,shot.pitch,shot.bank,time,LegendaryBlackDragon.Move.REST,0,
                    shot.flight,shot.bend,shot.crush,shot.roar,launchFlash || wake(time)>0 || d.lengthSqr()>95*95,LightTexture.FULL_BRIGHT,0,0,0,0,scene.landing());
            if(time>=IMPACT && time<CLEAR){
                BlackDragonStorm.debris(ps,out,time-IMPACT,shot.yaw);
                out.endBatch();
                smoke(ps,out,e.getCamera(),time-IMPACT);
                out.endBatch();
                BlackDragonRig.smokeEyes(ps,out,shot.yaw,time);
            }
            out.endBatch();
        }finally{ps.popPose();}
    }
    private static void smoke(PoseStack ps,MultiBufferSource out,Camera camera,float t){
        VertexConsumer vc=out.getBuffer(RenderType.entityTranslucentEmissive(CLOUD));
        double push=ease(time,BELLOW,CLEAR);
        double radius=20+18*(1-Math.exp(-t*.49))+56*push;
        float alpha=(float)cloud(time);
        // A low rolling front travels out from both forepaws before the plume rises.
        BlackDragonStorm.dust(ps,vc,camera,t,scene.yaw());
        for(int i=0;i<96;i++){
            double a=i*2.39996,r=radius*(.36+.64*(i%13)/12.);
            double rise=1-Math.exp(-t*(.38+.043*(i%6)));
            double y=1+(.36+.64*rise)*(3+(i%8)*4.35)+1.5*Math.sin(i*41+t*.15)+push*8;
            float size=(float)(12+i%6+rise*(5+i%4)-push*6);
            ps.pushPose();ps.translate(Math.cos(a)*r,y,Math.sin(a)*r);ps.mulPose(camera.rotation());
            ps.mulPose(Axis.ZP.rotation((float)a+t*.007f));
            for(int k=0;k<4;k++){
                int u=k==1||k==2?1:0,v=k<2?1:0;
                vc.vertex(ps.last().pose(),(2*u-1)*size,(1-2*v)*size,0).color(157+i%42,146+i%35,141+i%38,(int)(alpha*248))
                        .uv(u,v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(0,1,0).endVertex();
            }
            ps.popPose();
        }
    }
    public static void flame(BlackFlamePacket p){
        var l=Minecraft.getInstance().level;
        if(l==null)return;
        var rand=l.random;
        int count=p.impact()?7:Math.min(60,6+(int)p.from().distanceTo(p.to()));
        for(int i=0;i<count;i++){
            double u=(double)i/count;
            Vec3 v=p.from().lerp(p.to(),u);
            double r=p.impact()?.72:.16+u*.92;
            double x=v.x+rand.nextGaussian()*r,y=v.y+rand.nextGaussian()*r,z=v.z+rand.nextGaussian()*r;
            l.addParticle(i%3==0?RED:COAL,true,x,y,z,0,.07,0);
            if(i%4==0)l.addParticle(ParticleTypes.LARGE_SMOKE,true,x,y,z,rand.nextGaussian()*.12,.15,rand.nextGaussian()*.12);
        }
        if(p.impact())l.addParticle(ParticleTypes.EXPLOSION,true,p.to().x,p.to().y,p.to().z,0,0,0);
    }

    @SubscribeEvent public static void movement(MovementInputUpdateEvent e){
        if(locked()){var i=e.getInput();i.leftImpulse=i.forwardImpulse=0;i.left=i.right=i.up=i.down=i.jumping=i.shiftKeyDown=false;}
    }
    @SubscribeEvent public static void hand(RenderHandEvent e){if(locked() && time<RETURN)e.setCanceled(true);}
    @SubscribeEvent public static void interact(InputEvent.InteractionKeyMappingTriggered e){if(locked()){e.setCanceled(true);e.setSwingHand(false);}}
    @SubscribeEvent public static void overlay(RenderGuiOverlayEvent.Pre e){if(locked() && time<RETURN)e.setCanceled(true);}
    private static double facingShot(){
        if(shot==null)return 0;
        Camera cam=Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 direction=shot.pos.add(0,11,0).subtract(cam.getPosition()).normalize();
        var look=cam.getLookVector();
        return ease(direction.x*look.x()+direction.y*look.y()+direction.z*look.z(),.55,.92);
    }
    @SubscribeEvent public static void fov(ViewportEvent.ComputeFov e){
        if(world==null || !e.usedConfiguredFov())return;
        if(locked() && owned)e.setFOV(fov);
        else if(time>=RELEASE && time<RELEASE+7 && cue>0 && fov>0)
            e.setFOV(Mth.lerp(ease(time,RELEASE,RELEASE+7),fov,e.getFOV()));
        else if(shot!=null && time>=SPIRAL && time<IMPACT+14){
            double scale=Minecraft.getInstance().options.screenEffectScale().get()*facingShot();
            double pull=pulse(time,SPIRAL+8,DIVE-9,DIVE+1,IMPACT-2);
            double hit=impactKick(time-IMPACT);
            e.setFOV(e.getFOV()*(1+scale*(-.17*pull+.069*hit+.042*pulse(time,IMPACT-7,IMPACT-2,IMPACT-2,IMPACT))));
        }
    }
    @SubscribeEvent public static void fog(ViewportEvent.RenderFog e){
        if(locked()&&time>=LOCK){e.setNearPlaneDistance(210);e.setFarPlaneDistance(330);e.setCanceled(true);}
    }
    static boolean voidHold(){return world!=null && time>=DARK && time<EYES-8;}
    static float impactAge(){return world==null || shot==null?-1:time-IMPACT;}
    static Vec3 impactPosition(){
        return scene.landing().add(LegendaryBlackDragon.forward(scene.yaw()).scale(14)).add(0,3,0);
    }
    static Vec3 roarPosition(){
        if(world==null || shot==null || time<BELLOW || time>=BELLOW+ROAR_END)return null;
        return com.sourceofmystery.cinematic.BlackDragonStance.landing(time,shot.bend).point(shot.pos,shot.yaw,7.82,11.23);
    }
    static float roarAge(){return time-BELLOW;}
    @SubscribeEvent public static void shake(ViewportEvent.ComputeCameraAngles e){
        if(world==null)return;
        double scale=Minecraft.getInstance().options.screenEffectScale().get();
        double a=ease(time,QUAKE,QUAKE+10)*(1-ease(time,RISE-10,RISE-3))*(.28+1.26*ramp(time,QUAKE,RISE))
                +1.75*pulse(time,RISE+2,RISE+5,RISE+5,RISE+13);
        if(time>=ALIGN && time<DIVE)a+=.57*pulse(time,ALIGN,ALIGN+6,ALIGN+7,DIVE);
        double age=time-IMPACT;
        double kick=impactKick(age);
        if(age>=0)a+=2.65*Math.exp(-age*.20);
        e.setYaw(e.getYaw()+(float)(scale*(a*Math.sin(time*1.85)+1.3*kick)));
        e.setPitch(e.getPitch()+(float)(scale*(a*Math.cos(time*2.42)*.83+6.8*kick)));
        e.setRoll(e.getRoll()+(float)(scale*(a*Math.sin(time*1.37)*.86-3.25*kick)));
    }
    @SubscribeEvent public static void veil(RenderGuiEvent.Post e){
        if(world==null)return;
        var g=e.getGuiGraphics();int w=e.getWindow().getGuiScaledWidth(),h=e.getWindow().getGuiScaledHeight();
        if(time>=RETURN && time<IMPACT+13)
            BlackDragonStorm.lens(g,w,h,time,facingShot());
        if(!locked())return;
        float t=time;
        if(t<RETURN){
            float dark=(float)ease(t,66,DARK);
            if(dark>0)g.fillGradient(0,0,w,h,((int)(dark*255)<<24)|0x020107,((int)(Math.sqrt(dark)*255)<<24)|0x010002);
            if(t>=DARK)BlackDragonGaze.render(g,t-EYES,w,h);
        }
        int bars=t<RETURN?(int)(h*.093*ease(t,0,15)):0;
        g.fill(0,0,w,bars,0xff000000);g.fill(0,h-bars,w,h,0xff000000);
    }
}
