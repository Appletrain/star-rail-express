// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.special.better_vigilante;
import io.wifi.starrailexpress.game.ProductionBalance;
import io.wifi.starrailexpress.contract.match.RoleBalancePreset.Role;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class BetterVigilantePlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<BetterVigilantePlayerComponent> KEY = ModComponents.BETTER_VIGILANTE;
    private final Player player;
    public boolean lastStandActivated = false;
    private int checkTimer = 0;
    @Override public Player getPlayer() { return player; }
    public BetterVigilantePlayerComponent(Player player) { this.player = player; }
    @Override public void init() {
        this.lastStandActivated = false;
        this.checkTimer = 0;
        this.sync();
    }
    @Override public void clear() { clearAll(); }
    public void clearAll() {
        this.lastStandActivated = false;
        this.checkTimer = 0;
        this.sync();
    }
    public boolean isActiveBetterVigilante() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(player.level());
        return gameWorld != null && gameWorld.isRunning() && gameWorld.isRole(player, ModRoles.BETTER_VIGILANTE);
    }
    public int countAliveCiviliansAndVigilantes() {
        if (!(player.level() instanceof ServerLevel serverWorld))
            return 0;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(serverWorld);
        if (gameWorld == null || !gameWorld.isRunning())
            return 0;
        int count = 0;
        for (Player p : serverWorld.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p))
                continue;
            SRERole role = gameWorld.getRole(p);
            if (role == null)
                continue;
            if (role.isInnocent()) { count++; }
        }
        return count;
    }
    public void activateLastStand() {
        if (lastStandActivated)
            return;
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        lastStandActivated = true;
        ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
        RoleUtils.giveOrDropItem(player, new ItemStack(TMMItems.DERRINGER));
        RoleUtils.giveOrDropItem(player, new ItemStack(TMMItems.GRENADE));
        for (ServerPlayer recipient : serverPlayer.serverLevel().players()) {
            recipient.playNotifySound(SoundEvents.TRIDENT_THUNDER.value(), SoundSource.MASTER, 1.0F, 0.8F);
        }
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.better_vigilante.last_stand_activated")
                        .withStyle(style -> style.withColor(0xFF0000).withBold(true)), true);
        this.sync();
        if (ProductionBalance.active(player, Role.BETTER_VIGILANTE)) ProductionBalance.preset().lastStand(serverPlayer);
    }
    public void sync() { ModComponents.BETTER_VIGILANTE.sync(this.player); }
    @Override public void serverTick() {
        if (!GameUtils.isGameRunning(player))
            return;
        if (!isActiveBetterVigilante())
            return;
        if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
        if (lastStandActivated)
            return;
        ++checkTimer;
        if (checkTimer % 20 == 0) {
            int aliveCount = countAliveCiviliansAndVigilantes();
            if (aliveCount <= 2) { activateLastStand(); }
        }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("lastStandActivated", this.lastStandActivated);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.lastStandActivated = tag.contains("lastStandActivated") && tag.getBoolean("lastStandActivated");
    }
}
