// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.wraith_assassin;
import io.wifi.starrailexpress.api.SwallowEvents;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.AllowPlayerOpenLockedDoor;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import io.wifi.starrailexpress.game.ServerDisconnect;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.item.InferiorLockpickItem;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.*;
public class WraithAssassinPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<WraithAssassinPlayerComponent> KEY = ModComponents.WRAITH_ASSASSIN;
    public static final int MAX_ENERGY = 1000;
    public static final int LOW_SAN_BLUE = 20;
    public static final int LOW_SAN_YELLOW = 30;
    public static final int LOW_SAN_OUTLINE = 30;
    public static final int LOW_SAN_VISIBLE = 40;
    public static final int ASSAULT_COST = 40;
    public static final int WAIL_COST = 110;
    public static final int MANIFEST_COST = 320;
    public static final int MANIFEST_TICKS = 15 * 20;
    public static final int PANIC_TICKS = 8 * 20;
    public static final int WAIL_RADIUS = 12;
    public static final int WAIL_SAN_DAMAGE = 25;
    public static final int WAIL_SELF_STUN_TICKS = 10;
    public static final int DRAIN_RADIUS = 7;
    public static final int DRAIN_SAN_AMOUNT = 20;
    public static final int MAX_DRAIN_ENERGY_PER_EVENT = 25;
    public static final int DRAIN_COOLDOWN_TICKS = 30 * 20;
    public static final int PASSIVE_DRAIN_INTERVAL = 10 * 20;
    public static final int PASSIVE_DRAIN_AMOUNT = 6;
    public static final int FLOAT_DURATION = 40;
    public static final double DASH_SPEED_NORMAL = 2.0;
    public static final double DASH_SPEED_MANIFEST = 3.5;
    public static final ResourceLocation DEATH_REASON = Noellesroles.id("wraith_assault");
    private final Player player;
    public int energy;
    public int manifestTicks;
    public int drainCooldownTicks;
    private int heartbeatTimer;
    private int passiveDrainTimer;
    private final Map<UUID, Integer> floatingTargets = new HashMap<>();
    public WraithAssassinPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer target) { return this.player == target; }
    public void sync() { KEY.sync(this.player); }
    @Override public void init() {
        clearFloatingTargets(true);
        removeWraithEffects();
        energy = 0;
        manifestTicks = 0;
        drainCooldownTicks = 0;
        heartbeatTimer = 0;
        passiveDrainTimer = 0;
        sync();
    }
    @Override public void clear() {
        init();
    }
    public void cleanupOnExit() {
        boolean hadState = !floatingTargets.isEmpty() || manifestTicks > 0 || drainCooldownTicks > 0 || energy > 0
                || player.hasEffect(ModEffects.WRAITH_DIMENSION) || player.hasEffect(ModEffects.WRAITH_MANIFEST);
        clearFloatingTargets(true);
        removeWraithEffects();
        manifestTicks = 0;
        drainCooldownTicks = 0;
        energy = 0;
        heartbeatTimer = 0;
        passiveDrainTimer = 0;
        if (hadState) { sync(); }
    }
    private static void removeFloatingEffects(Player target) {
        if (target == null) return;
        target.removeEffect(MobEffects.LEVITATION);
        target.removeEffect(ModEffects.SKILL_BANED);
        target.removeEffect(ModEffects.MOVE_BANED);
        target.removeEffect(ModEffects.USED_BANED);
    }
    private void clearFloatingTargets(boolean removeEffects) {
        if (removeEffects && !floatingTargets.isEmpty()) {
            for (UUID targetId : floatingTargets.keySet()) {
                Player target = player.getServer() != null
                        ? player.getServer().getPlayerList().getPlayer(targetId)
                        : player.level().getPlayerByUUID(targetId);
                if (target != null) { removeFloatingEffects(target); }
            }
        }
        floatingTargets.clear();
    }
    public boolean isManifested() { return manifestTicks > 0; }
    public boolean isInDimension() {
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(player.level());
        return gw != null && gw.isRole(player, ModRoles.WRAITH_ASSASSIN) && !isManifested();
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) { return; }
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(player.level());
        if (gw == null || !gw.isRunning() || !gw.isRole(player, ModRoles.WRAITH_ASSASSIN)) {
            cleanupOnExit();
            return;
        }
        // Captivity pauses the role even for Taotie spectators. Never replay a pending execution on release.
        if (SwallowEvents.isSwallowed(sp)) {
            if (!floatingTargets.isEmpty()) clearFloatingTargets(true);
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(sp)) {
            cleanupOnExit();
            return;
        }
        if (drainCooldownTicks > 0) {
            drainCooldownTicks--;
            if (drainCooldownTicks == 0 || drainCooldownTicks % 20 == 0) { sync(); }
        }
        if (manifestTicks > 0) {
            manifestTicks--;
            applyManifestEffects();
            if (manifestTicks == 0) {
                applyDimensionEffects();
                sync();
            }
        } else { applyDimensionEffects(); }
        applyLowSanNearbyPressure(sp);
        applyVisibleParticles(sp);
        tickPassiveDrain(sp);
        heartbeatTimer++;
        tickFloatingTargets(sp);
    }
    private void tickFloatingTargets(ServerPlayer self) {
        if (floatingTargets.isEmpty()) return;
        ServerLevel level = self.serverLevel();
        Iterator<Map.Entry<UUID, Integer>> it = floatingTargets.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> entry = it.next();
            int remaining = entry.getValue() - 1;
            if (remaining <= 0) {
                Player target = level.getPlayerByUUID(entry.getKey());
                if (target != null && GameUtils.isPlayerAliveAndSurvival(target)) {
                    Vec3 pos = target.position().add(0, target.getBbHeight() / 2, 0);
                    for (int i = 0; i < 16; i++) {
                        double angle = Math.random() * Math.PI * 2;
                        double pitch = Math.acos(2 * Math.random() - 1);
                        double speed = 0.3 + Math.random() * 0.7;
                        level.sendParticles(DustParticleOptions.REDSTONE, pos.x, pos.y, pos.z, 1,
                                Math.sin(pitch) * Math.cos(angle) * speed, Math.sin(pitch) * Math.sin(angle) * speed,
                                Math.cos(pitch) * speed, 0.5d);
                    }
                    for (int ring = 0; ring < 3; ring++) {
                        double ringRadius = 0.4 + ring * 0.5;
                        for (int j = 0; j < 16; j++) {
                            double ringAngle = (2 * Math.PI * j) / 16;
                            level.sendParticles(DustParticleOptions.REDSTONE, pos.x + Math.cos(ringAngle) * ringRadius,
                                    pos.y + ring * 0.3, pos.z + Math.sin(ringAngle) * ringRadius, 1, 0, 0.05, 0, 0.5d);
                        }
                    }
                    level.playSound(null, target.blockPosition(), SoundEvents.WARDEN_DEATH, SoundSource.HOSTILE, 1.2f, 0.6f);
                    GameUtils.forceKillPlayer(target, true, self, DEATH_REASON);
                }
                it.remove();
            } else { entry.setValue(remaining); }
        }
    }
    private void applyDimensionEffects() {
        if (player.hasEffect(ModEffects.WRAITH_MANIFEST)) { player.removeEffect(ModEffects.WRAITH_MANIFEST); }
        MobEffectInstance marker = player.getEffect(ModEffects.WRAITH_DIMENSION);
        if (marker != null && marker.getDuration() > 30 && player.hasEffect(MobEffects.INVISIBILITY)
                && player.hasEffect(ModEffects.NO_COLLIDE) && player.hasEffect(ModEffects.FOOTSTEP_VANISH)) {
            return;
        }
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0, true, false, false));
        player.addEffect(new MobEffectInstance(ModEffects.WRAITH_DIMENSION, 60, 0, true, false, false));
        player.addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE, 60, 0, true, false, false));
        player.addEffect(new MobEffectInstance(ModEffects.FOOTSTEP_VANISH, 60, 0, true, false, false));
    }
    private void applyManifestEffects() {
        if (player.hasEffect(MobEffects.INVISIBILITY)) { player.removeEffect(MobEffects.INVISIBILITY); }
        MobEffectInstance marker = player.getEffect(ModEffects.WRAITH_MANIFEST);
        if (marker != null && marker.getDuration() > 30 && player.hasEffect(ModEffects.WRAITH_DIMENSION)
                && player.hasEffect(ModEffects.NO_COLLIDE)) {
            return;
        }
        player.addEffect(new MobEffectInstance(ModEffects.WRAITH_DIMENSION, 60, 0, true, false, false));
        player.addEffect(new MobEffectInstance(ModEffects.WRAITH_MANIFEST, 60, 0, true, false, false));
        player.addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE, 60, 0, true, false, false));
    }
    private void removeWraithEffects() {
        player.removeEffect(MobEffects.INVISIBILITY);
        player.removeEffect(ModEffects.WRAITH_DIMENSION);
        player.removeEffect(ModEffects.WRAITH_MANIFEST);
        player.removeEffect(ModEffects.NO_COLLIDE);
        player.removeEffect(ModEffects.FOOTSTEP_VANISH);
    }
    private void applyLowSanNearbyPressure(ServerPlayer self) {
        ServerLevel level = self.serverLevel();
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(level);
        for (ServerPlayer target : level.players()) {
            if (target == self || !GameUtils.isPlayerAliveAndSurvival(target) || gw.isKillerTeam(target)) { continue; }
            if (target.distanceToSqr(self) > 8 * 8 || getSan(target) >= LOW_SAN_BLUE) { continue; }
            target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false, true));
            if (heartbeatTimer % 20 == 0) {
                target.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 0.8f, 0.8f);
            }
        }
    }
    private void applyVisibleParticles(ServerPlayer self) {
        ServerLevel level = self.serverLevel();
        boolean nearLowSan = false;
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(level);
        for (ServerPlayer p : level.players()) {
            if (p == self || !GameUtils.isPlayerAliveAndSurvival(p) || gw.isKillerTeam(p)) { continue; }
            if (p.distanceToSqr(self) > 12 * 12) { continue; }
            if (getSan(p) < LOW_SAN_VISIBLE) {
                nearLowSan = true;
                break;
            }
        }
        if (nearLowSan && level.getGameTime() % 4 == 0) {
            double a = Math.random() * Math.PI * 2;
            double r = 0.6 + Math.random() * 0.4;
            level.sendParticles(DustParticleOptions.REDSTONE, self.getX() + Math.cos(a) * r,
                    self.getY() + 0.1 + Math.random() * self.getBbHeight(), self.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0.5d);
        }
    }
    private void tickPassiveDrain(ServerPlayer self) {
        passiveDrainTimer++;
        if (passiveDrainTimer < PASSIVE_DRAIN_INTERVAL) { return; }
        passiveDrainTimer = 0;
        ServerLevel level = self.serverLevel();
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(level);
        int totalDrained = 0;
        for (ServerPlayer target : level.players()) {
            if (target == self || !GameUtils.isPlayerAliveAndSurvival(target) || gw.isKillerTeam(target)) { continue; }
            if (target.distanceToSqr(self) > DRAIN_RADIUS * DRAIN_RADIUS) { continue; }
            totalDrained += drainSan(target, PASSIVE_DRAIN_AMOUNT);
        }
        if (totalDrained > 0) addEnergy(Math.min(totalDrained, MAX_DRAIN_ENERGY_PER_EVENT));
    }

    // Fake mood, immunity and modifiers can make the actual loss smaller than requested.
    private static int drainSan(Player target, int amount) {
        if (SwallowEvents.isSwallowed(target)) return 0;
        int before = getSan(target);
        if (before <= 0) return 0;
        addSan(target, -Math.min(amount, before));
        return Math.clamp(before - getSan(target), 0, amount);
    }
    public boolean addEnergy(int amount) {
        if (amount <= 0 || SwallowEvents.isSwallowed(player)) { return false; }
        energy = Mth.clamp(energy + amount, 0, MAX_ENERGY);
        sync();
        return true;
    }
    public float getEnergyPercent() { return Mth.clamp(energy / (float) MAX_ENERGY, 0.0f, 1.0f); }
    private boolean spendEnergy(ServerPlayer player, int amount) {
        if (SwallowEvents.isSwallowed(player)) return false;
        if (energy < amount) {
            player.displayClientMessage(Component.translatable("message.noellesroles.wraith_assassin.not_enough_energy",
                    amount, energy).withStyle(ChatFormatting.RED), true);
            return false;
        }
        energy -= amount;
        sync();
        return true;
    }
    public boolean useAssault(ServerPlayer self) {
        SREGameWorldComponent gwCheck = SREGameWorldComponent.KEY.get(self.level());
        if (gwCheck == null || !gwCheck.isRunning() || !gwCheck.isRole(self, ModRoles.WRAITH_ASSASSIN)
                || !GameUtils.isPlayerAliveAndSurvival(self)) { return false; }
        if (!spendEnergy(self, ASSAULT_COST)) { return false; }
        ServerLevel level = self.serverLevel();
        Vec3 start = self.position();
        Vec3 eyeStart = self.getEyePosition();
        Vec3 look = self.getLookAngle().normalize();
        double maxDistance = isManifested() ? 10.0D : 6.0D;
        BlockHitResult wallHit = level.clip(new ClipContext(eyeStart, eyeStart.add(look.scale(maxDistance)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, self));
        double distance = wallHit.getType() == HitResult.Type.BLOCK
                ? Math.max(0.0D, wallHit.getLocation().distanceTo(eyeStart) - 0.3D)
                : maxDistance;
        double dashSpeed = isManifested() ? DASH_SPEED_MANIFEST : DASH_SPEED_NORMAL;
        Set<UUID> hit = new HashSet<>();
        for (int i = 1; i <= 12; i++) {
            Vec3 pos = start.add(look.scale(distance * i / 12.0D));
            for (ServerPlayer target : level.getEntitiesOfClass(ServerPlayer.class, new AABB(pos, pos).inflate(0.9D))) {
                if (target == self || hit.contains(target.getUUID()) || !GameUtils.isPlayerAliveAndSurvival(target)) {
                    continue;
                }
                if (!self.hasLineOfSight(target)) { continue; }
                if (!isManifested()) {
                    if (gwCheck.isKillerTeam(target)) { continue; }
                    if (getSan(target) >= LOW_SAN_BLUE) { continue; }
                }
                hit.add(target.getUUID());
                assaultHit(self, target);
            }
        }
        Vec3 dashVector = look.scale(dashSpeed);
        Vec3 actualDash = new Vec3(dashVector.x, Math.max(dashVector.y, 0.15), dashVector.z);
        self.setDeltaMovement(actualDash);
        self.hurtMarked = true;
        self.connection.send(new ClientboundSetEntityMotionPacket(self.getId(), actualDash));
        self.fallDistance = 0f;
        for (int i = 0; i < 20; i++) {
            double progress = (double) i / 20;
            Vec3 trailPos = start.add(look.scale(distance * progress));
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.SOUL_FIRE_FLAME,
                    trailPos.x, trailPos.y + self.getBbHeight() * 0.5, trailPos.z, 3, 0.15, 0.15, 0.15, 0.02);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.SMOKE, trailPos.x, trailPos.y + 0.1, trailPos.z,
                    1, 0.05, 0.02, 0.05, 0.01);
        }
        level.playSound(null, self.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.0f, 1.4f);
        return true;
    }
    private void assaultHit(ServerPlayer self, ServerPlayer target) {
        target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, FLOAT_DURATION, 1, false, true, true));
        target.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, FLOAT_DURATION + 10, 0, false, true, true));
        target.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, FLOAT_DURATION + 10, 0, false, true, true));
        target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, FLOAT_DURATION + 10, 0, false, true, true));
        floatingTargets.put(target.getUUID(), FLOAT_DURATION);
        target.playNotifySound(SoundEvents.WARDEN_ATTACK_IMPACT, SoundSource.HOSTILE, 1.0f, 0.7f);
        target.playNotifySound(SoundEvents.SOUL_ESCAPE.value(), SoundSource.HOSTILE, 0.6f, 0.5f);
        Vec3 hitPos = target.position().add(0, target.getBbHeight() / 2, 0);
        self.serverLevel().sendParticles(DustParticleOptions.REDSTONE, hitPos.x, hitPos.y, hitPos.z, 20, 0.3, 0.3, 0.3, 0.3d);
    }
    public boolean useWail(ServerPlayer self) {
        if (!spendEnergy(self, WAIL_COST)) { return false; }
        ServerLevel level = self.serverLevel();
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(level);
        self.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, WAIL_SELF_STUN_TICKS, 0, false, false, false));
        self.addEffect(new MobEffectInstance(ModEffects.USED_BANED, WAIL_SELF_STUN_TICKS, 0, false, false, false));
        Vec3 selfPos = self.position().add(0, self.getBbHeight() / 2, 0);
        for (int i = 0; i < 20; i++) {
            double angle = Math.random() * Math.PI * 2;
            double pitch = Math.acos(2 * Math.random() - 1);
            level.sendParticles(DustParticleOptions.REDSTONE, selfPos.x + Math.cos(angle) * WAIL_RADIUS * Math.sin(pitch),
                    selfPos.y + WAIL_RADIUS * Math.cos(pitch), selfPos.z + Math.sin(angle) * WAIL_RADIUS * Math.sin(pitch),
                    1, 0.05, 0.05, 0.05, 0.01);
        }
        for (ServerPlayer target : level.players()) {
            if (target == self || !GameUtils.isPlayerAliveAndSurvival(target) || gw.isKillerTeam(target)
                    || target.distanceToSqr(self) > WAIL_RADIUS * WAIL_RADIUS) { continue; }
            addSan(target, -WAIL_SAN_DAMAGE);
            target.addEffect(new MobEffectInstance(MobEffects.CONFUSION, PANIC_TICKS, 2, false, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, PANIC_TICKS, 0, false, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 4 * 20, 0, false, false, true));
            target.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.0f, 0.55f);
        }
        level.playSound(null, self.blockPosition(), SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 1.8f, 0.55f);
        return true;
    }
    public boolean useManifest(ServerPlayer self) {
        if (!spendEnergy(self, MANIFEST_COST)) { return false; }
        manifestTicks = MANIFEST_TICKS;
        applyManifestEffects();
        sync();
        self.serverLevel().playSound(null, self.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.0f, 0.85f);
        return true;
    }
    public boolean buyDrain(ServerPlayer self) {
        if (SwallowEvents.isSwallowed(self)) return false;
        if (drainCooldownTicks > 0) {
            self.displayClientMessage(Component.translatable("message.noellesroles.wraith_assassin.drain_cooldown",
                    Mth.ceil(drainCooldownTicks / 20.0f)).withStyle(ChatFormatting.RED), true);
            return false;
        }
        ServerLevel level = self.serverLevel();
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(level);
        int totalDrained = 0;
        int targetCount = 0;
        for (ServerPlayer p : level.players()) {
            if (p == self || !GameUtils.isPlayerAliveAndSurvival(p) || gw.isKillerTeam(p)) { continue; }
            if (p.distanceToSqr(self) <= DRAIN_RADIUS * DRAIN_RADIUS) {
                int drained = drainSan(p, DRAIN_SAN_AMOUNT);
                if (drained == 0) continue;
                totalDrained += drained;
                targetCount++;
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 3 * 20, 0, false, false, true));
                p.playNotifySound(SoundEvents.WARDEN_NEARBY_CLOSEST, SoundSource.HOSTILE, 1.0f, 0.75f);
            }
        }
        if (totalDrained <= 0) {
            self.displayClientMessage(Component.translatable("message.noellesroles.wraith_assassin.no_drain_target")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        drainCooldownTicks = DRAIN_COOLDOWN_TICKS;
        addEnergy(Math.min(totalDrained, MAX_DRAIN_ENERGY_PER_EVENT));
        self.displayClientMessage(Component.translatable("message.noellesroles.wraith_assassin.drain_area",
                Math.min(totalDrained, MAX_DRAIN_ENERGY_PER_EVENT), targetCount).withStyle(ChatFormatting.DARK_PURPLE), true);
        return true;
    }
    public void playConversionCue(ServerPlayer self) {
        for (ServerPlayer p : self.serverLevel().players()) {
            if (p == self || getSan(p) >= LOW_SAN_YELLOW || p.distanceToSqr(self) > 12 * 12) { continue; }
            p.connection.send(new ClientboundSoundPacket(SoundEvents.SOUL_ESCAPE,
                    SoundSource.HOSTILE, self.getX(), self.getY(), self.getZ(), 0.9f, 0.65f, self.getRandom().nextLong()));
        }
    }
    public static int getSan(Player p) {
        return Mth.clamp(Math.round(SREPlayerMoodComponent.KEY.get(p).getMood() * 100.0f), 0, 100);
    }
    public static void addSan(Player p, int amount) { SREPlayerMoodComponent.KEY.get(p).addMood(amount / 100.0f); }
    public static boolean shouldOutlineWraith(Player viewer, Player target) {
        return viewer != target && target.hasEffect(ModEffects.WRAITH_DIMENSION)
                && !SREGameWorldComponent.KEY.get(viewer.level()).isKillerTeam(viewer)
                && getSan(viewer) < LOW_SAN_OUTLINE;
    }
    public static boolean canPerceiveWraith(Player viewer) {
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(viewer.level());
        return gw.isKillerTeam(viewer) || getSan(viewer) < LOW_SAN_VISIBLE;
    }
    private static boolean canAttackWraith(Player attacker, Player wraith) {
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(wraith.level());
        var comp = KEY.getNullable(wraith);
        if (comp == null) return true;
        if (comp.isManifested()) return true;
        if (gw.isKillerTeam(attacker)) return true;
        if (!gw.isInnocent(attacker)) return true;
        return getSan(attacker) < LOW_SAN_BLUE;
    }
    private static boolean eventsRegistered = false;
    public static void registerEvents() {
        if (eventsRegistered) return;
        eventsRegistered = true;
        AttackEntityCallback.EVENT.register((attacker, level, hand, entity, hitResult) -> {
            if (level.isClientSide || !(attacker instanceof ServerPlayer serverAttacker)) { return InteractionResult.PASS; }
            if (!(entity instanceof ServerPlayer target)) { return InteractionResult.PASS; }
            if (!GameUtils.isPlayerAliveAndSurvival(target) || !GameUtils.isPlayerAliveAndSurvival(serverAttacker)) {
                return InteractionResult.PASS;
            }
            SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(level);
            if (!gw.isRole(target, ModRoles.WRAITH_ASSASSIN)) { return InteractionResult.PASS; }
            if (!canAttackWraith(serverAttacker, target)) {
                serverAttacker.displayClientMessage(Component.translatable("message.noellesroles.wraith_assassin.cannot_attack")
                                .withStyle(ChatFormatting.DARK_RED), true);
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (killer == null) return true;
            SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(victim.level());
            if (gw.isRole(killer, ModRoles.WRAITH_ASSASSIN)) {
                var comp = KEY.getNullable(killer);
                if (comp != null && comp.isInDimension() && !DEATH_REASON.equals(deathReason)) { return false; }
            }
            if (gw.isRole(victim, ModRoles.WRAITH_ASSASSIN) && !DEATH_REASON.equals(deathReason)) {
                if (!canAttackWraith(killer, victim)) { return false; }
            }
            return true;
        });
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            removeFloatingEffects(victim);
            WraithAssassinPlayerComponent comp = KEY.getNullable(victim);
            if (comp != null) { comp.cleanupOnExit(); }
        });
        ModdedRoleRemoved.EVENT.register((player, role) -> {
            if (RoleUtils.compareRole(role, ModRoles.WRAITH_ASSASSIN)) {
                WraithAssassinPlayerComponent comp = KEY.getNullable(player);
                if (comp != null) { comp.cleanupOnExit(); }
            }
        });
        ServerDisconnect.round((handler, server) -> {
            ServerPlayer sp = handler.getPlayer();
            if (sp == null) return;
            removeFloatingEffects(sp);
            WraithAssassinPlayerComponent comp = KEY.getNullable(sp);
            if (comp != null) { comp.cleanupOnExit(); }
        });
        AllowPlayerOpenLockedDoor.EVENT.register(entity -> {
            if (!(entity instanceof Player player)) { return false; }
            ItemStack stack = player.getMainHandItem();
            if (!stack.is(ModItems.INFERIOR_LOCKPICK)) { return false; }
            if (player.getCooldowns().isOnCooldown(stack.getItem())) { return false; }
            if (!player.isCreative()) {
                player.getCooldowns().addCooldown(stack.getItem(), InferiorLockpickItem.COOLDOWN_TICKS);
            }
            player.playNotifySound(SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 0.5f, 1.8f);
            return true;
        });
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register(WraithAssassinPlayerComponent::filterChat);
    }
    private static boolean filterChat(PlayerChatMessage message, ServerPlayer sender,
            net.minecraft.network.chat.ChatType.Bound bound) {
        var comp = KEY.getNullable(sender);
        if (comp == null || !SREGameWorldComponent.KEY.get(sender.level()).isRole(sender, ModRoles.WRAITH_ASSASSIN)
                || comp.isManifested()) { return true; }
        Component rendered = Component.literal("<").append(sender.getDisplayName()).append("> ")
                .append(message.decoratedContent());
        for (ServerPlayer receiver : sender.serverLevel().players()) {
            if (receiver == sender || canPerceiveWraith(receiver)) {
                receiver.sendSystemMessage(rendered.copy().withStyle(ChatFormatting.DARK_AQUA));
            }
        }
        return false;
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("energy", energy);
        tag.putInt("manifestTicks", manifestTicks);
        tag.putInt("drainCooldownTicks", drainCooldownTicks);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        energy = tag.getInt("energy");
        manifestTicks = tag.getInt("manifestTicks");
        drainCooldownTicks = tag.getInt("drainCooldownTicks");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
