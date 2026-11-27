package io.github.nomberonefrans.vizurium;

import com.google.common.collect.ImmutableSet;
import net.irisshaders.iris.gl.program.ProgramBuilder;
import org.lwjgl.opengl.GL;

/** Test reflection on real linked and restored programs, including resources with arbitrary names. */
final class RasterResourceTest {
    static void run() {
        if (!GL.getCapabilities().OpenGL43) return;
        check("ordinary", "", "color = vec4(1);", true);
        check("image", "layout(rgba8, binding=0) uniform image2D customImage;",
                "color = imageLoad(customImage, ivec2(0));", false);
        check("storage", "layout(std430, binding=0) buffer MyBlock { uint number; };",
                "color = vec4(float(atomicAdd(number, 1u)));", false);
        check("counter", "layout(binding=0, offset=0) uniform atomic_uint counter;",
                "color = vec4(float(atomicCounterIncrement(counter)));", false);
    }

    private static void check(String name, String declarations, String body, boolean ordinary) {
        String vertex = "#version 430 core\nvoid main(){ gl_Position = vec4(0,0,0,1); }";
        String fragment = "#version 430 core\n" + declarations + "\nout vec4 color;\nvoid main(){" + body + "}";
        var program = ProgramBuilder.begin("vizurium_test_" + name, vertex, null, fragment, ImmutableSet.of()).build();
        try {
            if (RasterResources.plain(program) != ordinary) throw new AssertionError("Resource classification: " + name);
        } finally {
            program.destroy();
        }
    }
}
