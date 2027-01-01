package com.sourceofmystery.item;

import net.minecraft.world.item.Item;

public final class GearProtection {
    private GearProtection() {}

    public static boolean protectedDrop(Item item) {
        return item instanceof DarkSourceSwordItem || item instanceof OriginDragonSwordItem
                || item instanceof DivinePunishmentSwordItem
                || item instanceof MysteryChestplateItem armor && (armor.getMaterial() == MysteryArmorMaterial.DARK_SOURCE
                || armor.getMaterial() == MysteryArmorMaterial.ORIGIN_DRAGON
                || armor.getMaterial() == MysteryArmorMaterial.DIVINE_BLESSING);
    }
}
