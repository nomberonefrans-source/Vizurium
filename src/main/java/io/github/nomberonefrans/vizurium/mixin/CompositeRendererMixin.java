package io.github.nomberonefrans.vizurium.mixin;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.nomberonefrans.vizurium.LiveBenchmark;
import io.github.nomberonefrans.vizurium.MipmapPlan;
import io.github.nomberonefrans.vizurium.PlannedPass;
import net.irisshaders.iris.gl.program.ProgramSamplers;
import net.irisshaders.iris.gl.program.ProgramUniforms;
import net.irisshaders.iris.pipeline.CompositePass;
import net.irisshaders.iris.pipeline.CompositeRenderer;
import net.irisshaders.iris.targets.RenderTargets;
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

@Mixin(value = CompositeRenderer.class, remap = false)
abstract class CompositeRendererMixin {
    @Shadow @Final private ImmutableList<?> passes;
    @Shadow @Final private RenderTargets renderTargets;
    @Shadow @Final private CompositePass compositePass;

    @Inject(method = "renderAll", at = @At("HEAD"))
    private void vizurium$beginSample(CallbackInfo ci) {
        if (LiveBenchmark.sampling()) LiveBenchmark.begin(compositePass.name());
    }

    @Inject(method = "renderAll", at = @At("RETURN"))
    private void vizurium$endSample(CallbackInfo ci) { LiveBenchmark.end(); }

    @Unique private boolean vizurium$directSwitch;

    @WrapOperation(method = "renderAll", at = @At(value = "INVOKE",
            target = "Lnet/irisshaders/iris/gl/program/Program;unbind()V"))
    private void vizurium$switchProgram(Operation<Void> unbind) {
        if (vizurium$directSwitch) {
            // Every pass in this stage binds its raster program before drawing.
            // Preserve Iris's listener lifetime and its normal stage-exit unbind.
            ProgramUniforms.clearActiveUniforms();
            ProgramSamplers.clearActiveSamplers();
        } else {
            unbind.call();
        }
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void vizurium$buildPlan(CallbackInfo ci) {
        if (Boolean.getBoolean("vizurium.disable")) return;

        vizurium$directSwitch = Boolean.getBoolean("vizurium.directProgramSwitch") && !passes.isEmpty()
                && passes.stream().allMatch(pass -> ((PlannedPass) pass).vizurium$hasRasterProgram());
        MipmapPlan plan = new MipmapPlan();
        int skipped = 0;
        for (Object pass : passes) {
            skipped += ((PlannedPass) pass).vizurium$plan(plan, renderTargets);
        }
        LoggerFactory.getLogger("Vizurium").info("{}: {} redundant mipmap generation(s) per invocation",
                compositePass, skipped);
    }

    // The first field read controls Iris's active-texture setup. Only filter its subsequent loop.
    @Redirect(method = "renderAll", at = @At(value = "FIELD", ordinal = 1,
            target = "Lnet/irisshaders/iris/pipeline/CompositeRenderer$Pass;mipmappedBuffers:Lcom/google/common/collect/ImmutableSet;"))
    private ImmutableSet<Integer> vizurium$requiredGenerations(@Coerce Object pass) {
        return ((PlannedPass) pass).vizurium$generations();
    }
}
