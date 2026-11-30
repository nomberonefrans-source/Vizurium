package io.github.nomberonefrans.vizurium.mixin;

import net.irisshaders.iris.gl.framebuffer.GlFramebuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.irisshaders.iris.pipeline.FinalPassRenderer$SwapPass", remap = false)
public interface HistorySwapAccess {
    @Accessor("from") GlFramebuffer vizurium$source();
    @Accessor("target") int vizurium$index();
    @Accessor("targetTexture") int vizurium$destination();
}
