// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.agmas.noellesroles.init.ModItems;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.index.TMMBlocks;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
public class WheelchairEntity extends Mob {
    public static final int DEFAULT_DURABILITY = 90;
    private static final EntityDataAccessor<Integer> DATA_STUN_TIME = SynchedEntityData.defineId(WheelchairEntity.class,
            EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_DURABILITY = SynchedEntityData.defineId(WheelchairEntity.class,
            EntityDataSerializers.INT);
    public int durability = DEFAULT_DURABILITY;
    private float deltaRotation = 0.0f;
    private boolean hasSpeedEffect = false;
    private int stunTime;
    private boolean stunned;
    private ItemStack item = ItemStack.EMPTY;
    private SREGameWorldComponent gameWorldComponent;
    private Vec3 lastPos = null;
    @SuppressWarnings("unused")
    private int slowTime;
    @SuppressWarnings("unused")
    private float slowMultiplier = 1.0f;
    private int redstoneCooldown;
    private int emeraldCooldown;
    public WheelchairEntity(EntityType<? extends Mob> entityType, Level world) { super(entityType, world); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_STUN_TIME, 0);
        builder.define(DATA_DURABILITY, DEFAULT_DURABILITY);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> entityDataAccessor) {
        if (DATA_STUN_TIME.equals(entityDataAccessor) && this.level().isClientSide) {
            this.stunTime = this.entityData.get(DATA_STUN_TIME);
            this.stunned = this.stunTime > 0;
        } else if (DATA_DURABILITY.equals(entityDataAccessor) && this.level().isClientSide) {
            this.durability = this.entityData.get(DATA_DURABILITY);
        }
        super.onSyncedDataUpdated(entityDataAccessor);
    }
    public int getDurability() {
        return this.level().isClientSide ? this.entityData.get(DATA_DURABILITY) : this.durability;
    }
    public void setDurability(int durability) {
        this.durability = Math.max(0, durability);
        this.entityData.set(DATA_DURABILITY, this.durability);
    }
    public boolean isBoosting() { return this.hasSpeedEffect; }
    public void stopBoost() {
        if (this.getRider() instanceof Player rider) { rider.removeEffect(MobEffects.MOVEMENT_SPEED); }
        this.hasSpeedEffect = false;
    }
    public void setStunTime(int ticks) {
        this.stunTime = ticks;
        this.entityData.set(DATA_STUN_TIME, ticks);
        this.stunned = ticks > 0;
    }
    public boolean isStunned() { return this.stunned; }
    @Override public void addAdditionalSaveData(CompoundTag compoundTag) {
        super.addAdditionalSaveData(compoundTag);
        compoundTag.putInt("Durability", this.durability);
    }
    @Override public void readAdditionalSaveData(CompoundTag compoundTag) {
        super.readAdditionalSaveData(compoundTag);
        if (compoundTag.contains("Durability")) { setDurability(compoundTag.getInt("Durability")); }
    }
    public Entity getRider() {
        if (!this.getPassengers().isEmpty())
            return this.getPassengers().getFirst();
        return null;
    }
    private void breakAndDismountOnServer(Player rider) {
        Vec3 safePos = this.position().add(0, 0.25, 0);
        this.stopBoost();
        if (rider != null) {
            rider.stopRiding();
            rider.setDeltaMovement(Vec3.ZERO);
            rider.hurtMarked = true;
            if (rider instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                serverPlayer.teleportTo(serverPlayer.serverLevel(), safePos.x, safePos.y, safePos.z,
                        serverPlayer.getYRot(), serverPlayer.getXRot());
            } else {
                rider.teleportTo(safePos.x, safePos.y, safePos.z);
            }
            rider.displayClientMessage(Component.translatable("entity.noellesroles.wheelchair.damaged")
                    .withStyle(ChatFormatting.RED), true);
        }
        this.discard();
    }
    @Override public void tick() {
        super.tick();
        if (this.level().isClientSide)
            return;
        if (this.redstoneCooldown > 0) { this.redstoneCooldown--; }
        if (this.emeraldCooldown > 0) { this.emeraldCooldown--; }
        if (this.getControllingPassenger() instanceof Player rider) {
            if (!this.stunned && this.level().getGameTime() % 20 == 0) {
                var gameC = SREGameWorldComponent.KEY.get(this.level());
                if (gameC.isRunning()) { setDurability(this.durability - 1); }
            }
            if (this.durability <= 0) {
                breakAndDismountOnServer(rider);
                return;
            }
        } else if (this.durability <= 0) {
            this.discard();
            return;
        }
        if (lastPos == null)
            lastPos = this.position();
        double speed = this.position().distanceTo(lastPos);
        this.lastPos = this.position();
        if (speed >= 0.1 && this.getControllingPassenger() instanceof Player controller) {
            AABB box = this.getBoundingBox().inflate(0.1);
            List<Player> otherPlayers = this.level().getEntitiesOfClass(Player.class, box, p -> p != controller && p.isAlive());
            otherPlayers.removeIf(p -> p.isSpectator() || p.isCreative());
            if (!otherPlayers.isEmpty()) {
                Vec3 knockbackDir = this.getForward();
                double strength = speed * 6.0;
                for (Player target : otherPlayers) {
                    if (this.random.nextInt(100) <= 20) {
                        target.setDeltaMovement(target.getDeltaMovement().add(knockbackDir.scale(strength)));
                        target.hurtMarked = true;
                        target.setLastHurtByPlayer(controller);
                    }
                }
            }
        }
    }
    @Override protected void tickRidden(Player player, Vec3 travelVector) {
        super.tickRidden(player, travelVector);
        if (this.stunned) {
            if (this.stunTime-- <= 0) {
                this.stunned = false;
                if (!this.level().isClientSide) {
                    this.entityData.set(DATA_STUN_TIME, 0);
                }
            }
            return;
        }
        if (player.xxa > 0)
            deltaRotation -= 2.2f;
        if (player.xxa < 0)
            deltaRotation += 2.2f;
        this.setYRot(this.getYRot() + deltaRotation);
        this.yRotO = this.yBodyRot = this.yHeadRot = this.getYRot();
        deltaRotation *= 0.8f;
        this.hasSpeedEffect = player.hasEffect(MobEffects.MOVEMENT_SPEED)
                && player.getEffect(MobEffects.MOVEMENT_SPEED).getAmplifier() >= 2;
    }
    @Override protected Vec3 getRiddenInput(Player player, Vec3 travelVector) {
        if (this.stunned)
            return Vec3.ZERO;
        float forward = player.zza;
        if (forward > 0) {
            return new Vec3(0.0, 0.0, 1.0);
        } else if (forward < 0) { return new Vec3(0.0, 0.0, -0.25); }
        return Vec3.ZERO;
    }
    @Override protected float getRiddenSpeed(Player player) {
        float baseSpeed = (float) (this.getAttributeValue(Attributes.MOVEMENT_SPEED) * 0.225);
        var speedEffect = player.getEffect(MobEffects.MOVEMENT_SPEED);
        if (speedEffect != null && speedEffect.getAmplifier() >= 2) {
            return baseSpeed * (1.0f + 0.2f * (speedEffect.getAmplifier() + 1));
        }
        return baseSpeed;
    }
    public boolean boost() {
        if (this.getRider() instanceof Player rider) {
            rider.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 140, 2, false, true, true
            ));
            this.hasSpeedEffect = true;
            return true;
        }
        return false;
    }
    public void applySlow(int ticks, float multiplier) {
        this.slowTime = ticks;
        this.slowMultiplier = multiplier;
    }
    public boolean tryBoostWithCooldown(int cooldownTicks) {
        if (this.emeraldCooldown <= 0) {
            this.boost();
            this.emeraldCooldown = cooldownTicks;
            return true;
        }
        return false;
    }
    public boolean tryApplyRedstoneStun(int stunTicks, int cooldownTicks) {
        if (this.redstoneCooldown <= 0) {
            this.setStunTime(stunTicks);
            this.redstoneCooldown = cooldownTicks;
            return true;
        }
        return false;
    }
    @Override public void addPassenger(Entity passenger) {
        super.addPassenger(passenger);
        passenger.setYRot(this.getYRot());
    }
    @Override public LivingEntity getControllingPassenger() {
        if (this.getRider() instanceof LivingEntity e)
            return e;
        return null;
    }
    @Override public boolean shouldShowName() { return false; }
    @Override public boolean isCustomNameVisible() { return false; }
    @Override protected void positionRider(Entity passenger, MoveFunction moveFunction) {
        if (this.hasPassenger(passenger)) {
            double offsetY = -0.2;
            double offsetZ = 0;
            double offsetX = 0.0;
            Vec3 offset = new Vec3(offsetX, offsetY, offsetZ).yRot(-this.getYRot() * (float) Math.PI / 180.0F);
            Vec3 targetPos = this.position().add(offset);
            moveFunction.accept(passenger, targetPos.x, targetPos.y, targetPos.z);
        }
    }
    @Override public float maxUpStep() {
        float f = 0.6F;
        if (gameWorldComponent == null) {
            var gameComp = SREGameWorldComponent.KEY.maybeGet(this.level()).orElse(null);
            if (gameComp != null) {
                this.gameWorldComponent = gameComp;
            } else { return 0.5F; }
        }
        if (gameWorldComponent.isJumpAvailable())
            f = 1F;
        return this.getControllingPassenger() instanceof Player ? Math.max(f, 0.1F) : f;
    }
    public static AttributeSupplier.Builder createAttributes() {
        return LivingEntity.createLivingAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 1)
                .add(Attributes.FOLLOW_RANGE, 16.0).add(Attributes.STEP_HEIGHT, 0.5);
    }
    @Override public Vec3 getDismountLocationForPassenger(LivingEntity passenger) { return this.position(); }
    private boolean isPlayerLookingAtLowerPart(Player player) {
        Vec3 eyePos = player.getEyePosition();
        Vec3 lookVec = player.getLookAngle();
        double range = 5.0;
        AABB fullBox = this.getBoundingBox();
        AABB interactBox = new AABB(fullBox.minX, this.getY(), fullBox.minZ, fullBox.maxX, this.getY() + 1.0, fullBox.maxZ);
        Optional<Vec3> hit = interactBox.clip(eyePos, eyePos.add(lookVec.scale(range)));
        return hit.isPresent();
    }
    @Override public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!isPlayerLookingAtLowerPart(player)) { return InteractionResult.PASS; }
        if (this.getPassengers().isEmpty() && player.isShiftKeyDown()) {
            if (!this.level().isClientSide) {
                ItemStack wheelchairItem = new ItemStack(ModItems.WHEELCHAIR);
                wheelchairItem.setDamageValue(Math.max(0, wheelchairItem.getMaxDamage() - Math.max(1, this.getDurability())));
                player.getCooldowns().addCooldown(ModItems.WHEELCHAIR, 40);
                if (!player.getInventory().add(wheelchairItem)) { player.drop(wheelchairItem, false); }
                this.discard();
            }
            return InteractionResult.SUCCESS;
        }
        if (this.getPassengers().isEmpty() && !player.isShiftKeyDown()
                && !player.getCooldowns().isOnCooldown(TMMBlocks.ACACIA_BRANCH.asItem())) {
            if (!this.level().isClientSide) {
                player.startRiding(this, true);
                player.getCooldowns().addCooldown(TMMBlocks.ACACIA_BRANCH.asItem(), 10);
                if (this.getControllingPassenger() == null)
                    this.addPassenger(player);
            }
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }
    @Override public void kill() {
        this.discard();
        super.kill();
    }
    @Override public boolean hurt(DamageSource source, float amount) {
        if (source.isCreativePlayer() || source.is(DamageTypes.GENERIC_KILL)) {
            this.discard();
            return true;
        } else {
            Entity passenger = this.getFirstPassenger();
            if (passenger instanceof Player player && player.isAlive()) {
                if (source.getEntity() != null) {
                    if (player.getUUID().equals(source.getEntity().getUUID())) { return false; }
                }
                return player.hurt(source, amount);
            }
        }
        return false;
    }
    @Override public boolean fireImmune() { return true; }
    @Override public Iterable<ItemStack> getArmorSlots() {
        var arr = new ArrayList<ItemStack>();
        arr.add(this.item);
        return arr;
    }
    @Override public ItemStack getItemBySlot(EquipmentSlot slot) { return this.item; }
    @Override public HumanoidArm getMainArm() { return HumanoidArm.LEFT; }
    @Override public void setItemSlot(EquipmentSlot slot, ItemStack stack) { this.item = stack; }
}
