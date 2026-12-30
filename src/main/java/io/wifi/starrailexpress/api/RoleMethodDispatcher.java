// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameLifecycleManager;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.progression.ProgressionDataManager;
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
import io.wifi.starrailexpress.contract.combat.WeaponUsePredicates;
import io.wifi.starrailexpress.contract.economy.QuestEvents;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import java.util.List;
public class RoleMethodDispatcher {
    public static void callOnDeath(Player victim, boolean spawnBody, @Nullable Player killer,
            ResourceLocation deathReason, boolean forceDeath) {
        SRERole role = getCurrentRole(victim);
        io.wifi.starrailexpress.api.registry.RolePacks.dispatch(victim, role, "on_death");
        if (role != null) role.onDeath(victim, spawnBody, killer, deathReason, forceDeath);
    }
    public static void callOnKill(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason) {
        SRERole role = getCurrentRole(killer);
        io.wifi.starrailexpress.api.registry.RolePacks.dispatch(killer, role, "on_kill");
        if (role != null) role.onKill(victim, spawnBody, killer, deathReason);
    }
    public static void callOnFinishQuest(Player player, String quest, int taskStreak) {
        callOnFinishQuest(player, quest, taskStreak, false);
    }
    public interface QuestScope {
        void finish(ServerPlayer player, String quest, Runnable dispatch);
    }
    private static final java.util.List<QuestScope> QUEST_SCOPES = new java.util.concurrent.CopyOnWriteArrayList<>();
    public static void registerQuestScope(QuestScope scope) { QUEST_SCOPES.add(scope); }

    public static void callOnFinishQuest(Player player, String quest, int taskStreak, boolean isParallelTask) {
        callOnFinishQuest(player, quest, taskStreak, isParallelTask, 0);
    }

    private static void callOnFinishQuest(Player player, String quest, int taskStreak, boolean isParallelTask,
            int scopeIndex) {
        if (player instanceof ServerPlayer server && scopeIndex < QUEST_SCOPES.size()) {
            QUEST_SCOPES.get(scopeIndex).finish(server, quest,
                    () -> callOnFinishQuest(player, quest, taskStreak, isParallelTask, scopeIndex + 1));
            return;
        }
        if (QuestEvents.TAKE_OVER_QUEST.invoker().handled(player, quest, taskStreak, isParallelTask)) return;
        SRERole role = getCurrentRole(player);
        io.wifi.starrailexpress.api.registry.RolePacks.dispatch(player, role, "on_task_complete");
        ProgressionDataManager.onRoundQuestFinished(player, quest);
        if (role != null) {
            int streakBonus = Math.min(taskStreak * GameConstants.STREAK_BONUS_PER_LEVEL, GameConstants.MAX_STREAK_BONUS);
            float rewardMultiplier = isParallelTask ? GameConstants.PARALLEL_TASK_REWARD_MULTIPLIER : 1f;
            // Pure killers share +5 only among alive pure killers; killer neutrals keep personal task rewards.
            if (role.isKiller()) {
                int killerGain = (int) (SREConfig.instance().killerTaskIncome * rewardMultiplier);
                if (killerGain > 0) {
                    List<? extends Player> levelPlayers = player.level().players();
                    for (int i = 0, n = levelPlayers.size(); i < n; i++) {
                        Player a = levelPlayers.get(i);
                        SRERole aRole = getCurrentRole(a);
                        if (GameUtils.isPlayerAliveAndSurvival(a) && aRole != null && aRole.isKiller()) {
                            var killerShop = SREPlayerShopComponent.KEY.get(a);
                            killerShop.award(killerGain, LedgerCategory.QUEST_REWARD);
                        }
                    }
                }
            } else if (role.isInnocent() || role.isNeutrals()) {
                var shop = SREPlayerShopComponent.KEY.get(player);
                int reward = (int) ((SREConfig.instance().civilianTaskReward + streakBonus) * rewardMultiplier);
                int adjusted = QuestEvents.MODIFY_QUEST_REWARD.invoker().modify(player, quest, reward);
                shop.award(QuestEvents.ADJUST_REWARD.invoker().adjust(player, quest, adjusted, isParallelTask), LedgerCategory.QUEST_REWARD);
            }
            role.onFinishQuest(player, quest);
        }
        QuestEvents.AFTER_QUEST.invoker().finish(player, quest, taskStreak, isParallelTask);
    }
    public static boolean awardAliveKillersForMinigame(ServerPlayer completer) {
        if (completer == null) return false;
        SRERole completerRole = getCurrentRole(completer);
        if (completerRole == null || !completerRole.isKiller()) return false;
        if (!QuestEvents.ALLOW_KILLER_MINIGAME_REWARD.invoker().allow(completer)) return true;
        int killerGain = SREConfig.instance().killerTaskIncome;
        if (killerGain <= 0) return true;
        List<ServerPlayer> levelPlayers = completer.serverLevel().players();
        for (int i = 0, n = levelPlayers.size(); i < n; i++) {
            ServerPlayer candidate = levelPlayers.get(i);
            SRERole candidateRole = getCurrentRole(candidate);
            if (GameUtils.isPlayerAliveAndSurvival(candidate) && candidateRole != null && candidateRole.isKiller()) {
                SREPlayerShopComponent.KEY.get(candidate).award(killerGain, LedgerCategory.MINIGAME_REWARD);
            }
        }
        return true;
    }
    public static void callOnFinishQuest(Player player, String quest) { callOnFinishQuest(player, quest, 0); }
    public static void onStartGame(ServerLevel serverLevel) { resetAllRoleStates(serverLevel); }
    public static void onEndGame(ServerLevel serverLevel) {
        io.wifi.starrailexpress.contract.match.GameLifecycleEvents.BEFORE_ROLE_RESET.invoker().run(serverLevel);
        resetAllRoleStates(serverLevel);
    }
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
        if (item.is(TMMItemTags.GUNS) && !WeaponUsePredicates.ALLOW_GUN_PICKUP.invoker().allow(player, item)) {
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
        io.wifi.starrailexpress.api.registry.RolePacks.dispatch(player, role, "passive_tick");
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
    public static SRERole getCurrentRole(Player player) {
        return player.level() == null ? null : SREGameWorldComponent.KEY.get(player.level()).getRole(player);
    }
}
