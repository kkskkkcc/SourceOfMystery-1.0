package com.sourceofmystery.client;

import com.google.gson.GsonBuilder;
import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.entity.ModEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.function.Supplier;

/** Drive the real EyeLib attachment through Mob.tick without modifying a player save. */
@Mod.EventBusSubscriber(modid = "sourceofmystery", value = Dist.CLIENT)
public final class EyeLibTargetSmokeCheck {
    private static int ticks;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) throws Exception {
        if (!Boolean.getBoolean("sourceofmystery.eyeTargetCheck") || e.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        boolean savedWorld = Boolean.getBoolean("sourceofmystery.eyeWorld");
        ++ticks;
        if (savedWorld && ticks == 10) {
            // Only in an isolated copy, move the offline test player into the crash chunk.
            mc.options.pauseOnLostFocus = false;
            var server = mc.getSingleplayerServer();
            server.execute(() -> {
                var player = server.getPlayerList().getPlayers().get(0);
                player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                player.teleportTo(server.overworld(), 53.37, 73, 280.4, 180, 0);
            });
        }
        if (ticks != (savedWorld ? 220 : 45)) return;
        var level = mc.level;
        var results = new LinkedHashMap<String,Object>();
        if (savedWorld) {
            var box = new net.minecraft.world.phys.AABB(53,69,278,54,70,279).inflate(64);
            int age = level.getEntitiesOfClass(com.sourceofmystery.entity.GuardianSpirit.class, box)
                    .stream().mapToInt(g -> g.tickCount).max().orElse(-1);
            results.put("live_guardian_ticks",age);
        }
        results.put("mods", ModList.get().size());
        results.put("master", mc.options.getSoundSourceVolume(SoundSource.MASTER));
        results.put("forge", ModList.get().getModContainerById("forge").orElseThrow().getModInfo().getVersion().toString());
        results.put("java", System.getProperty("java.version"));
        if (ModList.get().isLoaded("eyelib")) {
            results.put("eyelib", ModList.get().getModContainerById("eyelib").orElseThrow().getModInfo().getVersion().toString());
            String base = "io.github.tt432.eyelib.";
            var type = ((Supplier<?>) Class.forName(base+"capability.EyelibAttachableData")
                    .getField("EXTRA_ENTITY_UPDATE").get(null)).get();
            var set = Class.forName(base+"util.data_attach.DataAttachmentHelper").getMethod("set",
                    Class.forName(base+"util.data_attach.DataAttachmentType"), Entity.class, Object.class);
            var data = Class.forName(base+"capability.ExtraEntityUpdateData");
            var empty = data.getMethod("empty").invoke(null);
            var target = data.getMethod("withTargetId", int.class);
            var guardian = ModEntities.GUARDIAN_SPIRIT.get().create(level);
            guardian.setPos(mc.player.position().add(2, 0, 0));
            var cow = EntityType.COW.create(level);
            var orb = new ExperienceOrb(level, 0, 0, 0, 1);
            var arrow = new Arrow(level, 0, 0, 0);
            for (Entity entity : new Entity[]{cow, orb, arrow}) {
                entity.setPos(mc.player.position().add(3, 0, 0));
                level.putNonPlayerEntity(entity.getId(), entity);
                if (level.getEntity(entity.getId()) != entity) throw new AssertionError("fixture entity missing");
            }
            boolean baseline = Boolean.getBoolean("sourceofmystery.eyeExpectCrash");
            set.invoke(null, type, guardian, target.invoke(empty, cow.getId()));
            guardian.tick();
            if (guardian.getTarget() != cow) throw new AssertionError("valid target rejected");
            results.put("living", true);
            set.invoke(null, type, guardian, target.invoke(empty, orb.getId()));
            try {
                guardian.tick();
                if (baseline) throw new AssertionError("baseline did not reproduce");
            } catch (ClassCastException ex) {
                var frame = ex.getStackTrace()[0];
                if (!baseline || !frame.getClassName().equals(data.getName()) || !ex.getMessage().contains("ExperienceOrb")) throw ex;
                results.put("baseline", frame.toString() + " " + ex.getMessage());
            }
            if (!baseline) {
                if (guardian.getTarget() != null) throw new AssertionError("stale target retained");
                results.put("orb", true);
                for (int id : new int[]{orb.getId(), arrow.getId(), -2000000}) {
                    set.invoke(null, type, guardian, target.invoke(empty, id));
                    for (int i = 0; i < 20; i++) guardian.tick();
                    if (guardian.getTarget() != null) throw new AssertionError("invalid target accepted");
                }
                results.put("invalid_ticks", 60);
                set.invoke(null, type, guardian, target.invoke(empty, cow.getId()));
                guardian.tick();
                if (guardian.getTarget() != cow) throw new AssertionError("target not reacquired");
                results.put("reacquired", true);
            }
        } else {
            ModEntities.GUARDIAN_SPIRIT.get().create(level).tick();
            results.put("absent", true);
        }
        Files.writeString(mc.gameDirectory.toPath().resolve("eye-target.json"), new GsonBuilder().setPrettyPrinting().create().toJson(results));
        SourceOfMystery.LOGGER.info("EYE_TARGET_OK {}", results);
        mc.stop();
    }
}
