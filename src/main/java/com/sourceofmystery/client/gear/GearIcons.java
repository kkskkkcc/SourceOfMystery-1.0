package com.sourceofmystery.client.gear;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sourceofmystery.SourceOfMystery;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** One quad per slot. World, hand and player preview transforms stay with the original renderer. */
@Mod.EventBusSubscriber(modid = SourceOfMystery.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class GearIcons {
    private static final String[] ITEMS = {"chaos_core", "mystery_sword", "spirit_source_sword", "dark_source_sword",
            "origin_dragon_sword", "divine_punishment_sword", "dimension_breaker_staff",
            "mystery_chestplate", "spirit_source_chestplate", "dark_source_chestplate",
            "origin_dragon_chestplate", "divine_blessing_chestplate"};

    private static ResourceLocation icon(String name) {
        return new ResourceLocation(SourceOfMystery.MOD_ID, "item/gear_icon/" + name);
    }

    @SubscribeEvent
    public static void register(ModelEvent.RegisterAdditional event) {
        for (String name : ITEMS) event.register(icon(name));
    }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult event) {
        var models = event.getModels();
        for (String name : ITEMS) {
            var id = new ModelResourceLocation(new ResourceLocation(SourceOfMystery.MOD_ID, name), "inventory");
            var icon = models.get(icon(name));
            var original = models.get(id);
            if (original == null || icon == null || icon == models.get(net.minecraft.client.resources.model.ModelBakery.MISSING_MODEL_LOCATION)) continue;
            models.put(id, new BakedModelWrapper<>(original) {
                @Override public boolean usesBlockLight() { return false; }
                @Override public BakedModel applyTransform(ItemDisplayContext context, PoseStack poses, boolean left) {
                    if (context == ItemDisplayContext.GUI) return icon.applyTransform(context, poses, left);
                    return super.applyTransform(context, poses, left);
                }
            });
        }
    }
}
