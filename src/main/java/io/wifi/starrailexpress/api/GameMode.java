// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import io.wifi.starrailexpress.game.ProductionBalance;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents;
import io.wifi.starrailexpress.DeathInfo;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.replay.GameReplayData;
import io.wifi.starrailexpress.api.replay.GameReplayManager;
import io.wifi.starrailexpress.api.replay.board.ReplayBoardService;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.compat.TrainVoicePlugin;
import io.wifi.starrailexpress.content.command.ListRoleInRoundCommand;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.*;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.BreakArmorPayload;
import io.wifi.starrailexpress.network.PlayerDeathPayload;
import io.wifi.starrailexpress.network.TriggerScreenEdgeEffectPayload;
import io.wifi.starrailexpress.progression.ProgressionDataManager;
import io.wifi.starrailexpress.rules.ArmorRules;
import io.wifi.starrailexpress.rules.ReplayRules;
import io.wifi.starrailexpress.stats.PlayerStats;
import io.wifi.starrailexpress.stats.PlayerStatsManager;
import io.wifi.starrailexpress.util.BrokenGunDropUtils;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;
import java.awt.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
public abstract class GameMode {
    public final ResourceLocation identifier;
    public final int defaultStartTime;
    public final int minPlayerCount;
    GameModeDefinition definition;
    public final GameModeDefinition definition() {
        return definition != null ? definition : new GameModeDefinition(this, () -> this);
    }
    public long safeTimeStarted = 0;
    public boolean canPickBodyContent() {
        return false;
    };
    public boolean shouldGiveKillerBalance(Player victim, Player killer, ResourceLocation deathReason) {
        var result = ShouldGiveKillerBalance.EVENT.invoker().shouldGiveKillerBalance(victim, killer, deathReason);
        if (result == TrueFalseResult.FALSE)
            return false;
        if (result == TrueFalseResult.TRUE)
            return true;
        var killerRole = RoleUtils.getPlayerRole(killer);
        if (!killerRole.canEarnKillerCoinAwardsFromKills()) { return false; }
        return true;
    }
    public boolean cantSeeBodyContent() {
        return false;
    };
    public boolean canSeeBodyContent() {
        return false;
    };
    public GameMode(ResourceLocation identifier, int defaultStartTime, int minPlayerCount) {
        this.identifier = identifier;
        this.defaultStartTime = defaultStartTime;
        this.minPlayerCount = minPlayerCount;
    }
    public void writeToNbt(CompoundTag nbtCompound, HolderLookup.Provider wrapperLookup) {
    }
    public void writeClientData(CompoundTag tag, HolderLookup.Provider registries, ServerPlayer recipient) {
    }
    public void readFromNbt(CompoundTag nbtCompound, HolderLookup.Provider wrapperLookup) {
    }
    public void tickCommonGameLoop(Level level) {
    }
    public void tickClientGameLoop(Level level) {
    }
    public boolean shouldRecordPlayerStats() { return false; }
    public boolean isRoleSelectionPending() { return false; }
    public boolean allowSpectatorRoles(ServerPlayer viewer) { return true; }
    public boolean revealFinalRoles() { return true; }
    public boolean requiresAssignedRole() { return true; }
    public boolean onlyOneWinner() { return this.isLooseEndMode(); }
    public boolean isLooseEndMode() { return false; }
    public void recordPlayerStats(ServerLevel serverWorld, SREGameWorldComponent gameComponent,
            ArrayList<ServerPlayer> readyPlayerList) {
        if (!isRoleSelectionPending() && shouldRecordPlayerStats()) {
            GameUtils.recordPlayerStats(serverWorld, gameComponent, readyPlayerList);
        }
    }
    public void gameStarted(ServerLevel serverWorld, SREGameWorldComponent gameComponent,
            ArrayList<ServerPlayer> readyPlayerList) {
        int SAFE_TIME_COOLDOWN = SREConfig.instance().safeTimeCooldown * 20;
        safeTimeStarted = 0;
        if (hasSafeTime()) {
            if (autoTriggerGameTrueStarted()) { safeTimeStarted = serverWorld.getGameTime(); }
            GameUtils.addItemCooldowns(serverWorld, SAFE_TIME_COOLDOWN);
        }
        GameUtils.executeFunction(serverWorld.getServer().createCommandSourceStack(),
                "harpymodloader:start_game_" + AreasWorldComponent.KEY.get(serverWorld).mapName);
    }
    public boolean autoTriggerGameTrueStarted() { return true; }
    public boolean enableEnvironmentDetection() { return true; }
    public boolean enablePlayAreaDetections() { return true; }
    public boolean isInOpeningSafeTime(ServerLevel level) {
        if (this.safeTimeStarted <= 0 || level == null) { return false; }
        int duration = SREConfig.instance().safeTimeCooldown * 20;
        return duration > 0 && (level.getGameTime() - this.safeTimeStarted) < duration;
    }
    public void tickServerSafeTimeChecker(ServerLevel serverWorld, SREGameWorldComponent gameCCA) {
        if (safeTimeStarted > 10) {
            if (serverWorld.getGameTime() - safeTimeStarted >= SREConfig.instance().safeTimeCooldown * 20) {
                safeTimeStarted = 0;
                OnGameTrueStarted.EVENT.invoker().onGameTrueStarted(serverWorld);
                SRE.LOGGER.info("-".repeat(20));
                SRE.LOGGER.info("Game True Started after Safe Time!");
                SRE.LOGGER.info("-".repeat(20));
                if (SREConfig.instance().logGameEvent) {
                    SRE.LOGGER.info("-".repeat(20));
                    SRE.LOGGER.info(ListRoleInRoundCommand.generateRoleInRoundText(serverWorld).getString()
                            .replaceAll("\n", "; "));
                    SRE.LOGGER.info("-".repeat(20));
                }
            }
        }
    }
    public void tickServerGameLoop(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        tickServerSafeTimeChecker(serverWorld, gameWorldComponent);
    }
    public abstract void initializeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players);
    public void beforeInitializeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players) {
        GameUtils.baseInitialize(serverWorld, gameWorldComponent, players);
        safeTimeStarted = 0;
    }
    public void finalizeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
    }
    public void resetServerState() { safeTimeStarted = 0; }
    public boolean hasSafeTime() { return true; }
    public boolean hasMood() { return true; }
    public Component getName() {
        String gameModeId = this.identifier.getPath();
        return Component.translatableWithFallback("hud.sre.tip.gamemode." + gameModeId, gameModeId);
    }
    public void afterInitializeGame(ServerLevel serverWorld, SREGameWorldComponent gameComponent,
            ArrayList<ServerPlayer> readyPlayerList) {
        boolean pending = isRoleSelectionPending();
        SRE.REPLAY_MANAGER.initializeReplay(readyPlayerList, pending ? new HashMap<>() : gameComponent.getRoles());
        SRE.REPLAY_MANAGER.addEvent(GameReplayData.EventType.GAME_START, null, null, null, null);
        if (!pending) SRE.REPLAY_MANAGER.updateRolesFromComponent(gameComponent);
    }
    public void stopGame(ServerLevel world) {
    }
    public void recordWinStats(ServerLevel world, SREGameRoundEndComponent roundEnd, SREGameWorldComponent gameComponent) {
        if (!isRoleSelectionPending() && shouldRecordPlayerStats()) {
            GameUtils.recordWinStats(world, roundEnd, gameComponent, this.onlyOneWinner());
        }
    }
    public void showReplay(ServerLevel world, SREGameRoundEndComponent roundEnd, SREGameWorldComponent gameComponent) {
        if (!revealFinalRoles()) return;
        if (SREConfig.instance().sendChatReplayOnGameEnd) {
            Component text = SRE.REPLAY_MANAGER.generateReplay();
            for (ServerPlayer player : world.players()) { GameReplayManager.sendSystemMessage(player, text); }
        }
        ReplayBoardService.showDefault(world, SRE.REPLAY_MANAGER);
    }
    public void limitSpectatorPlayer(ServerPlayer player, SREGameWorldComponent gameWorldComponent, AreasWorldComponent areas) {
        if (!AllowSpectatorPlayerInAreas.EVENT.invoker().allowInAreas(player)) {
            GameUtils.limitPlayerToBox(player, areas.getPlayArea());
        }
    }
    public void killPlayer(Player victim, boolean spawnBody, @Nullable Player _killer,
            ResourceLocation deathReason, boolean forceDeath) {
        int entered = 0;
        try {
            for (var scope : deathScopes) {
                scope.enter(victim, forceDeath);
                entered++;
            }
        Player trueKiller = EarlyKillPlayer.FIND_KILLER_EVENT.invoker().findTrueKiller(victim, _killer, deathReason, forceDeath);
        Player killer;
        if (trueKiller != null)
            killer = trueKiller;
        else
            killer = _killer;
        _killer = killer;
        // Snapshot before any death listener can reassign the target. Only confirmed kills earn the supplement.
        boolean executionTarget = !forceDeath && ProductionBalance.executionTarget(killer, victim);
        {
            var c = OnKillPlayerTriggered.EVENT.invoker().onKillPlayerTriggered(victim, spawnBody, killer, deathReason,
                    forceDeath);
            if (c != null && c.isFalse() && (!forceDeath))
                return;
        }
        if (!forceDeath && killer != null && killer != victim && victim.level() instanceof ServerLevel sl) {
            if (killer.hasEffect(org.agmas.noellesroles.init.ModEffects.SAFE_TIME) || isInOpeningSafeTime(sl)) {
                if (victim instanceof ServerPlayer serverVictim) {
                    SRE.REPLAY_MANAGER.recordPlayerNotKilled(killer, serverVictim, deathReason);
                }
                return;
            }
        }
        SREPlayerPsychoComponent psychocca = SREPlayerPsychoComponent.KEY.get(victim);
        if (killer != null && killer instanceof ServerPlayer serverPlayer) {
            final var triggerScreenEdgeEffectPayload = new TriggerScreenEdgeEffectPayload(Color.RED.getRGB(), 600, 0.6f);
            ServerPlayNetworking.send(serverPlayer, triggerScreenEdgeEffectPayload);
        }
        boolean canDeath = true;
        Component deathMessageComponent = Component.translatable("message.death_reason.null");
        if (victim instanceof ServerPlayer serverVictim) {
            deathMessageComponent = SRE.REPLAY_MANAGER.recordPlayerKill(killer != null ? killer.getUUID() : null,
                    serverVictim.getUUID(), deathReason);
        }
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(victim.level());
        SRERole role = gameWorldComponent.getRole(victim);
        if (role == null) { return; }
        if (killer != null) {
            if (shouldReloadDerringer(victim, killer, deathReason)) { GameUtils.refillDerringer(killer, true); }
        }
        if (killer != null) {
            if (killer instanceof ServerPlayer spkiller) {
                if (victim instanceof ServerPlayer spvictim) {
                    OnPlayerKilledPlayer.DeathReason eventDeathReason;
                    switch (deathReason.getPath()) {
                        case "derringer_shot":
                        case "revolver_shot":
                        case "gun_shot":
                            eventDeathReason = OnPlayerKilledPlayer.DeathReason.GUN_SHOOT;
                            break;
                        case "knife_stab":
                            eventDeathReason = OnPlayerKilledPlayer.DeathReason.KNIFE;
                            break;
                        case "grenade":
                            eventDeathReason = OnPlayerKilledPlayer.DeathReason.GRENADE;
                            break;
                        case "bat_hit":
                            eventDeathReason = OnPlayerKilledPlayer.DeathReason.BAT;
                            break;
                        case "poison":
                            eventDeathReason = OnPlayerKilledPlayer.DeathReason.POISON;
                            break;
                        case "arrow":
                            eventDeathReason = OnPlayerKilledPlayer.DeathReason.ARROW;
                            break;
                        case "trident":
                            eventDeathReason = OnPlayerKilledPlayer.DeathReason.TRIDENT;
                            break;
                        default:
                            eventDeathReason = OnPlayerKilledPlayer.DeathReason.UNKNOWN;
                    }
                    OnPlayerKilledPlayer.EVENT.invoker().playerKilled(spvictim, spkiller, eventDeathReason);
                    OnPlayerKilledPlayerIdentifier.EVENT.invoker().playerKilled(spvictim, spkiller, deathReason);
                }
            }
        }
        if (!forceDeath) {
            if (!role.allowDeath(victim, killer, deathReason, spawnBody)) {
                if (victim instanceof ServerPlayer serverVictim) {
                    SRE.REPLAY_MANAGER.recordPlayerNotKilled(killer, serverVictim, deathReason);
                }
                GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                return;
            }
            if (!AllowPlayerDeath.EVENT.invoker().allowDeath(victim, deathReason)) {
                if (victim instanceof ServerPlayer serverVictim) {
                    SRE.REPLAY_MANAGER.recordPlayerNotKilled(killer, serverVictim, deathReason);
                }
                GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                return;
            }
            if (!AllowPlayerDeathWithKiller.EVENT.invoker().allowDeath(victim, killer, deathReason)) {
                if (victim instanceof ServerPlayer serverVictim) {
                    SRE.REPLAY_MANAGER.recordPlayerNotKilled(killer, serverVictim, deathReason);
                }
                GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                return;
            }
        }
        boolean checkShields = !forceDeath && !ArmorRules.isShieldPiercingShot(victim, killer, deathReason)
                && !ProductionBalance.contractAttack(_killer, victim);
        if (checkShields) {
            if (killer instanceof ServerPlayer spkiller) {
                SREArmorPlayerComponent bartenderPlayerComponent = SREArmorPlayerComponent.KEY.get(victim);
                if (bartenderPlayerComponent != null && bartenderPlayerComponent.getArmor() > 0) {
                    boolean cantDefend = ArmorRules.matchesCanStickArmor(new DeathInfo(victim, killer, deathReason));
                    if (!cantDefend) {
                        victim.displayClientMessage(Component.translatable("message.bartender.armor_broke_self")
                                .withStyle(ChatFormatting.YELLOW), true);
                        victim.playNotifySound(TMMSounds.ITEM_PSYCHO_ARMOUR, SoundSource.MASTER, 5.0F, 1.0F);
                        bartenderPlayerComponent.removeArmor();
                        SRE.REPLAY_MANAGER.breakArmor(victim.getUUID());
                        SRE.REPLAY_MANAGER.recordPlayerNotKilled(killer, victim, deathReason);
                        ServerPlayNetworking.send(spkiller,
                                new BreakArmorPayload(victim.getX(), victim.getY(), victim.getZ()));
                        OnShieldBroken.EVENT.invoker().onShieldBroken(victim, killer);
                        GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                        return;
                    }
                }
            }
            SREWeakArmorPlayerComponent weakArmorComponent = SREWeakArmorPlayerComponent.KEY.get(victim);
            if (weakArmorComponent != null && weakArmorComponent.getWeakArmor() > 0) {
                if (weakArmorComponent.canBlockDeathReason(deathReason)) {
                    weakArmorComponent.consumeWeakArmor();
                    victim.displayClientMessage(Component.translatable("message.bartender.weak_armor_broke_self")
                            .withStyle(ChatFormatting.YELLOW), true);
                    victim.playNotifySound(TMMSounds.ITEM_PSYCHO_ARMOUR, SoundSource.MASTER, 5.0F, 1.0F);
                    if (SRE.REPLAY_MANAGER != null) {
                        SRE.REPLAY_MANAGER.breakArmor(victim.getUUID());
                        SRE.REPLAY_MANAGER.recordPlayerNotKilled(killer, victim, deathReason);
                    }
                    if (killer instanceof ServerPlayer serverPlayer) {
                        ServerPlayNetworking.send(serverPlayer, new BreakArmorPayload(victim.getX(), victim.getY(), victim.getZ()));
                    }
                    OnShieldBroken.EVENT.invoker().onShieldBroken(victim, killer);
                    GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                    return;
                }
            }
        }
        if (psychocca.getPsychoTicks() > 0) {
            if (checkShields && !ArmorRules.bypassesPsychoArmor(deathReason) && psychocca.getArmour() > 0) {
                psychocca.setArmour(psychocca.getArmour() - 1);
                if (SRE.REPLAY_MANAGER != null) { SRE.REPLAY_MANAGER.breakArmor(victim.getUUID()); }
                victim.displayClientMessage(Component.translatable("message.bartender.armor_broke_self")
                        .withStyle(ChatFormatting.YELLOW), true);
                SRE.REPLAY_MANAGER.recordPlayerNotKilled(killer, victim, deathReason);
                if (killer instanceof ServerPlayer serverPlayer) {
                    ServerPlayNetworking.send(serverPlayer, new BreakArmorPayload(victim.getX(), victim.getY(), victim.getZ()));
                }
                psychocca.sync();
                victim.playNotifySound(TMMSounds.ITEM_PSYCHO_ARMOUR, SoundSource.MASTER, 5F, 1F);
                victim.displayClientMessage(Component.translatable("message.bartender.armor_broke_self")
                        .withStyle(ChatFormatting.YELLOW), true);
                GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                return;
            }
        }
        if (!forceDeath) {
            if (!role.afterShieldAllowDeath(victim, killer, deathReason, spawnBody)) {
                if (victim instanceof ServerPlayer serverVictim) {
                    SRE.REPLAY_MANAGER.recordPlayerNotKilled(killer, serverVictim, deathReason);
                }
                GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                return;
            }
            if (!AfterShieldAllowPlayerDeath.EVENT.invoker().allowDeath(victim, deathReason)) {
                if (victim instanceof ServerPlayer serverVictim) {
                    SRE.REPLAY_MANAGER.recordPlayerNotKilled(killer, serverVictim, deathReason);
                }
                GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                return;
            }
            if (!AfterShieldAllowPlayerDeathWithKiller.EVENT.invoker().allowDeath(victim, killer, deathReason)) {
                if (victim instanceof ServerPlayer serverVictim) {
                    SRE.REPLAY_MANAGER.recordPlayerNotKilled(killer, serverVictim, deathReason);
                }
                GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                return;
            }
        }
        // A post-shield veto keeps the victim alive and their remaining psycho time intact.
        psychocca.stopPsychoForDeath();
        if (killer instanceof ServerPlayer serverKiller) {
            PlayerStats killerStats = PlayerStatsManager.get(serverKiller);
            if (shouldRecordPlayerStats()) { killerStats.incrementTotalKills(); }
            gameWorldComponent.addPlayerKill(serverKiller.getUUID());
            ProgressionDataManager.onPlayerKill(serverKiller);
            SRERole killerRole = gameWorldComponent.getRole(serverKiller);
            if (killerRole != null) {
                killerRole.onKill(victim, spawnBody, killer, deathReason);
                if (shouldRecordPlayerStats()) {
                    killerStats.getOrCreateRoleStats(killerRole.identifier()).incrementKillsAsRole();
                    if (gameWorldComponent.isConverted(serverKiller.getUUID())) {
                        killerStats.incrementTotalNeutralKills();
                    } else if (killerRole.isVigilanteTeam()) {
                        killerStats.incrementTotalSheriffKills();
                    } else if (killerRole.canUseKiller()) {
                        killerStats.incrementTotalKillerKills();
                    } else if (killerRole.isNeutrals()) {
                        killerStats.incrementTotalNeutralKills();
                    } else if (killerRole.isInnocent() && !killerRole.isVigilanteTeam()) {
                        killerStats.incrementTotalCivilianKills();
                    }
                }
                if (victim instanceof ServerPlayer serverVictim) {
                    SRERole victimRole = gameWorldComponent.getRole(serverVictim);
                    if (victimRole != null) {
                        boolean isTeamKill = false;
                        if (killerRole.canUseKiller() && victimRole.canUseKiller()) {
                            isTeamKill = true;
                            OnTeammateKilledTeammate.EVENT.invoker().playerKilled(serverVictim, serverKiller, false, deathReason);
                        } else if (killerRole.isInnocent() && victimRole.isInnocent()) {
                            isTeamKill = true;
                            OnTeammateKilledTeammate.EVENT.invoker().playerKilled(serverVictim, serverKiller, true, deathReason);
                        }
                        if (isTeamKill) {
                            if (shouldRecordPlayerStats() && !gameWorldComponent.isConverted(serverKiller.getUUID())
                                    && !gameWorldComponent.isConverted(serverVictim.getUUID())) {
                                killerStats.incrementTotalTeamKills();
                                killerStats.getOrCreateRoleStats(killerRole.identifier()).incrementTeamKillsAsRole();
                            }
                        } else { ProgressionDataManager.onPlayerKillDifferentTeam(serverKiller); }
                    }
                }
            }
        }
        canDeath = canDeath || forceDeath;
        if (canDeath) {
            if (victim instanceof ServerPlayer serverVictim) {
                SRERole victimRole = gameWorldComponent.getRole(serverVictim);
                victimRole.onDeath(victim, spawnBody, killer, deathReason, forceDeath);
                PlayerStats victimStats = PlayerStatsManager.get(serverVictim);
                if (shouldRecordPlayerStats()) { victimStats.incrementTotalDeaths(); }
                if (victimRole != null) {
                    if (shouldRecordPlayerStats()) {
                        victimStats.getOrCreateRoleStats(victimRole.identifier()).incrementDeathsAsRole();
                        if (gameWorldComponent.isConverted(serverVictim.getUUID())) {
                            victimStats.incrementTotalNeutralDeaths();
                        } else if (victimRole.isVigilanteTeam()) {
                            victimStats.incrementTotalSheriffDeaths();
                        } else if (victimRole.canUseKiller()) {
                            victimStats.incrementTotalKillerDeaths();
                        } else if (victimRole.isNeutrals()) {
                            victimStats.incrementTotalNeutralDeaths();
                        } else if (victimRole.isInnocent() && !victimRole.isVigilanteTeam()) {
                            victimStats.incrementTotalCivilianDeaths();
                        }
                    }
                }
                if (spawnBody) {
                    PlayerBodyEntity body = GameUtils.spawnBodyEntity(victim, killer, victimRole, deathReason);
                    victimRole.onDeathWithBody(victim, spawnBody, killer, deathReason, body);
                    OnDeathWithBody.EVENT.invoker().onDeathWithBody(victim, killer, deathReason, body);
                }
            }
            canDeath = canDeath || forceDeath;
            if (victim instanceof ServerPlayer serverPlayerEntity && GameUtils.isPlayerAliveAndSurvival(serverPlayerEntity)
                    && canDeath) {
                serverPlayerEntity.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                ServerPlayNetworking.send(serverPlayerEntity, new PlayerDeathPayload());
                SREPlayerPoisonComponent poisonComponent = SREPlayerPoisonComponent.KEY.maybeGet(serverPlayerEntity)
                        .orElse(null);
                SREArmorPlayerComponent bartenderPlayerComponent = SREArmorPlayerComponent.KEY.maybeGet(serverPlayerEntity)
                        .orElse(null);
                if (poisonComponent != null) { poisonComponent.clear(); }
                if (bartenderPlayerComponent != null) { bartenderPlayerComponent.clear(); }
                OnPlayerDeath.EVENT.invoker().onPlayerDeath(victim, deathReason);
                OnPlayerDeathWithKiller.EVENT.invoker().onPlayerDeath(victim, killer, deathReason);
                var cantSend = ReplayRules.matchesCantSendReplay(serverPlayerEntity);
                if (!cantSend) {
                    serverPlayerEntity.sendSystemMessage(
                            Component.translatable("message.death_reason.prefix", Component.literal("")
                                    .withStyle(ChatFormatting.LIGHT_PURPLE).append(deathMessageComponent))
                                    .withStyle(ChatFormatting.DARK_RED));
                }
            } else {
                GameUtils.recordPlayerKill(killer, victim, deathReason, false);
                return;
            }
            if (killer != null) {
                var killerRole = RoleUtils.getPlayerRole(killer);
                if (killerRole != null) {
                    if (shouldGiveKillerBalance(victim, killer, deathReason)) {
                        int gift = OnGiveKillerBalance.EVENT.invoker().onGiveKillerBalance(victim, killer, deathReason);
                        int baseReward = GameConstants.getMoneyPerKill();
                        gift += executionTarget ? Math.max(150, baseReward) : baseReward;
                        SREPlayerShopComponent.KEY.get(killer).award(gift, LedgerCategory.KILL_BOUNTY);
                    }
                    {
                        killerRole.grantKillCoin(killer);
                    }
                }
            }
            SREPlayerMoodComponent.KEY.get(victim).init();
            for (List<ItemStack> list : victim.getInventory().compartments) {
                for (int i = 0; i < list.size(); i++) {
                    ItemStack stack = list.get(i);
                    if (GameUtils.shouldDropOnDeath(stack)) {
                        if (BrokenGunDropUtils.shouldBreakVictimGunOnKillerKill(gameWorldComponent, victim, killer, stack)) {
                            BrokenGunDropUtils.dropBrokenGun(victim);
                        } else { victim.drop(stack, true, false); }
                        list.set(i, ItemStack.EMPTY);
                    }
                }
            }
            if (gameWorldComponent.isInnocent(victim)) {
                final var gameTimeComponent = SREGameTimeComponent.KEY.get(victim.level());
                this.addKillRewardTime(gameTimeComponent);
            }
            if (!TrainVoicePlugin.isVoiceChatMissing() && victim.isSpectator()) {
                TrainVoicePlugin.addPlayer(victim.getUUID());
            }
            GameUtils.recordPlayerKill(killer, victim, deathReason, true);
            PlayerEliminationEvents.AFTER_KILL.invoker().killed(
                    new PlayerEliminationEvents.Kill(victim, spawnBody, killer, deathReason, forceDeath));
        }
        } finally {
            while (entered > 0) deathScopes.get(--entered).exit();
        }
    }
    public boolean shouldReloadDerringer(Player victim, Player killer, ResourceLocation deathReason) {
        var result = ShouldReloadDerringer.EVENT.invoker().shouldReload(victim, killer, deathReason);
        if (result.equals(TrueFalseResult.FALSE))
            return false;
        return true;
    }
    public void addKillRewardTime(SREGameTimeComponent gameTimeComponent) {
        if (gameTimeComponent.getTime() < gameTimeComponent.getResetTime()) {
            gameTimeComponent.addTime(GameConstants.TIME_ON_CIVILIAN_KILL);
        }
    }
    public boolean canAllPeopleSeeTime() { return false; }
    public abstract boolean canHaveMeeting();

    public interface DeathScope {
        void enter(Player victim, boolean forced);
        void exit();
    }
    private static final java.util.List<DeathScope> deathScopes = new java.util.concurrent.CopyOnWriteArrayList<>();
    public static void registerDeathScope(DeathScope scope) { deathScopes.add(scope); }
}
