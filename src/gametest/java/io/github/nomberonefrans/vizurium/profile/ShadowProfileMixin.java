package io.github.nomberonefrans.vizurium.profile;

import io.github.nomberonefrans.vizurium.FrameQueries;
import net.irisshaders.iris.shadows.ShadowRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ShadowRenderer.class, remap = false)
abstract class ShadowProfileMixin {
    @Inject(method = "renderShadows", at = @At("HEAD"))
    private void vizurium$start(CallbackInfo ci) {
        FrameQueries.begin("shadow");
    }

    @Inject(method = "renderShadows", at = @At("RETURN"))
    private void vizurium$end(CallbackInfo ci) {
        FrameQueries.end();
    }
}
