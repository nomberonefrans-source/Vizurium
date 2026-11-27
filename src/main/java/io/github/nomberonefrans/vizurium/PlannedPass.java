package io.github.nomberonefrans.vizurium;

import com.google.common.collect.ImmutableSet;
import net.irisshaders.iris.targets.RenderTargets;

public interface PlannedPass {
    boolean vizurium$plainDraw();
    void vizurium$omitBarrier();
    int vizurium$plan(MipmapPlan plan, RenderTargets targets);
    ImmutableSet<Integer> vizurium$generations();
}
