package io.github.nomberonefrans.vizurium;

import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.shaderpack.loading.ProgramArrayId;
import net.irisshaders.iris.shaderpack.loading.ProgramId;
import net.irisshaders.iris.shaderpack.programs.ComputeSource;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.targets.ClearPass;
import net.irisshaders.iris.targets.RenderTargets;
import org.lwjgl.opengl.GL30C;

import java.util.Arrays;
import java.util.BitSet;
import java.util.HashSet;

/** Conservative lifetime analysis of one dimension's resolved Iris program set. */
public final class PackUsage {
    private final BitSet reachableAlt = new BitSet();
    private boolean opaqueDepth;
    private boolean preHandDepth;

    public PackUsage(ProgramSet pack) {
        for (String phase : new String[]{"begin_pre", "prepare_pre", "deferred_pre", "composite_pre"}) {
            pack.getPackDirectives().getExplicitFlips(phase).keySet().forEach(reachableAlt::set);
        }
        pack.getPackDirectives().getTextureMap().values().forEach(this::inspectText);
        for (ProgramId id : ProgramId.values()) pack.get(id).ifPresent(this::inspectProgram);
        for (ProgramArrayId id : ProgramArrayId.values()) {
            for (ProgramSource program : pack.getComposite(id)) {
                if (program == null || !program.isValid()) continue;
                inspectProgram(program);
                for (int index : program.getDirectives().getDrawBuffers()) reachableAlt.set(index);
                program.getDirectives().getExplicitFlips().keySet().forEach(reachableAlt::set);
            }
            for (ComputeSource[] group : pack.getCompute(id)) inspectCompute(group);
        }
        inspectCompute(pack.getSetup());
        inspectCompute(pack.getShadowCompute());
        inspectCompute(pack.getFinalCompute());
    }

    private void inspectProgram(ProgramSource source) {
        if (opaqueDepth && preHandDepth) return;
        source.getVertexSource().ifPresent(this::inspectText);
        source.getGeometrySource().ifPresent(this::inspectText);
        source.getTessControlSource().ifPresent(this::inspectText);
        source.getTessEvalSource().ifPresent(this::inspectText);
        source.getFragmentSource().ifPresent(this::inspectText);
    }

    private void inspectCompute(ComputeSource[] group) {
        if (group == null) return;
        for (ComputeSource source : group) {
            if (source != null) source.getSource().ifPresent(this::inspectText);
        }
    }

    private void inspectText(String text) {
        opaqueDepth |= text.contains("depthtex1");
        preHandDepth |= text.contains("depthtex2");
    }

    public boolean needsOpaqueDepth() { return opaqueDepth; }
    public boolean needsPreHandDepth() { return preHandDepth; }

    /** Changes only the private framebuffers that Iris uses for regular color clears. */
    public int filterClears(RenderTargets targets, Iterable<ClearPass> passes) {
        var unused = new HashSet<Integer>();
        for (int i = 0; i < targets.getRenderTargetCount(); i++) {
            var target = targets.get(i);
            if (target != null && !reachableAlt.get(i)) unused.add(target.getAltTexture());
        }
        int removed = 0;
        for (ClearPass pass : passes) {
            var fb = pass.getFramebuffer();
            int count = 0;
            while (fb.getColorAttachment(count) != 0) count++;
            int[] slots = new int[count];
            Arrays.setAll(slots, i -> GL30C.GL_COLOR_ATTACHMENT0 + i);
            boolean changed = false;
            for (int i = 0; i < count; i++) {
                if (unused.contains(fb.getColorAttachment(i))) {
                    slots[i] = GL30C.GL_NONE;
                    changed = true;
                    removed++;
                }
            }
            if (changed) IrisRenderSystem.drawBuffers(fb.getId(), slots);
        }
        return removed;
    }
}
