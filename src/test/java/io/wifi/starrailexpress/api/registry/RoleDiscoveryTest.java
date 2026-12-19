package io.wifi.starrailexpress.api.registry;

import io.wifi.starrailexpress.api.TMMRoles;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class RoleDiscoveryTest {
    @Test void failedConstructionRestoresCachesBeforeAnyHostWrites() {
        var before = List.copyOf(TMMRoles.CACHE.MAFIA_ROLES);
        RoleDiscovery.register(null, "ctor_test", "ctor_test@1", () -> {
            TMMRoles.CACHE.MAFIA_ROLES.add(null);
            throw new IllegalArgumentException("construction failed");
        }, null);
        assertEquals(before, TMMRoles.CACHE.MAFIA_ROLES);
    }

    @Test void hostFailureIsReversibleButNotificationFailureIsNot() {
        var log = new ArrayList<String>();
        var id = ResourceLocation.parse("publish_test:accepted");
        var host = new RolePacks.Host() {
            boolean fail;
            public boolean locked() { return false; }
            public void changed(net.minecraft.server.MinecraftServer server) {}
            public RolePacks.Session open(String provider) {
                return new RolePacks.Session() {
                    public Object service() { return this; }
                    public void commit(boolean requiresClient, RoleBootstrap.Context ctx) { log.add("prepare"); }
                    public void publish(Set<ResourceLocation> rejected) {
                        log.add("publish");
                        if (fail) throw new IllegalStateException("state unavailable");
                    }
                    public void complete() { log.add("complete"); }
                    public void rollback() { log.add("rollback"); }
                };
            }
        };
        var bootstrap = new RoleBootstrap() {
            public void register(Context context) {
                context.registerAcceptedUse(id, player -> true, (p, h, stack, hit) -> {});
            }
            public void onCommitted() {
                log.add("notify");
                throw new IllegalArgumentException("listener failed");
            }
        };
        host.fail = true;
        RoleDiscovery.register(null, "publish_test", "publish_test@broken", () -> bootstrap, host);
        assertEquals(List.of("prepare", "publish", "rollback"), log);
        assertFalse(RoleInteractions.hasUse(id));
        host.fail = false;
        log.clear();
        RoleDiscovery.register(null, "publish_test", "publish_test@fixed", () -> bootstrap, host);
        assertEquals(List.of("prepare", "publish", "complete", "notify"), log);
        assertTrue(RoleInteractions.hasUse(id));
    }
}
