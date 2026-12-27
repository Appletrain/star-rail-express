package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.CoinOperationApi;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREWeakArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnPlayerKilledPlayer;
import io.wifi.starrailexpress.event.OnPlayerKilledPlayerIdentifier;
import io.wifi.starrailexpress.event.OnRevolverUsed;
import io.wifi.starrailexpress.event.OnRoleSkillUse;
import io.wifi.starrailexpress.game.LifecycleGameTest.TestPlayer;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.TMMBlocks;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMProperties;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.network.original.GunShootPayload;
import io.wifi.starrailexpress.stats.PlayerStatsManager;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.impl.networking.server.ServerNetworkingImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.client.screen.PostmanScreenHandler;
import org.agmas.noellesroles.component.InfectedPlayerComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.content.item.HandCuffsItem;
import org.agmas.noellesroles.content.item.RopeItem;
import org.agmas.noellesroles.game.roles.innocence.alchemist.AlchemistPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.fortuneteller.FortunetellerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.builder.BuilderWallPositions;
import org.agmas.noellesroles.game.roles.innocence.fool.FoolExecutionerGunShootC2SPacket;
import org.agmas.noellesroles.game.roles.innocence.fool.TarotAssemblyManager;
import org.agmas.noellesroles.game.roles.innocence.voodoo.VoodooDeathHandler;
import org.agmas.noellesroles.game.roles.innocence.voodoo.VoodooPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.bandit.BanditPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.executioner.ExecutionerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.executioner.ShootingFrenzyPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.bomber.BomberPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.MaChenXuPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.warlock.WarlockDomainManager;
import org.agmas.noellesroles.game.roles.killer.warlock.WarlockPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.wraith_assassin.WraithAssassinPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.candlebearer.CandleBearerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.thief.ThiefPlayerComponent;
import org.agmas.noellesroles.game.roles.special.super_loose_end.SuperLooseEndPlayerComponent;
import org.agmas.noellesroles.gunfx.GunTracerS2CPacket;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.InsaneKillerAbilityC2SPacket;
import org.agmas.noellesroles.packet.PostmanC2SPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.role.touhou.MountainRoles;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import org.agmas.noellesroles.utils.PlayerAim;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;

import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class BuiltinSkillGameTest implements FabricGameTest {
    private static final class Events {
        int before;
        int after;
        int bridged;
        boolean replaceRole;

        Events(UUID playerId) {
            OnRoleSkillUse.BEFORE.register((actor, role) -> {
                if (playerId.equals(actor.getUUID())) {
                    before++;
                    if (replaceRole) {
                        SREGameWorldComponent.KEY.get(actor.level()).addRole(actor, TMMRoles.CIVILIAN, false);
                        replaceRole = false;
                    }
                }
                return true;
            });
            OnRoleSkillUse.AFTER.register((actor, role) -> {
                if (playerId.equals(actor.getUUID())) after++;
                return true;
            });
            org.agmas.noellesroles.events.OnRoleSkillUse.AFTER.register((actor, role) -> {
                if (playerId.equals(actor.getUUID())) bridged++;
                return true;
            });
        }
    }

    private static final class Skills {
        final TestPlayer player;
        final SREAbilityPlayerComponent ability;
        final SREPlayerShopComponent shop;
        final SREGameWorldComponent game;
        final GameTestHelper helper;
        final Events events;

        Skills(TestPlayer player, GameTestHelper helper) {
            this.player = player;
            this.helper = helper;
            ability = SREAbilityPlayerComponent.KEY.get(player);
            shop = SREPlayerShopComponent.KEY.get(player);
            game = SREGameWorldComponent.KEY.get(player.level());
            events = new Events(player.getUUID());
        }

        void as(SRERole role) {
            game.addRole(player, role, false);
            ability.init(false);
        }

        void press(String skill, boolean expected) { check(skill, null, 0, false, expected); }
        void shift(String skill, boolean expected) { check(skill, null, 0, true, expected); }

        void check(String skill, UUID target, int slot, boolean shifted, boolean expected) {
            var state = ability.getSkillState(SRE.id(skill));
            int casts = state.castCount;
            int cooldown = state.cooldown;
            int attempts = events.before;
            int notifications = events.after;
            int delta = expected ? 1 : 0;
            boolean result = RoleSkill.beginUse(player, target, slot, RoleSkill.Phase.PRESS, shifted);
            helper.assertTrue(events.before == attempts + 1, skill + " did not reach BEFORE exactly once");
            helper.assertTrue(result == expected, skill + " returned " + result);
            helper.assertTrue(state.castCount == casts + delta && (expected || state.cooldown == cooldown),
                    skill + " changed the cast count or cooldown incorrectly");
            helper.assertTrue(events.after == notifications + delta && events.bridged == notifications + delta,
                    skill + " emitted unexpected AFTER notifications");
        }
    }

    private static void withPlayer(GameTestHelper helper, String name, Consumer<Skills> test) {
        var game = SREGameWorldComponent.KEY.get(helper.getLevel());
        var previousStatus = game.getGameStatus();
        boolean available = game.isSkillAvailable;
        try (var player = new TestPlayer(helper.getLevel(), name)) {
            player.setGameMode(GameType.ADVENTURE);
            game.setGameStatus(GameStatus.ACTIVE);
            game.isSkillAvailable = true;
            try {
                test.accept(new Skills(player, helper));
            } finally {
                game.removeRole(player);
            }
        } finally {
            game.isSkillAvailable = available;
            game.setGameStatus(previousStatus);
        }
        helper.succeed();
    }

    private static void withTarget(GameTestHelper helper, String name, BiConsumer<Skills, TestPlayer> test) {
        try (var target = new TestPlayer(helper.getLevel(), "skill_target")) {
            withPlayer(helper, name, skills -> {
                target.setGameMode(GameType.ADVENTURE);
                target.teleportTo(skills.player.getX(), skills.player.getY(), skills.player.getZ());
                skills.game.addRole(target, TMMRoles.CIVILIAN, false);
                try {
                    test.accept(skills, target);
                } finally {
                    skills.game.removeRole(target);
                }
            });
        }
    }

    private record ShotContext(ServerPlayer player) implements ServerPlayNetworking.Context {
        @Override public MinecraftServer server() { return player.serverLevel().getServer(); }
        @Override public PacketSender responseSender() { return ServerPlayNetworking.getSender(player); }
    }

    private static void giveAllShields(Player target) {
        SREArmorPlayerComponent.KEY.get(target).setArmor(1);
        SREWeakArmorPlayerComponent.KEY.get(target).setWeakArmor(1, 200, java.util.Set.of(), true);
        var psycho = SREPlayerPsychoComponent.KEY.get(target);
        psycho.setPsychoTicks(100);
        psycho.setArmour(1);
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "role_items")
    public void deliveryOnlyConsumesOnMutualConfirmation(GameTestHelper helper) {
        withTarget(helper, "delivery", (skills, receiver) -> {
            var sender = skills.player;
            var start = helper.absolutePos(new BlockPos(1, 10, 1)).getCenter();
            sender.setPos(start);
            sender.setYRot(0);
            sender.setYHeadRot(0); // LivingEntity.getViewVector uses head yaw.
            sender.setXRot(0);
            var senderNetwork = ServerNetworkingImpl.getAddon(sender.connection);
            var receiverNetwork = ServerNetworkingImpl.getAddon(receiver.connection);
            var open = new PostmanC2SPacket(PostmanC2SPacket.Action.OPEN_DELIVERY, receiver.getUUID());
            var confirm = new PostmanC2SPacket(PostmanC2SPacket.Action.CONFIRM, receiver.getUUID());
            for (var role : java.util.List.of(MountainRoles.HATATE, MountainRoles.AYA)) {
                skills.as(role);
                sender.getInventory().clearContent();
                receiver.getInventory().clearContent();
                sender.getCooldowns().removeCooldown(ModItems.DELIVERY_BOX);
                sender.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.DELIVERY_BOX, 2));
                receiver.setPos(start.add(0, 0, 6.1));
                senderNetwork.handle(open);
                helper.assertTrue(!sender.getCooldowns().isOnCooldown(ModItems.DELIVERY_BOX)
                        && !(sender.containerMenu instanceof PostmanScreenHandler), "Out of reach started a trade");
                receiver.setPos(start.add(0, 0, 6));
                helper.assertTrue(sender.hasLineOfSight(receiver), "Unexpected obstruction at six blocks");
                helper.assertTrue(PlayerAim.find(sender, 6, sender::hasLineOfSight) == receiver,
                        "Missed six-block ray from " + sender.getEyePosition() + " along " + sender.getViewVector(1)
                                + " to " + receiver.getBoundingBox());
                senderNetwork.handle(open);
                helper.assertTrue(sender.containerMenu instanceof PostmanScreenHandler sm
                        && receiver.containerMenu instanceof PostmanScreenHandler rm
                        && sm.getInitialPartnerName().equals(receiver.getName().getString())
                        && !sm.isInitialReceiver()
                        && rm.getInitialPartnerName().equals(sender.getName().getString())
                        && rm.isInitialReceiver()
                        && sender.getCooldowns().isOnCooldown(ModItems.DELIVERY_BOX), "Missing paired menus, open data or cooldown");
                sender.containerMenu.getSlot(0).set(new ItemStack(Items.APPLE));
                receiver.closeContainer();
                helper.assertTrue(sender.getInventory().countItem(Items.APPLE) == 1
                        && sender.getInventory().countItem(ModItems.DELIVERY_BOX) == 2
                        && !(sender.containerMenu instanceof PostmanScreenHandler), "Cancellation lost or duplicated items");
                sender.getCooldowns().removeCooldown(ModItems.DELIVERY_BOX);
                receiver.setPos(start.add(0, 0, 2));
                senderNetwork.handle(open);
                receiver.containerMenu.getSlot(0).set(new ItemStack(Items.CARROT));
                senderNetwork.handle(confirm);
                helper.assertTrue(sender.getInventory().countItem(ModItems.DELIVERY_BOX) == 2, "Charged before second confirmation");
                receiver.containerMenu.getSlot(0).set(new ItemStack(Items.CARROT, 2));
                receiverNetwork.handle(new PostmanC2SPacket(PostmanC2SPacket.Action.CONFIRM, sender.getUUID()));
                helper.assertTrue(sender.getInventory().countItem(ModItems.DELIVERY_BOX) == 2,
                        "Changing the offer retained the other player's approval");
                senderNetwork.handle(confirm);
                helper.assertTrue(sender.getInventory().countItem(ModItems.DELIVERY_BOX) == 1
                        && sender.getInventory().countItem(Items.CARROT) == 2
                        && !ModComponents.AYAYAYA.peek(receiver).isDeliveryActive(), "Failed exchange or stale session");
            }
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "role_items")
    public void komachiAndRopeCanPullThroughWallsUpToTwentyBlocks(GameTestHelper helper) {
        withTarget(helper, "pull_probe", (skills, target) -> {
            skills.as(THMiscRoles.KOMACHI);
            var player = skills.player;
            var start = helper.absolutePos(new BlockPos(1, 10, 1)).getCenter();
            player.setPos(start);
            player.setXRot(0);
            player.setYRot(0);
            player.setYHeadRot(0);
            var wall = player.blockPosition().offset(0, 2, 3);
            var level = helper.getLevel();
            var original = level.getBlockState(wall);
            var landing = player.blockPosition().offset(0, 1, 1);
            var originalLanding = level.getBlockState(landing);
            try {
                target.setPos(start.add(0, 0, 20.1));
                helper.assertTrue(RopeItem.findTargetedPlayerInView(level, player, 25) == null,
                        "Rope exceeded 20 blocks");
                level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
                target.setPos(start.add(0, 0, 6));
                helper.assertTrue(!player.hasLineOfSight(target)
                        && PlayerAim.find(player, 6, player::hasLineOfSight) == null,
                        "Wall failed to block line-of-sight package check");
                helper.assertTrue(RopeItem.findTargetedPlayerInView(level, player, RopeItem.MAX_DISTANCE) == target,
                        "Rope must target players through walls within 20 blocks (6 blocks)");
                target.setPos(start.add(0, 0, 20));
                helper.assertTrue(RopeItem.findTargetedPlayerInView(level, player, RopeItem.MAX_DISTANCE) == target,
                        "Rope must target players through walls at 20 blocks");
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.ROPE));
                var ropeUse = ModItems.ROPE.use(level, player, InteractionHand.MAIN_HAND);
                helper.assertTrue(ropeUse.getResult().consumesAction()
                        && target.position().distanceTo(start) <= 2.0,
                        "Rope failed to pull 20-block through-wall target");

                target.setPos(start.add(0, 0, 20.1));
                skills.shift("komachi_pull", false);
                target.setPos(start.add(0, 0, 20));
                helper.assertTrue(PlayerAim.find(player, 20, 0.5, candidate -> true) == target,
                        "Missed 20-block ray from " + player.getEyePosition() + " along " + player.getViewVector(1)
                                + " to " + target.getBoundingBox());
                level.setBlockAndUpdate(landing, Blocks.STONE.defaultBlockState());
                skills.shift("komachi_pull", true);
                helper.assertTrue(target.position().distanceTo(start) < 0.01,
                        "Wall-adjacent Komachi pull must fall back to caster position");
                skills.ability.init(false);
                level.setBlockAndUpdate(landing, originalLanding);
                target.setPos(start.add(0, 0, 20));
                skills.shift("komachi_pull", true);
                helper.assertTrue(target.position().distanceTo(start.add(0, 0, 1)) < 0.01, "Wrong pull destination");
            } finally {
                level.setBlockAndUpdate(wall, original);
                level.setBlockAndUpdate(landing, originalLanding);
            }
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "role_items")
    public void warlockBothParticipantsSurviveHeightCheck(GameTestHelper helper) {
        withTarget(helper, "domain_probe", (skills, target) -> {
            skills.as(ModRoles.WARLOCK);
            var player = skills.player;
            var origin = player.position();
            var areas = AreasWorldComponent.KEY.get(helper.getLevel());
            var previous = areas.getPlayArea();
            try {
                areas.setPlayArea(player.getBoundingBox().inflate(3));
                helper.assertTrue(WarlockDomainManager.open(player, WarlockPlayerComponent.KEY.getOrCreate(player), target),
                        "Could not open domain");
                for (var participant : java.util.List.of(player, target)) {
                    SREGameWorldComponent.playerEnvironmentDetection(participant, areas, skills.game);
                    helper.assertTrue(GameUtils.isPlayerAliveAndSurvival(participant)
                            && WarlockDomainManager.isInDomain(participant.getUUID()), "Domain participant eliminated");
                }
            } finally {
                WarlockDomainManager.forceEnd(player.getUUID(), player.server);
                areas.setPlayArea(previous);
            }
            helper.assertTrue(player.position().distanceTo(origin) < 0.01 && target.position().distanceTo(origin) < 0.01
                    && !WarlockDomainManager.isInDomain(target.getUUID()), "Domain did not restore participants");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "role_items")
    public void wraithOutlineUsesSyncedEffectAndViewerSan(GameTestHelper helper) {
        withTarget(helper, "wraith_probe", (skills, target) -> {
            skills.as(TMMRoles.CIVILIAN);
            var viewer = skills.player;
            // Leave the target's role as civilian to model a client without the real role ID.
            target.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60));
            target.addEffect(new MobEffectInstance(ModEffects.WRAITH_DIMENSION, 60));
            var mood = SREPlayerMoodComponent.KEY.get(viewer);
            for (int san : new int[]{40, 39, 30, 29, 20, 19, 30, 40}) {
                mood.setMood(san / 100.0F);
                helper.assertTrue(WraithAssassinPlayerComponent.canPerceiveWraith(viewer) == (san < 40)
                        && target.isInvisibleTo(viewer) == (san >= 40)
                        && WraithAssassinPlayerComponent.shouldOutlineWraith(viewer, target) == (san < 30),
                        "Wrong visibility at SAN " + san);
            }
            target.removeEffect(ModEffects.WRAITH_DIMENSION);
            target.removeEffect(MobEffects.INVISIBILITY);
            mood.setMood(0.1F);
            helper.assertTrue(!WraithAssassinPlayerComponent.shouldOutlineWraith(viewer, target), "Ordinary player highlighted");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "role_items")
    public void magicianAndInstinctNeutralBlackoutImmunity(GameTestHelper helper) {
        var level = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(level);
        var blackout = SREWorldBlackoutComponent.KEY.get(level);
        var previousStatus = game.getGameStatus();
        BlockPos lampPos = helper.absolutePos(new BlockPos(2, 10, 2));
        var originalBlock = level.getBlockState(lampPos);
        boolean addedLamp = false;
        try (var magician = new TestPlayer(level, "blackout_magician");
             var arsonist = new TestPlayer(level, "blackout_arsonist");
             var pelican = new TestPlayer(level, "blackout_pelican");
             var amon = new TestPlayer(level, "blackout_amon");
             var civilian = new TestPlayer(level, "blackout_civilian")) {
            game.setGameStatus(GameStatus.ACTIVE);
            for (var p : java.util.List.of(magician, arsonist, pelican, amon, civilian)) {
                p.setGameMode(GameType.ADVENTURE);
            }
            game.addRole(magician, ModRoles.MAGICIAN, false);
            game.addRole(arsonist, SERoles.ARSONIST, false);
            game.addRole(pelican, ModRoles.PELICAN, false);
            game.addRole(amon, ModRoles.AMON, false);
            game.addRole(civilian, TMMRoles.CIVILIAN, false);

            level.setBlockAndUpdate(lampPos, TMMBlocks.TRIMMED_LANTERN.defaultBlockState()
                    .setValue(BlockStateProperties.LIT, true)
                    .setValue(TMMProperties.ACTIVE, true));
            addedLamp = GameUtils.resetPoints.add(lampPos);

            for (var p : java.util.List.of(magician, arsonist, pelican)) {
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 200));
                p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 200));
            }

            blackout.reset();
            blackout.triggerBlackout(true, 100);
            helper.assertTrue(blackout.isBlackoutActive(), "Blackout did not activate with lamp registered");
            helper.assertTrue(!magician.hasEffect(MobEffects.DARKNESS) && !magician.hasEffect(MobEffects.BLINDNESS)
                    && magician.hasEffect(MobEffects.NIGHT_VISION),
                    "Magician must immediately cleanse darkness/blindness and gain night vision during blackout");
            helper.assertTrue(!arsonist.hasEffect(MobEffects.DARKNESS) && !arsonist.hasEffect(MobEffects.BLINDNESS),
                    "Arsonist (independent neutral with killer instinct) must cleanse darkness/blindness");
            helper.assertTrue(!pelican.hasEffect(MobEffects.DARKNESS) && !pelican.hasEffect(MobEffects.BLINDNESS),
                    "Pelican (independent neutral with killer instinct) must cleanse darkness/blindness");
            helper.assertTrue(amon.hasEffect(MobEffects.DARKNESS) && amon.hasEffect(MobEffects.BLINDNESS),
                    "Amon (neutral without killer instinct) must still receive blackout darkness/blindness");
            helper.assertTrue(civilian.hasEffect(MobEffects.DARKNESS) && civilian.hasEffect(MobEffects.BLINDNESS),
                    "Civilian must still receive blackout darkness/blindness");

            // Re-applying darkness/blindness mid-blackout must be continuously cleansed on subsequent ticks.
            for (var p : java.util.List.of(magician, arsonist, pelican)) {
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 120));
                p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 120));
            }
            blackout.serverTick();
            helper.assertTrue(!magician.hasEffect(MobEffects.DARKNESS) && !magician.hasEffect(MobEffects.BLINDNESS)
                    && magician.hasEffect(MobEffects.NIGHT_VISION),
                    "Magician must keep cleansing darkness/blindness and retain night vision across blackout ticks");
            helper.assertTrue(!arsonist.hasEffect(MobEffects.DARKNESS) && !arsonist.hasEffect(MobEffects.BLINDNESS)
                    && !pelican.hasEffect(MobEffects.DARKNESS) && !pelican.hasEffect(MobEffects.BLINDNESS),
                    "Independent neutrals with killer instinct must stay immune/cleansed across blackout ticks");

            blackout.reset();
            helper.assertTrue(!magician.hasEffect(MobEffects.NIGHT_VISION),
                    "Magician blackout night vision must clear when blackout ends");

            // Wearing intact night vision glasses must keep night vision after blackout ends.
            magician.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.NIGHT_VISION_GLASSES));
            blackout.triggerBlackout(true, 100);
            helper.assertTrue(magician.hasEffect(MobEffects.NIGHT_VISION), "Magician should have night vision during blackout");
            blackout.reset();
            helper.assertTrue(magician.hasEffect(MobEffects.NIGHT_VISION),
                    "Intact night vision glasses must not be stripped when blackout ends");
        } finally {
            blackout.reset();
            if (addedLamp) GameUtils.resetPoints.remove(lampPos);
            level.setBlockAndUpdate(lampPos, originalBlock);
            game.setGameStatus(previousStatus);
            game.clearRoleMap(false);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "role_items")
    public void traitorShopAndDreamCooldown(GameTestHelper helper) {
        withPlayer(helper, "role_shop", skills -> {
            var entries = ShopContent.getShopEntries(org.agmas.noellesroles.role.TraitorAndModifiers.TRAITOR_ID);
            helper.assertTrue(entries.size() == 1 && entries.getFirst().stack().is(TMMItems.BLACKOUT),
                    "Traitor should only be able to buy blackout");
            skills.player.getCooldowns().addCooldown(ModItems.DREAM_MASK, 100);
            helper.assertTrue(skills.shop.getShopCooldownPercent(ModItems.DREAM_MASK, 0) > 0
                    && skills.shop.getShopCooldownRemainingSeconds(ModItems.DREAM_MASK) == 5,
                    "Dream mask cooldown missing from the shop");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "role_needle")
    public void fakeKnifeCannotHitAndNeedleStopsAtFifteenBlocks(GameTestHelper helper) {
        withTarget(helper, "dart_actor", (skills, target) -> {
            var shooter = skills.player;
            skills.as(ModRoles.POISONER);
            var origin = helper.absolutePos(new net.minecraft.core.BlockPos(1, 10, 1)).getCenter();
            shooter.setPos(origin);
            target.setPos(origin.add(0, 0, 1));
            shooter.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.FAKE_KNIFE));
            float health = target.getHealth();
            var motion = target.getDeltaMovement();
            shooter.attack(target);
            helper.assertTrue(target.getHealth() == health && motion.equals(target.getDeltaMovement()),
                    "fake knife hit the target");
            var callback = net.fabricmc.fabric.api.event.player.AttackEntityCallback.EVENT.invoker();
            helper.assertTrue(callback.interact(shooter, shooter.level(), InteractionHand.MAIN_HAND, target, null)
                    == net.minecraft.world.InteractionResult.SUCCESS, "fake knife reached attack listeners");
            new io.wifi.starrailexpress.network.original.KnifeStabPayload.Receiver().receive(
                    new io.wifi.starrailexpress.network.original.KnifeStabPayload(target.getId()), new ShotContext(shooter));
            helper.assertTrue(!target.isSpectator() && !shooter.getCooldowns().isOnCooldown(TMMItems.KNIFE),
                    "fake stab packet caused death or cooldown");
            target.setPos(origin.add(0, 0, 8));
            shooter.setXRot(0);
            shooter.setYRot(0);
            var weapon = new ItemStack(ModItems.TOXIN);
            org.agmas.noellesroles.content.item.ToxinDurability.applyFreshDurability(weapon);
            shooter.setItemInHand(InteractionHand.MAIN_HAND, weapon);
            helper.assertTrue(weapon.getUseAnimation() == UseAnim.SPEAR, "Needle must be raised like a knife");
            var poison = SREPlayerPoisonComponent.KEY.get(target);
            Runnable stab = () -> ModItems.TOXIN.releaseUsing(weapon, shooter.level(), shooter,
                    weapon.getUseDuration(shooter) - 10);
            var obstacle = BlockPos.containing(shooter.getEyePosition().add(0, 0, 3));
            var original = shooter.level().getBlockState(obstacle);
            try {
                shooter.level().setBlockAndUpdate(obstacle, Blocks.STONE.defaultBlockState());
                stab.run();
                helper.assertTrue(poison.getPoisonTicks() <= 0, "Needle pierced stone");
            } finally {
                shooter.level().setBlockAndUpdate(obstacle, original);
            }
            var walls = java.util.Set.of(obstacle);
            BuilderWallPositions.addWall(shooter.level(), walls);
            try {
                stab.run();
                helper.assertTrue(poison.getPoisonTicks() <= 0, "Needle pierced a builder wall");
            } finally {
                BuilderWallPositions.removeWall(shooter.level(), walls);
            }
            double halfWidth = target.getBbWidth() * 0.5D;
            target.setPos(origin.add(0, 0, 15.1D + halfWidth));
            stab.run();
            helper.assertTrue(weapon.getDamageValue() == 0 && !shooter.getCooldowns().isOnCooldown(ModItems.TOXIN)
                    && poison.getPoisonTicks() <= 0, "Miss spent durability, started cooldown or poisoned beyond range");
            target.setPos(origin.add(0, 0, 14.9D + halfWidth));
            helper.assertTrue(io.wifi.starrailexpress.util.WeaponRaycastUtils.tracePlayers(shooter, 15.0D)
                    instanceof net.minecraft.world.phys.EntityHitResult hit && hit.getEntity() == target,
                    "Needle missed just inside maximum range");
            target.setPos(origin.add(0, 0, 15.0D + halfWidth));
            stab.run();
            stab.run(); // Cooldown rejects duplicate release packets.
            helper.assertTrue(weapon.getDamageValue() == 1 && poison.getPoisonTicks() > 0
                    && shooter.getCooldowns().isOnCooldown(ModItems.TOXIN), "Needle did not hit immediately at 15 blocks");
            helper.assertTrue(shooter.level().getEntitiesOfClass(net.minecraft.world.entity.projectile.Snowball.class,
                    shooter.getBoundingBox().inflate(2), dart -> dart.getOwner() == shooter).isEmpty(),
                    "Needle created a projectile");
        });
    }

    private static void assertShotFeedback(GameTestHelper helper, TestPlayer player, long expectedSounds, long expectedTracers) {
        player.channel.runPendingTasks();
        player.channel.flushOutbound();
        var packets = player.channel.outboundMessages();
        long sounds = packets.stream().filter(packet -> packet instanceof ClientboundSoundPacket sound
                && sound.getSound().value() == TMMSounds.ITEM_REVOLVER_SHOOT).count();
        long tracers = packets.stream().filter(packet -> packet instanceof ClientboundCustomPayloadPacket custom
                && custom.payload() instanceof GunTracerS2CPacket tracer && tracer.shooterId() == player.getId()).count();
        helper.assertTrue(sounds == expectedSounds && tracers == expectedTracers,
                "Unexpected shot feedback: " + sounds + " sounds and " + tracers + " tracers");
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "role_visual_shots")
    public void fakeRevolverShowsTracerButCannotHurt(GameTestHelper helper) {
        withTarget(helper, "fake_revolver", (skills, target) -> {
            skills.as(TMMRoles.KILLER);
            var shooter = skills.player;
            var origin = helper.absolutePos(new BlockPos(1, 10, 1)).getCenter();
            shooter.setPos(origin);
            shooter.setYRot(0);
            shooter.setXRot(0);
            target.setPos(origin.add(0, 0, 4));
            var stack = new ItemStack(ModItems.FAKE_REVOLVER);
            shooter.setItemInHand(InteractionHand.MAIN_HAND, stack);
            var armor = SREArmorPlayerComponent.KEY.get(target);
            armor.setArmor(1);
            ModItems.FAKE_REVOLVER.use(shooter.level(), shooter, InteractionHand.MAIN_HAND);
            new GunShootPayload.Receiver().receive(new GunShootPayload(target.getId()), new ShotContext(shooter));
            assertShotFeedback(helper, shooter, 1, 1);
            helper.assertTrue(!target.isSpectator() && armor.getArmor() == 1 && stack.getDamageValue() == 1,
                    "Fake revolver damaged target or spent incorrect durability");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "role_patroller")
    public void patrollerCooldownOnlyStartsOnOwnShot(GameTestHelper helper) {
        withTarget(helper, "patrol", (skills, other) -> {
            skills.as(ModRoles.PATROLLER);
            var patrol = skills.player;
            patrol.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.PATROLLER_REVOLVER));
            other.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TMMItems.REVOLVER));
            OnRevolverUsed.EVENT.invoker().onPlayerShoot(other, null);
            helper.assertFalse(patrol.getCooldowns().isOnCooldown(ModItems.PATROLLER_REVOLVER), "External shot added cooldown");
            OnRevolverUsed.EVENT.invoker().onPlayerShoot(patrol, null);
            helper.assertTrue(patrol.getCooldowns().isOnCooldown(ModItems.PATROLLER_REVOLVER), "Missing own cooldown");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "role_candle")
    public void candleBearerCanMarkLivingPlayersDuringSafeTime(GameTestHelper helper) {
        withTarget(helper, "safe_candle", (skills, target) -> {
            skills.as(ModRoles.CANDLE_BEARER);
            var bearer = skills.player;
            bearer.addEffect(new MobEffectInstance(ModEffects.SAFE_TIME, 100));
            target.addEffect(new MobEffectInstance(ModEffects.SAFE_TIME, 100));
            var component = CandleBearerPlayerComponent.KEY.get(bearer);
            bearer.addEffect(new MobEffectInstance(ModEffects.SKILL_FREEZED, 20));
            helper.assertFalse(component.candleLivingPlayer(target), "Frozen skill marked a player");
            bearer.removeEffect(ModEffects.SKILL_FREEZED);
            helper.assertFalse(component.candleLivingPlayer(bearer), "Candle marked its holder");
            helper.assertTrue(component.candleLivingPlayer(target) && component.isCandleLit(target.getUUID()),
                    "Safe time blocked marking a living player");
            helper.assertFalse(component.candleLivingPlayer(target), "Repeated marking ignored cooldown");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "kill_confirmation")
    public void shieldDoesNotConfirmAndSelfExplosionDoesNotCreditTheKiller(GameTestHelper helper) {
        withTarget(helper, "confirmed", (skills, target) -> {
            var previous = skills.game.gameMode;
            skills.game.gameMode = SREGameModes.MURDER;
            try {
                skills.as(TMMRoles.KILLER);
                var killer = skills.player;
                var id = target.getUUID();
                var hits = new int[3];
                OnPlayerKilledPlayer.EVENT.register((v, k, r) -> { if (id.equals(v.getUUID())) hits[0]++; });
                OnPlayerKilledPlayer.CONFIRMED.register((v, k, r) -> { if (id.equals(v.getUUID())) hits[1]++; });
                OnPlayerKilledPlayerIdentifier.CONFIRMED.register((v, k, r) -> { if (id.equals(v.getUUID())) hits[2]++; });
                var stats = PlayerStatsManager.get(killer);
                var shield = SREArmorPlayerComponent.KEY.get(target);
                shield.setArmor(1);
                GameUtils.killPlayer(target, false, killer, GameConstants.DeathReasons.KNIFE);
                helper.assertTrue(!target.isSpectator() && shield.getArmor() == 0 && hits[0] == 1
                        && hits[1] == 0 && hits[2] == 0 && stats.getTotalKills() == 0, "Shield counted as a kill");
                GameUtils.killPlayer(target, false, killer, GameConstants.DeathReasons.KNIFE);
                helper.assertTrue(target.isSpectator() && hits[0] == 2 && hits[1] == 1 && hits[2] == 1
                        && stats.getTotalKills() == 1, "Confirmed hit did not count exactly once");
                GameUtils.killPlayer(killer, false, killer, GameConstants.DeathReasons.SELF_EXPLOSION);
                helper.assertTrue(killer.isSpectator() && stats.getTotalDeaths() == 1 && stats.getTotalKills() == 1
                        && stats.getTotalTeamKills() == 0, "Self explosion changed kill credit");
            } finally {
                skills.game.gameMode = previous;
            }
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "poison_credit")
    public void realPoisonResolvesOnce(GameTestHelper helper) { checkPoisonCredit(helper, false); }

    @GameTest(template = EMPTY_STRUCTURE, batch = "fake_poison_credit")
    public void fakePoisonKeepsAttacker(GameTestHelper helper) { checkPoisonCredit(helper, true); }

    private static void checkPoisonCredit(GameTestHelper helper, boolean fake) {
        withTarget(helper, "direct_hit", (skills, target) -> {
            var previous = skills.game.gameMode;
            skills.game.gameMode = SREGameModes.MURDER;
            try (var source = new TestPlayer(helper.getLevel(), "poison_source")) {
                source.setGameMode(GameType.ADVENTURE);
                skills.as(TMMRoles.KILLER);
                skills.game.addRole(source, TMMRoles.KILLER, false);
                try {
                    var poison = SREPlayerPoisonComponent.KEY.get(target);
                    if (fake) poison.setFakePoisonTicks(100, source.getUUID());
                    else poison.setPoisonTicks(100, source.getUUID());
                    GameUtils.killPlayer(target, false, skills.player, GameConstants.DeathReasons.KNIFE);
                    helper.assertTrue(target.isSpectator() && PlayerStatsManager.get(target).getTotalDeaths() == 1
                            && PlayerStatsManager.get(source).getTotalKills() == (fake ? 0 : 1)
                            && PlayerStatsManager.get(skills.player).getTotalKills() == (fake ? 1 : 0),
                            "Wrong killer or duplicate poison death");
                } finally {
                    skills.game.removeRole(source);
                }
            } finally {
                skills.game.gameMode = previous;
            }
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "otherworld_shields")
    public void otherworldProtectsBeforeArmorAndExpires(GameTestHelper helper) {
        withTarget(helper, "otherworld", (skills, attacker) -> {
            skills.as(ModRoles.MA_CHEN_XU);
            var ghost = skills.player;
            var state = MaChenXuPlayerComponent.KEY.get(ghost);
            state.stage = 4;
            helper.assertTrue(state.usePrayerRain() && ghost.isInvulnerable(), "Missing vanilla protection");
            var armor = SREArmorPlayerComponent.KEY.get(ghost);
            armor.setArmor(1);
            state.permanentShield = true;
            GameUtils.killPlayer(ghost, false, attacker, GameConstants.DeathReasons.REVOLVER);
            helper.assertTrue(armor.getArmor() == 1, "Otherworld spent armor");
            armor.setArmor(0);
            GameUtils.killPlayer(ghost, false, attacker, GameConstants.DeathReasons.KNIFE);
            helper.assertTrue(!ghost.isSpectator() && state.permanentShield, "Otherworld spent the permanent shield");
            ItemStack cuffs = new ItemStack(ModItems.HANDCUFFS);
            attacker.setItemInHand(InteractionHand.MAIN_HAND, cuffs);
            cuffs.getItem().interactLivingEntity(cuffs, attacker, ghost, InteractionHand.MAIN_HAND);
            helper.assertTrue(HandCuffsItem.hasHandCuff(ghost), "Otherworld blocked handcuffs");
            HandCuffsItem.putOffHandCuff(ghost);
            state.otherworldDuration = 1; // The guest ends the skill on the next tick.
            state.serverTick();
            helper.assertTrue(!state.otherworldActive && !ghost.isInvulnerable(), "Protection survived expiry");
            GameUtils.killPlayer(ghost, false, attacker, GameConstants.DeathReasons.KNIFE);
            helper.assertTrue(!ghost.isSpectator() && !state.permanentShield, "Shield did not resume after expiry");
            for (var lethalReason : java.util.List.of(
                    GameConstants.DeathReasons.IGNITED,
                    GameConstants.DeathReasons.VOODOO,
                    GameConstants.DeathReasons.BROKEN_HEART)) {
                ghost.setGameMode(GameType.ADVENTURE);
                skills.as(ModRoles.MA_CHEN_XU);
                var lethalState = MaChenXuPlayerComponent.KEY.get(ghost);
                armor.setArmor(1);
                lethalState.permanentShield = true;
                lethalState.activateOtherworld(100);
                GameUtils.killPlayer(ghost, false, attacker, lethalReason);
                helper.assertTrue(ghost.isSpectator() && !lethalState.otherworldActive && !ghost.isInvulnerable(),
                        "Otherworld blocked lethal bypass death reason: " + lethalReason);
            }
            ghost.setGameMode(GameType.ADVENTURE);
            skills.as(ModRoles.MA_CHEN_XU);
            var cleanupState = MaChenXuPlayerComponent.KEY.get(ghost);
            cleanupState.activateOtherworld(100);
            cleanupState.clear();
            helper.assertTrue(!ghost.isInvulnerable() && !cleanupState.otherworldActive, "Role cleanup left protection active");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "executioner_shields")
    public void frenzyShotsIgnoreShieldsButNormalBountiesDoNot(GameTestHelper helper) {
        withTarget(helper, "frenzy_probe", (skills, target) -> {
            skills.as(ModRoles.EXECUTIONER);
            var shooter = skills.player;
            ExecutionerPlayerComponent.KEY.get(shooter).target = target.getUUID();
            var frenzy = ShootingFrenzyPlayerComponent.KEY.get(shooter);
            frenzy.inFrenzy = true; // Target confirmation can set this flag outside actual frenzy.
            var armor = SREArmorPlayerComponent.KEY.get(target);
            armor.setArmor(1);
            GameUtils.killPlayer(target, false, shooter, GameConstants.DeathReasons.REVOLVER);
            helper.assertTrue(!target.isSpectator() && armor.getArmor() == 0, "Normal bounty pierced armor");

            ExecutionerPlayerComponent.KEY.get(shooter).target = null;
            frenzy.inFrenzy = false;
            shooter.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TMMItems.REVOLVER));
            helper.assertTrue(frenzy.startFrenzy(), "Could not start shooting frenzy");
            armor.setArmor(1);
            GameUtils.killPlayer(target, false, shooter, GameConstants.DeathReasons.KNIFE);
            helper.assertTrue(!target.isSpectator() && armor.getArmor() == 0, "Frenzy melee pierced armor");
            giveAllShields(target);
            new GunShootPayload.Receiver().receive(new GunShootPayload(target.getId()), new ShotContext(shooter));
            helper.assertTrue(target.isSpectator(), "Frenzy shot failed against a shielded non-target");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "fool_shields")
    public void onlyTheCurrentHereticIsExecutedThroughShields(GameTestHelper helper) {
        withTarget(helper, "tarot_probe", (skills, target) -> {
            skills.as(ModRoles.THE_FOOL);
            var fool = skills.player;
            var origin = helper.absolutePos(new BlockPos(1, 10, 1)).getCenter();
            fool.setPos(origin);
            fool.setXRot(0);
            fool.setYRot(0);
            target.setPos(origin.add(0, 0, 3));
            fool.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.EXECUTIONER_GUN));
            fool.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TMMItems.REVOLVER));
            var receiver = new FoolExecutionerGunShootC2SPacket.Receiver();
            var shot = new FoolExecutionerGunShootC2SPacket(target.getId());
            receiver.receive(shot, new ShotContext(fool));
            helper.assertFalse(target.isSpectator(), "Offhand execution before the vote");
            assertShotFeedback(helper, fool, 1, 0);
            receiver.receive(shot, new ShotContext(fool));
            assertShotFeedback(helper, fool, 1, 0);
            fool.getCooldowns().removeCooldown(ModItems.EXECUTIONER_GUN);
            TarotAssemblyManager.processVoteResults(fool, java.util.Map.of(fool.getUUID(), target.getUUID()),
                    java.util.Set.of(fool.getUUID()));
            receiver.receive(new FoolExecutionerGunShootC2SPacket(-1), new ShotContext(fool));
            assertShotFeedback(helper, fool, 2, 1);
            helper.assertFalse(target.isSpectator(), "An intentional miss killed the marked player");
            fool.getCooldowns().removeCooldown(ModItems.EXECUTIONER_GUN);
            var armor = SREArmorPlayerComponent.KEY.get(target);
            armor.setArmor(1);
            GameUtils.killPlayer(target, false, fool, GameConstants.DeathReasons.REVOLVER);
            helper.assertTrue(!target.isSpectator() && armor.getArmor() == 0, "Ordinary shot pierced armor");
            giveAllShields(target);
            receiver.receive(shot, new ShotContext(fool));
            helper.assertTrue(target.isSpectator(), "Heretic survived the executioner pistol");
            assertShotFeedback(helper, fool, 3, 2);
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void insaneToggleOnlyReportsStateChanges(GameTestHelper helper) {
        withPlayer(helper, "toggle_probe", skills -> {
            skills.as(ModRoles.INSANE_KILLER);
            var component = InsaneKillerPlayerComponent.KEY.get(skills.player);
            var receiver = ServerNetworkingImpl.getAddon(skills.player.connection);
            var packet = new InsaneKillerAbilityC2SPacket();
            component.cooldown = 0;
            component.deathState = 20;
            receiver.handle(packet);
            helper.assertTrue(skills.events.before == 1 && !component.isActive && component.deathState == 20
                    && component.cooldown == 0 && skills.events.after == 0 && skills.events.bridged == 0,
                    "Near-death toggle emitted AFTER or changed state");
            component.deathState = 0;
            receiver.handle(packet);
            helper.assertTrue(component.isActive && skills.events.after == 1 && skills.events.bridged == 1,
                    "Activation should notify once");
            receiver.handle(packet);
            helper.assertTrue(!component.isActive && component.cooldown == 45 * 20 && skills.events.after == 2
                    && skills.events.bridged == 2, "Deactivation should notify once and start cooldown");
            receiver.handle(packet);
            helper.assertTrue(!component.isActive && skills.events.after == 2 && skills.events.bridged == 2,
                    "Cooldown emitted AFTER");
            component.cooldown = 0;
            skills.events.replaceRole = true;
            receiver.handle(packet);
            helper.assertTrue(!component.isActive && skills.events.after == 2 && skills.events.bridged == 2,
                    "Invalidated role emitted AFTER");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void coinProtectionChecksPayerBeforeEitherSideChanges(GameTestHelper helper) {
        withTarget(helper, "coin_guard", (skills, target) -> {
            var actor = skills.player;
            var wallet = SREPlayerShopComponent.KEY.get(target);
            var protectedId = target.getUUID();
            var denied = java.util.EnumSet.noneOf(CoinOperationApi.Operation.class);
            CoinOperationApi.BEFORE_DEBIT.register((operation, owner, initiator) -> {
                if (!protectedId.equals(owner.getUUID())) return false;
                denied.add(operation);
                return true;
            });
            skills.as(ModRoles.BANDIT);
            wallet.setBalance(500);
            skills.shop.setBalance(0);
            BanditPlayerComponent.KEY.get(actor).handleKilledVictim(target);
            helper.assertTrue(denied.contains(CoinOperationApi.Operation.LOOT)
                    && wallet.balance == 500 && skills.shop.balance == 0, "Blocked loot transferred coins");

            skills.as(ModRoles.THIEF);
            actor.setYRot(0);
            actor.setXRot(0);
            target.teleportTo(actor.getX(), actor.getY(), actor.getZ() + 2);
            var thief = ThiefPlayerComponent.KEY.get(actor);
            thief.cooldown = 0;
            helper.assertTrue(thief.useAbility() && denied.contains(CoinOperationApi.Operation.THEFT)
                    && thief.cooldown == 0 && wallet.balance == 500 && skills.shop.balance == 0,
                    "Blocked theft changed money or cooldown");

            skills.as(MountainRoles.NITORI);
            actor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.APPLE));
            target.getInventory().clearContent();
            skills.check("nitori_exchange", protectedId, 0, false, false);
            helper.assertTrue(denied.contains(CoinOperationApi.Operation.FORCED_EXCHANGE)
                    && actor.getMainHandItem().is(Items.APPLE) && target.getInventory().isEmpty()
                    && wallet.balance == 500 && skills.shop.balance == 0, "Rejected exchange moved items or coins");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void coinDebitProtectsKillerOnlyWhileRuleApplies(GameTestHelper helper) {
        withTarget(helper, "coin_penalty", (skills, victim) -> {
            skills.as(TMMRoles.CIVILIAN);
            var payer = skills.player.getUUID();
            var source = victim.getUUID();
            var protectedNow = new java.util.concurrent.atomic.AtomicBoolean(true);
            CoinOperationApi.BEFORE_DEBIT.register((operation, owner, initiator) ->
                    operation == CoinOperationApi.Operation.FORCED_DEBIT && protectedNow.get()
                            && payer.equals(owner.getUUID()) && source.equals(initiator.getUUID()));
            var modifiers = WorldModifierComponent.KEY.get(victim.level());
            modifiers.addModifier(source, TraitorAndModifiers.MONEY_GRUBBER, false);
            try {
                skills.shop.setBalance(500);
                var death = OnPlayerDeathWithKiller.EVENT.invoker();
                death.onPlayerDeath(victim, skills.player, SRE.id("coin_probe"));
                helper.assertTrue(skills.shop.balance == 500, "Forced debit ignored protection");
                protectedNow.set(false);
                death.onPlayerDeath(victim, skills.player, SRE.id("coin_probe"));
                helper.assertTrue(skills.shop.balance == 300, "Unprotected payer should lose 40 percent");
            } finally {
                modifiers.removeModifier(source, TraitorAndModifiers.MONEY_GRUBBER, false);
            }
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void portableStorageChecksDepositButReportsCompletedWithdrawal(GameTestHelper helper) {
        withPlayer(helper, "coin_book", skills -> {
            skills.as(TMMRoles.CIVILIAN);
            var player = skills.player;
            var id = player.getUUID();
            var stored = new java.util.concurrent.atomic.AtomicBoolean(true);
            int[] returned = {0};
            CoinOperationApi.BEFORE_DEBIT.register((operation, owner, initiator) ->
                    id.equals(owner.getUUID()) && stored.get() && operation == CoinOperationApi.Operation.DEPOSIT);
            CoinOperationApi.AFTER_WITHDRAWAL.register((owner, amount) -> {
                if (id.equals(owner.getUUID()) && owner.getMainHandItem().isEmpty()) returned[0] += amount;
            });
            skills.shop.setBalance(500);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.PASSBOOK));
            ModItems.PASSBOOK.use(player.level(), player, InteractionHand.MAIN_HAND);
            helper.assertTrue(skills.shop.balance == 500 && returned[0] == 0, "Blocked deposit spent coins");
            stored.set(false);
            ModItems.PASSBOOK.use(player.level(), player, InteractionHand.MAIN_HAND);
            helper.assertTrue(skills.shop.balance == 200 && returned[0] == 0, "Expected a capped deposit of 300");
            stored.set(true);
            ModItems.PASSBOOK.use(player.level(), player, InteractionHand.MAIN_HAND);
            helper.assertTrue(skills.shop.balance == 500 && returned[0] == 300, "Wrong withdrawal amount or order");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void purchasesRequirePaymentAndMaterials(GameTestHelper helper) {
        withPlayer(helper, "skill_cost", skills -> {
            var player = skills.player;
            player.getInventory().clearContent();
            skills.as(ModRoles.BOMBER);
            skills.shop.setBalance(BomberPlayerComponent.BOMB_COST - 1);
            skills.press("bomber_buy_bomb", false);
            helper.assertTrue(skills.shop.balance == BomberPlayerComponent.BOMB_COST - 1
                    && !SREItemUtils.hasItem(player, ModItems.BOMB), "Rejected purchase changed balance or inventory");
            skills.shop.setBalance(BomberPlayerComponent.BOMB_COST);
            skills.press("bomber_buy_bomb", true);
            helper.assertTrue(skills.shop.balance == 0 && SREItemUtils.countItem(player, ModItems.BOMB) == 1,
                    "Purchase did not exchange the exact price for one item");

            skills.as(ModRoles.ALCHEMIST);
            int price = AlchemistPlayerComponent.getPotionCost(AlchemistPlayerComponent.POTION_ADRENALINE);
            skills.shop.setBalance(price);
            skills.press("alchemist_craft", false);
            helper.assertTrue(skills.shop.balance == price, "Missing material spent gold");
            player.getInventory().setItem(1, new ItemStack(ModItems.ALCHEMY_MATERIAL));
            skills.shop.setBalance(price - 1);
            skills.press("alchemist_craft", false);
            helper.assertTrue(SREItemUtils.countItem(player, ModItems.ALCHEMY_MATERIAL) == 1,
                    "Insufficient gold spent material");
            skills.shop.setBalance(price);
            skills.press("alchemist_craft", true);
            var alchemist = AlchemistPlayerComponent.KEY.getNullable(player);
            helper.assertTrue(alchemist != null && alchemist.getCurrentPotionCraftCount() == 1 && skills.shop.balance == 0
                    && !SREItemUtils.hasItem(player, ModItems.ALCHEMY_MATERIAL)
                    && SREItemUtils.countItem(player, ModItems.ADRENALINE) == 1, "Incorrect crafting result");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void superLooseEndUsesSelectedAbilityCooldown(GameTestHelper helper) {
        withPlayer(helper, "skill_recall", skills -> {
            skills.as(SpecialGameModeRoles.SUPER_LOOSE_END);
            var armor = SREArmorPlayerComponent.KEY.get(skills.player);
            armor.setArmor(0);
            skills.press("super_loose_end_ability", false);
            var component = SuperLooseEndPlayerComponent.KEY.getNullable(skills.player);
            helper.assertTrue(component != null && component.getCurAbility().first.cooldown == 0,
                    "No armor started a cooldown");
            skills.player.setGameMode(GameType.CREATIVE);
            skills.shift("super_loose_end_shift", false);
            skills.player.setGameMode(GameType.ADVENTURE);
            skills.shift("super_loose_end_shift", true);
            helper.assertTrue(component.curAbilityIdx == 1, "Wrong selected ability");
            skills.press("super_loose_end_ability", true);
            var recall = component.getCurAbility().first;
            helper.assertTrue(component.placed && recall.cooldown == SuperLooseEndPlayerComponent.RECALL_COOLDOWN / 10,
                    "Mark did not start its short cooldown");
            skills.press("super_loose_end_ability", false);
            recall.cooldown = 0;
            skills.press("super_loose_end_ability", false);
            helper.assertTrue(component.placed && recall.cooldown == 0, "Rejected recall cleared the mark");
            armor.setArmor(SuperLooseEndPlayerComponent.RECALL_COST);
            skills.press("super_loose_end_ability", true);
            helper.assertTrue(!component.placed && armor.getArmor() == 0
                    && recall.cooldown == SuperLooseEndPlayerComponent.RECALL_COOLDOWN, "Recall did not commit once");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void rewindingCannotBuyAnotherAnchor(GameTestHelper helper) {
        withPlayer(helper, "skill_anchor", skills -> {
            skills.as(ModRoles.DELAYER);
            skills.shop.setBalance(74);
            skills.press("delayer_anchor", false);
            helper.assertTrue(skills.shop.balance == 74, "Insufficient funds spent gold");
            skills.shop.setBalance(150);
            skills.press("delayer_anchor", true);
            var delayer = ModComponents.DELAYER.getNullable(skills.player);
            helper.assertTrue(delayer != null && delayer.isAnchored() && skills.shop.balance == 75
                    && skills.ability.getSkillState(SRE.id("delayer_anchor")).cooldown == 120 * 20, "Anchor not purchased");
            delayer.forceRewindByHit(skills.player);
            skills.ability.setSkillCooldown(SRE.id("delayer_anchor"), 0);
            skills.press("delayer_anchor", false);
            helper.assertTrue(!delayer.isAnchored() && skills.shop.balance == 75, "Rewinding spent gold or anchored again");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void togglesRequireAStateChange(GameTestHelper helper) {
        withPlayer(helper, "skill_toggle", skills -> {
            skills.as(ModRoles.BLOOD_FEUDIST);
            skills.press("blood_feudist_toggle", false);
            var effects = ModComponents.BLOOD_FEUDIST.getNullable(skills.player);
            effects.onAccidentalKill();
            skills.press("blood_feudist_toggle", true);
            helper.assertTrue(effects.isSpeedEnabled(), "Unlocked effect did not activate");
            skills.as(ModRoles.IMITATOR);
            skills.shift("imitator_toggle_slot", true);
            skills.shift("imitator_toggle_slot", false);
            var imitator = ModComponents.IMITATOR.getNullable(skills.player);
            helper.assertTrue(imitator != null && imitator.isCopyMode, "Empty slots changed copy mode");
            imitator.slotRoleId[0] = ModRoles.BUILDER.identifier();
            skills.shift("imitator_toggle_slot", true);
            helper.assertTrue(!imitator.isCopyMode && imitator.activeSlotIndex == 0, "Filled slot not selected");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void componentGuardsRejectCreativePlayers(GameTestHelper helper) {
        withPlayer(helper, "skill_guards", skills -> {
            skills.player.setGameMode(GameType.CREATIVE);
            skills.as(ModRoles.NOISEMAKER);
            skills.press("noisemaker_ability", false);
            skills.as(ModRoles.COMMANDER);
            skills.press("commander_switch_channel", false);
            skills.as(ModRoles.ACCOUNTANT);
            skills.shift("accountant_toggle_mode", false);
            skills.as(ModRoles.ALCHEMIST);
            skills.shift("alchemist_switch_potion", false);
            skills.as(ModRoles.BUILDER);
            skills.shift("builder_toggle_mode", false);
            skills.as(ModRoles.RETURN_TRAVELER);
            skills.shift("return_traveler_toggle_mode", false);
            skills.as(ModRoles.VOICE_CHANGER);
            skills.check("voice_changer_switch", null, 1, true, false);
            skills.player.setShiftKeyDown(true);
            skills.check("voice_changer_switch", null, 1, true, false);
            skills.player.setGameMode(GameType.ADVENTURE);
            skills.game.isSkillAvailable = false;
            skills.check("voice_changer_switch", null, 1, true, true);
            skills.player.setShiftKeyDown(false);
            skills.check("voice_changer_switch", null, 1, true, true);
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void protectionRequiresCurrentRoleAndPayment(GameTestHelper helper) {
        withTarget(helper, "skill_protect", (skills, target) -> {
            skills.as(ModRoles.FORTUNETELLER);
            skills.shop.setBalance(200);
            skills.events.replaceRole = true;
            skills.check("fortuneteller_protect", target.getUUID(), 0, false, false);
            helper.assertTrue(skills.game.isRole(skills.player, TMMRoles.CIVILIAN) && skills.shop.balance == 200,
                    "Role changed in BEFORE but the old handler charged the player");
            skills.as(ModRoles.FORTUNETELLER);
            skills.shop.setBalance(199);
            skills.check("fortuneteller_protect", target.getUUID(), 0, false, false);
            helper.assertTrue(skills.shop.balance == 199, "Rejected protection spent gold");
            skills.shop.setBalance(200);
            skills.check("fortuneteller_protect", target.getUUID(), 0, false, true);
            var component = FortunetellerPlayerComponent.KEY.getNullable(skills.player);
            helper.assertTrue(skills.shop.balance == 0 && component != null && component.hasProtected(target),
                    "Paid protection did not reach the target");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void cancelledInfectionDoesNotStartCooldown(GameTestHelper helper) {
        withTarget(helper, "skill_infect", (skills, target) -> {
            skills.as(ModRoles.INFECTED);
            ModComponents.INFECTED.bindFactory(owner -> new InfectedPlayerComponent(owner) {
                @Override public void infect(Player infector) {}
            });
            try {
                skills.check("infected_infect", target.getUUID(), 0, false, false);
                var blocked = ModComponents.INFECTED.getNullable(target);
                helper.assertTrue(blocked != null && blocked.infectedTicks == 0, "Cancelled infection changed target");
            } finally {
                ModComponents.INFECTED.bindFactory(InfectedPlayerComponent::new);
                ModComponents.INFECTED.remove(target);
            }
            skills.check("infected_infect", target.getUUID(), 0, false, true);
            var active = ModComponents.INFECTED.getNullable(target);
            helper.assertTrue(active != null && active.infectedTicks > 0 && skills.player.getUUID().equals(active.infector),
                    "Successful infection missing its source");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void emptyRedPacketAndAreaLightUseDifferentConditions(GameTestHelper helper) {
        withTarget(helper, "skill_area", (skills, target) -> {
            skills.as(ModRoles.NIAN_SHOU);
            ModComponents.NIAN_SHOU.get(skills.player).init();
            skills.check("nian_shou_red_packet", target.getUUID(), 0, false, false);
            skills.as(ModRoles.ATTENDANT);
            skills.press("attendant_light", true);
            helper.assertTrue(skills.ability.getSkillState(SRE.id("attendant_light")).cooldown == 60 * 20,
                    "Completed area scan lost its cooldown");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void draggingBlocksModeSwitchUntilRelease(GameTestHelper helper) {
        withPlayer(helper, "skill_drag", skills -> {
            skills.as(ModRoles.MORTICIAN_BODYMAKER);
            var body = TMMEntities.PLAYER_BODY.create(helper.getLevel());
            helper.assertTrue(body != null, "Missing body for drag skill");
            body.setPlayerUuid(skills.player.getUUID());
            body.setPos(skills.player.getEyePosition().add(skills.player.getViewVector(1.0F).scale(2)));
            try {
                helper.assertTrue(helper.getLevel().addFreshEntity(body), "Could not spawn body");
                skills.press("mortician_bodymaker_ability", true);
                skills.shift("mortician_bodymaker_toggle_mode", false);
                skills.press("mortician_bodymaker_ability", true);
                skills.shift("mortician_bodymaker_toggle_mode", true);
            } finally {
                body.discard();
            }
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "role_bugfixes_dec22")
    public void fakeKnifeReleaseSilentAndCandleOpeningSafeTimeWorks(GameTestHelper helper) {
        withTarget(helper, "bugfix_pair", (skills, target) -> {
            // 1) Fake knife releaseUsing must not emit stab/death sound
            var fakeKnife = new ItemStack(ModItems.FAKE_KNIFE);
            skills.as(ModRoles.JESTER);
            skills.player.setItemInHand(InteractionHand.MAIN_HAND, fakeKnife);
            skills.player.channel.runPendingTasks();
            skills.player.channel.flushOutbound();
            skills.player.channel.outboundMessages().clear();
            ModItems.FAKE_KNIFE.releaseUsing(fakeKnife, skills.player.level(), skills.player,
                    fakeKnife.getUseDuration(skills.player) - 20);
            skills.player.channel.runPendingTasks();
            skills.player.channel.flushOutbound();
            long stabSounds = skills.player.channel.outboundMessages().stream()
                    .filter(packet -> packet instanceof ClientboundSoundPacket sound
                            && sound.getSound().value() == TMMSounds.ITEM_KNIFE_STAB)
                    .count();
            helper.assertTrue(stabSounds == 0, "Fake knife releaseUsing emitted ITEM_KNIFE_STAB sound");

            // 2) CandleBearer during real opening safe time (SAFE_TIME + ambient SKILL_BANED) can mark living players,
            //    while real silence (non-ambient SKILL_BANED) must still block marking.
            skills.as(ModRoles.CANDLE_BEARER);
            var bearer = skills.player;
            var modeRuntime = skills.game.getModeRuntime();
            long previousSafeStart = modeRuntime.safeTimeStarted;
            try {
                modeRuntime.safeTimeStarted = helper.getLevel().getGameTime();
                bearer.removeAllEffects();
                bearer.addEffect(new MobEffectInstance(ModEffects.SAFE_TIME, 200, 0, true, false, false));
                bearer.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, 200, 0, true, false, false));
                var candle = CandleBearerPlayerComponent.KEY.get(bearer);
                helper.assertTrue(candle.candleLivingPlayer(target) && candle.isCandleLit(target.getUUID()),
                        "Opening safe time (SAFE_TIME + ambient SKILL_BANED) blocked CandleBearer living mark");

                bearer.removeAllEffects();
                bearer.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, 200, 0, false, true, true));
                candle.clear();
                helper.assertFalse(candle.candleLivingPlayer(target),
                        "Real silence SKILL_BANED failed to block CandleBearer living mark");
            } finally {
                modeRuntime.safeTimeStarted = previousSafeStart;
                bearer.removeAllEffects();
            }

            // 3) Initiate holding a knife gets authoritative Role View v2 instinct highlight for another Initiate
            skills.as(pro.fazeclan.river.stupid_express.constants.SERoles.INITIATE);
            skills.game.addRole(target, pro.fazeclan.river.stupid_express.constants.SERoles.INITIATE, false);
            skills.player.getInventory().clearContent();
            var visibility = io.wifi.starrailexpress.api.RoleVisibilityService.get(helper.getLevel());
            var beforeKnife = visibility.snapshot(skills.player);
            helper.assertTrue(beforeKnife.instinctColors().get(target.getUUID()) == null,
                    "Initiate without knife should not see instinct color for another Initiate");
            skills.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TMMItems.KNIFE));
            visibility.markInstinctDirty();
            var afterKnife = visibility.snapshot(skills.player);
            helper.assertTrue(Integer.valueOf(pro.fazeclan.river.stupid_express.constants.SERoles.INITIATE.color())
                            .equals(afterKnife.instinctColors().get(target.getUUID())),
                    "Initiate holding knife did not receive instinct highlight for another Initiate");

            // 4) Salted Fish lying down must not apply TURN_BANED
            skills.as(ModRoles.SALTED_FISH);
            skills.player.removeAllEffects();
            var fish = org.agmas.noellesroles.game.roles.innocence.salted_fish.SaltedFishPlayerComponent.KEY.get(skills.player);
            helper.assertTrue(fish.useSkill(skills.player), "Salted Fish failed to lay down");
            helper.assertFalse(skills.player.hasEffect(ModEffects.TURN_BANED),
                    "Salted Fish lying down applied TURN_BANED and locked camera rotation");
            fish.clear();

            // 5) Veteran passive grants ModItems.SP_KNIFE (not TMMItems.KNIFE)
            skills.as(ModRoles.VETERAN);
            skills.player.getInventory().clearContent();
            target.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.FAKE_KNIFE));
            target.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.FAKE_KNIFE));
            skills.player.setPos(helper.absolutePos(new BlockPos(2, 10, 2)).getCenter());
            target.setPos(skills.player.position().add(2, 0, 0));
            skills.player.tickCount = 10;
            org.agmas.noellesroles.game.roles.innocence.veteran.VeteranKnifeHandler.tick(skills.player);
            helper.assertTrue(SREItemUtils.countItem(skills.player, ModItems.SP_KNIFE) == 0,
                    "a fake knife in either hand triggered the Veteran passive");
            target.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TMMItems.KNIFE));
            skills.player.tickCount = 20;
            org.agmas.noellesroles.game.roles.innocence.veteran.VeteranKnifeHandler.tick(skills.player);
            helper.assertTrue(SREItemUtils.countItem(skills.player, ModItems.SP_KNIFE) == 1
                            && SREItemUtils.countItem(skills.player, TMMItems.KNIFE) == 0,
                    "Veteran passive did not grant ModItems.SP_KNIFE");

            // 6) GrenadeItem#addGrenadeCooldown converts grenadeCooldown seconds to ticks (* 20)
            skills.player.getCooldowns().removeCooldown(TMMItems.GRENADE);
            skills.player.getCooldowns().removeCooldown(TMMItems.STICKY_GRENADE);
            skills.player.getCooldowns().removeCooldown(TMMItems.TIMED_GRENADE);
            io.wifi.starrailexpress.content.item.GrenadeItem.addGrenadeCooldown(skills.player);
            var grenades = java.util.List.of(TMMItems.GRENADE, TMMItems.STICKY_GRENADE, TMMItems.TIMED_GRENADE);
            var tracker = skills.player.getCooldowns();
            for (int t = 0; t < 599; t++) tracker.tick();
            helper.assertTrue(grenades.stream().allMatch(tracker::isOnCooldown), "grenade cooldown ended early");
            tracker.tick();
            helper.assertTrue(grenades.stream().noneMatch(tracker::isOnCooldown), "grenades still blocked after 30s");
            var grenade = ShopContent.getShopEntries(ModRoles.CLEANER_ID).stream()
                    .filter(e -> e.stack().is(TMMItems.GRENADE)).findFirst().orElseThrow();
            helper.assertTrue(SREPlayerShopComponent.resolvePurchaseCooldownTicks(grenade) == 600,
                    "grenade shop cooldown must be 30s");
            helper.assertTrue(GameConstants.ITEM_COOLDOWNS.get(TMMItems.PSYCHO_MODE) == 4600,
                    "shared psycho cooldown must be 230s");
            helper.assertTrue(io.wifi.starrailexpress.SREConfig.instance().psychoGlobalCooldown == 15,
                    "shared psycho global cooldown must be 15s");
            helper.assertTrue(GameConstants.getBlackoutCooldownGlobal() == 1400,
                    "shared blackout global cooldown must be 70s");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "role_bugfixes_dec22")
    public void hoanMeirinRoleRemovalDoesNotWipeLooseEndShield(GameTestHelper helper) {
        withPlayer(helper, "meirin_shield", skills -> {
            var armor = SREArmorPlayerComponent.KEY.get(skills.player);
            armor.clear();
            // 1) Assign Hoan Meirin via real changeRole so ModdedRoleAssigned -> HoanMeirinRoleData.init() runs
            pro.fazeclan.river.stupid_express.utils.StupidRoleUtils.changeRole(
                    skills.player, org.agmas.noellesroles.role.touhou.RedHouseRoles.HOAN_MEIRIN, false, false);
            helper.assertTrue(armor.getArmor() == 1, "Hoan Meirin did not start with 1 shield: " + armor.getArmor());

            // External shield (e.g. Bartender) must survive role removal when HoanMeirinRoleData.clear() runs
            armor.addArmor(1);
            pro.fazeclan.river.stupid_express.utils.StupidRoleUtils.changeRole(
                    skills.player, TMMRoles.CIVILIAN, false, false);
            helper.assertTrue(armor.getArmor() == 1, "HoanMeirinRoleData.clear() wiped external armor: " + armor.getArmor());

            // 2) Re-assign Hoan Meirin and run real RefugeeComponent.serverTick() -> reviveLooseEnd()
            armor.clear();
            pro.fazeclan.river.stupid_express.utils.StupidRoleUtils.changeRole(
                    skills.player, org.agmas.noellesroles.role.touhou.RedHouseRoles.HOAN_MEIRIN, false, false);
            helper.assertTrue(armor.getArmor() == 1, "Hoan Meirin did not re-init shield");

            var areas = io.wifi.starrailexpress.cca.AreasWorldComponent.KEY.get(helper.getLevel());
            var roomPos = helper.absolutePos(new BlockPos(2, 10, 2)).getCenter();
            areas.setRoomPosition(1, roomPos);
            GameUtils.roomToPlayer.put(skills.player.getUUID(), 1);
            skills.player.setGameMode(GameType.SPECTATOR);

            var refugee = pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent.KEY.get(helper.getLevel());
            refugee.clear();
            try {
                var tag = new net.minecraft.nbt.CompoundTag();
                var list = new net.minecraft.nbt.ListTag();
                var item = new net.minecraft.nbt.CompoundTag();
                item.putUUID("uuid", skills.player.getUUID());
                item.putLong("revival_time", helper.getLevel().getGameTime());
                item.putBoolean("is_revive", false);
                list.add(item);
                tag.put("pending_revivals", list);
                refugee.readFromSyncNbt(tag, helper.getLevel().registryAccess());
                refugee.serverTick();
                helper.assertTrue(skills.game.isRole(skills.player, TMMRoles.LOOSE_END),
                        "Refugee revival did not convert Hoan Meirin into LOOSE_END");
                helper.assertTrue(armor.getArmor() >= 1,
                        "Hoan Meirin with Refugee lost Loose End shield after revive: armor=" + armor.getArmor());
            } finally {
                refugee.clear();
                GameUtils.roomToPlayer.remove(skills.player.getUUID());
            }
        });
    }

    private static java.util.List<ClientboundSoundPacket> drainConduitSounds(TestPlayer player) {
        player.channel.runPendingTasks();
        player.channel.flushOutbound();
        var list = player.channel.outboundMessages().stream()
                .filter(packet -> packet instanceof ClientboundSoundPacket sound
                        && sound.getSound().value() == net.minecraft.sounds.SoundEvents.CONDUIT_ATTACK_TARGET)
                .map(ClientboundSoundPacket.class::cast)
                .toList();
        player.channel.outboundMessages().clear();
        return list;
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "initiate_refugee")
    public void initiateKillDuringRefugeeDoesNotPromote(GameTestHelper helper) {
        withTarget(helper, "init_refugee", (skills, victim) -> {
            var game = skills.game;
            var refugee = RefugeeComponent.KEY.get(helper.getLevel());
            boolean previous = refugee.isAnyRevivals;
            try {
                skills.as(SERoles.INITIATE);
                game.addRole(victim, SERoles.INITIATE, false);
                refugee.isAnyRevivals = true;
                game.disableSkillsAndSync();
                drainConduitSounds(skills.player);
                GameUtils.killPlayer(victim, false, skills.player, GameConstants.DeathReasons.KNIFE);
                helper.assertTrue(victim.isSpectator() && game.isRole(victim, SERoles.INITIATE)
                                && game.isRole(skills.player, SERoles.INITIATE),
                        "During Refugee the kill must stand without changing either Initiate's role");
                helper.assertTrue(drainConduitSounds(skills.player).isEmpty(), "Unexpected promotion sound");
            } finally {
                refugee.isAnyRevivals = previous;
            }
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "voodoo_concussion")
    public void explicitConcussionConsumesVoodooWithoutKiller(GameTestHelper helper) {
        withTarget(helper, "voodoo_down", (skills, target) -> {
            var config = NoellesRolesConfig.HANDLER.instance();
            boolean previous = config.voodooNonKillerDeaths;
            try {
                config.voodooNonKillerDeaths = false;
                skills.as(ModRoles.VOODOO);
                var binding = VoodooPlayerComponent.KEY.getOrCreate(skills.player);
                binding.setTarget(target.getUUID());
                VoodooDeathHandler.triggerBoundKill(skills.player, null);
                helper.assertTrue(target.isSpectator() && skills.player.getUUID().equals(binding.target),
                        "A confirmed Concussion must consume the binding even with no attacker");
                target.setGameMode(GameType.ADVENTURE);
                VoodooDeathHandler.triggerBoundKill(skills.player, null);
                helper.assertFalse(target.isSpectator(), "Consumed binding fired twice");
            } finally {
                config.voodooNonKillerDeaths = previous;
            }
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "voodoo_natural")
    public void naturalDeathStillHonorsVoodooConfig(GameTestHelper helper) {
        withTarget(helper, "voodoo_natural", (skills, target) -> {
            var config = NoellesRolesConfig.HANDLER.instance();
            boolean previous = config.voodooNonKillerDeaths;
            try {
                config.voodooNonKillerDeaths = false;
                skills.as(ModRoles.VOODOO);
                VoodooPlayerComponent.KEY.getOrCreate(skills.player).setTarget(target.getUUID());
                GameUtils.killPlayer(skills.player, false, null, GameConstants.DeathReasons.DEATH_IN_DARKNESS);
                helper.assertTrue(skills.player.isSpectator() && !target.isSpectator(),
                        "Natural death without Concussion must respect voodooNonKillerDeaths=false");
            } finally {
                config.voodooNonKillerDeaths = previous;
            }
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "role_bugfixes_dec25")
    public void initiateDeathTransformBroadcastsGlobalSound(GameTestHelper helper) {
        try (var initB = new TestPlayer(helper.getLevel(), "init_b");
             var thirdParty = new TestPlayer(helper.getLevel(), "init_third");
             var farObserver = new TestPlayer(helper.getLevel(), "init_far")) {
            withPlayer(helper, "init_a", skills -> {
                var initA = skills.player;
                var game = skills.game;
                try {
                    // Place farObserver 150 blocks away (well beyond legacy 80-block radius)
                    farObserver.teleportTo(initA.getX() + 150.0, initA.getY(), initA.getZ());
                    initB.teleportTo(initA.getX(), initA.getY(), initA.getZ());
                    thirdParty.teleportTo(initA.getX(), initA.getY(), initA.getZ());

                    // 1) Third-party kills Initiate A -> surviving Initiate B transforms; far spectator hears global sound once
                    initA.setGameMode(GameType.ADVENTURE);
                    initB.setGameMode(GameType.ADVENTURE);
                    thirdParty.setGameMode(GameType.ADVENTURE);
                    farObserver.setGameMode(GameType.SPECTATOR);
                    game.addRole(initA, pro.fazeclan.river.stupid_express.constants.SERoles.INITIATE, false);
                    game.addRole(initB, pro.fazeclan.river.stupid_express.constants.SERoles.INITIATE, false);
                    game.addRole(thirdParty, TMMRoles.KILLER, false);
                    game.addRole(farObserver, TMMRoles.CIVILIAN, false);
                    drainConduitSounds(farObserver);
                    drainConduitSounds(initB);

                    GameUtils.killPlayer(initA, false, thirdParty, GameConstants.DeathReasons.KNIFE);
                    helper.assertFalse(game.isRole(initB, pro.fazeclan.river.stupid_express.constants.SERoles.INITIATE),
                            "Surviving Initiate B did not transform when Initiate A was killed by third party");
                    var farSounds1 = drainConduitSounds(farObserver);
                    var bSounds1 = drainConduitSounds(initB);
                    helper.assertTrue(farSounds1.size() == 1,
                            "Far observer expected 1 global initiate sound on third-party kill, got " + farSounds1.size());
                    helper.assertTrue(bSounds1.size() == 1,
                            "Transformed Initiate B expected 1 global initiate sound, got " + bSounds1.size());
                    var pkt1 = farSounds1.getFirst();
                    helper.assertTrue(farObserver.position().distanceToSqr(pkt1.getX(), pkt1.getY(), pkt1.getZ()) <= 1.0,
                            "Global initiate sound must play at recipient position without distance attenuation");
                    helper.assertTrue(pkt1.getVolume() == 1.0F && pkt1.getSource() == net.minecraft.sounds.SoundSource.MASTER,
                            "Global initiate sound must use MASTER source with 1.0F volume");

                    // 2) Initiate B kills Initiate A -> Initiate B promotes to killer; far living player hears global sound once
                    initA.setGameMode(GameType.ADVENTURE);
                    initB.setGameMode(GameType.ADVENTURE);
                    farObserver.setGameMode(GameType.ADVENTURE);
                    game.addRole(initA, pro.fazeclan.river.stupid_express.constants.SERoles.INITIATE, false);
                    game.addRole(initB, pro.fazeclan.river.stupid_express.constants.SERoles.INITIATE, false);
                    drainConduitSounds(farObserver);
                    drainConduitSounds(initB);

                    GameUtils.killPlayer(initA, false, initB, GameConstants.DeathReasons.KNIFE);
                    var newRoleB = game.getRole(initB);
                    helper.assertTrue(newRoleB != null && newRoleB.canUseKiller(),
                            "Initiate B did not promote to killer role after killing Initiate A");
                    var farSounds2 = drainConduitSounds(farObserver);
                    var bSounds2 = drainConduitSounds(initB);
                    helper.assertTrue(farSounds2.size() == 1,
                            "Far observer expected 1 global initiate sound on initiate-kills-initiate, got " + farSounds2.size());
                    helper.assertTrue(bSounds2.size() == 1,
                            "Promoted Initiate B expected 1 global initiate sound, got " + bSounds2.size());

                    // 3) Initiate A kills non-Initiate -> Initiate A dies (failed_initiation), Initiate B becomes Amnesiac,
                    //    far observer hears exactly 1 global sound (no duplicate from reentrant death event)
                    initA.setGameMode(GameType.ADVENTURE);
                    initB.setGameMode(GameType.ADVENTURE);
                    thirdParty.setGameMode(GameType.ADVENTURE);
                    farObserver.setGameMode(GameType.ADVENTURE);
                    game.addRole(initA, pro.fazeclan.river.stupid_express.constants.SERoles.INITIATE, false);
                    game.addRole(initB, pro.fazeclan.river.stupid_express.constants.SERoles.INITIATE, false);
                    game.addRole(thirdParty, TMMRoles.CIVILIAN, false);
                    drainConduitSounds(farObserver);
                    drainConduitSounds(initB);

                    GameUtils.killPlayer(thirdParty, false, initA, GameConstants.DeathReasons.KNIFE);
                    helper.assertFalse(GameUtils.isPlayerAliveAndSurvival(initA),
                            "Initiate A should die after killing a non-Initiate");
                    helper.assertTrue(game.isRole(initB, pro.fazeclan.river.stupid_express.constants.SERoles.AMNESIAC),
                            "Surviving Initiate B should convert to Amnesiac after Initiate A failed initiation");
                    var farSounds3 = drainConduitSounds(farObserver);
                    helper.assertTrue(farSounds3.size() == 1,
                            "Far observer expected exactly 1 global initiate sound on wrong kill, got " + farSounds3.size());
                } finally {
                    game.removeRole(initB);
                    game.removeRole(thirdParty);
                    game.removeRole(farObserver);
                }
            });
        }
    }
}
