package io.github.nomberonefrans.vizurium;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.Assert.assertSame;

public class BslTaaTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void localIncludesAndOtherArchivesKeepTheirOriginalText() throws Exception {
        String source = "vec3 blur = GetBlurredColor(view); color = blur;";
        var archive = temp.newFile("pack.zip").toPath();
        try (var zip = new ZipOutputStream(Files.newOutputStream(archive))) {
            zip.putNextEntry(new ZipEntry("shaders/lib/antialiasing/taa.glsl"));
            zip.write(source.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        String previous = System.getProperty("vizurium.enableBslTaa");
        try (var zip = FileSystems.newFileSystem(archive)) {
            System.setProperty("vizurium.enableBslTaa", "true");
            assertSame(source, BslTaa.transform(archive.resolveSibling("lib/antialiasing/taa.glsl"), source));
            assertSame(source, BslTaa.transform(zip.getPath("/shaders/lib/antialiasing/taa.glsl"), source));
        } finally {
            if (previous == null) System.clearProperty("vizurium.enableBslTaa");
            else System.setProperty("vizurium.enableBslTaa", previous);
        }
    }
}
