package com.sourceofmystery.client.gear;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.cache.object.BakedGeoModel;

/** Convert the upright Geo sword into the exact diagonal basis used by vanilla handheld swords. */
public final class SwordItemRenderer<T extends Item & GeoItem> extends GearItemRenderer<T> {
    public static final float HELD_MODEL_SCALE = .70f;

    public SwordItemRenderer(ResourceLocation model, ResourceLocation texture, ResourceLocation animation) {
        super(model, texture, animation);
    }

    @Override
    public void preRender(PoseStack poses, T item, BakedGeoModel model, MultiBufferSource buffers,
                          VertexConsumer vertices, boolean reRender, float partialTick, int light, int overlay,
                          float red, float green, float blue, float alpha) {
        super.preRender(poses,item,model,buffers,vertices,reRender,partialTick,light,overlay,red,green,blue,alpha);
        if (reRender || !held(renderPerspective)) return;
        // A vanilla diamond sword's grip is at sprite (3.5, 3.5), relative to its (8, 8) center.
        // GeckoLib adds 0.01 to centered item Y; cancel it before aligning the grip.
        poses.translate(-4.5 / 16, -4.5 / 16 - .01, 0);
        poses.mulPose(Axis.ZP.rotationDegrees(-45));
        poses.scale(HELD_MODEL_SCALE,HELD_MODEL_SCALE,HELD_MODEL_SCALE);
        // Existing gear models have their grip centered at geo Y=-4; enlarge around that point.
        poses.translate(0,4.0 / 16,0);
    }

    private static boolean held(ItemDisplayContext context) {
        return context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND || context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
    }
}
