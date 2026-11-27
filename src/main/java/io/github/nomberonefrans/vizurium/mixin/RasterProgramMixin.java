package io.github.nomberonefrans.vizurium.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import io.github.nomberonefrans.vizurium.RasterProgram;
import net.irisshaders.iris.gl.program.Program;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = Program.class, remap = false)
abstract class RasterProgramMixin implements RasterProgram {
    @Unique private boolean vizurium$plain;
    @Unique private boolean vizurium$omitBarrier;

    public void vizurium$setPlainRaster(boolean plain) { vizurium$plain = plain; }
    public boolean vizurium$isPlainRaster() { return vizurium$plain; }
    public void vizurium$setOmitBarrier(boolean omit) { vizurium$omitBarrier = omit; }

    @WrapWithCondition(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/irisshaders/iris/gl/IrisRenderSystem;memoryBarrier(I)V"))
    private boolean vizurium$needsBarrier(int bits) { return !vizurium$omitBarrier; }
}
