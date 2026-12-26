package com.sourceofmystery.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** NeoJenny 1.1.3 checks a live ServerLevel while a structure is still being generated.
 * Loading that same chunk from the generation worker waits on the worker itself.
 * Returning false leaves the original blaze/wither skeleton in the structure. */
@Pseudo
@Mixin(targets = "com.fartypoopy.sexmod.entity.GalathBoss", remap = false)
public abstract class GalathSpawnMixin {
    @Inject(method = "canSpawnAt(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)Z",
            at = @At("HEAD"), cancellable = true, require = 0, remap = false)
    private static void som$skipAsyncReplacement(ServerLevel level, BlockPos pos, CallbackInfoReturnable<Boolean> result) {
        if (!level.getServer().isSameThread()) result.setReturnValue(false);
    }
}
