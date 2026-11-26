package io.github.nomberonefrans.vizurium;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.Arrays;

public final class MipmapPixelTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().setUseConsistentSettings(true).create()) {
            var reference = capture(context, true);
            var optimized = capture(context, false);
            if (reference.getWidth() != optimized.getWidth() || reference.getHeight() != optimized.getHeight()
                    || !Arrays.equals(pixels(reference), pixels(optimized))) {
                throw new AssertionError("Iris composite output differs from the reference frame");
            }
        } catch (IOException e) {
            throw new AssertionError("Could not capture the Iris test frame", e);
        }
    }

    private static BufferedImage capture(ClientGameTestContext context, boolean disabled) throws IOException {
        context.runOnClient(client -> {
            System.setProperty("vizurium.disable", Boolean.toString(disabled));
            Iris.reload();
            if (!IrisApi.getInstance().isShaderPackInUse()) throw new AssertionError("Test pack inactive");
        });
        context.waitTicks(5);
        var file = context.takeScreenshot(disabled ? "reference" : "optimized");
        return ImageIO.read(file.toFile());
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }
}
