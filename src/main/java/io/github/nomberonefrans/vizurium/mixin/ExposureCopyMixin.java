package io.github.nomberonefrans.vizurium.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.nomberonefrans.vizurium.ExposurePack;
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
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.Arrays;

@Mixin(value = FinalPassRenderer.class, remap = false)
abstract class ExposureCopyMixin {
    @Shadow @Final private RenderTargets renderTargets;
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
            copy.call(target, level, dx + left, dy + bottom, x + left, y + bottom,
                    width / 2 - left + 1, height / 2 - bottom + 1);
        } else {
            copy.call(target, level, dx, dy, x, y, width, height);
        }
    }
}
