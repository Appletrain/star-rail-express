// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.bandit;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.CoinOperationApi;
import io.wifi.starrailexpress.api.CoinOperationApi.Operation;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class BanditPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<BanditPlayerComponent> KEY = ModComponents.BANDIT;
    static {
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (victim instanceof ServerPlayer sp && !sp.level().isClientSide()
                    && SREGameWorldComponent.KEY.get(sp.level()).isRole(sp, ModRoles.BANDIT)) {
                sp.getCooldowns().removeCooldown(ModItems.BANDIT_REVOLVER);
            }
        });
        ModdedRoleRemoved.EVENT.register((removedPlayer, oldRole) -> {
            if (removedPlayer instanceof ServerPlayer sp && !sp.level().isClientSide() && oldRole == ModRoles.BANDIT) {
                sp.getCooldowns().removeCooldown(ModItems.BANDIT_REVOLVER);
            }
        });
    }
    private final Player player;
    public BanditPlayerComponent(@NotNull Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    @Override public void init() {
        if (this.player instanceof ServerPlayer sp) {
            sp.getCooldowns().removeCooldown(ModItems.BANDIT_REVOLVER);
        }
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public void handleKilledVictim(Player victim) {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        if (!(victim instanceof ServerPlayer victimPlayer) || victim == player)
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.BANDIT)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer))
            return;
        ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
        if (CoinOperationApi.isBlocked(Operation.LOOT, victimPlayer, serverPlayer)) return;
        SREPlayerShopComponent victimShop = SREPlayerShopComponent.KEY.get(victim);
        int victimBalance = victimShop.balance;
        int stolenAmount = victimBalance / 2;
        if (stolenAmount > 0) {
            int debited = -victimShop.mutateBalance(-stolenAmount, LedgerCategory.THEFT_OR_ROBBERY,
                    org.agmas.noellesroles.Noellesroles.id("bandit"), serverPlayer);
            if (debited <= 0) return;
            stolenAmount = debited;
            SREPlayerShopComponent killerShop = SREPlayerShopComponent.KEY.get(player);
            killerShop.mutateBalance(stolenAmount, LedgerCategory.THEFT_OR_ROBBERY,
                org.agmas.noellesroles.Noellesroles.id("bandit"), victimPlayer);
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.bandit.stole_money",
                            victim.getName().getString(), stolenAmount).withStyle(ChatFormatting.GOLD), true);
            victimPlayer.displayClientMessage(Component.translatable("message.noellesroles.bandit.lost_money", stolenAmount)
                            .withStyle(ChatFormatting.RED), true);
        }
    }
    public void sync() { ModComponents.BANDIT.sync(this.player); }
    @Override public void serverTick() {
    }
    @Override public void writeToNbt(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registryLookup) {
    }
    @Override public void writeToSyncNbt(CompoundTag tag, Provider registryLookup) {
    }
    @Override public void readFromSyncNbt(CompoundTag tag, Provider registryLookup) {
    }
}
