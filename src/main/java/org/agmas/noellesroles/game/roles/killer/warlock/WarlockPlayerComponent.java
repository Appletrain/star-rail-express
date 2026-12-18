// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.warlock;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi;
import io.wifi.starrailexpress.api.TargetSelectionFilter;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
public class WarlockPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<WarlockPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "warlock"), WarlockPlayerComponent.class, WarlockPlayerComponent::new);
    public static final double STEAL_RANGE = 8.0D;
    public static final int CURSE_DURATION_TICKS = 45 * 20;
    public static final double CURSE_AUTO_RANGE = 40.0D;
    public static final int CURSE_REWARD_COINS = 40;
    public static final int CURSE_ISOLATION_TICKS = 8 * 20;
    public static final int CURSE_SLOW_TICKS = 8 * 20;
    public static final float CURSE_SAN_DRAIN = 0.30F;
    public static final int DOMAIN_COOLDOWN_TICKS = 60 * 20;
    static {
        OnPlayerDeath.EVENT.register((victim, deathReason) -> rewardCurseOnDeath(victim));
    }
    private final Player player;
    public final Set<UUID> essences = new LinkedHashSet<>();
    public final Set<UUID> everStolen = new LinkedHashSet<>();
    public final Map<UUID, Long> cursedPlayers = new LinkedHashMap<>();
    public long domainCooldownEndTick;
    public boolean domainOpen;
    public long domainEndTick;
    public WarlockPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        essences.clear();
        everStolen.clear();
        cursedPlayers.clear();
        domainCooldownEndTick = 0;
        domainOpen = false;
        domainEndTick = 0;
        sync();
    }
    @Override public void clear() {
        if (player instanceof ServerPlayer sp) { WarlockDomainManager.forceEnd(sp.getUUID(), sp.server); }
        init();
    }
    public void sync() { KEY.sync(player); }
    public boolean isActiveWarlock() {
        if (player == null || player.level().isClientSide())
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        return gameWorld != null && gameWorld.isRunning() && gameWorld.isRole(player, ModRoles.WARLOCK);
    }
    public ServerPlayer aimedTarget(ServerPlayer caster) {
        var hit = ProjectileUtil.getHitResultOnViewVector(caster,
                entity -> entity instanceof ServerPlayer other && other != caster
                        && GameUtils.isPlayerAliveAndSurvival(other), STEAL_RANGE);
        if (!(hit instanceof EntityHitResult result) || !(result.getEntity() instanceof ServerPlayer target)
                || !caster.hasLineOfSight(target) || TargetSelectionFilter.isServerTargetBlocked(caster, target.getUUID())) {
            return null;
        }
        return target;
    }

    public boolean trySteal(@Nullable ServerPlayer target) {
        if (!(player instanceof ServerPlayer sp) || !isActiveWarlock())
            return false;
        if (!io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvival(sp))
            return false;
        if (target == null || target == sp || !io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvival(target)) {
            fail(sp, "message.noellesroles.warlock.steal_no_target");
            return false;
        }
        if (target.level() != sp.level() || sp.distanceTo(target) > STEAL_RANGE || !sp.hasLineOfSight(target)) {
            fail(sp, "message.noellesroles.warlock.steal_too_far");
            return false;
        }
        if (everStolen.contains(target.getUUID())) {
            fail(sp, "message.noellesroles.warlock.steal_already");
            return false;
        }
        essences.add(target.getUUID());
        everStolen.add(target.getUUID());
        sync();
        ServerLevel level = sp.serverLevel();
        level.sendParticles(ParticleTypes.SOUL, target.getX(), target.getY() + 1.0D, target.getZ(), 6, 0.25D, 0.4D, 0.25D, 0.01D);
        level.playSound(null, target.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 0.4F, 0.6F);
        sp.displayClientMessage(Component.translatable("message.noellesroles.warlock.stolen", target.getName())
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        target.displayClientMessage(Component.translatable("message.noellesroles.warlock.steal_victim_hint")
                .withStyle(ChatFormatting.DARK_GRAY), true);
        return true;
    }
    public boolean tryCurse(@Nullable ServerPlayer crosshair) {
        if (!(player instanceof ServerPlayer sp) || !isActiveWarlock())
            return false;
        if (!io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvival(sp))
            return false;
        if (essences.isEmpty()) {
            fail(sp, "message.noellesroles.warlock.no_essence");
            return false;
        }
        ServerPlayer target = null;
        if (crosshair != null && crosshair.level() == sp.level() && essences.contains(crosshair.getUUID())
                && sp.distanceToSqr(crosshair) <= CURSE_AUTO_RANGE * CURSE_AUTO_RANGE
                && !TargetSelectionFilter.isServerTargetBlocked(sp, crosshair.getUUID())
                && io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvival(crosshair)) {
            target = crosshair;
        } else {
            double best = CURSE_AUTO_RANGE * CURSE_AUTO_RANGE;
            for (UUID uuid : essences) {
                ServerPlayer candidate = sp.server.getPlayerList().getPlayer(uuid);
                if (candidate == null || candidate.level() != sp.level() || TargetSelectionFilter.isServerTargetBlocked(sp, uuid)
                        || !GameUtils.isPlayerAliveAndSurvival(candidate))
                    continue;
                double dist = sp.distanceToSqr(candidate);
                if (dist <= best) {
                    best = dist;
                    target = candidate;
                }
            }
        }
        if (target == null) {
            fail(sp, "message.noellesroles.warlock.curse_no_target");
            return false;
        }
        essences.remove(target.getUUID());
        cursedPlayers.put(target.getUUID(), sp.level().getGameTime() + CURSE_DURATION_TICKS);
        sync();
        target.addEffect(new MobEffectInstance(ModEffects.PLAYER_ISOLATION, CURSE_ISOLATION_TICKS, 0, false, false, true));
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, CURSE_SLOW_TICKS, 1, false, false, true));
        SREPlayerMoodComponent.KEY.get(target).addMood(-CURSE_SAN_DRAIN);
        target.serverLevel().playSound(null, target.blockPosition(), SoundEvents.WARDEN_HEARTBEAT,
                SoundSource.PLAYERS, 1.2F, 0.7F);
        target.displayClientMessage(Component.translatable("message.noellesroles.warlock.curse_victim_hint")
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        sp.displayClientMessage(Component.translatable("message.noellesroles.warlock.cursed", target.getName())
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        return true;
    }
    public boolean tryOpenDomainOn(@Nullable UUID victimUuid) {
        if (RoleCatalogBridgeSpi.isBlocked(getPlayer(), victimUuid, Noellesroles.id("warlock"))) return false;
        if (!(player instanceof ServerPlayer sp) || !isActiveWarlock())
            return false;
        if (!io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvival(sp))
            return false;
        long now = sp.level().getGameTime();
        if (now < domainCooldownEndTick) {
            fail(sp, "message.noellesroles.warlock.domain_cooldown");
            return false;
        }
        if (victimUuid == null || !isCursedAlive(sp, victimUuid)) {
            fail(sp, "message.noellesroles.warlock.domain_no_victims");
            return false;
        }
        ServerPlayer victim = sp.server.getPlayerList().getPlayer(victimUuid);
        if (victim == null || !io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvival(victim)) {
            fail(sp, "message.noellesroles.warlock.domain_no_victims");
            return false;
        }
        boolean opened = WarlockDomainManager.open(sp, this, victim);
        if (opened) {
            domainCooldownEndTick = now + DOMAIN_COOLDOWN_TICKS;
            sync();
        }
        return opened;
    }
    public boolean isCursedAlive(ServerPlayer warlock, UUID uuid) {
        Long end = cursedPlayers.get(uuid);
        if (end == null || warlock.level().getGameTime() >= end)
            return false;
        ServerPlayer target = warlock.server.getPlayerList().getPlayer(uuid);
        return target != null && io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvival(target);
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer sp) || !isActiveWarlock())
            return;
        long gameTime = sp.level().getGameTime();
        if (cursedPlayers.isEmpty())
            return;
        boolean changed = false;
        Iterator<Map.Entry<UUID, Long>> it = cursedPlayers.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> entry = it.next();
            if (gameTime >= entry.getValue()) {
                it.remove();
                changed = true;
                continue;
            }
            if (gameTime % 15 == 0) {
                ServerPlayer target = sp.server.getPlayerList().getPlayer(entry.getKey());
                if (target != null && io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvival(target)) {
                    target.serverLevel().sendParticles(ParticleTypes.SOUL,
                            target.getX(), target.getY() + 0.9D, target.getZ(), 2, 0.2D, 0.35D, 0.2D, 0.005D);
                }
            }
        }
        if (changed)
            sync();
    }
    private static void rewardCurseOnDeath(Player victim) {
        if (!(victim instanceof ServerPlayer sv))
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sv.level());
        if (gameWorld == null || !gameWorld.isRunning())
            return;
        if (gameWorld.isKillerTeam(sv))
            return;
        for (ServerPlayer candidate : sv.server.getPlayerList().getPlayers()) {
            if (!gameWorld.isRole(candidate, ModRoles.WARLOCK))
                continue;
            WarlockPlayerComponent comp = KEY.getNullable(candidate);
            if (comp == null)
                continue;
            Long end = comp.cursedPlayers.get(sv.getUUID());
            if (end == null || sv.level().getGameTime() >= end)
                continue;
            comp.cursedPlayers.remove(sv.getUUID());
            SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(candidate);
            shop.award(CURSE_REWARD_COINS, LedgerCategory.KILL_BOUNTY);
            shop.sync();
            candidate.displayClientMessage(Component
                    .translatable("message.noellesroles.warlock.curse_reward", CURSE_REWARD_COINS)
                    .withStyle(ChatFormatting.GOLD), true);
            comp.sync();
        }
    }
    private static void fail(ServerPlayer sp, String key) {
        sp.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.RED), true);
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider lookup) {
        ListTag list = new ListTag();
        for (UUID uuid : essences) { list.add(StringTag.valueOf(uuid.toString())); }
        tag.put("essences", list);
        ListTag cursedList = new ListTag();
        for (Map.Entry<UUID, Long> entry : cursedPlayers.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putString("uuid", entry.getKey().toString());
            c.putLong("end", entry.getValue());
            cursedList.add(c);
        }
        tag.put("cursedPlayers", cursedList);
        tag.putLong("domainCooldownEndTick", domainCooldownEndTick);
        tag.putBoolean("domainOpen", domainOpen);
        tag.putLong("domainEndTick", domainEndTick);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider lookup) {
        essences.clear();
        for (Tag entry : tag.getList("essences", Tag.TAG_STRING)) { essences.add(UUID.fromString(entry.getAsString())); }
        cursedPlayers.clear();
        for (Tag entry : tag.getList("cursedPlayers", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) entry;
            cursedPlayers.put(UUID.fromString(c.getString("uuid")), c.getLong("end"));
        }
        domainCooldownEndTick = tag.getLong("domainCooldownEndTick");
        domainOpen = tag.getBoolean("domainOpen");
        domainEndTick = tag.getLong("domainEndTick");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider lookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider lookup) {
    }
}
