package io.github.nomberonefrans.vizurium;

import java.util.BitSet;

/** Build-time knowledge for one straight-line invocation of an Iris composite stage. */
public final class MipmapPlan {
    private final BitSet main = new BitSet();
    private final BitSet alt = new BitSet();

    public boolean needsGeneration(int target, boolean readAlt) {
        BitSet side = readAlt ? alt : main;
        boolean needed = !side.get(target);
        side.set(target);
        return needed;
    }

    public void framebufferWrite(int target, boolean readAlt) {
        // Iris attaches the side opposite the one selected for sampling by this pass.
        (readAlt ? main : alt).clear(target);
    }

    public void forgetAll() {
        main.clear();
        alt.clear();
    }

    public boolean hasKnownMipmaps() {
        return !main.isEmpty() || !alt.isEmpty();
    }
}
