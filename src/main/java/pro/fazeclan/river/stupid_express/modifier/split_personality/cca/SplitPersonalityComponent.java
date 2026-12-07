// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.modifier.split_personality.cca;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.ServerTickRateManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.network.SplitBackCamera;
import java.util.UUID;
public class SplitPersonalityComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<SplitPersonalityComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(StupidExpress.id("split_personality"), SplitPersonalityComponent.class, SplitPersonalityComponent::new);
    public enum ChoiceType {
        NONE, BETRAY, SACRIFICE
    }
    @Override public void clientTick() {
        if (!isDeath) {
            if (temporaryRevivalStartTick > 1) {
                temporaryRevivalStartTick--;
            } else { baseTickCounter++; }
        }
    }
    private final Player player;
    private UUID mainPersonality;
    private UUID secondPersonality;
    private UUID currentActivePerson;
    private int baseTickCounter = 0;
    private int lastSwitchTick = 0;
    private int lastSyncTick = 0;
    private boolean pendingImportantSync = false;
    public int getLastSwitchTick() { return lastSwitchTick; }
    public SplitPersonalityComponent setLastSwitchTick(int lastSwitchTick) {
        this.lastSwitchTick = lastSwitchTick;
        pendingImportantSync = true;
        return this;
    }
    public int getBaseTickCounter() { return baseTickCounter; }
    private ChoiceType mainPersonalityChoice = ChoiceType.SACRIFICE;
    private ChoiceType secondPersonalityChoice = ChoiceType.SACRIFICE;
    private int temporaryRevivalStartTick = -1;
    public int getTemporaryRevivalStartTick() { return temporaryRevivalStartTick; }
    public void setTemporaryRevivalStartTick(int temporaryRevivalStartTick) {
        this.temporaryRevivalStartTick = temporaryRevivalStartTick;
        this.sync();
    }
    public boolean isDeath() { return isDeath; }
    public SplitPersonalityComponent setDeath(boolean death) {
        if (this.isDeath != death) {
            isDeath = death;
            CollisionRuntimeCache.invalidateEntity(this.player);
        }
        pendingImportantSync = true;
        return this;
    }
    private boolean isDeath = false;
    public SplitPersonalityComponent(Player player) { this.player = player; }
    public Player getPlayer() { return player; }
    public UUID getMainPersonality() { return mainPersonality; }
    public void setMainPersonality(UUID uuid) {
        this.mainPersonality = uuid;
        if (this.currentActivePerson == null) { this.currentActivePerson = uuid; }
        if (this.lastSwitchTick == 0) { this.lastSwitchTick = this.baseTickCounter; }
        pendingImportantSync = true;
    }
    public UUID getSecondPersonality() { return secondPersonality; }
    public void setSecondPersonality(UUID uuid) {
        this.secondPersonality = uuid;
        if (this.lastSwitchTick == 0) { this.lastSwitchTick = this.baseTickCounter; }
        pendingImportantSync = true;
    }
    public UUID getCurrentActivePerson() { return currentActivePerson; }
    public void setCurrentActivePerson(UUID uuid) {
        this.currentActivePerson = uuid;
        this.lastSwitchTick = this.baseTickCounter;
        pendingImportantSync = true;
        CollisionRuntimeCache.invalidateEntity(this.player);
    }
    public boolean isMainPersonality() { return mainPersonality != null && mainPersonality.equals(player.getUUID()); }
    public boolean isSecondPersonality() { return secondPersonality != null && secondPersonality.equals(player.getUUID()); }
    public boolean isCurrentlyActive() { return currentActivePerson != null && currentActivePerson.equals(player.getUUID()); }
    public boolean canSwitch() {
        if (!(player instanceof ServerPlayer)) { return false; }
        if (isDeath) { return false; }
        if (mainPersonality == null || secondPersonality == null) { return false; }
        if (this.temporaryRevivalStartTick > 0) { return false; }
        if (!SREGameWorldComponent.KEY.get(player.level()).isSkillAvailable) { return false; }
        ServerTickRateManager serverTickRateManager = player.level().getServer().tickRateManager();
        if (serverTickRateManager.isFrozen())
            return false;
        return isCurrentlyActive();
    }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    public void switchPersonality() {
        if (!canSwitch()) {
            if (player instanceof ServerPlayer serverPlayer) {
                int ticksLeft = 1200 - (baseTickCounter - lastSwitchTick);
                if (ticksLeft > 0) {
                    double secondsLeft = ticksLeft / 20.0;
                    serverPlayer.displayClientMessage(Component.translatable("msg.stupid_express.split_personality.cooldown",
                                            String.format("%.1f", secondsLeft)).withStyle(ChatFormatting.RED), true);
                }
            }
            return;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) { return; }
        UUID newActivePerson = currentActivePerson.equals(mainPersonality) ? secondPersonality : mainPersonality;
        Player otherPlayer = serverPlayer.serverLevel().getPlayerByUUID(
                currentActivePerson.equals(mainPersonality) ? secondPersonality : mainPersonality);
        if (otherPlayer == null || !(otherPlayer instanceof ServerPlayer otherServerPlayer)) {
            clear();
            WorldModifierComponent.KEY.get(player.level()).removeModifier(player.getUUID(), SEModifiers.SPLIT_PERSONALITY);
            return;
        }
        int currentTick = 0;
        this.baseTickCounter = currentTick;
        this.lastSwitchTick = currentTick;
        this.currentActivePerson = newActivePerson;
        pendingImportantSync = true;
        var otherComponent = SplitPersonalityComponent.KEY.get(otherPlayer);
        if (otherComponent != null) {
            otherComponent.baseTickCounter = currentTick;
            otherComponent.lastSwitchTick = currentTick;
            otherComponent.currentActivePerson = newActivePerson;
            otherComponent.pendingImportantSync = true;
        }
        updateGameModes(serverPlayer, otherServerPlayer, newActivePerson);
    }
    private void updateGameModes(ServerPlayer thisPlayer, ServerPlayer otherPlayer, UUID newActivePerson) {
        thisPlayer.stopRiding();
        otherPlayer.stopRiding();
        if (newActivePerson.equals(thisPlayer.getUUID())) {
            thisPlayer.setGameMode(GameType.ADVENTURE);
            thisPlayer.setCamera(thisPlayer);
            thisPlayer.displayClientMessage(Component.translatable("msg.stupid_express.split_personality.your_control")
                    .withStyle(ChatFormatting.YELLOW), true);
            otherPlayer.setGameMode(GameType.SPECTATOR);
            otherPlayer.setCamera(thisPlayer);
            otherPlayer.displayClientMessage(Component.translatable("msg.stupid_express.split_personality.lose_control")
                    .withStyle(ChatFormatting.GRAY), false);
        } else {
            otherPlayer.setGameMode(GameType.ADVENTURE);
            otherPlayer.setCamera(otherPlayer);
            otherPlayer.displayClientMessage(Component.translatable("msg.stupid_express.split_personality.your_control")
                    .withStyle(ChatFormatting.YELLOW), true);
            thisPlayer.setGameMode(GameType.SPECTATOR);
            thisPlayer.setCamera(otherPlayer);
            thisPlayer.displayClientMessage(Component.translatable("msg.stupid_express.split_personality.lose_control")
                    .withStyle(ChatFormatting.GRAY), true);
        }
    }
    public void setMainPersonalityChoice(ChoiceType choice) {
        this.mainPersonalityChoice = choice;
        sync();
    }
    public void setSecondPersonalityChoice(ChoiceType choice) {
        this.secondPersonalityChoice = choice;
        sync();
    }
    public ChoiceType getMainPersonalityChoice() { return mainPersonalityChoice; }
    public ChoiceType getSecondPersonalityChoice() { return secondPersonalityChoice; }
    public boolean bothMadeChoice() {
        return mainPersonalityChoice != ChoiceType.NONE && secondPersonalityChoice != ChoiceType.NONE;
    }
    public void init() {
        this.mainPersonality = null;
        this.secondPersonality = null;
        this.currentActivePerson = null;
        this.lastSwitchTick = 0;
        this.baseTickCounter = 0;
        this.mainPersonalityChoice = ChoiceType.NONE;
        this.secondPersonalityChoice = ChoiceType.NONE;
        this.temporaryRevivalStartTick = -1;
        this.isDeath = false;
        this.lastSyncTick = 0;
        this.pendingImportantSync = false;
        CollisionRuntimeCache.invalidateEntity(this.player);
        sync();
    }
    public void sync() {
        pendingImportantSync = false;
        KEY.sync(this.player);
    }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (tag.contains("main_personality")) {
            this.mainPersonality = tag.getUUID("main_personality");
        } else
            this.mainPersonality = null;
        if (tag.contains("second_personality")) {
            this.secondPersonality = tag.getUUID("second_personality");
        } else
            this.secondPersonality = null;
        if (tag.contains("current_active")) {
            this.currentActivePerson = tag.getUUID("current_active");
        } else
            this.currentActivePerson = null;
        if (tag.contains("last_switch_tick")) {
            this.lastSwitchTick = tag.getInt("last_switch_tick");
        } else if (tag.contains("last_switch_time")) { this.lastSwitchTick = 0; }
        if (tag.contains("main_choice")) { this.mainPersonalityChoice = ChoiceType.valueOf(tag.getString("main_choice")); }
        if (tag.contains("second_choice")) {
            this.secondPersonalityChoice = ChoiceType.valueOf(tag.getString("second_choice"));
        }
        if (tag.contains("is_death")) { this.isDeath = tag.getBoolean("is_death"); }
        if (tag.contains("temp_revival_start_tick")) {
            this.temporaryRevivalStartTick = tag.getInt("temp_revival_start_tick");
        } else if (tag.contains("temp_revival_start")) { this.temporaryRevivalStartTick = -1; }
        if (tag.contains("base_tick_counter")) { this.baseTickCounter = tag.getInt("base_tick_counter"); }
        this.lastSyncTick = this.baseTickCounter;
        this.pendingImportantSync = false;
        CollisionRuntimeCache.invalidateEntity(this.player);
    }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (mainPersonality == null || secondPersonality == null)
            return;
        if (this.mainPersonality != null) { tag.putUUID("main_personality", this.mainPersonality); }
        if (this.secondPersonality != null) { tag.putUUID("second_personality", this.secondPersonality); }
        if (this.currentActivePerson != null) { tag.putUUID("current_active", this.currentActivePerson); }
        tag.putInt("last_switch_tick", this.lastSwitchTick);
        tag.putString("main_choice", this.mainPersonalityChoice.name());
        tag.putString("second_choice", this.secondPersonalityChoice.name());
        tag.putBoolean("is_death", this.isDeath);
        tag.putInt("temp_revival_start_tick", this.temporaryRevivalStartTick);
        tag.putInt("base_tick_counter", this.baseTickCounter);
    }
    @Override public void serverTick() {
        if (mainPersonality == null || secondPersonality == null) {
            if (mainPersonality != secondPersonality) { clear(); }
            return;
        }
        if (!(this.player instanceof ServerPlayer sp))
            return;
        if (!WorldModifierComponent.KEY.get(player.level()).isModifier(player, SEModifiers.SPLIT_PERSONALITY)) {
            clear();
            return;
        }
        boolean needsSync = false;
        if (pendingImportantSync) {
            needsSync = true;
            pendingImportantSync = false;
        }
        if (getTemporaryRevivalStartTick() > 0) {
            if (this.getTemporaryRevivalStartTick() == 1) {
                this.setTemporaryRevivalStartTick(-1);
                if (GameUtils.isPlayerAliveAndSurvival(player)) {
                    ServerPlayNetworking.send(sp, new SplitBackCamera());
                    this.init();
                    WorldModifierComponent modifierComponent = WorldModifierComponent.KEY.get(player.level());
                    modifierComponent.removeModifier(player.getUUID(), SEModifiers.SPLIT_PERSONALITY);
                    var deathReason = StupidExpress.id("split_personality");
                    GameUtils.killPlayer(player, true, null, deathReason);
                    player.displayClientMessage(net.minecraft.network.chat.Component
                                    .translatable("msg.stupid_express.split_personality.almostdead")
                                    .withStyle(ChatFormatting.RED), true);
                }
            }
            temporaryRevivalStartTick = temporaryRevivalStartTick - 1;
            if (temporaryRevivalStartTick % 60 == 0) { needsSync = true; }
            if (needsSync) { this.sync(); }
            return;
        }
        if (isDeath) { return; }
        baseTickCounter++;
        if (mainPersonality != null && secondPersonality != null) {
            int ticksSinceLastSwitch = baseTickCounter - lastSwitchTick;
            if (ticksSinceLastSwitch >= 1200) {
                switchPersonality();
                needsSync = true;
            } else if (ticksSinceLastSwitch >= 1100) { pendingImportantSync = true; }
        }
        if (currentActivePerson != null && player instanceof ServerPlayer serverPlayer) { handleNormalMode(serverPlayer); }
        int ticksSinceLastSync = baseTickCounter - lastSyncTick;
        if (needsSync || ticksSinceLastSync >= 200) {
            sync();
            lastSyncTick = baseTickCounter;
        }
    }
    private void handleNormalMode(ServerPlayer serverPlayer) {
        if (!currentActivePerson.equals(player.getUUID())) {
            if (serverPlayer.gameMode.getGameModeForPlayer() != GameType.SPECTATOR) {
                serverPlayer.setGameMode(GameType.SPECTATOR);
            }
            Player activePlayer = serverPlayer.serverLevel().getPlayerByUUID(currentActivePerson);
            if (activePlayer != null && serverPlayer.getCamera() != activePlayer) {
                serverPlayer.setCamera(activePlayer);
            } else {
                if (activePlayer == null) {
                    WorldModifierComponent.KEY.get(serverPlayer.level()).removeModifier(serverPlayer.getUUID(),
                            SEModifiers.SPLIT_PERSONALITY);
                    this.clear();
                    serverPlayer.setGameMode(GameType.ADVENTURE);
                }
            }
        } else {
            if (serverPlayer.gameMode.getGameModeForPlayer() == GameType.SPECTATOR) {
                serverPlayer.setGameMode(GameType.ADVENTURE);
                serverPlayer.setCamera(serverPlayer);
            }
        }
    }
    @Override public void clear() { this.init(); }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
