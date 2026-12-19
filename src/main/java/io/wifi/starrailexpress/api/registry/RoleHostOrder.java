package io.wifi.starrailexpress.api.registry;

import net.fabricmc.loader.api.FabricLoader;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.TreeSet;

/** Read metadata once without constructing providers or loading client entrypoints. */
record RoleHostOrder(String host, Set<String> last) {
    private static final class Installed {
        static final RoleHostOrder ORDER = read();
    }

    static RoleHostOrder installed() { return Installed.ORDER; }

    private static RoleHostOrder read() {
        var declarations = new LinkedHashMap<String, Set<String>>();
        for (var entry : FabricLoader.getInstance().getEntrypointContainers(RoleBootstrap.KEY, RoleBootstrap.class)) {
            var mod = entry.getProvider().getMetadata();
            var host = mod.getCustomValue("sre:role_host");
            if (host == null || declarations.containsKey(mod.getId())) continue;
            var last = new TreeSet<String>();
            var values = host.getAsObject().get("load_last");
            if (values != null) for (var value : values.getAsArray()) last.add(value.getAsString());
            declarations.put(mod.getId(), Set.copyOf(last));
        }
        return select(declarations);
    }

    static RoleHostOrder select(java.util.Map<String, Set<String>> declarations) {
        if (declarations.size() > 1)
            throw new IllegalStateException("Multiple sre:role_host providers: " + new TreeSet<>(declarations.keySet()));
        if (declarations.isEmpty()) return new RoleHostOrder(null, Set.of());
        var first = declarations.entrySet().iterator().next();
        return new RoleHostOrder(first.getKey(), Set.copyOf(first.getValue()));
    }

    int phase(String provider) {
        if (provider.equals("starrailexpress")) return 0;
        if (provider.equals(host)) return 1;
        return last.contains(provider) ? 3 : 2;
    }
}
