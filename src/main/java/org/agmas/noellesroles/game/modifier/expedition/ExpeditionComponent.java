// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.modifier.expedition;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class ExpeditionComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<ExpeditionComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            Noellesroles.id("expedition"), ExpeditionComponent.class, ExpeditionComponent::new);
    private final Player player;
    public boolean roleSwitched = false;
    public int checkTimer = 0;
    @Override public Player getPlayer() { return player; }
    public ExpeditionComponent(Player player) { this.player = player; }
    @Override public void init() {
        this.roleSwitched = false;
        this.checkTimer = 0;
        this.sync();
    }
    @Override public void clear() { clearAll(); }
    public void clearAll() {
        this.roleSwitched = false;
        this.checkTimer = 0;
        this.sync();
    }
    public boolean isExpedition() { return true; }
    public int countAliveGoodPlayers() {
        if (player.level().isClientSide())
            return 0;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        ServerLevel serverWorld = (ServerLevel) player.level();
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
    public void activateRoleSwitch() {
        if (roleSwitched)
            return;
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        if (!hasExpeditionModifier())
            return;
        if (!isGoodFaction())
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRole(player, ModRoles.GHOST)) {
            RoleUtils.changeRole(player, ModRoles.BETTER_VIGILANTE);
            player.level().playSound(null, player.blockPosition(), TMMSounds.ITEM_PSYCHO_ARMOUR, SoundSource.MASTER, 2.0F, 0.8F);
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.expedition.role_switched")
                            .withStyle(style -> style.withColor(0x00FFFF).withBold(true)), true);
            RoleUtils.sendWelcomeAnnouncement(serverPlayer);
        }
        roleSwitched = true;
        this.sync();
    }
    private boolean hasExpeditionModifier() {
        try {
            var worldModifierComponent = org.agmas.harpymodloader.component.WorldModifierComponent.KEY.get(player.level());
            return worldModifierComponent != null && worldModifierComponent.isModifier(player,
                    org.agmas.noellesroles.game.modifier.NRModifiers.EXPEDITION);
        } catch (Exception e) { return false; }
    }
    private boolean isGoodFaction() {
        try {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
            SRERole role = gameWorld.getRole(player);
            return role != null && role.isInnocent() && !role.canUseKiller() && !role.isNeutrals();
        } catch (Exception e) { return false; }
    }
    public void sync() { KEY.sync(this.player); }
    @Override public void serverTick() {
        if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
        if (roleSwitched)
            return;
        if (!hasExpeditionModifier())
            return;
        if (!isGoodFaction())
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning())
            return;
        ++checkTimer;
        if (checkTimer % 20 == 0) {
            int aliveGoodCount = countAliveGoodPlayers();
            if (aliveGoodCount <= 2) { activateRoleSwitch(); }
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("roleSwitched", this.roleSwitched);
        tag.putInt("checkTimer", this.checkTimer);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.roleSwitched = tag.contains("roleSwitched") && tag.getBoolean("roleSwitched");
        this.checkTimer = tag.getInt("checkTimer");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
