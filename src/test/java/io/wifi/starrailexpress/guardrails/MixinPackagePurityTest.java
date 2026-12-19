package io.wifi.starrailexpress.guardrails;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

class MixinPackagePurityTest {
    @Test
    void managedPackagesOnlyContainDeclaredMixinsAndFailFast() throws Exception {
        Path root = Path.of(io.wifi.starrailexpress.SRE.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        Path resources = Path.of("src/main/resources");
        var metadata = JsonParser.parseString(Files.readString(resources.resolve("fabric.mod.json"))).getAsJsonObject();
        Set<String> configs = new HashSet<>();
        for (JsonElement entry : metadata.getAsJsonArray("mixins")) {
            configs.add(entry.isJsonObject() ? entry.getAsJsonObject().get("config").getAsString() : entry.getAsString());
        }
        assertTrue(configs.containsAll(List.of("starrailexpress.mixins.json",
                "starrailexpress_exmo.mixins.json",
                "wathe_blocker.mixins.json")), configs::toString);
        for (String obsolete : List.of("stupid_express.mixins.json", "noellesroles.mixins.json")) {
            assertTrue(!configs.contains(obsolete) && Files.notExists(resources.resolve(obsolete)), obsolete);
        }
        for (String path : List.of("org/agmas/noellesroles", "pro/fazeclan/river/stupid_express")) {
            try (var files = Files.walk(Path.of("src/main/java").resolve(path))) {
                for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                    assertTrue(!Files.readString(file).contains("import org.spongepowered.asm.mixin.Mixin;"), file::toString);
                }
            }
        }

        // Several configurations may share a package, so collect their declarations together.
        Set<String> packages = new HashSet<>();
        Set<String> declared = new HashSet<>();
        for (String config : configs) {
            var json = JsonParser.parseString(Files.readString(resources.resolve(config))).getAsJsonObject();
            assertTrue(json.getAsJsonObject("injectors").get("defaultRequire").getAsInt() >= 1, config);
            String pkg = json.get("package").getAsString();
            packages.add(pkg);
            for (String section : List.of("mixins", "client", "server")) {
                if (!json.has(section)) continue;
                for (JsonElement entry : json.getAsJsonArray(section)) {
                    String name = pkg + "." + entry.getAsString();
                    assertTrue(Files.isRegularFile(root.resolve(name.replace('.', '/') + ".class")), name);
                    declared.add(name);
                }
            }
        }
        for (String pkg : packages) {
            try (var files = Files.walk(root.resolve(pkg.replace('.', '/')))) {
                for (Path file : files.filter(p -> p.toString().endsWith(".class")).toList()) {
                    String relative = root.relativize(file).toString().replace(File.separatorChar, '.');
                    String fqcn = relative.substring(0, relative.length() - ".class".length());
                    int inner = fqcn.indexOf('$');
                    assertTrue(declared.contains(fqcn) || inner > 0 && declared.contains(fqcn.substring(0, inner)), fqcn);
                }
            }
        }
    }
}
