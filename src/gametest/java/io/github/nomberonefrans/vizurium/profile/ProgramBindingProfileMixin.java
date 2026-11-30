package io.github.nomberonefrans.vizurium.profile;

import io.github.nomberonefrans.vizurium.FrameQueries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = com.mojang.renderpearl.backend.opengl.GlStateManager.class, remap = false)
abstract class ProgramBindingProfileMixin {
    @Inject(method = "_glUseProgram", at = @At("HEAD"))
    private static void vizurium$countBinding(int id, CallbackInfo ci) { FrameQueries.programBinding(id); }
}
