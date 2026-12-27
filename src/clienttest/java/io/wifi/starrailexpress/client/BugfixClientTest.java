// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.RoleMethodDispatcher;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.client.gui.NocturnalBlackoutLighting;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMBlocks;
import io.wifi.starrailexpress.index.TMMProperties;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.impl.networking.RegistrationPayload;
import net.fabricmc.fabric.impl.networking.server.ServerNetworkingImpl;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.screen.PostmanHandledScreen;
import org.agmas.noellesroles.client.screen.PostmanScreenHandler;
import org.agmas.noellesroles.content.item.RopeItem;
import org.agmas.noellesroles.game.roles.killer.warlock.WarlockDomainManager;
import org.agmas.noellesroles.game.roles.killer.warlock.WarlockPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.wraith_assassin.WraithAssassinPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.PostmanC2SPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.MountainRoles;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import pro.fazeclan.river.stupid_express.constants.SERoles;

import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Real-client end-to-end verification for the 7 bugfixes running against the live integrated server.
 */
final class BugfixClientTest {
    private static boolean partnerHookRegistered;

    private static synchronized void ensurePartnerHookRegistered() {
        if (partnerHookRegistered) return;
        partnerHookRegistered = true;
        ServerPlayConnectionEvents.INIT.register((handler, server) -> {
            if (!(handler.player instanceof ProbePartner)) return;
            var channels = List.of("world_sync", "entity_sync", "scoreboard_sync", "team_sync").stream()
                    .map(path -> ResourceLocation.fromNamespaceAndPath("cardinal-components", path)).toList();
            ServerNetworkingImpl.getAddon(handler).handle(new RegistrationPayload(RegistrationPayload.REGISTER, channels));
        });
    }

    private enum Phase {
        SETUP,
        WAIT_PARTNER,
        DELIVERY_OPEN,
        DELIVERY_HOLD_SCREEN,
        DELIVERY_WAIT_CLOSE,
        WARLOCK_DOMAIN,
        PULL_SKILLS,
        WRAITH_SETUP,
        WRAITH_SAN_35,
        WRAITH_SAN_25,
        KILLER_TASKS_WAIT,
        BLACKOUT_MAGICIAN_SETUP,
        BLACKOUT_MAGICIAN_ACTIVE,
        BLACKOUT_MAGICIAN_REAPPLY_CHECK,
        BLACKOUT_MAGICIAN_END_CHECK,
        BLACKOUT_NEUTRAL_SETUP,
        BLACKOUT_NEUTRAL_ACTIVE,
        BLACKOUT_NEUTRAL_REAPPLY_CHECK,
        BLACKOUT_AMON_CHECK,
        CLEANUP,
        WAIT_CLEANUP,
        FINISHED
    }

    private static final class ProbePartner extends ServerPlayer implements AutoCloseable {
        final EmbeddedChannel channel;

        private ProbePartner(ServerLevel world, GameProfile profile) {
            super(world.getServer(), world, profile, CommonListenerCookie.createInitial(profile, false).clientInformation());
            ensurePartnerHookRegistered();
            var connection = new Connection(PacketFlow.SERVERBOUND);
            this.channel = new EmbeddedChannel(connection);
            world.getServer().getPlayerList().placeNewPlayer(connection, this,
                    CommonListenerCookie.createInitial(profile, false));
        }

        static ProbePartner create(ServerLevel world, String name) {
            return new ProbePartner(world, new GameProfile(UUID.randomUUID(), name));
        }

        @Override public void close() {
            var players = serverLevel().getServer().getPlayerList();
            if (players.getPlayer(getUUID()) == this) players.remove(this);
            channel.finishAndReleaseAll();
        }
    }

    private static final List<SRERole> DELIVERY_ROLES = List.of(MountainRoles.HATATE, MountainRoles.AYA);
    private static final List<SRERole> INSTINCT_NEUTRALS = List.of(SERoles.ARSONIST, ModRoles.PELICAN);

    private Phase phase = Phase.SETUP;
    private CompletableFuture<Void> pending;
    private ProbePartner partner;
    private ProbePartner keeperKiller;
    private ProbePartner keeperCivilian;
    private UUID partnerUuid;
    private String partnerName;
    private int deliveryRoleIndex = 0;
    private int deliveryHoldTicks = 0;
    private int waitTicks = 0;
    private int neutralRoleIndex = 0;
    private BlockPos lampPos;
    private BlockState savedLampState;
    private boolean lampRegistered;
    private net.minecraft.world.phys.AABB savedPlayArea;
    private Vec3 anchorPos;

    boolean tick(Minecraft client) {
        if (phase == Phase.FINISHED) return true;
        if (pending != null) {
            if (!pending.isDone()) return false;
            pending.join();
            pending = null;
        }
        var server = client.getSingleplayerServer();
        check(server != null && client.level != null && client.player != null, "Integrated server or local player missing");

        switch (phase) {
            case SETUP -> {
                UUID localUuid = client.player.getUUID();
                pending = server.submit(() -> {
                    ServerLevel level = server.overworld();
                    ServerPlayer local = server.getPlayerList().getPlayer(localUuid);
                    check(local != null, "Local ServerPlayer missing");
                    this.anchorPos = local.position();
                    var areas = AreasWorldComponent.KEY.get(level);
                    this.savedPlayArea = areas.getPlayArea();
                    areas.setPlayArea(local.getBoundingBox().inflate(64.0));
                    this.partner = ProbePartner.create(level, "probe_partner");
                    this.keeperKiller = ProbePartner.create(level, "keeper_killer");
                    this.keeperCivilian = ProbePartner.create(level, "keeper_civ");
                    this.partnerUuid = partner.getUUID();
                    this.partnerName = partner.getName().getString();
                    local.setGameMode(GameType.ADVENTURE);
                    partner.setGameMode(GameType.ADVENTURE);
                    keeperKiller.setGameMode(GameType.ADVENTURE);
                    keeperCivilian.setGameMode(GameType.ADVENTURE);
                    partner.teleportTo(level, anchorPos.x, anchorPos.y, anchorPos.z + 2.0, 0f, 0f);
                    keeperKiller.teleportTo(level, anchorPos.x + 30.0, anchorPos.y, anchorPos.z + 30.0, 0f, 0f);
                    keeperCivilian.teleportTo(level, anchorPos.x - 30.0, anchorPos.y, anchorPos.z + 30.0, 0f, 0f);
                    var game = SREGameWorldComponent.KEY.get(level);
                    game.addRole(local, TMMRoles.CIVILIAN, false);
                    game.addRole(partner, TMMRoles.CIVILIAN, false);
                    game.addRole(keeperKiller, TMMRoles.KILLER, false);
                    game.addRole(keeperCivilian, TMMRoles.CIVILIAN, false);
                    io.wifi.starrailexpress.cca.SREGameTimeComponent.KEY.get(level).setTime(12000);
                    game.setGameStatus(GameStatus.ACTIVE);
                    game.isSkillAvailable = true;
                    game.sync();
                });
                phase = Phase.WAIT_PARTNER;
            }
            case WAIT_PARTNER -> {
                Player remote = client.level.getPlayerByUUID(partnerUuid);
                if (remote == null || SREClient.gameComponent == null || !SREClient.gameComponent.isRunning()) {
                    return false;
                }
                phase = Phase.DELIVERY_OPEN;
            }
            case DELIVERY_OPEN -> {
                SRERole role = DELIVERY_ROLES.get(deliveryRoleIndex);
                UUID localUuid = client.player.getUUID();
                client.player.setYRot(0f);
                client.player.setYHeadRot(0f);
                client.player.setXRot(0f);
                pending = server.submit(() -> {
                    ServerLevel level = server.overworld();
                    ServerPlayer local = server.getPlayerList().getPlayer(localUuid);
                    var game = SREGameWorldComponent.KEY.get(level);
                    game.addRole(local, role, true);
                    game.addRole(partner, TMMRoles.CIVILIAN, true);
                    local.getInventory().clearContent();
                    partner.getInventory().clearContent();
                    local.getCooldowns().removeCooldown(ModItems.DELIVERY_BOX);
                    local.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.DELIVERY_BOX, 2));
                    local.teleportTo(level, anchorPos.x, anchorPos.y, anchorPos.z, 0f, 0f);
                    local.setYHeadRot(0f);
                    partner.teleportTo(level, anchorPos.x, anchorPos.y, anchorPos.z + 2.0, 180f, 0f);
                    partner.setYHeadRot(180f);
                });
                deliveryHoldTicks = 0;
                waitTicks = 0;
                phase = Phase.DELIVERY_HOLD_SCREEN;
            }
            case DELIVERY_HOLD_SCREEN -> {
                if (waitTicks == 0) {
                    client.player.setYRot(0f);
                    client.player.setYHeadRot(0f);
                    client.player.setXRot(0f);
                    ClientPlayNetworking.send(new PostmanC2SPacket(PostmanC2SPacket.Action.OPEN_DELIVERY, partnerUuid));
                    waitTicks = 1;
                    return false;
                }
                if (!(client.screen instanceof PostmanHandledScreen handled)) {
                    waitTicks++;
                    check(waitTicks < 60, "PostmanHandledScreen did not open for " + DELIVERY_ROLES.get(deliveryRoleIndex).identifier());
                    return false;
                }
                PostmanScreenHandler menu = handled.getMenu();
                check(partnerName.equals(menu.getInitialPartnerName()) && !menu.isInitialReceiver(),
                        "PostmanScreenHandler initial open data mismatch: name=" + menu.getInitialPartnerName()
                                + ", receiver=" + menu.isInitialReceiver());
                deliveryHoldTicks++;
                // Exceed the legacy 20-tick client self-close window to confirm the UI never auto-closes.
                if (deliveryHoldTicks < 30) {
                    return false;
                }
                UUID localUuid = client.player.getUUID();
                pending = server.submit(() -> {
                    ServerPlayer local = server.getPlayerList().getPlayer(localUuid);
                    check(local.containerMenu instanceof PostmanScreenHandler
                                    && partner.containerMenu instanceof PostmanScreenHandler,
                            "Server delivery menus closed prematurely");
                    partner.containerMenu.getSlot(0).set(new ItemStack(Items.APPLE, 1));
                    ServerNetworkingImpl.getAddon(partner.connection)
                            .handle(new PostmanC2SPacket(PostmanC2SPacket.Action.CONFIRM, localUuid));
                });
                waitTicks = 0;
                phase = Phase.DELIVERY_WAIT_CLOSE;
            }
            case DELIVERY_WAIT_CLOSE -> {
                if (waitTicks == 0) {
                    ClientPlayNetworking.send(new PostmanC2SPacket(PostmanC2SPacket.Action.CONFIRM, partnerUuid));
                    waitTicks = 1;
                    return false;
                }
                if (client.screen != null) {
                    waitTicks++;
                    check(waitTicks < 40, "PostmanHandledScreen did not close after mutual confirmation");
                    return false;
                }
                check(client.player.getInventory().countItem(Items.APPLE) == 1
                                && client.player.getInventory().countItem(ModItems.DELIVERY_BOX) == 1,
                        "Mutual delivery trade failed on client for " + DELIVERY_ROLES.get(deliveryRoleIndex).identifier());
                SRE.LOGGER.info("BugfixClientTest PASS [Item 1]: Delivery screen stayed open 30+ ticks and completed trade for {}",
                        DELIVERY_ROLES.get(deliveryRoleIndex).identifier());
                deliveryRoleIndex++;
                if (deliveryRoleIndex < DELIVERY_ROLES.size()) {
                    phase = Phase.DELIVERY_OPEN;
                } else {
                    phase = Phase.WARLOCK_DOMAIN;
                }
            }
            case WARLOCK_DOMAIN -> {
                UUID localUuid = client.player.getUUID();
                pending = server.submit(() -> {
                    ServerLevel level = server.overworld();
                    ServerPlayer local = server.getPlayerList().getPlayer(localUuid);
                    var game = SREGameWorldComponent.KEY.get(level);
                    var areas = AreasWorldComponent.KEY.get(level);
                    var prevArea = areas.getPlayArea();
                    try {
                        game.addRole(local, ModRoles.WARLOCK, true);
                        game.addRole(partner, TMMRoles.CIVILIAN, true);
                        local.teleportTo(level, anchorPos.x, anchorPos.y, anchorPos.z, 0f, 0f);
                        partner.teleportTo(level, anchorPos.x, anchorPos.y, anchorPos.z + 2.0, 0f, 0f);
                        areas.setPlayArea(local.getBoundingBox().inflate(3.0));
                        check(WarlockDomainManager.open(local, WarlockPlayerComponent.KEY.getOrCreate(local), partner),
                                "Warlock domain failed to open");
                        for (int i = 0; i < 5; i++) {
                            SREGameWorldComponent.playerEnvironmentDetection(local, areas, game);
                            SREGameWorldComponent.playerEnvironmentDetection(partner, areas, game);
                            check(GameUtils.isPlayerAliveAndSurvival(local) && GameUtils.isPlayerAliveAndSurvival(partner)
                                            && WarlockDomainManager.isInDomain(localUuid)
                                            && WarlockDomainManager.isInDomain(partnerUuid),
                                    "Warlock domain participant killed by environment detection");
                        }
                    } finally {
                        WarlockDomainManager.forceEnd(localUuid, server);
                        areas.setPlayArea(prevArea);
                    }
                    check(GameUtils.isPlayerAliveAndSurvival(local) && GameUtils.isPlayerAliveAndSurvival(partner)
                                    && !WarlockDomainManager.isInDomain(localUuid)
                                    && !WarlockDomainManager.isInDomain(partnerUuid)
                                    && local.position().distanceTo(anchorPos) < 0.25,
                            "Warlock domain did not cleanly return both participants");
                    SRE.LOGGER.info("BugfixClientTest PASS [Item 2]: Warlock domain open/detect/end survived without OOB kill");
                });
                phase = Phase.PULL_SKILLS;
            }
            case PULL_SKILLS -> {
                String ropeTip = Component.translatable("item.noellesroles.rope.tooltip.use").getString();
                String ropeDesc = Component.translatable("item.noellesroles.rope.desc").getString();
                check(ropeTip.contains("20") && ropeDesc.contains("20"),
                        "Rope language descriptions must state 20 blocks: tip=" + ropeTip + ", desc=" + ropeDesc);
                UUID localUuid = client.player.getUUID();
                pending = server.submit(() -> {
                    ServerLevel level = server.overworld();
                    ServerPlayer local = server.getPlayerList().getPlayer(localUuid);
                    var game = SREGameWorldComponent.KEY.get(level);
                    game.addRole(local, THMiscRoles.KOMACHI, true);
                    game.addRole(partner, TMMRoles.CIVILIAN, true);
                    Vec3 center = BlockPos.containing(anchorPos).getBottomCenter();
                    local.teleportTo(level, center.x, center.y, center.z, 0f, 0f);
                    local.setXRot(0f);
                    local.setYRot(0f);
                    local.setYHeadRot(0f);
                    BlockPos wallPos = local.blockPosition().offset(0, 1, 3);
                    BlockPos wallTop = wallPos.above();
                    BlockPos landingWall = local.blockPosition().offset(0, 1, 1);
                    BlockState origWall = level.getBlockState(wallPos);
                    BlockState origWallTop = level.getBlockState(wallTop);
                    BlockState origLanding = level.getBlockState(landingWall);
                    try {
                        level.setBlockAndUpdate(wallPos, Blocks.STONE.defaultBlockState());
                        level.setBlockAndUpdate(wallTop, Blocks.STONE.defaultBlockState());
                        partner.teleportTo(level, center.x, center.y, center.z + 20.2, 0f, 0f);
                        check(RopeItem.findTargetedPlayerInView(level, local, 25) == null,
                                "Rope exceeded 20 blocks");
                        partner.teleportTo(level, center.x, center.y, center.z + 19.5, 0f, 0f);
                        check(!local.hasLineOfSight(partner), "Test stone wall did not block LOS");
                        local.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.ROPE));
                        local.getCooldowns().removeCooldown(ModItems.ROPE);
                        var ropeRes = ModItems.ROPE.use(level, local, InteractionHand.MAIN_HAND);
                        check(ropeRes.getResult().consumesAction() && partner.position().distanceTo(center) <= 2.2,
                                "Rope failed 20-block through-wall pull");

                        // Test Komachi 20-block through-wall pull even while hugging a wall in front.
                        local.teleportTo(level, center.x, center.y, center.z, 0f, 0f);
                        local.setXRot(0f);
                        local.setYRot(0f);
                        local.setYHeadRot(0f);
                        partner.teleportTo(level, center.x, center.y, center.z + 19.5, 0f, 0f);
                        level.setBlockAndUpdate(landingWall, Blocks.STONE.defaultBlockState());
                        SREAbilityPlayerComponent.KEY.get(local).init(false);
                        boolean pulled = RoleSkill.beginUse(local, null, 0, RoleSkill.Phase.PRESS, true);
                        double dist = partner.position().distanceTo(center);
                        check(pulled && dist <= 0.25,
                                "Komachi wall-adjacent 20-block through-wall pull failed: pulled=" + pulled + ", dist=" + dist);
                        SRE.LOGGER.info("BugfixClientTest PASS [Item 3]: Rope & Komachi 20-block through-wall pull + lang verified");
                    } finally {
                        level.setBlockAndUpdate(wallPos, origWall);
                        level.setBlockAndUpdate(wallTop, origWallTop);
                        level.setBlockAndUpdate(landingWall, origLanding);
                    }
                });
                phase = Phase.WRAITH_SETUP;
            }
            case WRAITH_SETUP -> {
                UUID localUuid = client.player.getUUID();
                pending = server.submit(() -> {
                    ServerLevel level = server.overworld();
                    ServerPlayer local = server.getPlayerList().getPlayer(localUuid);
                    var game = SREGameWorldComponent.KEY.get(level);
                    game.addRole(local, TMMRoles.CIVILIAN, true);
                    game.addRole(partner, ModRoles.WRAITH_ASSASSIN, true);
                    local.teleportTo(level, anchorPos.x, anchorPos.y, anchorPos.z, 0f, 0f);
                    partner.teleportTo(level, anchorPos.x, anchorPos.y, anchorPos.z + 5.0, 0f, 0f);
                    partner.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 120, 0, true, false, false));
                    partner.addEffect(new MobEffectInstance(ModEffects.WRAITH_DIMENSION, 120, 0, true, false, false));
                    SREPlayerMoodComponent.KEY.get(local).setMood(0.35f);
                    SREPlayerMoodComponent.KEY.get(local).sync();
                });
                waitTicks = 0;
                phase = Phase.WRAITH_SAN_35;
            }
            case WRAITH_SAN_35 -> {
                Player remote = client.level.getPlayerByUUID(partnerUuid);
                waitTicks++;
                if (remote == null || !remote.hasEffect(ModEffects.WRAITH_DIMENSION)
                        || WraithAssassinPlayerComponent.getSan(client.player) != 35) {
                    check(waitTicks < 80, "Client did not receive WRAITH_DIMENSION effect or SAN=35 sync");
                    return false;
                }
                SREClient.cachedHighLightMap.clear();
                OptionalInt highlight35 = SREClient.getCachedInstinctHighlight(remote);
                check(!remote.isInvisibleTo(client.player), "Wraith must be visible at SAN 35 (<40)");
                check(highlight35.isEmpty(), "Wraith must not have purple outline at SAN 35 (>=30), got " + highlight35);

                UUID localUuid = client.player.getUUID();
                pending = server.submit(() -> {
                    ServerPlayer local = server.getPlayerList().getPlayer(localUuid);
                    SREPlayerMoodComponent.KEY.get(local).setMood(0.25f);
                    SREPlayerMoodComponent.KEY.get(local).sync();
                });
                waitTicks = 0;
                phase = Phase.WRAITH_SAN_25;
            }
            case WRAITH_SAN_25 -> {
                Player remote = client.level.getPlayerByUUID(partnerUuid);
                waitTicks++;
                if (remote == null || WraithAssassinPlayerComponent.getSan(client.player) != 25 || waitTicks < 7) {
                    check(waitTicks < 80, "Client did not receive SAN=25 sync");
                    return false;
                }
                OptionalInt highlight25 = SREClient.getCachedInstinctHighlight(remote);
                check(!remote.isInvisibleTo(client.player), "Wraith must remain visible at SAN 25");
                check(highlight25.isPresent() && highlight25.getAsInt() == 0xAA66FF,
                        "Wraith must outline purple (0xAA66FF) at SAN 25, got " + highlight25);
                check(client.shouldEntityAppearGlowing(remote),
                        "Minecraft.shouldEntityAppearGlowing must return true for Wraith at SAN 25");
                SRE.LOGGER.info("BugfixClientTest PASS [Item 4]: Real client renders Wraith purple outline 0xAA66FF at SAN 25");

                // Prepare Item 5 on integrated server.
                UUID localUuid = client.player.getUUID();
                pending = server.submit(() -> {
                    ServerLevel level = server.overworld();
                    ServerPlayer local = server.getPlayerList().getPlayer(localUuid);
                    var game = SREGameWorldComponent.KEY.get(level);
                    var areas = AreasWorldComponent.KEY.get(level);
                    var config = SREConfig.instance();
                    int prevIncome = config.killerTaskIncome;
                    boolean prevMg = areas.areasSettings.minigameQuestEnabled;
                    try (var deadKiller = ProbePartner.create(level, "dead_killer")) {
                        config.killerTaskIncome = 5;
                        areas.areasSettings.minigameQuestEnabled = true;
                        deadKiller.setGameMode(GameType.SPECTATOR);
                        game.addRole(local, TMMRoles.KILLER, true);
                        game.addRole(partner, TMMRoles.KILLER, true);
                        game.addRole(deadKiller, TMMRoles.KILLER, true);
                        SREPlayerShopComponent.KEY.get(local).initializeBalance(0);
                        SREPlayerShopComponent.KEY.get(partner).initializeBalance(0);
                        SREPlayerShopComponent.KEY.get(deadKiller).initializeBalance(0);
                        RoleMethodDispatcher.callOnFinishQuest(local, "sleep", 0, false);
                        check(SREPlayerShopComponent.KEY.get(local).balance == 5
                                        && SREPlayerShopComponent.KEY.get(partner).balance == 5
                                        && SREPlayerShopComponent.KEY.get(deadKiller).balance == 0,
                                "Normal killer quest must pay +5 to alive killers only");
                        var mg = SREPlayerMinigameTaskComponent.KEY.get(local);
                        mg.init();
                        mg.pendingMinigameTasks = 1;
                        mg.targetMinigameId = "client_mg";
                        BlockPos pos = local.blockPosition();
                        mg.beginQuestSession(local, pos, "client_mg", false);
                        try {
                            var f = SREPlayerMinigameTaskComponent.class.getDeclaredField("activeSessionOpenedAt");
                            f.setAccessible(true);
                            f.setLong(mg, level.getGameTime() - SREPlayerMinigameTaskComponent.MIN_COMPLETION_TICKS - 1L);
                        } catch (ReflectiveOperationException e) {
                            throw new AssertionError(e);
                        }
                        check(mg.onMinigameBlockCompleted(local, pos, 1, "client_mg"),
                                "Killer minigame failed to settle");
                        check(SREPlayerShopComponent.KEY.get(local).balance == 10
                                        && SREPlayerShopComponent.KEY.get(partner).balance == 10
                                        && SREPlayerShopComponent.KEY.get(deadKiller).balance == 0,
                                "Killer minigame must pay +5 to alive killers only");
                        SREPlayerShopComponent.KEY.get(local).sync();
                    } finally {
                        config.killerTaskIncome = prevIncome;
                        areas.areasSettings.minigameQuestEnabled = prevMg;
                    }
                });
                waitTicks = 0;
                phase = Phase.KILLER_TASKS_WAIT;
            }
            case KILLER_TASKS_WAIT -> {
                waitTicks++;
                int clientBalance = SREPlayerShopComponent.KEY.get(client.player).balance;
                if (clientBalance != 10) {
                    check(waitTicks < 60, "Client shop balance did not sync killer task payout (expected 10, got " + clientBalance + ")");
                    return false;
                }
                SRE.LOGGER.info("BugfixClientTest PASS [Item 5]: Killer normal + minigame tasks paid +5 to alive killers only (client synced balance=10)");
                phase = Phase.BLACKOUT_MAGICIAN_SETUP;
            }
            case BLACKOUT_MAGICIAN_SETUP -> {
                UUID localUuid = client.player.getUUID();
                pending = server.submit(() -> {
                    ServerLevel level = server.overworld();
                    ServerPlayer local = server.getPlayerList().getPlayer(localUuid);
                    var game = SREGameWorldComponent.KEY.get(level);
                    var blackout = SREWorldBlackoutComponent.KEY.get(level);
                    this.lampPos = local.blockPosition().offset(2, 1, 2);
                    this.savedLampState = level.getBlockState(lampPos);
                    level.setBlockAndUpdate(lampPos, TMMBlocks.TRIMMED_LANTERN.defaultBlockState()
                            .setValue(BlockStateProperties.LIT, true)
                            .setValue(TMMProperties.ACTIVE, true));
                    this.lampRegistered = GameUtils.resetPoints.add(lampPos);
                    game.addRole(local, ModRoles.MAGICIAN, true);
                    local.removeAllEffects();
                    local.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200));
                    local.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 200));
                    blackout.reset();
                    blackout.triggerBlackout(true, 160);
                });
                waitTicks = 0;
                phase = Phase.BLACKOUT_MAGICIAN_ACTIVE;
            }
            case BLACKOUT_MAGICIAN_ACTIVE -> {
                waitTicks++;
                var clientBlackout = SREWorldBlackoutComponent.KEY.get(client.level);
                if (!clientBlackout.isBlackoutActive() || !client.player.hasEffect(MobEffects.NIGHT_VISION)) {
                    check(waitTicks < 80, "Client Magician did not receive blackout active or night vision");
                    return false;
                }
                check(!client.player.hasEffect(MobEffects.DARKNESS) && !client.player.hasEffect(MobEffects.BLINDNESS),
                        "Client Magician still has darkness/blindness during blackout");
                NocturnalBlackoutLighting.onClientTick(client);
                check(NocturnalBlackoutLighting.isHunterNightVision(),
                        "NocturnalBlackoutLighting must treat Magician as blackout-exempt hunter optics");

                // Reapply darkness/blindness mid-blackout and verify continuous cleansing.
                UUID localUuid = client.player.getUUID();
                pending = server.submit(() -> {
                    ServerPlayer local = server.getPlayerList().getPlayer(localUuid);
                    local.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100));
                    local.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100));
                });
                waitTicks = 0;
                phase = Phase.BLACKOUT_MAGICIAN_REAPPLY_CHECK;
            }
            case BLACKOUT_MAGICIAN_REAPPLY_CHECK -> {
                waitTicks++;
                if (waitTicks < 6) return false;
                check(!client.player.hasEffect(MobEffects.DARKNESS) && !client.player.hasEffect(MobEffects.BLINDNESS)
                                && client.player.hasEffect(MobEffects.NIGHT_VISION),
                        "Magician did not continuously cleanse re-applied darkness/blindness during blackout");
                pending = server.submit(() -> SREWorldBlackoutComponent.KEY.get(server.overworld()).reset());
                waitTicks = 0;
                phase = Phase.BLACKOUT_MAGICIAN_END_CHECK;
            }
            case BLACKOUT_MAGICIAN_END_CHECK -> {
                waitTicks++;
                var clientBlackout = SREWorldBlackoutComponent.KEY.get(client.level);
                if (clientBlackout.isBlackoutActive() || client.player.hasEffect(MobEffects.NIGHT_VISION)) {
                    check(waitTicks < 80, "Magician night vision did not clear after blackout ended");
                    return false;
                }
                SRE.LOGGER.info("BugfixClientTest PASS [Item 6]: Real client Magician continuously cleansed darkness/blindness, gained & cleared night vision");
                neutralRoleIndex = 0;
                phase = Phase.BLACKOUT_NEUTRAL_SETUP;
            }
            case BLACKOUT_NEUTRAL_SETUP -> {
                SRERole neutralRole = INSTINCT_NEUTRALS.get(neutralRoleIndex);
                UUID localUuid = client.player.getUUID();
                pending = server.submit(() -> {
                    ServerLevel level = server.overworld();
                    ServerPlayer local = server.getPlayerList().getPlayer(localUuid);
                    var game = SREGameWorldComponent.KEY.get(level);
                    var blackout = SREWorldBlackoutComponent.KEY.get(level);
                    game.addRole(local, neutralRole, true);
                    local.removeAllEffects();
                    local.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200));
                    local.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 200));
                    blackout.reset();
                    blackout.triggerBlackout(true, 160);
                });
                waitTicks = 0;
                phase = Phase.BLACKOUT_NEUTRAL_ACTIVE;
            }
            case BLACKOUT_NEUTRAL_ACTIVE -> {
                waitTicks++;
                var clientBlackout = SREWorldBlackoutComponent.KEY.get(client.level);
                SRERole expectedRole = INSTINCT_NEUTRALS.get(neutralRoleIndex);
                SRERole clientRole = SREClient.gameComponent != null
                        ? SREClient.gameComponent.getDisplayRole(client.player) : null;
                if (!clientBlackout.isBlackoutActive() || clientRole == null
                        || !expectedRole.identifier().equals(clientRole.identifier())) {
                    check(waitTicks < 80, "Client did not sync blackout/role for " + expectedRole.identifier());
                    return false;
                }
                check(!client.player.hasEffect(MobEffects.DARKNESS) && !client.player.hasEffect(MobEffects.BLINDNESS),
                        "Independent neutral with killer instinct still has darkness/blindness: " + expectedRole.identifier());
                NocturnalBlackoutLighting.onClientTick(client);
                check(NocturnalBlackoutLighting.isHunterNightVision(),
                        "NocturnalBlackoutLighting must treat " + expectedRole.identifier() + " as blackout-exempt");

                UUID localUuid = client.player.getUUID();
                pending = server.submit(() -> {
                    ServerPlayer local = server.getPlayerList().getPlayer(localUuid);
                    local.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100));
                    local.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100));
                });
                waitTicks = 0;
                phase = Phase.BLACKOUT_NEUTRAL_REAPPLY_CHECK;
            }
            case BLACKOUT_NEUTRAL_REAPPLY_CHECK -> {
                waitTicks++;
                if (waitTicks < 6) return false;
                SRERole expectedRole = INSTINCT_NEUTRALS.get(neutralRoleIndex);
                check(!client.player.hasEffect(MobEffects.DARKNESS) && !client.player.hasEffect(MobEffects.BLINDNESS),
                        "Independent neutral with killer instinct did not stay immune mid-blackout: " + expectedRole.identifier());
                SRE.LOGGER.info("BugfixClientTest PASS [Item 7]: {} stayed immune/cleansed of darkness & blindness across blackout",
                        expectedRole.identifier());
                neutralRoleIndex++;
                if (neutralRoleIndex < INSTINCT_NEUTRALS.size()) {
                    phase = Phase.BLACKOUT_NEUTRAL_SETUP;
                } else {
                    UUID localUuid = client.player.getUUID();
                    pending = server.submit(() -> {
                        ServerLevel level = server.overworld();
                        ServerPlayer local = server.getPlayerList().getPlayer(localUuid);
                        var game = SREGameWorldComponent.KEY.get(level);
                        var blackout = SREWorldBlackoutComponent.KEY.get(level);
                        game.addRole(local, ModRoles.AMON, true);
                        local.removeAllEffects();
                        blackout.reset();
                        blackout.triggerBlackout(true, 160);
                    });
                    waitTicks = 0;
                    phase = Phase.BLACKOUT_AMON_CHECK;
                }
            }
            case BLACKOUT_AMON_CHECK -> {
                waitTicks++;
                var clientBlackout = SREWorldBlackoutComponent.KEY.get(client.level);
                SRERole clientRole = SREClient.gameComponent != null
                        ? SREClient.gameComponent.getDisplayRole(client.player) : null;
                if (!clientBlackout.isBlackoutActive() || clientRole == null
                        || !ModRoles.AMON_ID.equals(clientRole.identifier())
                        || !client.player.hasEffect(MobEffects.DARKNESS)
                        || !client.player.hasEffect(MobEffects.BLINDNESS)) {
                    check(waitTicks < 80, "Control neutral Amon did not receive expected blackout darkness/blindness");
                    return false;
                }
                NocturnalBlackoutLighting.onClientTick(client);
                check(!NocturnalBlackoutLighting.isHunterNightVision(),
                        "Control neutral without killer instinct (Amon) must NOT receive hunter blackout optics");
                SRE.LOGGER.info("BugfixClientTest PASS [Item 7 control]: Amon (no killer instinct) received blackout darkness/blindness");
                phase = Phase.CLEANUP;
            }
            case CLEANUP -> {
                UUID localUuid = client.player.getUUID();
                pending = server.submit(() -> {
                    ServerLevel level = server.overworld();
                    ServerPlayer local = server.getPlayerList().getPlayer(localUuid);
                    var blackout = SREWorldBlackoutComponent.KEY.get(level);
                    blackout.reset();
                    if (lampRegistered && lampPos != null) {
                        GameUtils.resetPoints.remove(lampPos);
                        lampRegistered = false;
                    }
                    if (lampPos != null && savedLampState != null) {
                        level.setBlockAndUpdate(lampPos, savedLampState);
                    }
                    AreasWorldComponent.KEY.get(level).setPlayArea(savedPlayArea);
                    if (partner != null) {
                        partner.close();
                        partner = null;
                    }
                    if (keeperKiller != null) {
                        keeperKiller.close();
                        keeperKiller = null;
                    }
                    if (keeperCivilian != null) {
                        keeperCivilian.close();
                        keeperCivilian = null;
                    }
                    var game = SREGameWorldComponent.KEY.get(level);
                    game.clearRoleMap(true);
                    game.setGameStatus(GameStatus.INACTIVE);
                    game.setStartingPlayerCount(0);
                    game.sync();
                    io.wifi.starrailexpress.cca.SREGameTimeComponent.KEY.get(level).reset();
                    if (local != null) {
                        local.removeAllEffects();
                        local.getInventory().clearContent();
                        SREPlayerShopComponent.KEY.get(local).initializeBalance(0);
                        SREPlayerMoodComponent.KEY.get(local).setMood(1.0f);
                        SREPlayerMoodComponent.KEY.get(local).sync();
                        local.setGameMode(GameType.CREATIVE);
                        if (anchorPos != null) {
                            local.teleportTo(level, anchorPos.x, anchorPos.y, anchorPos.z, 0f, 0f);
                        }
                    }
                });
                waitTicks = 0;
                phase = Phase.WAIT_CLEANUP;
            }
            case WAIT_CLEANUP -> {
                waitTicks++;
                if (SREClient.gameComponent != null
                        && (SREClient.gameComponent.isRunning() || !SREClient.gameComponent.getRoles().isEmpty())) {
                    check(waitTicks < 60, "Client did not observe cleanup reset");
                    return false;
                }
                if (SREWorldBlackoutComponent.KEY.get(client.level).isBlackoutActive()) {
                    check(waitTicks < 60, "Client blackout did not clear after cleanup");
                    return false;
                }
                SREClient.cachedHighLightMap.clear();
                NocturnalBlackoutLighting.reset();
                SRE.LOGGER.info("BugfixClientTest ALL 7 REAL-CLIENT CHECKS PASSED");
                phase = Phase.FINISHED;
                return true;
            }
            case FINISHED -> {
                return true;
            }
        }
        return false;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
