package io.github.nomberonefrans.vizurium;

import net.irisshaders.iris.Iris;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL43C;

import java.lang.management.ManagementFactory;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

public final class FramePathBenchmark {
    private static boolean checking;
    private static long bytes;
    private static int calls;

    public static boolean checking() { return checking; }

    public static void verified(long copiedBytes) {
        bytes += copiedBytes;
        calls++;
    }

    static Field field(Object target, String name) throws ReflectiveOperationException {
        Field field = target.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static Consumer<Boolean> historyControl(Object pipeline) throws ReflectiveOperationException {
        Object renderer = field(pipeline, "finalPassRenderer").get(pipeline);
        Field transfers = field(renderer, "vizurium$transfers");
        var plan = (Map<?, ?>) transfers.get(renderer);
        if (plan == null) throw new AssertionError("Direct-copy plan was not initialized");
        return enabled -> {
            try {
                transfers.set(renderer, enabled ? plan : null);
            } catch (IllegalAccessException e) { throw new AssertionError(e); }
        };
    }

    private static Consumer<Boolean> switchControl(Object pipeline) throws ReflectiveOperationException {
        var controls = new ArrayList<Consumer<Boolean>>();
        for (String name : List.of("beginRenderer", "prepareRenderer", "deferredRenderer", "compositeRenderer")) {
            Object renderer = field(pipeline, name).get(pipeline);
            if (renderer == null) continue;
            Field direct = field(renderer, "vizurium$directSwitch");
            if (direct.getBoolean(renderer)) controls.add(enabled -> {
                try {
                    direct.setBoolean(renderer, enabled);
                } catch (IllegalAccessException e) { throw new AssertionError(e); }
            });
        }
        return enabled -> controls.forEach(toggle -> toggle.accept(enabled));
    }

    static void run(Minecraft mc, String packId, Path reports, int batch, int warmup) throws Exception {
        var pipeline = Iris.getPipelineManager().getPipelineNullable();
        boolean switches = Boolean.getBoolean("vizurium.profileSwitch");
        Consumer<Boolean> toggle = switches ? switchControl(pipeline) : historyControl(pipeline);
        int width = mc.gameRenderer.mainRenderTarget().width;
        int height = mc.gameRenderer.mainRenderTarget().height;
        if (width != Integer.getInteger("vizurium.profileWidth") || height != Integer.getInteger("vizurium.profileHeight"))
            throw new AssertionError("Unexpected framebuffer " + width + "x" + height);
        for (int i = 0; i < warmup; i++) mc.renderFrame(true);
        calls = 0;
        bytes = 0;
        try {
            checking = !switches;
            mc.renderFrame(true);
        } finally {
            checking = false;
        }
        if (!switches) System.out.println("Vizurium history verification: " + calls + " copies, " + bytes + " bytes");
        var rows = new ArrayList<String>();
        rows.add("pack,archive_sha256,preset_sha256,width,height,renderer,block,direct,eligible_copies,eligible_bytes,scope,frames,value");
        String info = packId + "," + width + "," + height + ",\"" + GL43C.glGetString(GL43C.GL_RENDERER).replace("\"", "\"\"") + "\",";
        System.out.println("Vizurium OpenGL " + GL43C.glGetString(GL43C.GL_VENDOR) + " / "
                + GL43C.glGetString(GL43C.GL_RENDERER) + " / " + GL43C.glGetString(GL43C.GL_VERSION));
        long referenceTime = 0;
        long directTime = 0;
        boolean reverse = Boolean.getBoolean("vizurium.profileReverse");
        try {
            for (int block = 0; block < 8; block++) {
                boolean enabled = (block % 4 == 1 || block % 4 == 2) != reverse;
                toggle.accept(enabled);
                String prefix = info + block + "," + enabled + "," + calls + "," + bytes + ",";
                GL43C.glFinish();
                long start = System.nanoTime();
                for (int i = 0; i < batch; i++) mc.renderFrame(true);
                GL43C.glFinish();
                long elapsed = System.nanoTime() - start;
                if (enabled) directTime += elapsed;
                else referenceTime += elapsed;
                rows.add(prefix + "batch," + batch + "," + elapsed);
                try (var queries = new FrameQueries()) {
                    var bean = ManagementFactory.getThreadMXBean();
                    long cpu = bean.isCurrentThreadCpuTimeSupported() && bean.isThreadCpuTimeEnabled()
                            ? bean.getCurrentThreadCpuTime() : -1;
                    mc.renderFrame(true);
                    if (cpu >= 0) rows.add(prefix + "render_thread_cpu,1," + (bean.getCurrentThreadCpuTime() - cpu));
                    GL43C.glFinish();
                    queries.results((name, ns) -> rows.add(prefix + name + ",1," + ns));
                    if (switches) rows.add(prefix + "program_zero_calls,1," + queries.zeroBindings());
                }
            }
        } finally {
            toggle.accept(true);
        }
        // Count the original raster workload on its own frame, outside both timing series.
        if (switches && GL.getCapabilities().GL_ARB_pipeline_statistics_query) {
            toggle.accept(false);
            try (var queries = new FrameQueries(true)) {
                mc.renderFrame(true);
                queries.fragmentCounts((name, count) -> rows.add(info + "-1,false,0,0,fragments/" + name + ",1," + count));
            } finally {
                toggle.accept(true);
            }
        }
        Files.createDirectories(reports);
        Path path = Files.createTempFile(reports, switches ? "switch-" : "history-", ".csv");
        Files.write(path, rows);
        System.out.printf(Locale.ROOT,
                "Vizurium %s, %d frames per mode: %.3f -> %.3f ms/frame, %+.2f%% throughput%n",
                switches ? "program switch" : "history copy", 4L * batch,
                referenceTime / (4e6 * batch), directTime / (4e6 * batch),
                100.0 * ((double) referenceTime / directTime - 1.0));
        System.out.println("Vizurium frame benchmark: " + path);
        if (switches && Boolean.getBoolean("vizurium.profileReplay")) {
            if (GL.getCapabilities().OpenGL45) PostReplay.verify(mc, pipeline, toggle);
            else System.out.println("Vizurium fixed-input replay requires OpenGL 4.5");
        }
    }
}
