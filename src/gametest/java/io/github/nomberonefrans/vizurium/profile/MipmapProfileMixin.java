package io.github.nomberonefrans.vizurium.profile;

import io.github.nomberonefrans.vizurium.FrameQueries;
import net.irisshaders.iris.pipeline.CompositeRenderer;
import net.irisshaders.iris.pipeline.FinalPassRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {CompositeRenderer.class, FinalPassRenderer.class}, remap = false)
abstract class MipmapProfileMixin {
    @Inject(method = "setupMipmapping", at = @At("HEAD"))
    private static void vizurium$start(CallbackInfo ci) {
        FrameQueries.begin("mipmap");
    }

    @Inject(method = "setupMipmapping", at = @At("RETURN"))
    private static void vizurium$end(CallbackInfo ci) {
        FrameQueries.end();
    }
}
