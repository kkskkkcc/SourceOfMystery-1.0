package com.sourceofmystery.entity;

import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.network.BlackDragonPacket;
import com.sourceofmystery.advancement.AdvancementHelper;
import com.sourceofmystery.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.structures.EndCityPieces;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import java.util.*;
import static com.sourceofmystery.cinematic.BlackDragonTimeline.*;

@Mod.EventBusSubscriber(modid=SourceOfMystery.MOD_ID)
public final class DragonSoulSpawnHandler {
    private static boolean onIsland(ServerPlayer p) {
        return p.isAlive() && !p.hasDisconnected() && p.position().horizontalDistanceSqr() <= 160*160;
    }

    // Vanilla removes the dragon after tickDeath 200, after the portal and XP.
    // Chunk unload, /kill before the animation and canceled fatal damage are not victories.
    @SubscribeEvent public static void onDragonGone(EntityLeaveLevelEvent e) {
        if (!(e.getLevel() instanceof ServerLevel l) || l.dimension()!=Level.END
                || !(e.getEntity() instanceof EnderDragon d) || d.dragonDeathTime<200
                || d.getRemovalReason()!=Entity.RemovalReason.KILLED || d.position().horizontalDistanceSqr()>160*160) return;
        State s=State.get(l);
        if (s.tick>=0 || d.getUUID().equals(s.last)) return;
        s.last=d.getUUID();
        s.tick=0;
        s.start=l.getGameTime();
        s.setDirty();
    }

    @SubscribeEvent public static void onPlayerKilled(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer && e.getSource().getEntity() instanceof DragonSoulBoss soul) soul.onKilledPlayer();
    }
    @SubscribeEvent public static void onDismount(EntityMountEvent e) {
        if (e.isDismounting() && e.getEntityBeingMounted() instanceof DragonSoulBoss soul) {
            Entity rider=e.getEntityMounting();
            if (rider.isAlive() && !rider.isRemoved() && !(rider instanceof ServerPlayer p && p.hasDisconnected())
                    && soul.isAlive() && soul.isHolding(rider)) e.setCanceled(true);
        }
    }
    @SubscribeEvent public static void protectViewer(LivingAttackEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && p.level().dimension()==Level.END && onIsland(p)
                && !e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            State s=State.get(p.serverLevel());
            if (s.tick>0 && s.tick<=END && !free(s.tick) && s.viewers.contains(p.getUUID())) e.setCanceled(true);
        }
    }

    @SubscribeEvent public static void tick(TickEvent.LevelTickEvent e) {
        if (e.phase!=TickEvent.Phase.END || !(e.level instanceof ServerLevel l) || l.dimension()!=Level.END) return;
        State s=State.get(l);
        for (ServerPlayer p:l.players()) {
            if ((l.getGameTime()+p.getId())%60==0 && p.isAlive() && !p.isSpectator() && p.position().horizontalDistanceSqr()>800*800)
                city(l,p,s);
        }
        if (s.tick<0) return;
        ServerPlayer lead=l.players().stream().filter(DragonSoulSpawnHandler::onIsland)
                .min(Comparator.comparingDouble(p->p.position().horizontalDistanceSqr())).orElse(null);
        if (lead==null) { s.viewers.clear(); return; }
        if (s.tick==0) {
            if (!l.getEntitiesOfClass(LegendaryBlackDragon.class,new AABB(-192,-64,-192,192,320,192),Entity::isAlive).isEmpty()) {
                s.tick=-1; s.setDirty(); return;
            }
            if (!site(l,lead,s)) return;
        }
        s.viewers.removeIf(id->!(l.getEntity(id) instanceof ServerPlayer p) || !onIsland(p));
        for (ServerPlayer p:l.players()) if (onIsland(p) && (s.viewers.add(p.getUUID()) || s.tick%40==0 || s.tick==END)) {
            ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(()->p),new BlackDragonPacket(s.start,s.tick,s.landing,s.yaw));
        }
        if (s.tick<END) { s.tick++; s.setDirty(); return; }
        if (!l.hasChunkAt(BlockPos.containing(s.landing))) {
            if (!site(l,lead,s)) return;
        }
        var boss=ModEntities.BLACK_DRAGON.get().create(l);
        if (boss==null) return;
        boss.moveTo(s.landing.x,s.landing.y,s.landing.z,s.yaw,0);
        boss.setYBodyRot(s.yaw);
        boss.setYHeadRot(s.yaw);
        boss.finalizeSpawn(l,l.getCurrentDifficultyAt(boss.blockPosition()),MobSpawnType.EVENT,null,null);
        if (l.addFreshEntity(boss)) {
            s.tick=-1;
            s.setDirty();
            for (ServerPlayer p:l.players()) {
                if (s.viewers.contains(p.getUUID()) && onIsland(p) && !p.isSpectator())
                    AdvancementHelper.grantAdvancement(p,"awaken_black_dragon");
            }
            s.viewers.clear();
        }
    }

    private static boolean site(ServerLevel l,ServerPlayer p,State s) {
        double best=Double.MAX_VALUE;
        for(int radius:new int[]{30,22,36})for (int i=0;i<32;i++) {
            double angle=i*Math.PI/16;
            int x=(int)Math.round(radius*Math.cos(angle)), z=(int)Math.round(radius*Math.sin(angle));
            if (!l.hasChunk(x>>4,z>>4)) continue;
            int y=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
            if (y<35 || y>85) continue;
            var floor=l.getBlockState(new BlockPos(x,y-1,z));
            if(!floor.isSolid()||BlackDragonFire.protectedBlock(floor))continue;
            Vec3 pt=new Vec3(x+.5,y,z+.5),d=p.position().subtract(pt);
            double score=Math.abs(d.horizontalDistance()-46)+Math.abs(y-p.getY())*.5
                    +Math.abs(radius-30)*.33+(floor.is(Blocks.END_STONE)?0:48);
            if (score>=best) continue;
            float yaw=(float)Math.toDegrees(Math.atan2(-d.x,d.z));
            Vec3 sea=offshore(pt,yaw);
            // Prefer a clear ascent lane in the gap between obsidian pillars.
            // Only read loaded heightmaps, never request terrain for the cinematic.
            Vec3 eye=p.getEyePosition(),target=sea.add(0,14,0);
            for(int step=2;step<=72;step++){
                Vec3 ray=eye.lerp(target,step/72.0);
                int rx=(int)Math.floor(ray.x),rz=(int)Math.floor(ray.z);
                if(!l.hasChunk(rx>>4,rz>>4))continue;
                int top=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,rx,rz);
                if(step==72 && top>l.getMinBuildHeight()){score+=160;break;}
                if(top>ray.y-1){score+=60;break;}
            }
            if(score>=best)continue;
            best=score;s.landing=pt;s.yaw=yaw;
        }
        return best<Double.MAX_VALUE;
    }

    // Vanilla ship.nbt: the Elytra is at (6,5,7) in a three-block-high cabin.
    // The unobstructed deck behind the mast fits the 1.5 x 4 guard in all rotations.
    private static final BlockPos SHIP_DECK = new BlockPos(6, 7, 17);

    private static void city(ServerLevel l, ServerPlayer p, State s) {
        if (l.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL ||
                !l.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING)) return;
        var city = l.registryAccess().registryOrThrow(Registries.STRUCTURE).get(BuiltinStructures.END_CITY);
        if (city == null) return;

        // The ship may be several chunks away from the tower that owns the start.
        // Only follow references from loaded chunks. Never force-load a city during a tick.
        var starts = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        var chunks = l.getChunkSource();
        var here = p.chunkPosition();
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
            var chunk = chunks.getChunkNow(here.x + dx, here.z + dz);
            if (chunk != null) starts.addAll(chunk.getReferencesForStructure(city));
        }
        for (long id : starts) {
            if (s.cities.contains(id)) continue;
            var origin = chunks.getChunkNow(ChunkPos.getX(id), ChunkPos.getZ(id));
            if (origin == null) continue;
            var start = origin.getStartForStructure(city);
            if (start == null || !start.isValid()) continue;
            for (var piece : start.getPieces()) {
                if (!(piece instanceof EndCityPieces.EndCityPiece ship)) continue;
                var deck = ship.templatePosition().offset(
                        StructureTemplate.calculateRelativePosition(ship.placeSettings(), SHIP_DECK));
                if (!ship.getBoundingBox().isInside(deck)
                        || p.position().subtract(Vec3.atCenterOf(deck)).horizontalDistanceSqr() > 56 * 56) continue;
                // Check the template key, not the shape, block palette or removable item frame.
                if (!"ship".equals(ship.createTag(StructurePieceSerializationContext.fromLevel(l)).getString("Template"))) continue;
                if (!l.isPositionEntityTicking(deck)) continue;
                boolean loaded = true;
                for (int x : new int[]{-1, 1}) for (int z : new int[]{-1, 1}) {
                    if (chunks.getChunkNow((deck.getX()+x)>>4, (deck.getZ()+z)>>4) == null) loaded = false;
                }
                if (!loaded || !l.getBlockState(deck).is(Blocks.PURPUR_BLOCK)) continue;
                var mob = ModEntities.DRAGON_SOUL_BOSS.get().create(l);
                if (mob == null) return;
                var pos = Vec3.atBottomCenterOf(deck.above()).add(0, .05, 0);
                float yaw = (float)Math.toDegrees(Math.atan2(pos.x - p.getX(), p.getZ() - pos.z));
                mob.moveTo(pos.x, pos.y, pos.z, yaw, 0);
                mob.setYBodyRot(yaw);
                mob.setYHeadRot(yaw);
                if (!l.noCollision(mob, mob.getBoundingBox())) continue;
                mob.setPersistenceRequired();
                mob.finalizeSpawn(l, l.getCurrentDifficultyAt(deck), MobSpawnType.STRUCTURE, null, null);
                // Vanilla generates at most one ship per city. Preserve existing saves and kills.
                if (l.addFreshEntity(mob)) {
                    s.cities.add(id);
                    s.setDirty();
                }
                return;
            }
        }
    }
    private static final class State extends SavedData {
        int tick=-1;
        long start;
        UUID last;
        float yaw;
        Vec3 landing=Vec3.ZERO;
        final Set<Long> cities=new HashSet<>();
        final Set<UUID> viewers=new HashSet<>();
        static State get(ServerLevel l) {
            return l.getDataStorage().computeIfAbsent(State::load,State::new,"sourceofmystery_black_dragon");
        }
        static State load(CompoundTag t) {
            State s=new State();
            s.tick=t.getInt("Tick"); s.start=t.getLong("Start"); s.yaw=t.getFloat("Yaw");
            if(t.hasUUID("Dragon")) s.last=t.getUUID("Dragon");
            s.landing=new Vec3(t.getDouble("X"),t.getDouble("Y"),t.getDouble("Z"));
            for(long k:t.getLongArray("Cities")) s.cities.add(k);
            return s;
        }
        @Override public CompoundTag save(CompoundTag t) {
            t.putInt("Tick",tick); t.putLong("Start",start); t.putFloat("Yaw",yaw);
            if(last!=null)t.putUUID("Dragon",last);
            t.putDouble("X",landing.x);t.putDouble("Y",landing.y);t.putDouble("Z",landing.z);
            t.putLongArray("Cities",cities.stream().mapToLong(Long::longValue).toArray());
            return t;
        }
    }
}
