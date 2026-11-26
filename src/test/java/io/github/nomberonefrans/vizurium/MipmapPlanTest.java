package io.github.nomberonefrans.vizurium;

import org.junit.Test;
import java.util.Arrays;
import java.util.Random;

import static org.junit.Assert.*;

public class MipmapPlanTest {
    @Test public void mainAndAltHaveIndependentLifetimes() {
        MipmapPlan plan = new MipmapPlan();
        assertTrue(plan.needsGeneration(1, false));
        assertTrue(plan.needsGeneration(1, true));
        plan.framebufferWrite(1, false);
        assertFalse(plan.needsGeneration(1, false));
        assertTrue(plan.needsGeneration(1, true));
        plan.framebufferWrite(1, true);
        assertTrue(plan.needsGeneration(1, false));
        assertFalse(plan.needsGeneration(1, true));
    }

    @Test public void unknownWritesAndNewStagesRequireFreshMips() {
        MipmapPlan plan = new MipmapPlan();
        plan.needsGeneration(0, false);
        plan.needsGeneration(19, true);
        plan.forgetAll();
        assertFalse(plan.hasKnownMipmaps());
        assertTrue(plan.needsGeneration(0, false));
        assertTrue(plan.needsGeneration(19, true));
        assertTrue(new MipmapPlan().needsGeneration(19, true));
    }

    @Test public void everySkippedRequestHasTheCurrentPhysicalTextureRevision() {
        Random random = new Random(263);
        int[] revision = new int[32];
        int[] mipRevision = new int[32];
        Arrays.fill(mipRevision, -1);
        MipmapPlan plan = new MipmapPlan();
        int skipped = 0;
        for (int step = 0; step < 100_000; step++) {
            int side = random.nextInt(revision.length);
            int target = side / 2;
            boolean alt = (side & 1) == 1;
            switch (random.nextInt(16)) {
                case 0 -> {
                    // An untracked shader can write either the base or the mip levels.
                    revision[side]++;
                    mipRevision[side] = -1;
                    plan.forgetAll();
                }
                case 1, 2, 3 -> {
                    revision[side ^ 1]++;
                    plan.framebufferWrite(target, alt);
                }
                default -> {
                    if (plan.needsGeneration(target, alt)) {
                        mipRevision[side] = revision[side];
                    } else {
                        assertEquals(revision[side], mipRevision[side]);
                        skipped++;
                    }
                }
            }
        }
        assertTrue(skipped > 0);
    }
}
