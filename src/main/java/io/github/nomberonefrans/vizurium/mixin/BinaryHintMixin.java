package io.github.nomberonefrans.vizurium.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.nomberonefrans.vizurium.ProgramBinaryCache;
import net.irisshaders.iris.gl.shader.ProgramCreator;
import org.lwjgl.opengl.GL41C;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ProgramCreator.class, remap = false)
abstract class BinaryHintMixin {
    @ModifyExpressionValue(method = "create", at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/backend/opengl/GlStateManager;glCreateProgram()I"))
    private static int vizurium$requestBinary(int program) {
        if (ProgramBinaryCache.supported())
            GL41C.glProgramParameteri(program, GL41C.GL_PROGRAM_BINARY_RETRIEVABLE_HINT, GL41C.GL_TRUE);
        return program;
    }
}
