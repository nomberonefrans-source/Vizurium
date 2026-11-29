package io.github.nomberonefrans.vizurium.profile;

import io.github.nomberonefrans.vizurium.FrameQueries;
import net.irisshaders.iris.pipeline.FinalPassRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = FinalPassRenderer.class, remap = false)
abstract class FinalProfileMixin {
    @Inject(method = "renderFinalPass", at = @At("HEAD"))
    private void vizurium$start(CallbackInfo ci) {
        FrameQueries.begin("final");
    }

    @Inject(method = "renderFinalPass", at = @At("RETURN"))
    private void vizurium$end(CallbackInfo ci) {
        FrameQueries.end();
    }
}
