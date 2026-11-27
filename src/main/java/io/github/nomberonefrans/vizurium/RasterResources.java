package io.github.nomberonefrans.vizurium;

import net.irisshaders.iris.gl.program.Program;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;

import java.util.Set;
import java.util.regex.Pattern;

public final class RasterResources {
    // Exclude extension mechanisms that may access memory through addresses/handles invisible to reflection.
    private static final Set<String> ORDINARY_EXTENSIONS = Set.of("GL_ARB_shader_texture_lod",
            "GL_ARB_gpu_shader5", "GL_EXT_gpu_shader4", "GL_ARB_shading_language_420pack",
            "GL_ARB_explicit_attrib_location", "GL_ARB_texture_gather", "GL_ARB_texture_query_lod",
            "GL_ARB_texture_query_levels", "GL_ARB_derivative_control", "GL_ARB_separate_shader_objects");
    private static final Pattern EXTENSION = Pattern.compile("#\\h*extension\\h+(\\w+)\\h*:\\h*(\\w+)");

    private RasterResources() {}

    public static boolean knownExtensions(String glsl) {
        if (glsl == null) return true;
        // Transformed sources normally have canonical directives. Defer unusual line splicing to Iris.
        if (glsl.indexOf('\\') >= 0) return false;
        if (!glsl.contains("extension")) return true;
        var directives = EXTENSION.matcher(glsl);
        int offset = 0;
        while (directives.find()) {
            if (glsl.substring(offset, directives.start()).contains("extension")) return false;
            if (!"disable".equals(directives.group(2)) && !ORDINARY_EXTENSIONS.contains(directives.group(1))) return false;
            offset = directives.end();
        }
        return glsl.indexOf("extension", offset) < 0;
    }

    public static boolean hasImages(Program shader) {
        if (shader.getActiveImages() > 0) return true;
        int id = shader.getProgramId();
        int count = GL20C.glGetProgrami(id, GL20C.GL_ACTIVE_UNIFORMS);
        if (count == 0) return false;
        int[] indices = new int[count];
        int[] types = new int[count];
        for (int i = 0; i < count; i++) indices[i] = i;
        GL31C.glGetActiveUniformsiv(id, indices, GL31C.GL_UNIFORM_TYPE, types);
        for (int type : types) {
            if (type >= GL42C.GL_IMAGE_1D && type <= GL42C.GL_UNSIGNED_INT_IMAGE_2D_MULTISAMPLE_ARRAY) return true;
        }
        return false;
    }

    public static boolean plain(Program program) {
        int id = program.getProgramId();
        return GL43C.glGetProgramInterfacei(id, GL43C.GL_SHADER_STORAGE_BLOCK, GL43C.GL_ACTIVE_RESOURCES) == 0
                && GL42C.glGetProgrami(id, GL42C.GL_ACTIVE_ATOMIC_COUNTER_BUFFERS) == 0 && !hasImages(program);
    }
}
