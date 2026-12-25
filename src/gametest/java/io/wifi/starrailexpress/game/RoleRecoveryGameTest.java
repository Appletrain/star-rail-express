package io.wifi.starrailexpress.game;

import com.mojang.authlib.GameProfile;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent.GameStatus;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.game.LifecycleGameTest.TestPlayer;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.noellesroles.game.roles.innocence.boxer.BoxerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.broadcaster.BroadcasterPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.voodoo.VoodooPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.mercenary.MercenaryPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.puppeteer.PuppeteerPlayerComponent;
import org.agmas.noellesroles.init.RoleInitialItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.PlayerStatsBeforeRefugee;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import pro.fazeclan.river.stupid_express.role.necromancer.cca.NecromancerComponent;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

public final class RoleRecoveryGameTest implements FabricGameTest, ModInitializer {
    private static int assignments;
    private static int itemGrants;

    @Override public void onInitialize() {
        ModdedRoleAssigned.EVENT.register((player, role) -> {
            if (player instanceof TestPlayer) assignments++;
        });
    }

    private static SRERole assign(TestPlayer player, GameTestHelper helper) {
        var role = new NormalRole(SRE.id("recovery_probe"), 0, true, false, SRERole.MoodType.REAL, 100, true) {
            @Override public List<ItemStack> getDefaultItems() {
                itemGrants++;
                return List.of(Items.APPLE.getDefaultInstance());
            }
            @Override public void onInit(MinecraftServer server, ServerPlayer actor) {
                var ability = SREAbilityPlayerComponent.KEY.get(actor);
                ability.cooldown = 140;
                ability.setCharges(5);
            }
        };
        role.setInitialCoinCount(43).setRoleData(SimpleRoleData::new);
        SREGameWorldComponent.KEY.get(player.level()).addRole(player, role, false);
        int before = assignments;
        int previousGrants = itemGrants;
        ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, role);
        var shop = SREPlayerShopComponent.KEY.get(player);
        var ability = SREAbilityPlayerComponent.KEY.get(player);
        helper.assertTrue(assignments == before + 1 && itemGrants == previousGrants + 1
                && shop.balance == 43 && RoleData.getNullable(player) != null
                && player.getInventory().countItem(Items.APPLE) == 1, "Missing initial assignment");
        helper.assertTrue(ability.cooldown == 140 && ability.charges == 5 && ability.maxCharges == 5,
                "Role cooldown or charge limit overwritten during assignment");
        shop.setBalance(17);
        ability.cooldown = 81;
        ability.charges = 2;
        return role;
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void roleSpecificDefaultsOnTransfer(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        try (var player = new TestPlayer(world, "role_defaults")) {
            game.setGameStatus(GameStatus.ACTIVE);
            assign(player, helper);
            var ability = SREAbilityPlayerComponent.KEY.get(player);
            int before = assignments;
            RoleUtils.changeRole(player, ModRoles.VOODOO, false, false, true);
            var voodoo = VoodooPlayerComponent.KEY.getNullable(player);
            helper.assertTrue(voodoo != null && player.getUUID().equals(voodoo.target)
                    && ability.cooldown == 100 * 20 && ability.charges == -1 && ability.maxCharges == -1,
                    "Voodoo failed to initialize its target and cooldown or inherited charges");
            RoleUtils.changeRole(player, ModRoles.EXAMPLER, false, false, true);
            helper.assertTrue(VoodooPlayerComponent.KEY.getNullable(player) == null
                    && ability.cooldown == 0 && ability.status == 0, "Exampler inherited the previous role state");
            RoleUtils.changeRole(player, ModRoles.BROADCASTER, false, false, true);
            var broadcaster = BroadcasterPlayerComponent.KEY.getNullable(player);
            helper.assertTrue(broadcaster != null && broadcaster.remainingUses == BroadcasterPlayerComponent.MAX_USES
                    && ability.cooldown == 0 && ability.status == -1 && SREPlayerShopComponent.KEY.get(player).balance == 200
                    && assignments == before + 3, "Broadcaster defaults or transfer count incorrect");
        } finally {
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void puppeteerRetainsProgressAcrossTemporaryRole(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var fighterInits = new AtomicInteger();
        var fighterClears = new AtomicInteger();
        BoxerPlayerComponent.KEY.bindFactory(owner -> new BoxerPlayerComponent(owner) {
            @Override public void init() {
                super.init();
                fighterInits.incrementAndGet();
            }
            @Override public void clear() {
                fighterClears.incrementAndGet();
                super.clear();
            }
        });
        try (var player = new TestPlayer(world, "puppet_transfer")) {
            game.setGameStatus(GameStatus.ACTIVE);
            RoleUtils.changeRole(player, ModRoles.PUPPETEER, false, false, false);
            var puppeteer = PuppeteerPlayerComponent.KEY.getNullable(player);
            helper.assertTrue(puppeteer != null && puppeteer.isActivePuppeteer(), "Missing manual initialization");
            puppeteer.collectedBodies = 3;
            puppeteer.isControllingPuppet = true;
            puppeteer.puppetRole = ModRoles.FIGHTER;
            puppeteer.originalPosition = player.position();
            RoleUtils.changeRole(player, ModRoles.FIGHTER, false, false, false);
            var fighter = BoxerPlayerComponent.KEY.getNullable(player);
            helper.assertTrue(fighter != null && fighter.cooldown == BoxerPlayerComponent.INITIAL_COOLDOWN
                    && fighterInits.get() == 1, "Fighter initialization count " + fighterInits.get());
            puppeteer.returnToBody(false);
            helper.assertTrue(game.getRole(player) == ModRoles.PUPPETEER && fighterClears.get() == 1
                    && BoxerPlayerComponent.KEY.getNullable(player) == null
                    && PuppeteerPlayerComponent.KEY.getNullable(player) == puppeteer
                    && puppeteer.isActivePuppeteer() && puppeteer.collectedBodies == 3 && puppeteer.abilityCooldown > 0,
                    "Returning to the original role retained the fighter or reset manual progress");
        } finally {
            BoxerPlayerComponent.KEY.bindFactory(BoxerPlayerComponent::new);
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void sameRoleRevival(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        try (var player = new TestPlayer(world, "revive_probe")) {
            game.setGameStatus(GameStatus.ACTIVE);
            var role = assign(player, helper);
            var data = RoleData.getNullable(player);
            int before = assignments;
            player.setGameMode(GameType.SPECTATOR);
            GameUtils.revivePlayer(player, player.getX(), player.getY(), player.getZ());
            helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE
                    && game.getRole(player) == role && RoleData.getNullable(player) == data, "Revival lost the original role");
            var ability = SREAbilityPlayerComponent.KEY.get(player);
            helper.assertTrue(assignments == before && player.getInventory().countItem(Items.APPLE) == 1
                    && SREPlayerShopComponent.KEY.get(player).balance == 17 && ability.cooldown == 81
                    && ability.charges == 2 && ability.maxCharges == 5,
                    "Revival replayed assignment or reset existing progress");
        } finally {
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void revivalWithRoleChange(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previousMode = game.gameMode;
        boolean previousSkills = game.isSkillAvailable;
        var revivals = NecromancerComponent.KEY.get(world);
        var previousItems = RoleInitialItems.INITIAL_ITEMS_MAP.put(TMMRoles.KILLER, List.of(Items.CARROT::getDefaultInstance));
        try (var caster = new TestPlayer(world, "revive_caster"); var player = new TestPlayer(world, "revive_target")) {
            game.gameMode = SREGameModes.MURDER;
            game.setGameStatus(GameStatus.ACTIVE);
            game.isSkillAvailable = true;
            game.addRole(caster, SERoles.NECROMANCER, false);
            caster.setGameMode(GameType.ADVENTURE);
            SREAbilityPlayerComponent.KEY.get(caster).setCooldown(0);
            revivals.reset();
            revivals.increaseAvailableRevives();
            assign(player, helper);
            player.setGameMode(GameType.SPECTATOR);
            var body = TMMEntities.PLAYER_BODY.create(world);
            helper.assertTrue(body != null, "No body for revival");
            body.setPlayerUuid(player.getUUID());
            body.setPos(player.position());
            int before = assignments;
            var result = UseEntityCallback.EVENT.invoker().interact(caster, world, InteractionHand.MAIN_HAND, body, null);
            helper.assertTrue(result == InteractionResult.CONSUME && body.isRemoved() && revivals.getAvailableRevives() == 0
                    && revivals.hasRevived(player.getUUID()) && player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE,
                    "Revival interaction not completed");
            helper.assertTrue(game.getRole(player) == TMMRoles.KILLER && assignments == before + 1
                    && RoleData.getNullable(player) == null && player.getInventory().countItem(Items.APPLE) == 0
                    && player.getInventory().countItem(Items.CARROT) == 1 && SREPlayerShopComponent.KEY.get(player).balance == 200,
                    "Role-changing revival missed or repeated the new assignment");
            var ability = SREAbilityPlayerComponent.KEY.get(player);
            helper.assertTrue(ability.cooldown == 0 && ability.charges == -1 && ability.maxCharges == -1,
                    "Role-changing revival retained the previous cooldown or charges");
            game.setGameStatus(GameStatus.INACTIVE);
        } finally {
            if (previousItems == null) RoleInitialItems.INITIAL_ITEMS_MAP.remove(TMMRoles.KILLER);
            else RoleInitialItems.INITIAL_ITEMS_MAP.put(TMMRoles.KILLER, previousItems);
            revivals.reset();
            game.gameMode = previousMode;
            game.isSkillAvailable = previousSkills;
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void sameUuidRejoin(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var profile = new GameProfile(UUID.randomUUID(), "rejoin_probe");
        try (var first = new TestPlayer(world, CommonListenerCookie.createInitial(profile, false))) {
            game.setGameStatus(GameStatus.ACTIVE);
            var role = assign(first, helper);
            int before = assignments;
            int grants = itemGrants;
            first.connection.onDisconnect(new DisconnectionDetails(Component.literal("rejoin")));
            helper.assertTrue(world.getServer().getPlayerList().getPlayer(profile.getId()) == null, "Still connected");
            try (var next = new TestPlayer(world, CommonListenerCookie.createInitial(profile, false))) {
                helper.assertTrue(world.getServer().getPlayerList().getPlayer(profile.getId()) == next
                        && game.getRole(next) == role && next.isSpectator(), "Rejoin lost the roster or spectator policy");
                var ability = SREAbilityPlayerComponent.KEY.get(next);
                helper.assertTrue(assignments == before && itemGrants == grants && next.getInventory().countItem(Items.APPLE) == 0,
                        "Spectator rejoin bypassed inventory cleanup or repeated initial rewards");
                helper.assertTrue(SREPlayerShopComponent.KEY.get(next).balance == 0 && ability.cooldown == 100
                        && ability.charges == -1 && ability.maxCharges == -1 && RoleData.getNullable(next) == null,
                        "Transient player components were initialized as a new assignment");
            }
        } finally {
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void roleMappingAndSnapshotRecovery(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var roles = SRERoleWorldComponent.KEY.get(world);
        var registries = world.registryAccess();
        int previousCount = game.getStartingPlayerCount();
        var mercenaryInits = new AtomicInteger();
        MercenaryPlayerComponent.KEY.bindFactory(owner -> new MercenaryPlayerComponent(owner) {
            @Override public void init() {
                super.init();
                mercenaryInits.incrementAndGet();
            }
        });
        try (var player = new TestPlayer(world, "restore_probe")) {
            game.setGameStatus(GameStatus.ACTIVE);
            game.setStartingPlayerCount(20);
            game.addRole(player, ModRoles.MERCENARY, false);
            int before = assignments;
            ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, ModRoles.MERCENARY);
            var contract = MercenaryPlayerComponent.KEY.getNullable(player);
            helper.assertTrue(assignments == before + 1 && mercenaryInits.get() == 1
                    && contract != null && contract.requiredContractKills == 3
                    && SREArmorPlayerComponent.KEY.get(player).getArmor() == 2
                    && player.getInventory().countItem(TMMItems.REVOLVER) == 1,
                    "Mercenary initial rewards, threshold or initialization count incorrect: " + mercenaryInits.get());
            contract.contractKillCount = 2;
            contract.contractCooldown = 137;
            var host = SRERoleDataPlayerComponent.KEY.get(player);
            var snapshot = host.captureServerSnapshot(registries);
            var saved = new CompoundTag();
            roles.writeToNbt(saved, registries);
            var ability = SREAbilityPlayerComponent.KEY.get(player);
            ability.cooldown = 59;
            ability.charges = 4;
            SREPlayerShopComponent.KEY.get(player).setBalance(29);
            game.clearRoleMap(false);
            host.clear();
            helper.assertTrue(game.getRole(player) == null && MercenaryPlayerComponent.KEY.getNullable(player) == null,
                    "Recovery fixture retained the old state");
            roles.readFromNbt(saved, registries);
            helper.assertTrue(game.getRole(player) == ModRoles.MERCENARY && MercenaryPlayerComponent.KEY.getNullable(player) == null,
                    "World NBT must restore the mapping, not allocate a slot");
            host.restoreServerSnapshot(snapshot, registries);
            var restored = MercenaryPlayerComponent.KEY.getNullable(player);
            helper.assertTrue(restored != null && restored != contract && restored.contractKillCount == 2
                    && restored.contractCooldown == 137 && host.playerRole == ModRoles.MERCENARY, "Snapshot lost role progress");
            helper.assertTrue(assignments == before + 1 && mercenaryInits.get() == 1
                    && player.getInventory().countItem(TMMItems.REVOLVER) == 1 && ability.cooldown == 59 && ability.charges == 4
                    && SREPlayerShopComponent.KEY.get(player).balance == 29, "Recovery replayed assignment or reset progress");
        } finally {
            MercenaryPlayerComponent.KEY.bindFactory(MercenaryPlayerComponent::new);
            game.setStartingPlayerCount(previousCount);
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE)
    public void voodooDeathKeepsSentinelAndRollbackRestoresBoundTarget(GameTestHelper helper) {
        var world = helper.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previousMode = game.gameMode;
        try (var voodooPlayer = new TestPlayer(world, "voodoo_actor");
             var boundVictim = new TestPlayer(world, "voodoo_bound");
             var killer = new TestPlayer(world, "voodoo_killer")) {
            game.gameMode = SREGameModes.MURDER;
            game.setGameStatus(GameStatus.ACTIVE);
            voodooPlayer.setGameMode(GameType.ADVENTURE);
            boundVictim.setGameMode(GameType.ADVENTURE);
            killer.setGameMode(GameType.ADVENTURE);
            RoleUtils.changeRole(voodooPlayer, ModRoles.VOODOO, false, false, true);
            game.addRole(boundVictim, TMMRoles.CIVILIAN, false);
            game.addRole(killer, TMMRoles.KILLER, false);

            var voodooComp = VoodooPlayerComponent.KEY.getNullable(voodooPlayer);
            helper.assertTrue(voodooComp != null && voodooPlayer.getUUID().equals(voodooComp.target),
                    "Voodoo must initialize target to self sentinel");

            // Unbound death keeps self sentinel instead of null.
            GameUtils.killPlayer(voodooPlayer, false, killer, GameConstants.DeathReasons.KNIFE);
            helper.assertTrue(voodooPlayer.isSpectator() && voodooPlayer.getUUID().equals(voodooComp.target),
                    "Unbound voodoo death cleared target to null");

            // Revive, bind a distinct target, capture rollback snapshot, die, and verify rollback restores binding.
            GameUtils.revivePlayer(voodooPlayer, voodooPlayer.getX(), voodooPlayer.getY(), voodooPlayer.getZ());
            voodooComp.setTarget(boundVictim.getUUID());
            var snapshot = PlayerStatsBeforeRefugee.SaveFromPlayer(voodooPlayer, true);

            GameUtils.killPlayer(voodooPlayer, false, killer, GameConstants.DeathReasons.KNIFE);
            helper.assertTrue(voodooPlayer.isSpectator() && boundVictim.isSpectator(),
                    "Bound voodoo death did not eliminate both voodoo and bound victim");
            helper.assertTrue(voodooPlayer.getUUID().equals(voodooComp.target),
                    "Bound voodoo death left stale target or null instead of self sentinel");

            PlayerStatsBeforeRefugee.LoadToPlayer(
                    voodooPlayer,
                    snapshot,
                    ModRoles.VOODOO,
                    RefugeeComponent.KEY.get(world),
                    WorldModifierComponent.KEY.get(world));
            helper.assertTrue(voodooPlayer.gameMode.getGameModeForPlayer() == GameType.ADVENTURE
                    && boundVictim.getUUID().equals(voodooComp.target),
                    "Rollback did not restore voodoo's pre-window bound target");
        } finally {
            game.gameMode = previousMode;
            game.clearRoleMap(false);
            game.setGameStatus(GameStatus.INACTIVE);
        }
        helper.succeed();
    }
}
