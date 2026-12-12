// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game.modes;

import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameLifecycleManager;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.roles.SpecialGameModeModifiers;
import io.wifi.starrailexpress.network.original.AnnounceWelcomePayload;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.noellesroles.init.FunnyItems;
import org.agmas.noellesroles.utils.RoleUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

public class SRETntTagGameMode extends GameMode {
    private static final int HOT_POTATO_WIN_COLOR = 0xFF6B24;
    private static final int INTERMISSION_TICKS = 5 * 20;
    private static final int TRANSFER_COOLDOWN_TICKS = 15;
    private static boolean attackHookRegistered = false;

    private final Map<UUID, Long> lastTransferTick = new HashMap<>();
    private boolean roundActive = false;
    private int roundTicksLeft = 0;
    private int intermissionTicksLeft = 0;

    public SRETntTagGameMode(ResourceLocation identifier) {
        super(identifier, 10, 2);
        registerAttackHookOnce();
    }

    private static synchronized void registerAttackHookOnce() {
        if (attackHookRegistered) {
            return;
        }
        attackHookRegistered = true;
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (!world.isClientSide && player instanceof ServerPlayer attacker && entity instanceof ServerPlayer target) {
                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(world);
                if (gameWorld != null && gameWorld.isRunning() && gameWorld.getGameMode() == SREGameModes.TNT_TAG) {
                    if (tryTransferPotato(attacker, target)) {
                        return InteractionResult.SUCCESS;
                    }
                }
            }
            return InteractionResult.PASS;
        });
    }

    @Override
    public boolean hasSafeTime() {
        return false;
    }

    @Override
    public boolean hasMood() {
        return false;
    }

    @Override
    public boolean canHaveMeeting() {
        return false;
    }

    @Override
    public boolean canAllPeopleSeeTime() {
        return true;
    }

    @Override
    public void initializeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent, List<ServerPlayer> players) {
        var current = GameLifecycleManager.assignmentGuard(serverWorld);
        Harpymodloader.refreshRoles();
        gameWorldComponent.clearRoleMap();
        WorldModifierComponent modifierComp = WorldModifierComponent.KEY.get(serverWorld);
        modifierComp.getModifiers().clear();
        modifierComp.sync();

        lastTransferTick.clear();
        roundActive = false;
        roundTicksLeft = 0;
        intermissionTicksLeft = 3 * 20;

        for (ServerPlayer player : players) {
            gameWorldComponent.addRole(player, TMMRoles.CIVILIAN, false);
        }
        gameWorldComponent.syncRoles();

        for (ServerPlayer player : players) {
            ServerPlayNetworking.send(player, new AnnounceWelcomePayload(
                    TMMRoles.CIVILIAN.identifier().toString(), 0, players.size()));
            ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, TMMRoles.CIVILIAN);
            if (!current.getAsBoolean()) return;
        }
    }

    @Override
    public void finalizeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        clearAllPotatoes(serverWorld);
        resetServerState();
        super.finalizeGame(serverWorld, gameWorldComponent);
    }

    @Override
    public void resetServerState() {
        super.resetServerState();
        lastTransferTick.clear();
        roundActive = false;
        roundTicksLeft = 0;
        intermissionTicksLeft = 0;
    }

    @Override
    public void stopGame(ServerLevel world) {
        clearAllPotatoes(world);
        roundActive = false;
        super.stopGame(world);
    }

    private void clearAllPotatoes(ServerLevel serverWorld) {
        WorldModifierComponent modifierComp = WorldModifierComponent.KEY.get(serverWorld);
        for (ServerPlayer player : serverWorld.players()) {
            RoleUtils.clearAllSatisfiedItems(player, FunnyItems.HOT_POTATO);
            modifierComp.removeModifier(player.getUUID(), SpecialGameModeModifiers.TNT_TAGGED);
        }
        modifierComp.sync();
    }

    private static List<ServerPlayer> getAliveParticipants(ServerLevel serverWorld) {
        List<ServerPlayer> alive = new ArrayList<>();
        for (ServerPlayer player : serverWorld.players()) {
            if (!io.wifi.starrailexpress.api.PlayerParticipationFilter.isExcluded(player)
                    && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
                alive.add(player);
            }
        }
        return alive;
    }

    public static boolean isTagged(ServerPlayer player) {
        WorldModifierComponent modifierComp = WorldModifierComponent.KEY.getNullable(player.level());
        return modifierComp != null && modifierComp.isModifier(player, SpecialGameModeModifiers.TNT_TAGGED);
    }

    public static boolean tryTransferPotato(ServerPlayer fromPlayer, ServerPlayer toPlayer) {
        if (fromPlayer == null || toPlayer == null || fromPlayer == toPlayer) {
            return false;
        }
        if (!(fromPlayer.level() instanceof ServerLevel serverWorld) || fromPlayer.level() != toPlayer.level()) {
            return false;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverWorld);
        if (!gameWorld.isRunning() || !(gameWorld.getModeRuntime() instanceof SRETntTagGameMode tntMode) || !tntMode.roundActive) {
            return false;
        }
        if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(fromPlayer)
                || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(toPlayer)) {
            return false;
        }
        if (!isTagged(fromPlayer) || isTagged(toPlayer)) {
            return false;
        }
        long now = serverWorld.getGameTime();
        long lastFrom = tntMode.lastTransferTick.getOrDefault(fromPlayer.getUUID(), -9999L);
        if (now - lastFrom < TRANSFER_COOLDOWN_TICKS) {
            return false;
        }

        tntMode.lastTransferTick.put(fromPlayer.getUUID(), now);
        tntMode.lastTransferTick.put(toPlayer.getUUID(), now);

        WorldModifierComponent modifierComp = WorldModifierComponent.KEY.get(serverWorld);
        modifierComp.removeModifier(fromPlayer.getUUID(), SpecialGameModeModifiers.TNT_TAGGED);
        RoleUtils.clearAllSatisfiedItems(fromPlayer, FunnyItems.HOT_POTATO);
        fromPlayer.removeEffect(MobEffects.MOVEMENT_SPEED);

        modifierComp.addModifier(toPlayer.getUUID(), SpecialGameModeModifiers.TNT_TAGGED, false);
        modifierComp.sync();
        giveHotPotato(toPlayer);

        serverWorld.playSound(null, toPlayer.blockPosition(), SoundEvents.TNT_PRIMED, SoundSource.PLAYERS, 1.2F, 1.25F);
        serverWorld.sendParticles(ParticleTypes.LAVA, toPlayer.getX(), toPlayer.getY() + 1.0, toPlayer.getZ(),
                10, 0.3, 0.4, 0.3, 0.05);

        Component transferMsg = Component.translatable("replay.event.game.gamemode.tnttag.transform",
                        fromPlayer.getDisplayName(), toPlayer.getDisplayName())
                .withStyle(ChatFormatting.GOLD);
        for (ServerPlayer p : serverWorld.players()) {
            p.sendSystemMessage(transferMsg);
        }
        return true;
    }

    private static void giveHotPotato(ServerPlayer player) {
        boolean hasPotato = false;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).is(FunnyItems.HOT_POTATO)) {
                hasPotato = true;
                break;
            }
        }
        if (!hasPotato) {
            if (player.getInventory().getItem(0).isEmpty()) {
                player.getInventory().setItem(0, FunnyItems.HOT_POTATO.getDefaultInstance());
            } else {
                RoleUtils.giveOrDropItem(player, FunnyItems.HOT_POTATO.getDefaultInstance());
            }
        }
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 40, 2, false, true, false));
    }

    private void startNextRound(ServerLevel serverWorld, List<ServerPlayer> alivePlayers) {
        clearAllPotatoes(serverWorld);
        int holderCount = Math.max(1, Math.min(alivePlayers.size() - 1, alivePlayers.size() / 4));
        List<ServerPlayer> shuffled = new ArrayList<>(alivePlayers);
        Collections.shuffle(shuffled, new java.util.Random(serverWorld.random.nextLong()));
        List<ServerPlayer> holders = shuffled.subList(0, holderCount);

        WorldModifierComponent modifierComp = WorldModifierComponent.KEY.get(serverWorld);
        for (ServerPlayer holder : holders) {
            modifierComp.addModifier(holder.getUUID(), SpecialGameModeModifiers.TNT_TAGGED, false);
            giveHotPotato(holder);
            serverWorld.playSound(null, holder.blockPosition(), SoundEvents.TNT_PRIMED, SoundSource.PLAYERS, 1.4F, 1.0F);
        }
        modifierComp.sync();

        int seconds = Math.max(15, Math.min(35, 16 + alivePlayers.size() * 2));
        this.roundTicksLeft = seconds * 20;
        this.roundActive = true;

        String holderNames = holders.stream().map(p -> p.getName().getString()).collect(Collectors.joining(", "));
        Component msg = Component.translatable("gui.sre.gamemode.tnt_tag.new_round", holderNames)
                .withStyle(ChatFormatting.YELLOW);
        for (ServerPlayer p : serverWorld.players()) {
            p.sendSystemMessage(msg);
        }
    }

    private void detonateRound(ServerLevel serverWorld) {
        this.roundActive = false;
        WorldModifierComponent modifierComp = WorldModifierComponent.KEY.get(serverWorld);
        List<ServerPlayer> victims = new ArrayList<>();
        for (ServerPlayer player : getAliveParticipants(serverWorld)) {
            if (modifierComp.isModifier(player, SpecialGameModeModifiers.TNT_TAGGED)) {
                victims.add(player);
            }
        }

        for (ServerPlayer victim : victims) {
            RoleUtils.clearAllSatisfiedItems(victim, FunnyItems.HOT_POTATO);
            modifierComp.removeModifier(victim.getUUID(), SpecialGameModeModifiers.TNT_TAGGED);
            serverWorld.playSound(null, victim.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(),
                    SoundSource.PLAYERS, 2.0F, 1.0F);
            serverWorld.sendParticles(ParticleTypes.EXPLOSION_EMITTER,
                    victim.getX(), victim.getY() + 1.0, victim.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
            GameUtils.forceKillPlayer(victim, true, null, GameConstants.DeathReasons.HOT_POTATO);
        }
        modifierComp.sync();

        if (!victims.isEmpty()) {
            String victimNames = victims.stream().map(p -> p.getName().getString()).collect(Collectors.joining(", "));
            Component msg = Component.translatable("gui.sre.gamemode.tnt_tag.bomb", victimNames)
                    .withStyle(ChatFormatting.RED);
            for (ServerPlayer p : serverWorld.players()) {
                p.sendSystemMessage(msg);
            }
        }
        this.intermissionTicksLeft = INTERMISSION_TICKS;
    }

    private void finishWithSurvivor(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent, List<ServerPlayer> alive) {
        SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(serverWorld);
        roundEnd.CustomWinnerPlayers.clear();
        if (alive.isEmpty()) {
            roundEnd.setRoundEndData(new ArrayList<>(serverWorld.players()), GameUtils.WinStatus.NO_PLAYER);
            GameUtils.stopGame(serverWorld);
            return;
        }
        ServerPlayer winner = alive.getFirst();
        gameWorldComponent.setLooseEndWinner(winner.getUUID());
        roundEnd.CustomWinnerID = "hot_potato";
        roundEnd.CustomWinnerColor = HOT_POTATO_WIN_COLOR;
        roundEnd.setRoundEndData(new ArrayList<>(serverWorld.players()), GameUtils.WinStatus.CUSTOM);
        roundEnd.CustomWinnerPlayers.add(winner.getUUID());
        roundEnd.setPlayerWin(winner.getUUID(), true);
        roundEnd.sync();
        GameUtils.stopGame(serverWorld);
    }

    @Override
    public void tickServerGameLoop(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        super.tickServerGameLoop(serverWorld, gameWorldComponent);
        if (gameWorldComponent.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) {
            return;
        }

        List<ServerPlayer> alive = getAliveParticipants(serverWorld);
        if (alive.size() <= 1) {
            finishWithSurvivor(serverWorld, gameWorldComponent, alive);
            return;
        }
        if (!SREGameTimeComponent.KEY.get(serverWorld).hasTime()) {
            finishWithSurvivor(serverWorld, gameWorldComponent, List.of(alive.get(serverWorld.random.nextInt(alive.size()))));
            return;
        }

        if (!roundActive) {
            if (intermissionTicksLeft > 0) {
                if (intermissionTicksLeft % 20 == 0) {
                    int sec = Math.max(1, intermissionTicksLeft / 20);
                    Component tip = Component.translatable("gui.sre.gamemode.tnt_tag.next_round_time", sec)
                            .withStyle(ChatFormatting.AQUA);
                    for (ServerPlayer p : serverWorld.players()) {
                        p.displayClientMessage(tip, true);
                    }
                }
                intermissionTicksLeft--;
                return;
            }
            startNextRound(serverWorld, alive);
            return;
        }

        boolean anyHolderAlive = false;
        for (ServerPlayer p : alive) {
            if (isTagged(p)) {
                anyHolderAlive = true;
                if (serverWorld.getGameTime() % 10 == 0) {
                    giveHotPotato(p);
                }
            }
        }
        if (!anyHolderAlive) {
            // Holder disconnected or died to map hazard mid-round -> start intermission if >1 left
            this.roundActive = false;
            this.intermissionTicksLeft = 40;
            return;
        }

        if (roundTicksLeft > 0) {
            if (roundTicksLeft % 20 == 0 || (roundTicksLeft <= 100 && roundTicksLeft % 10 == 0)) {
                String timeText = Math.max(1, (roundTicksLeft + 19) / 20) + "s";
                for (ServerPlayer p : serverWorld.players()) {
                    boolean tagged = isTagged(p) && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p);
                    Component status = tagged
                            ? Component.translatable("gui.sre.gamemode.tnt_tag.bomb_time_having", timeText)
                                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
                            : Component.translatable("gui.sre.gamemode.tnt_tag.bomb_time", timeText)
                                    .withStyle(ChatFormatting.YELLOW);
                    p.displayClientMessage(status, true);
                    if (tagged && roundTicksLeft <= 100 && roundTicksLeft % 20 == 0) {
                        p.playNotifySound(SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.MASTER, 1.0F, 1.8F);
                    }
                }
            }
            roundTicksLeft--;
            if (roundTicksLeft <= 0) {
                detonateRound(serverWorld);
                List<ServerPlayer> survivors = getAliveParticipants(serverWorld);
                if (survivors.size() <= 1) {
                    finishWithSurvivor(serverWorld, gameWorldComponent, survivors);
                }
            }
        }
    }
}
