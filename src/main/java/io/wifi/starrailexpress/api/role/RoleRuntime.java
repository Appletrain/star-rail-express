// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.role;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.replay.GameReplayManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/** Read the current round on demand. A server can stop and be replaced in the same JVM. */
public final class RoleRuntime {
    private RoleRuntime() {}

    public static boolean inLobby() { return SRE.isLobby; }
    public static @Nullable MinecraftServer server() { return SRE.SERVER; }
    public static GameReplayManager replay() { return SRE.REPLAY_MANAGER; }
    public static ResourceLocation id(String path) { return SRE.id(path); }
}
