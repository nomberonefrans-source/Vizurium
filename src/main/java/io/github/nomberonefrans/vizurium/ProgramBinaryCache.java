package io.github.nomberonefrans.vizurium;

import com.google.common.collect.ImmutableSet;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.nomberonefrans.vizurium.mixin.ProgramBuilderAccess;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.GLDebug;
import net.irisshaders.iris.gl.program.ProgramBuilder;
import org.lwjgl.opengl.GL41C;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.KHRDebug;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.function.Supplier;

public final class ProgramBinaryCache {
    static final int MAX_ENTRY_BYTES = 8 * 1024 * 1024;

    private ProgramBinaryCache() {}

    public static boolean supported() {
        return !ShaderCaches.disabled() && !Iris.getIrisConfig().areDebugOptionsEnabled()
                && GL.getCapabilities().OpenGL41 && GL41C.glGetInteger(GL41C.GL_NUM_PROGRAM_BINARY_FORMATS) > 0;
    }

    public static ProgramBuilder load(String name, ImmutableSet<Integer> units, Supplier<ProgramBuilder> compile,
                                      String... stages) {
        RenderSystem.assertOnRenderThread();
        if (!supported()) return compile.get();
        long start = Boolean.getBoolean("vizurium.logProgramCache") ? System.nanoTime() : 0L;
        var fields = new ArrayList<>(Arrays.asList(stages));
        fields.add(name);
        fields.add(GL41C.glGetString(GL41C.GL_VENDOR));
        fields.add(GL41C.glGetString(GL41C.GL_RENDERER));
        fields.add(GL41C.glGetString(GL41C.GL_VERSION));
        fields.add(GL41C.glGetString(GL41C.GL_SHADING_LANGUAGE_VERSION));
        int[] formats = new int[GL41C.glGetInteger(GL41C.GL_NUM_PROGRAM_BINARY_FORMATS)];
        GL41C.glGetIntegerv(GL41C.GL_PROGRAM_BINARY_FORMATS, formats);
        fields.add(Arrays.toString(formats));
        return ShaderCaches.PROGRAM.load(fields, bytes -> restore(name, units, formats, bytes, start),
                builder -> save(((ProgramBuilderAccess) builder).vizurium$id()), compile);
    }

    private static ProgramBuilder restore(String name, ImmutableSet<Integer> units, int[] formats, byte[] bytes, long start) {
        if (bytes.length <= Integer.BYTES) return null;
        int format = ByteBuffer.wrap(bytes).getInt();
        if (Arrays.stream(formats).noneMatch(value -> value == format)) return null;
        var binary = MemoryUtil.memAlloc(bytes.length - Integer.BYTES);
        try {
            binary.put(bytes, Integer.BYTES, binary.capacity()).flip();
            int program = GL41C.glCreateProgram();
            GL41C.glProgramBinary(program, format, binary);
            if (GL41C.glGetProgrami(program, GL41C.GL_LINK_STATUS) == GL41C.GL_FALSE) {
                GL41C.glDeleteProgram(program);
                return null;
            }
            GLDebug.nameObject(KHRDebug.GL_PROGRAM, program, name);
            var builder = ProgramBuilderAccess.vizurium$fromProgram(name, program, units);
            if (start != 0L) LoggerFactory.getLogger("Vizurium").info("Restored linked program {} in {} us",
                    name, (System.nanoTime() - start) / 1000);
            return builder;
        } finally {
            MemoryUtil.memFree(binary);
        }
    }

    private static byte[] save(int program) {
        int size = GL41C.glGetProgrami(program, GL41C.GL_PROGRAM_BINARY_LENGTH);
        if (size <= 0 || size > MAX_ENTRY_BYTES - Integer.BYTES) return null;
        var binary = MemoryUtil.memAlloc(size);
        try {
            int[] actual = new int[1], format = new int[1];
            GL41C.glGetProgramBinary(program, actual, format, binary);
            if (actual[0] <= 0 || actual[0] > size) return null;
            byte[] bytes = new byte[Integer.BYTES + actual[0]];
            ByteBuffer.wrap(bytes).putInt(format[0]);
            binary.get(bytes, Integer.BYTES, actual[0]);
            return bytes;
        } finally {
            MemoryUtil.memFree(binary);
        }
    }
}
