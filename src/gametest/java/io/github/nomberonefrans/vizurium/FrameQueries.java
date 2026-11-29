package io.github.nomberonefrans.vizurium;

import org.lwjgl.opengl.GL33C;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ObjLongConsumer;

/** Render-thread timestamps collected from the Iris methods that submit the frame. */
public final class FrameQueries implements AutoCloseable {
    private record Span(String path, int start, int stop) {}

    private static FrameQueries active;
    private final ArrayDeque<Span> open = new ArrayDeque<>();
    private final List<Span> spans = new ArrayList<>();

    FrameQueries() {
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
        for (var span : spans) {
            long stop = GL33C.glGetQueryObjectui64(span.stop(), GL33C.GL_QUERY_RESULT);
            long start = GL33C.glGetQueryObjectui64(span.start(), GL33C.GL_QUERY_RESULT);
            record.accept(span.path(), stop - start);
        }
    }

    @Override public void close() {
        active = null;
        for (var span : spans) {
            GL33C.glDeleteQueries(span.start());
            GL33C.glDeleteQueries(span.stop());
        }
    }
}
