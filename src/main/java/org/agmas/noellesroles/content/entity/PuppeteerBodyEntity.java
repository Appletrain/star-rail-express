// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import com.mojang.authlib.GameProfile;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.fool.TarotAssemblyManager;
import org.agmas.noellesroles.game.roles.neutral.puppeteer.PuppeteerPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.jspecify.annotations.Nullable;
import java.util.Optional;
import java.util.UUID;
public class PuppeteerBodyEntity extends LivingEntity {
    /** Subclasses with a distinct entity type may supply their own registered renderer. */
    public boolean useDefaultPuppetRenderer() { return true; }
    public boolean showPuppetTypeLabel() { return true; }
    @Override public void kill() { this.discard(); }
    private static final EntityDataAccessor<Optional<UUID>> OWNER_UUID = SynchedEntityData.defineId(
            PuppeteerBodyEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private boolean persistenceRequired = false;
    private boolean ownerDeathHandled = false;
    private GameProfile skinProfile = null;
    private String ownerName = "";
    public static final int MAX_LIFETIME = 12000;
    private int lifetime = 0;
    private Player ownerCache = null;
    public boolean isPersistenceRequired() { return this.persistenceRequired; }
    @Override public boolean hasCustomName() { return false; }
    @Override public void setCustomName(@Nullable Component component) { return; }
    @Override public boolean isCustomNameVisible() { return false; }
    @Override public boolean shouldShowName() { return false; }
    public PuppeteerBodyEntity(EntityType<? extends LivingEntity> entityType, Level world) {
        super(entityType, world);
        this.setNoGravity(false);
        this.setCustomNameVisible(false);
        this.setHealth(20.0F);
        this.persistenceRequired = false;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(OWNER_UUID, Optional.empty());
    }
    public void setOwner(Player owner) {
        if (owner != null) {
            this.entityData.set(OWNER_UUID, Optional.of(owner.getUUID()));
            this.ownerCache = owner;
            this.ownerName = owner.getName().getString();
            if (owner instanceof ServerPlayer serverPlayer) { this.skinProfile = serverPlayer.getGameProfile(); }
            this.setCustomName(Component.translatable("entity.manipulator_body.name", owner.getName()));
            this.setCustomNameVisible(false);
            this.setPose(owner.getPose());
        }
    }
    public Optional<UUID> getOwnerUuid() { return this.entityData.get(OWNER_UUID); }
    public Player getOwner() {
        if (ownerCache != null && !ownerCache.isRemoved() && ownerCache.level() == level()) { return ownerCache; }
        ownerCache = null;
        Optional<UUID> ownerUuid = getOwnerUuid();
        if (ownerUuid.isPresent()) {
            ownerCache = level().getPlayerByUUID(ownerUuid.get());
            return ownerCache;
        }
        return null;
    }
    public GameProfile getSkinProfile() { return skinProfile; }
    public String getOwnerName() { return ownerName; }
    public void setPersistenceRequired() { this.persistenceRequired = true; }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide() || this.isRemoved())
            return;
        if (this.persistenceRequired) { return; }
        final var gameWorldComponent = SREGameWorldComponent.KEY.getNullable(level());
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()) {
            this.discard();
            return;
        }
        lifetime++;
        if (lifetime > MAX_LIFETIME) {
            this.discard();
            return;
        }
        Player owner = getOwner();
        if (owner == null || owner.isRemoved() || !GameUtils.isPlayerAliveAndSurvival(owner)) {
            this.discard();
            return;
        }
    }
    private void handleOwnerBodyDeath(@Nullable Player owner, @Nullable Player killer, @Nullable ResourceLocation deathReason,
            boolean teleportFallback) {
        if (this.ownerDeathHandled || this.isRemoved()) {
            return;
        }
        this.ownerDeathHandled = true;
        if (this.getTags().contains("fool_meeting_puppet")) {
            if (level() instanceof ServerLevel serverLevel) {
                TarotAssemblyManager.onMeetingPuppetKilled(serverLevel, this);
            }
            return;
        }
        if (owner == null || owner.isRemoved() || !GameUtils.isPlayerAliveAndSurvival(owner)) {
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(level());
        if (gameWorld == null || !gameWorld.isRunning()) {
            return;
        }
        PuppeteerPlayerComponent puppeteerComp = ModComponents.PUPPETEER.getNullable(owner);
        if (gameWorld.isRole(owner, ModRoles.PUPPETEER)
                || (puppeteerComp != null && puppeteerComp.isControllingPuppet)) {
            if (puppeteerComp != null) {
                if (deathReason != null) {
                    puppeteerComp.onBodyDeath(killer, deathReason);
                } else {
                    puppeteerComp.onBodyDeath();
                }
            }
        } else if (gameWorld.isRole(owner, ModRoles.RAVEN)) {
            var ravenComp = ModComponents.RAVEN.getNullable(owner);
            if (ravenComp != null) {
                ravenComp.onBodyDeath(killer,
                        deathReason != null ? deathReason : Noellesroles.id("raven_body_death"));
            }
        } else if (teleportFallback) {
            owner.teleportTo(owner.getX(), owner.getY(), owner.getZ());
        }
    }
    public boolean playerHurt(Player player, ResourceLocation deathReason) {
        if (level().isClientSide() || this.isRemoved() || this.ownerDeathHandled)
            return false;
        if (this.getTags().contains("fool_meeting_puppet")) {
            handleOwnerBodyDeath(getOwner(), player, deathReason, true);
            discard();
            return true;
        }
        Player owner = getOwner();
        if (owner != null) {
            handleOwnerBodyDeath(owner, player, deathReason, true);
            discard();
            return true;
        }
        return false;
    }
    @Override public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide() || this.isRemoved() || this.ownerDeathHandled)
            return false;
        if (source.is(DamageTypes.IN_WALL))
            return false;
        if (source.is(DamageTypes.PLAYER_ATTACK))
            return false;
        if (source.is(DamageTypes.DROWN))
            return false;
        if (source.is(DamageTypes.FREEZE))
            return false;
        if (source.is(DamageTypes.CACTUS))
            return false;
        boolean result = super.hurt(source, amount);
        if (this.isDeadOrDying()) {
            handleOwnerBodyDeath(getOwner(), null, null, true);
            discard();
        }
        return result;
    }
    @Override public void die(DamageSource damageSource) {
        super.die(damageSource);
        if (level().isClientSide() || this.ownerDeathHandled)
            return;
        handleOwnerBodyDeath(getOwner(), null, null, false);
    }
    @Override public void readAdditionalSaveData(CompoundTag nbt) {
        super.readAdditionalSaveData(nbt);
        if (nbt.contains("PersistenceRequired")) { this.persistenceRequired = nbt.getBoolean("PersistenceRequired"); }
        if (nbt.contains("OwnerDeathHandled")) { this.ownerDeathHandled = nbt.getBoolean("OwnerDeathHandled"); }
        if (nbt.contains("OwnerUUID")) { this.entityData.set(OWNER_UUID, Optional.of(nbt.getUUID("OwnerUUID"))); }
        if (nbt.contains("OwnerName")) { this.ownerName = nbt.getString("OwnerName"); }
        this.lifetime = nbt.contains("Lifetime") ? nbt.getInt("Lifetime") : 0;
    }
    @Override public void addAdditionalSaveData(CompoundTag nbt) {
        super.addAdditionalSaveData(nbt);
        nbt.putBoolean("PersistenceRequired", this.persistenceRequired);
        nbt.putBoolean("OwnerDeathHandled", this.ownerDeathHandled);
        Optional<UUID> ownerUuid = getOwnerUuid();
        ownerUuid.ifPresent(uuid -> nbt.putUUID("OwnerUUID", uuid));
        nbt.putString("OwnerName", this.ownerName);
        nbt.putInt("Lifetime", this.lifetime);
    }
    @Override public boolean isPickable() { return true; }
    @Override public boolean isPushable() { return false; }
    @Override protected void pushEntities() {
    }
    @Override public boolean isAttackable() { return true; }
    @Override public boolean canBeHitByProjectile() { return true; }
    @Override public boolean isInvulnerableTo(DamageSource source) {
        if (source.is(DamageTypes.DROWN)) { return true; }
        if (source.is(DamageTypes.FELL_OUT_OF_WORLD)) { return false; }
        return false;
    }
    @Override public Iterable<net.minecraft.world.item.ItemStack> getArmorSlots() { return java.util.Collections.emptyList(); }
    @Override public net.minecraft.world.item.ItemStack getItemBySlot(net.minecraft.world.entity.EquipmentSlot slot) {
        return net.minecraft.world.item.ItemStack.EMPTY;
    }
    @Override public void setItemSlot(net.minecraft.world.entity.EquipmentSlot slot, net.minecraft.world.item.ItemStack stack) {
    }
    @Override public net.minecraft.world.entity.HumanoidArm getMainArm() {
        return net.minecraft.world.entity.HumanoidArm.RIGHT;
    }
}
