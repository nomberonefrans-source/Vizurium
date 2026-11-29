package io.github.nomberonefrans.vizurium;

import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.OutputStream;
import java.net.JarURLConnection;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class BslTaa {
    static final String ARCHIVE_SHA256 = "36b0a50ff7918bf10e9422c401d93779f9d0088a26acea975b435243f96930b5";

    private BslTaa() {}

    public static String transform(Path path, String source) {
        if (!Boolean.getBoolean("vizurium.enableBslTaa") || Boolean.getBoolean("vizurium.disable")
                || !path.endsWith("lib/antialiasing/taa.glsl") || !verifiedArchive(path)) return source;
        // Another mod may already have transformed the text returned by Iris.
        byte[] digest = sha256().digest(source.getBytes(StandardCharsets.UTF_8));
        if (!HexFormat.of().formatHex(digest).equals("0aa98bcfcf941b070b4884edd28583fd7263bfbf0412b0128386a35a30334d16")) {
            return source;
        }

        // GetBlurredColor issues four explicit-LOD reads. Only the skip and empty-history
        // branches use the result, so those reads are also valid inside divergent control flow.
        LoggerFactory.getLogger("Vizurium").info("Enabled on-demand TAA blur for BSL 10.1.8");
        return source.replace("vec3 blur = GetBlurredColor(view);", "")
                .replace("color = blur;", "color = GetBlurredColor(view);");
    }

    private static boolean verifiedArchive(Path path) {
        if (!"jar".equals(path.getFileSystem().provider().getScheme())) return false;
        try {
            if (!(path.toUri().toURL().openConnection() instanceof JarURLConnection connection)) return false;
            var url = connection.getJarFileURL();
            if (!"file".equals(url.getProtocol())) return false;
            Path archive = Path.of(url.toURI());
            if (Files.size(archive) != 1134153) return false;
            try (var in = new DigestInputStream(Files.newInputStream(archive), sha256())) {
                in.transferTo(OutputStream.nullOutputStream());
                return ARCHIVE_SHA256.equals(HexFormat.of().formatHex(in.getMessageDigest().digest()));
            }
        } catch (IOException | URISyntaxException | IllegalArgumentException e) {
            return false;
        }
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}
