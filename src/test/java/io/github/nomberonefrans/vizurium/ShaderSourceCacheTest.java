package io.github.nomberonefrans.vizurium;

import net.irisshaders.iris.helpers.StringPair;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import static org.junit.Assert.*;

public class ShaderSourceCacheTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private static final List<StringPair> DEFINES = List.of(new StringPair("SUN", "1"));

    @Test public void diskHitSurvivesNewInstanceButInputsInvalidate() throws Exception {
        Path dir = temp.newFolder().toPath();
        var cache = new ShaderSourceCache(dir, "iris-A");
        assertEquals("first", cache.load("source", DEFINES, () -> "first"));
        var reopened = new ShaderSourceCache(dir, "iris-A");
        assertEquals("first", reopened.load("source", DEFINES, () -> { throw new AssertionError(); }));
        assertEquals("changed", reopened.load("new source", DEFINES, () -> "changed"));
        assertEquals("new preset", reopened.load("source", List.of(), () -> "new preset"));
        assertEquals("new Iris", new ShaderSourceCache(dir, "iris-B").load("source", DEFINES, () -> "new Iris"));
    }

    @Test public void corruptionAndUnwritableDirectoryFallBack() throws Exception {
        Path dir = temp.newFolder().toPath();
        var cache = new ShaderSourceCache(dir, "v1");
        cache.load("s", DEFINES, () -> "old");
        try (var paths = Files.list(dir)) {
            Path path = paths.findFirst().orElseThrow();
            byte[] bytes = Files.readAllBytes(path);
            bytes[bytes.length - 1] ^= 1;
            Files.write(path, bytes);
        }
        assertEquals("repaired", cache.load("s", DEFINES, () -> "repaired"));
        var unavailable = new ShaderSourceCache(temp.newFile().toPath(), "v1");
        assertEquals("fresh", unavailable.load("s", DEFINES, () -> "fresh"));
    }

    @Test public void rejectedProgramRecompilesAndReplacesTheEntry() throws Exception {
        var disk = new ShaderDiskCache(temp.newFolder().toPath(), "driver");
        var fields = List.of("composite", "source");
        disk.load(fields, bytes -> bytes, bytes -> bytes, () -> new byte[]{1});
        assertArrayEquals(new byte[]{2}, disk.load(fields, bytes -> null, bytes -> bytes, () -> new byte[]{2}));
        assertArrayEquals(new byte[]{2}, disk.load(fields, bytes -> bytes, bytes -> bytes, () -> { throw new AssertionError(); }));
    }

    @Test public void concurrentWritersPublishCompleteEntries() throws Exception {
        var cache = new ShaderSourceCache(temp.newFolder().toPath(), "v1");
        String source = "shader".repeat(65536);
        try (var pool = Executors.newFixedThreadPool(4)) {
            var results = IntStream.range(0, 16)
                    .mapToObj(i -> pool.submit(() -> cache.load("s", DEFINES, () -> source))).toList();
            for (Future<String> result : results) assertEquals(source, result.get());
        }
        assertEquals(source, cache.load("s", DEFINES, () -> { throw new AssertionError(); }));
    }
}
