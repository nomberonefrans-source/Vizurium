package io.github.nomberonefrans.vizurium.profile;

import io.github.nomberonefrans.vizurium.FrameQueries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = com.mojang.renderpearl.backend.opengl.GlSurface.class, remap = false)
abstract class SurfaceProfileMixin {
    @Unique private long vizurium$swapStart;

    @Inject(method = "present", at = @At("HEAD"))
    private void vizurium$start(CallbackInfo ci) { vizurium$swapStart = FrameQueries.wallStart(); }

    @Inject(method = "present", at = @At("RETURN"))
    private void vizurium$end(CallbackInfo ci) { FrameQueries.wallEnd("swap_window_wall", vizurium$swapStart); }
}
