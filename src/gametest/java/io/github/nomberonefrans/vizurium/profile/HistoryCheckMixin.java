package io.github.nomberonefrans.vizurium.profile;

import io.github.nomberonefrans.vizurium.FramePathBenchmark;
import io.github.nomberonefrans.vizurium.HistoryTransfers;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;

@Mixin(value = HistoryTransfers.Copy.class, remap = false)
abstract class HistoryCheckMixin {
    // Outside the timed batches, compare the entire destination against Iris's original copy
    // from the same attachment. Preserve pixel-pack, framebuffer and texture bindings.
    @Inject(method = "transfer", at = @At("RETURN"))
    private void vizurium$verify(int dx, int dy, int x, int y, int width, int height, CallbackInfo ci) {
        if (!FramePathBenchmark.checking()) return;
        var copy = (HistoryTransfers.Copy) (Object) this;
        int read = GL43C.glGetInteger(GL43C.GL_READ_FRAMEBUFFER_BINDING);
        int binding = GL43C.glGetInteger(GL43C.GL_TEXTURE_BINDING_2D);
        int pbo = GL43C.glGetInteger(GL43C.GL_PIXEL_PACK_BUFFER_BINDING);
        int[] parameters = {GL43C.GL_PACK_ALIGNMENT, GL43C.GL_PACK_ROW_LENGTH, GL43C.GL_PACK_SKIP_PIXELS, GL43C.GL_PACK_SKIP_ROWS};
        int[] previous = new int[parameters.length];
        for (int i = 0; i < parameters.length; i++) previous[i] = GL43C.glGetInteger(parameters[i]);
        int fb = GL43C.glGenFramebuffers();
        GL43C.glBindTexture(GL43C.GL_TEXTURE_2D, copy.destination());
        int w = GL43C.glGetTexLevelParameteri(GL43C.GL_TEXTURE_2D, 0, GL43C.GL_TEXTURE_WIDTH);
        int h = GL43C.glGetTexLevelParameteri(GL43C.GL_TEXTURE_2D, 0, GL43C.GL_TEXTURE_HEIGHT);
        int size = Math.multiplyExact(Math.multiplyExact(w, h), 8);
        ByteBuffer direct = MemoryUtil.memAlloc(size);
        ByteBuffer legacy = MemoryUtil.memAlloc(size);
        try {
            GL43C.glBindBuffer(GL43C.GL_PIXEL_PACK_BUFFER, 0);
            for (int i = 0; i < parameters.length; i++) GL43C.glPixelStorei(parameters[i], i == 0 ? 1 : 0);
            GL43C.glGetTexImage(GL43C.GL_TEXTURE_2D, 0, GL43C.GL_RGBA, GL43C.GL_UNSIGNED_SHORT, direct);
            GL43C.glBindFramebuffer(GL43C.GL_READ_FRAMEBUFFER, fb);
            GL43C.glFramebufferTexture2D(GL43C.GL_READ_FRAMEBUFFER, GL43C.GL_COLOR_ATTACHMENT0, GL43C.GL_TEXTURE_2D, copy.source(), 0);
            GL43C.glReadBuffer(GL43C.GL_COLOR_ATTACHMENT0);
            if (GL43C.glCheckFramebufferStatus(GL43C.GL_READ_FRAMEBUFFER) != GL43C.GL_FRAMEBUFFER_COMPLETE)
                throw new AssertionError("Incomplete history reference framebuffer");
            GL43C.glCopyTexSubImage2D(GL43C.GL_TEXTURE_2D, 0, dx, dy, x, y, width, height);
            GL43C.glGetTexImage(GL43C.GL_TEXTURE_2D, 0, GL43C.GL_RGBA, GL43C.GL_UNSIGNED_SHORT, legacy);
            int error = GL43C.glGetError();
            if (error != GL43C.GL_NO_ERROR) throw new AssertionError("OpenGL history check error " + error);
            if (direct.mismatch(legacy) != -1) throw new AssertionError("History differs from Iris");
            FramePathBenchmark.verified((long) width * height * copy.channelsBytes());
        } finally {
            MemoryUtil.memFree(direct);
            MemoryUtil.memFree(legacy);
            GL43C.glBindFramebuffer(GL43C.GL_READ_FRAMEBUFFER, read);
            GL43C.glDeleteFramebuffers(fb);
            GL43C.glBindTexture(GL43C.GL_TEXTURE_2D, binding);
            for (int i = 0; i < parameters.length; i++) GL43C.glPixelStorei(parameters[i], previous[i]);
            GL43C.glBindBuffer(GL43C.GL_PIXEL_PACK_BUFFER, pbo);
        }
    }
}
