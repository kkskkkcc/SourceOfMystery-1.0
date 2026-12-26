package com.sourceofmystery.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * EyeLib 21.1.14 casts a client target lookup straight to LivingEntity (update, line 77).
 * A saved or delayed entity id may resolve to an XP orb. Treat it like a missing target,
 * allowing EyeLib to retry on the next tick. Never alter the level's entity map or mob AI.
 */
@Pseudo
@Mixin(targets = "io.github.tt432.eyelib.capability.ExtraEntityUpdateData", remap = false)
public abstract class EyeLibTargetMixin {
    // Only the optional Forge 1.20.1 production call site, Level.getEntity(int) in SRG names.
    @Redirect(method = "update(Lnet/minecraft/world/entity/Entity;)Lio/github/tt432/eyelib/capability/ExtraEntityUpdateData;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;m_6815_(I)Lnet/minecraft/world/entity/Entity;"),
            require = 0, remap = false)
    private Entity som$resolveLivingTarget(Level level, int id) {
        Entity entity = level.getEntity(id);
        return entity instanceof LivingEntity ? entity : null;
    }
}
