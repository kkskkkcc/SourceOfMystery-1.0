package com.sourceofmystery.mixin;

import com.sourceofmystery.item.DivineArmorSlots;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Transient marker on the equipped instance only. Copies, saves and drops never inherit it. */
@Mixin(ItemStack.class)
public abstract class DivineStackMixin implements DivineArmorSlots.WornStack {
    @Unique private boolean som$worn;

    public void som$setWorn(boolean worn) { som$worn = worn; }
    public boolean som$isWorn() { return som$worn; }

    @Inject(method = "setCount", at = @At("HEAD"), cancellable = true)
    private void som$guardCount(int count, CallbackInfo ci) {
        if (som$worn && DivineArmorSlots.locked((ItemStack) (Object) this)) ci.cancel();
    }

    @Inject(method = {"split", "copyAndClear"}, at = @At("HEAD"), cancellable = true)
    private void som$guardSplit(CallbackInfoReturnable<ItemStack> cir) {
        if (som$worn && DivineArmorSlots.locked((ItemStack) (Object) this)) cir.setReturnValue(ItemStack.EMPTY);
    }
}
