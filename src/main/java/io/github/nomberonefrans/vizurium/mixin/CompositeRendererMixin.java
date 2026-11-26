package io.github.nomberonefrans.vizurium.mixin;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import io.github.nomberonefrans.vizurium.MipmapPlan;
import io.github.nomberonefrans.vizurium.PlannedPass;
import net.irisshaders.iris.pipeline.CompositePass;
import net.irisshaders.iris.pipeline.CompositeRenderer;
import net.irisshaders.iris.targets.RenderTargets;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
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

    @Inject(method = "<init>", at = @At("RETURN"))
    private void vizurium$buildPlan(CallbackInfo ci) {
        if (Boolean.getBoolean("vizurium.disable")) return;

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
