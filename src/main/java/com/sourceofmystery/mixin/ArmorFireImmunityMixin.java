package com.sourceofmystery.mixin;

import com.sourceofmystery.item.ChestplateEffectHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Use vanilla fire immunity on both sides, including first/third person flame rendering. */
@Mixin(Entity.class)
public abstract class ArmorFireImmunityMixin {
    @Inject(method = "fireImmune", at = @At("HEAD"), cancellable = true)
    private void som$armorFireImmunity(CallbackInfoReturnable<Boolean> result) {
        if ((Object) this instanceof Player player && ChestplateEffectHandler.isFireImmune(player))
            result.setReturnValue(true);
    }

    @ModifyVariable(method = "setRemainingFireTicks", at = @At("HEAD"), argsOnly = true)
    private int som$preventIgnition(int ticks) {
        return (Object) this instanceof Player player && ChestplateEffectHandler.isFireImmune(player)
                ? Math.min(ticks, 0) : ticks;
    }
}
