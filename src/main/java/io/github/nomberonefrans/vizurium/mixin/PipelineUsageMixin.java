package io.github.nomberonefrans.vizurium.mixin;

import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import io.github.nomberonefrans.vizurium.PackUsage;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.targets.ClearPass;
import net.irisshaders.iris.targets.RenderTargets;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = IrisRenderingPipeline.class, remap = false)
abstract class PipelineUsageMixin {
    @Shadow @Final private RenderTargets renderTargets;
    @Unique private PackUsage vizurium$usage;

    @Inject(method = "<init>", at = @At(value = "INVOKE", target =
            "Lnet/irisshaders/iris/targets/ClearPassCreator;createClearPasses(Lnet/irisshaders/iris/targets/RenderTargets;ZLnet/irisshaders/iris/shaderpack/properties/PackRenderTargetDirectives;)Lcom/google/common/collect/ImmutableList;", ordinal = 0))
    private void vizurium$inspect(ProgramSet pack, CallbackInfo ci) {
        if (!Boolean.getBoolean("vizurium.disable") && !Boolean.getBoolean("vizurium.disableTargetPruning")) {
            vizurium$usage = new PackUsage(pack);
        }
    }

    // The first call builds mandatory initialization/resize clears. The second builds recurring clears.
    @ModifyExpressionValue(method = {"<init>", "beginLevelRendering"}, at = @At(value = "INVOKE", target =
            "Lnet/irisshaders/iris/targets/ClearPassCreator;createClearPasses(Lnet/irisshaders/iris/targets/RenderTargets;ZLnet/irisshaders/iris/shaderpack/properties/PackRenderTargetDirectives;)Lcom/google/common/collect/ImmutableList;", ordinal = 1))
    private ImmutableList<ClearPass> vizurium$configureClears(ImmutableList<ClearPass> passes) {
        if (vizurium$usage != null) {
            int count = vizurium$usage.filterClears(renderTargets, passes);
            LoggerFactory.getLogger("Vizurium").info("Unused alternate color clears: {}. Copy depthtex1: {}, depthtex2: {}",
                    count, vizurium$usage.needsOpaqueDepth(), vizurium$usage.needsPreHandDepth());
        }
        return passes;
    }

    @WrapWithCondition(method = "beginHand", at = @At(value = "INVOKE",
            target = "Lnet/irisshaders/iris/targets/RenderTargets;copyPreHandDepth()V"))
    private boolean vizurium$needsPreHand(RenderTargets targets) {
        return vizurium$usage == null || vizurium$usage.needsPreHandDepth();
    }

    @WrapWithCondition(method = "beginTranslucents", at = @At(value = "INVOKE",
            target = "Lnet/irisshaders/iris/targets/RenderTargets;copyPreTranslucentDepth()V"))
    private boolean vizurium$needsOpaque(RenderTargets targets) {
        return vizurium$usage == null || vizurium$usage.needsOpaqueDepth();
    }
}
