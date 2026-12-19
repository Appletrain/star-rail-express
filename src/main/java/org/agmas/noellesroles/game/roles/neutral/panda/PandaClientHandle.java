// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.panda;
import io.wifi.starrailexpress.event.AllowOtherCameraType;
import io.wifi.starrailexpress.event.client.OnGameFinishedClient;
import io.wifi.starrailexpress.event.client.OnGameStartedClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Panda;
import net.minecraft.world.entity.player.Player;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
@Environment(EnvType.CLIENT)
public class PandaClientHandle {
    public static Map<UUID, Panda> pandaMap = new HashMap<>();
    public static void getOrCreatePanda(Player player, ClientLevel clientLevel) {
        if (player == null || clientLevel == null) return;
        UUID uuid = player.getUUID();
        Panda existing = pandaMap.get(uuid);
        if (existing == null || existing.isRemoved() || existing.level() != clientLevel) {
            if (existing != null && !existing.isRemoved()) {
                existing.discard();
            }
            Panda value = new PlayerPanda(uuid, clientLevel);
            value.setPos(player.getX(), player.getY(), player.getZ());
            value.setNoAi(true);
            value.setYHeadRot(player.getYHeadRot());
            pandaMap.put(uuid, value);
            clientLevel.addEntity(value);
        }
    }
    /** Only the local visual proxy follows a player. Vanilla pandas keep their own tick. */
    private static final class PlayerPanda extends Panda {
        private final UUID owner;

        PlayerPanda(UUID owner, ClientLevel level) {
            super(EntityType.PANDA, level);
            this.owner = owner;
        }

        @Override public void tick() {
            super.tick();
            var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
            if (connection == null) return;
            var info = connection.getPlayerInfo(owner);
            if (info == null || info.getGameMode() == net.minecraft.world.level.GameType.SPECTATOR) {
                discard();
                return;
            }
            Player player = level().getPlayerByUUID(owner);
            if (player == null) return;
            walkAnimation.position = player.walkAnimation.position;
            walkAnimation.speedOld = player.walkAnimation.speedOld;
            walkAnimation.speed = player.walkAnimation.speed;
            xo = player.xo;
            yo = player.yo;
            zo = player.zo;
            setPos(player.getX(), player.getY(), player.getZ());
            setRot(player.getYRot(), player.getXRot());
            setYHeadRot(player.getYHeadRot());
            setYBodyRot(player.yBodyRot);
        }
    }

    public static void clearAll() {
        if (pandaMap.isEmpty()) return;
        for (Panda panda : pandaMap.values()) {
            if (panda != null && !panda.isRemoved()) {
                panda.discard();
            }
        }
        pandaMap.clear();
    }
    static {
        AllowOtherCameraType.EVENT.register((original, localplayer) -> {
            if (localplayer != null && pandaMap.containsKey(localplayer.getUUID())) {
                return AllowOtherCameraType.ReturnCameraType.THIRD_PERSON_BACK;
            }
            return AllowOtherCameraType.ReturnCameraType.NO_CHANGE;
        });
        OnGameStartedClient.EVENT.register(PandaClientHandle::clearAll);
        OnGameFinishedClient.EVENT.register(PandaClientHandle::clearAll);
    }
}
