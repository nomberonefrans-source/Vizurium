package io.github.nomberonefrans.vizurium.mixin;

import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.nomberonefrans.vizurium.ExposurePack;
import io.github.nomberonefrans.vizurium.HistoryTransfers;
import net.irisshaders.iris.gl.framebuffer.GlFramebuffer;
import net.irisshaders.iris.pipeline.FinalPassRenderer;
import net.irisshaders.iris.shaderpack.loading.ProgramArrayId;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.targets.RenderTargets;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Arrays;
import java.util.IdentityHashMap;

@Mixin(value = FinalPassRenderer.class, remap = false)
abstract class ExposureCopyMixin {
    @Shadow @Final private RenderTargets renderTargets;
    @Shadow @Final private ImmutableList<?> swapPasses;
    @Unique private IdentityHashMap<GlFramebuffer, HistoryTransfers.Copy> vizurium$transfers;
    @Unique private HistoryTransfers.Copy vizurium$currentCopy;

    @Inject(method = {"<init>", "recalculateSwapPassSize"}, at = @At("RETURN"))
    private void vizurium$planTransfers(CallbackInfo ci) {
        if (!Boolean.getBoolean("vizurium.disable") && Boolean.getBoolean("vizurium.directHistory")) {
            vizurium$transfers = HistoryTransfers.plan(swapPasses, renderTargets);
        }
    }

    @WrapWithCondition(method = "renderFinalPass", slice = @Slice(from = @At(value = "FIELD",
            target = "Lnet/irisshaders/iris/pipeline/FinalPassRenderer;swapPasses:Lcom/google/common/collect/ImmutableList;")),
            at = @At(value = "INVOKE", target = "Lnet/irisshaders/iris/gl/framebuffer/GlFramebuffer;bind()V"))
    private boolean vizurium$bindHistorySource(GlFramebuffer source) {
        vizurium$currentCopy = vizurium$transfers == null ? null : vizurium$transfers.get(source);
        return vizurium$currentCopy == null || vizurium$currentCopy.keepBindings();
    }

    @WrapWithCondition(method = "renderFinalPass", slice = @Slice(from = @At(value = "FIELD",
            target = "Lnet/irisshaders/iris/pipeline/FinalPassRenderer;swapPasses:Lcom/google/common/collect/ImmutableList;")),
            at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/backend/opengl/GlStateManager;_bindTexture(I)V", ordinal = 0))
    private boolean vizurium$bindHistoryDestination(int texture) {
        return vizurium$currentCopy == null || vizurium$currentCopy.keepBindings();
    }

    @Unique private boolean vizurium$centerHistory;
    @Unique private boolean vizurium$copyCenter;
    @Unique private boolean vizurium$prepareOverwritesSky;
    @Unique private boolean vizurium$discardHistory;

    @ModifyVariable(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/irisshaders/iris/shaderpack/programs/ProgramSet;getPackDirectives()Lnet/irisshaders/iris/shaderpack/properties/PackDirectives;", ordinal = 0), argsOnly = true)
    private ProgramSet vizurium$configure(ProgramSet pack) {
        vizurium$centerHistory = ((ExposurePack) pack.getPack()).vizurium$centerHistory();
        if (vizurium$centerHistory) {
            var prepare = pack.getComposite(ProgramArrayId.Prepare)[0];
            vizurium$prepareOverwritesSky = prepare != null && prepare.isValid()
                    && Arrays.equals(prepare.getDirectives().getDrawBuffers(), new int[]{1, 7});
            LoggerFactory.getLogger("Vizurium").info("MakeUp 9.6a exposure and bloom history enabled; sky overwrite: {}",
                    vizurium$prepareOverwritesSky);
        }
        return pack;
    }

    @ModifyExpressionValue(method = "renderFinalPass", at = @At(value = "FIELD",
            target = "Lnet/irisshaders/iris/pipeline/FinalPassRenderer$SwapPass;targetTexture:I"))
    private int vizurium$identifyCopy(int texture) {
        vizurium$copyCenter = vizurium$centerHistory && vizurium$isMain(texture, 6);
        // The only sampler of colortex0 is composite1. When BLOOM is enabled, the
        // preceding composite pass unconditionally overwrites every texel. With BLOOM
        // disabled composite1 never samples it at all.
        // Prepare writes both scene color and fog over the full viewport before world shading.
        vizurium$discardHistory = vizurium$centerHistory && (vizurium$isMain(texture, 0)
                || (vizurium$prepareOverwritesSky && (vizurium$isMain(texture, 1) || vizurium$isMain(texture, 7))));
        return texture;
    }

    @Unique
    private boolean vizurium$isMain(int texture, int index) {
        var target = renderTargets.get(index);
        return target != null && texture == target.getMainTexture();
    }

    @WrapOperation(method = "renderFinalPass", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/opengl/GL46C;glCopyTexSubImage2D(IIIIIIII)V"))
    private void vizurium$copyHistory(int target, int level, int dx, int dy, int x, int y,
                                      int width, int height, Operation<Void> copy) {
        if (vizurium$discardHistory) return;
        // A linear sample at 0.5 covers two texels on even extents and one on odd extents.
        if (vizurium$copyCenter && width > 0 && height > 0) {
            int left = (width - 1) / 2;
            int bottom = (height - 1) / 2;
            dx += left;
            x += left;
            dy += bottom;
            y += bottom;
            width = width / 2 - left + 1;
            height = height / 2 - bottom + 1;
        }
        if (vizurium$currentCopy != null) {
            vizurium$currentCopy.transfer(dx, dy, x, y, width, height);
        } else {
            copy.call(target, level, dx, dy, x, y, width, height);
        }
    }
}
