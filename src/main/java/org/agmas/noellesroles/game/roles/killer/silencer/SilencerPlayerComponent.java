// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.silencer;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.PlayerStaminaGetter;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.commands.BroadcastCommand;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
public class SilencerPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<SilencerPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "silencer"), SilencerPlayerComponent.class, SilencerPlayerComponent::new);
    private static final AtomicBoolean EVENTS_REGISTERED = new AtomicBoolean(false);
    static { registerEvents(); }
    public static void registerEvents() {
        if (!EVENTS_REGISTERED.compareAndSet(false, true)) { return; }
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            SilencerPlayerComponent comp = KEY.getNullable(victim);
            if (comp != null && (comp.phase != 0 || comp.targetUUID != null || comp.phaseTimer != 0)) {
                comp.endSkill();
            }
        });
        ModdedRoleRemoved.EVENT.register((player, role) -> {
            if (RoleUtils.compareRole(role, ModRoles.SILENCER)) {
                SilencerPlayerComponent comp = KEY.getNullable(player);
                if (comp != null && (comp.phase != 0 || comp.targetUUID != null || comp.phaseTimer != 0)) {
                    comp.endSkill();
                }
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            SilencerPlayerComponent comp = KEY.getNullable(handler.getPlayer());
            if (comp != null && (comp.phase != 0 || comp.targetUUID != null || comp.phaseTimer != 0)) {
                comp.endSkill();
            }
        });
    }
    private final Player player;
    private SREGameWorldComponent gameWorldComponent = null;
    public int skillCooldownTicks = 0;
    public UUID targetUUID = null;
    public int phase = 0;
    public int phaseTimer = 0;
    public boolean coinsReceived = false;
    public int tickR = 0;
    public static final int PHASE1_DURATION = 45 * 20;
    public static final int PHASE2_DURATION = 30 * 20;
    public static final int SKILL_COOLDOWN = 130 * 20;
    public static final int INITIAL_COOLDOWN = 155 * 20;
    public static final int PHASE1_REDUCED_DURATION = 40 * 20;
    @Override public void init() {
        clearTargetEffects();
        this.phase = 0;
        this.phaseTimer = 0;
        this.targetUUID = null;
        this.coinsReceived = false;
        this.skillCooldownTicks = -INITIAL_COOLDOWN;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    @Override public Player getPlayer() { return player; }
    public SilencerPlayerComponent(Player player) { this.player = player; }
    public void sync() { KEY.sync(this.player); }
    private boolean checkIsGameRunning() {
        if (gameWorldComponent == null) { gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level()); }
        return gameWorldComponent != null && gameWorldComponent.gameStatus == SREGameWorldComponent.GameStatus.ACTIVE;
    }
    private int countAliveInnocents(SREGameWorldComponent gameWorld) {
        int aliveInnocents = 0;
        for (Player p : player.level().players()) {
            if (!(p instanceof ServerPlayer sp) || !GameUtils.isPlayerAliveAndSurvival(sp))
                continue;
            var role = gameWorld.getRole(sp);
            if (role != null && role.isInnocent() && !gameWorld.isKillerTeam(sp) && !role.isKiller()) {
                aliveInnocents++;
            }
        }
        return aliveInnocents;
    }
    private void clearTargetEffects() {
        if (this.targetUUID != null && player.level().getServer() != null) {
            ServerPlayer targetPlayer = player.level().getServer().getPlayerList().getPlayer(this.targetUUID);
            if (targetPlayer != null) {
                targetPlayer.removeEffect(ModEffects.CHAT_BAN);
                targetPlayer.removeEffect(ModEffects.VOICE_SILENCE);
            }
        }
    }
    public boolean startSkill(UUID targetId) {
        if (RoleCatalogBridgeSpi.isBlocked(getPlayer(), targetId, Noellesroles.id("silencer"))) return false;
        if (targetId == null || targetId.equals(player.getUUID())) return false;
        if (skillCooldownTicks != 0) return false;
        if (phase != 0) return false;
        if (!(player instanceof ServerPlayer sp)) return false;
        if (sp.getServer() == null) return false;
        if (!GameUtils.isPlayerAliveAndSurvival(sp)) return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isSkillAvailable
                || !gameWorld.isRole(sp, ModRoles.SILENCER)) return false;
        ServerPlayer targetPlayer = sp.getServer().getPlayerList().getPlayer(targetId);
        if (targetPlayer == null || targetPlayer == sp || targetPlayer.level() != sp.level()) return false;
        if (!GameUtils.isPlayerAliveAndSurvival(targetPlayer)) return false;
        this.targetUUID = targetId;
        this.phase = 1;
        this.coinsReceived = false;
        boolean useReduced = countAliveInnocents(gameWorld) <= 2;
        if (useReduced) {
            this.phaseTimer = PHASE1_REDUCED_DURATION;
        } else { this.phaseTimer = PHASE1_DURATION; }
        targetPlayer.addEffect(new MobEffectInstance(ModEffects.VOICE_SILENCE, this.phaseTimer, 0, false, false, false));
        targetPlayer.addEffect(new MobEffectInstance(ModEffects.CHAT_BAN, this.phaseTimer, 0, false, false, false));
        targetPlayer.displayClientMessage(Component.translatable("message.noellesroles.silencer.silenced"), true);
        this.skillCooldownTicks = -SKILL_COOLDOWN;
        this.sync();
        return true;
    }
    public void helpTarget() {
        if (phase != 2) return;
        endSkill();
    }
    public void endSkill() {
        clearTargetEffects();
        this.phase = 0;
        this.phaseTimer = 0;
        this.targetUUID = null;
        this.sync();
    }
    private void enterPunishmentPhase(ServerPlayer targetPlayer) {
        this.phase = 3;
        this.phaseTimer = 0;
        this.sync();
        targetPlayer.level().playSound(null, targetPlayer.blockPosition(),
                SoundEvents.WARDEN_DEATH, SoundSource.MASTER, 1.0F, 1.0F);
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(targetPlayer.level());
        SREPlayerMoodComponent mood = SREPlayerMoodComponent.KEY.get(targetPlayer);
        if (mood != null && gameWorld != null) {
            var targetRole = gameWorld.getRole(targetPlayer);
            if (targetRole != null && targetRole.getMoodType() == io.wifi.starrailexpress.api.SRERole.MoodType.REAL) {
                mood.setMood(0f);
                mood.sync();
            }
        }
        {
            var targetRole = gameWorld != null ? gameWorld.getRole(targetPlayer) : null;
            if (targetRole != null && targetRole.getMaxSprintTime(targetPlayer) != Integer.MAX_VALUE) {
                if (targetPlayer instanceof PlayerStaminaGetter staminaGetter) { staminaGetter.starrailexpress$setStamina(0); }
            }
        }
        if (gameWorld != null) {
            targetPlayer.level().players().forEach(p -> {
                if (p instanceof ServerPlayer sp && GameUtils.isPlayerAliveAndSurvival(sp)
                        && gameWorld.isRole(sp, ModRoles.SILENCER)) {
                    SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(sp);
                    shop.award(120, LedgerCategory.MODIFIER_EFFECT);
                    shop.sync();
                }
            });
        }
        this.coinsReceived = true;
        this.phase = 0;
        this.targetUUID = null;
        this.sync();
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.SILENCER)
                || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            if (this.phase != 0 || this.targetUUID != null || this.phaseTimer != 0) {
                endSkill();
            }
            return;
        }
        boolean becameReady = false;
        if (skillCooldownTicks < 0) {
            skillCooldownTicks++;
            if (skillCooldownTicks >= 0) {
                skillCooldownTicks = 0;
                becameReady = true;
            }
        }
        tickR++;
        if (becameReady || (tickR % 200 == 0 && (skillCooldownTicks < 0 || phase != 0))) {
            this.sync();
        }
        if (phase == 0 || targetUUID == null) return;
        ServerPlayer targetPlayer = sp.getServer() != null ? sp.getServer().getPlayerList().getPlayer(targetUUID) : null;
        if (targetPlayer == null || targetPlayer.level() != sp.level() || !GameUtils.isPlayerAliveAndSurvival(targetPlayer)) {
            endSkill();
            return;
        }
        if (phaseTimer > 0) { phaseTimer--; }
        if (phase == 1) {
            if (phaseTimer % 20 == 0) {
                targetPlayer.displayClientMessage(Component.translatable("message.noellesroles.silencer.silenced"), true);
            }
            if (phaseTimer <= 0) {
                boolean useReduced = countAliveInnocents(gameWorld) <= 2;
                if (useReduced) {
                    endSkill();
                } else {
                    this.phase = 2;
                    this.phaseTimer = PHASE2_DURATION;
                    this.sync();
                    targetPlayer.removeEffect(ModEffects.VOICE_SILENCE);
                    targetPlayer.addEffect(new MobEffectInstance(ModEffects.CHAT_BAN, PHASE2_DURATION, 0, false, false, false));
                    for (ServerPlayer viewer : sp.serverLevel().players()) {
                        if (!GameUtils.isPlayerAliveAndSurvival(viewer)) continue;
                        BroadcastCommand.BroadcastMessage(viewer, Component.translatable(
                                viewer == targetPlayer ? "message.noellesroles.silencer.help_phase"
                                        : "message.noellesroles.silencer.help_notice"));
                    }
                }
            }
        } else if (phase == 2) {
            if (phaseTimer % 20 == 0) {
                targetPlayer.displayClientMessage(Component.translatable("message.noellesroles.silencer.silenced"), true);
            }
            if (phaseTimer <= 0) {
                var targetRole = gameWorld.getRole(targetPlayer);
                boolean targetIsKillerTeam = targetRole != null && (targetRole.isKillerTeam() || targetRole.isKiller());
                if (targetIsKillerTeam) {
                    endSkill();
                } else { enterPunishmentPhase(targetPlayer); }
            }
        }
    }
    @Override public void clientTick() {
        if (!checkIsGameRunning()) {
            this.skillCooldownTicks = 0;
            this.phase = 0;
            this.phaseTimer = 0;
            return;
        }
        if (this.skillCooldownTicks < 0) {
            this.skillCooldownTicks++;
        } else if (this.skillCooldownTicks > 0) { this.skillCooldownTicks--; }
        if (this.phaseTimer > 0) { this.phaseTimer--; }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("skillCooldownTicks", this.skillCooldownTicks);
        if (this.targetUUID != null) { tag.putUUID("targetUUID", this.targetUUID); }
        tag.putInt("phase", this.phase);
        tag.putInt("phaseTimer", this.phaseTimer);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.skillCooldownTicks = tag.getInt("skillCooldownTicks");
        this.targetUUID = tag.hasUUID("targetUUID") ? tag.getUUID("targetUUID") : null;
        this.phase = tag.getInt("phase");
        this.phaseTimer = tag.getInt("phaseTimer");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
