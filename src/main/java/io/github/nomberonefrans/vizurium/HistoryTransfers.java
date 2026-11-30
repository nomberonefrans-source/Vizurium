package io.github.nomberonefrans.vizurium;

import io.github.nomberonefrans.vizurium.mixin.HistorySwapAccess;
import net.irisshaders.iris.gl.framebuffer.GlFramebuffer;
import net.irisshaders.iris.targets.RenderTargets;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL43C;

import java.util.IdentityHashMap;
import java.util.List;

public final class HistoryTransfers {
    public record Copy(int source, int destination, int channelsBytes, boolean keepBindings) {
        public void transfer(int dx, int dy, int x, int y, int width, int height) {
            GL43C.glCopyImageSubData(source, GL43C.GL_TEXTURE_2D, 0, x, y, 0,
                    destination, GL43C.GL_TEXTURE_2D, 0, dx, dy, 0, width, height, 1);
        }
    }

    private HistoryTransfers() {}

    public static IdentityHashMap<GlFramebuffer, Copy> plan(List<?> passes, RenderTargets targets) {
        var result = new IdentityHashMap<GlFramebuffer, Copy>();
        if (!GL.getCapabilities().OpenGL43) return result;
        for (int i = 0; i < passes.size(); i++) {
            var pass = (HistorySwapAccess) passes.get(i);
            var target = targets.get(pass.vizurium$index());
            if (target == null) continue;
            // Raw copies and framebuffer reads agree for matching unsigned normalized linear formats.
            int bytes = switch (target.getInternalFormat()) {
                case R8 -> 1;
                case R16, RG8 -> 2;
                case RGB8 -> 3;
                case RG16, RGBA8 -> 4;
                case RGB16 -> 6;
                case RGBA16 -> 8;
                default -> 0;
            };
            var from = pass.vizurium$source();
            int source = from.getColorAttachment(0);
            int destination = pass.vizurium$destination();
            if (bytes != 0 && source == target.getAltTexture() && destination == target.getMainTexture()
                    && source != destination) {
                result.put(from, new Copy(source, destination, bytes, i == passes.size() - 1));
            }
        }
        return result;
    }
}
