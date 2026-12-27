package io.wifi.starrailexpress.game;

import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.RoleVisibilityService;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.game.LifecycleGameTest.TestPlayer;
import io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.level.GameType;
import org.agmas.noellesroles.component.DeathPenaltyComponent;
import org.agmas.noellesroles.component.DefibrillatorComponent;
import org.agmas.noellesroles.init.events.ConspiratorRestriction;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.PlayerStatsBeforeRefugee;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import org.agmas.noellesroles.game.roles.innocence.magician.MagicianPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.ladysnake.cca.internal.base.ComponentUpdatePayload;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RoleVisibilityGameTest implements FabricGameTest {
    private static final class Capture extends ChannelOutboundHandlerAdapter {
        final SRERoleWorldComponent client = new SRERoleWorldComponent(null);
        final TestPlayer player;
        CompoundTag tag;

        Capture(TestPlayer player) {
            this.player = player;
            player.channel.pipeline().addLast(this);
        }

        @Override public void write(ChannelHandlerContext context, Object packet, ChannelPromise promise) throws Exception {
            if (packet instanceof ClientboundCustomPayloadPacket custom && custom.payload() instanceof ComponentUpdatePayload<?> update
                    && update.componentKeyId().equals(SRERoleWorldComponent.KEY.getId())) {
                var buffer = new RegistryFriendlyByteBuf(update.buf().duplicate(), player.registryAccess());
                tag = buffer.readNbt();
                buffer.readerIndex(update.buf().readerIndex());
                client.applySyncPacket(buffer);
            }
            super.write(context, packet, promise);
        }

        SRERoleWorldComponent view() {
            player.channel.runPendingTasks();
            if (tag == null || client.incompatibleView()) throw new AssertionError("Missing v2 view for " + player.getScoreboardName());
            return client;
        }
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void viewsAreReplacedPerRecipient(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previous = game.gameMode;
        var service = RoleVisibilityService.get(world);
        try (var normal = new TestPlayer(world, "view_normal"); var ally = new TestPlayer(world, "view_ally");
             var target = new TestPlayer(world, "view_target"); var scout = new TestPlayer(world, "view_scout");
             var spectator = new TestPlayer(world, "view_spectator")) {
            var normalWire = new Capture(normal);
            var teamWire = new Capture(ally);
            var scoutWire = new Capture(scout);
            var observerWire = new Capture(spectator);
            for (var player : List.of(normal, ally, target, scout)) player.setGameMode(GameType.ADVENTURE);
            spectator.setGameMode(GameType.SPECTATOR);
            game.gameMode = SREGameModes.MURDER;
            game.addRole(normal, TMMRoles.CIVILIAN, false);
            game.addRole(ally, TMMRoles.KILLER, false);
            game.addRole(target, ModRoles.BOMBER, false);
            game.addRole(scout, TMMRoles.VIGILANTE, false);
            game.setGameStatus(GameStatus.ACTIVE);
            helper.assertTrue(normalWire.view().getRoles().equals(Map.of(normal.getUUID(), TMMRoles.CIVILIAN))
                    && !normalWire.tag.toString().contains(target.getUUID().toString()), "Unrelated identity sent");
            helper.assertTrue(teamWire.view().isVisibleTeammate(target.getUUID()) && teamWire.view().getRole(target) == ModRoles.BOMBER
                    && teamWire.view().getRole(normal) == null, "Wrong ally visibility");
            game.addRole(target, ModRoles.GHOST);
            helper.assertTrue(teamWire.view().isInstinctHidden(target.getUUID())
                    && teamWire.view().getRole(target) == null, "Ghost leaked to killer instinct");
            var clock = io.wifi.starrailexpress.cca.SREGameTimeComponent.KEY.get(world);
            int previousTime = clock.getTime();
            try {
                clock.setTime(GameConstants.getFurandoruSafeLine());
                game.addRole(target, RedHouseRoles.FURANDORU);
                helper.assertTrue(teamWire.view().isInstinctHidden(target.getUUID()), "Furandoru visible at safe line");
                game.addRole(ally, ModRoles.CANDLE_BEARER);
                helper.assertTrue(teamWire.view().isInstinctHidden(target.getUUID()), "Neutral bypassed safe line");
                clock.setTime(GameConstants.getFurandoruSafeLine() - 1);
                service.markInstinctDirty();
                service.tick();
                helper.assertTrue(!teamWire.view().isInstinctHidden(target.getUUID()), "Safe line protection persisted");
            } finally {
                clock.setTime(previousTime);
            }
            for (var viewer : List.of(ModRoles.CANDLE_BEARER, ModRoles.JESTER, RedHouseRoles.KOAKUMA)) {
                game.addRole(ally, viewer);
                helper.assertTrue(viewer.canUseInstinct() && viewer.haveInstinctNightVision(), "Missing instinct lighting");
                game.addRole(target, ModRoles.GHOST);
                helper.assertTrue(teamWire.view().isInstinctHidden(target.getUUID(), true), "Neutral bypassed Ghost");
                game.addRole(target, ModRoles.MERCENARY);
                helper.assertTrue(teamWire.view().isInstinctHidden(target.getUUID(), true)
                        && !teamWire.view().isInstinctHidden(target.getUUID(), false)
                        && teamWire.view().getRole(target) == null, "Anonymous on-only hiding lost");
            }
            game.addRole(target, ModRoles.BOMBER);
            helper.assertTrue(!teamWire.view().isInstinctHidden(target.getUUID(), true), "Stale instinct after role change");
            game.addRole(ally, ModRoles.JESTER);
            helper.assertTrue(!teamWire.view().isVisibleTeammate(target.getUUID()) && teamWire.view().getRole(target) == null
                    && teamWire.view().getInstinctColorOverride(target.getUUID()) == null
                    && !teamWire.tag.contains("teammates"), "Jester received killer team information");
            helper.assertTrue(service.grant(ally, target, 100) && teamWire.view().isInspected(target.getUUID())
                    && !teamWire.view().isVisibleTeammate(target.getUUID()), "Jester inspection granted team membership");
            service.revoke(ally, target.getUUID());
            game.addRole(ally, ModRoles.VULTURE);
            helper.assertTrue(teamWire.view().isVisibleTeammate(target.getUUID()) && teamWire.view().getRole(target) == null,
                    "Faction-only roles lost teammate visibility");
            game.addRole(ally, ModRoles.LOST_KILLER);
            helper.assertTrue(!teamWire.view().isVisibleTeammate(target.getUUID()) && teamWire.view().getRole(target) == null,
                    "Hidden killer received team information");
            game.addRole(ally, TMMRoles.KILLER);
            helper.assertTrue(observerWire.view().getRoles().equals(game.getRoles()), "Spectator missing roles");
            game.addRole(target, TMMRoles.LOOSE_END);
            helper.assertTrue(normalWire.view().getRole(target) == null
                    && normalWire.view().getPublicSkinRole(target.getUUID()) == TMMRoles.LOOSE_END
                    && normalWire.view().isPublicLooseEndVisual(target.getUUID())
                    && observerWire.view().getRole(target) == TMMRoles.LOOSE_END,
                    "Loose end public fixed skin failed to sync without leaking role");
            game.addRole(target, ModRoles.BOMBER);
            helper.assertTrue(normalWire.view().getPublicSkinRole(target.getUUID()) == null
                    && !normalWire.view().isPublicLooseEndVisual(target.getUUID()),
                    "Stale loose end public fixed skin survived role change");
            helper.assertTrue(service.grant(scout, target, 100) && scoutWire.view().isInspected(target.getUUID())
                    && scoutWire.view().getRoles().keySet().equals(Set.of(scout.getUUID(), target.getUUID())), "Grant scope");
            service.revoke(scout, target.getUUID());
            helper.assertTrue(scoutWire.view().getRole(target) == null && !scoutWire.view().isInspected(target.getUUID()), "Stale grant");
            service.grant(scout, target, 100);
            game.addRole(target, ModRoles.MAGICIAN);
            MagicianPlayerComponent.KEY.get(target).setDisguiseRoleId(ModRoles.BOMBER.identifier());
            helper.assertTrue(teamWire.view().getRole(target) == ModRoles.BOMBER && !teamWire.tag.toString().contains(ModRoles.MAGICIAN.identifier().toString())
                    && scoutWire.view().getRole(target) == null && observerWire.view().getRole(target) == ModRoles.MAGICIAN, "Disguise or change leaked");
            spectator.setGameMode(GameType.ADVENTURE);
            service.tick();
            helper.assertTrue(observerWire.view().getRoles().isEmpty(), "Spectator retained access");
            normal.setGameMode(GameType.SPECTATOR);
            service.tick();
            helper.assertTrue(normalWire.view().getRoles().size() == 4, "Death did not update view");
            normal.setGameMode(GameType.ADVENTURE);
            service.tick();
            helper.assertTrue(normalWire.view().getRoles().size() == 1, "Revival retained observer data");
            var saved = new CompoundTag();
            SRERoleWorldComponent.KEY.get(world).writeToNbt(saved, world.registryAccess());
            helper.assertTrue(saved.getCompound("roles").size() == 4 && !saved.contains("roleViewVersion"), "Save was filtered");
            var legacy = new SRERoleWorldComponent(null);
            legacy.readFromNbt(normalWire.tag, world.registryAccess());
            helper.assertTrue(legacy.getRoles().equals(normalWire.view().getRoles()), "Legacy client got additional roles");
            var oldServer = new RegistryFriendlyByteBuf(Unpooled.buffer(), world.registryAccess());
            try {
                oldServer.writeNbt(saved);
                legacy.applySyncPacket(oldServer);
                helper.assertTrue(legacy.incompatibleView() && legacy.getRoles().isEmpty(), "Accepted unversioned full map");
            } finally { oldServer.release(); }
            service.publishFinalRoles();
            helper.assertTrue(normalWire.view().getRoles().equals(game.getRoles()), "Final snapshot missing");
            game.setGameStatus(GameStatus.INACTIVE);
            helper.assertTrue(normalWire.view().getRoles().isEmpty(), "Final snapshot survived round");
        } finally {
            game.gameMode = previous;
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void assignmentsOwnVisibilityAndRollback(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var component = SRERoleWorldComponent.KEY.get(world);
        var service = component.visibility();
        try (var scout = new TestPlayer(world, "view_writer"); var target = new TestPlayer(world, "view_rollback")) {
            var wire = new Capture(scout);
            scout.setGameMode(GameType.ADVENTURE);
            target.setGameMode(GameType.ADVENTURE);
            game.addRole(scout, TMMRoles.VIGILANTE, false);
            game.addRole(target, TMMRoles.KILLER, false);
            game.setGameStatus(GameStatus.ACTIVE);
            var id = target.getUUID();
            long initial = component.assignmentSequence(id);
            game.getRoles().remove(id);
            helper.assertTrue(game.getRole(target) == TMMRoles.KILLER, "A snapshot leaked the backing map");
            helper.assertTrue(service.grant(scout, target, 100), "Grant failed");
            long sent = wire.view().viewRevision();
            var removal = component.stageRole(target, null);
            helper.assertTrue(game.getRole(target) == null && component.assignmentSequence(id) == 0
                    && sent == wire.view().viewRevision(), "Removal was not silent");
            helper.assertTrue(removal.rollback() && !removal.rollback() && game.getRole(target) == TMMRoles.KILLER
                    && component.assignmentSequence(id) > initial, "Rollback did not create a fresh assignment");
            helper.assertTrue(wire.view().getRole(target) == null && !wire.view().isInspected(id)
                    && wire.view().viewRevision() == sent + 1, "Rollback resurrected a grant");
            helper.assertTrue(service.grant(scout, target, 100), "Second grant failed");
            game.addRole(target, TMMRoles.KILLER);
            helper.assertTrue(!wire.view().isInspected(id), "Same ID inherited a grant");
            helper.assertTrue(service.grant(scout, target, 100), "Third grant failed");
            game.addRole(scout, TMMRoles.VIGILANTE, false);
            service.tick();
            helper.assertTrue(!wire.view().isInspected(id), "Reassigned viewer kept a grant");
            var superseded = component.stageRole(target, TMMRoles.CIVILIAN);
            game.addRole(target, TMMRoles.CIVILIAN, false);
            helper.assertTrue(!superseded.rollback() && game.getRole(target) == TMMRoles.CIVILIAN,
                    "Late rollback overwrote a newer assignment");
            var expired = component.stageRole(target, null);
            game.clearRoleMap(false);
            helper.assertTrue(!expired.rollback() && game.getRole(target) == null, "Cross-round rollback");
            var first = component.stageRole(target, TMMRoles.CIVILIAN);
            helper.assertTrue(first.rollback() && game.getRole(target) == null && component.assignmentSequence(id) == 0,
                    "Rollback retained a first assignment");
        } finally {
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void inspectionExpiresAndDoesNotFollowReconnect(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var service = RoleVisibilityService.get(world);
        var clock = world.getServer().getWorldData().overworldData();
        long start = clock.getGameTime();
        try (var scout = new TestPlayer(world, "view_rejoin"); var target = new TestPlayer(world, "view_expiry")) {
            var wire = new Capture(scout);
            scout.setGameMode(GameType.ADVENTURE);
            target.setGameMode(GameType.ADVENTURE);
            game.addRole(scout, TMMRoles.VIGILANTE, false);
            game.addRole(target, TMMRoles.KILLER, false);
            game.setGameStatus(GameStatus.ACTIVE);
            helper.assertTrue(service.grant(scout, target, 5), "Grant failed");
            clock.setGameTime(start + 4);
            service.tick();
            helper.assertTrue(wire.view().getRole(target) == TMMRoles.KILLER, "Grant expired early");
            long revision = wire.view().viewRevision();
            clock.setGameTime(start + 5);
            service.tick();
            service.tick();
            helper.assertTrue(wire.view().getRole(target) == null && wire.view().viewRevision() == revision + 1,
                    "Expiry failed to send exactly one replacement");
            service.grant(scout, target, 100);
            var cookie = CommonListenerCookie.createInitial(scout.getGameProfile(), false);
            scout.connection.onDisconnect(new DisconnectionDetails(Component.literal("rejoin")));
            try (var next = new TestPlayer(world, cookie)) {
                var second = new Capture(next);
                next.setGameMode(GameType.ADVENTURE);
                SRERoleWorldComponent.KEY.get(world).syncWith(next);
                helper.assertTrue(second.view().getRole(next) == TMMRoles.VIGILANTE && second.view().getRole(target) == null,
                        "Reconnected entity inherited inspection");
            }
        } finally {
            clock.setGameTime(start);
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void privateComponentsKeepSaveAndWireDataSeparate(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), world.registryAccess());
        var previous = game.gameMode;
        try (var viewer = new TestPlayer(world, "field_viewer"); var owner = new TestPlayer(world, "field_owner")) {
            game.gameMode = SREGameModes.MURDER;
            viewer.setGameMode(GameType.ADVENTURE);
            game.addRole(viewer, TMMRoles.CIVILIAN, false);
            game.setGameStatus(GameStatus.ACTIVE);
            var body = new io.wifi.starrailexpress.content.entity.PlayerBodyEntity(
                    io.wifi.starrailexpress.index.TMMEntities.PLAYER_BODY, world);
            var data = body.getComponent();
            data.setKillerUuid(owner.getUUID(), false);
            data.setConspiratorEvidenceUuid(owner.getUUID(), false);
            data.setDeathReason("test:reason", false);
            data.isFakeBody = true;
            var save = new CompoundTag();
            data.writeToNbtFromBody(save, world.registryAccess());
            data.writeSyncPacket(buf, viewer);
            var wire = buf.readNbt();
            for (var key : List.of("playerRole", "Killer", "ConspiratorEvidence", "isFakeBody", "DeathReason")) {
                helper.assertTrue(save.contains(key) && !wire.contains(key), "Wrong corpse visibility: " + key);
            }
            helper.assertTrue(body.getArmorSlots().iterator().hasNext(), "Missing armor slots");
            var poison = new io.wifi.starrailexpress.cca.SREPlayerPoisonComponent(viewer);
            poison.poisoner = owner.getUUID();
            poison.poisonTicks = 80;
            poison.fakePoison = true;
            poison.writeSyncPacket(buf, viewer);
            wire = buf.readNbt();
            helper.assertTrue(wire.getInt("poisonTicks") == 80 && !wire.contains("poisoner") && !wire.contains("fakePoison"),
                    "Victim lost poison effects or learned their source");
            var morph = new org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent(owner);
            morph.disguise = viewer.getUUID();
            morph.morphTicks = 245;
            morph.writeSyncPacket(buf, viewer);
            wire = buf.readNbt();
            helper.assertTrue(wire.hasUUID("disguise") && wire.getInt("morphTicks") > 0
                    && wire.getInt("morphTicks") != 245, "Observer received private duration or lost disguise");
            morph.writeSyncPacket(buf, owner);
            helper.assertTrue(buf.readNbt().getInt("morphTicks") == 245, "Owner lost disguise timer");
            var c4 = new org.agmas.noellesroles.cca.C4BackComponent(world);
            c4.addC4(viewer.getUUID(), owner.getUUID());
            c4.writeSyncPacket(buf, viewer);
            var carrier = buf.readNbt().getList("carriers", 10).getCompound(0);
            helper.assertTrue(carrier.getString("uuid").equals(viewer.getUUID().toString()) && carrier.size() == 1,
                    "Unexpected public C4 fields");
            save = new CompoundTag();
            c4.writeToNbt(save, world.registryAccess());
            helper.assertTrue(save.getList("carriers", 10).getCompound(0).contains("planter"), "Missing C4 owner in save");
        } finally {
            buf.release();
            game.gameMode = previous;
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void modeControlsClientDataAndResults(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previous = game.gameMode;
        var packet = new RegistryFriendlyByteBuf(Unpooled.buffer(), world.registryAccess());
        try (var observer = new TestPlayer(world, "view_private"); var target = new TestPlayer(world, "view_secret")) {
            game.gameMode = new GameMode(SRE.id("private_view"), 600, 2) {
                @Override public void initializeGame(ServerLevel level, SREGameWorldComponent component, List<ServerPlayer> players) {}
                @Override public boolean canHaveMeeting() { return false; }
                @Override public boolean allowSpectatorRoles(ServerPlayer viewer) { return false; }
                @Override public boolean revealFinalRoles() { return false; }
                @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registries) { tag.putString("secret", "private"); }
                @Override public void writeClientData(CompoundTag tag, HolderLookup.Provider registries, ServerPlayer recipient) {
                    tag.putUUID("viewer", recipient.getUUID());
                }
            };
            var capture = new Capture(observer);
            observer.setGameMode(GameType.SPECTATOR);
            game.addRole(target, TMMRoles.KILLER, false);
            game.setGameStatus(GameStatus.ACTIVE);
            helper.assertTrue(capture.view().getRoles().isEmpty(), "Private mode exposed live roles");
            RoleVisibilityService.get(world).publishFinalRoles();
            helper.assertTrue(capture.view().getRoles().isEmpty() && !capture.tag.getBoolean("finalRoles"), "Private results exposed");
            var saved = new CompoundTag();
            game.writeToNbt(saved, world.registryAccess());
            game.writeSyncPacket(packet, observer);
            var wire = packet.readNbt().getCompound("GameModeData");
            helper.assertTrue(saved.getCompound("GameModeData").contains("secret") && !wire.contains("secret")
                    && wire.getUUID("viewer").equals(observer.getUUID()), "Mode data crossed save/wire boundary");
        } finally {
            packet.release();
            game.gameMode = previous;
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void oldSavesCannotResumeHalfARound(GameTestHelper helper) {
        var world = helper.getLevel();
        for (var mode : SREGameModes.GAME_MODES.values()) {
            var first = new GameSession(world, mode, 40, null);
            var second = new GameSession(world, mode, 40, null);
            var runtime = first.modeSession.runtime();
            if (mode.identifier.getNamespace().equals("sre")) {
                helper.assertTrue(runtime != mode && runtime != second.modeSession.runtime(), "Shared mode: " + mode.identifier);
                runtime.safeTimeStarted = 123;
                helper.assertTrue(second.modeSession.runtime().safeTimeStarted == 0, "Timer leaked");
            }
            var legacy = new CompoundTag();
            legacy.putString("GameMode", mode.identifier.toString());
            legacy.putString("GameStatus", "ACTIVE");
            legacy.putInt("StartingPlayerCount", 7);
            legacy.putBoolean("isSkillAvailable", true);
            var restored = new SREGameWorldComponent(world);
            restored.readFromNbt(legacy, world.registryAccess());
            helper.assertTrue(restored.getGameMode() == mode && restored.getGameStatus() == GameStatus.INACTIVE
                    && restored.getStartingPlayerCount() == 0 && !restored.isSkillAvailable, "Unsafe resume: " + mode.identifier);
            legacy.putString("GameMode", "bad mode");
            restored.readFromNbt(legacy, world.registryAccess());
            helper.assertTrue(restored.getGameMode() == SREGameModes.MURDER && !restored.isRunning(), "Invalid mode fallback");
        }
        helper.succeed();
    }

    private static final class JoinRoleCapture extends ChannelOutboundHandlerAdapter {
        private final net.minecraft.core.RegistryAccess registries;
        final List<SRERoleWorldComponent> views = new ArrayList<>();

        JoinRoleCapture(net.minecraft.core.RegistryAccess registries) {
            this.registries = registries;
        }

        @Override public void write(ChannelHandlerContext context, Object packet, ChannelPromise promise) throws Exception {
            if (packet instanceof ClientboundCustomPayloadPacket custom && custom.payload() instanceof ComponentUpdatePayload<?> update
                    && update.componentKeyId().equals(SRERoleWorldComponent.KEY.getId())) {
                var buffer = new RegistryFriendlyByteBuf(update.buf().duplicate(), registries);
                var view = new SRERoleWorldComponent(null);
                view.applySyncPacket(buffer);
                views.add(view);
            }
            super.write(context, packet, promise);
        }
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void midGameJoinerSeesGhostWithoutConspiratorAndRespectsPenaltyWithConspirator(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previous = game.gameMode;
        var service = RoleVisibilityService.get(world);
        try (var ghost = new TestPlayer(world, "mid_ghost");
             var killer = new TestPlayer(world, "mid_killer")) {
            ghost.setGameMode(GameType.ADVENTURE);
            killer.setGameMode(GameType.ADVENTURE);
            game.gameMode = SREGameModes.MURDER;
            game.addRole(ghost, ModRoles.GHOST, false);
            game.addRole(killer, TMMRoles.KILLER, false);
            game.setGameStatus(GameStatus.ACTIVE);

            // Case 1: Mid-game joiner without Conspirator becomes SPECTATOR with full observer view of Ghost.
            var freeJoinCapture = new JoinRoleCapture(world.registryAccess());
            try (var lateFree = new TestPlayer(world, "mid_join_free", channel -> channel.pipeline().addLast(freeJoinCapture))) {
                lateFree.channel.runPendingTasks();
                helper.assertTrue(lateFree.isSpectator(), "Mid-game joiner was not placed in SPECTATOR");
                helper.assertTrue(!DeathPenaltyComponent.hasPenalty(lateFree), "Unexpected death penalty without Conspirator");
                helper.assertTrue(!freeJoinCapture.views.isEmpty(), "Mid-game joiner missed initial SRERoleWorldComponent sync");
                var initial = freeJoinCapture.views.getLast();
                helper.assertTrue(initial.getRole(ghost) == ModRoles.GHOST
                        && !initial.isInstinctHidden(ghost.getUUID(), true),
                        "Mid-game spectator missed Ghost role or had Ghost instinct-hidden: " + initial.getRoles());

                // Regression: RoleVisibilityService.tick() must self-heal a viewer missing from sentAccess (e.g. after reset()).
                service.reset();
                var healedWire = new Capture(lateFree);
                service.tick();
                helper.assertTrue(healedWire.view().getRole(ghost) == ModRoles.GHOST
                        && !healedWire.view().isInstinctHidden(ghost.getUUID(), true),
                        "RoleVisibilityService.tick() failed to resync viewer missing from sentAccess");
            }

            // Case 2: Mid-game joiner with living Conspirator receives DeathPenalty before initial role sync (zero leak).
            game.addRole(killer, ModRoles.CONSPIRATOR);
            var restrictedJoinCapture = new JoinRoleCapture(world.registryAccess());
            try (var lateRestricted = new TestPlayer(world, "mid_join_consp", channel -> channel.pipeline().addLast(restrictedJoinCapture))) {
                lateRestricted.channel.runPendingTasks();
                helper.assertTrue(lateRestricted.isSpectator(), "Conspirator mid-game joiner was not SPECTATOR");
                helper.assertTrue(DeathPenaltyComponent.hasPenalty(lateRestricted),
                        "Mid-game joiner did not receive Conspirator death penalty");
                helper.assertTrue(!restrictedJoinCapture.views.isEmpty(), "Conspirator mid-game joiner missed initial role view");
                for (var view : restrictedJoinCapture.views) {
                    helper.assertTrue(view.getRole(ghost) == null && view.getRole(killer) == null,
                            "Conspirator mid-game joiner leaked roles during placeNewPlayer: " + view.getRoles());
                    helper.assertTrue(!view.isInstinctHidden(ghost.getUUID(), true),
                            "Spectator should not receive living-player instinctHidden for Ghost");
                }

                // Once Conspirator is eliminated, penalty clears and next visibility tick promotes joiner to OBSERVER.
                var restoredWire = new Capture(lateRestricted);
                killer.setGameMode(GameType.SPECTATOR);
                ConspiratorRestriction.refresh(world);
                helper.assertTrue(!DeathPenaltyComponent.hasPenalty(lateRestricted),
                        "Conspirator penalty failed to clear after Conspirator elimination");
                service.tick();
                helper.assertTrue(restoredWire.view().getRole(ghost) == ModRoles.GHOST
                        && !restoredWire.view().isInstinctHidden(ghost.getUUID(), true),
                        "Mid-game joiner did not regain Ghost observer view after penalty cleared");
            }

            // Case 3: Inactive game must never apply Conspirator death penalty on join.
            game.setGameStatus(GameStatus.INACTIVE);
            killer.setGameMode(GameType.ADVENTURE);
            game.addRole(killer, ModRoles.CONSPIRATOR, false);
            try (var inactiveJoin = new TestPlayer(world, "mid_join_idle")) {
                helper.assertTrue(!DeathPenaltyComponent.hasPenalty(inactiveJoin),
                        "Inactive world applied Conspirator death penalty on join");
            }
        } finally {
            game.gameMode = previous;
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void conspiratorKeepsRolesPrivateAcrossRollbackAndRevival(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previous = game.gameMode;
        var service = RoleVisibilityService.get(world);
        var refugee = RefugeeComponent.KEY.get(world);
        try (var owner = new TestPlayer(world, "consp_owner");
             var observer = new TestPlayer(world, "consp_dead")) {
            game.gameMode = SREGameModes.MURDER;
            owner.setGameMode(GameType.ADVENTURE);
            observer.setGameMode(GameType.SPECTATOR);
            game.addRole(owner, ModRoles.CONSPIRATOR, false);
            game.addRole(observer, TMMRoles.KILLER, false);
            game.setGameStatus(GameStatus.ACTIVE);
            ConspiratorRestriction.refresh(world);
            var penalty = DeathPenaltyComponent.KEY.get(observer);
            helper.assertTrue(penalty.hasPenalty() && penalty.penaltyExpiry == 0, "Must not use the camera timer");
            refugee.players_stats.put(owner.getUUID(), PlayerStatsBeforeRefugee.SaveFromPlayer(owner, true));
            refugee.isAnyRevivals = true;
            owner.setGameMode(GameType.SPECTATOR);
            penalty.init();
            ConspiratorRestriction.refresh(world);
            helper.assertTrue(penalty.hasPenalty() && !service.canInspectBodies(observer)
                    && !service.snapshot(observer).roles().containsKey(owner.getUUID()), "Temporary death disclosed roles");
            var capture = new JoinRoleCapture(world.registryAccess());
            try (var join = new TestPlayer(world, "consp_late", channel -> channel.pipeline().addLast(capture))) {
                join.channel.runPendingTasks();
                helper.assertTrue(!capture.views.isEmpty() && capture.views.stream().noneMatch(v -> v.getRole(owner) != null),
                        "Join during rollback leaked roles");
            }
            refugee.isAnyRevivals = false;
            ConspiratorRestriction.refresh(world);
            helper.assertTrue(penalty.hasPenalty(), "Restore gap leaked roles");
            refugee.LoadPlayersStats();
            refugee.players_stats.clear();
            ConspiratorRestriction.refresh(world);
            helper.assertTrue(!owner.isSpectator() && penalty.hasPenalty(), "Restored owner lost restriction");
            owner.setGameMode(GameType.SPECTATOR);
            var defib = DefibrillatorComponent.KEY.get(owner);
            defib.isDead = true;
            ConspiratorRestriction.refresh(world);
            helper.assertTrue(penalty.hasPenalty(), "Pending defibrillator lost restriction");
            defib.init();
            var pending = new java.util.concurrent.atomic.AtomicReference<java.util.UUID>(owner.getUUID());
            PlayerEliminationEvents.CAN_REVIVE_IN_ROLE.register(player -> player.getUUID().equals(pending.get()));
            ConspiratorRestriction.refresh(world);
            helper.assertTrue(penalty.hasPenalty(), "Pending add-on revival lost restriction");
            pending.set(null);
            penalty.setPenalty(100, true);
            ConspiratorRestriction.refresh(world);
            helper.assertTrue(penalty.hasPenalty(), "Removing Conspirator cleared another timer");
            penalty.init();
            helper.assertTrue(service.canInspectBodies(observer), "Final death did not release observers");
            GameUtils.revivePlayer(owner, owner.getX(), owner.getY(), owner.getZ());
            helper.assertTrue(penalty.hasPenalty() && !service.canInspectBodies(observer), "Ordinary revive leaked roles");
        } finally {
            refugee.clear();
            game.gameMode = previous;
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }
}
