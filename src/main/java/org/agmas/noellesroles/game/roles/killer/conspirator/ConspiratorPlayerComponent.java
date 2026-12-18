// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.conspirator;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.detective.AgentPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
public class ConspiratorPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<ConspiratorPlayerComponent> KEY = ModComponents.CONSPIRATOR;
    public static final int DEATH_COUNTDOWN = 10 * 20;
    private final Player player;
    public static class TargetInfo {
        public UUID targetPlayer;
        public ResourceLocation guessedRole;
        public String targetName;
        public int deathCountdown;
        public boolean guessCorrect;
        public TargetInfo(UUID targetPlayer, ResourceLocation guessedRole, String targetName) {
            this.targetPlayer = targetPlayer;
            this.guessedRole = guessedRole;
            this.targetName = targetName;
            this.deathCountdown = 0;
            this.guessCorrect = false;
        }
    }
    public List<TargetInfo> targetList = new ArrayList<>();
    public boolean hasKilled = false;
    public int wrongGuessCount = 0;
    public static final int MAX_WRONG_GUESSES = 3;
    public ConspiratorPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        this.targetList.clear();
        this.hasKilled = false;
        this.wrongGuessCount = 0;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public boolean hasBeenGuessedToDie(UUID targetUuid) {
        if (targetUuid == null || !(player instanceof ServerPlayer))
            return false;
        Player target = resolvePlayer(targetUuid);
        if (target == null)
            return false;
        for (TargetInfo targetInfo : targetList) {
            if (targetUuid.equals(targetInfo.targetPlayer)) {
                if (targetInfo.guessCorrect && targetInfo.deathCountdown > 0) { return true; }
            }
        }
        return false;
    }
    private Player resolvePlayer(UUID targetUuid) {
        if (targetUuid == null || player == null) {
            return null;
        }
        Player target = player.level().getPlayerByUUID(targetUuid);
        if (target == null && player instanceof ServerPlayer sp && sp.getServer() != null) {
            target = sp.getServer().getPlayerList().getPlayer(targetUuid);
        }
        return target;
    }
    public boolean makeGuess(UUID targetUuid, ResourceLocation roleId) {
        if (targetUuid == null || roleId == null || !(player instanceof ServerPlayer serverPlayer))
            return false;
        if (io.wifi.starrailexpress.api.TargetSelectionFilter.isRoleProtected(roleId)
                || io.wifi.starrailexpress.api.TargetSelectionFilter.isServerTargetBlocked(player, targetUuid)) {
            return false;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.CONSPIRATOR)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        if (targetUuid.equals(player.getUUID())) {
            return false;
        }
        Player target = resolvePlayer(targetUuid);
        if (target == null || target == player || !GameUtils.isPlayerAliveAndSurvival(target))
            return false;
        if (gameWorld.isKillerTeam(target))
            return false;
        SRERole actualRole = gameWorld.getRole(target);
        if (actualRole == null)
            return false;
        TargetInfo existingTarget = null;
        for (TargetInfo targetInfo : targetList) {
            if (targetUuid.equals(targetInfo.targetPlayer)) {
                existingTarget = targetInfo;
                break;
            }
        }
        if (existingTarget != null && existingTarget.guessCorrect) {
            return false;
        }
        ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
        String targetName = target.getName().getString();
        broadcastGuessTrace();
        if (existingTarget != null) {
            existingTarget.guessedRole = roleId;
        } else {
            TargetInfo newTarget = new TargetInfo(targetUuid, roleId, targetName);
            targetList.add(newTarget);
        }
        if (actualRole.identifier().equals(roleId)) {
            if (existingTarget != null) {
                existingTarget.guessCorrect = true;
                existingTarget.deathCountdown = DEATH_COUNTDOWN;
            } else {
                TargetInfo newTarget = targetList.get(targetList.size() - 1);
                newTarget.guessCorrect = true;
                newTarget.deathCountdown = DEATH_COUNTDOWN;
            }
            final var playerShopComponent = SREPlayerShopComponent.KEY.get(player);
            playerShopComponent.replaceBalance(100 + playerShopComponent.balance, LedgerCategory.MODIFIER_EFFECT);
            playerShopComponent.sync();
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.conspirator.correct", targetName)
                            .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
            if (target instanceof ServerPlayer targetServer) {
                targetServer.displayClientMessage(Component.translatable("message.noellesroles.conspirator.cursed")
                                .withStyle(ChatFormatting.DARK_PURPLE), true);
                if (gameWorld.isRole(target, ModRoles.AGENT)) {
                    target.displayClientMessage(Component.translatable("message.noellesroles.conspirator.cursed.known",
                                            this.player.getName()).withStyle(ChatFormatting.DARK_PURPLE), true);
                    AgentPlayerComponent.KEY.get(target).triggerConspiratorInstinct(20 * 20);
                }
            }
            this.sync();
            return true;
        } else {
            this.wrongGuessCount++;
            if (this.wrongGuessCount >= MAX_WRONG_GUESSES) {
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.conspirator.too_many_wrong")
                                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), true);
                ResourceLocation deathReason = Noellesroles.id("conspiracy_backfire");
                this.targetList.clear();
                this.sync();
                GameUtils.killPlayer(player, true, null, deathReason);
                return false;
            }
            int remainingGuesses = MAX_WRONG_GUESSES - this.wrongGuessCount;
            serverPlayer.displayClientMessage(Component
                            .translatable("message.noellesroles.conspirator.wrong_with_count", targetName, remainingGuesses)
                            .withStyle(ChatFormatting.RED), true);
            this.sync();
            return false;
        }
    }
    public int getCountdownSeconds() {
        int minCountdown = 0;
        for (TargetInfo targetInfo : targetList) {
            if (targetInfo.deathCountdown > 0 && (minCountdown == 0 || targetInfo.deathCountdown < minCountdown)) {
                minCountdown = targetInfo.deathCountdown;
            }
        }
        return minCountdown / 20;
    }
    public boolean isTargetAlive(UUID targetUuid) {
        if (targetUuid == null)
            return false;
        Player target = resolvePlayer(targetUuid);
        return target != null && GameUtils.isPlayerAliveAndSurvival(target);
    }
    public boolean hasAnyTargetAlive() {
        for (TargetInfo targetInfo : targetList) {
            if (isTargetAlive(targetInfo.targetPlayer)) { return true; }
        }
        return false;
    }
    public void sync() { ModComponents.CONSPIRATOR.sync(this.player); }
    @Override public void serverTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.CONSPIRATOR)) {
            if (!targetList.isEmpty() || hasKilled || wrongGuessCount != 0) {
                init();
            }
            return;
        }
        boolean needsSync = false;
        for (int i = targetList.size() - 1; i >= 0; i--) {
            TargetInfo targetInfo = targetList.get(i);
            if (targetInfo.targetPlayer == null) {
                targetList.remove(i);
                needsSync = true;
                continue;
            }
            Player target = resolvePlayer(targetInfo.targetPlayer);
            if (target != null && !GameUtils.isPlayerAliveAndSurvival(target)) {
                targetList.remove(i);
                needsSync = true;
                continue;
            }
            if (!targetInfo.guessCorrect) {
                if (target == null) {
                    targetList.remove(i);
                    needsSync = true;
                }
                continue;
            }
            if (targetInfo.deathCountdown > 0) {
                targetInfo.deathCountdown--;
                if (targetInfo.deathCountdown % 20 == 0) {
                    needsSync = true;
                    if (targetInfo.deathCountdown > 0 && target instanceof ServerPlayer targetServer) {
                        targetServer.displayClientMessage(Component
                                        .translatable("message.noellesroles.conspirator.countdown",
                                                targetInfo.deathCountdown / 20).withStyle(ChatFormatting.DARK_PURPLE), true);
                    }
                }
            }
            if (targetInfo.deathCountdown <= 0) {
                if (target != null && GameUtils.isPlayerAliveAndSurvival(target)) {
                    ResourceLocation deathReason = Noellesroles.id("heart_attack");
                    GameUtils.killPlayer(target, true, player, deathReason);
                    spawnPurpleDeathEffect(target);
                    this.hasKilled = true;
                    if (player instanceof ServerPlayer serverPlayer) {
                        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.conspirator.killed",
                                                targetInfo.targetName).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD),
                                true);
                    }
                }
                targetList.remove(i);
                needsSync = true;
            }
        }
        if (needsSync) {
            this.sync();
        }
    }
    private void broadcastGuessTrace() {
        for (Player listener : player.level().players()) {
            if (listener instanceof ServerPlayer serverListener) {
                serverListener.playNotifySound(SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.MASTER, 0.8F, 0.55F);
            }
        }
    }
    private void spawnPurpleDeathEffect(Player target) {
        if (!(target.level() instanceof net.minecraft.server.level.ServerLevel serverLevel)) { return; }
        double x = target.getX();
        double y = target.getY() + 1.0;
        double z = target.getZ();
        serverLevel.sendParticles(ParticleTypes.WITCH, x, y, z, 60, 0.5D, 0.8D, 0.5D, 0.15D);
        serverLevel.sendParticles(ParticleTypes.PORTAL, x, y, z, 40, 0.4D, 0.8D, 0.4D, 0.6D);
        serverLevel.sendParticles(ParticleTypes.DRAGON_BREATH, x, y, z, 30, 0.4D, 0.5D, 0.4D, 0.05D);
        serverLevel.playSound(null, x, y, z, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.MASTER, 0.7F, 0.5F);
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        ListTag targetListTag = new ListTag();
        for (TargetInfo targetInfo : targetList) {
            CompoundTag targetTag = new CompoundTag();
            if (targetInfo.targetPlayer != null) { targetTag.putUUID("targetPlayer", targetInfo.targetPlayer); }
            if (targetInfo.guessedRole != null) { targetTag.putString("guessedRole", targetInfo.guessedRole.toString()); }
            targetTag.putInt("deathCountdown", targetInfo.deathCountdown);
            targetTag.putBoolean("guessCorrect", targetInfo.guessCorrect);
            targetTag.putString("targetName", targetInfo.targetName);
            targetListTag.add(targetTag);
        }
        tag.put("targetList", targetListTag);
        tag.putBoolean("hasKilled", hasKilled);
        tag.putInt("wrongGuessCount", wrongGuessCount);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        targetList.clear();
        if (tag.contains("targetList")) {
            ListTag targetListTag = tag.getList("targetList", Tag.TAG_COMPOUND);
            for (int i = 0; i < targetListTag.size(); i++) {
                CompoundTag targetTag = targetListTag.getCompound(i);
                UUID targetPlayer = targetTag.contains("targetPlayer") ? targetTag.getUUID("targetPlayer") : null;
                ResourceLocation guessedRole = targetTag.contains("guessedRole")
                        ? ResourceLocation.tryParse(targetTag.getString("guessedRole"))
                        : null;
                String targetName = targetTag.getString("targetName");
                TargetInfo targetInfo = new TargetInfo(targetPlayer, guessedRole, targetName);
                targetInfo.deathCountdown = targetTag.getInt("deathCountdown");
                targetInfo.guessCorrect = targetTag.getBoolean("guessCorrect");
                targetList.add(targetInfo);
            }
        }
        this.hasKilled = tag.getBoolean("hasKilled");
        this.wrongGuessCount = tag.getInt("wrongGuessCount");
    }
}
