package com.sourceofmystery.block;

import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.advancement.AdvancementHelper;
import com.sourceofmystery.energy.MysteryEnergy;
import com.sourceofmystery.entity.BossSpawnHandler;
import com.sourceofmystery.item.ModItems;
import com.sourceofmystery.recipe.altar.AltarRecipe;
import com.sourceofmystery.recipe.ModRecipes;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import com.sourceofmystery.network.AltarRitualPacket;
import com.sourceofmystery.network.ModNetwork;
import com.sourceofmystery.recipe.altar.AltarRecipeTier;
import com.sourceofmystery.sound.ModSounds;
import net.minecraftforge.network.PacketDistributor;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = SourceOfMystery.MOD_ID)
public class MysteryAltarBlock extends Block {

    public static final int SCAN_RADIUS = 5;
    private static final int MAX_LISTED_MATERIALS = 5;
    private static final Map<ServerLevel, Map<BlockPos, CraftAnimation>> ACTIVE_ANIMATIONS = new HashMap<>();

    public MysteryAltarBlock() {
        super(Properties.copy(Blocks.STONE)
                .strength(3.0F, 6.0F)
                .noOcclusion());
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        ServerPlayer serverPlayer = (ServerPlayer) player;
        ServerLevel serverLevel = (ServerLevel) level;

        // 手持龙魂右键：献祭龙魂和五行之源，召唤神威天道
        ItemStack held = player.getItemInHand(hand);
        if (held.is(ModItems.DRAGON_SOUL.get())) {
            summonBoss(serverLevel, pos, player, held);
            return InteractionResult.SUCCESS;
        }

        BlockPos altarPos = pos.immutable();
        if (isAnimating(serverLevel, altarPos)) {
            player.sendSystemMessage(Component.translatable("message.sourceofmystery.altar.busy")
                    .withStyle(ChatFormatting.YELLOW));
            return InteractionResult.SUCCESS;
        }

        // 首次使用祭坛：授予"神秘起源"成就，初始化并解锁神秘之能 HUD
        if (!AdvancementHelper.hasAdvancement(serverPlayer, "mysterious_origin")) {
            AdvancementHelper.grantAdvancement(serverPlayer, "mysterious_origin");
        }
        MysteryEnergy.initPlayer(player);
        MysteryEnergy.setGuiUnlocked(player, true);

        // 多行信息发到聊天栏（action bar 只能显示一行，连续发送会互相覆盖）
        player.sendSystemMessage(Component.empty()
                .append(Component.translatable("message.sourceofmystery.altar.header")
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
                .append(" ")
                .append(Component.translatable("message.sourceofmystery.altar.energy",
                        value(MysteryEnergy.getEnergy(player), ChatFormatting.GREEN),
                        value(MysteryEnergy.getEnergyMax(player), ChatFormatting.YELLOW))
                        .withStyle(ChatFormatting.GRAY)));

        List<ItemEntity> nearbyItems = findNearbyItems(level, pos);
        Map<Item, Integer> availableItems = countItems(nearbyItems);
        if (!availableItems.isEmpty()) {
            player.sendSystemMessage(Component.translatable("message.sourceofmystery.altar.materials",
                    describeMaterials(availableItems)).withStyle(ChatFormatting.GRAY));
        }

        List<ItemStack> stacks = nearbyItems.stream().map(ItemEntity::getItem).toList();
        AltarRecipe recipe = null;
        int[] allocation = null;
        for (AltarRecipe candidate : sortedRecipes(level)) {
            allocation = candidate.allocate(stacks);
            if (allocation != null) {
                recipe = candidate;
                break;
            }
        }
        if (recipe == null) {
            player.sendSystemMessage(Component.translatable("message.sourceofmystery.altar.no_recipe", SCAN_RADIUS)
                    .withStyle(ChatFormatting.RED));
            return InteractionResult.SUCCESS;
        }

        List<ItemStack> visualMaterials = consumedStacks(nearbyItems, allocation);
        List<Vec3> visualPositions = consumedPositions(nearbyItems, allocation);
        consumeItems(nearbyItems, allocation);
        ItemStack output = recipe.assemble(new SimpleContainer(), level.registryAccess());
        startCraftingAnimation(serverLevel, altarPos, visualMaterials, visualPositions, output,
                recipe.getTier(), player.getUUID());
        return InteractionResult.SUCCESS;
    }

    private static boolean isAnimating(ServerLevel level, BlockPos pos) {
        return ACTIVE_ANIMATIONS.getOrDefault(level, Map.of()).containsKey(pos);
    }

    private static void startCraftingAnimation(ServerLevel level, BlockPos pos, List<ItemStack> materials,
                                               List<Vec3> positions, ItemStack output, AltarRecipeTier tier, UUID playerId) {
        CraftAnimation animation = new CraftAnimation(pos, materials, positions, output, tier, playerId);
        ACTIVE_ANIMATIONS.computeIfAbsent(level, ignored -> new HashMap<>()).put(pos, animation);
        animation.cue(level, SoundEvents.ENCHANTMENT_TABLE_USE, .85F, AltarRitualPacket.usesChaosCore(tier) ? .685F : 1.18F - tier.getPriority() * .055F);
    }

    /**
     * 召唤神威天道需要的五行之源（加上手里的龙魂），各 1 个，从背包里扣
     */
    private static List<Item> summonOfferings() {
        return List.of(ModItems.WOOD_SOURCE.get(), ModItems.GOLD_SOURCE.get(), ModItems.WATER_SOURCE.get(),
                ModItems.FIRE_SOURCE.get(), ModItems.EARTH_SOURCE.get());
    }

    /**
     * 献祭龙魂 + 五行之源开始召唤；材料不全或同一维度已有召唤在进行时什么都不消耗
     */
    private static void summonBoss(ServerLevel level, BlockPos pos, Player player, ItemStack soul) {
        boolean creative = player.getAbilities().instabuild;
        if (!creative) {
            MutableComponent missing = Component.empty();
            boolean anyMissing = false;
            for (Item offering : summonOfferings()) {
                if (player.getInventory().countItem(offering) <= 0) {
                    if (anyMissing) {
                        missing.append(Component.literal(", ").withStyle(ChatFormatting.GRAY));
                    }
                    missing.append(offering.getDescription().copy().withStyle(ChatFormatting.YELLOW));
                    anyMissing = true;
                }
            }
            if (anyMissing) {
                player.sendSystemMessage(Component.translatable("message.sourceofmystery.altar.summon_missing", missing)
                        .withStyle(ChatFormatting.RED));
                return;
            }
        }
        if (!BossSpawnHandler.startSummon(level, pos)) {
            player.sendSystemMessage(Component.translatable("message.sourceofmystery.altar.summon_busy")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        if (!creative) {
            soul.shrink(1);
            for (Item offering : summonOfferings()) {
                consumeOne(player, offering);
            }
        }
        level.playSound(null, pos, SoundEvents.WITHER_SPAWN, SoundSource.BLOCKS, 1.0F, 0.8F);
        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.getX() + 0.5, pos.getY() + 1.2, pos.getZ() + 0.5,
                40, 0.4, 0.4, 0.4, 0.05);
    }

    private static void consumeOne(Player player, Item item) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(item)) {
                stack.shrink(1);
                return;
            }
        }
    }

    private static MutableComponent value(Object value, ChatFormatting color) {
        return Component.literal(String.valueOf(value)).withStyle(color);
    }

    private static Component describeMaterials(Map<Item, Integer> items) {
        MutableComponent list = Component.empty();
        int shown = 0;
        for (Map.Entry<Item, Integer> entry : items.entrySet()) {
            if (shown == MAX_LISTED_MATERIALS) {
                list.append(Component.literal(", ...").withStyle(ChatFormatting.GRAY));
                break;
            }
            if (shown > 0) {
                list.append(Component.literal(", ").withStyle(ChatFormatting.GRAY));
            }
            list.append(entry.getKey().getDescription().copy().withStyle(ChatFormatting.YELLOW))
                    .append(Component.literal(" x" + entry.getValue()).withStyle(ChatFormatting.YELLOW));
            shown++;
        }
        return list;
    }

    /**
     * 找出祭坛周围 SCAN_RADIUS 格球形范围内的掉落物
     */
    private static List<ItemEntity> findNearbyItems(Level level, BlockPos altarPos) {
        Vec3 center = altarPos.getCenter();
        double radiusSq = SCAN_RADIUS * SCAN_RADIUS;
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(altarPos).inflate(SCAN_RADIUS),
                e -> e.isAlive() && !e.getItem().isEmpty() && e.position().distanceToSqr(center) <= radiusSq);
    }

    private static Map<Item, Integer> countItems(List<ItemEntity> itemEntities) {
        Map<Item, Integer> items = new HashMap<>();
        for (ItemEntity itemEntity : itemEntities) {
            ItemStack stack = itemEntity.getItem();
            items.merge(stack.getItem(), stack.getCount(), Integer::sum);
        }
        return items;
    }

    /**
     * 所有祭坛配方，按等级从高到低排序（同等级按配方 ID 排序，保证结果稳定）
     */
    private static List<AltarRecipe> sortedRecipes(Level level) {
        return level.getRecipeManager().getAllRecipesFor(ModRecipes.ALTAR_TYPE.get()).stream()
                .sorted(Comparator.comparingInt((AltarRecipe r) -> r.getTier().getPriority()).reversed()
                        .thenComparing(r -> r.getId().toString()))
                .toList();
    }

    /**
     * 按配方的分配结果从掉落物中扣除材料
     */
    private static void consumeItems(List<ItemEntity> itemEntities, int[] allocation) {
        for (int i = 0; i < itemEntities.size(); i++) {
            int take = allocation[i];
            if (take <= 0) {
                continue;
            }
            ItemEntity itemEntity = itemEntities.get(i);
            ItemStack stack = itemEntity.getItem();
            if (take >= stack.getCount()) {
                itemEntity.discard();
            } else {
                // 必须通过 setItem 更新，直接改 stack 数量不会同步到客户端
                itemEntity.setItem(stack.copyWithCount(stack.getCount() - take));
            }
        }
    }

    /** 保存实际被扣除的物品和位置，用于客户端演出和中断退款。 */
    private static List<ItemStack> consumedStacks(List<ItemEntity> itemEntities, int[] allocation) {
        List<ItemStack> stacks = new java.util.ArrayList<>();
        for (int i = 0; i < itemEntities.size(); i++) {
            if (allocation[i] > 0) {
                stacks.add(itemEntities.get(i).getItem().copyWithCount(allocation[i]));
            }
        }
        return stacks;
    }

    private static List<Vec3> consumedPositions(List<ItemEntity> itemEntities, int[] allocation) {
        List<Vec3> positions = new java.util.ArrayList<>();
        for (int i = 0; i < itemEntities.size(); i++) {
            if (allocation[i] > 0) {
                positions.add(itemEntities.get(i).position());
            }
        }
        return positions;
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) {
            return;
        }
        Map<BlockPos, CraftAnimation> animations = ACTIVE_ANIMATIONS.get(level);
        if (animations == null || animations.isEmpty()) {
            return;
        }
        for (var iterator = animations.entrySet().iterator(); iterator.hasNext();) {
            var entry = iterator.next();
            CraftAnimation animation = entry.getValue();
            if (!level.hasChunkAt(entry.getKey())
                    || !level.getBlockState(entry.getKey()).is(ModBlocks.MYSTERY_ALTAR.get())) {
                animation.cancel(level);
                iterator.remove();
                continue;
            }
            if (animation.tick(level)) {
                iterator.remove();
            }
        }
        if (animations.isEmpty()) {
            ACTIVE_ANIMATIONS.remove(level);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        // Return pending materials before the normal shutdown save.
        ACTIVE_ANIMATIONS.forEach((level, animations) ->
                animations.values().forEach(animation -> animation.refund(level)));
        ACTIVE_ANIMATIONS.clear();
    }

    // The server owns the consumed stacks until release. Moving offerings are
    // client visuals, so another altar or a hopper can never consume them.
    private static final class CraftAnimation {
        private final BlockPos altarPos;
        private final List<ItemStack> materials;
        private final List<AltarRitualPacket.Offering> visuals = new java.util.ArrayList<>();
        private final java.util.Set<UUID> viewers = new java.util.HashSet<>();
        private final ItemStack output;
        private final AltarRecipeTier tier;
        private final UUID playerId;
        private int tick;

        private CraftAnimation(BlockPos pos, List<ItemStack> stacks, List<Vec3> positions,
                               ItemStack output, AltarRecipeTier tier, UUID playerId) {
            this.altarPos = pos;
            this.materials = stacks;
            this.output = output.copy();
            this.tier = tier;
            this.playerId = playerId;
            for (int i = 0; i < Math.min(stacks.size(), AltarRitualPacket.MAX_VISUALS); i++) {
                visuals.add(new AltarRitualPacket.Offering(stacks.get(i).getItem(), positions.get(i).subtract(pos.getCenter())));
            }
        }

        private void notifyViewers(ServerLevel level, int age) {
            var packet = new AltarRitualPacket(level.dimension().location(), altarPos, tier, age, output.getItem(), visuals);
            for (ServerPlayer player : level.players()) {
                if (player.distanceToSqr(altarPos.getCenter()) > 48 * 48) {
                    viewers.remove(player.getUUID());
                    continue;
                }
                if (age < 0 || age == AltarRitualPacket.RELEASE || viewers.add(player.getUUID())) {
                    ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
                }
            }
        }

        private void cue(ServerLevel level, SoundEvent sound, float volume, float pitch) {
            level.playSound(null, altarPos, sound, SoundSource.BLOCKS, volume, pitch);
        }

        private boolean tick(ServerLevel level) {
            int rank = tier.getPriority();
            if (tick < AltarRitualPacket.RELEASE && tick % 10 == 0) notifyViewers(level, tick);
            if (AltarRitualPacket.usesChaosCore(tier)) {
                if (tick == 17) cue(level, ModSounds.ARCHMAGE_RITUAL_WIND.get(), .55F, 1.38F);
                if (tick == 28 || tick == 42 || tick == 56)
                    cue(level, SoundEvents.ENDERMAN_TELEPORT, .38F, 1.55F - tick * .012F);
                if (tick == 70) cue(level, ModSounds.BLACK_PULSE.get(), .68F, 1.18F);
                if (tick == 87) cue(level, ModSounds.DIVINE_HEAVENLY_DAO_ORB_CHARGE.get(), .72F, 1.13F);
                if (tick == 96) cue(level, ModSounds.BLACK_RISE.get(), .68F, 1.22F);
                if (tick == AltarRitualPacket.BURST) {
                    cue(level, ModSounds.BLACK_IMPACT.get(), 1.06F, .87F);
                    cue(level, SoundEvents.GENERIC_EXPLODE, .88F, .69F);
                }
            } else standardCues(level, rank);
            if (tick == AltarRitualPacket.RELEASE) {
                spawnOutput(level);
                notifyViewers(level, tick);
                if (AltarRitualPacket.usesChaosCore(tier)) {
                    cue(level, SoundEvents.BEACON_ACTIVATE, .74F, .925F);
                    cue(level, SoundEvents.AMETHYST_BLOCK_CHIME, 1.35F, 1.32F);
                } else {
                    cue(level, SoundEvents.BEACON_ACTIVATE, .74F, 1.42F - rank * .055F);
                    if (rank >= 4) cue(level, SoundEvents.GENERIC_EXPLODE, .22F + rank * .047F, 1.43F - rank * .055F);
                }
            }
            return tick++ >= AltarRitualPacket.END;
        }

        private void standardCues(ServerLevel level, int rank) {
            if (tick == 22 || tick == 34 || tick == 46) {
                cue(level, SoundEvents.AMETHYST_BLOCK_CHIME, .72F, .8F + (tick - 22) / 48F + rank * .028F);
            }
            if (tick == 42 && rank >= 4) cue(level, ModSounds.ARCHMAGE_RITUAL_WIND.get(), .38F, 1.18F);
            if (tick == 64 && rank >= 6) cue(level, ModSounds.BLACK_PULSE.get(), .48F, .94F);
            if (tick == 84) {
                if (rank < 2) cue(level, SoundEvents.ANVIL_USE, .34F, 1.52F);
                else if (rank < 4) cue(level, SoundEvents.BEACON_POWER_SELECT, .6F, 1.4F);
                else cue(level, ModSounds.DIVINE_HEAVENLY_DAO_ORB_CHARGE.get(), .56F, 1.36F - rank * .06F);
            }
        }

        private void spawnOutput(ServerLevel level) {
            Vec3 center = altarPos.getCenter().add(0, 1.45, 0);
            ItemEntity result = new ItemEntity(level, center.x, center.y, center.z, output.copy());
            result.setPickUpDelay(20);
            level.addFreshEntity(result);
            Player player = level.getPlayerByUUID(playerId);
            if (player != null) {
                player.sendSystemMessage(Component.translatable("message.sourceofmystery.altar.success",
                        value(tier.getDisplayName(), ChatFormatting.YELLOW), output.getCount(),
                        output.getHoverName().copy().withStyle(ChatFormatting.WHITE))
                        .withStyle(ChatFormatting.GREEN));
                SourceOfMystery.LOGGER.debug("Player {} crafted {} using altar at {}",
                        player.getName().getString(), output.getHoverName().getString(), altarPos);
            }
        }

        private void cancel(ServerLevel level) {
            notifyViewers(level, -1);
            refund(level);
        }

        private void refund(ServerLevel level) {
            if (tick > AltarRitualPacket.RELEASE) return;
            for (ItemStack stack : materials) {
                ItemEntity refund = new ItemEntity(level, altarPos.getX() + .5, altarPos.getY() + 1,
                        altarPos.getZ() + .5, stack.copy());
                refund.setPickUpDelay(10);
                level.addFreshEntity(refund);
            }
        }
    }
}
