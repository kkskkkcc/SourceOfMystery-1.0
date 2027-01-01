package com.sourceofmystery.item;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.function.Consumer;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;

/**
 * 神秘系列剑的基类：无限耐久，子类通过 {@link #onHit} 实现命中特效。
 */
public class MysterySwordItem extends SwordItem implements GeoItem {
    @Override
    public boolean canBeHurtBy(net.minecraft.world.damagesource.DamageSource source) {
        return !GearProtection.protectedDrop(this) && super.canBeHurtBy(source);
    }


    public static final int EXTRA_REACH = 7;
    private static final AttributeModifier REACH = new AttributeModifier(
            java.util.UUID.fromString("bbd3fd16-ce5b-4f9a-b151-ea8189536072"), "Mystery sword reach", EXTRA_REACH,
            AttributeModifier.Operation.ADDITION);
    private Multimap<Attribute, AttributeModifier> mainHand;

    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        if (slot != EquipmentSlot.MAINHAND) return super.getDefaultAttributeModifiers(slot);
        if (mainHand == null) {
            mainHand = ImmutableMultimap.<Attribute, AttributeModifier>builder()
                    .putAll(super.getDefaultAttributeModifiers(slot))
                    .put(ForgeMod.ENTITY_REACH.get(), REACH).build();
        }
        return mainHand;
    }

    private static final String BOOST = "sourceofmystery_energy_boost";

    public static boolean boostEnabled(ItemStack stack) {
        return EnergyCombat.energyPerDamage(stack.getItem()) > 0 && stack.hasTag() && stack.getTag().getBoolean(BOOST);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (EnergyCombat.energyPerDamage(this) == 0) return super.use(level, player, hand);
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            boolean enable = !boostEnabled(stack);
            if (enable) stack.getOrCreateTag().putBoolean(BOOST, true);
            else stack.removeTagKey(BOOST);
            if (player instanceof net.minecraft.server.level.ServerPlayer owner)
                owner.playNotifySound((enable ? com.sourceofmystery.sound.ModSounds.BOOST_ON
                        : com.sourceofmystery.sound.ModSounds.BOOST_OFF).get(), net.minecraft.sounds.SoundSource.PLAYERS,.66f,1);
            player.displayClientMessage(Component.translatable(enable
                    ? "message.sourceofmystery.boost_on" : "message.sourceofmystery.boost_off"), true);
        }
        // Keep vanilla from repeating the toggle every four ticks while the button stays down.
        player.startUsingItem(hand);
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return EnergyCombat.energyPerDamage(this) > 0 ? 72000 : super.getUseDuration(stack);
    }

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);

    public MysterySwordItem(Tier tier, int attackDamageBonus, float attackSpeedBonus, Rarity rarity) {
        super(tier, attackDamageBonus, attackSpeedBonus, new Item.Properties().rarity(rarity));
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(com.sourceofmystery.client.gear.GearClient.sword(this));
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.level.Level level,
            java.util.List<net.minecraft.network.chat.Component> lines, net.minecraft.world.item.TooltipFlag flag) {
        GearTooltips.sword(this, stack, lines);
        super.appendHoverText(stack, level, lines, flag);
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        boolean result = super.hurtEnemy(stack, target, attacker);
        if (result && !target.level().isClientSide) {
            onHit(stack, target, attacker);
        }
        return result;
    }

    /**
     * 命中目标后的额外效果（仅服务端）
     */
    protected void onHit(ItemStack stack, LivingEntity target, LivingEntity attacker) {
    }

    /**
     * 无限耐久：物品本身保留正常的耐久值（因此可以附魔），但永远不会损耗
     */
    @Override
    public boolean isDamageable(ItemStack stack) {
        return false;
    }

    /**
     * 累计着火时间（再次命中时叠加，而非重置）
     */
    protected static void addFireTicks(LivingEntity target, int ticks) {
        target.setRemainingFireTicks(target.getRemainingFireTicks() + ticks);
    }

    /**
     * 累计药水效果持续时间，等级取已有效果与新效果中较高者
     */
    protected static void stackEffect(LivingEntity target, MobEffect effect, int additionalDuration, int amplifier) {
        MobEffectInstance existing = target.getEffect(effect);
        int duration = additionalDuration;
        if (existing != null) {
            duration += existing.getDuration();
            amplifier = Math.max(amplifier, existing.getAmplifier());
        }
        target.removeEffect(effect);
        target.addEffect(new MobEffectInstance(effect, duration, amplifier, false, true, true));
    }
}
