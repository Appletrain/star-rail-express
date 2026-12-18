// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.creeper;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.packet.CreateCreeperBombAreaPacket;
import org.agmas.noellesroles.role.BounsRoles;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class CreeperPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<CreeperPlayerComponent> KEY = ModComponents.CREEPER;
    private final Player player;
    public boolean ignited = false;
    public int igniteTimeLeft = 0;
    private boolean instantDetonate = false;
    private static final int EXPLODE_TIME = 6 * 20;
    private static final float NORMAL_RADIUS = 5.0F;
    private static final float INSTANT_RADIUS = 6.0F;
    private static final int INSTANT_DETONATE_COST = 75;
    private static final int IGNITE_COST = 300;
    @Override public Player getPlayer() { return player; }
    public CreeperPlayerComponent(Player player) { this.player = player; }
    @Override public void init() {
        this.ignited = false;
        this.igniteTimeLeft = 0;
        this.instantDetonate = false;
        this.sync();
    }
    @Override public void clear() { clearAll(); }
    public void clearAll() {
        this.ignited = false;
        this.igniteTimeLeft = 0;
        this.instantDetonate = false;
        this.sync();
    }
    public boolean isActiveCreeper() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        return gameWorld.isRunning() && gameWorld.isRole(player, BounsRoles.CREEPER);
    }
    public boolean ignite() {
        if (!(player instanceof ServerPlayer))
            return false;
        if (!isActiveCreeper() || !GameUtils.isPlayerAliveAndSurvival(player))
            return false;
        if (ignited) { return tryInstantDetonate(); }
        var shopComponent = io.wifi.starrailexpress.cca.SREPlayerShopComponent.KEY.get(player);
        if (shopComponent.balance < IGNITE_COST)
            return false;
        shopComponent.award(-IGNITE_COST, LedgerCategory.MODIFIER_EFFECT);
        ignited = true;
        igniteTimeLeft = EXPLODE_TIME;
        instantDetonate = false;
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.CREEPER_PRIMED, SoundSource.MASTER, 2.0F, 1.0F);
        this.sync();
        return true;
    }
    private boolean tryInstantDetonate() {
        if (!isActiveCreeper() || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        var shopComponent = io.wifi.starrailexpress.cca.SREPlayerShopComponent.KEY.get(player);
        if (shopComponent.balance < INSTANT_DETONATE_COST)
            return false;
        shopComponent.award(-INSTANT_DETONATE_COST, LedgerCategory.MODIFIER_EFFECT);
        instantDetonate = true;
        explode();
        return true;
    }
    private void explode() {
        if (!(player instanceof ServerPlayer))
            return;
        if (!isActiveCreeper() || !GameUtils.isPlayerAliveAndSurvival(player)) {
            this.ignited = false;
            this.igniteTimeLeft = 0;
            this.instantDetonate = false;
            this.sync();
            return;
        }
        Vec3 pos = player.position();
        float radius = instantDetonate ? INSTANT_RADIUS : NORMAL_RADIUS;
        this.ignited = false;
        this.igniteTimeLeft = 0;
        this.instantDetonate = false;
        this.sync();
        for (Player target : player.level().players()) {
            if (target == player || !GameUtils.isPlayerAliveAndSurvival(target))
                continue;
            double distance = target.distanceToSqr(pos);
            if (distance <= radius * radius) {
                io.wifi.starrailexpress.game.GameUtils.killPlayer(target, true, player,
                        io.wifi.starrailexpress.game.GameConstants.DeathReasons.GRENADE);
            }
        }
        player.level().playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_EXPLODE, SoundSource.MASTER, 4.0F, 1.0F);
        spawnRainbowParticles(pos);
        if (GameUtils.isPlayerAliveAndSurvival(player)) {
            io.wifi.starrailexpress.game.GameUtils.killPlayer(player, true, player,
                    io.wifi.starrailexpress.game.GameConstants.DeathReasons.SELF_EXPLOSION);
        }
    }
    private void spawnRainbowParticles(Vec3 pos) {
        if (!(player.level() instanceof ServerLevel serverLevel))
            return;
        for (ServerPlayer p : serverLevel.players()) {
            double dist = p.distanceToSqr(pos);
            if (dist > 4096)
                continue;
            ServerPlayNetworking.send(p, new CreateCreeperBombAreaPacket(pos));
        }
    }
    public void sync() {
        KEY.sync(this.player);
    }
    @Override public void serverTick() {
        if (!isActiveCreeper()) {
            if (ignited || igniteTimeLeft > 0 || instantDetonate) {
                clearAll();
            }
            return;
        }
        if (ignited) {
            if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                clearAll();
                return;
            }
            igniteTimeLeft--;
            if (igniteTimeLeft <= 0) {
                explode();
            }
        }
    }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("ignited", this.ignited);
        tag.putInt("igniteTimeLeft", this.igniteTimeLeft);
    }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.ignited = tag.contains("ignited") && tag.getBoolean("ignited");
        this.igniteTimeLeft = tag.getInt("igniteTimeLeft");
    }
    @Override public void readFromNbt(CompoundTag tag, Provider registryLookup) {
    }
    @Override public void writeToNbt(CompoundTag tag, Provider registryLookup) {
    }
    @Override public void clientTick() {
        if (this.igniteTimeLeft > 0) { this.igniteTimeLeft--; }
    }
}
