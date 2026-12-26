package com.sourceofmystery.client;

import com.google.gson.GsonBuilder;
import com.sourceofmystery.SourceOfMystery;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import java.nio.file.Files;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Isolated integrated-server check for the optional Nether spawn hook and chunk delivery. */
@Mod.EventBusSubscriber(modid="sourceofmystery", value=Dist.CLIENT)
public final class NetherTravelCheck {
    private static volatile Throwable failed;
    private static volatile boolean checked;
    private static int ticks, delivered, waitTicks;
    private static final int STEPS=9;
    private static int x(int i) { return -424 - 64*i; }

    @SubscribeEvent public static void client(TickEvent.ClientTickEvent e) throws Exception {
        if (!Boolean.getBoolean("sourceofmystery.netherTravel") || e.phase!=TickEvent.Phase.END) return;
        var mc=Minecraft.getInstance();
        var server=mc.getSingleplayerServer();
        if (failed!=null) throw new AssertionError(failed);
        if(mc.player==null || server==null || mc.level==null || ++ticks<110) return;
        if(ticks==110) {
            mc.setScreen(null);
            server.execute(()->{
                try {
                    var level=server.getLevel(Level.NETHER);
                    var player=server.getPlayerList().getPlayers().get(0);
                    player.setGameMode(GameType.SPECTATOR);
                    player.teleportTo(level,x(0),76,184,0,0);
                    var method=Class.forName("com.fartypoopy.sexmod.entity.GalathBoss")
                            .getMethod("canSpawnAt",ServerLevel.class,BlockPos.class);
                    var pos=new BlockPos(x(0),160,184);
                    if(!(boolean)method.invoke(null,level,pos)) throw new AssertionError("main-thread air check refused");
                    CompletableFuture.runAsync(()->{
                        try {
                            if((boolean)method.invoke(null,level,pos)) throw new AssertionError("async check accepted");
                            if((boolean)method.invoke(null,level,new BlockPos(300008,160,300008))) throw new AssertionError("remote check accepted");
                            server.execute(()->{
                                if(level.getChunkSource().getChunkNow(18750,18750)!=null) failed=new AssertionError("forced load");
                                else checked=true;
                            });
                        } catch(Throwable ex) { failed=ex; }
                    });
                } catch(Throwable ex){failed=ex;}
            });
        }
        if(!checked || mc.level.dimension()!=Level.NETHER || Math.abs(mc.player.getX()-x(delivered))>3
                || !mc.level.hasChunk(x(delivered)>>4,184>>4) || ++waitTicks<18) return;
        waitTicks=0;
        int index=++delivered;
        SourceOfMystery.LOGGER.info("NETHER_CHUNK {} ticks={}",index,ticks);
        if(index==STEPS) {
            var report=Map.of("delivered",delivered,"distance",64*(STEPS-1),"ticks",ticks,"asyncBlocked",checked,
                    "mainAllowed",true,"mods",ModList.get().size(),"neo",ModList.get().getModContainerById("sexmod").orElseThrow().getModInfo().getVersion().toString());
            Files.writeString(mc.gameDirectory.toPath().resolve("nether.json"),new GsonBuilder().setPrettyPrinting().create().toJson(report));
            SourceOfMystery.LOGGER.info("NETHER_TRAVEL_OK {}",report);
            mc.stop();
        } else server.execute(()->server.getPlayerList().getPlayers().get(0).teleportTo(x(index),76,184));
    }
}
