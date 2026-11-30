package io.github.nomberonefrans.vizurium;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;

final class CommandBenchmarkTest {
    static void verify(Minecraft mc, int frames, int warmup) throws Exception {
        Path dir = FabricLoader.getInstance().getGameDir().resolve("vizurium-benchmarks");
        Files.createDirectories(dir);
        var before = reports(dir);
        for (int i = 0; i < warmup; i++) mc.renderFrame(true);
        mc.getConnection().sendCommand("vizurium bench 8");
        mc.getConnection().sendCommand("vizurium bench cancel");
        mc.getConnection().sendCommand("vizurium bench " + frames);
        mc.gui.setScreen(null);
        for (int i = 0; i < frames + 42; i++) {
            mc.renderFrame(true);
            var paths = reports(dir);
            paths.removeAll(before);
            if (paths.isEmpty()) continue;
            if (paths.size() != 1) throw new AssertionError("Expected one completed capture");
            var output = paths.iterator().next();
            var rows = Files.readAllLines(output);
            for (String scope : new String[]{"frame", "fence_wait_wall", "present_blit", "final"}) {
                int expected = scope.equals("frame") ? frames : 6;
                var values = rows.stream().filter(row -> row.contains("," + scope + ",") || row.contains(",\"" + scope + "\",")).toList();
                if (values.size() != expected) throw new AssertionError("Missing " + scope + " samples");
                if (!scope.equals("fence_wait_wall") && values.stream().noneMatch(row -> Long.parseLong(row.substring(row.lastIndexOf(',') + 1)) > 0))
                    throw new AssertionError("Empty " + scope + " samples");
            }
            System.out.println("Vizurium live command verified: " + output);
            // Gradle replaces the game directory between benchmarks.
            var reports = Files.createDirectories(Path.of(System.getProperty("vizurium.profileReports")));
            Files.copy(output, reports.resolve(output.getFileName()));
            return;
        }
        throw new AssertionError("Client benchmark command did not write its report");
    }

    private static Set<Path> reports(Path dir) throws Exception {
        try (var stream = Files.list(dir)) { return stream.collect(Collectors.toSet()); }
    }
}
