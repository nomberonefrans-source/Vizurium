package io.github.nomberonefrans.vizurium.mixin;

import com.google.common.collect.ImmutableSet;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.nomberonefrans.vizurium.ProgramBinaryCache;
import net.irisshaders.iris.gl.program.ProgramBuilder;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = ProgramBuilder.class, remap = false)
abstract class ProgramBinaryMixin {
    @WrapMethod(method = "begin")
    private static ProgramBuilder vizurium$graphics(String name, String vertex, String geometry, String fragment,
                                                    ImmutableSet<Integer> units, Operation<ProgramBuilder> compile) {
        return ProgramBinaryCache.load(name, units, () -> compile.call(name, vertex, geometry, fragment, units),
                "graphics", vertex, geometry, fragment);
    }

    @WrapMethod(method = "beginCompute")
    private static ProgramBuilder vizurium$compute(String name, String source, ImmutableSet<Integer> units,
                                                  Operation<ProgramBuilder> compile) {
        return ProgramBinaryCache.load(name, units, () -> compile.call(name, source, units), "compute", source);
    }
}
