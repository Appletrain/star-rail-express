// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.accountant;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.ModRoles;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class AccountantPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<AccountantPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "accountant"), AccountantPlayerComponent.class, AccountantPlayerComponent::new);
    public static final int PASSIVE_INCOME_AMOUNT = 25;
    public static final int PASSIVE_INCOME_INTERVAL = 60 * 20;
    public static final int SKILL_COST = 175;
    public static final int INCOME_QUERY_THRESHOLD = 300;
    public static final double EXPENSE_QUERY_RADIUS = 4.0;
    public static final int EXPENSE_QUERY_TIME_RANGE = 20 * 20;
    public static final int MODE_INCOME = 0;
    public static final int MODE_EXPENSE = 1;
    private final Player player;
    private int passiveIncomeTimer = PASSIVE_INCOME_INTERVAL;
    private int currentMode = MODE_INCOME;
    private java.util.UUID markedPlayerUUID = null;
    private int markedPlayerInitialBalance = 0;
    private int markTimer = 0;
    public AccountantPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return player == this.player; }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.passiveIncomeTimer = tag.getInt("PassiveIncomeTimer");
        this.currentMode = tag.getInt("CurrentMode");
        this.markTimer = tag.getInt("MarkTimer");
        this.markedPlayerUUID = tag.hasUUID("MarkedPlayerUUID") ? tag.getUUID("MarkedPlayerUUID") : null;
        this.markedPlayerInitialBalance = tag.getInt("MarkedPlayerInitialBalance");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("PassiveIncomeTimer", this.passiveIncomeTimer);
        tag.putInt("CurrentMode", this.currentMode);
        tag.putInt("MarkTimer", this.markTimer);
        if (this.markedPlayerUUID != null) { tag.putUUID("MarkedPlayerUUID", this.markedPlayerUUID); }
        tag.putInt("MarkedPlayerInitialBalance", this.markedPlayerInitialBalance);
    }
    @Override public void init() {
        this.passiveIncomeTimer = PASSIVE_INCOME_INTERVAL;
        this.currentMode = MODE_INCOME;
        this.markedPlayerUUID = null;
        this.markedPlayerInitialBalance = 0;
        this.markTimer = 0;
        sync();
    }
    @Override public void clear() { this.init(); }
    @Override public void serverTick() {
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorldComponent == null)
            return;
        if (!gameWorldComponent.isRunning())
            return;
        if (!gameWorldComponent.isRole(player, ModRoles.ACCOUNTANT)) { return; }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) { return; }
        boolean shouldSync = false;
        if (--passiveIncomeTimer <= 0) {
            givePassiveIncome();
            passiveIncomeTimer = PASSIVE_INCOME_INTERVAL;
            shouldSync = true;
        } else if (passiveIncomeTimer % 200 == 0) {
            shouldSync = true;
        }
        if (markTimer > 0) {
            markTimer--;
            if (markTimer == 0 && markedPlayerUUID != null) { checkMarkedPlayerBalance(); }
        }
        if (shouldSync) { sync(); }
    }
    private void givePassiveIncome() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
        shopComponent.mutateBalance(PASSIVE_INCOME_AMOUNT, LedgerCategory.ROLE_PASSIVE_INCOME,
                org.agmas.noellesroles.Noellesroles.id("accountant"), null);
        serverPlayer.displayClientMessage(
                Component.translatable("message.noellesroles.accountant.passive_income", PASSIVE_INCOME_AMOUNT)
                        .withStyle(ChatFormatting.GOLD), true);
    }
    public void toggleMode() { tryToggleMode(); }
    public boolean tryToggleMode() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(serverPlayer, ModRoles.ACCOUNTANT)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        if (currentMode == MODE_INCOME) {
            currentMode = MODE_EXPENSE;
        } else { currentMode = MODE_INCOME; }
        Component message;
        if (currentMode == MODE_INCOME) {
            message = Component.translatable("message.noellesroles.accountant.mode.income").withStyle(ChatFormatting.GOLD);
        } else {
            message = Component.translatable("message.noellesroles.accountant.mode.expense").withStyle(ChatFormatting.AQUA);
        }
        serverPlayer.displayClientMessage(message, true);
        sync();
        return true;
    }
    public boolean useAbility() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(serverPlayer, ModRoles.ACCOUNTANT)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        if (currentMode == MODE_INCOME) {
            return executeIncomeSkill(serverPlayer);
        } else { return executeExpenseSkill(serverPlayer); }
    }
    private boolean executeIncomeSkill(ServerPlayer serverPlayer) {
        Player target = getTargetPlayer(serverPlayer);
        if (target == null) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.accountant.no_target")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
        if (shopComponent.balance < SKILL_COST) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.accountant.insufficient_funds", SKILL_COST)
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        shopComponent.mutateBalance(-SKILL_COST, LedgerCategory.ROLE_SKILL_COST,
                org.agmas.noellesroles.Noellesroles.id("skill"), null);
        serverPlayer.level().playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 0.5F, 1.0F);
        SREPlayerShopComponent targetShop = SREPlayerShopComponent.KEY.get(target);
        int targetBalance = targetShop.balance;
        if (targetBalance >= INCOME_QUERY_THRESHOLD) {
            serverPlayer.displayClientMessage(Component
                            .translatable("message.noellesroles.accountant.income.rich", target.getName(), targetBalance)
                            .withStyle(ChatFormatting.GREEN), true);
        } else {
            serverPlayer.displayClientMessage(Component
                            .translatable("message.noellesroles.accountant.income.poor", target.getName(), targetBalance)
                            .withStyle(ChatFormatting.YELLOW), true);
        }
        return true;
    }
    private boolean executeExpenseSkill(ServerPlayer serverPlayer) {
        Player target = getTargetPlayer(serverPlayer);
        if (target == null) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.accountant.no_target")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
        if (shopComponent.balance < SKILL_COST) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.accountant.insufficient_funds", SKILL_COST)
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        shopComponent.mutateBalance(-SKILL_COST, LedgerCategory.ROLE_SKILL_COST,
                org.agmas.noellesroles.Noellesroles.id("skill"), null);
        serverPlayer.level().playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.0F);
        markedPlayerUUID = target.getUUID();
        SREPlayerShopComponent targetShop = SREPlayerShopComponent.KEY.get(target);
        markedPlayerInitialBalance = targetShop.balance;
        markTimer = EXPENSE_QUERY_TIME_RANGE;
        serverPlayer.displayClientMessage(
                Component.translatable("message.noellesroles.accountant.expense.marked", target.getName())
                        .withStyle(ChatFormatting.AQUA), true);
        sync();
        return true;
    }
    private void checkMarkedPlayerBalance() {
        if (!(player instanceof ServerPlayer serverPlayer) || markedPlayerUUID == null)
            return;
        Player target = serverPlayer.serverLevel().getPlayerByUUID(markedPlayerUUID);
        if (!(target instanceof ServerPlayer targetSp) || targetSp.hasDisconnected() || targetSp.level() != serverPlayer.level()) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.accountant.expense.player_left")
                            .withStyle(ChatFormatting.GRAY), true);
            clearMark();
            return;
        }
        SREPlayerShopComponent targetShop = SREPlayerShopComponent.KEY.get(target);
        int currentBalance = targetShop.balance;
        int difference = currentBalance - markedPlayerInitialBalance;
        if (difference > 100) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.accountant.expense.increased_over_100",
                            target.getName(), difference).withStyle(ChatFormatting.GOLD), true);
        } else if (difference < -100) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.accountant.expense.decreased_over_100",
                            target.getName(), -difference).withStyle(ChatFormatting.DARK_RED), true);
        } else if (difference > 0) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.accountant.expense.increased",
                            target.getName(), difference).withStyle(ChatFormatting.GREEN), true);
        } else if (difference < 0) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.accountant.expense.decreased",
                            target.getName(), -difference).withStyle(ChatFormatting.RED), true);
        } else {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.accountant.expense.unchanged",
                            target.getName()).withStyle(ChatFormatting.GRAY), true);
        }
        clearMark();
    }
    private void clearMark() {
        this.markedPlayerUUID = null;
        this.markedPlayerInitialBalance = 0;
        this.markTimer = 0;
        sync();
    }
    private Player getTargetPlayer(ServerPlayer player) {
        double minDistance = 5.0;
        Player target = null;
        Vec3 eyePos = player.getEyePosition();
        Vec3 lookVec = player.getLookAngle().normalize();
        for (Player otherPlayer : player.level().players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(otherPlayer))
                continue;
            if (otherPlayer.getUUID().equals(player.getUUID()))
                continue;
            double distance = player.distanceTo(otherPlayer);
            if (distance <= minDistance) {
                Vec3 diff = otherPlayer.getBoundingBox().getCenter().subtract(eyePos);
                if (diff.lengthSqr() <= 1.0e-6)
                    continue;
                Vec3 toTarget = diff.normalize();
                double dotProduct = lookVec.dot(toTarget);
                if (dotProduct > 0.8 && player.hasLineOfSight(otherPlayer)) {
                    if (target == null || distance < player.distanceTo(target)) { target = otherPlayer; }
                }
            }
        }
        return target;
    }
    public int getCurrentMode() { return currentMode; }
    public int getPassiveIncomeRemainingSeconds() { return (passiveIncomeTimer + 19) / 20; }
    private void sync() {
        if (!player.level().isClientSide) { KEY.sync(player); }
    }
    @Override public void clientTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(player, ModRoles.ACCOUNTANT)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }
        if (passiveIncomeTimer > 1) { passiveIncomeTimer--; }
    }
}
