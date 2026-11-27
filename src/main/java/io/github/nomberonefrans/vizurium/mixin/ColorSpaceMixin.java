package io.github.nomberonefrans.vizurium.mixin;

import net.irisshaders.iris.pathways.colorspace.ColorSpace;
import net.irisshaders.iris.pathways.colorspace.ColorSpaceFragmentConverter;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ColorSpaceFragmentConverter.class, remap = false)
abstract class ColorSpaceMixin {
    // Iris has just released the previous program/FBO and recorded the new dimensions and mode.
    // Its process() returns immediately in sRGB, so it never reads any of the following allocations.
    @Inject(method = "rebuildProgram", cancellable = true, at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/irisshaders/iris/pathways/colorspace/ColorSpaceFragmentConverter;colorSpace:Lnet/irisshaders/iris/pathways/colorspace/ColorSpace;",
            shift = At.Shift.AFTER))
    private void vizurium$skipIdentityConverter(int width, int height, ColorSpace mode, CallbackInfo ci) {
        if (mode == ColorSpace.SRGB && !Boolean.getBoolean("vizurium.disable")
                && !Boolean.getBoolean("vizurium.disableTargetPruning")) ci.cancel();
    }
}
