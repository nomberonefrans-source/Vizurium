package io.github.nomberonefrans.vizurium.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.github.nomberonefrans.vizurium.BslTaa;
import net.irisshaders.iris.shaderpack.include.IncludeGraph;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.nio.file.Path;

@Mixin(value = IncludeGraph.class, remap = false)
abstract class BslTaaMixin {
    @ModifyReturnValue(method = "readFile", at = @At("RETURN"))
    private static String vizurium$deferTaaBlur(String source, Path path) {
        return BslTaa.transform(path, source);
    }
}
