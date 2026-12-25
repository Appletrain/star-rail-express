// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game.modes;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.MurderTimeEventComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameLifecycleManager;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.original.AnnounceWelcomePayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.modded_murder.RoleAssignmentPool;
import org.agmas.noellesroles.game.roles.neutral.gambler.GamblerPlayerComponent;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class SREGamblerGameMode extends SREMurderGameMode {
    public static final String STARTER_REVOLVER_TAG = "sre_gambler_mode_starter_revolver";
    private long gamblerKillDeadlineTick = 0L;
    private boolean deadlineEnforced = false;

    public static ItemStack createStarterRevolver() {
        ItemStack stack = ModItems.ONCE_REVOLVER.getDefaultInstance();
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.putBoolean(STARTER_REVOLVER_TAG, true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.ITEM_NAME,
                Component.translatable("item.noellesroles.gambler_mode_once_revolver").withStyle(ChatFormatting.GOLD));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("item.lores.noellesroles.gambler_mode_once_revolver.line1")
                        .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.YELLOW)),
                Component.translatable("item.lores.noellesroles.gambler_mode_once_revolver.line2")
                        .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY)))));
        return stack;
    }

    public static boolean isStarterRevolver(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.is(ModItems.ONCE_REVOLVER)) {
            return false;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getBoolean(STARTER_REVOLVER_TAG);
    }

    public static boolean hasStarterRevolver(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (isStarterRevolver(inventory.getItem(i))) {
                return true;
            }
        }
        return player.containerMenu != null && isStarterRevolver(player.containerMenu.getCarried());
    }

    public static int clearStarterRevolvers(@Nullable Player player) {
        if (player == null) {
            return 0;
        }
        int cleared = player.getInventory().clearOrCountMatchingItems(
                SREGamblerGameMode::isStarterRevolver, -1, player.inventoryMenu.getCraftSlots());
        if (player.containerMenu != null && isStarterRevolver(player.containerMenu.getCarried())) {
            cleared += player.containerMenu.getCarried().getCount();
            player.containerMenu.setCarried(ItemStack.EMPTY);
        }
        if (cleared > 0 && player.containerMenu != null) {
            player.containerMenu.broadcastChanges();
        }
        return cleared;
    }

    public SREGamblerGameMode(ResourceLocation identifier) {
        super(identifier, SREConfig.instance().defaultStartTimeForMurder, 2);
    }

    @Override
    public void resetServerState() {
        super.resetServerState();
        gamblerKillDeadlineTick = 0L;
        deadlineEnforced = false;
    }

    @Override
    public void initializeGame(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent, List<ServerPlayer> players) {
        var current = GameLifecycleManager.assignmentGuard(serverWorld);
        Harpymodloader.refreshRoles();
        gameWorldComponent.clearRoleMap();
        addPlayersToTeam(serverWorld.getServer().createCommandSourceStack(), players, "harpymodloader_game");
        executeFunction(serverWorld.getServer().createCommandSourceStack(), "harpymodloader:start_game");
        if (!current.getAsBoolean()) return;
        MurderTimeEventComponent.KEY.get(serverWorld).initializeDefaults();

        float gamblerPercent = Mth.clamp(SREConfig.instance().gamblerModeGamblerPercent, 0.1f, 0.95f);
        int gamblerCount = Math.min(players.size() - 1, Math.max(1, Math.round(players.size() * gamblerPercent)));
        int killerCount = Math.max(1, players.size() - gamblerCount);

        RoleAssignmentPool killerPool = RoleAssignmentPool.create("Killer",
                role -> !Harpymodloader.VANNILA_ROLES.contains(role) && !role.isOtherModeRole()
                        && !role.isNeutrals() && !role.isNeutralForKiller() && role.canUseKiller()
                        && !role.isInnocent() && role != TMMRoles.CIVILIAN);
        List<SRERole> killerRoles = new ArrayList<>(killerPool.selectRoles(killerCount));
        while (killerRoles.size() < killerCount) {
            killerRoles.add(TMMRoles.KILLER);
        }

        List<ServerPlayer> shuffled = new ArrayList<>(players);
        Collections.shuffle(shuffled, new java.util.Random(serverWorld.random.nextLong()));

        for (int i = 0; i < shuffled.size(); i++) {
            ServerPlayer player = shuffled.get(i);
            SRERole role = i < killerCount ? killerRoles.get(i) : ModRoles.GAMBLER;
            gameWorldComponent.addRole(player, role, false);
            if (role.canUseKiller()) {
                SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
                if (shop.balance < GameConstants.getMoneyStart()) {
                    shop.initializeBalance(GameConstants.getMoneyStart());
                }
            }
        }
        gameWorldComponent.syncRoles();

        for (ServerPlayer player : players) {
            SRERole role = gameWorldComponent.getRole(player);
            ServerPlayNetworking.send(player, new AnnounceWelcomePayload(
                    role.identifier().toString(), killerCount, players.size() - killerCount));
            ModdedRoleAssigned.EVENT.invoker().assignModdedRole(player, role);
            if (!current.getAsBoolean()) return;
        }

        int modifierRoleCount = (int) (players.size() * HarpyModLoaderConfig.HANDLER.instance().modifierMultiplier);
        assignModifiers(modifierRoleCount, serverWorld, gameWorldComponent, players);
        if (!current.getAsBoolean()) return;

        int killSeconds = Math.max(15, SREConfig.instance().gamblerModeGamblerKillTime);
        int safeSeconds = Math.max(0, SREConfig.instance().safeTimeCooldown);
        this.gamblerKillDeadlineTick = serverWorld.getGameTime() + (long) (safeSeconds + killSeconds) * 20L;
        this.deadlineEnforced = false;
    }

    @Override
    public void gameStarted(ServerLevel world, SREGameWorldComponent game, ArrayList<ServerPlayer> players) {
        var current = GameLifecycleManager.assignmentGuard(world);
        super.gameStarted(world, game, players);
        for (ServerPlayer player : players) {
            if (!current.getAsBoolean()) return;
            if (!game.isRole(player, ModRoles.GAMBLER)) continue;
            var component = GamblerPlayerComponent.KEY.getNullable(player);
            if (component != null && component.availableRoles.isEmpty()) component.drawNewRole();
            if (!hasStarterRevolver(player)) {
                RoleUtils.insertStackInFreeSlot(player, createStarterRevolver());
            }
        }
    }

    @Override
    public GameUtils.WinStatus allowGameEnd(ServerLevel serverWorld, GameUtils.WinStatus winStatus,
            boolean isLooseEndsMode, SREGameWorldComponent gameWorldComponent) {
        if (winStatus == GameUtils.WinStatus.KILLERS && !deadlineEnforced) {
            for (ServerPlayer p : serverWorld.players()) {
                if (!GameUtils.isPlayerEliminated(p) && gameWorldComponent.isRole(p, ModRoles.GAMBLER)) {
                    return GameUtils.WinStatus.NONE;
                }
            }
        }
        return super.allowGameEnd(serverWorld, winStatus, isLooseEndsMode, gameWorldComponent);
    }

    @Override
    public void tickServerGameLoop(ServerLevel serverWorld, SREGameWorldComponent gameWorldComponent) {
        if (!deadlineEnforced && gamblerKillDeadlineTick > 0L) {
            long remainingTicks = gamblerKillDeadlineTick - serverWorld.getGameTime();
            if (remainingTicks <= 0L) {
                deadlineEnforced = true;
                for (ServerPlayer player : serverWorld.players()) {
                    if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)
                            && gameWorldComponent.isRole(player, ModRoles.GAMBLER)) {
                        GamblerPlayerComponent comp = GamblerPlayerComponent.KEY.getNullable(player);
                        if (comp == null || !comp.usedAbility) {
                            clearStarterRevolvers(player);
                            GameUtils.forceKillPlayer(player, true, null, GameConstants.DeathReasons.GAMBLE_SELF_KILL);
                        }
                    }
                }
            } else if (remainingTicks <= 600L && remainingTicks % 20L == 0L) {
                long sec = remainingTicks / 20L;
                if (sec <= 10L || sec % 10L == 0L) {
                    Component warn = Component.literal("赌徒觉醒倒计时: " + sec + "s")
                            .withStyle(sec <= 10L ? ChatFormatting.RED : ChatFormatting.GOLD);
                    for (ServerPlayer player : serverWorld.players()) {
                        if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)
                                && gameWorldComponent.isRole(player, ModRoles.GAMBLER)) {
                            player.displayClientMessage(warn, true);
                        }
                    }
                }
            }
        }
        super.tickServerGameLoop(serverWorld, gameWorldComponent);
    }
}
