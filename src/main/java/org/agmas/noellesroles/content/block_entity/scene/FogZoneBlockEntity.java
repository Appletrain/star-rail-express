// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.block_entity.scene;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.agmas.noellesroles.scene.SceneRoleAccess;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
public class FogZoneBlockEntity extends BlockEntity {
    private static final Map<ResourceKey<Level>, DimensionFogState> FOG_STATE_BY_DIMENSION = new HashMap<>();
    private static final long WARNING_15S_TICKS = 15 * 20;
    private static final long WARNING_25S_TICKS = 25 * 20;
    private static final long DEATH_32S_TICKS = 32 * 20;
    private static final class DimensionFogState {
        final Map<UUID, Long> inFogSince = new HashMap<>();
        final Map<UUID, Long> inFogLastSeen = new HashMap<>();
        long lastCleanupTick = -1;
        void clear() {
            inFogSince.clear();
            inFogLastSeen.clear();
            lastCleanupTick = -1;
        }
    }
    public FogZoneBlockEntity(BlockPos pos, BlockState state) { super(ModSceneBlocks.FOG_ZONE_ENTITY, pos, state); }
    public static void serverTick(Level level, BlockPos pos, BlockState state, FogZoneBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) { return; }
        long currentTick = serverLevel.getGameTime();
        AABB box = org.agmas.noellesroles.scene.SceneParticles.sceneRegion(pos);
        if (currentTick % 2 == 0) {
            org.agmas.noellesroles.scene.SceneParticles.regionScatter(serverLevel, box,
                    net.minecraft.core.particles.ParticleTypes.CLOUD, 5);
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(serverLevel);
        boolean gameRunning = gameWorld != null && gameWorld.isRunning();
        if (!gameRunning) {
            DimensionFogState stateForDim = FOG_STATE_BY_DIMENSION.get(serverLevel.dimension());
            if (stateForDim != null) {
                stateForDim.clear();
            }
            return;
        }
        DimensionFogState dimState = FOG_STATE_BY_DIMENSION.computeIfAbsent(
                serverLevel.dimension(), key -> new DimensionFogState());
        if (dimState.lastCleanupTick != currentTick) {
            dimState.lastCleanupTick = currentTick;
            var iterator = dimState.inFogLastSeen.entrySet().iterator();
            while (iterator.hasNext()) {
                var entry = iterator.next();
                UUID uuid = entry.getKey();
                long lastSeen = entry.getValue();
                if (lastSeen < currentTick - 1) {
                    iterator.remove();
                    dimState.inFogSince.remove(uuid);
                }
            }
        }
        List<Player> players = serverLevel.getEntitiesOfClass(Player.class, box,
                p -> GameUtils.isPlayerAliveAndSurvival(p) && !p.hasEffect(ModEffects.SAFE_TIME));
        for (Player player : players) {
            UUID uuid = player.getUUID();
            var role = SceneRoleAccess.roleOf(player);
            if (role != null && role.canAcrossFog()) {
                dimState.inFogLastSeen.put(uuid, currentTick);
                Long entryTick = dimState.inFogSince.get(uuid);
                if (entryTick == null) {
                    entryTick = currentTick;
                    dimState.inFogSince.put(uuid, entryTick);
                }
                long elapsed = currentTick - entryTick;
                if (elapsed >= DEATH_32S_TICKS) {
                    GameUtils.killPlayer(player, true, null, GameConstants.DeathReasons.SELF_LOST);
                    dimState.inFogSince.remove(uuid);
                    dimState.inFogLastSeen.remove(uuid);
                    continue;
                }
                if (elapsed >= WARNING_25S_TICKS && player.tickCount % 20 == 0) {
                    Component msg = Component.translatable("message.noellesroles.fog.warning_25s").withStyle(ChatFormatting.RED);
                    if (player instanceof ServerPlayer sp) {
                        sp.displayClientMessage(msg, true);
                    }
                } else if (elapsed >= WARNING_15S_TICKS && player.tickCount % 20 == 0) {
                    Component msg = Component.translatable("message.noellesroles.fog.warning_15s").withStyle(ChatFormatting.RED);
                    if (player instanceof ServerPlayer sp) {
                        sp.displayClientMessage(msg, true);
                    }
                }
                player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, false, false, false));
            } else {
                Vec3 center = new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                Vec3 away = player.position().subtract(center);
                Vec3 flat = new Vec3(away.x, 0, away.z);
                if (flat.lengthSqr() < 1.0e-3) {
                    flat = new Vec3(player.getRandom().nextDouble() - 0.5, 0, player.getRandom().nextDouble() - 0.5);
                }
                flat = flat.normalize().scale(0.55);
                player.setDeltaMovement(flat.x, 0.18, flat.z);
                player.hurtMarked = true;
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 1, false, false, false));
                if (player instanceof ServerPlayer sp && player.tickCount % 20 == 0) {
                    sp.displayClientMessage(Component.translatable("message.noellesroles.fog.denied"), true);
                }
            }
        }
    }
}
