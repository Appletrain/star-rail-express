// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.morphling;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.UUID;
public class MorphlingPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<MorphlingPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "morphling"), MorphlingPlayerComponent.class, MorphlingPlayerComponent::new);
    private final Player player;
    public UUID disguise;
    public int morphTicks = 0;
    public int tickR = 0;
    private SREGameWorldComponent gameWorldComponent = null;
    @Override public void init() {
        this.disguise = null;
        this.morphTicks = 0;
        this.tickR = 0;
        this.sync();
    }
    public boolean checkIsGameRunning() {
        if (gameWorldComponent == null) { gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level()); }
        return gameWorldComponent.gameStatus.equals(SREGameWorldComponent.GameStatus.ACTIVE);
    }
    @Override public boolean shouldSyncWith(ServerPlayer player) {
        return true;
    }
    @Override public void clear() { this.init(); }
    @Override public Player getPlayer() { return player; }
    public MorphlingPlayerComponent(Player player) { this.player = player; }
    public void sync() { KEY.sync(this.player); }
    public void clientTick() {
        if (!checkIsGameRunning()) {
            this.morphTicks = 0;
            this.disguise = null;
            return;
        }
        if (this.morphTicks != 0) {
            if (this.morphTicks > 0) {
                this.morphTicks--;
            } else { this.morphTicks++; }
        }
    }
    public void serverTick() {
        if (!checkIsGameRunning()
                || !SREGameWorldComponent.KEY.get(this.player.level()).isRole(this.player, ModRoles.MORPHLING)
                || !GameUtils.isPlayerAliveAndSurvival(this.player)) {
            if (this.morphTicks != 0 || this.disguise != null) {
                this.disguise = null;
                this.morphTicks = 0;
                this.tickR = 0;
                this.sync();
            }
            return;
        }
        if (this.morphTicks != 0) {
            ++tickR;
            if (this.morphTicks > 0) {
                if (disguise != null) {
                    if (player.level().getPlayerByUUID(disguise) != null) {
                    } else {
                        stopMorph(false);
                        return;
                    }
                } else {
                        stopMorph(false);
                    return;
                }
                if (--this.morphTicks == 0) {
                    this.stopMorph(true);
                    return;
                }
            } else if (this.morphTicks < 0) {
                this.morphTicks++;
                if (this.morphTicks == 0) {
                    this.sync();
                    return;
                }
            }
            if (tickR % 200 == 0) { this.sync(); }
        }
    }
    public boolean startMorph(UUID id) {
        if (id == null || id.equals(this.player.getUUID())) { return false; }
        if (!checkIsGameRunning()
                || !SREGameWorldComponent.KEY.get(this.player.level()).isRole(this.player, ModRoles.MORPHLING)
                || !GameUtils.isPlayerAliveAndSurvival(this.player)) {
            return false;
        }
        Player source = player.level().getPlayerByUUID(id);
        if (this.morphTicks != 0 || source == null || !GameUtils.isPlayerAliveAndSurvival(source)) return false;
        if (player instanceof ServerPlayer) ConfigWorldComponent.onPlayerUsedSkill( (ServerPlayer) player);
        this.disguise = id;
        setMorphTicks(GameConstants.getInTicks(0, NoellesRolesConfig.HANDLER.instance().morphlingMorphDuration));
        return true;
    }
    public void stopMorph() { stopMorph(false); }
    public void stopMorph(boolean startCooldown) {
        this.disguise = null;
        if (startCooldown) {
            this.morphTicks = -GameConstants.getInTicks(0, NoellesRolesConfig.HANDLER.instance().morphlingMorphCooldown);
        } else { this.morphTicks = 0; }
        this.sync();
    }
    public int getMorphTicks() { return this.morphTicks; }
    public void setMorphTicks(int ticks) {
        this.morphTicks = ticks;
        this.sync();
    }
    @Override public void writeToSyncNbtWithPlayer(CompoundTag tag, HolderLookup.Provider lookup, ServerPlayer recipient) {
        writeToSyncNbt(tag, lookup);
        if (recipient != player) {
            // Remote renderers use the sign only. The server syncs again when the disguise ends.
            tag.putInt("morphTicks", tag.hasUUID("disguise") ? Integer.MAX_VALUE : 0);
        }
    }
    public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("morphTicks", this.morphTicks);
        if (this.morphTicks > 0 && disguise != null) { tag.putUUID("disguise", this.disguise); }
    }
    public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.morphTicks = tag.contains("morphTicks") ? tag.getInt("morphTicks") : 0;
        this.disguise = tag.hasUUID("disguise") ? tag.getUUID("disguise") : player.getUUID();
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
