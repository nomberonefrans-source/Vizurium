package io.github.nomberonefrans.vizurium.mixin;

import io.github.nomberonefrans.vizurium.LiveBenchmark;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "com.mojang.renderpearl.backend.opengl.GlCommandEncoder", remap = false)
abstract class BenchPresentMixin {
    @Unique private long vizurium$waitStart;

    @Inject(method = "awaitSubmit", at = @At("HEAD"))
    private void vizurium$startWait(CallbackInfoReturnable<Boolean> ci) {
        vizurium$waitStart = LiveBenchmark.waitStart();
    }

    @Inject(method = "awaitSubmit", at = @At("RETURN"))
    private void vizurium$endWait(CallbackInfoReturnable<Boolean> ci) { LiveBenchmark.waitEnd(vizurium$waitStart); }

    @Inject(method = "presentTexture", at = @At("HEAD"))
    private void vizurium$begin(CallbackInfo ci) { LiveBenchmark.begin("present_blit"); }

    @Inject(method = "presentTexture", at = @At("RETURN"))
    private void vizurium$end(CallbackInfo ci) { LiveBenchmark.end(); }
}
