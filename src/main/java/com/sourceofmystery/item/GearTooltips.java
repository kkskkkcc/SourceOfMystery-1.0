package com.sourceofmystery.item;

import com.sourceofmystery.config.MysteryConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;

import java.util.List;

import static net.minecraft.ChatFormatting.*;

final class GearTooltips {
    private GearTooltips() {}

    private static void line(List<Component> lines, ChatFormatting color, String key, Object... args) {
        lines.add(Component.translatable("tooltip.sourceofmystery." + key, args).withStyle(color));
    }

    static void sword(MysterySwordItem sword, ItemStack stack, List<Component> lines) {
        var tier = sword.getTier();
        line(lines, GRAY, "gear.unbreakable");
        if (GearProtection.protectedDrop(sword)) line(lines, GRAY, "gear.drop");
        line(lines, AQUA, "gear.reach", MysterySwordItem.EXTRA_REACH);
        if (tier == MysteryTier.MYSTERY) return;
        line(lines, GOLD, tier == MysteryTier.SPIRIT_SOURCE ? "gear.burn" : "gear.wither");
        if (tier == MysteryTier.ORIGIN_DRAGON || tier == MysteryTier.DIVINE_PUNISHMENT)
            line(lines, LIGHT_PURPLE, tier == MysteryTier.ORIGIN_DRAGON ? "gear.dragon_hit" : "gear.divine_hit");
        int rate = EnergyCombat.energyPerDamage(sword);
        if (rate > 0) {
            boolean enabled = MysterySwordItem.boostEnabled(stack);
            line(lines, enabled ? GREEN : GRAY, enabled ? "gear.on" : "gear.off");
            line(lines, AQUA, "gear.bonus", rate);
            line(lines, GRAY, "gear.limit");
        }
        if (tier == MysteryTier.DIVINE_PUNISHMENT)
            line(lines, GOLD, "gear.strike", MysteryConfig.DIVINE_PUNISHMENT_STRIKE_COST.get(),
                    MysteryConfig.DIVINE_PUNISHMENT_STRIKE_DAMAGE.get());
    }

    static void armor(ArmorMaterial armor, List<Component> lines) {
        if (armor == MysteryArmorMaterial.MYSTERY) {
            line(lines, GRAY, "gear.basic");
            return;
        }
        if (armor == MysteryArmorMaterial.SPIRIT_SOURCE) {
            line(lines, AQUA, "gear.spirit");
            return;
        }
        boolean dark = armor == MysteryArmorMaterial.DARK_SOURCE;
        boolean divine = armor == MysteryArmorMaterial.DIVINE_BLESSING;
        int cost = EnergyCombat.shieldCost(armor);
        if (cost == 0) return;
        if (divine && MysteryConfig.DIVINE_BLESSING_BLOCK_COST.get() > 0)
            line(lines, GOLD, "gear.lethal", MysteryConfig.DIVINE_BLESSING_BLOCK_COST.get());
        if (divine) line(lines, GOLD, "gear.lock");
        line(lines, GRAY, "gear.drop");
        line(lines, dark ? LIGHT_PURPLE : divine ? WHITE : GOLD, "gear.shield", cost);
        line(lines, GRAY, "gear.buffs");
        line(lines, AQUA, dark ? "gear.dark" : "gear.flight");
        if (divine) line(lines, GOLD, "divine_ranged_defence");
        else {
            String value = dark ? "25%" : "50%";
            line(lines, AQUA, "ranged_defence", value, value);
        }
        var satellites = dark ? MysteryConfig.DARK_SOURCE_SATELLITE
                : divine ? MysteryConfig.DIVINE_BLESSING_SATELLITE : MysteryConfig.ORIGIN_DRAGON_SATELLITE;
        line(lines, GRAY, "gear.orbit", ArmorParticlePattern.attackRing(armor).size(), satellites.energyCost().get());
    }
}
