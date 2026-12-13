// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;

import io.wifi.ConfigCompact.ui.RoleManageConfigUI;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.data.ClientRoleRosterCache;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.vote.client.ClientVoteCache;
import io.wifi.starrailexpress.game.data.MapConfig;
import io.wifi.starrailexpress.game.data.MapStatusBarType;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.audio.SingerMusicClientManager;
import org.agmas.noellesroles.client.hud.MapStatusBarClientState;
import org.agmas.noellesroles.client.hud.OtherRolesRegister;
import org.agmas.noellesroles.client.hud.PlayerBodyHud;
import org.agmas.noellesroles.client.screen.GuessRoleScreen;
import org.agmas.noellesroles.client.widget.SwapperPlayerWidget;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.panda.PandaClientHandle;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;

import java.util.Collections;

/**
 * Centralized cleanup for all client-side per-match / per-session caches and state.
 */
@Environment(EnvType.CLIENT)
public final class ClientSessionCleanup {
    private static boolean hasVoteConnection;

    private ClientSessionCleanup() {
    }

    static void onPlayJoin() {
        hasVoteConnection = true;
        clearVoteState();
        resetAll();
    }

    static void checkVoteConnection(Minecraft client) {
        if (hasVoteConnection && client.getConnection() == null) {
            hasVoteConnection = false;
            clearVoteState();
        }
    }

    private static void clearVoteState() {
        ClientVoteCache.clear();
        MapConfig.reload();
    }

    /**
     * Resets all transient client-side gameplay state. Safe to invoke from any thread;
     * dispatches onto the main client/render thread when needed.
     */
    public static void resetAll() {
        Minecraft client = Minecraft.getInstance();
        if (client != null && !client.isSameThread()) {
            client.execute(ClientSessionCleanup::resetAll);
            return;
        }

        OtherworldSceneManager.INSTANCE.reset();
        MonokumaSceneManager.INSTANCE.reset();
        ClientWallManager.clearAll();
        ClientSmokeAreaManager.clearAll();
        ClientEmbalmerState.clear();
        ClientSkincrawlerState.clearAll();
        ClientAmonState.clearAll();
        PandaClientHandle.clearAll();
        clearInsaneKillerBodies(client);

        TimeStopEffect.clientPositions.clear();
        TimeStopEffect.freezeStatedTime = 0;
        TimeStopEffect.freezeMaxTime = 0;
        TimeStopEffect.effectStatedTime = 0;

        boolean hasRunningSingleplayerServer = client != null
                && client.getSingleplayerServer() != null
                && SREClient.gameComponent != null
                && SREClient.gameComponent.isRunning();
        if (!hasRunningSingleplayerServer) {
            TimeStopEffect.canMovePlayers.clear();
            TimeStopEffect.freezeTime = 0;
            PelicanManager.clearAll();
        } else {
            if (client.level != null) {
                for (Player p : client.level.players()) {
                    PelicanManager.syncClientBelly(p.getUUID(), Collections.emptyList());
                }
            }
            if (client.player != null) {
                PelicanManager.syncClientBelly(client.player.getUUID(), Collections.emptyList());
            }
        }

        TimeStopShader.instance.reset();
        OtherworldShader.instance.reset();
        ImmersiveFilterShader.instance.reset();
        SREClient.cachedHighLightMap.clear();

        if (NoellesrolesClient.manipulatorCameraBound) {
            NoellesrolesClient.manipulatorCameraBound = false;
            if (client != null && client.player != null && client.getCameraEntity() != client.player) {
                client.setCameraEntity(client.player);
            }
        }
        YouluFreeCamClient.reset();

        SingerMusicClientManager.stopAll(client);
        NoellesrolesClient.resetTransientState();
        PlayerBodyHud.clear();
        LeatherPigDisguiseRenderer.clearCache();
        ClientAbilityHandler.reset();
        RicesRoleRhapsodyClient.reset();
        GuessRoleScreen.clearData();
        SwapperPlayerWidget.playerChoiceOne = null;
        MapStatusBarClientState.set(MapStatusBarType.NONE, 20, 20);
        OtherRolesRegister.warningOffset = 0;
    }

    /**
     * Full cleanup on server disconnect (includes connection-scoped caches).
     */
    public static void onDisconnect() {
        Minecraft client = Minecraft.getInstance();
        if (client != null && !client.isSameThread()) {
            client.execute(ClientSessionCleanup::onDisconnect);
            return;
        }
        resetAll();
        NoellesrolesClient.bloodMain.onDisconnect();
        io.wifi.starrailexpress.client.mirror.MirrorReflectionManager.resetSession();
        RoleManageConfigUI.RoleEnableStatus.clear();
        RoleManageConfigUI.ModifierEnableStatus.clear();
        ClientRoleRosterCache.clear();
        NoellesrolesClient.resetConnectionState();
        TimeStopEffect.canMovePlayers.clear();
        TimeStopEffect.freezeTime = 0;
        PelicanManager.clearAll();
    }

    private static void clearInsaneKillerBodies(Minecraft client) {
        if (client != null && !client.isSameThread()) {
            client.execute(() -> clearInsaneKillerBodies(client));
            return;
        }
        if (client != null && client.level != null) {
            for (PlayerBodyEntity body : InsaneKillerPlayerComponent.playerBodyEntities.values()) {
                if (body != null) {
                    client.level.removeEntity(body.getId(), Entity.RemovalReason.DISCARDED);
                    body.discard();
                }
            }
        } else {
            for (PlayerBodyEntity body : InsaneKillerPlayerComponent.playerBodyEntities.values()) {
                if (body != null && !body.isRemoved()) {
                    body.discard();
                }
            }
        }
        InsaneKillerPlayerComponent.playerBodyEntities.clear();
        InsaneKillerPlayerComponent.isPlayerBodyEntity.clear();
    }
}
