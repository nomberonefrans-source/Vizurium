package io.github.nomberonefrans.vizurium.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.nomberonefrans.vizurium.ShaderCaches;
import net.irisshaders.iris.helpers.StringPair;
import net.irisshaders.iris.shaderpack.preprocessor.JcppProcessor;
import org.spongepowered.asm.mixin.Mixin;

import java.util.ArrayList;

@Mixin(value = JcppProcessor.class, remap = false)
abstract class ShaderSourceCacheMixin {
    @WrapMethod(method = "glslPreprocessSource")
    private static String vizurium$preprocess(String source, Iterable<StringPair> environment, Operation<String> original) {
        if (ShaderCaches.disabled()) {
            return original.call(source, environment);
        }
        var defines = new ArrayList<StringPair>();
        environment.forEach(defines::add);
        return ShaderCaches.PREPROCESS.load(source, defines, () -> original.call(source, defines));
    }
}
