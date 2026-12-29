package com.sourceofmystery.client;

import com.sourceofmystery.entity.*;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.ai.attributes.Attributes;
import com.sourceofmystery.entity.LegendaryBlackDragon.Move;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.nio.file.*;

@Mod.EventBusSubscriber(modid="sourceofmystery",value=Dist.CLIENT)
public final class BlackDragonCheck {
    static int ticks,age,shot;
    static final boolean battle=Boolean.getBoolean("sourceofmystery.battlePreview");
    static final boolean landings=Boolean.getBoolean("dragon.landings");
    static int quakeRound=-1;
    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void measureLanding(net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles e){
        if(!landings || !battle || round<0 || round>=moves.length || elapsed<moves[round].duration-4)return;
        if(Math.abs(e.getRoll())>.025f && quakeRound!=round){
            quakeRound=round;
            System.out.println("LANDING_CHECK "+moves[round]+" dt="+(elapsed-moves[round].duration)
                    +" frame="+captured+" roll="+e.getRoll());
        }
        if(elapsed==moves[round].duration+24 && Math.abs(e.getRoll())>.001)
            throw new AssertionError("landing tremor did not settle");
    }
    static final boolean wide=Boolean.getBoolean("dragon.wide");
    static final Move[] moves=java.util.Arrays.stream(System.getProperty("dragon.moves",
            "REND,CLAW,DOUBLE_BITE,TAIL,ROAR,SLAM,RUSH,BREATH,VOLLEY,TALONS,HOVER_FIRE,CROSS,ECLIPSE").split(","))
            .map(Move::valueOf).toArray(Move[]::new);
    static volatile int round=-1,readyFrames;
    static int elapsed,aiTicks;
    static float beforeStrike;
    static boolean tookHit,observedWindup;
    static volatile boolean finished;
    static LegendaryBlackDragon testBoss;
    static Vec3 origin;
    static int previousRound=-1,previousTick=-1;
    static void setField(String name,Object value)throws Exception{
        var f=LegendaryBlackDragon.class.getDeclaredField(name);f.setAccessible(true);f.set(testBoss,value);
    }
    @SubscribeEvent public static void playBattle(TickEvent.ServerTickEvent e)throws Exception{
        if(!battle || e.phase!=TickEvent.Phase.END || finished || age<70)return;
        var server=e.getServer();var level=server.getLevel(Level.END);
        var p=server.getPlayerList().getPlayers().get(0);
        if(testBoss==null){
            for(var d:level.getDragons())d.discard();
            level.getChunk(0,-2);
            // Flat footing inside the isolated preview world only.
            origin=new Vec3(.5,76,wide?-25.5:-15.5);
            var pos=new net.minecraft.core.BlockPos.MutableBlockPos();
            for(int x=-36;x<=36;x++)for(int z=wide?-68:-35;z<=(wide?51:34);z++)for(int y=wide?71:74;y<=75;y++)
                level.setBlock(pos.set(x,y,z),net.minecraft.world.level.block.Blocks.END_STONE.defaultBlockState(),2);
            level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_NATURAL_REGENERATION).set(false,server);
            testBoss=ModEntities.BLACK_DRAGON.get().create(level);
            testBoss.moveTo(origin.x,origin.y,origin.z,0,0);level.addFreshEntity(testBoss);
            p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(80);p.setHealth(80);
        }
        if(round<0 && (age<175 || readyFrames<155))return;
        if(round==moves.length){
            // After the shot list, leave the server in charge. The health threshold
            // makes the first real close attack the two-part rake.
            if(++aiTicks==1){
                origin=origin.add(0,0,-3);
                testBoss.moveTo(origin.x,origin.y,origin.z,0,0);
                testBoss.setHealth(6400);
                p.setGameMode(GameType.SURVIVAL);
                p.getAbilities().mayfly=true;p.getAbilities().flying=true;p.onUpdateAbilities();
                p.teleportTo(level,origin.x+1,origin.y+1,origin.z+15,180,-20);
                p.setHealth(80);beforeStrike=p.getHealth();
                setField("roars",1);setField("roarCooldown",240);setField("ultimateCooldown",600);
                setField("airCooldown",500);setField("diveCooldown",200);
                return;
            }
            if(testBoss.move()==Move.REND){
                int frame=(int)testBoss.age(0);
                if(frame==25)observedWindup=p.getHealth()==beforeStrike;
                if(frame==52){
                    tookHit=p.getHealth()<beforeStrike;
                    System.out.println("BATTLE_AI primary="+(beforeStrike-p.getHealth())+" windupSafe="+observedWindup);
                    p.teleportTo(level,origin.x-16,origin.y+2,origin.z+15,p.getYRot(),p.getXRot());
                    p.setDeltaMovement(Vec3.ZERO);p.hurtMarked=true;
                    beforeStrike=p.getHealth();
                }
                if(frame==92){
                    System.out.println("BATTLE_AI sidestep="+(p.getHealth()==beforeStrike));
                    finished=true;
                }
            }
            if(aiTicks>=310){System.out.println("BATTLE_AI timeout");finished=true;}
            return;
        }
        if(round>=0 && ++elapsed<moves[round].duration+(landings?28:9)){
            if(moves[round]==Move.ECLIPSE && elapsed==186){
                Vec3 mouth=origin.add(testBoss.casting(200,0).lips);
                Vec3 side=mouth.add(16,1.4,5);
                Vec3 look=mouth.subtract(side.add(0,1.62,0));
                p.teleportTo(level,side.x,side.y,side.z,(float)Math.toDegrees(Math.atan2(-look.x,look.z)),
                        (float)-Math.toDegrees(Math.atan2(look.y,look.horizontalDistance())));
                p.getAbilities().flying=true;p.onUpdateAbilities();
            }
            if(wide && moves[round]==Move.RUSH && elapsed==62)
                System.out.println("RUSH_RANGE "+testBoss.position().subtract(origin).horizontalDistance()+" y="+testBoss.getY());
            if(elapsed==moves[round].hit || elapsed==moves[round].duration || elapsed==82)
                System.out.println("BATTLE_SERVER "+moves[round]+" t="+elapsed+" actual="+testBoss.move()+" hp="+p.getHealth());
            return;
        }
        if(++round==moves.length)return;
        elapsed=0;
        var move=moves[round];
        testBoss.moveTo(origin.x,origin.y,origin.z,0,0);testBoss.setYHeadRot(0);testBoss.setYBodyRot(0);
        Vec3 eye=origin.add(switch(move){
            case REND -> new Vec3(26,5,25);
            case CLAW -> new Vec3(8,4,38);
            case DOUBLE_BITE -> new Vec3(28,6,32);
            case TAIL -> wide?new Vec3(-17,72,-57):new Vec3(-16,55,-51);
            case ROAR -> new Vec3(-6,4,41);
            case SLAM -> new Vec3(-26,6,33);
            case RUSH -> wide?new Vec3(54,32,49):new Vec3(25,7,48);
            case ECLIPSE -> new Vec3(3,3,44);
            case CROSS -> new Vec3(52,39,54);
            case HOVER_FIRE,TALONS -> new Vec3(31,16,32);
            default -> wide?new Vec3(44,32,56):new Vec3(28,11,34);
        });
        Vec3 target=origin.add(0,0,move==Move.CROSS?35:move.airborne()?33:44);
        Vec3 focus=origin.add(0,move==Move.TAIL?6:move==Move.ECLIPSE?21:move.airborne()?18:10,
                move==Move.TAIL?-20:move.airborne()?24:move==Move.RUSH?(wide?35:22):move==Move.BREATH||move==Move.VOLLEY?21:11);
        if(landings){
            eye=origin.add(29,7,35);
            focus=origin.add(0,10,9);
            if(move==Move.SKY_TAIL)focus=eye.add(0,3,23);
        }
        Vec3 look=focus.subtract(eye.add(0,1.62,0));
        if(move==Move.ECLIPSE){
            p.setGameMode(GameType.SURVIVAL);
            setField("beamTarget",p.getUUID());
            p.getAbilities().mayfly=true;
        }else p.setGameMode(GameType.CREATIVE);
        p.teleportTo(level,eye.x,eye.y,eye.z,(float)Math.toDegrees(Math.atan2(-look.x,look.z)),
                (float)-Math.toDegrees(Math.atan2(look.y,look.horizontalDistance())));
        p.getAbilities().flying=true;p.onUpdateAbilities();
        setField("base",origin);setField("heading",0f);setField("locked",target);
        var method=LegendaryBlackDragon.class.getDeclaredMethod("begin",Move.class);
        method.setAccessible(true);method.invoke(testBoss,move);
    }
    // Exercise the production pose evaluator against the loaded Prime skeleton.
    // The preview-only dump is consumed offline with the original skin weights.
    static void probeGround()throws Exception{
        var c=BlackDragonRig.class;
        var active=c.getDeclaredField("active");active.setAccessible(true);
        Object rig=active.get(null);
        var field=c.getDeclaredField("bones");field.setAccessible(true);
        Object[] bones=(Object[])field.get(rig);
        var matrix=bones[0].getClass().getDeclaredMethod("mat");matrix.setAccessible(true);
        var pose=java.util.Arrays.stream(c.getDeclaredMethods()).filter(x->x.getName().equals("articulate")).findFirst().orElseThrow();
        pose.setAccessible(true);
        var frames=new org.joml.Matrix4f[bones.length];
        for(int i=0;i<bones.length;i++)frames[i]=(org.joml.Matrix4f)matrix.invoke(bones[i]);
        float[] data=new float[16];
        for(Move m:new Move[]{Move.REND,Move.CLAW,Move.SLAM,Move.DOUBLE_BITE,Move.TAIL,Move.ROAR,Move.TALONS,Move.CROSS,Move.HOVER_FIRE,Move.ECLIPSE}){
            try(var out=new java.io.DataOutputStream(new java.io.BufferedOutputStream(Files.newOutputStream(Path.of("joints-"+m+".bin"))))){
                for(int i=0;i<=4*m.duration;i++){
                    float t=i*.25f;
                    var cast=com.sourceofmystery.cinematic.BlackDragonCast.uses(m)?
                            new com.sourceofmystery.cinematic.BlackDragonCast(m,t,0,new Vec3(0,2,42)):null;
                    float bank=com.sourceofmystery.cinematic.BlackDragonFlight.banking(m,t);
                    pose.invoke(rig,0f,bank,t,m,t,LegendaryBlackDragon.flight(m,t),LegendaryBlackDragon.lean(m,t),0f,0f,0f,0f,0f,0f,false,null,cast);
                    for(var frame:frames)for(float v:frame.get(data))out.writeFloat(v);
                }
            }
        }
    }
    static void recordBattle(Minecraft mc)throws Exception{
        if(finished){
            if(pipe==null)throw new AssertionError("no capture");
            ended=true;pipe.close();int code=video.waitFor();
            Files.writeString(Path.of("combat.json"),"{\"frames\":"+captured+",\"encoder\":"+code+"}");
            mc.stop();return;
        }
        for(var ent:mc.level.entitiesForRendering())if(ent instanceof LegendaryBlackDragon dragon){
            if(mc.getCameraEntity()!=mc.player)throw new AssertionError("camera stolen");
            if(round<0){
                if(inspectTicks++==0){inspect(mc,dragon,-27,24,5);probeGround();}
                readyFrames++;return;
            }
            if(round>=moves.length)return;
            capture(mc);
            if(landings && elapsed>=moves[round].duration && elapsed<=moves[round].duration+23 && captured%6==0)
                Screenshot.grab(mc.gameDirectory,"touch-"+moves[round]+"-"+captured+".png",mc.getMainRenderTarget(),message->{});
            var m=dragon.move();if(m==Move.REST)continue;
            int t=(int)dragon.age(0);
            if(previousRound==m.ordinal() && previousTick==t)return;
            if(previousRound!=m.ordinal())System.out.println("BATTLE_START "+m+" t="+t+" frame="+captured);
            previousRound=m.ordinal();previousTick=t;
            if((wide && (t==48 || t==58 || t==61 || t==75 || t==81)) || t==5 || t==14 || t==29 || t==m.hit-5 || t==m.hit || t==m.hit+4 || t==m.duration-7 ||
                    (m==Move.REND && (t==38||t==50||t==55||t==66||t==75||t==82||t==88||t==98)) ||
                    (m==Move.TAIL && (t==39||t==44||t==52||t==57)) ||
                    (m==Move.CROSS && (t==84||t==154||t==240)) ||
                    (m==Move.ECLIPSE && (t==110||t==176||t==187||t==215||t==249))){
                System.out.println("BATTLE_FRAME "+m+" t="+t+" fps="+mc.getFps()+" frame="+captured);
                Screenshot.grab(mc.gameDirectory,"fight-"+m+"-"+t+".png",mc.getMainRenderTarget(),message->{});
            }
        }
    }
    static final boolean preview=Boolean.getBoolean("sourceofmystery.entrancePreview");
    static final int[] previewFrames={25,70,119,144,153,177,210,250,285,303,315,321,328,330,331,332,333,334,335,336,337,338,339,340,342,345,348,350,353,356,360,364,368,370,372,374,376,378,380,382,384,386,388,389,390,391,392,393,394,395,396,397,398,399,400,401,402,403,404,405,407,410,414,418,422,425,429,432,434,437,440,442,448,460,472,483,488};
    static int captured;
    static final boolean soulBench=Boolean.getBoolean("dragon.soulBench");
    static final StringBuilder frameTimes=new StringBuilder(512000);
    static int duplicated;
    private static final java.util.concurrent.ArrayBlockingQueue<java.nio.ByteBuffer> pool=new java.util.concurrent.ArrayBlockingQueue<>(6);
    private static final java.util.concurrent.ExecutorService encoder=java.util.concurrent.Executors.newSingleThreadExecutor(task->{
        Thread thread=new Thread(task,"Soul preview writer");thread.setDaemon(true);return thread;
    });
    private static volatile java.io.IOException writeError;
    static long startNanos;
    static java.nio.ByteBuffer rgb;
    static java.nio.channels.WritableByteChannel pipe;
    static Process video;
    private static void capture(Minecraft mc)throws Exception{
        var target=mc.getMainRenderTarget();
        if(video==null){
            int w=target.width,h=target.height;
            if(w<320||h<180)throw new IllegalStateException("Invalid test framebuffer");
            video=new ProcessBuilder(System.getProperty("dragon.recorder"),"-nostdin","-loglevel","error","-y","-f","rawvideo","-pixel_format","rgba","-video_size",w+"x"+h,"-framerate",motionPreview?"60":"30","-i","pipe:0","-vf","vflip,format=yuv420p","-c:v","libx264","-preset","ultrafast","-threads","4","-crf","16","-movflags","+faststart","gameplay.mp4").redirectError(new java.io.File("record.log")).start();
            pipe=java.nio.channels.Channels.newChannel(video.getOutputStream());
            rgb=java.nio.ByteBuffer.allocateDirect(w*h*4);
            if(motionPreview)for(int i=0;i<6;i++)pool.add(java.nio.ByteBuffer.allocateDirect(w*h*4));
            startNanos=System.nanoTime();
            if(Files.exists(Path.of("sound.wav")))Files.writeString(Path.of("audio-start.txt"),Long.toString(Files.size(Path.of("sound.wav"))));
            System.out.println("DRAGON_CHECK recording "+w+"x"+h+" millis="+System.currentTimeMillis());
        }
        int frame=(int)((System.nanoTime()-startNanos)*(motionPreview?6e-8:3e-8));
        if(frame<captured)return;
        if(rgb.capacity()!=target.width*target.height*4)throw new IllegalStateException("Window size changed during capture");

        if(motionPreview){
            if(writeError!=null)throw writeError;
            rgb=pool.poll(3,java.util.concurrent.TimeUnit.SECONDS);
            if(rgb==null)throw new java.io.IOException("Encoder stalled");
        }
        target.bindRead();
        rgb.clear();
        org.lwjgl.opengl.GL11.glGetTexImage(org.lwjgl.opengl.GL11.GL_TEXTURE_2D,0,org.lwjgl.opengl.GL11.GL_RGBA,org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE,rgb);
        target.unbindRead();
        duplicated+=frame-captured;
        if(motionPreview){
            var buffer=rgb;
            int copies=frame-captured+1;
            encoder.execute(()->{
                try{
                    for(int i=0;i<copies;i++){
                        buffer.rewind();
                        while(buffer.hasRemaining())pipe.write(buffer);
                    }
                }catch(java.io.IOException failure){writeError=failure;}
                finally{pool.add(buffer);}
            });
            captured+=copies;
            return;
        }
        while(captured<=frame){rgb.rewind();while(rgb.hasRemaining())pipe.write(rgb);captured++;}
    }
    // Separate post-recording inspection shots. Never shipped in the production jar.
    private static void inspect(Minecraft mc,LegendaryBlackDragon boss,double side,double ahead,double height){
        var pos=boss.position();
        var d=LegendaryBlackDragon.forward(boss.getYRot());
        var at=pos.add(-d.z*side,height,d.x*side).add(d.scale(ahead));
        var look=pos.add(d.scale(side>20?8:21)).add(0,side>20?12:15,0).subtract(at.add(0,1.62,0));
        float yaw=(float)Math.toDegrees(Math.atan2(-look.x,look.z));
        float pitch=-(float)Math.toDegrees(Math.atan2(look.y,look.horizontalDistance()));
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            var player=server.getPlayerList().getPlayers().get(0);
            player.teleportTo(server.getLevel(Level.END),at.x,at.y,at.z,yaw,pitch);
            player.getAbilities().flying=true;player.onUpdateAbilities();
        });
    }
    private static void watch(Minecraft mc,float t)throws Exception{
        if(t<340)return;
        // Simulate a spectator looking up after control returns. Never post this as a game camera.
        var f=BlackDragonDirector.class.getDeclaredField("shot");f.setAccessible(true);
        var shot=f.get(null);
        if(shot==null)return;
        var position=shot.getClass().getDeclaredMethod("pos");position.setAccessible(true);
        var target=((net.minecraft.world.phys.Vec3)position.invoke(shot)).add(0,12,0);
        var d=target.subtract(mc.player.getEyePosition());
        float yaw=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
        float pitch=-(float)Math.toDegrees(Math.atan2(d.y,d.horizontalDistance()));
        mc.player.setYRot(yaw);mc.player.yRotO=yaw;
        mc.player.setXRot(pitch);mc.player.xRotO=pitch;
    }
    static boolean ended,started,air,inspection;
    static final boolean profile=Boolean.getBoolean("sourceofmystery.primeProfile");
    static java.util.UUID specimen;
    static int inspectTicks;

    static final boolean motionPreview=Boolean.getBoolean("dragon.motionPreview");
    static final boolean facePreview=Boolean.getBoolean("dragon.facePreview");
    static final boolean soulPreview=Boolean.getBoolean("dragon.soulPreview");
    static DragonSoulBoss soul;
    @SubscribeEvent public static void frameSoul(net.minecraftforge.client.event.ViewportEvent.ComputeCameraAngles e){
        if(motionPreview||!facePreview||age<25||age>=232||soul==null)return;
        var level=Minecraft.getInstance().level;
        if(level==null || !(level.getEntity(soul.getId()) instanceof DragonSoulBoss actor))return;
        var delta=actor.getPosition((float)e.getPartialTick()).subtract(e.getCamera().getPosition());
        double aim=age<84?1.97:age<198?2.18:1.89;
        e.setPitch((float)-Math.toDegrees(Math.atan2(delta.y+aim,delta.horizontalDistance())));
    }
    static int pass,cityTicks;
    static final int[] combat={14,20,26,32,38,44,50,56,62,68,74,84,96,120,146,162,220,251,277,293,304};
    static final int[] frames={27,75,114,140,141,142,143,145,147,155,165,189,265,322,347,350,353,356,359,361,363,381,411,450,468,501,525,551,573,610,655};
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e){
        if(!Boolean.getBoolean("sourceofmystery.blackDragonCheck") || ended)return;
        var mc=Minecraft.getInstance();
        if(e.phase!=TickEvent.Phase.END){
            // Keep the isolated test framebuffer usable when Windows reports a
            // minimized 1x1 drawable. Leave the actual desktop window alone.
            if(battle && mc.level!=null && (mc.getMainRenderTarget().width!=1280 || mc.getMainRenderTarget().height!=720)){
                mc.getWindow().setWidth(1280);
                mc.getWindow().setHeight(720);
                mc.resizeDisplay();
            }
            return;
        }var server=mc.getSingleplayerServer();
        if(mc.player==null || mc.level==null || server==null || mc.isPaused())return;
        if(++ticks==8)server.execute(()->{
            var l=server.getLevel(Level.END);var p=server.getPlayerList().getPlayers().get(0);
            p.setGameMode(facePreview?GameType.SPECTATOR:GameType.CREATIVE);
            l.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING).set(true,server);
            l.getChunk(0,1);
            int y=l.getHeight(Heightmap.Types.MOTION_BLOCKING,1,17);
            if(motionPreview && soulPreview && !soulBench)for(var vanilla:l.getDragons()){
                vanilla.setNoAi(true);
                vanilla.moveTo(-74,130,-74,0,0);
            }
            System.out.println("DRAGON_CHECK terrain="+y);
            p.teleportTo(l,1.5,Math.max(65,y+1),17.5,180,0);
            p.getAbilities().flying=true;p.onUpdateAbilities();
        });
        if(mc.level.dimension()!=Level.END)return;
        if(soulPreview){
            mc.options.hideGui=true;
            age++;
            int t=motionPreview && age>=165 ? (age<245 ? -age : age-80) : age;
            if(motionPreview && t<0){
                if(t==-168)server.execute(()->{
                    var l=server.getLevel(Level.END);var p=server.getPlayerList().getPlayers().get(0);
                    p.teleportTo(l,2.94,78.16,21.07,158.0f,0);
                });
                return;
            }
            if(motionPreview && t>24){
                if(t==238||t==289||t==113||t==165||t==179||t==210||t==268||t==300||t==443||t==205||t==247||t==288||t==333||t==372||t==428||t==455||t==482||t==514||t==653||t==697||t==777||t==809||t==832||t==858||t==743||t==759||t==763||t==797||t==829||t==846||t==870)server.execute(()->{
                    var l=server.getLevel(Level.END);var p=server.getPlayerList().getPlayers().get(0);
                    if(t==238||t==289||t==113||t==165||t==333||t==514||t==697||t==743){
                        double x=t==238?4.93:t==289?2.52:t==113?-1.08:t==743?-3.7:t==165?2.92:t==333?-1.65:t==514?2.72:1.23;
                        double z=t==238?10.1:t==289?4.93:t==113?1.21:t==743?6.1:t==165?4.65:t==333?4.72:t==514?4.74:2.77;
                        p.teleportTo(l,1.5+x,t==238?80.60:t==113?78.24:t==743?79.42:78.41,17.5+z,(float)Math.toDegrees(Math.atan2(t==113?x+.48:x,t==113?.15-z:-z)),t==238?12.6f:t==743?8.35f:0);
                    }
                    if(t==165){
                        var front=EntityType.ARMOR_STAND.create(l);
                        var side=EntityType.ARMOR_STAND.create(l);
                        var rear=EntityType.ARMOR_STAND.create(l);
                        front.moveTo(1.5,78,20.7,0,0);
                        side.moveTo(-3.6,78,18.5,0,0);
                        rear.moveTo(1.5,78,13.5,0,0);
                        l.addFreshEntity(front);l.addFreshEntity(side);l.addFreshEntity(rear);
                        try{
                            var query=DragonSoulBoss.class.getDeclaredMethod("weaponTargets",net.minecraft.server.level.ServerLevel.class,int.class,boolean.class);
                            query.setAccessible(true);
                            var pierce=(java.util.List<?>)query.invoke(soul,l,0,false);
                            int a=0,b=0,c=0;
                            for(int k=-3;k<=3;k++){
                                var touched=(java.util.List<?>)query.invoke(soul,l,k,true);
                                if(touched.contains(front))a++;
                                if(touched.contains(side))b++;
                                if(touched.contains(rear))c++;
                            }
                            System.out.println("SOUL_STRIKES pierce="+pierce.contains(front)+","+pierce.contains(side)+","+pierce.contains(rear)+" sweep="+a+","+b+","+c);
                        }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
                        finally{front.discard();side.discard();rear.discard();}
                    }
                    if(t==443){
                        var dummy=EntityType.ARMOR_STAND.create(l);
                        dummy.moveTo(1.5,78,28.5,180,0);
                        dummy.setInvisible(true);dummy.setNoGravity(true);
                        l.addFreshEntity(dummy);
                        try{
                            var launch=DragonSoulBoss.class.getDeclaredMethod("throwSpear",net.minecraft.server.level.ServerLevel.class,net.minecraft.world.entity.LivingEntity.class);
                            launch.setAccessible(true);launch.invoke(soul,l,dummy);
                        }catch(ReflectiveOperationException failure){throw new AssertionError(failure);}
                    }
                    var strike=switch(t){
                        case 179,777->com.sourceofmystery.sound.ModSounds.DRAGON_SOUL_CLEAVE.get();
                        case 210,832->com.sourceofmystery.sound.ModSounds.DRAGON_SOUL_THRUST.get();
                        case 268,809->com.sourceofmystery.sound.ModSounds.DRAGON_SOUL_SLASH.get();
                        case 300,858->com.sourceofmystery.sound.ModSounds.DRAGON_SOUL_KICK.get();
                        default->null;
                    };
                    if(strike!=null)soul.playSound(strike,1.5f,1);
                    String move=switch(t){
                        case 165->"cleave";case 205->"thrust";case 247->"slash";case 288->"kick";
                        case 333->"grab";case 372->"magic";case 428->"spear_throw";
                        case 482->"flourish";case 514->"ultimate";case 653->"pant";case 697->"taunt";
                        case 743->"teleport_charge";case 759->"teleport_arrive";case 763->"cleave";case 797->"slash_fast";case 829->"thrust_fast";case 846->"kick";case 870->"taunt";default->null;
                    };
                    if(move!=null)soul.triggerAnim("action",move);
                    String line=switch(t){case 165->"kiai1";case 247->"kiai2";case 333->"grab";case 372->"magic";
                        case 428->"spear";case 514->"ultimate";case 653->"pant";case 697->"taunt";default->null;};
                    if(line!=null){
                        soul.triggerAnim("face","voice_"+line);
                        l.playSound(null,soul.getX(),soul.getEyeY(),soul.getZ(),com.sourceofmystery.sound.ModSounds.DRAGON_SOUL_VOICES.get(line).get(),
                                net.minecraft.sounds.SoundSource.HOSTILE,1f,1f);
                    }
                });
                return;
            }
            if(facePreview && t>24){
                if(t==84||t==108||t==163||t==198||t==245||t==287||t==332)server.execute(()->{
                    var l=server.getLevel(Level.END);var p=server.getPlayerList().getPlayers().get(0);
                    if(t==108||t==163){
                        String line=t==108?"engage":"taunt";
                        soul.triggerAnim("face","voice_"+line);
                        l.playSound(null,soul.getX(),soul.getEyeY(),soul.getZ(),
                                com.sourceofmystery.sound.ModSounds.DRAGON_SOUL_VOICES.get(line).get(),
                                net.minecraft.sounds.SoundSource.HOSTILE,1f,1f);
                        return;
                    }
                    if(t==245||t==287||t==332){soul.triggerAnim("action",t==245?"cleave":t==287?"spear_throw":"kick");return;}
                    double x=t==198?1.18:0,z=t==84?.89:t==198?1.22:3.15;
                    double y=t==84?2.24:t==198?2.02:1.74;
                    float yaw=(float)Math.toDegrees(Math.atan2(x,-z));
                    p.teleportTo(l,1.5+x,78+y-1.62,17.5+z,yaw,0);
                });
                if(t==232)server.execute(()->{
                    var l=server.getLevel(Level.END);var p=server.getPlayerList().getPlayers().get(0);
                    p.teleportTo(l,1.5,78.12,20.65,180,0);
                });
                return;
            }
            if(t==24 || t==70 || t==90 || t==105 || t==139 || t==148 || t==194 || t==245)server.execute(()->{
                var l=server.getLevel(Level.END);var p=server.getPlayerList().getPlayers().get(0);
                if(t==24){
                    for(var d:l.getDragons())d.discard();
                    soul=ModEntities.DRAGON_SOUL_BOSS.get().create(l);
                    soul.setNoAi(true);soul.setNoGravity(true);soul.moveTo(1.5,78,17.5,0,0);
                    soul.setYBodyRot(0);soul.setYHeadRot(0);l.addFreshEntity(soul);
                }
                if(t==90){soul.triggerAnim("face","voice_engage");return;}
                if(t==148 || t==194 || t==245){
                    soul.triggerAnim("action",t==148?"cleave":t==194?"spear_throw":"kick");return;
                }
                double x=t==105?3.5:t==139?1.55:0,z=t==70?1.60:t==105?-4.8:t==139?4.25:4.35;
                double y=t==70?2.2:1.58;
                if(facePreview){y=2.19;z=1.6;}
                if(motionPreview){y=2.02;z=5.46;}
                float yaw=(float)Math.toDegrees(Math.atan2(x,-z));
                p.teleportTo(l,1.5+x,78+y-1.62,17.5+z,yaw,0);
                p.getAbilities().flying=true;p.onUpdateAbilities();
            });
            if(t>285){ended=true;mc.stop();}
            return;
        }
        if(battle){if(++age>2850)throw new AssertionError("combat timeout");return;}
        if(profile){
            if(++age==32)server.execute(()->{
                var l=server.getLevel(Level.END);
                var b=ModEntities.BLACK_DRAGON.get().create(l);
                b.moveTo(1.5,l.getHeight(Heightmap.Types.MOTION_BLOCKING,1,17),17.5,180,0);
                b.setYBodyRot(180);specimen=b.getUUID();l.addFreshEntity(b);
            });
            if(age>250){ended=true;mc.stop();}
            return;
        }
        if(++age==95)server.execute(()->{
            var l=server.getLevel(Level.END);
            EnderDragon d=l.getDragons().stream().findFirst().orElse(null);
            if(d==null){d=EntityType.ENDER_DRAGON.create(l); d.setPos(0,90,0);l.addFreshEntity(d);}
            System.out.println("DRAGON_CHECK lead="+server.getPlayerList().getPlayers().get(0).position()+" surface="+l.getHeight(Heightmap.Types.MOTION_BLOCKING,1,17)); d.setHealth(0);System.out.println("DRAGON_CHECK vanilla death "+d.getUUID());
        });
        if(age>2210)throw new AssertionError("Black dragon timeout");
    }
    @SubscribeEvent public static void frame(TickEvent.RenderTickEvent e)throws Exception{
        if(!Boolean.getBoolean("sourceofmystery.blackDragonCheck") || ended)return;
        var mc=Minecraft.getInstance();
        if(e.phase!=TickEvent.Phase.END){
            // Keep the isolated test framebuffer usable when Windows reports a
            // minimized 1x1 drawable. Leave the actual desktop window alone.
            if(battle && mc.level!=null && (mc.getMainRenderTarget().width!=1280 || mc.getMainRenderTarget().height!=720)){
                mc.getWindow().setWidth(1280);
                mc.getWindow().setHeight(720);
                mc.resizeDisplay();
            }
            return;
        }
        if(mc.player==null||mc.level==null||mc.level.dimension()!=Level.END)return;
        if(soulPreview){
            if(facePreview && age>=45 && !mc.isPaused()){
                if(frameTimes.length()==0)System.out.println("SOUL_TARGET "+mc.getMainRenderTarget().width+"x"+mc.getMainRenderTarget().height);
                frameTimes.append(age).append(',').append(System.nanoTime()).append((char)10);
                if(!soulBench)capture(mc);
                if(age>(motionPreview?1010:365)){
                    ended=true;
                    Files.writeString(Path.of("frame-times.csv"),frameTimes);
                    if(soulBench){System.out.println("SOUL_BENCH complete");mc.stop();return;}
                    encoder.shutdown();
                    if(!encoder.awaitTermination(20,java.util.concurrent.TimeUnit.SECONDS))throw new java.io.IOException("Encoder timeout");
                    if(writeError!=null)throw writeError;
                    System.out.println("SOUL_DUPLICATED "+duplicated);
                    pipe.close();int code=video.waitFor();
                    System.out.println("SOUL_VIDEO frames="+captured+" code="+code);
                    mc.stop();return;
                }
            }
            if(!soulBench && shot!=age && ((motionPreview && (age%10==0||age==351||age==352||age==353||age==293||age==294||age==262||age==299||age==339||age==381||age==425||age==524||age==182||age==219||age==259||age==299||age==345||age==443||age==527))||age==115||age==127||age==141||age==171||age==185||age==55||age==67||age==83||age==88||age==95||age==101||age==123||age==145||age==155||age==166||age==177||age==205||age==216||age==258||age==269||age==218||age==246||age==252||age==258||age==296||age==309||age==342||age==355)){
                shot=age;
                System.out.println("SOUL_FRAME "+age+" fps="+mc.getFps()+" custom="+(DragonSoulSkin.active!=null));
                if(!motionPreview || age==88 || age==141 || age==190 || age==352)Screenshot.grab(mc.gameDirectory,"soul-"+age+".png",mc.getMainRenderTarget(),message->{});
            }
            return;
        }
        if(battle){recordBattle(mc);return;}
        if(profile){
            for(var entity:mc.level.entitiesForRendering())if(entity instanceof LegendaryBlackDragon dragon && dragon.getUUID().equals(specimen)){
                int tick=++inspectTicks;
                if(tick==1)inspect(mc,dragon,35,9,9);
                if(tick==55)inspect(mc,dragon,-35,12,10);
                if(tick==110)inspect(mc,dragon,29,22,12);
                if(tick==165)inspect(mc,dragon,-12,24,26);
                if(tick==50 || tick==105 || tick==160 || tick==215)
                    Screenshot.grab(mc.gameDirectory,"profile-"+tick+".png",mc.getMainRenderTarget(),m->{});
                if(tick>240){ended=true;mc.stop();}
            }
            return;
        }
        var field=BlackDragonDirector.class.getDeclaredField("world");field.setAccessible(true);
        if(preview && age>=275 && !ended && !inspection && !mc.isPaused())capture(mc);
        if(cityTicks>0){
            for(var en:mc.level.entitiesForRendering())if(en instanceof DragonSoulBoss elite){
                if(elite.isInvisible() || elite.getMaxHealth()!=480 || mc.getCameraEntity()!=mc.player)throw new AssertionError("Elite intro");
                System.out.println("DRAGON_CHECK end city guard "+elite.position());
                Files.writeString(Path.of("city.json"),"{\"hp\":"+elite.getHealth()+",\"noIntro\":true}");
                ended=true;mc.stop();return;
            }
            if(++cityTicks>1400)throw new AssertionError("No city guard");
            return;
        }
        if(field.get(null)!=null) {
            started=true;
            var clock=BlackDragonDirector.class.getDeclaredField("time");clock.setAccessible(true);
            float t=clock.getFloat(null);
            if(t>=291 && mc.getCameraEntity()!=mc.player)throw new AssertionError("Camera still locked after reveal");
            if(preview){
                watch(mc,t);
                if(shot<previewFrames.length && t>=previewFrames[shot]){
                    System.out.println("DRAGON_CHECK t="+t+" fps="+mc.getFps()+" frame="+captured+" camera="+mc.getCameraEntity().getType());
                    Screenshot.grab(mc.gameDirectory,"game-"+previewFrames[shot++]+".png",mc.getMainRenderTarget(),m->{});
                }
                return;
            }
            if(shot<frames.length && t>=frames[shot]){
                if(frames[shot]==141 && t>143 || frames[shot]==350 && t>=362)throw new AssertionError("Missed reveal at "+t);
                System.out.println("DRAGON_CHECK t="+t+" fps="+mc.getFps()+" camera="+mc.getCameraEntity().getType()+" at="+mc.gameRenderer.getMainCamera().getPosition());
                Screenshot.grab(mc.gameDirectory,"frame-"+frames[shot++]+".png",mc.getMainRenderTarget(),m->{});
            }
        }else if(started)for(var en:mc.level.entitiesForRendering())if(en instanceof LegendaryBlackDragon boss && boss.tickCount>25) {
            if(preview){
                if(inspection){
                    inspectTicks++;
                    if(inspectTicks==55 || inspectTicks==105){
                        String filename=inspectTicks==55?"profile.png":"prime-head.png";
                        Screenshot.grab(mc.gameDirectory,filename,mc.getMainRenderTarget(),m->{});
                    }
                    if(inspectTicks==61)inspect(mc,boss,17,35,12);
                    if(inspectTicks>125){ended=true;mc.stop();}
                    return;
                }
                if(boss.move()==LegendaryBlackDragon.Move.ROAR)throw new AssertionError("unexpected second roar");
                if(boss.tickCount<78)return;
                if(mc.getCameraEntity()!=mc.player || boss.getMaxHealth()!=10000)throw new AssertionError("Bad handover");
                inspection=true;pipe.close();int code=video.waitFor();
                Files.writeString(Path.of("arrival.json"),"{\"hp\":"+boss.getHealth()+",\"captures\":"+shot+",\"frames\":"+captured+",\"encoder\":"+code+",\"cameraRestored\":true}");
                System.out.println("DRAGON_CHECK handed off to "+boss.getName().getString()+" frames="+captured);
                inspect(mc,boss,39,19,10);return;
            }
            if(boss.tickCount<55 && shot==frames.length){
                Screenshot.grab(mc.gameDirectory,"fight.png",mc.getMainRenderTarget(),m->{});shot++;
            }
            if(boss.tickCount<65)return;
            if(mc.getCameraEntity()!=mc.player || boss.getMaxHealth()!=10000 || shot!=frames.length+1)throw new AssertionError("Bad handover");
            if(!air) {
                air=true;
                var server=mc.getSingleplayerServer();
                server.execute(()->{
                    var l=server.getLevel(Level.END);
                    var d=(LegendaryBlackDragon)l.getEntity(boss.getUUID());
                    var p=server.getPlayerList().getPlayers().get(0);
                    p.teleportTo(l,1.5,92,69,180,0);
                    try{
                        var type=LegendaryBlackDragon.class;
                        for(String fieldName:new String[]{"base","locked","heading"}){
                            var f=type.getDeclaredField(fieldName); f.setAccessible(true);
                            if(fieldName.equals("heading"))f.setFloat(d,d.getYRot());
                            else f.set(d,fieldName.equals("base")?d.position():new net.minecraft.world.phys.Vec3(.5,64,.5));
                        }
                        var begin=type.getDeclaredMethod("begin",LegendaryBlackDragon.Move.class);
                        begin.setAccessible(true);begin.invoke(d,LegendaryBlackDragon.Move.CROSS);
                    }catch(Exception ex){throw new IllegalStateException(ex);}
                });
                return;
            }
            if(boss.move()==LegendaryBlackDragon.Move.CROSS){
                if(pass<combat.length && boss.age(0)>=combat[pass]){
                    Screenshot.grab(mc.gameDirectory,"air-"+combat[pass++]+".png",mc.getMainRenderTarget(),m->{});
                }
                return;
            }
            if(pass==0)return;
            if(pass!=combat.length)throw new AssertionError("Flight cut short "+pass);
            Files.writeString(Path.of("dragon.json"),"{\"hp\":"+boss.getHealth()+",\"captures\":"+(shot+pass)+",\"cameraRestored\":true}");
            cityTicks=1;
            var server=mc.getSingleplayerServer();
            server.execute(()->{
                var l=server.getLevel(Level.END);
                var p=server.getPlayerList().getPlayers().get(0);
                var city=l.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.STRUCTURE)
                        .getHolderOrThrow(net.minecraft.world.level.levelgen.structure.BuiltinStructures.END_CITY);
                var found=l.getChunkSource().getGenerator().findNearestMapStructure(l,net.minecraft.core.HolderSet.direct(city),
                        new net.minecraft.core.BlockPos(1500,70,1000),25,false);
                if(found==null)throw new AssertionError("No End City in test world");
                var at=found.getFirst();
                System.out.println("DRAGON_CHECK city "+at);
                l.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(true,server);
                l.getChunk(at.getX()>>4,at.getZ()>>4);
                p.teleportTo(l,at.getX()+.5,105,at.getZ()+.5,0,0);
                p.getAbilities().flying=true;p.onUpdateAbilities();
            });
            return;
        }
    }
}
