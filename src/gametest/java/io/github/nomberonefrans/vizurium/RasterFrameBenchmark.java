package io.github.nomberonefrans.vizurium;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.pipeline.CompositeRenderer;
import org.lwjgl.opengl.GL11C;

import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Development-only A/B comparison within the same running Iris pipeline. */
final class RasterFrameBenchmark {
    static void run(ClientGameTestContext context, Path reports) {
        try (var world = context.worldBuilder().setUseConsistentSettings(true).create()) {
            context.waitTicks(5);
            context.runOnClient(mc -> {
                mc.options.enableVsync().set(false);
                mc.options.framerateLimit().set(net.minecraft.client.Options.UNLIMITED_FRAMERATE_CUTOFF);
                Iris.getIrisConfig().setShaderPackName("VizuriumBenchmark.zip");
                Iris.getIrisConfig().setShadersEnabled(true);
                Iris.getIrisConfig().save();
                Iris.reload();
                if (!IrisApi.getInstance().isShaderPackInUse()
                        || !"VizuriumBenchmark.zip".equals(Iris.getCurrentPackName())) throw new AssertionError("Iris fallback");
            });
            context.waitTicks(3);
            context.runOnClient(mc -> {
                var programs = collect(Iris.getPipelineManager().getPipelineNullable());
                var samples = new ArrayList<String>();
                samples.add("block,optimized,width,height,barriers_eligible,frame_ns");
                int width = mc.getWindow().getWidth();
                int height = mc.getWindow().getHeight();
                for (int i = 0; i < 10; i++) mc.renderFrame(true);
                try {
                    for (int block = 0; block < 24; block++) {
                        boolean enabled = block % 4 == 1 || block % 4 == 2;
                        for (var program : programs) program.vizurium$setOmitBarrier(enabled);
                        for (int i = 0; i < 2; i++) {
                            GL11C.glFinish();
                            long start = System.nanoTime();
                            mc.renderFrame(true);
                            GL11C.glFinish();
                            long elapsed = System.nanoTime() - start;
                            samples.add(block + "," + enabled + "," + width + "," + height + "," + programs.size() + "," + elapsed);
                        }
                    }
                } finally {
                    for (var program : programs) program.vizurium$setOmitBarrier(true);
                }
                Files.createDirectories(reports);
                var path = Files.createTempFile(reports, "frame-times-", ".csv");
                Files.write(path, samples);
                System.out.println("Vizurium benchmark: " + path + " | " + GL11C.glGetString(GL11C.GL_RENDERER)
                        + " | eligible raster barriers: " + programs.size());
            });
        } catch (Exception e) {
            throw new AssertionError("Could not complete the shader-pack benchmark", e);
        }
    }

    private static List<RasterProgram> collect(Object pipeline) throws ReflectiveOperationException {
        var programs = new ArrayList<RasterProgram>();
        Field passes = CompositeRenderer.class.getDeclaredField("passes");
        passes.setAccessible(true);
        for (String name : List.of("beginRenderer", "prepareRenderer", "deferredRenderer", "compositeRenderer")) {
            Field field = pipeline.getClass().getDeclaredField(name);
            field.setAccessible(true);
            boolean previousPlain = false;
            for (Object pass : (List<?>) passes.get(field.get(pipeline))) {
                boolean plain = ((PlannedPass) pass).vizurium$plainDraw();
                if (previousPlain && plain) {
                    Field program = pass.getClass().getDeclaredField("program");
                    program.setAccessible(true);
                    programs.add((RasterProgram) program.get(pass));
                }
                previousPlain = plain;
            }
        }
        return programs;
    }
}
