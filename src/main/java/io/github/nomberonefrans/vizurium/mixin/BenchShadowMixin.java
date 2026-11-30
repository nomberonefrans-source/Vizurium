package io.github.nomberonefrans.vizurium.mixin;

import io.github.nomberonefrans.vizurium.LiveBenchmark;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = net.irisshaders.iris.shadows.ShadowRenderer.class, remap = false)
abstract class BenchShadowMixin {
    @Inject(method = "renderShadows", at = @At("HEAD"))
    private void vizurium$begin(CallbackInfo ci) { LiveBenchmark.begin("shadow"); }

    @Inject(method = "renderShadows", at = @At("RETURN"))
    private void vizurium$end(CallbackInfo ci) { LiveBenchmark.end(); }
}
