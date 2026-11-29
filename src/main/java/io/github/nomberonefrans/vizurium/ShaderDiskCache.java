package io.github.nomberonefrans.vizurium;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/** Checksummed shader data shared safely between concurrent game instances. Large entries use a separate bounded set of slots. */
public final class ShaderDiskCache {
    public static final int MAX_BYTES = 512 * 1024;
    private final int entryLimit;
    private final Path directory;
    private final String namespace;

    public ShaderDiskCache(Path directory, String namespace) {
        this(directory, namespace, MAX_BYTES);
    }

    ShaderDiskCache(Path directory, String namespace, int entryLimit) {
        this.entryLimit = entryLimit;
        this.directory = directory;
        this.namespace = namespace;
    }

    public <T> T load(List<String> fields, Function<byte[], T> decode, Function<T, byte[]> encode, Supplier<T> compute) {
        MessageDigest digest = sha256();
        addField(digest, namespace);
        for (String field : fields) addField(digest, field);
        byte[] key = digest.digest();
        int slot = (Byte.toUnsignedInt(key[0]) << 1) | (Byte.toUnsignedInt(key[1]) >>> 7);
        Path path = directory.resolve(Integer.toString(slot, 16) + ".glslcache");
        T restored = read(path, key, MAX_BYTES, decode);
        if (restored != null) return restored;

        // Preserve the original 512 slots. Only program binaries use the extra 32 slots.
        Path largePath = null;
        if (entryLimit > MAX_BYTES) {
            largePath = directory.resolve("large").resolve(Integer.toString(slot >>> 4, 16) + ".glslcache");
            restored = read(largePath, key, entryLimit, decode);
            if (restored != null) return restored;
        }

        T result = compute.get();
        byte[] body = encode.apply(result);
        if (body != null && body.length <= entryLimit) {
            write(body.length <= MAX_BYTES ? path : largePath, key, body);
        }
        return result;
    }

    private static <T> T read(Path path, byte[] key, int limit, Function<byte[], T> decode) {
        try (var in = Files.newInputStream(path)) {
            if (!Arrays.equals(key, in.readNBytes(key.length))) return null;
            byte[] checksum = in.readNBytes(32);
            byte[] body = in.readNBytes(limit + 1);
            if (body.length > limit) return null;
            var digest = sha256();
            digest.update(key);
            if (Arrays.equals(checksum, digest.digest(body))) return decode.apply(body);
        } catch (IOException ignored) {
            // Missing or unreadable entry. Iris remains authoritative on a miss.
        }
        return null;
    }

    private static void write(Path path, byte[] key, byte[] body) {
        try {
            Files.createDirectories(path.getParent());
            Path temp = Files.createTempFile(path.getParent(), "write-", ".tmp");
            try {
                var digest = sha256();
                digest.update(key);
                try (var out = Files.newOutputStream(temp)) {
                    out.write(key);
                    out.write(digest.digest(body));
                    out.write(body);
                }
                Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (IOException ignored) {
            // On read-only disks or filesystems without atomic replacement, use the fresh result.
        }
    }

    private static void addField(MessageDigest digest, String field) {
        if (field == null) {
            digest.update(ByteBuffer.allocate(4).putInt(-1).array());
            return;
        }
        byte[] bytes = field.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array());
        digest.update(bytes);
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}
