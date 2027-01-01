package com.sourceofmystery.mixin;

import com.sourceofmystery.item.ChestplateEffectHandler;
import com.sourceofmystery.item.DivineArmorSlots;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SlotAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class DivineProtectionMixin {
    // Give /item a read-only slot so it reports rejected writes instead of false success.
    @Inject(method = "createEquipmentSlotAccess", at = @At("HEAD"), cancellable = true)
    private static void som$readOnlyChest(LivingEntity entity, EquipmentSlot slot, CallbackInfoReturnable<SlotAccess> cir) {
        if (slot == EquipmentSlot.CHEST && entity instanceof ServerPlayer && DivineArmorSlots.locked(entity.getItemBySlot(slot)))
            cir.setReturnValue(SlotAccess.forEquipmentSlot(entity, slot, stack -> false));
    }

    // Direct health assignments bypass Forge damage events. Allow healing and max-health clamps.
    @Inject(method = "setHealth", at = @At("HEAD"), cancellable = true)
    private void som$guardHealth(float health, CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player && ChestplateEffectHandler.isDivineProtected(player)
                && (!Float.isFinite(health) || health < Math.min(player.getHealth(), player.getMaxHealth()))) ci.cancel();
    }

    // A direct write to entity data can even skip setHealth and die.
    @Inject(method = "tickDeath", at = @At("HEAD"), cancellable = true)
    private void som$stopDeathTimer(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player && ChestplateEffectHandler.isDivineProtected(player)) {
            if (!(player.getHealth() > 0)) player.setHealth(1.0f);
            player.deathTime = 0;
            ci.cancel();
        }
    }
}
