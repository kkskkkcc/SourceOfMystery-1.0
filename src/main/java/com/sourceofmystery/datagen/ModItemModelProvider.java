package com.sourceofmystery.datagen;

import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.item.ModItems;
import net.minecraft.data.PackOutput;
import net.minecraft.world.item.Item;
import net.minecraftforge.client.model.generators.ItemModelProvider;
import net.minecraftforge.common.data.ExistingFileHelper;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;

public class ModItemModelProvider extends ItemModelProvider {

    public ModItemModelProvider(PackOutput output, ExistingFileHelper existingFiles) {
        super(output, SourceOfMystery.MOD_ID, existingFiles);
    }

    @Override
    protected void registerModels() {
        // 平面物品
        List.of(ModItems.HEAVENLY_DAO_FRAGMENT, ModItems.DRAGON_SOUL,
                        ModItems.WOOD_SOURCE, ModItems.GOLD_SOURCE, ModItems.WATER_SOURCE,
                        ModItems.FIRE_SOURCE, ModItems.EARTH_SOURCE)
                .forEach(item -> basicItem(item.get()));

        // Gear that uses GeckoLib inherits the shared display parents. Dao use separate Forge OBJ models.
        List.of(ModItems.MYSTERY_CHESTPLATE, ModItems.SPIRIT_SOURCE_CHESTPLATE, ModItems.DARK_SOURCE_CHESTPLATE,
                        ModItems.ORIGIN_DRAGON_CHESTPLATE, ModItems.DIVINE_BLESSING_CHESTPLATE)
                .forEach(item -> gear(item, "gear_chestplate_display"));

        // The ore item is generated with its block. The ingot has a separate beveled cast.
        withExistingParent("mystery_ingot", modLoc("item/forged_mystery_ingot"));
        withExistingParent("mystery_altar", modLoc("block/mystery_altar"));
    }

    private void gear(RegistryObject<Item> item, String displayParent) {
        String name = ForgeRegistries.ITEMS.getKey(item.get()).getPath();
        // The flat icon remains the break-particle texture.
        withExistingParent(name, modLoc("item/" + displayParent)).texture("particle", modLoc("item/" + name));
    }
}
