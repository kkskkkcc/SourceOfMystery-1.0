package com.sourceofmystery.item;

import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.energy.MysteryEnergy;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Settle energy against final health damage, in the same hit as the original attack. */
@Mod.EventBusSubscriber(modid = SourceOfMystery.MOD_ID)
public final class EnergyCombat {
    private EnergyCombat() {}

    public static int shieldCost(ArmorMaterial armor) {
        if (armor == MysteryArmorMaterial.DARK_SOURCE) return 100;
        if (armor == MysteryArmorMaterial.ORIGIN_DRAGON || armor == MysteryArmorMaterial.DIVINE_BLESSING) return 10;
        return 0;
    }

    public static int energyPerDamage(Item item) {
        if (item instanceof DarkSourceSwordItem) return 100;
        if (item instanceof OriginDragonSwordItem) return 10;
        if (item instanceof DivinePunishmentSwordItem) return 1;
        return 0;
    }

    // A fractional last point still needs one whole charge. Divide first to avoid long overflow.
    static long spend(Player player, int cost, double needed) {
        if (cost <= 0 || !(needed > 0)) return 0;
        long points = Math.min(MysteryEnergy.getEnergy(player) / cost, (long) Math.ceil(needed));
        return points > 0 && MysteryEnergy.consumeEnergy(player, points * cost) ? points : 0;
    }

    // Satellites also deal playerAttack damage. Only the primary Player.attack call qualifies.
    private static final ThreadLocal<DamageSource> PRIMARY = new ThreadLocal<>();

    public static boolean primaryHit(Entity target, DamageSource source, float amount) {
        if (target.level().isClientSide || !(source.getEntity() instanceof Player player)
                || !MysterySwordItem.boostEnabled(player.getMainHandItem())) return target.hurt(source, amount);
        DamageSource previous = PRIMARY.get();
        PRIMARY.set(source);
        try {
            return target.hurt(source, amount);
        } finally {
            if (previous == null) PRIMARY.remove();
            else PRIMARY.set(previous);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void settle(LivingDamageEvent event) {
        var target = event.getEntity();
        float damage = event.getAmount();
        if (target.level().isClientSide || !(damage > 0) || !target.isAlive()) return;
        if (event.getSource() == PRIMARY.get() && event.getSource().getEntity() instanceof Player player) {
            int rate = energyPerDamage(player.getMainHandItem().getItem());
            if (rate > 0 && damage < target.getHealth()) {
                long extra = MysteryEnergy.getEnergy(player) / rate;
                if (extra > 0) damage = Math.min(target.getHealth(), damage + extra);
            }
        }
        if (target instanceof Player player) damage = ChestplateEffectHandler.absorbDamage(player, damage);
        event.setAmount(damage);
    }
}
