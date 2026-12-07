// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.recorder;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.*;
public class RecorderPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<RecorderPlayerComponent> KEY = ModComponents.RECORDER;
    private final Player player;
    private List<ResourceLocation> availableRoles = new ArrayList<>();
    private Map<UUID, ResourceLocation> guesses = new HashMap<>();
    private Map<UUID, String> startPlayers = new HashMap<>();
    private int wrongGuessCount = 0;
    private int MAX_WRONG_GUESSES = 5;
    private boolean rolesInitialized = false;
    public int requiredCorrectCount = 0;
    public RecorderPlayerComponent(Player player) { this.player = player; }
    @Override public void init() {
        this.guesses.clear();
        this.availableRoles.clear();
        this.startPlayers.clear();
        this.wrongGuessCount = 0;
        this.rolesInitialized = false;
        this.MAX_WRONG_GUESSES = 5;
        ModComponents.RECORDER.sync(this.player);
    }
    public void initRecorder() {
        int totalPlayers = SREGameWorldComponent.KEY.get(player.level()).getPlayerCount();
        this.requiredCorrectCount = getRequiredCorrectCount(totalPlayers);
        this.MAX_WRONG_GUESSES = 5;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public List<ResourceLocation> getAvailableRoles() { return availableRoles; }
    public boolean hasGuessed(UUID playerUUID) {
        return this.guesses.containsKey(playerUUID) && this.guesses.get(playerUUID) != null;
    }
    public Map<UUID, String> getStartPlayers() { return startPlayers; }
    public void setAvailableRoles(List<ResourceLocation> roles) {
        this.availableRoles = roles;
        this.rolesInitialized = true;
    }
    public void addGuess(UUID targetUuid, ResourceLocation roleId) {
        if (!(player instanceof ServerPlayer serverPlayer) || targetUuid == null || roleId == null)
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isSkillAvailable
                || !gameWorld.isRole(serverPlayer, ModRoles.RECORDER)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return;
        }
        if (serverPlayer.hasEffect(ModEffects.SAFE_TIME)
                || serverPlayer.hasEffect(ModEffects.SKILL_BANED)
                || serverPlayer.hasEffect(ModEffects.SKILL_FREEZED)) {
            return;
        }
        if (serverPlayer.getCooldowns().isOnCooldown(ModItems.WRITTEN_NOTE))
            return;
        if (targetUuid.equals(serverPlayer.getUUID()))
            return;
        if (!SREItemUtils.hasItem(serverPlayer, ModItems.WRITTEN_NOTE))
            return;
        if (guesses.containsKey(targetUuid)) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.recorder.already_guessed")
                            .withStyle(ChatFormatting.RED), true);
            return;
        }
        Player target = player.level().getPlayerByUUID(targetUuid);
        SRERole actualRole = target != null ? gameWorld.getRole(target) : gameWorld.getRole(targetUuid);
        if (actualRole == null && !startPlayers.containsKey(targetUuid)) {
            return;
        }
        boolean isCorrect = actualRole != null && actualRole.identifier().equals(roleId);
        int playerCount = gameWorld.getPlayerCount();
        int cooldownSeconds;
        if (playerCount < 10) {
            cooldownSeconds = 5;
        } else if (playerCount < 15) {
            cooldownSeconds = 8;
        } else if (playerCount < 20) {
            cooldownSeconds = 10;
        } else if (playerCount < 30) {
            cooldownSeconds = 12;
        } else { cooldownSeconds = 15; }
        serverPlayer.getCooldowns().addCooldown(ModItems.WRITTEN_NOTE, cooldownSeconds * 20);
        if (isCorrect) {
            guesses.put(targetUuid, roleId);
            sync();
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.recorder.correct_guess")
                            .withStyle(ChatFormatting.GREEN), true);
            checkWinCondition();
        } else {
            wrongGuessCount++;
            sync();
            serverPlayer.displayClientMessage(Component
                            .translatable("message.noellesroles.recorder.wrong_guess", wrongGuessCount, MAX_WRONG_GUESSES)
                            .withStyle(ChatFormatting.RED), true);
            if (wrongGuessCount >= MAX_WRONG_GUESSES) {
                GameUtils.killPlayer(player, true, null, Noellesroles.id("recorder_mistake"));
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.recorder.died_from_mistakes")
                                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), false);
            }
        }
    }
    public Map<UUID, ResourceLocation> getGuesses() { return guesses; }
    public int getCorrectGuesses() { return guesses.size(); }
    private void checkWinCondition() {
        if (!(player instanceof ServerPlayer))
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        int correctGuesses = guesses.size();
        var players = player.level().players();
        int totalPlayers = 0;
        for (Player pplayer : players) {
            if (gameWorld.getRole(pplayer) != null) { totalPlayers++; }
        }
        int maxPossible = Math.max(1, totalPlayers - 1);
        int requiredCorrect = this.requiredCorrectCount;
        if (requiredCorrect > maxPossible)
            requiredCorrect = maxPossible;
        if (requiredCorrect < 1)
            requiredCorrect = 1;
        if (this.requiredCorrectCount != requiredCorrect) {
            this.requiredCorrectCount = requiredCorrect;
            this.sync();
        }
        if (correctGuesses >= requiredCorrect) {
            if (player.level() instanceof ServerLevel serverLevel) {
                RoleUtils.customWinnerWin(serverLevel, GameUtils.WinStatus.CUSTOM,
                        ModRoles.RECORDER_ID.getPath(), OptionalInt.of(ModRoles.RECORDER.color()));
            }
            for (Player p : player.level().players()) {
                p.displayClientMessage(Component.translatable("message.noellesroles.recorder.win", player.getName())
                                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
            }
        }
    }
    public int getRequiredCorrectCount(int totalPlayers) {
        if (totalPlayers <= 8)
            return 5;
        if (totalPlayers <= 12) { return 6; }
        if (totalPlayers <= 18) { return 7; }
        if (totalPlayers <= 24) { return 8; }
        if (totalPlayers <= 27)
            return 9;
        if (totalPlayers <= 32)
            return 10;
        return totalPlayers / 3;
    }
    @Override public void serverTick() {
        if (!rolesInitialized && player instanceof ServerPlayer) {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
            if (gameWorld.isRunning() && gameWorld.isRole(player, ModRoles.RECORDER)) {
                initializeRoles();
            }
        }
    }
    public void initializeRoles() {
        if (!(player.level() instanceof ServerLevel))
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRole(player, ModRoles.RECORDER))
            return;
        boolean changed = !this.rolesInitialized;
        if (startPlayers.isEmpty()) {
            for (Player p : player.level().players()) {
                if (p.getUUID().equals(player.getUUID()))
                    continue;
                startPlayers.put(p.getUUID(), p.getName().getString());
            }
            changed = true;
        }
        updateAvailableRoles();
        this.rolesInitialized = true;
        if (changed) {
            sync();
        }
    }
    public void sync() {
        if (player != null && !player.level().isClientSide()) {
            ModComponents.RECORDER.sync(this.player);
        }
    }
    public void updateAvailableRoles() {
        if (!(player.level() instanceof ServerLevel))
            return;
    }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        requiredCorrectCount = tag.contains("requiredCorrectCount") ? tag.getInt("requiredCorrectCount") : 10;
        guesses.clear();
        if (tag.contains("guesses")) {
            CompoundTag guessesTag = tag.getCompound("guesses");
            for (String key : guessesTag.getAllKeys()) {
                try {
                    UUID targetUuid = UUID.fromString(key);
                    ResourceLocation roleId = ResourceLocation.tryParse(guessesTag.getString(key));
                    if (roleId != null) { guesses.put(targetUuid, roleId); }
                } catch (Exception e) {
                    Noellesroles.LOGGER.warn("Failed to parse recorder guess UUID '{}' in sync NBT", key, e);
                }
            }
        }
        startPlayers.clear();
        if (tag.contains("startPlayers")) {
            CompoundTag startPlayersTag = tag.getCompound("startPlayers");
            for (String key : startPlayersTag.getAllKeys()) {
                try {
                    UUID targetUuid = UUID.fromString(key);
                    String name = startPlayersTag.getString(key);
                    startPlayers.put(targetUuid, name);
                } catch (Exception e) {
                    Noellesroles.LOGGER.warn("Failed to parse recorder startPlayers UUID '{}' in sync NBT", key, e);
                }
            }
        }
        MAX_WRONG_GUESSES = tag.contains("MAX_WRONG_GUESSES") ? tag.getInt("MAX_WRONG_GUESSES") : 5;
        if (MAX_WRONG_GUESSES < 1)
            MAX_WRONG_GUESSES = 5;
        wrongGuessCount = tag.getInt("wrongGuessCount");
        rolesInitialized = tag.getBoolean("rolesInitialized");
    }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        CompoundTag guessesTag = new CompoundTag();
        for (Map.Entry<UUID, ResourceLocation> entry : guesses.entrySet()) {
            if (entry.getValue() != null) { guessesTag.putString(entry.getKey().toString(), entry.getValue().toString()); }
        }
        tag.put("guesses", guessesTag);
        CompoundTag startPlayersTag = new CompoundTag();
        for (Map.Entry<UUID, String> entry : startPlayers.entrySet()) {
            startPlayersTag.putString(entry.getKey().toString(), entry.getValue());
        }
        tag.put("startPlayers", startPlayersTag);
        tag.putInt("wrongGuessCount", wrongGuessCount);
        tag.putInt("MAX_WRONG_GUESSES", MAX_WRONG_GUESSES);
        tag.putInt("requiredCorrectCount", requiredCorrectCount);
        tag.putBoolean("rolesInitialized", rolesInitialized);
    }
    @Override public Player getPlayer() { return player; }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
