// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.slippery_ghost;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class SlipperyGhostPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    @Override public Player getPlayer() { return player; }
    private static final int PASSIVE_INCOME_INTERVAL = 400;
    private static final int PASSIVE_INCOME_AMOUNT = 50;
    private final Player player;
    private int tickCounter = 0;
    private int blankCartridgeCooldown = 0;
    private int blackoutCooldown = 0;
    private static final int BLANK_CARTRIDGE_COOLDOWN = 200;
    private static final int BLACKOUT_COOLDOWN = 2400;
    public SlipperyGhostPlayerComponent(Player player) { this.player = player; }
    @Override public void serverTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !GameUtils.isPlayerAliveAndSurvival(player)) { return; }
        boolean cooldownChanged = false;
        if (blankCartridgeCooldown > 0) {
            blankCartridgeCooldown--;
            if (blankCartridgeCooldown == 0 || blankCartridgeCooldown % 20 == 0) { cooldownChanged = true; }
        }
        if (blackoutCooldown > 0) {
            blackoutCooldown--;
            if (blackoutCooldown == 0 || blackoutCooldown % 20 == 0) { cooldownChanged = true; }
        }
        if (cooldownChanged) { sync(); }
        if (!gameWorld.isRole(player, ModRoles.PRANKSTER) || PelicanManager.isStashed(player)) { return; }
        tickCounter++;
        if (tickCounter >= PASSIVE_INCOME_INTERVAL) {
            tickCounter = 0;
            SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
            shopComponent.award(PASSIVE_INCOME_AMOUNT, LedgerCategory.ROLE_PASSIVE_INCOME);
            shopComponent.sync();
        }
    }
    @Override public void clientTick() {
        if (blankCartridgeCooldown > 0) { blankCartridgeCooldown--; }
        if (blackoutCooldown > 0) { blackoutCooldown--; }
    }
    @Override public void init() {
        this.tickCounter = 0;
        this.blankCartridgeCooldown = 0;
        this.blackoutCooldown = 0;
        sync();
    }
    @Override public void clear() { this.init(); }
    public boolean isBlankCartridgeOnCooldown() { return blankCartridgeCooldown > 0; }
    public int getBlankCartridgeCooldownSeconds() { return (blankCartridgeCooldown + 19) / 20; }
    public void setBlankCartridgeCooldown() {
        this.blankCartridgeCooldown = BLANK_CARTRIDGE_COOLDOWN;
        sync();
    }
    public boolean isBlackoutOnCooldown() { return blackoutCooldown > 0; }
    public int getBlackoutCooldownSeconds() { return (blackoutCooldown + 19) / 20; }
    public void setBlackoutCooldown() {
        this.blackoutCooldown = BLACKOUT_COOLDOWN;
        sync();
    }
    public void sync() {
        if (player != null && !player.level().isClientSide()) {
            ModComponents.PRANKSTER.sync(this.player);
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("TickCounter", tickCounter);
        tag.putInt("BlankCartridgeCooldown", blankCartridgeCooldown);
        tag.putInt("BlackoutCooldown", blackoutCooldown);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.tickCounter = tag.getInt("TickCounter");
        this.blankCartridgeCooldown = tag.getInt("BlankCartridgeCooldown");
        this.blackoutCooldown = tag.getInt("BlackoutCooldown");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
