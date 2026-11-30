package io.github.nomberonefrans.vizurium;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.opengl.GL33C;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;

public final class LiveBenchmark implements ClientModInitializer {
    private static final int WARMUP = 12;
    private static final int DIAGNOSTIC_FRAMES = 6;
    private static Capture active;

    @Override public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) ->
                dispatcher.register(ClientCommands.literal("vizurium").then(ClientCommands.literal("bench")
                        .executes(command -> start(command.getSource(), 120))
                        .then(ClientCommands.argument("frames", IntegerArgumentType.integer(8, 600))
                                .executes(command -> start(command.getSource(), IntegerArgumentType.getInteger(command, "frames"))))
                        .then(ClientCommands.literal("cancel").executes(command -> {
                            if (active != null) stop("Замер отменён.");
                            return 1;
                        })))));
    }

    private static int start(FabricClientCommandSource source, int frames) {
        if (active != null) {
            source.sendError(Component.literal("Замер уже идёт. Для остановки используй /vizurium bench cancel."));
            return 0;
        }
        if (source.getClient().level == null || !IrisApi.getInstance().isShaderPackInUse()) {
            source.sendError(Component.literal("Для замера войди в мир и включи шейдерпак Iris."));
            return 0;
        }
        active = new Capture(source, frames);
        source.sendFeedback(Component.literal("Vizurium измеряет кадры. Закрой чат и оставь камеру на месте."));
        return 1;
    }

    public static void frame(Minecraft mc) {
        if (active == null) return;
        if (mc.level != active.world || Iris.getPipelineManager().getPipelineNullable() != active.pipeline
                || mc.gameRenderer.mainRenderTarget().width != active.width
                || mc.gameRenderer.mainRenderTarget().height != active.height) {
            stop("Мир, шейдерпак или разрешение изменились. Запусти замер заново.");
            return;
        }
        if (mc.gui.screen() != null) {
            if (active.warmup == WARMUP) return;
            stop("Меню открылось во время замера. Запусти замер заново.");
            return;
        }
        try {
            active.advance();
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger("Vizurium").warn("Could not save frame benchmark", e);
            stop("Не удалось завершить замер. Подробности в latest.log.");
        }
    }

    public static boolean sampling() { return active != null && active.sampling; }

    public static void begin(String stage) {
        if (!sampling()) return;
        var span = new Span(stage, active.diagnosticIndex, GL33C.glGenQueries(), GL33C.glGenQueries());
        active.open.push(span);
        active.spans.add(span);
        GL33C.glQueryCounter(span.begin, GL33C.GL_TIMESTAMP);
    }

    public static void end() {
        if (sampling()) {
            active.lastQuery = active.open.pop().end;
            GL33C.glQueryCounter(active.lastQuery, GL33C.GL_TIMESTAMP);
        }
    }

    public static long waitStart() { return sampling() ? System.nanoTime() : 0; }

    public static void waitEnd(long start) {
        if (sampling() && start != 0) active.waitNs[active.diagnosticIndex - 1] += System.nanoTime() - start;
    }

    private static void stop(String message) {
        var capture = active;
        active = null;
        for (var span : capture.spans) {
            GL33C.glDeleteQueries(span.begin);
            GL33C.glDeleteQueries(span.end);
        }
        capture.source.sendFeedback(Component.literal(message));
    }

    private record Span(String stage, int sample, int begin, int end) {}

    private static final class Capture {
        final FabricClientCommandSource source;
        final Object world;
        final Object pipeline;
        final int width, height;
        final String pack;
        final boolean timers;
        final long[] durations;
        final long[] waitNs = new long[DIAGNOSTIC_FRAMES];
        final ArrayList<Span> spans = new ArrayList<>();
        final ArrayDeque<Span> open = new ArrayDeque<>();
        int warmup = WARMUP;
        int measured, diagnosticIndex, pendingFrames, lastQuery;
        boolean sampling;
        long last;

        Capture(FabricClientCommandSource source, int frames) {
            this.source = source;
            var mc = source.getClient();
            world = mc.level;
            pipeline = Iris.getPipelineManager().getPipelineNullable();
            width = mc.gameRenderer.mainRenderTarget().width;
            height = mc.gameRenderer.mainRenderTarget().height;
            pack = Iris.getCurrentPackName();
            timers = GL33C.glGetQueryi(GL33C.GL_TIMESTAMP, GL33C.GL_QUERY_COUNTER_BITS) > 0;
            durations = new long[frames];
        }

        void advance() throws IOException {
            long now = System.nanoTime();
            if (warmup > 0) {
                warmup--;
                last = now;
                return;
            }
            sampling = false;
            if (measured < durations.length) {
                durations[measured++] = now - last;
                last = now;
                if (measured < durations.length) return;
            }
            if (timers && diagnosticIndex < DIAGNOSTIC_FRAMES) {
                diagnosticIndex++;
                sampling = true;
                return;
            }
            // Never wait on a fence. The latest time marker completes after every preceding marker.
            if (lastQuery != 0 && GL33C.glGetQueryObjecti(lastQuery, GL33C.GL_QUERY_RESULT_AVAILABLE) == 0) {
                if (++pendingFrames < 240) return;
                stop("Драйвер не вернул GPU-таймеры за 240 кадров. Повтори замер.");
                return;
            }
            save();
        }

        void save() throws IOException {
            var mc = source.getClient();
            var rows = new ArrayList<String>();
            rows.add("pack,width,height,vendor,renderer,driver,vsync,fps_limit,direct_program_switch,direct_history,sample,scope,ns");
            String prefix = quote(pack) + "," + width + "," + height + "," + quote(GL33C.glGetString(GL33C.GL_VENDOR))
                    + "," + quote(GL33C.glGetString(GL33C.GL_RENDERER)) + "," + quote(GL33C.glGetString(GL33C.GL_VERSION))
                    + "," + mc.options.enableVsync().get() + "," + mc.options.framerateLimit().get()
                    + "," + Boolean.getBoolean("vizurium.directProgramSwitch") + "," + Boolean.getBoolean("vizurium.directHistory") + ",";
            for (int i = 0; i < durations.length; i++) rows.add(prefix + i + ",frame," + durations[i]);
            for (int i = 0; i < diagnosticIndex; i++) rows.add(prefix + (i + 1) + ",fence_wait_wall," + waitNs[i]);
            var sums = new LinkedHashMap<String, Long>();
            for (var span : spans) {
                long ns = GL33C.glGetQueryObjectui64(span.end, GL33C.GL_QUERY_RESULT)
                        - GL33C.glGetQueryObjectui64(span.begin, GL33C.GL_QUERY_RESULT);
                rows.add(prefix + span.sample + "," + quote(span.stage) + "," + ns);
                sums.merge(span.stage, ns, Long::sum);
            }
            Path folder = FabricLoader.getInstance().getGameDir().resolve("vizurium-benchmarks");
            Files.createDirectories(folder);
            Path file = Files.createTempFile(folder, "frames-", ".csv");
            Files.write(file, rows);
            LoggerFactory.getLogger("Vizurium").info("Frame benchmark saved to {}", file);
            var sorted = durations.clone();
            Arrays.sort(sorted);
            double mean = Arrays.stream(durations).average().orElseThrow();
            double p95 = sorted[(int) Math.ceil(0.95 * sorted.length) - 1] / 1e6;
            String slowest = sums.entrySet().stream().max(java.util.Map.Entry.comparingByValue())
                    .map(e -> String.format(Locale.ROOT, " Самый долгий из замеренных этапов — %s, %.2f мс.",
                            e.getKey(), e.getValue() / (1e6 * DIAGNOSTIC_FRAMES))).orElse("");
            stop(String.format(Locale.ROOT, "Vizurium %.1f FPS, %.2f мс/кадр, p95 %.2f мс.%s Отчёт в vizurium-benchmarks/%s",
                    1e9 / mean, mean / 1e6, p95, slowest, file.getFileName()));
        }
    }

    private static String quote(String s) { return "\"" + s.replace("\"", "\"\"") + "\""; }
}
