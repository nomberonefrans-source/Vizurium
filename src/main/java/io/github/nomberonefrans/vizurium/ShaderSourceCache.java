package io.github.nomberonefrans.vizurium;

import net.irisshaders.iris.helpers.StringPair;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public final class ShaderSourceCache {
    private final ShaderDiskCache disk;

    public ShaderSourceCache(Path directory, String namespace) {
        disk = new ShaderDiskCache(directory, namespace);
    }

    public String load(String source, List<StringPair> defines, Supplier<String> preprocess) {
        // External files and wall-clock macros must be evaluated again on the next launch.
        String directives = source.indexOf('\\') < 0 ? source : source.replace("\\\r\n", "").replace("\\\n", "");
        if (directives.contains("include") || directives.contains("import") || directives.contains("__TIME__")
                || directives.contains("__DATE__") || directives.contains("__TIMESTAMP__")) return preprocess.get();
        var fields = new ArrayList<String>(1 + 2 * defines.size());
        fields.add(source);
        for (var define : defines) {
            fields.add(define.key());
            fields.add(define.value());
        }
        return disk.load(fields, bytes -> new String(bytes, StandardCharsets.UTF_8),
                text -> text.getBytes(StandardCharsets.UTF_8), preprocess);
    }
}
