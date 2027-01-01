package com.sourceofmystery.mixin;

import com.sourceofmystery.item.DivineBlessingChestplateItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CreativeModeInventoryScreen.class)
public abstract class DivineCreativeSlotMixin {
    // Creative mode sends final stack contents without a click type. Filter shortcuts before sending.
    @Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
    private void som$guardShortcuts(Slot slot, int id, int button, ClickType type, CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (player != null && slot != null && slot.getItem().getItem() instanceof DivineBlessingChestplateItem
                && slot.getItem() == player.getItemBySlot(EquipmentSlot.CHEST)
                && type != ClickType.PICKUP && type != ClickType.QUICK_MOVE) ci.cancel();
    }

    // Shift-clicking the trash icon clears every slot, including armor.
    @Redirect(method = "slotClicked", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;handleCreativeModeItemAdd(Lnet/minecraft/world/item/ItemStack;I)V"))
    private void som$skipWornArmor(MultiPlayerGameMode mode, ItemStack stack, int id) {
        var player = Minecraft.getInstance().player;
        if (player != null && id >= 0 && id < player.inventoryMenu.slots.size()
                && player.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof DivineBlessingChestplateItem
                && player.inventoryMenu.getSlot(id).getItem() == player.getItemBySlot(EquipmentSlot.CHEST)) return;
        mode.handleCreativeModeItemAdd(stack, id);
    }
}
