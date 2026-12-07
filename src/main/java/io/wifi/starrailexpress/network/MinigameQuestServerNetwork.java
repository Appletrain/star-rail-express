// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network;
import io.wifi.starrailexpress.content.block_entity.MinigameQuestBlockEntity;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
public class MinigameQuestServerNetwork {
    public static void register() {
        ServerPlayNetworking.registerGlobalReceiver(MinigameQuestPayload.SaveConfig.TYPE,
                MinigameQuestServerNetwork::handleSaveConfig);
        ServerPlayNetworking.registerGlobalReceiver(MinigameQuestPayload.CompleteGame.TYPE,
                MinigameQuestServerNetwork::handleCompleteGame);
    }
    private static void handleSaveConfig(MinigameQuestPayload.SaveConfig payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        player.getServer().execute(() -> {
            if (!player.isCreative() || !player.hasPermissions(2)) { return; }
            BlockPos pos = payload.pos();
            if (pos == null || !player.level().isLoaded(pos)) { return; }
            BlockEntity be = player.level().getBlockEntity(pos);
            if (be instanceof MinigameQuestBlockEntity questBe) {
                questBe.loadConfigFromTag(payload.data());
                questBe.sync();
            }
        });
    }
    private static void handleCompleteGame(MinigameQuestPayload.CompleteGame payload, ServerPlayNetworking.Context context) {
        ServerPlayer player = context.player();
        player.getServer().execute(() -> {
            if (!(player.level() instanceof net.minecraft.server.level.ServerLevel level)) { return; }
            BlockPos pos = payload.pos();
            if (pos == null || !level.isLoaded(pos) || pos.distToCenterSqr(player.position()) > 64.0) { return; }
            BlockEntity be = level.getBlockEntity(pos);
            if (!(be instanceof MinigameQuestBlockEntity questBe)) { return; }
            var game = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(level);
            var mgComp = io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent.KEY.get(player);
            boolean running = game != null && game.isRunning();
            String blockMinigameId = questBe.getMinigameId();
            if (questBe.isSabotageTrigger()) {
                if (!running || player.isSpectator()
                        || !io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) { return; }
                var role = game.getRole(player);
                if (role == null || (!role.isKiller() && !role.canUseSabotage())) { return; }
                long now = level.getGameTime();
                if (questBe.isSabotageOnCooldown(now)) {
                    player.displayClientMessage(
                            net.minecraft.network.chat.Component.translatable("message.sre.sabotage_cooldown"), true);
                    return;
                }
                if (!mgComp.consumeActiveSession(player, pos, blockMinigameId, true)) { return; }
                questBe.setLastSabotageTime(now);
                org.agmas.noellesroles.scene.SceneEventManager.startSabotage(level, questBe.getSabotageDuration() * 20);
                level.playSound(null, pos, net.minecraft.sounds.SoundEvents.ELDER_GUARDIAN_CURSE,
                        net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
                return;
            }
            if (running) {
                if (player.isSpectator()
                        || !io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) { return; }
                boolean questEnabled = io.wifi.starrailexpress.cca.AreasWorldComponent.KEY
                        .get(level).areasSettings.minigameQuestEnabled;
                boolean verified;
                if (questEnabled) {
                    verified = mgComp.onMinigameBlockCompleted(player, pos,
                            io.wifi.starrailexpress.game.GameConstants.MINIGAME_TASK_TOKEN_REWARD, blockMinigameId);
                } else { verified = mgComp.consumeActiveSession(player, pos, blockMinigameId, false); }
                if (!verified) { return; }
            } else {
                if (!mgComp.consumeActiveSession(player, pos, blockMinigameId, false)) { return; }
            }
            level.blockEvent(pos, questBe.getBlockState().getBlock(), 1, 0);
            questBe.setChanged();
            double cx = pos.getX() + 0.5;
            double cy = pos.getY() + 0.5;
            double cz = pos.getZ() + 0.5;
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER, cx, cy, cz, 24, 0.4, 0.5, 0.4, 0.0);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.TOTEM_OF_UNDYING,
                    cx, cy + 0.3, cz, 18, 0.4, 0.5, 0.4, 0.15);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, cx, cy + 0.5, cz, 10, 0.3, 0.4, 0.3, 0.05);
            level.playSound(null, pos, net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP,
                    net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 1.2F);
        });
    }
    public static void sendOpenConfig(ServerPlayer player, BlockPos pos, MinigameQuestBlockEntity entity) {
        CompoundTag data = new CompoundTag();
        data.putString("MinigameId", entity.getMinigameId());
        data.putInt("MarkerColor", entity.getMarkerColor());
        data.putBoolean("IsTaskMarker", entity.isTaskMarker());
        data.putBoolean("IsSabotageTrigger", entity.isSabotageTrigger());
        data.putInt("SabotageDuration", entity.getSabotageDuration());
        data.putInt("SabotageCooldown", entity.getSabotageCooldown());
        ServerPlayNetworking.send(player, new MinigameQuestPayload.OpenConfig(pos, data));
    }
}
