package com.sourceofmystery.mixin;

import com.sourceofmystery.item.ChestplateEffectHandler;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class ArmorPushImmunityMixin {
    // Punch arrows, ravagers, hoglins and dragon wings call push directly, bypassing LivingKnockBackEvent.
    @Inject(method = "push(DDD)V", at = @At("HEAD"), cancellable = true)
    private void som$rejectImpulse(double x, double y, double z, CallbackInfo ci) {
        if (ChestplateEffectHandler.isKnockbackImmune((Entity) (Object) this)) ci.cancel();
    }
}
