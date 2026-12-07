// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.salted_fish;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import org.agmas.noellesroles.content.entity.SaltedFishBodyEntity;
import org.agmas.noellesroles.init.ModEntities;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.UUID;
public class SaltedFishPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<SaltedFishPlayerComponent> KEY = ModComponents.SALTED_FISH;
    public static final ResourceLocation SKILL_ID = Noellesroles.id("salted_fish_sunbathe");
    public static final int ACTIVE_TICKS = 80 * 20;
    public static final int COOLDOWN_TICKS = 40 * 20;
    public static final int SIDE_INTERVAL_TICKS = 20 * 20;
    public static final int FLIP_TICKS = 20;
    private final Player player;
    public int activeTicks = 0;
    public int cooldownTicks = 0;
    public int flipTicks = 0;
    public int side = 0;
    public int previousSide = 0;
    public float sunYaw = 0;
    private UUID fakeBodyUuid = null;
    private static boolean eventsRegistered = false;
    static { registerEvents(); }
    public static void registerEvents() {
        if (eventsRegistered) { return; }
        eventsRegistered = true;
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            SaltedFishPlayerComponent comp = KEY.getNullable(handler.player);
            if (comp != null && (comp.activeTicks > 0 || comp.fakeBodyUuid != null)) {
                comp.discardFakeBody();
                comp.clearRestraints();
                comp.activeTicks = 0;
                comp.flipTicks = 0;
                comp.cooldownTicks = 0;
                CollisionRuntimeCache.invalidateEntity(handler.player);
            }
        });
        OnGameEnd.EVENT.register((level, gameWorld) -> {
            if (level == null) { return; }
            for (ServerPlayer sp : level.players()) {
                SaltedFishPlayerComponent comp = KEY.getNullable(sp);
                if (comp != null && (comp.activeTicks > 0 || comp.fakeBodyUuid != null)) {
                    comp.init();
                }
            }
        });
    }
    public SaltedFishPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer target) { return target.level() == player.level(); }
    public void sync() {
        if (player != null && !player.level().isClientSide()) { KEY.sync(player); }
    }
    @Override public void init() {
        discardFakeBody();
        boolean wasActive = activeTicks > 0;
        activeTicks = 0;
        cooldownTicks = 0;
        flipTicks = 0;
        side = 0;
        previousSide = 0;
        sunYaw = 0.0f;
        fakeBodyUuid = null;
        if (wasActive) {
            clearRestraints();
            CollisionRuntimeCache.invalidateEntity(this.player);
        }
        sync();
    }
    @Override public void clear() { init(); }
    public boolean isActive() { return activeTicks > 0; }
    public boolean useSkill(ServerPlayer sp) {
        if (!GameUtils.isPlayerAliveAndSurvival(sp)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.SALTED_FISH)) { return false; }
        if (activeTicks > 0) {
            finishActive(sp);
            return true;
        }
        if (cooldownTicks > 0) {
            sp.displayClientMessage(Component.translatable("message.sre.skill.cooldown",
                    String.format("%.1f", cooldownTicks / 20.0F)).withStyle(ChatFormatting.RED), true);
            return false;
        }
        activeTicks = ACTIVE_TICKS;
        CollisionRuntimeCache.invalidateEntity(this.player);
        flipTicks = 0;
        side = 0;
        previousSide = 0;
        updateSunYaw(sp.serverLevel());
        spawnFakeBody(sp);
        applyRestraints();
        sync();
        sp.serverLevel().playSound(null, sp.blockPosition(), SoundEvents.WOOL_PLACE, SoundSource.PLAYERS, 1.0f, 0.75f);
        sp.displayClientMessage(Component.translatable("message.noellesroles.salted_fish.start")
                .withStyle(ChatFormatting.GOLD), true);
        return true;
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.SALTED_FISH) || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            if (activeTicks > 0) {
                discardFakeBody();
                clearRestraints();
                activeTicks = 0;
                flipTicks = 0;
                CollisionRuntimeCache.invalidateEntity(this.player);
                sync();
            }
            tickCooldown();
            return;
        }
        if (activeTicks > 0) {
            tickActive(sp);
        } else { tickCooldown(); }
    }
    private void tickActive(ServerPlayer sp) {
        PlayerBodyEntity fakeBody = getFakeBody(sp.serverLevel());
        if (fakeBody == null || !fakeBody.isAlive() || fakeBody.isRemoved()) {
            finishActive(sp);
            return;
        }
        int elapsed = ACTIVE_TICKS - activeTicks;
        if (elapsed > 0 && elapsed % SIDE_INTERVAL_TICKS == 0) { startFlip(sp); }
        updateSunYaw(sp.serverLevel());
        updateFakeBody(sp.serverLevel());
        applyRestraints();
        stopHorizontalMotion(sp);
        activeTicks--;
        if (flipTicks > 0) { flipTicks--; }
        if (activeTicks <= 0) {
            finishActive(sp);
            return;
        }
        if (elapsed % 200 == 0) { sync(); }
    }
    private void tickCooldown() {
        if (cooldownTicks <= 0) { return; }
        cooldownTicks--;
        if (cooldownTicks == 0 || cooldownTicks % 200 == 0) { sync(); }
    }
    private void startFlip(ServerPlayer sp) {
        previousSide = side;
        side = 1 - side;
        flipTicks = FLIP_TICKS;
        sp.serverLevel().playSound(null, sp.blockPosition(), SoundEvents.SLIME_BLOCK_STEP, SoundSource.PLAYERS, 1.0f, 1.35f);
        sync();
    }
    private void finishActive(ServerPlayer sp) {
        activeTicks = 0;
        flipTicks = 0;
        cooldownTicks = COOLDOWN_TICKS;
        CollisionRuntimeCache.invalidateEntity(this.player);
        discardFakeBody();
        clearRestraints();
        stopHorizontalMotion(sp);
        SREAbilityPlayerComponent.KEY.get(sp).setSkillCooldown(SKILL_ID, COOLDOWN_TICKS);
        sp.serverLevel().playSound(null, sp.blockPosition(), SoundEvents.WOOL_BREAK, SoundSource.PLAYERS, 0.8f, 0.9f);
        sp.displayClientMessage(Component.translatable("message.noellesroles.salted_fish.end")
                .withStyle(ChatFormatting.AQUA), true);
        sync();
    }
    private void applyRestraints() {
        ensureRestraintEffect(ModEffects.MOVE_BANED);
        ensureRestraintEffect(ModEffects.TURN_BANED);
        ensureRestraintEffect(ModEffects.USED_BANED);
        ensureRestraintEffect(ModEffects.INVENTORY_BANED);
        ensureRestraintEffect(MobEffects.INVISIBILITY);
    }
    private void ensureRestraintEffect(Holder<MobEffect> effect) {
        MobEffectInstance existing = player.getEffect(effect);
        if (existing == null || existing.getDuration() <= 5) {
            player.addEffect(new MobEffectInstance(effect, 15, 0, false, false, false));
        }
    }
    private void clearRestraints() {
        if (player == null || player.level().isClientSide()) { return; }
        player.removeEffect(ModEffects.MOVE_BANED);
        player.removeEffect(ModEffects.TURN_BANED);
        player.removeEffect(ModEffects.USED_BANED);
        player.removeEffect(ModEffects.INVENTORY_BANED);
        player.removeEffect(MobEffects.INVISIBILITY);
    }
    private void stopHorizontalMotion(ServerPlayer sp) {
        Vec3 current = sp.getDeltaMovement();
        Vec3 stopped = new Vec3(0.0D, current.y, 0.0D);
        sp.setDeltaMovement(stopped);
        sp.hurtMarked = true;
    }
    private void updateSunYaw(ServerLevel level) {
        long time = Math.floorMod(level.getDayTime(), 24000L);
        sunYaw = Mth.wrapDegrees((time / 24000.0f) * 360.0f - 90.0f);
    }
    private void spawnFakeBody(ServerPlayer sp) {
        discardFakeBody();
        SaltedFishBodyEntity body = ModEntities.SALTED_FISH_BODY.create(sp.serverLevel());
        if (body == null) { return; }
        body.setPlayerUuid(sp.getUUID());
        body.setNoGravity(true);
        body.moveTo(sp.getX(), sp.getY(), sp.getZ(), sunYaw, 0.0f);
        body.setYRot(sunYaw);
        body.setYHeadRot(sunYaw);
        body.setYBodyRot(sunYaw);
        body.yBodyRotO = sunYaw;
        body.setXRot(0.0f);
        sp.serverLevel().addFreshEntity(body);
        fakeBodyUuid = body.getUUID();
    }
    private PlayerBodyEntity getFakeBody(ServerLevel level) {
        if (fakeBodyUuid == null) { return null; }
        Entity entity = level.getEntity(fakeBodyUuid);
        if (entity instanceof SaltedFishBodyEntity body) { return body; }
        fakeBodyUuid = null;
        return null;
    }
    private void updateFakeBody(ServerLevel level) {
        PlayerBodyEntity body = getFakeBody(level);
        if (body == null) { return; }
        body.setPos(player.getX(), player.getY(), player.getZ());
        body.setDeltaMovement(0.0, 0.0, 0.0);
        body.setYRot(sunYaw);
        body.setYHeadRot(sunYaw);
        body.setYBodyRot(sunYaw);
        body.yBodyRot = sunYaw;
        body.yBodyRotO = sunYaw;
        body.setXRot(0.0f);
    }
    private void discardFakeBody() {
        if (!(player.level() instanceof ServerLevel level)) { return; }
        PlayerBodyEntity body = getFakeBody(level);
        if (body != null) { body.discard(); }
        fakeBodyUuid = null;
    }
    public static boolean isSaltedFishFakeBody(Entity entity) { return entity instanceof SaltedFishBodyEntity; }
    public float getRenderRoll(float partialTick) {
        if (flipTicks <= 0) { return sideToRoll(side); }
        float from = sideToRoll(previousSide);
        float to = sideToRoll(side);
        if (previousSide == 0 && side == 1) {
            to = 180.0f;
        } else if (previousSide == 1 && side == 0) {
            from = 180.0f;
            to = 360.0f;
        }
        float progress = Mth.clamp((FLIP_TICKS - flipTicks + partialTick) / (float) FLIP_TICKS, 0.0f, 1.0f);
        return Mth.lerp(progress, from, to);
    }
    public float getRenderBounce(float partialTick) {
        if (flipTicks <= 0) { return 0.0f; }
        float progress = Mth.clamp((FLIP_TICKS - flipTicks + partialTick) / (float) FLIP_TICKS, 0.0f, 1.0f);
        return Mth.sin(progress * Mth.PI) * 0.45f;
    }
    private static float sideToRoll(int side) { return side == 0 ? 0.0f : 180.0f; }
    @Override public void clientTick() {
        if (activeTicks > 0) {
            activeTicks--;
            if (activeTicks == 0) {
                CollisionRuntimeCache.invalidateEntity(this.player);
            }
        }
        if (cooldownTicks > 0) { cooldownTicks--; }
        if (flipTicks > 0) { flipTicks--; }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRole(player, ModRoles.SALTED_FISH)) { return; }
        tag.putInt("activeTicks", activeTicks);
        tag.putInt("cooldownTicks", cooldownTicks);
        tag.putInt("flipTicks", flipTicks);
        tag.putInt("side", side);
        tag.putInt("previousSide", previousSide);
        tag.putFloat("sunYaw", sunYaw);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        boolean wasActive = activeTicks > 0;
        activeTicks = getIntTag(tag, "activeTicks", 0);
        if (wasActive != (activeTicks > 0)) {
            CollisionRuntimeCache.invalidateEntity(this.player);
        }
        cooldownTicks = tag.contains("cooldownTicks") ? tag.getInt("cooldownTicks") : 0;
        flipTicks = tag.contains("flipTicks") ? tag.getInt("flipTicks") : 0;
        side = tag.contains("side") ? tag.getInt("side") : 0;
        previousSide = tag.contains("previousSide") ? tag.getInt("previousSide") : 0;
        sunYaw = tag.contains("sunYaw") ? tag.getFloat("sunYaw") : 0;
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (fakeBodyUuid != null) { tag.putUUID("fakeBodyUuid", fakeBodyUuid); }
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        fakeBodyUuid = tag.hasUUID("fakeBodyUuid") ? tag.getUUID("fakeBodyUuid") : null;
    }
}
