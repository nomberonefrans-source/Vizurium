package io.github.nomberonefrans.vizurium.mixin;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.nomberonefrans.vizurium.ShaderCaches;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.pipeline.transform.PatchShaderType;
import net.irisshaders.iris.pipeline.transform.TransformPatcher;
import net.irisshaders.iris.pipeline.transform.parameter.ComputeParameters;
import net.irisshaders.iris.pipeline.transform.parameter.Parameters;
import net.irisshaders.iris.pipeline.transform.parameter.SodiumParameters;
import net.irisshaders.iris.pipeline.transform.parameter.TextureStageParameters;
import net.irisshaders.iris.pipeline.transform.parameter.VanillaParameters;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

@Mixin(value = TransformPatcher.class, remap = false)
abstract class TransformCacheMixin {
    @Unique private static final Gson vizurium$json = new GsonBuilder().serializeNulls().disableHtmlEscaping().create();
    @Unique private static final Type vizurium$stages = TypeToken.getParameterized(
            EnumMap.class, PatchShaderType.class, String.class).getType();

    // Rendering with an existing program never enters the transformer.
    @WrapMethod(method = "transformInternal")
    private static Map<PatchShaderType, String> vizurium$reuseTransform(String name,
            Map<PatchShaderType, String> inputs, Parameters params, Operation<Map<PatchShaderType, String>> original) {
        if (ShaderCaches.disabled() || Iris.getIrisConfig().areDebugOptionsEnabled()
                || (params.getClass() != TextureStageParameters.class && params.getClass() != ComputeParameters.class
                    && params.getClass() != VanillaParameters.class && params.getClass() != SodiumParameters.class)) {
            return original.call(name, inputs, params);
        }
        var key = new ArrayList<String>();
        key.add(name);
        key.add(params.getClass().getName());
        key.add(params.patch.name());
        // Include every geometry/layout switch consumed by the pinned Iris transformer.
        if (params instanceof VanillaParameters v) {
            var i = v.inputs;
            key.add(Arrays.toString(new boolean[]{v.isClouds(), v.isLines(), v.hasChunkOffset,
                    v.hasGeometry, v.hasTesselation, i.hasColor(), i.hasTex(), i.hasOverlay(), i.hasLight(),
                    i.hasNormal(), i.isNewLines(), i.isGlint(), i.isSpecialGlint(), i.isText(), i.isIE()}));
            key.add(Integer.toString(i.getEntityComponents()));
        }
        if (params instanceof SodiumParameters s) key.add(Boolean.toString(s.shadow));
        var alpha = params.getAlphaTest();
        key.add(Boolean.toString(alpha == AlphaTest.ALWAYS));
        key.add(alpha == null ? null : alpha.function().name());
        key.add(alpha == null ? null : Float.toHexString(alpha.reference()));
        key.add(params.getTextureStage().name());
        key.add(Boolean.toString(RenderSystem.getDevice().getDeviceInfo().isZZeroToOne()));
        for (var stage : PatchShaderType.values()) key.add(inputs.get(stage));
        key.add(Integer.toString(params.getTextureMap().size()));
        // Iris applies texture renames in iteration order, so retain that ordering in the key.
        params.getTextureMap().forEach((binding, replacement) -> {
            key.add(binding.first());
            key.add(binding.second().name());
            key.add(binding.third().name());
            key.add(replacement);
        });
        params.getTextureOverrides().stream().sorted().forEach(key::add);
        return ShaderCaches.TRANSFORM.load(key,
                bytes -> vizurium$json.fromJson(new String(bytes, StandardCharsets.UTF_8), vizurium$stages),
                result -> vizurium$json.toJson(result, vizurium$stages).getBytes(StandardCharsets.UTF_8),
                () -> original.call(name, inputs, params));
    }
}
