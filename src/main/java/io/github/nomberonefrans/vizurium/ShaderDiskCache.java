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

/** Checksummed shader data shared safely between concurrent game instances. Direct-mapped slots bound retained data to 256 MiB. */
public final class ShaderDiskCache {
    public static final int MAX_BYTES = 512 * 1024;
    private static final int HEADER = 64;
    private final Path directory;
    private final String namespace;

    public ShaderDiskCache(Path directory, String namespace) {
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
        try (var in = Files.newInputStream(path)) {
            byte[] entry = in.readNBytes(MAX_BYTES + HEADER + 1);
            if (entry.length >= HEADER && entry.length <= MAX_BYTES + HEADER
                    && Arrays.equals(entry, 0, 32, key, 0, 32)) {
                digest.update(key);
                digest.update(entry, HEADER, entry.length - HEADER);
                if (Arrays.equals(entry, 32, HEADER, digest.digest(), 0, 32)) {
                    T restored = decode.apply(Arrays.copyOfRange(entry, HEADER, entry.length));
                    if (restored != null) return restored;
                }
            }
        } catch (IOException ignored) {
            // Missing or unreadable entry. Iris remains authoritative on a miss.
        }

        T result = compute.get();
        byte[] body = encode.apply(result);
        if (body != null && body.length <= MAX_BYTES) {
            try {
                Files.createDirectories(directory);
                Path temp = Files.createTempFile(directory, "write-", ".tmp");
                try {
                    digest.reset();
                    digest.update(key);
                    Files.write(temp, ByteBuffer.allocate(HEADER + body.length)
                            .put(key).put(digest.digest(body)).put(body).array());
                    Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(temp);
                }
            } catch (IOException ignored) {
                // On read-only disks or filesystems without atomic replacement, use the fresh source.
            }
        }
        return result;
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
