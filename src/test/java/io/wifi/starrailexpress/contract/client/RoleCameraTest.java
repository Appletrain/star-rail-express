// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.contract.client;

import java.util.UUID;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RoleCameraTest {
    private static final ResourceLocation ROLE = ResourceLocation.fromNamespaceAndPath("camera_test", "role");
    private static final ResourceLocation PROFILE = ResourceLocation.fromNamespaceAndPath("camera_test", "cut");

    private record Preferences(boolean lowMotion, boolean disableScreenShake) implements ClientCosmetics.Provider {
        public UUID visibleHatOwner(AbstractClientPlayer player, UUID viewer) { return null; }
        public int mainHandChargeTicks(AbstractClientPlayer player, int fallback) { return fallback; }
        public ResourceLocation cameraProfile(ResourceLocation role) { return ROLE.equals(role) ? PROFILE : null; }
    }

    @Test void cameraRequiresTheCurrentProfileAndBothMotionPreferences() {
        var normal = new Preferences(false, false);
        assertTrue(ClientCameraCutRegistry.enabled(ROLE, PROFILE, normal));
        assertFalse(ClientCameraCutRegistry.enabled(ROLE, ROLE, normal));
        assertFalse(ClientCameraCutRegistry.enabled(PROFILE, PROFILE, normal));
        assertFalse(ClientCameraCutRegistry.enabled(ROLE, PROFILE, new Preferences(true, false)));
        assertFalse(ClientCameraCutRegistry.enabled(ROLE, PROFILE, new Preferences(false, true)));
    }

    @Test void onlyAnExactOwnerCanViewAMarkedDisplay() {
        var tag = ResourceLocation.fromNamespaceAndPath("camera_test", "owner_only");
        String owner = UUID.randomUUID().toString();
        String marker = tag + ":" + owner;
        assertNull(RoleViewEvents.ownerOnlyTag(marker));
        RoleViewEvents.registerOwnerOnlyTag(tag);
        assertEquals(tag, RoleViewEvents.ownerOnlyTag(marker));
        assertNull(RoleViewEvents.ownerOnlyTag(tag + "_other:" + owner));
        assertTrue(RoleViewEvents.ownsDisplay(tag, marker, owner));
        assertFalse(RoleViewEvents.ownsDisplay(tag, marker, UUID.randomUUID().toString()));
        assertFalse(RoleViewEvents.ownsDisplay(tag, tag + ":extra:" + owner, owner));
        assertFalse(RoleViewEvents.ownsDisplay(ROLE, marker, owner));
    }
}
