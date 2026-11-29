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

    @Test public void largeProgramsSurviveRestartAndRespectSizeLimits() throws Exception {
        Path dir = temp.newFolder().toPath();
        var fields = List.of("graphics", "source");
        int limit = ProgramBinaryCache.MAX_ENTRY_BYTES;
        byte[] binary = new byte[limit];
        binary[binary.length - 1] = 42;
        var cache = new ShaderDiskCache(dir, "driver", limit);
        cache.load(fields, bytes -> bytes, bytes -> bytes, () -> binary);
        var reopened = new ShaderDiskCache(dir, "driver", limit);
        assertArrayEquals(binary, reopened.load(fields, bytes -> bytes, bytes -> bytes,
                () -> { throw new AssertionError("large program recompiled"); }));
        assertTrue(Files.isDirectory(dir.resolve("large")));

        var other = List.of("compute", "different source");
        reopened.load(other, bytes -> bytes, bytes -> bytes, () -> new byte[limit + 1]);
        assertArrayEquals(new byte[]{7}, reopened.load(other, bytes -> bytes, bytes -> bytes, () -> new byte[]{7}));
    }

    @Test public void programCacheReusesOriginalSmallFilesAndRepairsDamagedLargeOnes() throws Exception {
        Path dir = temp.newFolder().toPath();
        var fields = List.of("old program");
        new ShaderDiskCache(dir, "driver").load(fields, bytes -> bytes, bytes -> bytes, () -> new byte[]{5});
        var cache = new ShaderDiskCache(dir, "driver", ProgramBinaryCache.MAX_ENTRY_BYTES);
        assertArrayEquals(new byte[]{5}, cache.load(fields, bytes -> bytes, bytes -> bytes,
                () -> { throw new AssertionError("small program recompiled"); }));
        assertFalse(Files.exists(dir.resolve("large")));

        var largeFields = List.of("large program");
        byte[] binary = new byte[ShaderDiskCache.MAX_BYTES + 1];
        cache.load(largeFields, bytes -> bytes, bytes -> bytes, () -> binary);
        try (var paths = Files.list(dir.resolve("large"))) {
            Files.write(paths.findFirst().orElseThrow(), new byte[]{1});
        }
        binary[0] = 11;
        cache.load(largeFields, bytes -> { throw new AssertionError("decoded damaged file"); },
                bytes -> bytes, () -> binary);
        assertArrayEquals(binary, cache.load(largeFields, bytes -> bytes, bytes -> bytes,
                () -> { throw new AssertionError("repaired program recompiled"); }));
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
