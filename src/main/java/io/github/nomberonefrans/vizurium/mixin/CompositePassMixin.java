package io.github.nomberonefrans.vizurium.mixin;

import com.google.common.collect.ImmutableSet;
import io.github.nomberonefrans.vizurium.MipmapPlan;
import io.github.nomberonefrans.vizurium.PlannedPass;
import io.github.nomberonefrans.vizurium.RasterResources;
import io.github.nomberonefrans.vizurium.RasterProgram;
import net.irisshaders.iris.gl.program.ComputeProgram;
import net.irisshaders.iris.gl.program.Program;
import net.irisshaders.iris.targets.RenderTargets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(targets = "net.irisshaders.iris.pipeline.CompositeRenderer$Pass", remap = false)
abstract class CompositePassMixin implements PlannedPass {
    @Shadow int[] drawBuffers;
    @Shadow ComputeProgram[] computes;
    @Shadow Program program;
    @Shadow ImmutableSet<Integer> mipmappedBuffers;
    @Shadow ImmutableSet<Integer> stageReadsFromAlt;
    @Unique private ImmutableSet<Integer> vizurium$required;

    @Override
    public int vizurium$plan(MipmapPlan plan, RenderTargets targets) {
        // Dispatches precede mip generation, including in compute-only passes.
        for (ComputeProgram compute : computes) {
            if (compute != null) {
                plan.forgetAll();
                break;
            }
        }
        if (program == null) return 0;

        ImmutableSet.Builder<Integer> required = ImmutableSet.builder();
        int skipped = 0;
        for (int index : mipmappedBuffers) {
            if (targets.get(index) == null || plan.needsGeneration(index, stageReadsFromAlt.contains(index))) {
                required.add(index);
            } else {
                skipped++;
            }
        }
        if (skipped > 0) vizurium$required = required.build();

        for (int index : drawBuffers) plan.framebufferWrite(index, stageReadsFromAlt.contains(index));
        if (plan.hasKnownMipmaps() && RasterResources.hasImages(program)) plan.forgetAll();
        return skipped;
    }

    @Override
    public boolean vizurium$plainDraw() {
        if (program == null || !((RasterProgram) (Object) program).vizurium$isPlainRaster()) return false;
        for (ComputeProgram compute : computes) if (compute != null) return false;
        return true;
    }

    @Override
    public void vizurium$omitBarrier() {
        ((RasterProgram) (Object) program).vizurium$setOmitBarrier(true);
    }

    @Override
    public ImmutableSet<Integer> vizurium$generations() {
        return vizurium$required == null ? mipmappedBuffers : vizurium$required;
    }
}
