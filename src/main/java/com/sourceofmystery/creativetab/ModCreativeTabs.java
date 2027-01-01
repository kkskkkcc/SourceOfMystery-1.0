package com.sourceofmystery.creativetab;

import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.item.ModItems;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

public class ModCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, SourceOfMystery.MOD_ID);

    public static final RegistryObject<CreativeModeTab> SOURCE_OF_MYSTERY_TAB = CREATIVE_TABS.register("source_of_mystery",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("creativetab.source_of_mystery"))
                    .icon(() -> new ItemStack(ModItems.MYSTERY_INGOT.get()))
                    .displayItems((parameters, output) -> {
                        // 基础物品
                        output.accept(ModItems.GUIDE_BOOK.get());
                        output.accept(ModItems.MYSTERY_INGOT.get());
                        output.accept(ModItems.HEAVENLY_DAO_FRAGMENT.get());
                        output.accept(ModItems.DRAGON_SOUL.get());
                        output.accept(ModItems.CHAOS_CORE.get());
                        output.accept(ModItems.WOOD_SOURCE.get());
                        output.accept(ModItems.GOLD_SOURCE.get());
                        output.accept(ModItems.WATER_SOURCE.get());
                        output.accept(ModItems.FIRE_SOURCE.get());
                        output.accept(ModItems.EARTH_SOURCE.get());

                        // 方块物品
                        output.accept(ModItems.MYSTERY_SOURCE_ORE.get());
                        output.accept(ModItems.MYSTERY_ALTAR.get());
                        output.accept(ModItems.GUARDIAN_ALTAR.get());
                        output.accept(ModItems.DARK_DIMENSIONAL_OFFERING.get());
                        output.accept(ModItems.MYSTERY_ENCHANTER.get());
                        output.accept(ModItems.ALCHEMIST_TABLE.get());

                        // 武器
                        output.accept(ModItems.MYSTERY_SWORD.get());
                        output.accept(ModItems.SPIRIT_SOURCE_SWORD.get());
                        output.accept(ModItems.DARK_SOURCE_SWORD.get());
                        output.accept(ModItems.ORIGIN_DRAGON_SWORD.get());
                        output.accept(ModItems.DIVINE_PUNISHMENT_SWORD.get());
                        output.accept(ModItems.DIMENSION_BREAKER_STAFF.get());

                        // 装备
                        output.accept(ModItems.MYSTERY_CHESTPLATE.get());
                        output.accept(ModItems.SPIRIT_SOURCE_CHESTPLATE.get());
                        output.accept(ModItems.DARK_SOURCE_CHESTPLATE.get());
                        output.accept(ModItems.ORIGIN_DRAGON_CHESTPLATE.get());
                        output.accept(ModItems.DIVINE_BLESSING_CHESTPLATE.get());

                        ModItems.SPAWN_EGGS.forEach(egg -> output.accept(egg.get()));
                    })
                    .build());

    public static void addSpawnEggs(BuildCreativeModeTabContentsEvent event) {
        if (CreativeModeTabs.SPAWN_EGGS.equals(event.getTabKey())) {
            ModItems.SPAWN_EGGS.forEach(egg -> event.accept(egg.get()));
        }
    }
}
