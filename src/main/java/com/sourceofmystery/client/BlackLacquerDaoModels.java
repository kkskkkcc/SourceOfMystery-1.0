package com.sourceofmystery.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sourceofmystery.SourceOfMystery;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.ModelEvent;
import org.joml.Vector3f;

/** Black lacquer models with separate hanging cords on the handle and scabbard. */
final class BlackLacquerDaoModels {
    private static final ResourceLocation HELD = model("held");
    private static final ResourceLocation SCABBARD = model("scabbard");
    private static final Cord HANDLE_CORD = new Cord("tassel");
    private static final Cord UPPER_CORD = new Cord("scabbard_tassel_upper");
    private static final Cord LOWER_CORD = new Cord("scabbard_tassel_lower");

    private BlackLacquerDaoModels() {}

    private static ResourceLocation model(String part) {
        return new ResourceLocation(SourceOfMystery.MOD_ID, "item/divine_punishment_dao_" + part);
    }

    static void register(ModelEvent.RegisterAdditional event) {
        event.register(HELD);
        event.register(SCABBARD);
        event.register(HANDLE_CORD.model);
        event.register(UPPER_CORD.model);
        event.register(LOWER_CORD.model);
    }

    static void reload(ResourceManager resources) {
        HANDLE_CORD.reload(resources);
        UPPER_CORD.reload(resources);
        LOWER_CORD.reload(resources);
    }

    static void render(ItemStack stack, PoseStack poses, MultiBufferSource buffers, int light,
                       boolean scabbard, Vector3f down) {
        BloodDaoRenderer.renderBaked(scabbard ? SCABBARD : HELD, stack, poses, buffers, light, OverlayTexture.NO_OVERLAY);
        if (scabbard) {
            UPPER_CORD.render(stack, poses, buffers, light, down);
            LOWER_CORD.render(stack, poses, buffers, light, down);
        } else {
            HANDLE_CORD.render(stack, poses, buffers, light, down);
        }
    }

    private static final class Cord {
        private final ResourceLocation model;
        private Vector3f pivot;

        private Cord(String part) {
            model = BlackLacquerDaoModels.model(part);
        }

        private void reload(ResourceManager resources) {
            pivot = BloodDaoRenderer.loadTasselPivot(resources, model);
        }

        private void render(ItemStack stack, PoseStack poses, MultiBufferSource buffers, int light, Vector3f down) {
            BloodDaoRenderer.renderTassel(model, pivot, stack, poses, buffers, light, OverlayTexture.NO_OVERLAY, down);
        }
    }
}
