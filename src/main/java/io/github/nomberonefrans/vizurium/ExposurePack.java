package io.github.nomberonefrans.vizurium;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;

/** MakeUp 9.6a reads the exposure history only at normalized (0.5, 0.5) in every preset. */
public interface ExposurePack {
    boolean vizurium$centerHistory();

    static boolean matches(Path root) {
        if (!"jar".equals(root.getFileSystem().provider().getScheme())
                || !Files.isRegularFile(root.resolve("common/glint_blocks_vertex.glsl"))) return false;
        try (var entries = Files.walk(root)) {
            var files = entries.filter(Files::isRegularFile).limit(345)
                    .sorted(Comparator.comparing(p -> root.relativize(p).toString())).toList();
            if (files.size() != 344) return false;
            var digest = MessageDigest.getInstance("SHA-256");
            int remaining = 724956;
            for (var file : files) {
                int size = Math.toIntExact(Files.size(file));
                if (size < 0 || size > remaining) return false;
                remaining -= size;
                byte[] name = root.relativize(file).toString().getBytes(StandardCharsets.UTF_8);
                digest.update(ByteBuffer.allocate(4).putInt(name.length).array());
                digest.update(name);
                digest.update(ByteBuffer.allocate(4).putInt(size).array());
                digest.update(Files.readAllBytes(file));
            }
            return remaining == 0 && HexFormat.of().formatHex(digest.digest())
                    .equals("f94ac40ee51cdd25bd2afb9ba074a3ef4d10b7489d2a258070e58b089e229fd5");
        } catch (IOException | UncheckedIOException | ArithmeticException e) {
            return false;
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}
