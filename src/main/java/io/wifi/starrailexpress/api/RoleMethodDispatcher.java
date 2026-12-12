// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameLifecycleManager;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.progression.ProgressionDataManager;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import java.util.List;
public class RoleMethodDispatcher {
    public static void callOnDeath(Player victim, boolean spawnBody, @Nullable Player killer,
            ResourceLocation deathReason, boolean forceDeath) {
        SRERole role = getCurrentRole(victim);
        if (role != null) role.onDeath(victim, spawnBody, killer, deathReason, forceDeath);
    }
    public static void callOnKill(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason) {
        SRERole role = getCurrentRole(killer);
        if (role != null) role.onKill(victim, spawnBody, killer, deathReason);
    }
    public static void callOnFinishQuest(Player player, String quest, int taskStreak) {
        callOnFinishQuest(player, quest, taskStreak, false);
    }
    public static void callOnFinishQuest(Player player, String quest, int taskStreak, boolean isParallelTask) {
        SRERole role = getCurrentRole(player);
        ProgressionDataManager.onRoundQuestFinished(player, quest);
        if (role != null) {
            int streakBonus = Math.min(taskStreak * GameConstants.STREAK_BONUS_PER_LEVEL, GameConstants.MAX_STREAK_BONUS);
            float rewardMultiplier = isParallelTask ? GameConstants.PARALLEL_TASK_REWARD_MULTIPLIER : 1f;
            if (role.isInnocent() || role.isNeutrals()) {
                SREPlayerShopComponent.KEY.get(player).addToBalance(
                        (int) ((SREConfig.instance().civilianTaskReward + streakBonus) * rewardMultiplier));
                int killerGain = (int) (SREConfig.instance().killerTaskIncome * rewardMultiplier);
                if (killerGain > 0) {
                    List<? extends Player> levelPlayers = player.level().players();
                    for (int i = 0, n = levelPlayers.size(); i < n; i++) {
                        Player a = levelPlayers.get(i);
                        SRERole aRole = getCurrentRole(a);
                        if (aRole != null && aRole.canUseKiller() && !aRole.isNeutrals() && !aRole.isInnocent()) {
                            SREPlayerShopComponent.KEY.get(a).addToBalance(killerGain);
                        }
                    }
                }
            }
            role.onFinishQuest(player, quest);
        }
    }
    public static void callOnFinishQuest(Player player, String quest) { callOnFinishQuest(player, quest, 0); }
    public static void onStartGame(ServerLevel serverLevel) { resetAllRoleStates(serverLevel); }
    public static void onEndGame(ServerLevel serverLevel) { resetAllRoleStates(serverLevel); }
    private static void resetAllRoleStates(ServerLevel serverLevel) {
        List<ServerPlayer> players = serverLevel.players();
        for (int i = 0, n = players.size(); i < n; i++) {
            ServerPlayer player = players.get(i);
            SRERoleDataPlayerComponent.KEY.get(player).clear();
            for (int k = 0, kn = TMMRoles.COMPONENT_KEYS.size(); k < kn; k++) {
                ComponentKey<? extends RoleComponent> ck = TMMRoles.COMPONENT_KEYS.get(k);
                RoleComponent rc = ck.getNullable(player);
                if (rc != null) {
                    rc.clear();
                    ck.sync(player);
                }
            }
        }
    }
    public static InteractionResult callOnPickupItem(Player player, ItemStack item) {
        if (item.is(TMMItemTags.GUNS) && SREItemUtils.hasItem(player, ModItems.SHERIFF_REVOLVER)) {
            return InteractionResult.FAIL;
        }
        SRERole role = getCurrentRole(player);
        if (role != null) {
            if (role.cantPickupItem(player).test(item.getItem())) return InteractionResult.FAIL;
            return role.onPickUpItem(player, item);
        }
        return InteractionResult.PASS;
    }
    public static InteractionResult callOnDropItem(Player player, ItemStack item) {
        SRERole role = getCurrentRole(player);
        return role != null ? role.onDropItem(player, item) : InteractionResult.PASS;
    }
    public static void callServerTick(ServerPlayer player) {
        callServerTick(player, SREGameWorldComponent.KEY.get(player.level()));
    }
    public static void callServerTick(ServerPlayer player, SREGameWorldComponent gameComponent) {
        SRERole role = gameComponent.getRole(player);
        if (role != null) role.serverGameTickEvent(player, gameComponent);
    }
    public static void onRemoveRole(SRERole role, MinecraftServer server, ServerPlayer serverPlayer) {
        SRERoleDataPlayerComponent host = SRERoleDataPlayerComponent.KEY.get(serverPlayer);
        host.clearRoleDataOnly();
        if (role != null && role.isAutoReset()) {
            SparseRoleSlotKey<?> slotKey = role.getSparseSlotKey();
            if (slotKey != null) host.removeSlot(slotKey, true);
            ComponentKey<? extends RoleComponent> ck = role.getComponentKey();
            if (ck != null) {
                RoleComponent rc = ck.getNullable(serverPlayer);
                if (rc != null) { rc.clear(); ck.sync(serverPlayer); }
            }
        }
    }
    public static void onInit(SRERole role, MinecraftServer minecraftServer, ServerPlayer player) {
        var current = GameLifecycleManager.assignmentGuard(player.level());
        role.onInit(minecraftServer, player);
        if (!current.getAsBoolean()) return;
        SRERoleDataPlayerComponent.KEY.get(player).init();
        if (current.getAsBoolean() && role.isAutoReset()) {
            SparseRoleSlotKey<?> slotKey = role.getSparseSlotKey();
            if (slotKey != null) {
                Object comp = slotKey.get(player);
                if (comp instanceof RoleComponent rc) rc.init();
                if (!current.getAsBoolean()) return;
            }
            ComponentKey<? extends RoleComponent> componentKey = role.getComponentKey();
            if (componentKey != null && componentKey != SREAbilityPlayerComponent.KEY) {
                RoleComponent component = componentKey.getNullable(player);
                if (component != null) component.init();
            }
        }
    }
    public static void callClientTick(Player player) {
        var gameComponent = SREGameWorldComponent.KEY.get(player.level());
        SRERole role = gameComponent.getRole(player);
        if (role != null) role.clientGameTickEvent(player, gameComponent);
    }
    public static InteractionResult callRightClickEntity(Player player, Entity victim) {
        SRERole role = getCurrentRole(player);
        return role != null ? role.rightClickEntity(player, victim) : InteractionResult.PASS;
    }
    public static InteractionResult callLeftClickEntity(Player player, Entity victim) {
        SRERole role = getCurrentRole(player);
        return role != null ? role.leftClickEntity(player, victim) : InteractionResult.PASS;
    }
    public static InteractionResultHolder<ItemStack> callOnItemUse(Player player, Level world, InteractionHand hand) {
        SRERole role = getCurrentRole(player);
        return role != null ? role.onItemUse(player, world, hand) : InteractionResultHolder.pass(ItemStack.EMPTY);
    }
    public static boolean callOnAbilityUse(ServerPlayer player) {
        return callOnAbilityUseResult(player).succeeded();
    }
    static SkillExecutionService.Result callOnAbilityUseResult(ServerPlayer player) {
        SRERole role = getCurrentRole(player);
        return role == null ? SkillExecutionService.Result.BLOCKED : role.onAbilityUseResult(player);
    }
    public static InteractionResult callOnUseBlock(Player player, Level world, InteractionHand hand, BlockHitResult hitResult) {
        SRERole role = getCurrentRole(player);
        return role != null ? role.onUseBlock(player, world, hand, hitResult) : InteractionResult.PASS;
    }
    private static SRERole getCurrentRole(Player player) {
        return player.level() == null ? null : SREGameWorldComponent.KEY.get(player.level()).getRole(player);
    }
}
