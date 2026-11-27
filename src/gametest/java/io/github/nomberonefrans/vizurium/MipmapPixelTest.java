package io.github.nomberonefrans.vizurium;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.pathways.colorspace.ColorSpace;
import net.irisshaders.iris.pathways.colorspace.ColorSpaceFragmentConverter;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Arrays;

public final class MipmapPixelTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        String reports = System.getProperty("vizurium.benchmarkReports");
        if (reports != null) {
            RasterFrameBenchmark.run(context, java.nio.file.Path.of(reports));
            return;
        }
        try (var world = context.worldBuilder().setUseConsistentSettings(true).create()) {
            var reference = capture(context, true, "reference");
            var optimized = capture(context, false, "optimized");
            var restored = capture(context, false, "restored");
            if (reference.getWidth() != 3440 || reference.getHeight() != 1440
                    || reference.getWidth() != optimized.getWidth() || reference.getHeight() != optimized.getHeight()
                    || !Arrays.equals(pixels(reference), pixels(optimized))
                    || !Arrays.equals(pixels(reference), pixels(restored))) {
                throw new AssertionError("Iris composite output differs from the reference frame");
            }
            context.runOnClient(client -> {
                RasterResourceTest.run();
                var converter = new ColorSpaceFragmentConverter(64, 64, ColorSpace.SRGB);
                converter.rebuildProgram(64, 64, ColorSpace.DISPLAY_P3);
                converter.rebuildProgram(64, 64, ColorSpace.SRGB);
                converter.rebuildProgram(32, 32, ColorSpace.SRGB);
            });
        } catch (IOException e) {
            throw new AssertionError("Could not capture the Iris test frame", e);
        }
    }

    private static BufferedImage capture(ClientGameTestContext context, boolean disabled, String label) throws IOException {
        context.runOnClient(client -> {
            System.setProperty("vizurium.disable", Boolean.toString(disabled));
            Iris.reload();
            if (!IrisApi.getInstance().isShaderPackInUse()) throw new AssertionError("Test pack inactive");
        });
        context.waitTicks(5);
        var file = context.takeScreenshot(label);
        return ImageIO.read(file.toFile());
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }
}
