package com.sourceofmystery.mixin;

import com.sourceofmystery.item.ChestplateEffectHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import java.util.Map;

/** Vanilla explosions bypass LivingEntity.knockback; scale both server velocity and the player packet. */
@Mixin(Explosion.class)
public abstract class ExplosionKnockbackMixin {
    @Redirect(method="explode", at=@At(value="INVOKE", target="Lnet/minecraft/world/entity/Entity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"))
    private void som$impulse(Entity entity, Vec3 velocity) {
        Vec3 before=entity.getDeltaMovement();
        entity.setDeltaMovement(before.add(velocity.subtract(before).scale(ChestplateEffectHandler.explosionKnockbackScale(entity))));
    }
    @Redirect(method="explode", at=@At(value="INVOKE", target="Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", remap=false))
    private Object som$packet(Map<Object,Object> players, Object player, Object impulse) {
        if(player instanceof Entity entity && impulse instanceof Vec3 velocity)
            impulse=velocity.scale(ChestplateEffectHandler.explosionKnockbackScale(entity));
        return players.put(player,impulse);
    }
}
