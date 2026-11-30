package io.github.nomberonefrans.vizurium;

import com.mojang.renderpearl.backend.opengl.GlTexture;
import net.irisshaders.iris.pipeline.CompositeRenderer;
import net.irisshaders.iris.pipeline.FinalPassRenderer;
import net.irisshaders.iris.targets.RenderTargets;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL45C;
import org.lwjgl.system.MemoryUtil;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.function.Consumer;

/** Replays raster-only post processing on fixed color targets without advancing time or camera. */
final class PostReplay {
    private record Snapshot(int texture, int backup, int width, int height, int levels) {
        static Snapshot save(int texture) {
            int w = parameter(texture, 0, GL45C.GL_TEXTURE_WIDTH);
            int h = parameter(texture, 0, GL45C.GL_TEXTURE_HEIGHT);
            int levels = 1;
            while ((Math.max(w, h) >> levels) > 0 && parameter(texture, levels, GL45C.GL_TEXTURE_WIDTH) > 0) levels++;
            int backup = GL45C.glCreateTextures(GL45C.GL_TEXTURE_2D);
            GL45C.glTextureStorage2D(backup, levels, parameter(texture, 0, GL45C.GL_TEXTURE_INTERNAL_FORMAT), w, h);
            var snap = new Snapshot(texture, backup, w, h, levels);
            snap.copy(texture, backup);
            return snap;
        }

        void copy(int source, int destination) {
            for (int l = 0; l < levels; l++) {
                GL45C.glCopyImageSubData(source, GL45C.GL_TEXTURE_2D, l, 0, 0, 0,
                        destination, GL45C.GL_TEXTURE_2D, l, 0, 0, 0, Math.max(1, width >> l), Math.max(1, height >> l), 1);
            }
        }

        private static int parameter(int id, int level, int parameter) {
            return GL45C.glGetTextureLevelParameteri(id, level, parameter);
        }
    }

    static void verify(Minecraft mc, Object pipeline, Consumer<Boolean> toggle) throws Exception {
        var stages = new ArrayList<CompositeRenderer>();
        for (String name : List.of("beginRenderer", "prepareRenderer", "deferredRenderer", "compositeRenderer")) {
            stages.add((CompositeRenderer) FramePathBenchmark.field(pipeline, name).get(pipeline));
        }
        var last = (FinalPassRenderer) FramePathBenchmark.field(pipeline, "finalPassRenderer").get(pipeline);
        var targets = (RenderTargets) FramePathBenchmark.field(pipeline, "renderTargets").get(pipeline);
        var output = mc.gameRenderer.mainRenderTarget();
        int destination = ((GlTexture) output.getColorTexture()).glId();
        var snapshots = new ArrayList<Snapshot>();
        var bytes = MemoryUtil.memAlloc(Math.multiplyExact(Math.multiplyExact(output.width, output.height), 4));
        int pack = GL45C.glGetInteger(GL45C.GL_PIXEL_PACK_BUFFER_BINDING);
        int[] keys = {GL45C.GL_PACK_ALIGNMENT, GL45C.GL_PACK_ROW_LENGTH, GL45C.GL_PACK_SKIP_ROWS, GL45C.GL_PACK_SKIP_PIXELS};
        int[] old = new int[keys.length];
        for (int i = 0; i < keys.length; i++) old[i] = GL45C.glGetInteger(keys[i]);
        try {
            GL45C.glBindBuffer(GL45C.GL_PIXEL_PACK_BUFFER, 0);
            for (int i = 0; i < keys.length; i++) GL45C.glPixelStorei(keys[i], i == 0 ? 1 : 0);
            for (int i = 0; i < targets.getRenderTargetCount(); i++) {
                var target = targets.get(i);
                if (target == null) continue;
                snapshots.add(Snapshot.save(target.getMainTexture()));
                snapshots.add(Snapshot.save(target.getAltTexture()));
            }
            snapshots.add(Snapshot.save(destination));
            String reference = null;
            for (boolean enabled : new boolean[]{false, true}) {
                for (var snap : snapshots) snap.copy(snap.backup(), snap.texture());
                toggle.accept(enabled);
                for (var stage : stages) stage.renderAll();
                last.renderFinalPass();
                GL45C.glGetTextureImage(destination, 0, GL45C.GL_RGBA, GL45C.GL_UNSIGNED_BYTE, bytes);
                int error = GL45C.glGetError();
                if (error != GL45C.GL_NO_ERROR) throw new AssertionError("OpenGL replay error " + error);
                boolean varied = false;
                for (int i = 4; i < bytes.capacity(); i += 4) {
                    if (bytes.getInt(i) != bytes.getInt(0)) { varied = true; break; }
                }
                if (!varied) throw new AssertionError("Uniform replay image");
                var digest = MessageDigest.getInstance("SHA-256");
                digest.update(bytes.duplicate());
                String hash = HexFormat.of().formatHex(digest.digest());
                System.out.println("Vizurium RGBA8 replay direct=" + enabled + " SHA-256 " + hash);
                if (reference != null && !reference.equals(hash)) throw new AssertionError("RGBA8 output differs");
                reference = hash;
            }
        } finally {
            toggle.accept(true);
            for (var snap : snapshots) {
                snap.copy(snap.backup(), snap.texture());
                GL45C.glDeleteTextures(snap.backup());
            }
            for (int i = 0; i < keys.length; i++) GL45C.glPixelStorei(keys[i], old[i]);
            GL45C.glBindBuffer(GL45C.GL_PIXEL_PACK_BUFFER, pack);
            MemoryUtil.memFree(bytes);
        }
    }
}
