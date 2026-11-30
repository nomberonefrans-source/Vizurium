package io.github.nomberonefrans.vizurium.profile;

import io.github.nomberonefrans.vizurium.FrameQueries;
import net.irisshaders.iris.pipeline.CompositeRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = CompositeRenderer.class, remap = false)
abstract class CompositeProfileMixin {
    // Iris groups the whole stage and each nested pass, including compute-only passes.
    @ModifyArg(method = "renderAll", at = @At(value = "INVOKE",
            target = "Lnet/irisshaders/iris/gl/GLDebug;pushGroup(ILjava/lang/String;)V"), index = 1)
    private String vizurium$start(String name) {
        FrameQueries.begin(name);
        return name;
    }

    @Inject(method = "renderAll", at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/backend/opengl/GlStateManager;_drawElements(IIIJ)V"))
    private void vizurium$beforeDraw(CallbackInfo ci) { FrameQueries.beginDraw(); }

    @Inject(method = "renderAll", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lcom/mojang/renderpearl/backend/opengl/GlStateManager;_drawElements(IIIJ)V"))
    private void vizurium$afterDraw(CallbackInfo ci) { FrameQueries.endDraw(); }

    @Inject(method = "renderAll", at = @At(value = "INVOKE",
            target = "Lnet/irisshaders/iris/gl/GLDebug;popGroup()V"))
    private void vizurium$end(CallbackInfo ci) {
        FrameQueries.end();
    }
}
