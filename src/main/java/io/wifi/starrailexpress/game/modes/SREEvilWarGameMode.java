// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game.modes;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.GameMode;
import io.wifi.starrailexpress.api.SREGameModes;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameRoundEndComponent;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameLifecycleManager;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.network.original.AnnounceWelcomePayload;
import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import io.wifi.starrailexpress.util.ItemComponentUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentPool;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.item.TimeStopClock;
import org.agmas.noellesroles.game.roles.killer.blood_feudist.BloodFeudistPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.imitator.ImitatorPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.imitator.ImitatorSkillRegistry;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.trapper.TrapperPlayerComponent;
import org.agmas.noellesroles.init.HSRConstants;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.ToggleInsaneSkillC2SPacket;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.role.necromancer.cca.NecromancerComponent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class SREEvilWarGameMode extends GameMode {
    private static final ResourceLocation TINY_SCALE_MODIFIER_ID = ResourceLocation.fromNamespaceAndPath("starrailexpress", "evil_war_super_loose_end_scale");
    private static final AttributeModifier TINY_SCALE_MODIFIER = new AttributeModifier(
            TINY_SCALE_MODIFIER_ID, -0.5D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final Set<String> EVIL_WAR_TIP_ROLES = Set.of(
            "super_loose_end", "remilia", "imitator", "trapper", "bandit", "traitor",
            "conspirator", "dio", "cleaner", "delayer", "executioner", "bomber",
            "necromancer", "cat_necromancer", "blood_feudist", "avaricious",
            "party_killer", "ninja", "poisoner", "creeper", "stalker", "insane_killer");
    private static boolean deathHookRegistered = false;

    private long matchStartTick = 0L;
    private final Map<UUID, Integer> poisonousPillHoldTicks = new HashMap<>();
    private final Map<UUID, Boolean> poisonousPillDamaged = new HashMap<>();

    public SREEvilWarGameMode(ResourceLocation identifier) {
        super(identifier, SREConfig.instance().defaultStartTimeForMurder, 2);
        registerDeathHookOnce();
    }

    private static synchronized void registerDeathHookOnce() {
        if (deathHookRegistered) {
            return;
        }
        deathHookRegistered = true;
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (!(victim instanceof ServerPlayer sp) || !(sp.level() instanceof ServerLevel serverLevel)) {
                return;
            }
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
            if (!gameWorld.isRunning() || gameWorld.getGameMode() != SREGameModes.EVIL_WAR) {
                return;
            }
            if (gameWorld.isRole(sp, RedHouseRoles.REMILIA)) {
                for (ServerPlayer nearby : serverLevel.players()) {
                    if (nearby == sp || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(nearby)) {
                        continue;
                    }
                    if (!gameWorld.isRole(nearby, SpecialGameModeRoles.SUPER_LOOSE_END)
                            && nearby.distanceToSqr(sp) <= 144.0D) {
                        SREArmorPlayerComponent.KEY.get(nearby).addArmor();
                        nearby.displayClientMessage(
                                Component.literal("获得蕾米莉亚亡语护盾 +1").withStyle(ChatFormatting.LIGHT_PURPLE), true);
                    }
                }
            }
        });
    }

    public static SRERole pickRandomEvilWarKillerRole(ServerLevel serverWorld) {
        RoleAssignmentPool killerPool = createEvilWarKillerPool();
        List<SRERole> picked = killerPool.selectRoles(1);
        if (!picked.isEmpty()) {
            return picked.getFirst();
        }
        return TMMRoles.KILLER;
    }

    private static RoleAssignmentPool createEvilWarKillerPool() {
        return RoleAssignmentPool.create("EvilWarKiller",
                role -> !Harpymodloader.VANNILA_ROLES.contains(role)
                        && !role.isOtherModeRole()
                        && !role.isNeutrals()
                        && !role.isNeutralForKiller()
                        && role.canUseKiller()
                        && !role.isInnocent()
                        && role != TMMRoles.CIVILIAN);
    }

    @Override
    public boolean shouldRecordPlayerStats() {
        return true;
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

        this.matchStartTick = serverWorld.getGameTime();
        this.poisonousPillHoldTicks.clear();
        this.poisonousPillDamaged.clear();

        int groupSize = Math.max(2, SREConfig.instance().evilWarKillGroupNumber);
        int superLooseEndCount = Math.max(1, players.size() / groupSize);
        if (players.size() >= 2) {
            superLooseEndCount = Math.min(players.size() - 1, superLooseEndCount);
        }
        int killerCount = Math.max(0, players.size() - superLooseEndCount);

        RoleAssignmentPool killerPool = createEvilWarKillerPool();
        killerPool.setIgnoreRoleOccupiedCount(true);
        List<SRERole> selectedKillers = new ArrayList<>(killerPool.selectRoles(killerCount));
        while (selectedKillers.size() < killerCount) {
            selectedKillers.add(TMMRoles.KILLER);
        }

        List<ServerPlayer> shuffledPlayers = new ArrayList<>(players);
        Collections.shuffle(shuffledPlayers, new java.util.Random(serverWorld.random.nextLong()));

        for (int i = 0; i < shuffledPlayers.size(); i++) {
            ServerPlayer player = shuffledPlayers.get(i);
            SRERole role = i < superLooseEndCount
                    ? SpecialGameModeRoles.SUPER_LOOSE_END
                    : selectedKillers.get(i - superLooseEndCount);
            gameWorldComponent.addRole(player, role, false);
            SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
            if (shop.balance < GameConstants.getMoneyStart()) {
                shop.initializeBalance(GameConstants.getMoneyStart());
            }
        }
        gameWorldComponent.syncRoles();

        for (ServerPlayer player : players) {
            SRERole role = gameWorldComponent.getRole(player);
            ServerPlayNetworking.send(player, new AnnounceWelcomePayload(
                    role.identifier().toString(), killerCount, superLooseEndCount));
            ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, role);
            if (!current.getAsBoolean()) return;
            applyInitialEvilWarAdjustments(serverWorld, player, role);
        }
    }

    @Override
    public void finalizeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        clearEvilWarAttributes(serverWorld);
        resetServerState();
        super.finalizeGame(serverWorld, gameWorldComponent);
    }

    @Override
    public void resetServerState() {
        super.resetServerState();
        matchStartTick = 0L;
        poisonousPillHoldTicks.clear();
        poisonousPillDamaged.clear();
    }

    @Override
    public void stopGame(ServerLevel world) {
        clearEvilWarAttributes(world);
        super.stopGame(world);
    }

    private static void clearEvilWarAttributes(ServerLevel serverWorld) {
        for (ServerPlayer player : serverWorld.players()) {
            AttributeInstance scale = player.getAttribute(Attributes.SCALE);
            if (scale != null) {
                scale.removeModifier(TINY_SCALE_MODIFIER_ID);
            }
        }
    }

    private static ItemStack createShortTimeStopClock() {
        ItemStack clock = new ItemStack(ModItems.TIME_STOP_CLOCK);
        ItemComponentUtils.setCustomDataTagIntValue(clock, TimeStopClock.TAG_STOP_TIME, 20);
        ItemComponentUtils.setCustomDataTagIntValue(clock, TimeStopClock.TAG_COOLDOWN, 400);
        return clock;
    }

    private void applyInitialEvilWarAdjustments(ServerLevel serverWorld, ServerPlayer player, SRERole role) {
        if (role == null) {
            return;
        }
        String path = role.identifier().getPath();
        if (EVIL_WAR_TIP_ROLES.contains(path)) {
            player.sendSystemMessage(Component.translatable("message.gamemode.evil_war.tip.role." + path)
                    .withStyle(ChatFormatting.GOLD));
        }

        if (role == SpecialGameModeRoles.SUPER_LOOSE_END) {
            AttributeInstance scale = player.getAttribute(Attributes.SCALE);
            if (scale != null) {
                scale.addOrReplacePermanentModifier(TINY_SCALE_MODIFIER);
            }
        } else if (role == RedHouseRoles.REMILIA) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, Integer.MAX_VALUE, 1, false, false, true));
        } else if (role == ModRoles.IMITATOR) {
            ImitatorPlayerComponent comp = ImitatorPlayerComponent.KEY.get(player);
            List<ResourceLocation> pool = new ArrayList<>(ImitatorSkillRegistry.ALLOWED_ROLES);
            Collections.shuffle(pool, new java.util.Random(serverWorld.random.nextLong()));
            int fill = Math.min(ImitatorPlayerComponent.MAX_SLOTS, pool.size());
            for (int i = 0; i < fill; i++) {
                comp.slotRoleId[i] = pool.get(i);
                comp.slotCooldown[i] = 0;
                comp.slotFillOrder[i] = i;
            }
            comp.filledSlots = fill;
            comp.activeSlotIndex = 0;
            comp.sync();
        } else if (role == ModRoles.TRAPPER) {
            TrapperPlayerComponent comp = TrapperPlayerComponent.KEY.get(player);
            comp.tripwireCooldownTicks = TrapperPlayerComponent.PLACE_COOLDOWN_TICKS;
            comp.mudCooldownTicks = TrapperPlayerComponent.PLACE_COOLDOWN_TICKS;
            comp.sync();
        } else if (role == ModRoles.BANDIT) {
            ItemStack sniper = TMMItems.SNIPER_RIFLE.getDefaultInstance();
            SniperRifleItem.setAmmoCount(sniper, SniperRifleItem.MAX_AMMO);
            RoleUtils.giveOrDropItem(player, sniper);
            RoleUtils.giveOrDropItem(player, TMMItems.SCOPE.getDefaultInstance());
            RoleUtils.giveOrDropItem(player, new ItemStack(TMMItems.MAGNUM_BULLET, 64));
            SREArmorPlayerComponent.KEY.get(player).addArmor();
        } else if (role == TraitorAndModifiers.TRAITOR) {
            SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(player);
            armor.armor = Math.max(armor.armor, 30);
            armor.sync();
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 24000, 0, false, false, true));
        } else if (role == ModRoles.CONSPIRATOR) {
            SREPlayerShopComponent.KEY.get(player).initializeBalance(-200);
        } else if (role == ModRoles.DIO) {
            SREPlayerShopComponent.KEY.get(player).initializeBalance(0);
        } else if (role == ModRoles.CLEANER) {
            for (int i = 0; i < 4; i++) {
                RoleUtils.giveOrDropItem(player, ModItems.THROWING_KNIFE.getDefaultInstance());
            }
            RoleUtils.giveOrDropItem(player, TMMItems.REVOLVER.getDefaultInstance());
            RoleUtils.giveOrDropItem(player, TMMItems.DERRINGER.getDefaultInstance());
            RoleUtils.giveOrDropItem(player, ModItems.PATROLLER_REVOLVER.getDefaultInstance());
            RoleUtils.giveOrDropItem(player, ModItems.ONCE_REVOLVER.getDefaultInstance());
        } else if (role == ModRoles.DELAYER) {
            SREPlayerShopComponent.KEY.get(player).initializeBalance(-100);
            RoleUtils.giveOrDropItem(player, createShortTimeStopClock());
        } else if (role == ModRoles.EXECUTIONER) {
            refillExecutionerDerringers(player);
        } else if (role == ModRoles.BOMBER) {
            RoleUtils.giveOrDropItem(player, createShortTimeStopClock());
        } else if (role == SERoles.NECROMANCER || role == BounsRoles.CAT_NECROMANCER) {
            RoleUtils.giveOrDropItem(player, ModItems.WHEELCHAIR.getDefaultInstance());
            RoleUtils.giveOrDropItem(player, ModItems.WHEELCHAIR.getDefaultInstance());
            NecromancerComponent nc = NecromancerComponent.KEY.getNullable(serverWorld);
            if (nc != null) {
                nc.increaseAvailableRevives();
                nc.increaseAvailableRevives();
                nc.sync();
            }
        }
    }

    private static void refillExecutionerDerringers(ServerPlayer player) {
        int count = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(TMMItems.DERRINGER)) {
                stack.set(SREDataComponentTypes.USED, false);
                count++;
            }
        }
        while (count < 6) {
            RoleUtils.giveOrDropItem(player, TMMItems.DERRINGER.getDefaultInstance());
            count++;
        }
    }

    private static boolean hasPoisonousPill(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(ModItems.PILL)) {
                CustomData data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
                if (data.copyTag().getBoolean(ModItems.PILL_POISONOUS_KEY)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public void tickServerGameLoop(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        super.tickServerGameLoop(serverWorld, gameWorldComponent);
        if (gameWorldComponent.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE) {
            return;
        }

        long elapsed = Math.max(0L, serverWorld.getGameTime() - matchStartTick);
        boolean tick10s = elapsed > 0L && elapsed % 200L == 0L;
        boolean tick30s = elapsed > 0L && elapsed % 600L == 0L;

        List<ServerPlayer> aliveSuperLooseEnds = new ArrayList<>();
        List<ServerPlayer> aliveKillers = new ArrayList<>();
        int nonDeathRattleKillerCount = 0;
        ServerPlayer firstPoisoner = null;

        for (ServerPlayer player : serverWorld.players()) {
            if (io.wifi.starrailexpress.api.PlayerParticipationFilter.isExcluded(player)
                    || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
                continue;
            }
            SRERole role = gameWorldComponent.getRole(player);
            if (role == null) {
                continue;
            }
            if (role == SpecialGameModeRoles.SUPER_LOOSE_END) {
                aliveSuperLooseEnds.add(player);
            } else {
                aliveKillers.add(player);
                if (role != ModRoles.INSANE_KILLER) {
                    nonDeathRattleKillerCount++;
                }
                if (role == ModRoles.POISONER && firstPoisoner == null) {
                    firstPoisoner = player;
                }
            }
        }

        for (ServerPlayer player : serverWorld.players()) {
            if (io.wifi.starrailexpress.api.PlayerParticipationFilter.isExcluded(player)
                    || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
                continue;
            }
            SRERole role = gameWorldComponent.getRole(player);
            if (role == null) {
                continue;
            }

            if (gameWorldComponent.canAutoAddMoney(player) || role.canUseKiller()) {
                Integer balanceToAdd = GameConstants.getPassiveMoneyTicker().apply(serverWorld.getGameTime());
                if (balanceToAdd != null && balanceToAdd > 0) {
                    SREPlayerShopComponent.KEY.get(player).award(balanceToAdd, LedgerCategory.NATURAL_PASSIVE_INCOME);
                }
            }

            if (role == SpecialGameModeRoles.SUPER_LOOSE_END) {
                if (elapsed >= 2400L && !player.hasEffect(MobEffects.MOVEMENT_SPEED)) {
                    GameUtils.forceKillPlayer(player, true, null, Noellesroles.id("super_loose_end_exhausted"));
                    continue;
                }
            } else if (role == RedHouseRoles.REMILIA) {
                MobEffectInstance speed = player.getEffect(MobEffects.MOVEMENT_SPEED);
                if (speed == null || speed.getAmplifier() < 1 || speed.getDuration() < 60) {
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 400, 1, false, false, true));
                }
            } else if (role == ModRoles.INSANE_KILLER && nonDeathRattleKillerCount == 0) {
                InsaneKillerPlayerComponent ik = InsaneKillerPlayerComponent.KEY.get(player);
                if (ik.isActive && !ik.inNearDeath()) {
                    ik.isActive = false;
                    CollisionRuntimeCache.invalidateEntity(player);
                    ServerPlayNetworking.send(player, new ToggleInsaneSkillC2SPacket(false));
                    ik.sync();
                }
            }

            if (tick10s) {
                if (role == ModRoles.BOMBER) {
                    player.getCooldowns().removeCooldown(ModItems.BOMB);
                } else if (role == BounsRoles.CAT_NECROMANCER) {
                    resetNecromancerCooldown(serverWorld, player);
                } else if (role == ModRoles.BLOOD_FEUDIST) {
                    BloodFeudistPlayerComponent.KEY.get(player).onAccidentalKill();
                } else if (role == SERoles.AVARICIOUS || role == ModRoles.PARTY_KILLER || role == ModRoles.NINJA) {
                    SREPlayerShopComponent.KEY.get(player).award(200, LedgerCategory.ROLE_PASSIVE_INCOME);
                } else if (role == ModRoles.POISONER) {
                    player.getCooldowns().removeCooldown(ModItems.CATALYST);
                    if (!hasItemInInventory(player, ModItems.CATALYST)) {
                        RoleUtils.giveOrDropItem(player, ModItems.CATALYST.getDefaultInstance());
                    }
                }
            }

            if (tick30s) {
                if (role == ModRoles.CONSPIRATOR || role == ModRoles.DIO) {
                    SREPlayerShopComponent.KEY.get(player).award(200, LedgerCategory.ROLE_PASSIVE_INCOME);
                } else if (role == ModRoles.EXECUTIONER) {
                    refillExecutionerDerringers(player);
                } else if (role == SERoles.NECROMANCER) {
                    resetNecromancerCooldown(serverWorld, player);
                } else if (role == BounsRoles.CREEPER) {
                    RoleUtils.giveOrDropItem(player, TMMItems.GRENADE.getDefaultInstance());
                    RoleUtils.giveOrDropItem(player, TMMItems.GRENADE.getDefaultInstance());
                } else if (role == ModRoles.STALKER) {
                    StalkerPlayerComponent spc = StalkerPlayerComponent.KEY.get(player);
                    spc.addEnergy(500);
                    for (int k = 0; k < 4; k++) {
                        spc.addKill();
                    }
                    SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(player);
                    if (armor.getArmor() < 1) {
                        armor.addArmor();
                    }
                }
            }

            if (firstPoisoner != null && role != ModRoles.POISONER) {
                if (hasPoisonousPill(player)) {
                    if (!Boolean.TRUE.equals(poisonousPillDamaged.get(player.getUUID()))) {
                        int held = poisonousPillHoldTicks.getOrDefault(player.getUUID(), 0) + 1;
                        poisonousPillHoldTicks.put(player.getUUID(), held);
                        if (held >= 200) {
                            poisonousPillDamaged.put(player.getUUID(), true);
                            SREPlayerPoisonComponent.KEY.get(player)
                                    .setPoisonTicks(HSRConstants.toxinPoisonTime, firstPoisoner.getUUID());
                        }
                    }
                } else {
                    poisonousPillHoldTicks.remove(player.getUUID());
                    poisonousPillDamaged.remove(player.getUUID());
                }
            }
        }

        // Recompute alive lists after tick effects
        aliveSuperLooseEnds.removeIf(p -> !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p));
        aliveKillers.removeIf(p -> !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p));

        SREGameRoundEndComponent roundEnd = SREGameRoundEndComponent.KEY.get(serverWorld);
        if (aliveSuperLooseEnds.isEmpty() && aliveKillers.isEmpty()) {
            roundEnd.setRoundEndData(new ArrayList<>(serverWorld.players()), GameUtils.WinStatus.NO_PLAYER);
            GameUtils.stopGame(serverWorld);
        } else if (aliveSuperLooseEnds.isEmpty()) {
            roundEnd.setRoundEndData(new ArrayList<>(serverWorld.players()), GameUtils.WinStatus.KILLERS);
            GameUtils.stopGame(serverWorld);
        } else if (aliveKillers.isEmpty() && aliveSuperLooseEnds.size() == 1) {
            ServerPlayer winner = aliveSuperLooseEnds.getFirst();
            gameWorldComponent.setLooseEndWinner(winner.getUUID());
            roundEnd.CustomWinnerID = "loose_end";
            roundEnd.CustomWinnerPlayers.clear();
            roundEnd.CustomWinnerPlayers.add(winner.getUUID());
            roundEnd.setRoundEndData(new ArrayList<>(serverWorld.players()), GameUtils.WinStatus.LOOSE_END);
            roundEnd.setPlayerWin(winner.getUUID(), true);
            roundEnd.sync();
            GameUtils.stopGame(serverWorld);
        } else if (!SREGameTimeComponent.KEY.get(serverWorld).hasTime()) {
            GameUtils.WinStatus timeoutWin = !aliveKillers.isEmpty()
                    ? GameUtils.WinStatus.KILLERS
                    : GameUtils.WinStatus.TIME;
            roundEnd.setRoundEndData(new ArrayList<>(serverWorld.players()), timeoutWin);
            GameUtils.stopGame(serverWorld);
        }
    }

    private static boolean hasItemInInventory(ServerPlayer player, net.minecraft.world.item.Item item) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).is(item)) {
                return true;
            }
        }
        return false;
    }

    private static void resetNecromancerCooldown(ServerLevel serverWorld, ServerPlayer player) {
        SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.getNullable(player);
        if (ability != null) {
            ability.setCooldown(0);
        }
        NecromancerComponent nc = NecromancerComponent.KEY.getNullable(serverWorld);
        if (nc != null && nc.getAvailableRevives() < 1) {
            nc.increaseAvailableRevives();
            nc.sync();
        }
    }
}
