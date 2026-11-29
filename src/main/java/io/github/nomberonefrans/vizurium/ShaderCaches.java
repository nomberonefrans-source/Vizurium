package io.github.nomberonefrans.vizurium;

import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;
import java.util.stream.Collectors;

public final class ShaderCaches {
    private static final Path DIRECTORY = FabricLoader.getInstance().getGameDir().resolve("vizurium-cache");
    private static final String NAMESPACE = FabricLoader.getInstance().getAllMods().stream()
            .map(mod -> mod.getMetadata().getId() + "=" + mod.getMetadata().getVersion().getFriendlyString())
            .sorted().collect(Collectors.joining("\n"));

    public static final ShaderSourceCache PREPROCESS = new ShaderSourceCache(DIRECTORY.resolve("glsl-v1"), NAMESPACE);
    public static final ShaderDiskCache TRANSFORM = new ShaderDiskCache(DIRECTORY.resolve("transform-v1"), NAMESPACE);

    public static final ShaderDiskCache PROGRAM = new ShaderDiskCache(DIRECTORY.resolve("program-v1"), NAMESPACE,
            ProgramBinaryCache.MAX_ENTRY_BYTES);

    private ShaderCaches() {}

    public static boolean disabled() {
        return Boolean.getBoolean("vizurium.disable") || Boolean.getBoolean("vizurium.disableShaderCache");
    }
}
