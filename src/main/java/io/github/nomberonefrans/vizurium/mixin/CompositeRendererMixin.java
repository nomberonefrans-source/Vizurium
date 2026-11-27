package io.github.nomberonefrans.vizurium.mixin;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.nomberonefrans.vizurium.MipmapPlan;
import io.github.nomberonefrans.vizurium.PlannedPass;
import io.github.nomberonefrans.vizurium.RasterProgram;
import io.github.nomberonefrans.vizurium.RasterResources;
import net.irisshaders.iris.gl.program.Program;
import net.irisshaders.iris.pipeline.CompositePass;
import net.irisshaders.iris.pipeline.CompositeRenderer;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.targets.RenderTargets;
import org.lwjgl.opengl.GL;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

@Mixin(value = CompositeRenderer.class, remap = false)
abstract class CompositeRendererMixin {
    @Shadow @Final private ImmutableList<?> passes;
    @Shadow @Final private RenderTargets renderTargets;
    @Shadow @Final private CompositePass compositePass;

    @Unique private boolean vizurium$knownSources;

    @ModifyExpressionValue(method = "createProgram", at = @At(value = "INVOKE", target =
            "Lnet/irisshaders/iris/pipeline/transform/TransformPatcher;patchComposite(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Lnet/irisshaders/iris/shaderpack/texture/TextureStage;Lit/unimi/dsi/fastutil/objects/Object2ObjectMap;Ljava/util/Set;)Ljava/util/Map;"))
    private Map<PatchShaderType, String> vizurium$inspectStages(Map<PatchShaderType, String> stages) {
        vizurium$knownSources = !Boolean.getBoolean("vizurium.disable") && Boolean.getBoolean("vizurium.enableBarrierPlan")
                && GL.getCapabilities().OpenGL43 && stages.values().stream().allMatch(RasterResources::knownExtensions);
        return stages;
    }

    @Inject(method = "createProgram", at = @At("RETURN"))
    private void vizurium$inspectLinkedProgram(CallbackInfoReturnable<Program> ci) {
        Program program = ci.getReturnValue();
        if (vizurium$knownSources && RasterResources.plain(program)) {
            ((RasterProgram) (Object) program).vizurium$setPlainRaster(true);
        }
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void vizurium$buildPlan(CallbackInfo ci) {
        if (Boolean.getBoolean("vizurium.disable")) return;

        MipmapPlan plan = new MipmapPlan();
        int skipped = 0;
        int barriers = 0;
        boolean previousPlain = false;
        for (Object pass : passes) {
            var current = (PlannedPass) pass;
            skipped += current.vizurium$plan(plan, renderTargets);
            boolean plain = current.vizurium$plainDraw();
            // FBO writes followed by normal texture sampling are ordered by OpenGL. A stage
            // boundary or an image, SSBO, atomic or compute pass breaks this chain on both sides.
            if (previousPlain && plain) {
                current.vizurium$omitBarrier();
                barriers++;
            }
            previousPlain = plain;
        }
        LoggerFactory.getLogger("Vizurium").info("{}: {} redundant mipmap generation(s) per invocation",
                compositePass, skipped);
        LoggerFactory.getLogger("Vizurium").info("{}: {} redundant raster barriers per invocation", compositePass, barriers);
    }

    // The first field read controls Iris's active-texture setup. Only filter its subsequent loop.
    @Redirect(method = "renderAll", at = @At(value = "FIELD", ordinal = 1,
            target = "Lnet/irisshaders/iris/pipeline/CompositeRenderer$Pass;mipmappedBuffers:Lcom/google/common/collect/ImmutableSet;"))
    private ImmutableSet<Integer> vizurium$requiredGenerations(@Coerce Object pass) {
        return ((PlannedPass) pass).vizurium$generations();
    }
}
