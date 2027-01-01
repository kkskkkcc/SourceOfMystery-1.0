package com.sourceofmystery.mixin;

import com.sourceofmystery.item.DivineArmorSlots;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.function.Predicate;

@Mixin(Inventory.class)
public abstract class DivineInventoryMixin {
    // Construct the armor compartment before the inventory stores its three list references.
    @Redirect(method = "<init>", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/core/NonNullList;withSize(ILjava/lang/Object;)Lnet/minecraft/core/NonNullList;"))
    private NonNullList<?> som$armor(int size, Object empty, Player owner) {
        return owner instanceof ServerPlayer ? new DivineArmorSlots(size, (ItemStack) empty)
                : NonNullList.withSize(size, empty);
    }

    @ModifyVariable(method = "clearOrCountMatchingItems", at = @At("HEAD"), argsOnly = true)
    private Predicate<ItemStack> som$skipClear(Predicate<ItemStack> test, Predicate<ItemStack> original,
                                              int limit, net.minecraft.world.Container crafting) {
        return limit == 0 ? test : stack -> !DivineArmorSlots.locked(stack) && test.test(stack);
    }

    @Inject(method = "removeItemNoUpdate", at = @At("HEAD"), cancellable = true)
    private void som$skipExtraction(int slot, CallbackInfoReturnable<ItemStack> cir) {
        if (DivineArmorSlots.locked(((Inventory) (Object) this).getItem(slot))) cir.setReturnValue(ItemStack.EMPTY);
    }

    @Redirect(method = "dropAll", at = @At(value = "INVOKE",
            target = "Ljava/util/List;get(I)Ljava/lang/Object;", remap = false))
    private Object som$skipDrop(List<ItemStack> compartment, int slot) {
        ItemStack stack = compartment.get(slot);
        return DivineArmorSlots.locked(stack) ? ItemStack.EMPTY : stack;
    }
}
