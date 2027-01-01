package com.sourceofmystery.mixin;

import com.sourceofmystery.item.ChestplateEffectHandler;
import com.sourceofmystery.item.GearProtection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class ProtectedGearMixin {
    // /kill bypasses Item.canBeHurtBy. Leave pickup, expiration and dimension transfers intact.
    @Inject(method = "remove", at = @At("HEAD"), cancellable = true)
    private void som$preventKill(Entity.RemovalReason reason, CallbackInfo ci) {
        if (reason != Entity.RemovalReason.KILLED) return;
        if ((Object) this instanceof ItemEntity drop && GearProtection.protectedDrop(drop.getItem().getItem())
                || (Object) this instanceof ServerPlayer player && ChestplateEffectHandler.isDivineProtected(player))
            ci.cancel();
    }

    @Inject(method = "onBelowWorld", at = @At("HEAD"), cancellable = true)
    private void som$returnDrop(CallbackInfo ci) {
        if ((Object) this instanceof ItemEntity drop && GearProtection.protectedDrop(drop.getItem().getItem())) {
            drop.setPos(drop.getX(), drop.level().getMinBuildHeight() + 1, drop.getZ());
            drop.setDeltaMovement(0, .25, 0);
            ci.cancel();
        }
    }
}
