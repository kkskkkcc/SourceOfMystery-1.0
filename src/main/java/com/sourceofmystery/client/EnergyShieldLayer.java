package com.sourceofmystery.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.item.ChestplateEffectHandler;
import com.sourceofmystery.item.EnergyCombat;
import com.sourceofmystery.item.MysteryArmorMaterial;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;

public final class EnergyShieldLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation GLINT = new ResourceLocation(SourceOfMystery.MOD_ID, "dynamic/shield_glint");
    private static final String ACTIVE = "sourceofmystery:shield_active";
    private final PlayerModel<AbstractClientPlayer> shell;

    public EnergyShieldLayer(PlayerRenderer renderer, boolean slim) {
        super(renderer);
        var mesh = PlayerModel.createMesh(new CubeDeformation(.56f), slim);
        shell = new PlayerModel<>(LayerDefinition.create(mesh, 64, 64).bakeRoot(), slim);
    }

    // Use the active resource pack's glint pattern, removing the baked purple before tinting.
    static void reload(ResourceManager resources) {
        try (var in = resources.open(ItemRenderer.ENCHANTED_GLINT_ENTITY);
             NativeImage source = NativeImage.read(in)) {
            var mask = new NativeImage(source.getWidth(), source.getHeight(), false);
            for (int y = 0; y < source.getHeight(); y++) {
                for (int x = 0; x < source.getWidth(); x++) {
                    // Two repeats give the small skin UV islands moving bands instead of a solid tint.
                    int pixel = source.getPixelRGBA(x * 2 % source.getWidth(), y * 2 % source.getHeight());
                    int value = Math.max(pixel & 255, Math.max(pixel >> 8 & 255, pixel >> 16 & 255));
                    mask.setPixelRGBA(x, y, (pixel & 0xff000000) | (8 + value * 3 / 5) * 0x010101);
                }
            }
            Minecraft.getInstance().getTextureManager().register(GLINT, new DynamicTexture(mask));
        } catch (IOException e) {
            SourceOfMystery.LOGGER.warn("Cannot load the entity glint for energy shields", e);
        }
    }

    public static void update(int entityId, boolean active) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(entityId) instanceof AbstractClientPlayer player)
            player.getPersistentData().putBoolean(ACTIVE, active);
    }

    static boolean visible(AbstractClientPlayer player) {
        return visible(player, EnergyCombat.shieldCost(ChestplateEffectHandler.getChestplateMaterial(player)));
    }

    private static boolean visible(AbstractClientPlayer player, int cost) {
        return cost > 0 && player.isAlive() && !player.isInvisible() && !player.isSpectator()
                && (player == Minecraft.getInstance().player ? ClientEnergyCache.energy >= cost
                : player.getPersistentData().getBoolean(ACTIVE));
    }

    @Override
    public void render(PoseStack poses, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                       float swing, float amount, float partial, float age, float yaw, float pitch) {
        var armor = ChestplateEffectHandler.getChestplateMaterial(player);
        if (!visible(player, EnergyCombat.shieldCost(armor))) return;
        int color = armor == MysteryArmorMaterial.DARK_SOURCE ? 0xa339ff
                : armor == MysteryArmorMaterial.ORIGIN_DRAGON ? 0xff7112 : 0xeef6ff;
        float t = (player.tickCount + partial) * .005f;
        var vertices = buffers.getBuffer(RenderType.energySwirl(GLINT, t % 1, (-t * .62f) % 1));
        var base = getParentModel();
        part(base.head, shell.head, poses, vertices, color);
        part(base.body, shell.body, poses, vertices, color);
        part(base.rightArm, shell.rightArm, poses, vertices, color);
        part(base.leftArm, shell.leftArm, poses, vertices, color);
        part(base.rightLeg, shell.rightLeg, poses, vertices, color);
        part(base.leftLeg, shell.leftLeg, poses, vertices, color);
    }

    private static void part(ModelPart base, ModelPart shell, PoseStack poses, VertexConsumer vertices, int color) {
        if (!base.visible) return;
        shell.copyFrom(base);
        shell.render(poses, vertices, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                (color >> 16) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, .8f);
    }
}
