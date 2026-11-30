package io.github.nomberonefrans.vizurium.mixin;

import com.google.common.collect.ImmutableSet;
import io.github.nomberonefrans.vizurium.MipmapPlan;
import io.github.nomberonefrans.vizurium.PlannedPass;
import net.irisshaders.iris.gl.program.ComputeProgram;
import net.irisshaders.iris.gl.program.Program;
import net.irisshaders.iris.targets.RenderTargets;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL42C;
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
    public boolean vizurium$hasRasterProgram() {
        return program != null;
    }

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
        if (plan.hasKnownMipmaps() && vizurium$usesImages(program)) plan.forgetAll();
        return skipped;
    }

    @Unique
    private static boolean vizurium$usesImages(Program shader) {
        if (shader.getActiveImages() > 0) return true;
        // Also catch layout(binding=...) images with names outside the Iris convention.
        int id = shader.getProgramId();
        int count = GL20C.glGetProgrami(id, GL20C.GL_ACTIVE_UNIFORMS);
        if (count == 0) return false;
        int[] indices = new int[count];
        int[] types = new int[count];
        for (int i = 0; i < count; i++) indices[i] = i;
        GL31C.glGetActiveUniformsiv(id, indices, GL31C.GL_UNIFORM_TYPE, types);
        for (int type : types) {
            if (type >= GL42C.GL_IMAGE_1D && type <= GL42C.GL_UNSIGNED_INT_IMAGE_2D_MULTISAMPLE_ARRAY) {
                return true;
            }
        }
        return false;
    }

    @Override
    public ImmutableSet<Integer> vizurium$generations() {
        return vizurium$required == null ? mipmappedBuffers : vizurium$required;
    }
}
