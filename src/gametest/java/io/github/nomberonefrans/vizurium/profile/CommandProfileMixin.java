package io.github.nomberonefrans.vizurium.profile;

import io.github.nomberonefrans.vizurium.FrameQueries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "com.mojang.renderpearl.backend.opengl.GlCommandEncoder", remap = false)
abstract class CommandProfileMixin {
    @Unique private long vizurium$waitStart;

    @Inject(method = "awaitSubmit", at = @At("HEAD"))
    private void vizurium$startWait(CallbackInfoReturnable<Boolean> ci) {
        vizurium$waitStart = FrameQueries.wallStart();
    }

    @Inject(method = "awaitSubmit", at = @At("RETURN"))
    private void vizurium$endWait(CallbackInfoReturnable<Boolean> ci) {
        FrameQueries.wallEnd("fence_wait_wall", vizurium$waitStart);
    }

    @Inject(method = "presentTexture", at = @At("HEAD"))
    private void vizurium$startBlit(CallbackInfo ci) { FrameQueries.begin("present_blit"); }

    @Inject(method = "presentTexture", at = @At("RETURN"))
    private void vizurium$endBlit(CallbackInfo ci) { FrameQueries.end(); }
}
