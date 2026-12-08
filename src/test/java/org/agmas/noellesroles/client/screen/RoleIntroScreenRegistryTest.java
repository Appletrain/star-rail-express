// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class RoleIntroScreenRegistryTest {

    @AfterEach
    void tearDown() {
        RoleIntroScreenRegistry.register(null);
    }

    @Test
    void unregisteredProviderReturnsNullAndDoesNotThrow() {
        RoleIntroScreenRegistry.register(null);
        assertFalse(RoleIntroScreenRegistry.isRegistered());
        assertNull(RoleIntroScreenRegistry.create(new RoleIntroScreenRegistry.Request(null, null, null, null, false)));
        assertFalse(RoleIntroScreenRegistry.open(null, (net.minecraft.client.gui.screens.Screen) null));
        assertFalse(RoleIntroScreenRegistry.open(null, (RoleIntroScreenRegistry.Request) null));
        assertFalse(RoleIntroScreenRegistry.openRole(null, null, null));
        assertFalse(RoleIntroScreenRegistry.openModifier(null, null, null));
        assertFalse(RoleIntroScreenRegistry.openForPlayer(null, null));
    }

    @Test
    void registeredProviderReceivesImmutableRequest() {
        AtomicReference<RoleIntroScreenRegistry.Request> captured = new AtomicReference<>();
        RoleIntroScreenRegistry.register(req -> {
            captured.set(req);
            return null;
        });

        assertTrue(RoleIntroScreenRegistry.isRegistered());
        RoleIntroScreenRegistry.Request req = new RoleIntroScreenRegistry.Request(null, null, null, null, true);
        assertNull(RoleIntroScreenRegistry.create(req));
        assertSame(req, captured.get());
        assertTrue(captured.get().preferCurrentMode());
    }

    @Test
    void legacyRoleIntroduceScreenClassIsRemovedFromUpstream() {
        assertThrows(ClassNotFoundException.class,
                () -> Class.forName("org.agmas.noellesroles.client.screen.RoleIntroduceScreen"));
    }
}
