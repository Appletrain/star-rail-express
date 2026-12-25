// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.undead_lord;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.content.entity.UndeadEntity;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.*;
public class UndeadLordPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<UndeadLordPlayerComponent> KEY = ModComponents.UNDEAD_LORD;
    public static final ResourceLocation INFECTION_DEATH_REASON = GameConstants.DeathReasons.UNDEAD_INFECTION;
    private final Player player;
    private final List<UUID> ownedUndead = new ArrayList<>();
    private final Map<UUID, Float> infection = new HashMap<>();
    private final Map<UUID, Integer> deathTimers = new HashMap<>();
    private final transient Map<UUID, ServerBossEvent> bossBars = new HashMap<>();
    private final transient Map<UUID, Integer> lastBossBarPct = new HashMap<>();
    private final List<FogZone> fogZones = new ArrayList<>();
    public int infectionAmpTicks = 0;
    public int summonCharmCooldown = 0;
    public int syncedUndeadCount = 0;
    public int syncedMaxUndead = 1;
    public boolean syncedAmpActive = false;
    private static final class FogZone {
        final Vec3 center;
        int ticksLeft;
        FogZone(Vec3 center, int ticksLeft) {
            this.center = center;
            this.ticksLeft = ticksLeft;
        }
    }
    public UndeadLordPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer p) { return this.player == p; }
    public void sync() { KEY.sync(this.player); }
    private NoellesRolesConfig config() { return NoellesRolesConfig.HANDLER.instance(); }
    @Override public void init() {
        cleanupEntitiesAndBossBars();
        clearState();
        sync();
    }
    @Override public void clear() {
        cleanupEntitiesAndBossBars();
        clearState();
        sync();
    }
    public void cleanupOnExit() {
        boolean hadData = !ownedUndead.isEmpty() || !bossBars.isEmpty() || !infection.isEmpty()
                || !deathTimers.isEmpty() || !fogZones.isEmpty()
                || infectionAmpTicks != 0 || summonCharmCooldown != 0;
        cleanupEntitiesAndBossBars();
        clearState();
        if (hadData) { sync(); }
    }
    private void cleanupEntitiesAndBossBars() {
        if (player.level() instanceof ServerLevel serverLevel) {
            for (UUID id : new ArrayList<>(ownedUndead)) {
                var e = serverLevel.getEntity(id);
                if (e != null) { e.discard(); }
            }
        }
        for (ServerBossEvent bar : bossBars.values()) { bar.removeAllPlayers(); }
    }
    private void clearState() {
        ownedUndead.clear();
        infection.clear();
        deathTimers.clear();
        bossBars.clear();
        lastBossBarPct.clear();
        fogZones.clear();
        infectionAmpTicks = 0;
        summonCharmCooldown = 0;
        syncedUndeadCount = 0;
        syncedMaxUndead = maxActiveUndead();
        syncedAmpActive = false;
    }
    public int getActiveUndeadCount() { return ownedUndead.size(); }
    public int maxActiveUndead() {
        SREGameWorldComponent gwc = SREGameWorldComponent.KEY.get(player.level());
        int basePlayers = (gwc != null && gwc.getStartingPlayerCount() > 0)
                ? gwc.getStartingPlayerCount()
                : player.level().players().size();
        return Math.min(4, basePlayers / 6 + 1);
    }
    public boolean canRaiseFromCorpse() { return ownedUndead.size() < maxActiveUndead(); }
    public boolean spawnUndeadAt(ServerLevel serverLevel, Vec3 pos, UUID skinUuid, int lifetimeTicks) {
        if (ownedUndead.size() >= config().undeadLordHardCap) { return false; }
        UndeadEntity undead = new UndeadEntity(ModEntities.UNDEAD, serverLevel);
        undead.moveTo(pos.x, pos.y, pos.z, player.getYRot(), 0f);
        undead.setup(player, skinUuid, lifetimeTicks);
        serverLevel.addFreshEntity(undead);
        ownedUndead.add(undead.getUUID());
        syncedUndeadCount = ownedUndead.size();
        sync();
        return true;
    }
    public void onUndeadRemoved(UUID undeadId) {
        if (ownedUndead.remove(undeadId)) {
            syncedUndeadCount = ownedUndead.size();
            sync();
        }
    }
    public void addInfection(ServerPlayer victim, float amount) {
        if (infectionAmpTicks > 0) { amount *= 2.0f; }
        float current = infection.getOrDefault(victim.getUUID(), 0f);
        float next = Math.min(100f, current + amount);
        if (next <= current) { return; }
        infection.put(victim.getUUID(), next);
        victim.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 2 * 20, 0, false, false, false));
    }
    private void addFogInfection(ServerPlayer victim, float amount) {
        float current = infection.getOrDefault(victim.getUUID(), 0f);
        infection.put(victim.getUUID(), Math.min(100f, current + amount));
    }
    public boolean trySummonCharm(int count, int lifetimeTicks) {
        if (!(player instanceof ServerPlayer sp)) { return false; }
        SREGameWorldComponent gwc = SREGameWorldComponent.KEY.get(sp.level());
        if (gwc == null || !gwc.isRunning() || !gwc.isRole(sp, ModRoles.UNDEAD_LORD)
                || !GameUtils.isPlayerAliveAndSurvival(sp)) { return false; }
        if (summonCharmCooldown > 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.undead_lord.charm_cooldown",
                    (summonCharmCooldown + 19) / 20).withStyle(ChatFormatting.RED), true);
            return false;
        }
        int capacity = maxActiveUndead() - ownedUndead.size();
        if (capacity <= 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.undead_lord.charm_full",
                    maxActiveUndead()).withStyle(ChatFormatting.RED), true);
            return false;
        }
        summonTemporaryUndead(Math.min(count, capacity), lifetimeTicks);
        summonCharmCooldown = config().undeadLordCharmCooldownSeconds * 20;
        sync();
        return true;
    }
    public void summonTemporaryUndead(int count, int lifetimeTicks) {
        if (!(player.level() instanceof ServerLevel serverLevel)) { return; }
        for (int i = 0; i < count; i++) {
            double angle = (Math.PI * 2 / Math.max(1, count)) * i;
            Vec3 pos = player.position().add(Math.cos(angle) * 1.5, 0, Math.sin(angle) * 1.5);
            spawnUndeadAt(serverLevel, pos, randomSkinUuid(serverLevel), lifetimeTicks);
        }
    }
    private UUID randomSkinUuid(ServerLevel serverLevel) {
        List<ServerPlayer> candidates = serverLevel.players().stream()
                .filter(p -> GameUtils.isPlayerAliveAndSurvival(p) && !p.getUUID().equals(player.getUUID())).toList();
        if (candidates.isEmpty()) { return player.getUUID(); }
        return candidates.get(serverLevel.random.nextInt(candidates.size())).getUUID();
    }
    public void startInfectionAmp(int ticks) {
        infectionAmpTicks = ticks;
        syncedAmpActive = true;
        sync();
    }
    public void releasePlagueFog(int ticks) { fogZones.add(new FogZone(player.position(), ticks)); }
    @Override public void clientTick() {
        if (summonCharmCooldown > 0) { summonCharmCooldown--; }
        if (infectionAmpTicks > 0) { infectionAmpTicks--; }
    }
    @Override public void serverTick() {
        if (!(player.level() instanceof ServerLevel serverLevel)) { return; }
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(serverLevel);
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                || !gameWorldComponent.isRole(player, ModRoles.UNDEAD_LORD)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            if (!bossBars.isEmpty() || !infection.isEmpty() || !deathTimers.isEmpty() || !fogZones.isEmpty()) {
                for (ServerBossEvent bar : bossBars.values()) { bar.removeAllPlayers(); }
                bossBars.clear();
                lastBossBarPct.clear();
                infection.clear();
                deathTimers.clear();
                fogZones.clear();
            }
            return;
        }
        boolean dirty = false;
        if (infectionAmpTicks > 0) {
            infectionAmpTicks--;
            if (infectionAmpTicks % 20 == 0) {
                for (UUID id : ownedUndead) {
                    if (serverLevel.getEntity(id) instanceof UndeadEntity undead) {
                        undead.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 40, 0, false, false, false));
                    }
                }
            }
            if (infectionAmpTicks == 0) {
                syncedAmpActive = false;
                dirty = true;
            }
        }
        if (summonCharmCooldown > 0) {
            summonCharmCooldown--;
            if (summonCharmCooldown == 0) { dirty = true; }
        }
        int before = ownedUndead.size();
        ownedUndead.removeIf(id -> !(serverLevel.getEntity(id) instanceof UndeadEntity));
        if (ownedUndead.size() != before) {
            syncedUndeadCount = ownedUndead.size();
            dirty = true;
        }
        int max = maxActiveUndead();
        if (max != syncedMaxUndead) {
            syncedMaxUndead = max;
            dirty = true;
        }
        tickFogZones(serverLevel, gameWorldComponent);
        tickInfection(serverLevel, gameWorldComponent);
        if (dirty || ((summonCharmCooldown > 0 || infectionAmpTicks > 0) && serverLevel.getGameTime() % 200 == 0)) { sync(); }
    }
    private void tickFogZones(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent) {
        if (fogZones.isEmpty()) { return; }
        float radius = (float) config().undeadLordFogRadius;
        Iterator<FogZone> it = fogZones.iterator();
        while (it.hasNext()) {
            FogZone zone = it.next();
            zone.ticksLeft--;
            if (zone.ticksLeft <= 0) {
                it.remove();
                continue;
            }
            if (serverLevel.getGameTime() % 5 == 0) {
                serverLevel.sendParticles(ParticleTypes.WITCH, zone.center.x, zone.center.y + 1.0, zone.center.z, 6,
                        radius * 0.5, 0.6, radius * 0.5, 0.01);
            }
            if (serverLevel.getGameTime() % 20 == 0) {
                for (ServerPlayer p : serverLevel.players()) {
                    if (p.gameMode.getGameModeForPlayer() != GameType.ADVENTURE) { continue; }
                    if (!GameUtils.isPlayerAliveAndSurvival(p)) { continue; }
                    if (p.getUUID().equals(player.getUUID())) { continue; }
                    if (!canDieFromInfection(gameWorldComponent, p)) { continue; }
                    if (p.position().distanceToSqr(zone.center) <= radius * radius) {
                        addFogInfection(p, (float) config().undeadLordFogInfectPerSecond);
                        p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.CONFUSION, 4 * 20, 0, false, false, false));
                    }
                }
            }
        }
    }
    private void tickInfection(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent) {
        float decayPerTick = (float) config().undeadLordInfectionDecayPerSecond / 20f;
        Iterator<Map.Entry<UUID, Float>> it = infection.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Float> entry = it.next();
            UUID victimId = entry.getKey();
            ServerPlayer victim = serverLevel.getServer().getPlayerList().getPlayer(victimId);
            if (victim == null || !GameUtils.isPlayerAliveAndSurvival(victim)
                    || victim.gameMode.getGameModeForPlayer() != GameType.ADVENTURE) {
                removeBossBar(victimId);
                deathTimers.remove(victimId);
                it.remove();
                continue;
            }
            float value = entry.getValue();
            boolean canDie = canDieFromInfection(gameWorldComponent, victim);
            if (value >= 100f && canDie && !deathTimers.containsKey(victimId)) {
                deathTimers.put(victimId, config().undeadLordInfectionDeathDelaySeconds * 20);
                victim.displayClientMessage(Component.translatable("message.noellesroles.undead_lord.infection_full")
                                .withStyle(ChatFormatting.DARK_RED), true);
            }
            if (deathTimers.containsKey(victimId)) {
                int t = deathTimers.get(victimId) - 1;
                if (t <= 0) {
                    convertToUndead(serverLevel, victim);
                    deathTimers.remove(victimId);
                    removeBossBar(victimId);
                    it.remove();
                    continue;
                }
                deathTimers.put(victimId, t);
            } else {
                value = Math.max(0f, value - decayPerTick);
                entry.setValue(value);
            }
            if (value <= 0f && !deathTimers.containsKey(victimId)) {
                removeBossBar(victimId);
                it.remove();
                continue;
            }
            updateBossBar(victim, value);
        }
    }
    private void convertToUndead(ServerLevel serverLevel, ServerPlayer victim) {
        Vec3 pos = victim.position();
        UUID skin = victim.getUUID();
        boolean canRaise = ownedUndead.size() < maxActiveUndead();
        serverLevel.players().forEach(a -> a.playNotifySound(SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 0.6f, 1.4f));
        if (canRaise) {
            GameUtils.forceKillPlayer(victim, false, player, INFECTION_DEATH_REASON);
            if (GameUtils.isPlayerEliminatedIgnoreShitSplit(victim)
                    && spawnUndeadAt(serverLevel, pos, skin, UndeadEntity.DEFAULT_LIFETIME)) {
                awardConversionReward();
            }
        } else {
            GameUtils.forceKillPlayer(victim, true, player, INFECTION_DEATH_REASON);
        }
    }
    private void awardConversionReward() {
        if (!(player instanceof ServerPlayer lord)) { return; }
        int reward = GameConstants.getMoneyPerKill();
        if (reward <= 0) { return; }
        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(lord);
        shop.award(reward, LedgerCategory.KILL_BOUNTY);
    }
    private void updateBossBar(ServerPlayer victim, float value) {
        int displayPct = (int) value;
        float progress = Math.max(0f, Math.min(1f, value / 100f));
        ServerBossEvent bar = bossBars.get(victim.getUUID());
        if (bar == null) {
            bar = new ServerBossEvent(infectionTitle(value),
                    BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
            bar.setProgress(progress);
            bar.addPlayer(victim);
            bossBars.put(victim.getUUID(), bar);
            lastBossBarPct.put(victim.getUUID(), displayPct);
            return;
        }
        Integer prevPct = lastBossBarPct.get(victim.getUUID());
        if (prevPct == null || prevPct != displayPct) {
            bar.setName(infectionTitle(value));
            lastBossBarPct.put(victim.getUUID(), displayPct);
        }
        if (Math.abs(bar.getProgress() - progress) >= 0.005f) {
            bar.setProgress(progress);
        }
        if (!bar.getPlayers().contains(victim)) {
            bar.addPlayer(victim);
        }
    }
    private Component infectionTitle(float value) {
        return Component.translatable("hud.noellesroles.undead_lord.infection_bar", (int) value);
    }
    private void removeBossBar(UUID victimId) {
        lastBossBarPct.remove(victimId);
        ServerBossEvent bar = bossBars.remove(victimId);
        if (bar != null) { bar.removeAllPlayers(); }
    }
    public static boolean canDieFromInfection(SREGameWorldComponent gameWorldComponent, Player p) {
        if (gameWorldComponent == null) { return true; }
        var role = gameWorldComponent.getRole(p);
        if (role == null) { return true; }
        return !(role.isKillerTeam() || role.isKiller());
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("undeadCount", syncedUndeadCount);
        tag.putInt("maxUndead", syncedMaxUndead);
        tag.putBoolean("ampActive", syncedAmpActive);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        syncedUndeadCount = tag.getInt("undeadCount");
        syncedMaxUndead = tag.getInt("maxUndead");
        syncedAmpActive = tag.getBoolean("ampActive");
    }
    @Override public void writeToNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
