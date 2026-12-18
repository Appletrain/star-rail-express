// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.bomber;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.event.OnGiveKillerBalance;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
public class BomberPlayerComponent implements RoleComponent {
    public static final int BOMB_COST = 100;
    private final Player player;
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<BomberPlayerComponent> KEY = ModComponents.BOMBER;
    static {
        // Adjust only the base award of a confirmed elimination. Other modifiers still apply.
        OnGiveKillerBalance.EVENT.register((victim, killer, reason) -> {
            if (!GameConstants.DeathReasons.BOMB_DEATH.equals(reason) || killer == null) return 0;
            boolean eligible = killer != victim && GameUtils.isPlayerAliveAndSurvival(killer)
                    && SREGameWorldComponent.KEY.get(killer.level()).isRole(killer, ModRoles.BOMBER);
            return (eligible ? 90 : 0) - GameConstants.getMoneyPerKill();
        });
        ModdedRoleRemoved.EVENT.register((removedPlayer, oldRole) -> {
            if (removedPlayer instanceof ServerPlayer sp && !sp.level().isClientSide() && oldRole == ModRoles.BOMBER) {
                SREItemUtils.clearItem(sp, ModItems.BOMB);
            }
        });
        OnGameEnd.EVENT.register((serverLevel, gameWorldComponent) -> {
            for (ServerPlayer sp : serverLevel.players()) {
                SREItemUtils.clearItem(sp, ModItems.BOMB);
            }
        });
    }
    public BomberPlayerComponent(Player player) { this.player = player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    @Override public void init() {
        if (player instanceof ServerPlayer sp) {
            SREItemUtils.clearItem(sp, ModItems.BOMB);
        }
    }
    @Override public void clear() { this.init(); }
    public void buyBomb() { tryBuyBomb(); }
    public boolean tryBuyBomb() {
        if (!(player instanceof ServerPlayer sp) || sp.level().isClientSide())
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.BOMBER)
                || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            return false;
        }
        SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(sp);
        if (shopComponent.balance >= BOMB_COST) {
            ConfigWorldComponent.onPlayerUsedSkill(sp);
            shopComponent.award(-BOMB_COST, LedgerCategory.MODIFIER_EFFECT);
            ItemStack bombStack = ModItems.BOMB.getDefaultInstance();
            CompoundTag tag = new CompoundTag();
            tag.putUUID("owner", sp.getUUID());
            var customData = CustomData.of(tag);
            bombStack.set(DataComponents.CUSTOM_DATA, customData);
            RoleUtils.giveOrDropItem(sp, bombStack);
            return true;
        } else {
            sp.displayClientMessage(Component.translatable("message.noellesroles.insufficient_funds"), true);
            sp.connection.send(new ClientboundSoundPacket(
                    BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL),
                    SoundSource.PLAYERS, sp.getX(), sp.getY(), sp.getZ(), 1.0F,
                    0.9F + sp.getRandom().nextFloat() * 0.2F, sp.getRandom().nextLong()));
            return false;
        }
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public Player getPlayer() { return player; }
    @Override public void writeToSyncNbt(CompoundTag tag, Provider registryLookup) {
    }
    @Override public void readFromSyncNbt(CompoundTag tag, Provider registryLookup) {
    }
}
