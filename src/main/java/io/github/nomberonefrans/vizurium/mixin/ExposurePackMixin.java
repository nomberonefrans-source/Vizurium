package io.github.nomberonefrans.vizurium.mixin;

import com.google.common.collect.ImmutableList;
import io.github.nomberonefrans.vizurium.ExposurePack;
import net.irisshaders.iris.helpers.StringPair;
import net.irisshaders.iris.shaderpack.ShaderPack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.file.Path;
import java.util.Map;

@Mixin(value = ShaderPack.class, remap = false)
abstract class ExposurePackMixin implements ExposurePack {
    @Unique private boolean vizurium$verified;

    @Inject(method = "<init>(Ljava/nio/file/Path;Ljava/util/Map;Lcom/google/common/collect/ImmutableList;Z)V", at = @At("RETURN"))
    private void vizurium$identify(Path root, Map<String, String> options, ImmutableList<StringPair> defines,
                                   boolean zip, CallbackInfo ci) {
        vizurium$verified = zip && !Boolean.getBoolean("vizurium.disable")
                && !Boolean.getBoolean("vizurium.disableTargetPruning") && ExposurePack.matches(root);
    }

    public boolean vizurium$centerHistory() { return vizurium$verified; }
}
