package io.github.nomberonefrans.vizurium.mixin;

import com.google.common.collect.ImmutableSet;
import net.irisshaders.iris.gl.program.ProgramBuilder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = ProgramBuilder.class, remap = false)
public interface ProgramBuilderAccess {
    @Accessor("program") int vizurium$id();
    @Invoker("<init>")
    static ProgramBuilder vizurium$fromProgram(String name, int id, ImmutableSet<Integer> units) {
        throw new AssertionError();
    }
}
