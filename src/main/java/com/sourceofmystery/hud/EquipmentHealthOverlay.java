package com.sourceofmystery.hud;

import com.sourceofmystery.SourceOfMystery;
import com.sourceofmystery.item.ChestplateEffectHandler;
import com.sourceofmystery.item.MysteryArmorMaterial;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Keep the base hearts; compress equipment health into a separate, readable gem row. */
@Mod.EventBusSubscriber(modid = SourceOfMystery.MOD_ID, value = Dist.CLIENT)
public final class EquipmentHealthOverlay {
    private static final ResourceLocation ICONS = new ResourceLocation("minecraft", "textures/gui/icons.png");
    private static final int BASE_HEALTH = 20, COLUMNS = 10, ROW_HEIGHT = 10;

    public static int healthPerGem(Player player) {
        ArmorMaterial material = ChestplateEffectHandler.getChestplateMaterial(player);
        return material == MysteryArmorMaterial.ORIGIN_DRAGON ? 10
                : material == MysteryArmorMaterial.DIVINE_BLESSING ? 20 : 0;
    }

    @SubscribeEvent
    public static void health(RenderGuiOverlayEvent.Pre event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.PLAYER_HEALTH.id())) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !(mc.gui instanceof ForgeGui gui)
                || !gui.shouldDrawSurvivalElements() || !(mc.getCameraEntity() instanceof Player player)) return;
        int unit = healthPerGem(player);
        if (unit == 0) return;
        event.setCanceled(true);
        gui.setupOverlayRenderState(true, false);
        GuiGraphics graphics = event.getGuiGraphics();
        // Batch the pixel masks into one GUI buffer instead of flushing once per pixel.
        graphics.drawManaged(() -> render(gui, graphics, player, unit, event.getPartialTick(),
                event.getWindow().getGuiScaledWidth(), event.getWindow().getGuiScaledHeight()));
    }

    private static void render(ForgeGui gui, GuiGraphics graphics, Player player, int unit, float partialTick, int width, int height) {
        int left = width / 2 - 91, top = height - gui.leftHeight;
        int hearts = Mth.ceil(Math.min(BASE_HEALTH, player.getHealth()));
        int textureY = player.level().getLevelData().isHardcore() ? 45 : 0;
        boolean hurt = player.hurtTime > 0 && (player.tickCount / 3) % 2 == 0;
        for (int i = 0; i < COLUMNS; i++) {
            int x = left + i * 8;
            graphics.blit(ICONS, x, top, hurt ? 25 : 16, textureY, 9, 9);
            if (hearts > i * 2)
                graphics.blit(ICONS, x, top, hearts >= i * 2 + 2 ? 52 : 61, textureY, 9, 9);
        }
        int bonusSlots = Mth.ceil(Math.max(0, player.getMaxHealth() - BASE_HEALTH) / unit);
        int bonusRows = Mth.ceil(bonusSlots / (float) COLUMNS);
        float bonusHealth = Math.max(0, player.getHealth() - BASE_HEALTH);
        float time = player.tickCount + partialTick;
        drawGems(graphics, left, top - ROW_HEIGHT, bonusSlots, bonusHealth, unit, unit == 20, false, time);
        int absorptionSlots = Mth.ceil(player.getAbsorptionAmount() / unit);
        int absorptionRows = Mth.ceil(absorptionSlots / (float) COLUMNS);
        drawGems(graphics, left, top - (bonusRows + 1) * ROW_HEIGHT, absorptionSlots,
                player.getAbsorptionAmount(), unit, unit == 20, true, time);
        // One normal heart row, the equipment row(s), then vanilla armor uses the next row above.
        gui.leftHeight += (1 + bonusRows + absorptionRows) * ROW_HEIGHT;
    }

    private static void drawGems(GuiGraphics graphics, int left, int top, int slots, float health,
                                 int unit, boolean divine, boolean absorption, float time) {
        for (int i = 0; i < slots; i++) {
            float fill = Mth.clamp((health - i * unit) / unit, 0, 1);
            FacetedHealthGem.render(graphics, left + 1 + (i % COLUMNS) * 8, top + 1 - (i / COLUMNS) * ROW_HEIGHT,
                    fill, divine, absorption, time, i);
        }
    }

}
