package com.sourceofmystery.item;

import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.sound.ModSounds;
import com.sourceofmystery.config.MysteryConfig;
import com.sourceofmystery.energy.MysteryEnergy;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.living.MobEffectEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * 神秘系列胸甲的全部套装效果（原先分散在 5 个 handler 里）。
 * <ul>
 *     <li>秘源甲：无特效</li>
 *     <li>灵源秘甲：水下呼吸，免疫火焰</li>
 *     <li>暗源之甲：生命上限 +50、水下呼吸、跳跃、夜视、急迫、力量 III，免疫火焰/凋零</li>
 *     <li>始源龙甲：同上 + 生命上限 +100、飞行、清除负面效果，额外免疫龙息，远程伤害减半</li>
 *     <li>神威天佑：同始源龙甲，生命上限 +200，致命伤或死亡优先扣能保命，随后无敌 60 刻</li>
 * </ul>
 * 暗源之甲、始源龙甲、神威天佑的卫星自动攻击见 {@link SatelliteAttackHandler}。
 */
@Mod.EventBusSubscriber(modid = SourceOfMystery.MOD_ID)
public class ChestplateEffectHandler {

    // Server thread only. Server ticks keep counting through dimension changes and time magic.
    private static final int PROTECTION_TICKS = 60;
    private static final Map<Player, Integer> PROTECTED_SINCE = new WeakHashMap<>();

    private static final int EFFECT_INTERVAL = 20; // 每秒刷新一次效果
    private static final int EFFECT_DURATION = 40;
    // 夜视剩余不足 10 秒时屏幕会闪烁，所以持续时间要给足
    private static final int NIGHT_VISION_DURATION = 300;
    private static final String ARMOR_FLIGHT_KEY = "sourceofmystery_armor_flight";

    // 旧版本用 tick 手动添加的永久生命加成，登录时清理掉（现在由物品自带的属性修饰符提供）
    private static final UUID[] LEGACY_HEALTH_MODIFIER_IDS = {
            UUID.fromString("5a3f1e2d-4b6c-7d8e-9f0a-1b2c3d4e5f6a"),
            UUID.fromString("6b4f2e3f-5c7d-8e9f-0b1c-2d3e4f5a6b7c")
    };

    /**
     * 当前胸甲的材料；没穿或不是护甲时返回 null
     */
    @Nullable
    public static ArmorMaterial getChestplateMaterial(Player player) {
        return player.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof ArmorItem armor ? armor.getMaterial() : null;
    }

    public static boolean isFireImmune(Player player) {
        ArmorMaterial material = getChestplateMaterial(player);
        return material == MysteryArmorMaterial.SPIRIT_SOURCE || material == MysteryArmorMaterial.DARK_SOURCE
                || material == MysteryArmorMaterial.ORIGIN_DRAGON || material == MysteryArmorMaterial.DIVINE_BLESSING;
    }

    private static boolean isEffectImmune(ArmorMaterial material, MobEffect effect) {
        return material == MysteryArmorMaterial.DARK_SOURCE && effect == MobEffects.WITHER
                || (material == MysteryArmorMaterial.ORIGIN_DRAGON || material == MysteryArmorMaterial.DIVINE_BLESSING)
                && effect.getCategory() == MobEffectCategory.HARMFUL;
    }

    private static boolean isDamageImmune(ArmorMaterial material, DamageSource source) {
        if (material == MysteryArmorMaterial.SPIRIT_SOURCE) return source.is(DamageTypeTags.IS_FIRE);
        if (material == MysteryArmorMaterial.DARK_SOURCE) return source.is(DamageTypeTags.IS_FIRE) || isWitherDamage(source);
        return (material == MysteryArmorMaterial.ORIGIN_DRAGON || material == MysteryArmorMaterial.DIVINE_BLESSING)
                && (source.is(DamageTypeTags.IS_FIRE) || isWitherDamage(source) || source.is(DamageTypes.DRAGON_BREATH)
                || material == MysteryArmorMaterial.DIVINE_BLESSING && isRangedAttack(source));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onEffectApplicable(MobEffectEvent.Applicable event) {
        if (event.getEntity() instanceof Player player
                && isEffectImmune(getChestplateMaterial(player), event.getEffectInstance().getEffect())) {
            event.setResult(Event.Result.DENY);
        }
    }

    private static void clearImmuneStates(Player player, ArmorMaterial material) {
        if (isFireImmune(player)) player.clearFire();
        if (material != MysteryArmorMaterial.DARK_SOURCE && material != MysteryArmorMaterial.ORIGIN_DRAGON
                && material != MysteryArmorMaterial.DIVINE_BLESSING) return;
        // Also handles equipping while already affected, before effects can tick.
        List<MobEffect> immune = player.getActiveEffects().stream().map(MobEffectInstance::getEffect)
                .filter(effect -> isEffectImmune(material, effect)).toList();
        immune.forEach(player::removeEffect);
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        Player player = event.player;
        ArmorMaterial material = getChestplateMaterial(player);
        // START prevents a pre-existing effect ticking; END catches contact during movement.
        // Run on both sides so delayed status/fire packets cannot produce a visual flash.
        clearImmuneStates(player, material);
        if (event.phase != TickEvent.Phase.END || player.level().isClientSide) return;

        // 脱下带生命加成的胸甲后，把当前生命 clamp 到新上限，避免血条残留
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
        updateFlight(player, material == MysteryArmorMaterial.ORIGIN_DRAGON || material == MysteryArmorMaterial.DIVINE_BLESSING);

        if (player.tickCount % EFFECT_INTERVAL != 0) {
            return;
        }

        if (material == MysteryArmorMaterial.SPIRIT_SOURCE) {
            addHiddenEffect(player, MobEffects.WATER_BREATHING, EFFECT_DURATION, 0);
        } else if (material == MysteryArmorMaterial.DARK_SOURCE) {
            applyPowerEffects(player);
        } else if (material == MysteryArmorMaterial.ORIGIN_DRAGON || material == MysteryArmorMaterial.DIVINE_BLESSING) {
            applyPowerEffects(player);
        }
    }

    public static boolean isDivineProtected(Player player) {
        if (!(player.level() instanceof ServerLevel level)) return false;
        Integer start = PROTECTED_SINCE.get(player);
        if (start == null) return false;
        int elapsed = level.getServer().getTickCount() - start;
        if (elapsed >= 0 && elapsed < PROTECTION_TICKS) return true;
        PROTECTED_SINCE.remove(player);
        return false;
    }

    // Share the charge across final damage and direct death. Re-entry never renews the timer.
    private static boolean preventDeath(Player player) {
        if (!(player.level() instanceof ServerLevel level)) return false;
        boolean active = isDivineProtected(player);
        if (!active) {
            if (getChestplateMaterial(player) != MysteryArmorMaterial.DIVINE_BLESSING
                    || !MysteryEnergy.consumeEnergy(player, MysteryConfig.DIVINE_BLESSING_BLOCK_COST.get())) return false;
            PROTECTED_SINCE.put(player, level.getServer().getTickCount());
        }
        if (!(player.getHealth() > 0)) player.setHealth(1.0f);
        player.deathTime = 0;
        if (!active) {
            level.playSound(null, player.getX(), player.getY() + 1, player.getZ(), ModSounds.SHIELD_PROTECT.get(),
                    net.minecraft.sounds.SoundSource.PLAYERS, .92f, 1);
            spawnDivineProtectionEffect(level, player);
        }
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDivineDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player && preventDeath(player)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onProtectedDamage(LivingDamageEvent event) {
        if (event.getEntity() instanceof Player player && isDivineProtected(player)) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof Player player) || player.level().isClientSide) {
            return;
        }
        ArmorMaterial material = getChestplateMaterial(player);
        DamageSource source = event.getSource();

        if (isDivineProtected(player) || isDamageImmune(material, source)) {
            event.setCanceled(true);
            return;
        }

        if (isRangedAttack(source)) {
            if (material == MysteryArmorMaterial.DARK_SOURCE) event.setAmount(event.getAmount() * .75f);
            else if (material == MysteryArmorMaterial.ORIGIN_DRAGON) event.setAmount(event.getAmount() * .5f);
        }
    }

    /** Called after armor, resistance and absorption have reduced this hit. */
    public static float absorbDamage(Player player, float damage) {
        if (isDivineProtected(player)) return 0;
        ArmorMaterial material = getChestplateMaterial(player);
        int cost = EnergyCombat.shieldCost(material);
        if (cost == 0 || damage <= 0) return damage;
        // Check the actual loss of health before the per-point shield spends any energy.
        if (damage >= player.getHealth() && preventDeath(player)) return 0;
        long points = EnergyCombat.spend(player, cost, damage);
        if (points > 0) {
            boolean depleted = MysteryEnergy.getEnergy(player) < cost;
            if (depleted || player.tickCount >= player.getPersistentData().getInt("sourceofmystery:shieldNextSound")
                    || player.getPersistentData().getInt("sourceofmystery:shieldNextSound") > player.tickCount + 5) {
                player.getPersistentData().putInt("sourceofmystery:shieldNextSound",player.tickCount+5);
                player.level().playSound(null,player.getX(),player.getY()+1,player.getZ(),
                        (depleted ? ModSounds.SHIELD_BREAK : ModSounds.SHIELD_HIT).get(),
                        net.minecraft.sounds.SoundSource.PLAYERS,depleted?.76f:.53f,
                        material==MysteryArmorMaterial.DARK_SOURCE?.81f:material==MysteryArmorMaterial.ORIGIN_DRAGON?.96f:1.1f);
            }
        }
        return Math.max(0, damage - points);
    }

    /** Custom ranged damage can opt in through the sourceofmystery:ranged_attack damage-type tag. */
    public static boolean isRangedAttack(DamageSource source) {
        return source.is(DamageTypeTags.IS_PROJECTILE)
                || source.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE,
                    new net.minecraft.resources.ResourceLocation("sourceofmystery", "ranged_attack")))
                || source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onImmuneAttack(LivingAttackEvent event) {
        if (event.getEntity() instanceof Player player
                && (isDivineProtected(player) || isDamageImmune(getChestplateMaterial(player), event.getSource())))
            event.setCanceled(true); // Reject before hurt animation, sound, invulnerability frames and knockback.
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onKnockback(LivingKnockBackEvent event) {
        if (isKnockbackImmune(event.getEntity()))
            event.setCanceled(true);
    }

    public static boolean isKnockbackImmune(net.minecraft.world.entity.Entity entity) {
        return entity instanceof Player player && getChestplateMaterial(player) == MysteryArmorMaterial.DIVINE_BLESSING;
    }

    public static double explosionKnockbackScale(net.minecraft.world.entity.Entity entity) {
        if (!(entity instanceof Player player)) return 1;
        ArmorMaterial material = getChestplateMaterial(player);
        return material == MysteryArmorMaterial.DIVINE_BLESSING ? 0
                : material == MysteryArmorMaterial.ORIGIN_DRAGON ? .5
                : material == MysteryArmorMaterial.DARK_SOURCE ? .75 : 1;
    }

    private static boolean isWitherDamage(DamageSource source) {
        return source.is(DamageTypes.WITHER) || source.is(DamageTypes.WITHER_SKULL);
    }

    /**
     * 暗源之甲及以上共有的增益效果
     */
    private static void applyPowerEffects(Player player) {
        addHiddenEffect(player, MobEffects.WATER_BREATHING, EFFECT_DURATION, 0);
        addHiddenEffect(player, MobEffects.JUMP, EFFECT_DURATION, 0);
        addHiddenEffect(player, MobEffects.NIGHT_VISION, NIGHT_VISION_DURATION, 0);
        addHiddenEffect(player, MobEffects.DIG_SPEED, EFFECT_DURATION, 0);
        addHiddenEffect(player, MobEffects.DAMAGE_BOOST, EFFECT_DURATION, 2); // 力量 III
    }

    private static void addHiddenEffect(Player player, MobEffect effect, int duration, int amplifier) {
        player.addEffect(new MobEffectInstance(effect, duration, amplifier, false, false));
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        AttributeInstance maxHealth = event.getEntity().getAttribute(Attributes.MAX_HEALTH);
        if (maxHealth == null) {
            return;
        }
        for (UUID id : LEGACY_HEALTH_MODIFIER_IDS) {
            if (maxHealth.getModifier(id) != null) {
                maxHealth.removeModifier(id);
            }
        }
    }

    /**
     * 胸甲赋予的飞行能力。
     * 是否由本模组授予记录在玩家 NBT 中（而不是内存里的静态集合）：
     * 死亡重生、切换游戏模式后能重新授予；在两件可飞行的胸甲之间直接切换也不会丢失飞行。
     */
    private static void updateFlight(Player player, boolean shouldFly) {
        CompoundTag data = MysteryEnergy.getPlayerData(player);
        if (shouldFly) {
            if (!player.getAbilities().mayfly) {
                player.getAbilities().mayfly = true;
                player.onUpdateAbilities();
                data.putBoolean(ARMOR_FLIGHT_KEY, true);
            }
        } else if (data.getBoolean(ARMOR_FLIGHT_KEY)) {
            data.remove(ARMOR_FLIGHT_KEY);
            if (!player.isCreative() && !player.isSpectator()) {
                player.getAbilities().mayfly = false;
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
            }
        }
    }

    private static void spawnDivineProtectionEffect(ServerLevel level, Player player) {
        spawnParticleCloud(level, ParticleTypes.ENCHANT, player, 30, 3.0, 0.05);
        spawnParticleCloud(level, ParticleTypes.WITCH, player, 20, 2.0, 0.02);
        spawnParticleCloud(level, ParticleTypes.FIREWORK, player, 15, 2.0, 0.02);
    }

    private static void spawnParticleCloud(ServerLevel level, ParticleOptions particle, Player player,
                                           int count, double size, double speed) {
        for (int i = 0; i < count; i++) {
            level.sendParticles(particle,
                    player.getX() + (level.random.nextDouble() - 0.5) * size,
                    player.getY() + level.random.nextDouble() * size,
                    player.getZ() + (level.random.nextDouble() - 0.5) * size,
                    1, 0, 0, 0, speed);
        }
    }
}
