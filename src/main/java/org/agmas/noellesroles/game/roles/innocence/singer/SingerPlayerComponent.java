// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.singer;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.RoundCleanup;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents;
import io.wifi.starrailexpress.game.ServerDisconnect;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.SingerMusicS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;

public class SingerPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    private static boolean eventsRegistered = false;

    private static Holder.Reference<SoundEvent> registerForHolder(ResourceLocation resourceLocation) {
        return registerForHolder(resourceLocation, resourceLocation);
    }

    private static Holder.Reference<SoundEvent> registerForHolder(ResourceLocation resourceLocation,
            ResourceLocation resourceLocation2) {
        return Registry.registerForHolder(BuiltInRegistries.SOUND_EVENT, resourceLocation,
                SoundEvent.createVariableRangeEvent(resourceLocation2));
    }

    @Override
    public Player getPlayer() {
        return player;
    }

    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<SingerPlayerComponent> KEY = ModComponents.SINGER;
    public static final Holder.Reference<SoundEvent> MUSIC_DISC_LAVA_CHICKEN_CUT = registerForHolder(
            Noellesroles.id("music_disc.lava_chicken_cut"));
    public static final Holder.Reference<SoundEvent> MUSIC_DISC_CREATOR_CUT = registerForHolder(
            Noellesroles.id("music_disc.creator_cut"));
    public static final Holder.Reference<SoundEvent> MUSIC_DISC_BROKEN_MOON = registerForHolder(
            Noellesroles.id("music_disc.broken_moon"));
    public static final Holder.Reference<SoundEvent> MUSIC_DISC_PIGSTEP_CUT = registerForHolder(
            Noellesroles.id("music_disc.pigstep_cut"));
    public static final Holder.Reference<SoundEvent> MUSIC_DISC_LUPINUS = registerForHolder(
            Noellesroles.id("music_disc.lupinus"));

    public static final int SHARED_SHOP_COOLDOWN_TICKS = 120 * 20;
    public static final int ABILITY_COOLDOWN = SHARED_SHOP_COOLDOWN_TICKS;
    public static final double MUSIC_RANGE = 24.0;
    public static final int MUSIC_DURATION = 1200;
    public static final double SPEED_EFFECT_RANGE = 16.0;
    public static final double LUPINUS_EFFECT_RANGE = 4.0;

    public static double getBuffRange(int discId) {
        return switch (discId) {
            case 1 -> MUSIC_RANGE;
            case 5 -> LUPINUS_EFFECT_RANGE;
            default -> SPEED_EFFECT_RANGE;
        };
    }

    private static final SoundEvent[] MUSIC_DISCS = {
            MUSIC_DISC_PIGSTEP_CUT.value(), MUSIC_DISC_LAVA_CHICKEN_CUT.value(), MUSIC_DISC_CREATOR_CUT.value(),
            MUSIC_DISC_BROKEN_MOON.value(), MUSIC_DISC_LUPINUS.value()
    };

    private final Player player;
    public int abilityCooldown = 0;
    public boolean isActive = false;
    public int currentMusicIndex = -1;
    public int musicRemainingTicks = 0;
    public int musicType = -1;
    private boolean musicBroadcastActive = false;

    public SingerPlayerComponent(Player player) {
        this.player = player;
    }

    public static void registerEvents() {
        if (eventsRegistered) {
            return;
        }
        eventsRegistered = true;
        OnPlayerDeath.EVENT.register((victim, deathReason) -> onPlayerStopped(victim));
        OnGameEnd.EVENT.register((level, gameWorld) -> {
            if (level != null) {
                stopAllMusic(level.getServer());
            }
        });
        ServerDisconnect.round((handler, server) -> {
            if (handler != null) {
                onPlayerStopped(handler.getPlayer());
            }
        });
        ServerEntityWorldChangeEvents.AFTER_PLAYER_CHANGE_WORLD.register((player, origin, destination) -> {
            onPlayerStopped(player);
            if (player != null && destination != null) {
                SREGameWorldComponent destGame = SREGameWorldComponent.KEY.get(destination);
                if (destGame == null || !isMatchAcceptingMusic(destGame.getGameStatus())) {
                    stopAllMusicForPlayer(player);
                }
            }
        });
    }

    /**
     * Singer music is only valid during active play ({@code ACTIVE} or {@code INITIATING}).
     * {@code SREGameWorldComponent#isRunning()} also returns {@code true} during {@code STOPPING},
     * so callers must check status explicitly.
     */
    public static boolean isMatchAcceptingMusic(@Nullable SREGameWorldComponent.GameStatus status) {
        return status == SREGameWorldComponent.GameStatus.ACTIVE
                || status == SREGameWorldComponent.GameStatus.INITIATING;
    }

    public static @Nullable SoundEvent getMusicSound(int discId) {
        int index = discId - 1;
        if (index < 0 || index >= MUSIC_DISCS.length) {
            return null;
        }
        return MUSIC_DISCS[index];
    }

    public static void onPlayerStopped(@Nullable Player player) {
        if (player == null || player.level().isClientSide()) {
            return;
        }
        SingerPlayerComponent comp = KEY.getNullable(player);
        if (comp != null) {
            comp.stopMusic();
        }
    }

    public static void registerCleanup() {
        RoundCleanup.register(Noellesroles.id("singer"), new RoundCleanup.Listener() {
            @Override public void onWorld(ServerLevel world, RoundCleanup.Stage stage) {
                switch (stage) {
                    case BEFORE_STOP, STOPPING, BEFORE_SETTLEMENT, INACTIVE -> stopAllMusic(world.getServer());
                    case FINISH_WORLD -> {}
                }
            }

            @Override public void onPlayerReset(ServerPlayer player) { stopAllMusicForPlayer(player); }
        });
    }

    public static void stopAllMusic(@Nullable MinecraftServer server) {
        if (server == null || server.getPlayerList() == null) {
            return;
        }
        SingerMusicS2CPacket packet = SingerMusicS2CPacket.stopAll();
        for (ServerPlayer recipient : server.getPlayerList().getPlayers()) {
            if (recipient != null) {
                SingerPlayerComponent comp = KEY.getNullable(recipient);
                if (comp != null && comp.hasAnyMusicState()) {
                    comp.clearMusicStateOnly();
                }
                ServerPlayNetworking.send(recipient, packet);
            }
        }
    }

    public static void stopAllMusicForPlayer(@Nullable ServerPlayer player) {
        if (player == null || player.connection == null) {
            return;
        }
        ServerPlayNetworking.send(player, SingerMusicS2CPacket.stopAll());
    }

    @Override
    public void init() {
        stopMusic();
        this.abilityCooldown = 0;
        this.isActive = true;
        this.currentMusicIndex = -1;
        this.musicRemainingTicks = 0;
        this.musicType = -1;
        this.musicBroadcastActive = false;
        this.sync();
    }

    @Override
    public void clear() {
        clearAll();
    }

    public void clearAll() {
        stopMusic();
        this.abilityCooldown = 0;
        this.isActive = false;
        this.currentMusicIndex = -1;
        this.musicRemainingTicks = 0;
        this.musicType = -1;
        this.musicBroadcastActive = false;
        this.sync();
    }

    private boolean hasAnyMusicState() {
        return this.musicRemainingTicks > 0 || this.currentMusicIndex != -1
                || this.musicType != -1 || this.musicBroadcastActive;
    }

    private void clearMusicStateOnly() {
        this.musicRemainingTicks = 0;
        this.currentMusicIndex = -1;
        this.musicType = -1;
        this.musicBroadcastActive = false;
        this.sync();
    }

    public void stopMusic() {
        boolean shouldBroadcast = this.musicBroadcastActive || this.musicRemainingTicks > 0;
        boolean dirty = hasAnyMusicState();
        this.musicRemainingTicks = 0;
        this.currentMusicIndex = -1;
        this.musicType = -1;
        this.musicBroadcastActive = false;
        if (shouldBroadcast && this.player instanceof ServerPlayer serverPlayer && serverPlayer.getServer() != null) {
            SingerMusicS2CPacket packet = SingerMusicS2CPacket.stopSinger(serverPlayer.getUUID());
            for (ServerPlayer recipient : serverPlayer.getServer().getPlayerList().getPlayers()) {
                if (recipient != null) {
                    ServerPlayNetworking.send(recipient, packet);
                }
            }
        }
        if (dirty) {
            this.sync();
        }
    }

    public boolean isActiveSinger() {
        if (!isActive || player == null || player.level().isClientSide())
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        return gameWorld != null && gameWorld.isRole(player, ModRoles.SINGER);
    }

    public boolean canUseAbility() {
        return abilityCooldown <= 0 && isActive;
    }

    public boolean useAbility() {
        if (!canUseAbility()) {
            return false;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        if (!isActiveSinger() || this.musicBroadcastActive) {
            return false;
        }
        ServerLevel world = serverPlayer.serverLevel();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(world);
        if (gameWorld == null || !isMatchAcceptingMusic(gameWorld.getGameStatus())) {
            return false;
        }
        if (serverPlayer.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        if (getMusicSound(this.musicType) == null) {
            return false;
        }
        ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
        this.currentMusicIndex = this.musicType - 1;
        this.musicRemainingTicks = MUSIC_DURATION;
        this.musicBroadcastActive = true;
        this.abilityCooldown = ABILITY_COOLDOWN;
        SingerMusicS2CPacket startPacket = SingerMusicS2CPacket.start(
                serverPlayer.getUUID(), this.musicType, MUSIC_DURATION,
                serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ());
        for (ServerPlayer listener : world.players()) {
            if (listener != null) {
                ServerPlayNetworking.send(listener, startPacket);
            }
        }
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.singer.music_played")
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        this.sync();
        return true;
    }

    public float getCooldownSeconds() {
        return abilityCooldown / 20.0f;
    }

    public void sync() {
        if (player != null && !player.level().isClientSide()) {
            ModComponents.SINGER.sync(this.player);
        }
    }

    @Override
    public void serverTick() {
        if (player == null || player.level().isClientSide()) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        boolean matchAccepting = gameWorld != null && isMatchAcceptingMusic(gameWorld.getGameStatus());
        boolean aliveParticipant = !player.isSpectator() && GameUtils.isPlayerAliveAndSurvival(player);
        if (!isActiveSinger() || !matchAccepting || !aliveParticipant) {
            if (hasAnyMusicState()) {
                stopMusic();
            }
            return;
        }
        if (this.abilityCooldown > 0) {
            this.abilityCooldown--;
            if (this.abilityCooldown % 20 == 0 || this.abilityCooldown == 0) {
                this.sync();
            }
        }
        if (this.musicRemainingTicks > 0) {
            this.musicRemainingTicks--;
            if (this.musicRemainingTicks > 0 && this.musicRemainingTicks % 20 == 0) {
                applySpeedEffectToNearbyPlayers();
                this.sync();
            }
            if (this.musicRemainingTicks == 0) {
                stopMusic();
            }
        } else if (this.musicBroadcastActive || this.currentMusicIndex != -1 || this.musicType != -1) {
            stopMusic();
        }
    }

    private void applySpeedEffectToNearbyPlayers() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        ServerLevel world = serverPlayer.serverLevel();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(world);
        double maxRange = getBuffRange(musicType);
        double maxRangeSq = maxRange * maxRange;
        for (Player target : world.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(target))
                continue;
            double distance = target.distanceToSqr(player);
            if (distance > maxRangeSq)
                continue;
            if (!target.getUUID().equals(this.player.getUUID()))
                target.displayClientMessage(Component.translatable("message.noellesroles.singer.music_heard")
                        .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            switch (musicType) {
                case 1:
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 50, 0, false, true, true));
                    break;
                case 2:
                    if (gameWorld != null && gameWorld.isInnocent(target)) {
                        var pmd = SREPlayerMoodComponent.KEY.get(target);
                        if (pmd != null) {
                            float oldMood = pmd.getMood();
                            if (oldMood < 1F) {
                                float nmd = Math.min(1F, oldMood + 0.01f);
                                pmd.setMood(nmd);
                                pmd.sync();
                            }
                        }
                    }
                    break;
                case 3:
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 0, false, true, true));
                    break;
                case 4:
                    target.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 50, 4, false, true, true));
                    break;
                case 5:
                    if (target != player && player.hasLineOfSight(target)) {
                        target.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, 40, 0, false, true, true));
                    }
                    break;
                default:
            }
        }
    }

    @Override
    public void clientTick() {
        if (this.abilityCooldown > 1) {
            this.abilityCooldown--;
        }
        if (this.musicRemainingTicks > 1) {
            this.musicRemainingTicks--;
        }
    }

    public boolean isPlayingMusic() {
        return musicRemainingTicks > 0;
    }

    public static boolean buyDisc(@NotNull Player player, int discId) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        if (getMusicSound(discId) == null) {
            return false;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.serverLevel());
        if (gameWorld == null || !isMatchAcceptingMusic(gameWorld.getGameStatus())) {
            return false;
        }
        if (serverPlayer.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        SingerPlayerComponent spc = SingerPlayerComponent.KEY.get(serverPlayer);
        if (spc == null || !spc.isActiveSinger() || spc.musicRemainingTicks > 0 || spc.musicBroadcastActive) {
            return false;
        }
        if (!spc.canUseAbility()) {
            if (spc.abilityCooldown > 0) {
                serverPlayer.displayClientMessage(
                        Component.translatable("message.noellesroles.singer.on_cooldown", (spc.abilityCooldown + 19) / 20)
                                .withStyle(ChatFormatting.RED), true);
            }
            return false;
        }
        spc.musicType = discId;
        if (!spc.useAbility()) {
            spc.musicType = -1;
            return false;
        }
        if (spc.abilityCooldown < ABILITY_COOLDOWN) {
            spc.abilityCooldown = ABILITY_COOLDOWN;
            spc.sync();
        }
        serverPlayer.getCooldowns().addCooldown(ModItems.SINGER_MUSIC_DISC, ABILITY_COOLDOWN);
        SRE.REPLAY_MANAGER.recordSkillUsed(serverPlayer.getUUID(),
                BuiltInRegistries.ITEM.getKey(ModItems.SINGER_MUSIC_DISC));
        return true;
    }

    @Override
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("abilityCooldown", this.abilityCooldown);
        tag.putBoolean("isActive", this.isActive);
        tag.putInt("currentMusicIndex", this.currentMusicIndex);
        tag.putInt("musicRemainingTicks", this.musicRemainingTicks);
        tag.putInt("musicType", this.musicType);
    }

    @Override
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.abilityCooldown = tag.contains("abilityCooldown") ? tag.getInt("abilityCooldown") : 0;
        this.musicType = tag.contains("musicType") ? tag.getInt("musicType") : -1;
        this.isActive = tag.contains("isActive") && tag.getBoolean("isActive");
        this.currentMusicIndex = tag.contains("currentMusicIndex") ? tag.getInt("currentMusicIndex") : -1;
        this.musicRemainingTicks = tag.contains("musicRemainingTicks") ? tag.getInt("musicRemainingTicks") : 0;
    }

    @Override
    public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }

    @Override
    public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
