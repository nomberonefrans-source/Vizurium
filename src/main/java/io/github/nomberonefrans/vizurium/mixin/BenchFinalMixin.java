package io.github.nomberonefrans.vizurium.mixin;

import io.github.nomberonefrans.vizurium.LiveBenchmark;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = net.irisshaders.iris.pipeline.FinalPassRenderer.class, remap = false)
abstract class BenchFinalMixin {
    @Inject(method = "renderFinalPass", at = @At("HEAD"))
    private void vizurium$begin(CallbackInfo ci) { LiveBenchmark.begin("final"); }

    @Inject(method = "renderFinalPass", at = @At("RETURN"))
    private void vizurium$end(CallbackInfo ci) { LiveBenchmark.end(); }
}
