package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.api.registry.RoleClientBootstrap;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class RoleClientBootstrapTest {
    @Test void clientHostFailureReleasesIdsAndPreservesTheOriginalFailure() {
        var id = ResourceLocation.parse("bootstrap_test:host_failed");
        var failed = new IllegalStateException("commit");
        var count = new java.util.concurrent.atomic.AtomicInteger();
        RoleClientBootstrap bootstrap = context -> context.hud(id, (graphics, tick) -> {});
        var session = new RoleClientAssets.Session() {
            @Override public Object service() { return this; }
            @Override public void commit() { throw failed; }
            @Override public void rollback() { count.incrementAndGet(); throw new IllegalStateException("undo"); }
        };
        assertSame(failed, assertThrows(IllegalStateException.class, () -> RoleClientAssets.register(bootstrap, session)));
        assertEquals(1, count.get());
        assertEquals("undo", failed.getSuppressed()[0].getMessage());
        assertDoesNotThrow(() -> RoleClientAssets.register(bootstrap, null));
    }

    @Test void failedProvidersLeaveNoHudAndLeakedContextsCannotRegister() {
        var id = ResourceLocation.parse("bootstrap_test:widget");
        var leaked = new AtomicReference<RoleClientBootstrap.Context>();
        RoleClientBootstrap.HudWidget widget = (graphics, tick) -> {};
        assertThrows(IllegalArgumentException.class, () -> RoleClientAssets.register(context -> {
            leaked.set(context);
            context.hud(id, widget);
            context.hud(id, widget);
        }, null));
        assertThrows(IllegalStateException.class, () -> leaked.get().hud(id, widget));
        RoleClientAssets.register(context -> {
            leaked.set(context);
            context.hud(id, widget);
        }, null);
        assertThrows(IllegalStateException.class, () -> leaked.get().service(Object.class));
        assertThrows(IllegalArgumentException.class, () ->
                RoleClientAssets.register(context -> context.hud(id, widget), null));
    }
}
