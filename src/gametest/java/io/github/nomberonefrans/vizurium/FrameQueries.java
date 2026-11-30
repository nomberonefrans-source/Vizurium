package io.github.nomberonefrans.vizurium;

import org.lwjgl.opengl.ARBPipelineStatisticsQuery;
import org.lwjgl.opengl.GL33C;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.ObjLongConsumer;

/** Render-thread timestamps collected from the Iris methods that submit the frame. */
public final class FrameQueries implements AutoCloseable {
    private record Span(String path, int start, int stop) {}

    private static FrameQueries active;
    private final ArrayDeque<Span> open = new ArrayDeque<>();
    private final List<Span> spans = new ArrayList<>();

    private final LinkedHashMap<String, Long> wallTimes = new LinkedHashMap<>();
    private int unbinds;
    private final boolean countFragments;
    private final LinkedHashMap<Integer, String> draws = new LinkedHashMap<>();
    private boolean countingDraw;

    public static void beginDraw() {
        if (active == null || !active.countFragments || active.open.isEmpty()) return;
        int target = ARBPipelineStatisticsQuery.GL_FRAGMENT_SHADER_INVOCATIONS_ARB;
        if (GL33C.glGetQueryi(target, GL33C.GL_CURRENT_QUERY) != 0) return;
        int id = GL33C.glGenQueries();
        active.draws.put(id, active.open.peek().path());
        GL33C.glBeginQuery(target, id);
        active.countingDraw = true;
    }

    public static void endDraw() {
        if (active == null || !active.countingDraw) return;
        GL33C.glEndQuery(ARBPipelineStatisticsQuery.GL_FRAGMENT_SHADER_INVOCATIONS_ARB);
        active.countingDraw = false;
    }

    void fragmentCounts(ObjLongConsumer<String> record) {
        draws.forEach((id, name) -> record.accept(name, GL33C.glGetQueryObjectui64(id, GL33C.GL_QUERY_RESULT)));
    }

    public static long wallStart() {
        return active == null ? 0 : System.nanoTime();
    }

    public static void wallEnd(String name, long start) {
        if (active != null && start != 0) active.wallTimes.merge(name, System.nanoTime() - start, Long::sum);
    }

    public static void programBinding(int id) {
        if (active != null && id == 0) active.unbinds++;
    }

    int zeroBindings() { return unbinds; }

    FrameQueries() { this(false); }

    FrameQueries(boolean countFragments) {
        this.countFragments = countFragments;
        if (active != null) throw new IllegalStateException("Frame capture already active");
        active = this;
    }

    public static void begin(String name) {
        if (active == null) return;
        String path = active.open.isEmpty() ? name : active.open.peek().path() + "/" + name;
        var span = new Span(path, GL33C.glGenQueries(), GL33C.glGenQueries());
        active.spans.add(span);
        active.open.push(span);
        GL33C.glQueryCounter(span.start(), GL33C.GL_TIMESTAMP);
    }

    public static void end() {
        if (active != null) GL33C.glQueryCounter(active.open.pop().stop(), GL33C.GL_TIMESTAMP);
    }

    void results(ObjLongConsumer<String> record) {
        if (!open.isEmpty() || spans.stream().noneMatch(s -> s.path().equals("final"))) {
            throw new IllegalStateException("Missing or incomplete Iris frame");
        }
        wallTimes.forEach(record::accept);
        for (var span : spans) {
            long stop = GL33C.glGetQueryObjectui64(span.stop(), GL33C.GL_QUERY_RESULT);
            long start = GL33C.glGetQueryObjectui64(span.start(), GL33C.GL_QUERY_RESULT);
            record.accept(span.path(), stop - start);
        }
    }

    @Override public void close() {
        endDraw();
        active = null;
        draws.keySet().forEach(GL33C::glDeleteQueries);
        for (var span : spans) {
            GL33C.glDeleteQueries(span.start());
            GL33C.glDeleteQueries(span.stop());
        }
    }
}
