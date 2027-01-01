package com.sourceofmystery.mixin;

import com.sourceofmystery.item.DivineArmorSlots;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class DivineInventoryClickMixin {
    @Shadow public ServerPlayer player;

    @Redirect(method = "handleContainerClick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;clicked(IILnet/minecraft/world/inventory/ClickType;Lnet/minecraft/world/entity/player/Player;)V"))
    private void som$inventoryClick(AbstractContainerMenu menu, int id, int button, ClickType type, Player actor) {
        if (actor == player && menu == player.inventoryMenu && id >= 0 && id < menu.slots.size()
                && menu.getSlot(id).getItem() == player.getItemBySlot(EquipmentSlot.CHEST)
                && DivineArmorSlots.locked(menu.getSlot(id).getItem())) {
            if ((type == ClickType.PICKUP || type == ClickType.QUICK_MOVE) && (button == 0 || button == 1))
                DivineArmorSlots.manualChange(menu.getSlot(id).getItem(), () -> menu.clicked(id, button, type, actor));
            return;
        }
        menu.clicked(id, button, type, actor);
    }

    // Creative inventory sends a validated slot update instead of a survival click packet.
    @Redirect(method = "handleSetCreativeModeSlot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/Slot;setByPlayer(Lnet/minecraft/world/item/ItemStack;)V"))
    private void som$creativeClick(Slot slot, ItemStack next) {
        ItemStack old = slot.getItem();
        if (player.containerMenu == player.inventoryMenu && old == player.getItemBySlot(EquipmentSlot.CHEST)
                && DivineArmorSlots.locked(old)) {
            DivineArmorSlots.manualChange(old, () -> slot.setByPlayer(next));
        } else slot.setByPlayer(next);
    }
}
