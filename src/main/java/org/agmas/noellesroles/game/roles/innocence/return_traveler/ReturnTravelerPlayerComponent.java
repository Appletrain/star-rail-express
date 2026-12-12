// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.return_traveler;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public class ReturnTravelerPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<ReturnTravelerPlayerComponent> KEY = ModComponents.RETURN_TRAVELER;
    public static final ResourceLocation SKILL_ID = Noellesroles.id("return_traveler_ability");
    public static final int MODE_OLD_FERRY = 0;
    public static final int MODE_LAST_TRAIN = 1;
    public static final int OLD_FERRY_WINDUP_TICKS = 40;
    public static final int OLD_FERRY_BACKWORLD_TICKS = 200;
    public static final double OLD_FERRY_RADIUS = 4.0D;
    public static final int OLD_FERRY_MAX_TARGETS = 2;
    public static final int OLD_FERRY_COOLDOWN_TICKS = 80 * 20;
    public static final int OLD_FERRY_SELF_HIDE_TICKS = 15 * 20;
    public static final int LAST_TRAIN_WINDUP_TICKS = 60;
    public static final int LAST_TRAIN_BACKWORLD_TICKS = 30 * 20;
    public static final double LAST_TRAIN_RADIUS = 12.0D;
    private static final int BACKWORLD_EFFECT_DURATION = 60;
    private static final int BACKWORLD_EFFECT_REFRESH_THRESHOLD = 40;
    private static final Map<UUID, Integer> BACKWORLD_VICTIM_COUNTS = new ConcurrentHashMap<>();
    private static boolean eventsRegistered = false;
    private final Player player;
    public int currentMode = MODE_OLD_FERRY;
    public boolean lastTrainUsed = false;
    public boolean lastTrainActive = false;
    private int oldFerryWindup = 0;
    private int oldFerryBackworld = 0;
    public int oldFerryCooldown = 0;
    private int lastTrainWindup = 0;
    private int lastTrainBackworld = 0;
    private boolean changingRoleForLastTrain = false;
    private final Set<UUID> oldFerryVictims = new HashSet<>();
    private final Set<UUID> lastTrainVictims = new HashSet<>();
    public ReturnTravelerPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer target) { return this.player == target; }
    public void sync() { KEY.sync(this.player); }
    @Override public void init() {
        releaseAllVictims();
        currentMode = MODE_OLD_FERRY;
        lastTrainUsed = false;
        lastTrainActive = false;
        oldFerryWindup = 0;
        oldFerryBackworld = 0;
        oldFerryCooldown = 0;
        lastTrainWindup = 0;
        lastTrainBackworld = 0;
        changingRoleForLastTrain = false;
        sync();
    }
    @Override public void clear() { init(); }
    private boolean isAbilityBusy() {
        return oldFerryWindup > 0 || oldFerryBackworld > 0 || lastTrainWindup > 0 || lastTrainBackworld > 0;
    }
    private static void addBackworldVictim(Set<UUID> ownerSet, UUID uuid) {
        if (uuid != null && ownerSet.add(uuid)) {
            BACKWORLD_VICTIM_COUNTS.merge(uuid, 1, Integer::sum);
        }
    }
    private static void removeBackworldVictim(UUID uuid, @Nullable MinecraftServer server) {
        if (uuid == null) { return; }
        Integer remaining = BACKWORLD_VICTIM_COUNTS.computeIfPresent(uuid, (k, v) -> v > 1 ? v - 1 : null);
        if (remaining == null && server != null) {
            ServerPlayer target = server.getPlayerList().getPlayer(uuid);
            if (target != null) {
                removeBackworldEffects(target);
            }
        }
    }
    public void toggleMode() { tryToggleMode(); }
    public boolean tryToggleMode() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return false; }
        if (!GameUtils.isPlayerAliveAndSurvival(serverPlayer)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(serverPlayer, ModRoles.RETURN_TRAVELER)) {
            return false;
        }
        currentMode = (currentMode == MODE_OLD_FERRY) ? MODE_LAST_TRAIN : MODE_OLD_FERRY;
        Component message = (currentMode == MODE_OLD_FERRY)
                ? Component.translatable("message.noellesroles.return_traveler.mode.old_ferry")
                        .withStyle(ChatFormatting.AQUA)
                : Component.translatable("message.noellesroles.return_traveler.mode.last_train")
                        .withStyle(ChatFormatting.GOLD);
        serverPlayer.displayClientMessage(message, true);
        sync();
        return true;
    }
    public boolean useAbility() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return false; }
        if (!GameUtils.isPlayerAliveAndSurvival(serverPlayer)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isSkillAvailable
                || !gameWorld.isRole(serverPlayer, ModRoles.RETURN_TRAVELER)) {
            return false;
        }
        return currentMode == MODE_OLD_FERRY ? useOldFerry(serverPlayer) : useLastTrain(serverPlayer);
    }
    private boolean useOldFerry(ServerPlayer serverPlayer) {
        if (isAbilityBusy() || lastTrainActive) { return false; }
        if (oldFerryCooldown > 0) {
            serverPlayer.displayClientMessage(Component.translatable("message.sre.skill.cooldown",
                    String.format("%.1f", oldFerryCooldown / 20.0F)).withStyle(ChatFormatting.RED), true);
            return false;
        }
        oldFerryWindup = OLD_FERRY_WINDUP_TICKS;
        spawnFerryOpenEffect(serverPlayer);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.return_traveler.old_ferry.start")
                        .withStyle(ChatFormatting.AQUA), true);
        sync();
        return true;
    }
    private void spawnFerryOpenEffect(ServerPlayer serverPlayer) {
        ServerLevel level = serverPlayer.serverLevel();
        double x = serverPlayer.getX();
        double y = serverPlayer.getY() + 1.0D;
        double z = serverPlayer.getZ();
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        level.sendParticles(ParticleTypes.SOUL, x, y, z, 24, 1.2D, 0.6D, 1.2D, 0.05D);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, x, y, z, 40, 0.8D, 1.0D, 0.8D, 0.25D);
        level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.7F, 0.5F);
        level.playSound(null, x, y, z, SoundEvents.PORTAL_TRIGGER, SoundSource.PLAYERS, 0.8F, 0.6F);
    }
    private void startOldFerryBackworld(ServerPlayer serverPlayer) {
        ServerLevel level = serverPlayer.serverLevel();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level);
        if (gameWorld == null || !gameWorld.isRunning() || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)
                || !gameWorld.isRole(serverPlayer, ModRoles.RETURN_TRAVELER) || lastTrainActive || lastTrainBackworld > 0) {
            oldFerryWindup = 0;
            sync();
            return;
        }
        releaseOldFerryVictims(serverPlayer);
        List<ServerPlayer> candidates = new ArrayList<>();
        for (ServerPlayer other : level.players()) {
            if (other == serverPlayer)
                continue;
            if (!isValidBackworldTarget(gameWorld, other))
                continue;
            if (other.distanceTo(serverPlayer) > OLD_FERRY_RADIUS)
                continue;
            candidates.add(other);
        }
        candidates.sort(Comparator.comparingDouble(serverPlayer::distanceTo));
        for (ServerPlayer target : candidates) {
            if (oldFerryVictims.size() >= OLD_FERRY_MAX_TARGETS)
                break;
            addBackworldVictim(oldFerryVictims, target.getUUID());
            spawnEnterBackworldEffect(target);
            applyBackworldEffects(target);
            target.displayClientMessage(Component.translatable("message.noellesroles.return_traveler.dragged")
                            .withStyle(ChatFormatting.DARK_GRAY), true);
        }
        addBackworldVictim(oldFerryVictims, serverPlayer.getUUID());
        spawnEnterBackworldEffect(serverPlayer);
        applyBackworldEffects(serverPlayer);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.return_traveler.dragged")
                        .withStyle(ChatFormatting.DARK_GRAY), true);
        oldFerryBackworld = OLD_FERRY_BACKWORLD_TICKS;
        int others = oldFerryVictims.size() - 1;
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.return_traveler.old_ferry.open",
                        others).withStyle(ChatFormatting.AQUA), true);
        sync();
    }
    private void finishOldFerry(ServerPlayer serverPlayer) {
        MinecraftServer server = serverPlayer.getServer();
        for (UUID uuid : new HashSet<>(oldFerryVictims)) {
            ServerPlayer target = server != null ? server.getPlayerList().getPlayer(uuid) : null;
            removeBackworldVictim(uuid, server);
            if (target != null && GameUtils.isPlayerAliveAndSurvival(target)) {
                spawnCollapseEffect(target);
            }
        }
        oldFerryVictims.clear();
        oldFerryBackworld = 0;
        if (GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            serverPlayer.addEffect(new MobEffectInstance(
                    ModEffects.PLAYER_ISOLATION, OLD_FERRY_SELF_HIDE_TICKS, 0, true, false, false));
            serverPlayer.addEffect(new MobEffectInstance(ModEffects.GHOST_STATE, OLD_FERRY_SELF_HIDE_TICKS, 0, true, false, false));
            spawnCollapseEffect(serverPlayer);
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.return_traveler.old_ferry.end")
                    .withStyle(ChatFormatting.DARK_AQUA), true);
        }
        oldFerryCooldown = OLD_FERRY_COOLDOWN_TICKS;
        sync();
    }
    private boolean useLastTrain(ServerPlayer serverPlayer) {
        if (lastTrainUsed) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.return_traveler.last_train.used")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (isAbilityBusy() || lastTrainActive) { return false; }
        lastTrainUsed = true;
        lastTrainWindup = LAST_TRAIN_WINDUP_TICKS;
        ServerLevel level = serverPlayer.serverLevel();
        level.playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                SoundEvents.PORTAL_TRIGGER, SoundSource.PLAYERS, 1.0F, 0.4F);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.return_traveler.last_train.start")
                        .withStyle(ChatFormatting.GOLD), true);
        sync();
        return true;
    }
    private void startLastTrainBackworld(ServerPlayer serverPlayer) {
        ServerLevel level = serverPlayer.serverLevel();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level);
        if (gameWorld == null || !gameWorld.isRunning() || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)
                || !gameWorld.isRole(serverPlayer, ModRoles.RETURN_TRAVELER) || oldFerryBackworld > 0) {
            lastTrainWindup = 0;
            sync();
            return;
        }
        releaseLastTrainVictims(serverPlayer);
        for (ServerPlayer other : level.players()) {
            if (other == serverPlayer)
                continue;
            if (!isValidBackworldTarget(gameWorld, other))
                continue;
            if (other.distanceTo(serverPlayer) > LAST_TRAIN_RADIUS)
                continue;
            addBackworldVictim(lastTrainVictims, other.getUUID());
            spawnEnterBackworldEffect(other);
            applyBackworldEffects(other);
            other.displayClientMessage(Component.translatable("message.noellesroles.return_traveler.dragged")
                            .withStyle(ChatFormatting.DARK_GRAY), true);
        }
        lastTrainBackworld = LAST_TRAIN_BACKWORLD_TICKS;
        lastTrainActive = true;
        ServerLevel sl = serverPlayer.serverLevel();
        sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER,
                serverPlayer.getX(), serverPlayer.getY() + 1.0D, serverPlayer.getZ(), 1, 0.0D, 0.0D, 0.0D, 0.0D);
        sl.sendParticles(ParticleTypes.REVERSE_PORTAL, serverPlayer.getX(), serverPlayer.getY() + 1.0D, serverPlayer.getZ(),
                80, 2.0D, 1.2D, 2.0D, 0.35D);
        sl.playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.0F, 0.4F);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.return_traveler.last_train.open",
                        lastTrainVictims.size()).withStyle(ChatFormatting.GOLD), true);
        changingRoleForLastTrain = true;
        try {
            RoleUtils.changeRole(serverPlayer, TMMRoles.CIVILIAN);
        } finally {
            changingRoleForLastTrain = false;
        }
        RoleUtils.sendWelcomeAnnouncement(serverPlayer, TMMRoles.CIVILIAN);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.return_traveler.last_train.leave")
                        .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
        sync();
    }
    private void finishLastTrain(ServerPlayer serverPlayer) {
        MinecraftServer server = serverPlayer.getServer();
        for (UUID uuid : new HashSet<>(lastTrainVictims)) {
            ServerPlayer target = server != null ? server.getPlayerList().getPlayer(uuid) : null;
            removeBackworldVictim(uuid, server);
            if (target != null && GameUtils.isPlayerAliveAndSurvival(target)) {
                spawnCollapseEffect(target);
            }
        }
        lastTrainVictims.clear();
        lastTrainBackworld = 0;
        lastTrainActive = false;
        if (GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            spawnCollapseEffect(serverPlayer);
        }
        sync();
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        boolean running = gameWorld != null && gameWorld.isRunning();
        if (!running) {
            boolean dirty = !oldFerryVictims.isEmpty() || !lastTrainVictims.isEmpty()
                    || oldFerryBackworld > 0 || lastTrainBackworld > 0 || lastTrainActive
                    || oldFerryWindup > 0 || lastTrainWindup > 0;
            if (dirty) {
                releaseAllVictims();
                oldFerryBackworld = 0;
                lastTrainBackworld = 0;
                lastTrainActive = false;
                oldFerryWindup = 0;
                lastTrainWindup = 0;
                sync();
            }
            return;
        }
        boolean alive = GameUtils.isPlayerAliveAndSurvival(serverPlayer);
        boolean isReturnTraveler = gameWorld.isRole(serverPlayer, ModRoles.RETURN_TRAVELER);
        if (lastTrainWindup > 0) {
            if (!alive || !isReturnTraveler) {
                lastTrainWindup = 0;
                sync();
            } else {
                lastTrainWindup--;
                spawnWindupParticles(serverPlayer);
                if (lastTrainWindup == 0) { startLastTrainBackworld(serverPlayer); }
            }
        }
        if (lastTrainBackworld > 0) {
            maintainBackworld(serverPlayer, lastTrainVictims);
            lastTrainBackworld--;
            if (lastTrainBackworld == 0) { finishLastTrain(serverPlayer); }
        }
        if (!isReturnTraveler || !alive) {
            boolean dirty = false;
            if (oldFerryWindup > 0) {
                oldFerryWindup = 0;
                dirty = true;
            }
            if (oldFerryBackworld > 0 || !oldFerryVictims.isEmpty()) {
                releaseOldFerryVictims(serverPlayer);
                oldFerryBackworld = 0;
                dirty = true;
            }
            if (dirty) { sync(); }
            return;
        }
        if (oldFerryWindup > 0) {
            oldFerryWindup--;
            spawnWindupParticles(serverPlayer);
            if (oldFerryWindup == 0) { startOldFerryBackworld(serverPlayer); }
        }
        if (oldFerryBackworld > 0) {
            maintainBackworld(serverPlayer, oldFerryVictims);
            oldFerryBackworld--;
            if (oldFerryBackworld == 0) { finishOldFerry(serverPlayer); }
        }
        tickCooldown();
    }
    private void tickCooldown() {
        if (oldFerryCooldown > 0) {
            oldFerryCooldown--;
            if (oldFerryCooldown == 0 || oldFerryCooldown % 400 == 0) { sync(); }
        }
    }
    private void maintainBackworld(ServerPlayer owner, Set<UUID> victims) {
        if (victims.isEmpty()) { return; }
        MinecraftServer server = owner.getServer();
        victims.removeIf(uuid -> {
            ServerPlayer target = server != null ? server.getPlayerList().getPlayer(uuid) : null;
            if (target == null || !GameUtils.isPlayerAliveAndSurvival(target)) {
                removeBackworldVictim(uuid, server);
                return true;
            }
            applyBackworldEffects(target);
            return false;
        });
    }
    private static void applyBackworldEffects(ServerPlayer target) {
        MobEffectInstance marker = target.getEffect(ModEffects.NOSTALGIST_BACKWORLD);
        if (marker != null && marker.getDuration() > BACKWORLD_EFFECT_REFRESH_THRESHOLD) { return; }
        int d = BACKWORLD_EFFECT_DURATION;
        target.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, d, 0, true, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.NOSTALGIST_BACKWORLD, d, 0, true, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, d, 0, true, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.CHAT_BAN, d, 0, true, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.VOICE_SILENCE, d, 0, true, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.FOOTSTEP_VANISH, d, 0, true, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.BACKWORLD_OUTLINE, d, 0, true, false, false));
    }
    private static void removeBackworldEffects(ServerPlayer target) {
        target.removeEffect(MobEffects.INVISIBILITY);
        target.removeEffect(ModEffects.NOSTALGIST_BACKWORLD);
        target.removeEffect(ModEffects.USED_BANED);
        target.removeEffect(ModEffects.CHAT_BAN);
        target.removeEffect(ModEffects.VOICE_SILENCE);
        target.removeEffect(ModEffects.FOOTSTEP_VANISH);
        target.removeEffect(ModEffects.BACKWORLD_OUTLINE);
    }
    private static void spawnEnterBackworldEffect(ServerPlayer target) {
        ServerLevel level = target.serverLevel();
        level.sendParticles(ParticleTypes.REVERSE_PORTAL,
                target.getX(), target.getY() + 1.0D, target.getZ(), 50, 0.5D, 1.0D, 0.5D, 0.5D);
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PORTAL_TRIGGER, SoundSource.PLAYERS, 0.8F, 0.6F);
    }
    private static void spawnCollapseEffect(ServerPlayer target) {
        ServerLevel level = target.serverLevel();
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PORTAL_TRAVEL, SoundSource.PLAYERS, 0.7F, 1.0F);
        level.sendParticles(ParticleTypes.PORTAL, target.getX(), target.getY() + 1.0D, target.getZ(), 40, 0.5D, 1.0D, 0.5D, 0.4D);
    }
    private static void spawnWindupParticles(ServerPlayer serverPlayer) {
        serverPlayer.serverLevel().sendParticles(ParticleTypes.REVERSE_PORTAL,
                serverPlayer.getX(), serverPlayer.getY() + 1.0D, serverPlayer.getZ(), 6, 0.4D, 0.7D, 0.4D, 0.03D);
    }
    private static boolean isValidBackworldTarget(SREGameWorldComponent gameWorld, ServerPlayer target) {
        if (!GameUtils.isPlayerAliveAndSurvival(target)) { return false; }
        if (gameWorld.isRole(target, ModRoles.NOSTALGIST) || gameWorld.isRole(target, ModRoles.MA_CHEN_XU)) { return false; }
        if (target.hasEffect(ModEffects.NOSTALGIST_BACKWORLD) || target.hasEffect(ModEffects.OTHERWORLD_AURA)) { return false; }
        return true;
    }
    private void releaseOldFerryVictims(@Nullable ServerPlayer owner) {
        MinecraftServer server = owner != null ? owner.getServer() : null;
        for (UUID uuid : new HashSet<>(oldFerryVictims)) {
            removeBackworldVictim(uuid, server);
        }
        oldFerryVictims.clear();
    }
    private void releaseLastTrainVictims(@Nullable ServerPlayer owner) {
        MinecraftServer server = owner != null ? owner.getServer() : null;
        for (UUID uuid : new HashSet<>(lastTrainVictims)) {
            removeBackworldVictim(uuid, server);
        }
        lastTrainVictims.clear();
    }
    private void releaseVictimByUuid(UUID uuid, @Nullable MinecraftServer server) {
        if (oldFerryVictims.remove(uuid)) {
            removeBackworldVictim(uuid, server);
        }
        if (lastTrainVictims.remove(uuid)) {
            removeBackworldVictim(uuid, server);
        }
    }
    private void releaseAllVictims() {
        ServerPlayer serverPlayer = player instanceof ServerPlayer sp ? sp : null;
        releaseOldFerryVictims(serverPlayer);
        releaseLastTrainVictims(serverPlayer);
        if (serverPlayer != null && BACKWORLD_VICTIM_COUNTS.getOrDefault(serverPlayer.getUUID(), 0) == 0
                && serverPlayer.hasEffect(ModEffects.BACKWORLD_OUTLINE)) {
            serverPlayer.removeEffect(ModEffects.BACKWORLD_OUTLINE);
        }
    }
    public static void registerEvents() {
        if (eventsRegistered) { return; }
        eventsRegistered = true;
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (victim != null && BACKWORLD_VICTIM_COUNTS.getOrDefault(victim.getUUID(), 0) > 0
                    && !GameConstants.DeathReasons.FELL_OUT_OF_TRAIN.equals(deathReason)) { return false; }
            return true;
        });
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (!(victim instanceof ServerPlayer serverVictim)) { return; }
            MinecraftServer server = serverVictim.getServer();
            if (server != null && BACKWORLD_VICTIM_COUNTS.containsKey(serverVictim.getUUID())) {
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    ReturnTravelerPlayerComponent rt = KEY.getNullable(p);
                    if (rt != null) {
                        rt.releaseVictimByUuid(serverVictim.getUUID(), server);
                    }
                }
            }
            ReturnTravelerPlayerComponent selfComp = KEY.getNullable(serverVictim);
            if (selfComp != null) {
                boolean dirty = selfComp.oldFerryWindup > 0 || selfComp.lastTrainWindup > 0
                        || selfComp.oldFerryBackworld > 0 || !selfComp.oldFerryVictims.isEmpty();
                selfComp.oldFerryWindup = 0;
                selfComp.lastTrainWindup = 0;
                selfComp.oldFerryBackworld = 0;
                selfComp.releaseOldFerryVictims(serverVictim);
                if (dirty) { selfComp.sync(); }
            }
        });
        ModdedRoleRemoved.EVENT.register((removedPlayer, oldRole) -> {
            if (!ModRoles.RETURN_TRAVELER.equals(oldRole) || !(removedPlayer instanceof ServerPlayer sp)) { return; }
            ReturnTravelerPlayerComponent comp = KEY.getNullable(sp);
            if (comp == null || comp.changingRoleForLastTrain) { return; }
            comp.oldFerryWindup = 0;
            comp.lastTrainWindup = 0;
            comp.oldFerryBackworld = 0;
            comp.lastTrainBackworld = 0;
            comp.lastTrainActive = false;
            comp.releaseAllVictims();
            comp.sync();
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (handler == null || handler.getPlayer() == null) { return; }
            ServerPlayer sp = handler.getPlayer();
            ReturnTravelerPlayerComponent selfComp = KEY.getNullable(sp);
            if (selfComp != null) {
                selfComp.oldFerryWindup = 0;
                selfComp.lastTrainWindup = 0;
                selfComp.oldFerryBackworld = 0;
                selfComp.lastTrainBackworld = 0;
                selfComp.lastTrainActive = false;
                selfComp.releaseAllVictims();
            }
            if (server != null) {
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    ReturnTravelerPlayerComponent rt = KEY.getNullable(p);
                    if (rt != null) {
                        rt.releaseVictimByUuid(sp.getUUID(), server);
                    }
                }
            }
            BACKWORLD_VICTIM_COUNTS.remove(sp.getUUID());
            removeBackworldEffects(sp);
        });
        OnGameEnd.EVENT.register((level, gameWorld) -> {
            if (level != null) {
                for (ServerPlayer sp : level.players()) {
                    ReturnTravelerPlayerComponent comp = KEY.getNullable(sp);
                    if (comp != null) { comp.clear(); }
                }
                MinecraftServer server = level.getServer();
                if (server != null) {
                    for (UUID uuid : new HashSet<>(BACKWORLD_VICTIM_COUNTS.keySet())) {
                        ServerPlayer target = server.getPlayerList().getPlayer(uuid);
                        if (target != null) { removeBackworldEffects(target); }
                    }
                }
            }
            BACKWORLD_VICTIM_COUNTS.clear();
        });
        GameInitializeEvent.EVENT.register((level, gameWorld, readyPlayers) -> {
            BACKWORLD_VICTIM_COUNTS.clear();
        });
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("currentMode", currentMode);
        tag.putBoolean("lastTrainUsed", lastTrainUsed);
        tag.putInt("oldFerryCooldown", oldFerryCooldown);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        currentMode = tag.getInt("currentMode");
        lastTrainUsed = tag.getBoolean("lastTrainUsed");
        oldFerryCooldown = tag.getInt("oldFerryCooldown");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void clientTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRole(player, ModRoles.RETURN_TRAVELER) || !gameWorld.isRunning()) {
            if (!oldFerryVictims.isEmpty() || !lastTrainVictims.isEmpty()) {
                oldFerryVictims.clear();
                lastTrainVictims.clear();
            }
            oldFerryBackworld = 0;
            lastTrainBackworld = 0;
            lastTrainActive = false;
            oldFerryWindup = 0;
            lastTrainWindup = 0;
            return;
        }
        if (oldFerryCooldown > 1) { oldFerryCooldown--; }
    }
}
