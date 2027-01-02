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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;
import java.util.*;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;

@Mod.EventBusSubscriber(modid="sourceofmystery",value=Dist.CLIENT)
public final class BlackDragonDirector {
    private static final ResourceLocation CLOUD=new ResourceLocation("sourceofmystery","textures/effect/weather/normal_cloud.png");
    private static final int[] TIMES={
            DARK-100,DARK,EYES,RETURN,
            RISE-2,SPIRAL,IMPACT-40,DIVE-8,
            IMPACT,IMPACT,OPEN,BELLOW-20,
            BELLOW,BELLOW
    };
    private static final String[] CLIPS={
            "descent","pulse","sting","quake",
            "rise","hover","dive","plunge",
            "landing","impact","growl","inhale",
            "intro_roar","disperse"
    };
    private static final float[] VOLUMES={
            1f,1f,1f,1f,
            1f,1f,.92f,.85f,
            1f,.85f,.34f,1f,
            .95f,.62f
    };
    private static final List<SoundInstance> sounds=new ArrayList<>();
    private static final DustParticleOptions RED=new DustParticleOptions(new Vector3f(.96f,.008f,.015f),2.6f);
    private static final DustParticleOptions COAL=new DustParticleOptions(new Vector3f(.018f,.002f,.005f),3.3f);
    private static final int TRAIL_LEN=22;
    private static final Vec3[] LEFT_TRAIL=new Vec3[TRAIL_LEN],RIGHT_TRAIL=new Vec3[TRAIL_LEN],TAIL_TRAIL=new Vec3[TRAIL_LEN];
    private static int trailCount;
    private static float lastTrailTime=-1;
    private static ClientLevel world;
    private static BlackDragonPacket scene;
    private static Long skippedStart;
    public static boolean active(){return world!=null;}
    // A spectator, another cinematic or a camera mod owns this view. Do not
    // reacquire it on the next heartbeat for the same server-authored scene.
    private static boolean otherView(Minecraft mc){
        Entity current=mc.getCameraEntity();
        return (current!=null && current!=mc.player && current!=cam)
                || DomainDirector.active() || DivineCGDirector.active()
                || OfferingIntroDirector.active() || ClientCinematicCache.active();
    }
    private static Marker cam;
    private static Entity previous;
    private static CameraType view;
    private static boolean hud,owned,prepared;
    private static float time,clock,fov;
    private static int cue,heartbeat;
    private static Vec3 launch,initialLook,openingBack;
    private static Vec3 dropOrigin;
    private static float openingPitch,openingFov;
    private static boolean showBack;
    private static double rockTop,rockBottom;
    // Only sample the column once. Hide the inside of solid terrain without
    // moving the camera off its vertical track or drawing a tunnel effect.
    private static void traceIsland(Vec3 origin){
        var pos=new net.minecraft.core.BlockPos.MutableBlockPos();
        rockTop=Double.NEGATIVE_INFINITY;
        rockBottom=Double.POSITIVE_INFINITY;
        for(int y=Mth.floor(origin.y);y>=world.getMinBuildHeight();y--){
            pos.set(Mth.floor(origin.x),y,Mth.floor(origin.z));
            if(!world.getBlockState(pos).canOcclude())continue;
            rockTop=Math.max(rockTop,y+1);
            rockBottom=y;
        }
    }
    private static double rockVeil(){
        if(dropOrigin==null || rockTop<rockBottom)return 0;
        double y=cam.getY();
        return (1-ease(y,rockTop+.35,rockTop+2.1))*ease(y,rockBottom-18,rockBottom-5);
    }
    private record Shot(Vec3 pos,float yaw,float pitch,float bank,float flight,float bend,float crush,float roar){}
    private static Shot shot;
    private static boolean locked(){return world!=null && !free(time);}
    public static boolean locksView(){return locked();}
    public static void receive(BlackDragonPacket p) {
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null||mc.level.dimension()!=Level.END)return;
        if(p.tick()>=END){if(scene!=null && scene.start()==p.start())stop(true);return;}
        if(skippedStart!=null && skippedStart==p.start())return;
        if(world==mc.level && scene!=null && scene.start()==p.start()) {
            heartbeat=0;
            if(Math.abs(clock-p.tick())>3)clock=p.tick();
            return;
        }
        if(otherView(mc)){skippedStart=p.start();return;}
        stop(false);
        world=mc.level; prepared=false; fov=0; scene=p; clock=time=p.tick();cue=heartbeat=0;
        trailCount=0; lastTrailTime=-1;
        while(cue<TIMES.length && TIMES[cue]<p.tick()-2)cue++;
        cam=new Marker(EntityType.MARKER,world);
        launch=offshore(p.landing(),p.yaw());
        initialLook=mc.player.getLookAngle();
        openingPitch=mc.player.getXRot();
        openingFov=mc.options.fov().get();
        openingBack=Vec3.directionFromRotation(0,mc.player.getYRot()).scale(-1);
        dropOrigin=null;
        showBack=false;
        mc.getMusicManager().stopPlaying();
    }
    private static void release(){
        if(!owned)return;
        var mc=Minecraft.getInstance();owned=false;
        if((mc.getCameraEntity()==cam || mc.getCameraEntity()==mc.player) && mc.player!=null)
            mc.setCameraEntity(previous!=null && previous.level()==mc.level && !previous.isRemoved()?previous:mc.player);
        mc.options.setCameraType(view);mc.options.hideGui=hud;mc.mouseHandler.setIgnoreFirstMove();
        previous=null;
    }
    private static void stop(boolean completed){
        release();
        var mc=Minecraft.getInstance();
        if(!completed)for(var sound:sounds)mc.getSoundManager().stop(sound);
        sounds.clear();world=null;scene=null;cam=null;shot=null;trailCount=0;lastTrailTime=-1;
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){stop(false);skippedStart=null;}
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(world==null||e.phase!=TickEvent.Phase.END)return;
        var mc=Minecraft.getInstance();
        if(mc.level!=world || mc.player==null || !mc.player.isAlive() || mc.player.position().horizontalDistanceSqr()>160*160){
            stop(false);return;
        }
        if(!mc.isPaused()){
            clock++;
            if(time>=BELLOW && handoffReady(mc.level)){stop(true);return;}
            if(++heartbeat>100 || clock>END+5)stop(true);
        }
    }
    private static boolean handoffReady(ClientLevel level){
        if(scene==null)return false;
        Vec3 at=scene.landing();
        for(Entity entity:level.entitiesForRendering()){
            if(entity instanceof LegendaryBlackDragon && entity.isAlive()
                    && entity.position().subtract(at).horizontalDistanceSqr()<24*24)return true;
        }
        return false;
    }
    @SubscribeEvent public static void frame(TickEvent.RenderTickEvent e){
        var mc=Minecraft.getInstance();
        if(world==null||e.phase!=TickEvent.Phase.START)return;
        if(mc.level!=world||mc.player==null||!mc.player.isAlive()){stop(false);return;}
        if(otherView(mc)){skippedStart=scene.start();stop(false);return;}
        if(!mc.isPaused())time=Math.min(END,clock+e.renderTickTime);
        while(cue<TIMES.length && time>=TIMES[cue]){
            var sound=new SimpleSoundInstance(new ResourceLocation("sourceofmystery","black_dragon."+CLIPS[cue]),
                    SoundSource.HOSTILE,VOLUMES[cue],1,RandomSource.create(),false,0,SoundInstance.Attenuation.NONE,0,0,0,true);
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
            // The lower ascent is entirely offshore. Bank inward only after clearing the rim.
            double rise=-142+191*ascent(t)+43*ease(t,RISE+6,ALIGN);
            double altitude=rise*(1-plunge(t));
            double radius=spiralRadius(t);
            double theta=Math.toRadians(scene.yaw())+2.5*Math.PI*revolution(t);
            Vec3 pos=launch.lerp(ground,inbound(t)).add(Math.cos(theta)*radius,altitude,Math.sin(theta)*radius);
            float roll=(float)(1080*(revolution(t)-1));
            float arch=(float)(.35+.36*ease(t,ALIGN,DIVE));
            float pitch=verticalPitch(t);
            return new Shot(pos,scene.yaw(),pitch,roll,1-plant(t),
                    arch,settle(t),(float)(.19*pulse(t,ALIGN,ALIGN+6,ALIGN+10,DIVE)));
        }
        return new Shot(ground,scene.yaw(),0,0,0,landingLook(t),settle(t),voice(t-BELLOW,true));
    }
    private static void camera(Minecraft mc,float t){
        Vec3 eye=mc.player.getEyePosition();
        if(t<RETURN){
            // Track the player's back for the full portrait. Freeze X/Z at the start of the drop.
            double pull=ease(t,0,PULLBACK);
            Vec3 head=mc.player.getEyePosition(mc.getFrameTime());
            Vec3 back=head.add(openingBack.scale(3.45)).add(0,.17,0);
            if(t>=DROP && dropOrigin==null){
                dropOrigin=back;
                traceIsland(back);
            }
            double fall=descent(t);
            Vec3 at=dropOrigin==null?head.lerp(back,pull):dropOrigin.add(0,-(Math.max(0,dropOrigin.y)+96)*fall,0);
            double pitch=Mth.lerp(pull,Mth.clamp(openingPitch,-89.99f,89.99f),14.2)-31*ease(t,DROP,DROP+22)-40*ease(t,DROP+22,DARK);
            double lens=Mth.lerp(pull,openingFov,57)+22*fall;
            showBack=pull*3.45>.43 && t<DARK;
            aim(at,at.add(openingBack.scale(-1)).add(0,-Math.tan(Math.toRadians(pitch)),0),lens);
            return;
        }
        // Keep the real player camera at eye height; align onto the breach, then track the initial eruption.
        Vec3 breach=launch.add(0,14,0);
        Vec3 target=breach;
        if(shot!=null && t>=RISE){
            Vec3 rising=shot.pos.add(0,10,0);
            if(rising.y<breach.y)rising=new Vec3(rising.x,breach.y,rising.z);
            double track=ease(t,RISE,RELEASE);
            target=breach.lerp(rising,track);
        }
        Vec3 look=target.subtract(eye);
        float u=(float)ease(t,LOCK,RISE-4);
        float fromPitch=(float)-Math.toDegrees(Math.atan2(initialLook.y,initialLook.horizontalDistance()));
        float toPitch=Mth.clamp((float)-Math.toDegrees(Math.atan2(look.y,Math.max(1.0,look.horizontalDistance()))),-62f,45f);
        mc.player.setYRot(mc.player.yRotO=Mth.rotLerp(u,yaw(initialLook),yaw(look)));
        mc.player.setXRot(mc.player.xRotO=Mth.lerp(u,fromPitch,toPitch));
        float baseFov=mc.options.fov().get().floatValue();
        fov=t<RISE?Mth.lerp(u,baseFov,54f):Mth.lerp((float)ease(t,RISE,RELEASE),54f,63f);
    }

    private static void pushTrails(Vec3 eye){
        Vec3 l=BlackDragonRig.INTRO_TIPS[0],r=BlackDragonRig.INTRO_TIPS[1],tl=BlackDragonRig.INTRO_TIPS[2];
        if(l==null || r==null || tl==null)return;
        Vec3 wl=eye.add(l),wr=eye.add(r),wt=eye.add(tl);
        if(trailCount==0){
            LEFT_TRAIL[0]=wl;RIGHT_TRAIL[0]=wr;TAIL_TRAIL[0]=wt;
            trailCount=1;lastTrailTime=time;return;
        }
        if(time>=lastTrailTime+.35f){
            if(trailCount<TRAIL_LEN){
                LEFT_TRAIL[trailCount]=wl;RIGHT_TRAIL[trailCount]=wr;TAIL_TRAIL[trailCount]=wt;
                trailCount++;
            }else{
                System.arraycopy(LEFT_TRAIL,1,LEFT_TRAIL,0,TRAIL_LEN-1);
                System.arraycopy(RIGHT_TRAIL,1,RIGHT_TRAIL,0,TRAIL_LEN-1);
                System.arraycopy(TAIL_TRAIL,1,TAIL_TRAIL,0,TRAIL_LEN-1);
                LEFT_TRAIL[TRAIL_LEN-1]=wl;RIGHT_TRAIL[TRAIL_LEN-1]=wr;TAIL_TRAIL[TRAIL_LEN-1]=wt;
            }
            lastTrailTime=time;
        }else{
            LEFT_TRAIL[trailCount-1]=wl;RIGHT_TRAIL[trailCount-1]=wr;TAIL_TRAIL[trailCount-1]=wt;
        }
    }

    @SubscribeEvent public static void draw(RenderLevelStageEvent e){
        if(world==null||e.getStage()!=RenderLevelStageEvent.Stage.AFTER_ENTITIES||OutsiderShaderCompat.shadowPass())return;
        if(time>=RETURN && time<CLEAR)
            BlackDragonStorm.sky(e.getCamera(),time,launch,shot==null?null:shot.pos);
        var ps=e.getPoseStack();var out=Minecraft.getInstance().renderBuffers().bufferSource();
        Vec3 eye=e.getCamera().getPosition();
        if(time>=RETURN && time<SPIRAL+16){
            ps.pushPose();
            try{
                Vec3 toLaunch=launch.subtract(eye);
                ps.translate(toLaunch.x,toLaunch.y,toLaunch.z);
                BlackDragonStorm.omen(ps,out,time);
                out.endBatch();
            }finally{ps.popPose();}
        }
        // Warm up both vertex buffers and lazy textures under the opaque void hold.
        boolean warm=!prepared && time>=DARK && time<EYES-8;
        if(shot==null && !warm)return;
        Vec3 d=warm?new Vec3(0,-256,0):shot.pos.subtract(eye);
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
                float lag=launchFlash?.50f:1.12f;
                BlackDragonRig.streak(dragon(Math.max(RISE,time-lag)).pos.subtract(shot.pos),
                        dragon(Math.max(RISE,time-2*lag)).pos.subtract(shot.pos));
            }
            BlackDragonRig.drawIntro(ps,out,shot.yaw,shot.pitch,shot.bank,time,LegendaryBlackDragon.Move.REST,0,
                    shot.flight,shot.bend,shot.crush,shot.roar,launchFlash || wake(time)>0 || d.lengthSqr()>95*95,LightTexture.FULL_BRIGHT,0,0,0,0,scene.landing());
            out.endBatch();
            if(time>=RISE && time<=IMPACT+8)pushTrails(eye);
            if(time>=IMPACT && time<CLEAR+12){
                BlackDragonStorm.craterAndRoar(ps,out,shot.yaw,time);
                out.endBatch();
            }
            if(time>=IMPACT && time<CLEAR){
                BlackDragonStorm.debris(ps,out,time-IMPACT,shot.yaw);
                out.endBatch();
                smoke(ps,out,e.getCamera(),time-IMPACT);
                out.endBatch();
                BlackDragonRig.smokeEyes(ps,out,shot.yaw,time);
                out.endBatch();
            }
            if(time>=BELLOW-20 && time<BELLOW+24){
                mouthEmbers(ps,out,e.getCamera(),time);
                out.endBatch();
            }
        }finally{ps.popPose();}
        if(time>=RISE+2 && time<IMPACT+14 && trailCount>=2){
            BlackDragonStorm.trails(ps,out,eye,LEFT_TRAIL,RIGHT_TRAIL,TAIL_TRAIL,trailCount,time);
            out.endBatch();
        }
    }
    private static void mouthEmbers(PoseStack ps,MultiBufferSource out,Camera camera,float t){
        Vec3 mouth=com.sourceofmystery.cinematic.BlackDragonStance.landing(t,shot.bend).point(Vec3.ZERO,shot.yaw,7.82,11.23);
        VertexConsumer vc=out.getBuffer(RenderType.entityTranslucentEmissive(CLOUD));
        double inhale=inhaleCharge(t),roar=roarBlast(t);
        if(inhale>.01){
            for(int i=0;i<18;i++){
                double u=(i*.618+t*.09)%1;
                double a=i*2.39996+t*.14;
                double r=(1-u)*(5.2-.35*(i%3));
                Vec3 p=mouth.add(Math.cos(a)*r,(Math.sin(a*.7)-.1)*r*.65,Math.sin(a)*r);
                float size=(float)(.42+.38*(1-u))* (float)inhale;
                int alpha=(int)(225*inhale*(1-u));
                quad(ps,vc,camera,p,size,i%3==0?255:195,i%3==0?54:38,i%3==0?42:255,alpha);
            }
        }
        if(roar>.01){
            Vec3 dir=LegendaryBlackDragon.forward(shot.yaw);
            for(int i=0;i<24;i++){
                double u=((t-BELLOW)*.12+i*.17)%1;
                double spread=(.8+u*10.5);
                double a=i*2.39996+t*.18;
                Vec3 p=mouth.add(dir.scale(u*28)).add(Math.cos(a)*spread,Math.sin(a)*spread*.55-.8*u,Math.sin(a)*spread);
                float size=(float)(.65+1.1*u)*(float)roar;
                int alpha=(int)(235*roar*(1-u));
                quad(ps,vc,camera,p,size,i%3==0?255:190,i%3==0?72:30,i%3==0?55:255,alpha);
            }
        }
    }
    private static void quad(PoseStack ps,VertexConsumer vc,Camera cam,Vec3 p,float size,int r,int g,int b,int alpha){
        if(alpha<=2)return;
        ps.pushPose();ps.translate(p.x,p.y,p.z);ps.mulPose(cam.rotation());
        for(int k=0;k<4;k++){
            int u=k==1||k==2?1:0,v=k<2?1:0;
            vc.vertex(ps.last().pose(),(2*u-1)*size,(1-2*v)*size,0).color(r,g,b,alpha)
                    .uv(u,v).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(0,1,0).endVertex();
        }
        ps.popPose();
    }
    private static void smoke(PoseStack ps,MultiBufferSource out,Camera camera,float t){
        VertexConsumer vc=out.getBuffer(RenderType.entityTranslucentEmissive(CLOUD));
        double push=ease(time,BELLOW,CLEAR);
        double radius=20+18*(1-Math.exp(-t*.49))+72*push;
        float alpha=(float)cloud(time);
        BlackDragonStorm.dust(ps,vc,camera,t,scene.yaw());
        for(int i=0;i<96;i++){
            double a=i*2.39996,r=radius*(.36+.64*(i%13)/12.);
            double rise=1-Math.exp(-t*(.38+.043*(i%6)));
            double y=1+(.36+.64*rise)*(3+(i%8)*4.35)+1.5*Math.sin(i*41+t*.15)+push*10;
            float size=(float)(12+i%6+rise*(5+i%4)-push*7);
            boolean inner=(i%5==0) && t<34;
            int red=inner?145+i%40:54+i%36;
            int green=inner?36+i%18:46+i%32;
            int blue=inner?72+i%35:68+i%40;
            ps.pushPose();ps.translate(Math.cos(a)*r,y,Math.sin(a)*r);ps.mulPose(camera.rotation());
            ps.mulPose(Axis.ZP.rotation((float)a+t*.007f));
            for(int k=0;k<4;k++){
                int u=k==1||k==2?1:0,v=k<2?1:0;
                vc.vertex(ps.last().pose(),(2*u-1)*size,(1-2*v)*size,0).color(red,green,blue,(int)(alpha*238))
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
    @SubscribeEvent public static void hand(RenderHandEvent e){if(world!=null && (time<RETURN+4 || locked()))e.setCanceled(true);}
    @SubscribeEvent public static void interact(InputEvent.InteractionKeyMappingTriggered e){if(locked()){e.setCanceled(true);e.setSwingHand(false);}}
    @SubscribeEvent public static void scroll(InputEvent.MouseScrollingEvent e){if(locked())e.setCanceled(true);}
    @SubscribeEvent public static void screen(ScreenEvent.Opening e){
        if(!locked() || !(e.getNewScreen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>))return;
        var player=Minecraft.getInstance().player;
        if(player!=null && player.containerMenu!=player.inventoryMenu){
            // Cancelling a server-backed menu leaves its container open on the server.
            skippedStart=scene.start();
            stop(false);
        }else e.setCanceled(true);
    }
    @SubscribeEvent public static void name(RenderNameTagEvent e){if(locked())e.setResult(Event.Result.DENY);}
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void player(RenderPlayerEvent.Pre e){
        if(world!=null && time<RETURN && !showBack && e.getEntity()==Minecraft.getInstance().player)e.setCanceled(true);
    }
    @SubscribeEvent public static void overlay(RenderGuiOverlayEvent.Pre e){if(world!=null && (time<RETURN+6 || locked()))e.setCanceled(true);}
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
        else if(time>=RETURN && time<RETURN+16 && fov>0)
            e.setFOV(Mth.lerp(ease(time,RETURN,RETURN+16),fov,e.getFOV()));
        else if(time>=RELEASE && time<RELEASE+18 && cue>0 && fov>0)
            e.setFOV(Mth.lerp(ease(time,RELEASE,RELEASE+18),fov,e.getFOV()));
        else if(shot!=null && time>=SPIRAL && time<IMPACT+14){
            double scale=Minecraft.getInstance().options.screenEffectScale().get()*facingShot();
            double pull=pulse(time,SPIRAL+8,DIVE-9,DIVE+1,IMPACT-2);
            double hit=impactKick(time-IMPACT);
            e.setFOV(e.getFOV()*(1+scale*(-.17*pull+.069*hit+.042*pulse(time,IMPACT-7,IMPACT-2,IMPACT-2,IMPACT))));
        }
    }
    @SubscribeEvent public static void fog(ViewportEvent.RenderFog e){
        if(world==null)return;
        if(locked()&&time>=LOCK){e.setNearPlaneDistance(210);e.setFarPlaneDistance(330);e.setCanceled(true);}
        else if(time>=RELEASE && time<RELEASE+26){
            float u=(float)ease(time,RELEASE,RELEASE+26);
            e.setNearPlaneDistance(Mth.lerp(u,210f,e.getNearPlaneDistance()));
            e.setFarPlaneDistance(Mth.lerp(u,330f,e.getFarPlaneDistance()));
            e.setCanceled(true);
        }
    }
    static boolean voidHold(){return world!=null && time>=DARK && time<EYES-8;}
    static float impactAge(){return world==null || shot==null?-1:time-IMPACT;}
    static Vec3 impactPosition(){
        return scene.landing().add(LegendaryBlackDragon.forward(scene.yaw()).scale(14)).add(0,3,0);
    }
    static Vec3 roarPosition(){
        if(world==null || shot==null || time<BELLOW || time>=BELLOW+PRESSURE_END)return null;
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
        float t=time;
        if(t<RETURN){
            float dark=(float)Math.max(rockVeil(),ease(t,DARK-19,DARK));
            if(dark>0)g.fillGradient(0,0,w,h,((int)(dark*255)<<24)|0x020107,((int)(Math.sqrt(dark)*255)<<24)|0x010002);
            if(t>=DARK)BlackDragonGaze.render(g,t-EYES,w,h);
        }else{
            double out=veilOut(t);
            if(out>.01){
                int alpha=(int)(out*255);
                g.fillGradient(0,0,w,h,(alpha<<24)|0x020107,(alpha<<24)|0x010002);
            }
        }
        int bars=(int)(h*cinemaBars(t));
        if(bars>0){
            g.fill(0,0,w,bars,0xff000000);
            g.fill(0,h-bars,w,h,0xff000000);
        }
    }
}
