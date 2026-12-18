// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.component;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.UUID;
public class InfectedPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    private final Player player;
    private SREGameWorldComponent gameWorldComponent;
    public int infectedTicks = 0;
    public UUID infector = null;
    public int lastSpreadTick = 0;
    public boolean spreadAccelerated = false;
    private Player cachedInfectorPlayer = null;
    private int infectorCheckCounter = 0;
    private static final int INFECTOR_CHECK_INTERVAL = 40;
    public static final net.minecraft.resources.ResourceLocation INFECTION_DEATH_REASON = GameConstants.DeathReasons.INFECTION;
    private static final int INFECTED_KILL_TIME = 240 * 20;
    private static final int SPREAD_INTERVAL_NORMAL = 1000;
    private static final int SPREAD_INTERVAL_ACCELERATED = 200;
    private static final int SPREAD_RADIUS = 3;
    private static final int MAX_SPREAD_COUNT = 1;
    private static final int PROGRESS_SYNC_INTERVAL = 200;
    private int getSpreadInterval() { return spreadAccelerated ? SPREAD_INTERVAL_ACCELERATED : SPREAD_INTERVAL_NORMAL; }
    public static void setSpreadAcceleratedForAll(net.minecraft.server.level.ServerLevel level, boolean accelerated) {
        for (Player p : level.players()) {
            InfectedPlayerComponent comp = ModComponents.INFECTED.getNullable(p);
            if (comp != null && comp.infectedTicks > 0 && comp.spreadAccelerated != accelerated) {
                comp.spreadAccelerated = accelerated;
                comp.sync();
            }
        }
    }
    public InfectedPlayerComponent(Player player) {
        this.player = player;
        this.gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
    }
    @Override public Player getPlayer() { return this.player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) {
        return player == this.player || (gameWorldComponent != null && gameWorldComponent.isRole(player, ModRoles.INFECTED));
    }
    public void sync() { ModComponents.INFECTED.sync(this.player); }
    public void sync_with_all() { this.sync(); }
    @Override public void init() {
        this.infectedTicks = 0;
        this.infector = null;
        this.lastSpreadTick = 0;
        this.spreadAccelerated = false;
        this.cachedInfectorPlayer = null;
        this.infectorCheckCounter = 0;
    }
    @Override public void clear() { this.init(); }
    public void infect(Player infectorPlayer) {
        if (SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.GLITCH_ROBOT)) return;
        if (this.infectedTicks <= 0) {
            this.infectedTicks = 1;
            this.infector = infectorPlayer.getUUID();
            this.lastSpreadTick = 0;
            this.cachedInfectorPlayer = infectorPlayer;
            this.infectorCheckCounter = 0;
            this.sync();
        }
    }
    public void cure() {
        if (this.infectedTicks <= 0 && this.infector == null && !this.spreadAccelerated) { return; }
        this.infectedTicks = 0;
        this.infector = null;
        this.lastSpreadTick = 0;
        this.spreadAccelerated = false;
        this.cachedInfectorPlayer = null;
        this.infectorCheckCounter = 0;
        this.sync();
    }
    public static boolean canDieFromInfection(Player player) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null)
            return true;
        var role = gameWorld.getRole(player);
        if (role == null)
            return true;
        if (role.isKillerTeam() || role.isKiller()) { return false; }
        if (gameWorld.isRole(player, ModRoles.GLITCH_ROBOT)) { return false; }
        return true;
    }
    @Override public void clientTick() {
        if (this.infectedTicks <= 0) { return; }
        if (gameWorldComponent == null) { gameWorldComponent = SREGameWorldComponent.KEY.get(player.level()); }
        if (!gameWorldComponent.gameStatus.equals(SREGameWorldComponent.GameStatus.ACTIVE)) { return; }
        if (gameWorldComponent.isRole(player, ModRoles.INFECTED)) {
            this.infectedTicks = 0;
            return;
        }
        this.infectedTicks++;
    }
    @Override public void serverTick() {
        if (gameWorldComponent == null) { gameWorldComponent = SREGameWorldComponent.KEY.get(player.level()); }
        if (this.infectedTicks <= 0) {
            if (!gameWorldComponent.gameStatus.equals(SREGameWorldComponent.GameStatus.ACTIVE)) { return; }
            if (gameWorldComponent.isRole(player, ModRoles.INFECTED)) {
                if (this.infectedTicks > 0) { this.cure(); }
            }
            return;
        }
        if (!gameWorldComponent.gameStatus.equals(SREGameWorldComponent.GameStatus.ACTIVE)) { return; }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            this.cure();
            return;
        }
        if (gameWorldComponent.isRole(player, ModRoles.INFECTED)) {
            this.cure();
            return;
        }
        if (this.infector != null) {
            infectorCheckCounter++;
            if (infectorCheckCounter >= INFECTOR_CHECK_INTERVAL) {
                infectorCheckCounter = 0;
                cachedInfectorPlayer = player.level().getPlayerByUUID(this.infector);
                if (cachedInfectorPlayer == null || !GameUtils.isPlayerAliveAndSurvival(cachedInfectorPlayer)) {
                    this.cure();
                    return;
                }
            }
        }
        this.infectedTicks++;
        if ((this.infectedTicks % 20 == 0 && this.player.getRandom().nextInt(100) < 18) ||
                this.infectedTicks == INFECTED_KILL_TIME - 200) {
            this.player.level().playSound(null, this.player.getX(), this.player.getY(), this.player.getZ(),
                    NRSounds.INFECTED_COUGH, SoundSource.PLAYERS, 1.5f, 1f + (this.player.getRandom().nextInt(5) - 2) * 0.1f);
        }
        if (this.infectedTicks >= INFECTED_KILL_TIME) {
            if (canDieFromInfection(this.player)) {
                Player killer = this.infector != null ? player.level().getPlayerByUUID(this.infector) : null;
                GameUtils.killPlayer(this.player, true, killer, INFECTION_DEATH_REASON);
                this.cure();
                io.wifi.starrailexpress.cca.SREPlayerPoisonComponent poisonComponent = io.wifi.starrailexpress.cca.SREPlayerPoisonComponent.KEY
                        .get(this.player);
                if (poisonComponent.poisonTicks > 0) { poisonComponent.clear(); }
                if (killer != null) {
                    SREAbilityPlayerComponent abilityComponent = SREAbilityPlayerComponent.KEY.getNullable(killer);
                    if (abilityComponent != null) {
                        abilityComponent.resetAllCooldowns();
                    }
                }
            } else { this.cure(); }
            return;
        }
        if (this.infectedTicks % getSpreadInterval() == 0 && this.infectedTicks > 0) { this.spreadVirus(); }
        if (this.infectedTicks % PROGRESS_SYNC_INTERVAL == 0) { this.sync(); }
    }
    private void spreadVirus() {
        Player infectorPlayer = this.infector != null ? player.level().getPlayerByUUID(this.infector) : null;
        if (infectorPlayer == null)
            return;
        int spreadCount = 0;
        for (Player nearby : player.level().players()) {
            if (nearby == this.player)
                continue;
            if (!GameUtils.isPlayerAliveAndSurvival(nearby))
                continue;
            double distance = this.player.distanceTo(nearby);
            if (distance <= SPREAD_RADIUS && canDieFromInfection(nearby)) {
                InfectedPlayerComponent targetComponent = ModComponents.INFECTED.get(nearby);
                if (targetComponent.infectedTicks <= 0) {
                    targetComponent.infect(infectorPlayer);
                    spreadCount++;
                    nearby.level().playSound(null, nearby.getX(), nearby.getY(), nearby.getZ(),
                            SoundEvents.PANDA_SNEEZE, SoundSource.PLAYERS, 0.8f, 1f);
                    if (spreadCount >= MAX_SPREAD_COUNT) { break; }
                }
            }
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (this.infectedTicks > 0) { tag.putInt("infectedTicks", this.infectedTicks); }
        if (this.infector != null) { tag.putUUID("infector", this.infector); }
        if (this.spreadAccelerated) { tag.putBoolean("spreadAccelerated", true); }
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.infectedTicks = tag.contains("infectedTicks") ? tag.getInt("infectedTicks") : 0;
        this.infector = tag.contains("infector") ? tag.getUUID("infector") : null;
        this.spreadAccelerated = tag.getBoolean("spreadAccelerated");
    }
    @Override public void writeToNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("infectedTicks", this.infectedTicks);
        if (this.infector != null) { tag.putUUID("infector", this.infector); }
        tag.putBoolean("spreadAccelerated", this.spreadAccelerated);
    }
    @Override public void readFromNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.infectedTicks = tag.contains("infectedTicks") ? tag.getInt("infectedTicks") : 0;
        this.infector = tag.contains("infector") ? tag.getUUID("infector") : null;
        this.spreadAccelerated = tag.getBoolean("spreadAccelerated");
    }
}
