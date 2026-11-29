package io.github.nomberonefrans.vizurium;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.lwjgl.opengl.GL33C;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

final class FrameProfile {
    static void run(ClientGameTestContext context) {
        int frames = Integer.parseInt(System.getProperty("vizurium.profileFrames"));
        int warmup = Integer.parseInt(System.getProperty("vizurium.profileWarmup"));
        if (frames < 1 || warmup < 1) throw new IllegalArgumentException("Positive frame counts required");
        Path pack = Path.of("shaderpacks", "VizuriumBenchmark.zip");
        Path preset = Path.of(pack + ".txt");
        Path reports = Path.of(System.getProperty("vizurium.profileReports"));
        try (var world = context.worldBuilder().setUseConsistentSettings(true).create()) {
            boolean taa = Boolean.getBoolean("vizurium.profileBslTaa");
            String archiveHash = sha256(pack);
            if (taa && !archiveHash.equals(BslTaa.ARCHIVE_SHA256)) {
                throw new IllegalArgumentException("TAA comparison requires the original BSL 10.1.8 ZIP");
            }
            String packId = quote(System.getProperty("vizurium.profilePack")) + "," + archiveHash + ","
                    + (Files.exists(preset) ? sha256(preset) : "default");
            context.waitTicks(5);
            context.runOnClient(mc -> {
                if (GL33C.glGetQueryi(GL33C.GL_TIMESTAMP, GL33C.GL_QUERY_COUNTER_BITS) == 0) {
                    throw new IllegalStateException("Driver has no OpenGL timestamp counter");
                }
                mc.options.enableVsync().set(false);
                mc.options.framerateLimit().set(Options.UNLIMITED_FRAMERATE_CUTOFF);
                var rows = new ArrayList<String>();
                rows.add("pack,archive_sha256,preset_sha256,renderer,gl_version,width,height,warmup,mode,block,sample,scope,ns");
                boolean firstEnabled = Boolean.getBoolean("vizurium.profileReverse");
                String property = taa ? "vizurium.enableBslTaa" : "vizurium.disable";
                String previousValue = System.getProperty(property);
                if (taa && Boolean.getBoolean("vizurium.disable")) throw new IllegalStateException("Vizurium disabled");
                boolean[] order = taa ? new boolean[]{firstEnabled, !firstEnabled, !firstEnabled, firstEnabled}
                        : new boolean[]{firstEnabled, !firstEnabled};
                try {
                    for (int block = 0; block < order.length; block++) {
                        boolean enabled = order[block];
                        System.setProperty(property, Boolean.toString(taa ? enabled : !enabled));
                        Iris.getIrisConfig().setShaderPackName("VizuriumBenchmark.zip");
                        Iris.getIrisConfig().setShadersEnabled(true);
                        Iris.getIrisConfig().save();
                        Iris.reload();
                        if (!IrisApi.getInstance().isShaderPackInUse()
                                || !"VizuriumBenchmark.zip".equals(Iris.getCurrentPackName())) {
                            throw new IllegalStateException("Iris did not activate the requested pack");
                        }
                        for (int i = 0; i < warmup; i++) mc.renderFrame(true);
                        var target = mc.gameRenderer.mainRenderTarget();
                        int width = target.width;
                        int height = target.height;
                        if (width != Integer.getInteger("vizurium.profileWidth")
                                || height != Integer.getInteger("vizurium.profileHeight")) {
                            throw new IllegalStateException("Unexpected framebuffer: " + width + "x" + height);
                        }
                        String mode = taa ? (enabled ? "bsl-taa" : "original-taa") : (enabled ? "vizurium" : "iris");
                        String prefix = packId + "," + quote(GL33C.glGetString(GL33C.GL_RENDERER)) + ","
                                + quote(GL33C.glGetString(GL33C.GL_VERSION)) + "," + width + "," + height + ","
                                + warmup + "," + mode + "," + block + ",";
                        measure(mc, frames, prefix, rows);
                    }
                } finally {
                    if (previousValue == null) System.clearProperty(property);
                    else System.setProperty(property, previousValue);
                }
                Files.createDirectories(reports);
                Path output = Files.createTempFile(reports, "frame-profile-", ".csv");
                Files.write(output, rows);
                System.out.println("Vizurium frame profile: " + output);
            });
        } catch (IOException e) {
            throw new IllegalStateException("Could not profile the shader pack", e);
        }
    }

    private static void measure(Minecraft mc, int frames, String prefix, List<String> rows) {
        GL33C.glFinish();
        for (int i = 0; i < frames; i++) {
            long start = System.nanoTime();
            mc.renderFrame(true);
            GL33C.glFinish();
            long elapsed = System.nanoTime() - start;
            rows.add(prefix + i + ",frame," + elapsed);
        }
        // Instrument separate frames so the queries and their readback do not affect the frame timings.
        for (int i = 0; i < frames; i++) {
            String sample = prefix + i + ",";
            try (var queries = new FrameQueries()) {
                mc.renderFrame(true);
                GL33C.glFinish();
                queries.results((name, ns) -> rows.add(sample + quote(name) + "," + ns));
            }
        }
    }

    private static String quote(String value) {
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private static String sha256(Path path) throws IOException {
        try (var in = new DigestInputStream(Files.newInputStream(path), MessageDigest.getInstance("SHA-256"))) {
            in.transferTo(OutputStream.nullOutputStream());
            return HexFormat.of().formatHex(in.getMessageDigest().digest());
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}
