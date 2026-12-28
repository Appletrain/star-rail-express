// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.entity.player;
import io.wifi.starrailexpress.contract.role.RoleBehaviorEvents;
import io.wifi.starrailexpress.api.registry.RoleInteractionHooks;
import io.wifi.starrailexpress.api.registry.RoleEquipment;
import io.wifi.starrailexpress.api.registry.RoleWorldRules;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.HumanoidArm;
import io.wifi.starrailexpress.api.WorldInteractionRules;
import io.wifi.starrailexpress.api.PlayerActionRules;
import io.wifi.starrailexpress.contract.client.PlayerDimensionsAndRenderApi;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.datafixers.util.Either;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.cca.SREWeakArmorPlayerComponent;
import io.wifi.starrailexpress.content.item.CocktailItem;
import io.wifi.starrailexpress.content.item.api.SREItemProperties;
import io.wifi.starrailexpress.event.AllowPlayerPunching;
import io.wifi.starrailexpress.event.IsPlayerPunchable;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.network.StaminaSyncS2CPayload;
import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import io.wifi.starrailexpress.util.PlayerStaminaGetter;
import io.wifi.starrailexpress.util.PoisonComponentUtils;
import io.wifi.starrailexpress.util.SRECollisionCacheHolder;
import io.wifi.starrailexpress.util.Scheduler;
import io.wifi.starrailexpress.util.StaminaExhaustionRules;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import io.wifi.starrailexpress.rules.PoisonRules;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.HoneyBottleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.NotNull;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import java.util.UUID;
@Mixin(Player.class)
public abstract class PlayerEntityMixin extends LivingEntity implements PlayerStaminaGetter, SRECollisionCacheHolder {
    @ModifyReturnValue(method = "getDefaultDimensions", at = @At("RETURN"))
    private EntityDimensions sre$dimensions(EntityDimensions original, Pose pose) {
        return PlayerDimensionsAndRenderApi.DIMENSIONS.invoker().apply((Player) (Object) this, pose, original);
    }

    @Shadow
    public abstract float getAttackStrengthScale(float baseTime);
    @Override public float starrailexpress$getStamina() { return sprintingTicks; }
    @Override public boolean starrailexpress$isStaminaExhausted() { return sre$staminaExhausted; }
    @Override public void starrailexpress$setStaminaExhausted(boolean exhausted) { this.sre$staminaExhausted = exhausted; }
    @Override public void starrailexpress$applySyncedStamina(float value, boolean exhausted) {
        this.sprintingTicks = value;
        this.sre$staminaExhausted = exhausted;
        if (exhausted && this.isSprinting()) {
            this.setSprinting(false);
        }
    }
    @Override public void starrailexpress$setStamina(float value) {
        float prevStamina = this.sprintingTicks;
        boolean prevExhausted = this.sre$staminaExhausted;
        this.sprintingTicks = value;
        final var player = (Player) (Object) this;
        float maxStamina = StaminaExhaustionRules.resolveActiveFiniteMaxStamina(player);
        boolean nextExhausted = StaminaExhaustionRules.resolveExhaustedAfterExternalSet(
                value, prevExhausted, maxStamina, maxStamina > 0f);
        this.sre$staminaExhausted = nextExhausted;
        if (nextExhausted && this.isSprinting()) {
            this.setSprinting(false);
        }
        boolean changed = nextExhausted != prevExhausted || value != prevStamina;
        if (changed && (nextExhausted != prevExhausted
                || value < 0f
                || Math.abs(value - prevStamina) >= 1.0f
                || (value <= 0f && prevStamina > 0f && !prevExhausted))) {
            this.sre$syncStaminaToClient();
        }
    }
    @Unique
    public float sprintingTicks;
    @Unique
    private boolean sre$staminaExhausted;
    @Unique
    private void sre$syncStaminaToClient() {
        if ((Object) this instanceof ServerPlayer sp && sp.connection != null
                && ServerPlayNetworking.canSend(sp, StaminaSyncS2CPayload.ID)) {
            ServerPlayNetworking.send(sp, new StaminaSyncS2CPayload(this.sprintingTicks, this.sre$staminaExhausted));
        }
    }
    @Unique
    private Scheduler.ScheduledTask poisonSleepTask;
    @Unique
    private long sre$roleCacheKey = Long.MIN_VALUE;
    @Unique
    private SRERole sre$cachedRole;
    @Unique
    private long sre$spAliveCacheKey = Long.MIN_VALUE;
    @Unique
    private byte sre$spAliveOrdinal = -1;

    @Override
    public long sre$getRoleCacheKey() {
        return this.sre$roleCacheKey;
    }

    @Override
    public void sre$setRoleCacheKey(long key) {
        this.sre$roleCacheKey = key;
    }

    @Override
    public SRERole sre$getCachedRole() {
        return this.sre$cachedRole;
    }

    @Override
    public void sre$setCachedRole(SRERole role) {
        this.sre$cachedRole = role;
    }

    @Override
    public long sre$getSpAliveCacheKey() {
        return this.sre$spAliveCacheKey;
    }

    @Override
    public void sre$setSpAliveCacheKey(long key) {
        this.sre$spAliveCacheKey = key;
    }

    @Override
    public byte sre$getSpAliveOrdinal() {
        return this.sre$spAliveOrdinal;
    }

    @Override
    public void sre$setSpAliveOrdinal(byte ordinal) {
        this.sre$spAliveOrdinal = ordinal;
    }

    protected PlayerEntityMixin(EntityType<? extends LivingEntity> entityType, Level world) { super(entityType, world); }
    @ModifyReturnValue(method = "getSpeed", at = @At("RETURN"))
    public float tmm$overrideMovementSpeed(float original) {
        if (SRE.isLobby) { return original; }
        final var player = (Player) (Object) this;
        if (GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
            var movement = RoleEquipment.movement(player);
            float speedModifier = movement == null ? 1.0F : movement.speedMultiplier();
            SREPlayerMoodComponent srePlayerMoodComponent = SREPlayerMoodComponent.KEY.get(player);
            if (srePlayerMoodComponent.isLowerThanDepressed()) {
                speedModifier *= 0.8f;
            } else if (srePlayerMoodComponent.isHigherThanAngry()) { speedModifier *= 1.2f; }
            if (player.hasEffect(MobEffects.MOVEMENT_SPEED)) {
                final var speedEffect = player.getEffect(MobEffects.MOVEMENT_SPEED);
                speedModifier *= (1f + (speedEffect.getAmplifier() + 1) * 0.25f);
            }
            if (player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)) {
                final var slowEffect = player.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
                speedModifier *= (1 - (slowEffect.getAmplifier() + 1) * 0.2f);
                if (speedModifier < 0)
                    speedModifier = 0;
            }
            return WorldInteractionRules.movementSpeed(player, this.isSprinting() ? 0.1f * speedModifier : 0.07f * speedModifier);
        } else { return original; }
    }
    @Inject(method = "aiStep", at = @At("HEAD"))
    public void tmm$limitSprint(CallbackInfo ci) {
        if (SRE.isLobby) {
            this.sre$staminaExhausted = false;
            return;
        }
        final var player = (Player) (Object) this;
        SREGameWorldComponent gameComponent = CollisionRuntimeCache.getGameWorld(player);
        if (gameComponent != null && gameComponent.isRunning() && GameUtils.isPlayerAliveAndSurvival(player)) {
            if (this.isSprinting() && !RoleEquipment.allowSprint(player)) this.setSprinting(false);
            SRERole role = CollisionRuntimeCache.getPlayerRole(player);
            int maxSprintTime = Integer.MAX_VALUE;
            if (role != null) { maxSprintTime = role.getMaxSprintTime(player); }
            boolean hasInfiniteStaminaEffect = ModEffects.hasInfiniteStamina(player);
            if (role != null && (maxSprintTime == Integer.MAX_VALUE || hasInfiniteStaminaEffect)) {
                if (this.sre$staminaExhausted) {
                    this.sre$staminaExhausted = false;
                    this.sre$syncStaminaToClient();
                }
                return;
            }
            if (role != null && maxSprintTime > 0) {
                float maxStaminaMultiplier = ModEffects.getStaminaCapacityMultiplier(player);
                float maxSprintTimeWithEffects = maxSprintTime * maxStaminaMultiplier;
                float staminaRecoveryRate = 0.4f * ModEffects.getStaminaRecoveryMultiplier(player);
                boolean prevExhausted = this.sre$staminaExhausted;
                StaminaExhaustionRules.StepResult result = StaminaExhaustionRules.step(
                        this.sprintingTicks, prevExhausted, this.isSprinting(),
                        maxSprintTimeWithEffects, staminaRecoveryRate);
                this.sprintingTicks = result.stamina();
                this.sre$staminaExhausted = result.exhausted();
                if (result.stopSprinting() || (this.sre$staminaExhausted && this.isSprinting())) {
                    this.setSprinting(false);
                }
                if (this.sre$staminaExhausted != prevExhausted) {
                    this.sre$syncStaminaToClient();
                }
            } else if (role != null && maxSprintTime == 0) {
                this.sprintingTicks = 0f;
                this.sre$staminaExhausted = false;
                if (this.isSprinting()) { this.setSprinting(false); }
            } else if (this.sre$staminaExhausted) {
                this.sre$staminaExhausted = false;
                this.sre$syncStaminaToClient();
            }
        } else if (this.sre$staminaExhausted) {
            this.sre$staminaExhausted = false;
            this.sre$syncStaminaToClient();
        }
    }
    @WrapMethod(method = "hurt")
    private boolean sre$adjustDamage(net.minecraft.world.damagesource.DamageSource source, float amount, Operation<Boolean> original) {
        if (source.is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)
                && RoleBehaviorEvents.IMMUNE_TO_MELEE.invoker().matches((Player) (Object) this)) return false;
        return original.call(source, PlayerActionRules.damage((Player) (Object) this, source, amount));
    }

    @WrapMethod(method = "attack")
    public void attack(Entity ttarget, Operation<Void> original) {
        // A prop must never reach melee damage, knockback or role hit hooks.
        if (this.getMainHandItem().getItem() instanceof org.agmas.noellesroles.content.item.FakeKnifeItem) return;
        if ((Object) this instanceof ServerPlayer actor && PlayerActionRules.attack(actor, ttarget)) return;
        if (SRE.isLobby) {
            original.call(ttarget);
            return;
        }
        Player self = (Player) (Object) this;
        if (!self.isCreative() && !self.isSpectator()
                && this.getMainHandItem().getItem() instanceof org.agmas.noellesroles.content.item.SPKnifeItem) {
            return;
        }
        Entity target = ttarget;
        if (!self.isCreative()) {
            if (target instanceof WheelchairEntity wc) {
                if (wc.getRider() != null) { target = wc.getRider(); }
            }
        }
        if ((self.isSpectator() || self.isCreative()) || this.getMainHandItem().is(TMMItems.KNIFE)
                || this.getMainHandItem().is(io.wifi.starrailexpress.index.tag.TMMItemTags.KNIVES)
                || this.getMainHandItem().getItem() instanceof io.wifi.starrailexpress.content.item.KnifeItem
                || this.getMainHandItem().getItem() instanceof SREItemProperties.LeftClickHurtable
                || IsPlayerPunchable.EVENT.invoker().gotPunchable(target)
                || AllowPlayerPunching.EVENT.invoker().allowPunching(self)) {
            if (this.getMainHandItem().getItem() instanceof SREItemProperties.LeftClickHurtable itt) {
                var result = itt.onTryHurt(self, target, this.getMainHandItem());
                if (result == InteractionResult.CONSUME || result == InteractionResult.FAIL) { return; }
            }
            var result = io.wifi.starrailexpress.api.RoleMethodDispatcher.callLeftClickEntity(self, target);
            if (result != InteractionResult.CONSUME && !RoleInteractionHooks.of(self).attack(self, target))
                original.call(target);
        }
    }
    @Inject(method = "eat(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/food/FoodProperties;)Lnet/minecraft/world/item/ItemStack;", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/food/FoodData;eat(Lnet/minecraft/world/food/FoodProperties;)V", shift = At.Shift.AFTER))
    private void tmm$poisonedFoodEffect(@NotNull Level world, ItemStack stack, FoodProperties foodComponent,
            CallbackInfoReturnable<ItemStack> cir) {
        if (world.isClientSide) return;
        RoleWorldRules.get().consumed((Player) (Object) this, stack);
        if (SRE.isLobby)
            return;
        var player = (Player) (Object) this;
        String poisoner = stack.getOrDefault(SREDataComponentTypes.POISONER, null);
        String armorer = stack.getOrDefault(SREDataComponentTypes.ARMORER, null);
        String weakArmorer = stack.getOrDefault(SREDataComponentTypes.WEAK_ARMORER, null);
        boolean isFakePoison = stack.getOrDefault(SREDataComponentTypes.FAKE_POISON, false);
        if (poisoner != null) {
            int poisonTicks = SREPlayerPoisonComponent.KEY.get(this).poisonTicks;
            if (SRE.REPLAY_MANAGER != null) {
                if (armorer == null) {
                    String flag = isFakePoison ? "fake_poison" : "poison";
                    SRE.REPLAY_MANAGER.recordItemEatFlaggedItem(player, stack.getItem(), flag);
                }
            }
            UUID poisonerUUID = UUID.fromString(poisoner);
            if (poisonTicks <= 0) {
                int randomTicks = world.getRandom().nextIntBetweenInclusive(SREPlayerPoisonComponent.clampTime.getA(),
                        SREPlayerPoisonComponent.clampTime.getB());
                if (isFakePoison) {
                    SREPlayerPoisonComponent.KEY.get(this).setFakePoisonTicks(randomTicks, poisonerUUID);
                } else { SREPlayerPoisonComponent.KEY.get(this).setPoisonTicks(randomTicks, poisonerUUID); }
            } else {
                boolean currentlyFakePoisoned = SREPlayerPoisonComponent.KEY.get(this).fakePoison;
                if (currentlyFakePoisoned && !isFakePoison) {
                    int randomTicks = world.getRandom().nextIntBetweenInclusive(SREPlayerPoisonComponent.clampTime.getA(),
                            SREPlayerPoisonComponent.clampTime.getB());
                    SREPlayerPoisonComponent.KEY.get(this).setPoisonTicks(randomTicks, poisonerUUID);
                } else {
                    int reducedTicks = PoisonRules.accelerate(poisonTicks, world.getRandom().nextIntBetweenInclusive(100, 300),
                            SREPlayerPoisonComponent.clampTime.getB());
                    if (isFakePoison) {
                        SREPlayerPoisonComponent.KEY.get(this).setFakePoisonTicks(reducedTicks, poisonerUUID);
                    } else { SREPlayerPoisonComponent.KEY.get(this).setPoisonTicks(reducedTicks, poisonerUUID); }
                }
            }
        }
        if (armorer != null) {
            if (SRE.REPLAY_MANAGER != null) {
                if (poisoner == null) { SRE.REPLAY_MANAGER.recordItemEatFlaggedItem(player, stack.getItem(), "armor"); }
            }
            SREArmorPlayerComponent bartenderPlayerComponent = SREArmorPlayerComponent.KEY.get(this);
            bartenderPlayerComponent.giveArmor();
        }
        if (weakArmorer != null) {
            if (SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.recordItemEatFlaggedItem(player, stack.getItem(), "weak_armor");
            }
            SREWeakArmorPlayerComponent weakComponent = SREWeakArmorPlayerComponent.KEY.get(this);
            weakComponent.giveWeakArmor(SREWeakArmorPlayerComponent.VIAL_WEAK_ARMOR_DURATION,
                    new java.util.HashSet<>(java.util.Set.of(io.wifi.starrailexpress.game.GameConstants.DeathReasons.KNIFE)));
        }
        if (poisoner != null && armorer != null) {
            String flag = isFakePoison ? "fake_poison_and_armor" : "poison_and_armor";
            SRE.REPLAY_MANAGER.recordItemEatFlaggedItem(player, stack.getItem(), flag);
        }
    }
    @Inject(method = "stopSleepInBed(ZZ)V", at = @At("HEAD"), cancellable = true)
    private void tmm$poisonSleep(boolean skipSleepTimer, boolean updateSleepingPlayers, CallbackInfo ci) {
        if (RoleBehaviorEvents.PREVENT_WAKE.invoker().matches((Player) (Object) this)) {
            ci.cancel();
            return;
        }
        if (this.poisonSleepTask != null) {
            this.poisonSleepTask.cancel();
            this.poisonSleepTask = null;
        }
    }
    @Inject(method = "startSleepInBed", at = @At("TAIL"))
    private void tmm$poisonSleepMessage(BlockPos pos, CallbackInfoReturnable<Either<Player.BedSleepingProblem, Unit>> cir) {
        Player self = (Player) (Object) (this);
        if (cir.getReturnValue().right().isPresent() && self instanceof ServerPlayer serverPlayer) {
            if (this.poisonSleepTask != null)
                this.poisonSleepTask.cancel();
            this.poisonSleepTask = Scheduler.schedule(() -> PoisonComponentUtils.bedPoison(serverPlayer), 40);
        }
    }
    @Inject(method = "canEat(Z)Z", at = @At("HEAD"), cancellable = true)
    private void tmm$allowEatingRegardlessOfHunger(boolean ignoreHunger, @NotNull CallbackInfoReturnable<Boolean> cir) {
        if (SRE.isLobby) { return; }
        cir.setReturnValue(true);
    }
    @Inject(method = "eat(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/food/FoodProperties;)Lnet/minecraft/world/item/ItemStack;", at = @At("HEAD"))
    private void tmm$eat(Level world, ItemStack stack, FoodProperties foodComponent,
            @NotNull CallbackInfoReturnable<ItemStack> cir) {
        if ((Object) this instanceof net.minecraft.server.level.ServerPlayer eater) WorldInteractionRules.onEat(eater, stack);
        if (SRE.isLobby) { return; }
        if (stack.getItem() instanceof CocktailItem) { return; }
        if (stack.getItem() instanceof PotionItem || stack.getItem() instanceof HoneyBottleItem) {
            SREPlayerMoodComponent.KEY.get(this).drinkCocktail();
            return;
        }
        if (stack.get(DataComponents.FOOD) != null) {
            SREPlayerMoodComponent.KEY.get(this).eatFood();
            return;
        }
    }
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void tmm$saveData(CompoundTag nbt, CallbackInfo ci) {
        nbt.putFloat("sprintingTicks", this.sprintingTicks);
        nbt.putBoolean("sreStaminaExhausted", this.sre$staminaExhausted);
    }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void tmm$readData(CompoundTag nbt, CallbackInfo ci) {
        this.sprintingTicks = nbt.getFloat("sprintingTicks");
        this.sre$staminaExhausted = nbt.getBoolean("sreStaminaExhausted");
    }

    @Inject(method = "blockActionRestricted", at = @At("HEAD"), cancellable = true)
    private void sre$allowDoorPry(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.GameType type, CallbackInfoReturnable<Boolean> cir) {
        if (io.wifi.starrailexpress.contract.match.PlayerRuleEvents.ALLOW_PRY.invoker().allow((Player) (Object) this, level, pos)) cir.setReturnValue(false);
    }
    @Inject(method = "updatePlayerPose", at = @At("TAIL"))
    private void sre$overridePose(CallbackInfo ci) {
        Player player = (Player) (Object) this;
        if (io.wifi.starrailexpress.contract.match.PlayerRuleEvents.MAINTAIN_FLIGHT.invoker().test(player)) player.setPose(net.minecraft.world.entity.Pose.SWIMMING);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void sre$beforeTick(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player) RoleWorldRules.get().playerTick(player);
    }

    @Inject(method = "tick", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/player/Player;noPhysics:Z",
            opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
    private void sre$keepNoPhysics(CallbackInfo ci) {
        if (!this.noPhysics && RoleBehaviorEvents.KEEP_NO_PHYSICS.invoker().matches((Player) (Object) this)) {
            this.noPhysics = true;
        }
    }

    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void sre$lockTravel(Vec3 travelVector, CallbackInfo ci) {
        Player player = (Player) (Object) this;
        if (RoleBehaviorEvents.LOCK_TRAVEL.invoker().matches(player)) {
            player.setDeltaMovement(Vec3.ZERO);
            player.resetFallDistance();
            ci.cancel();
        }
    }

    @Inject(method = "die", at = @At("HEAD"), cancellable = true)
    private void sre$onDeath(CallbackInfo ci) {
        if (RoleWorldRules.get().interceptDeath((Player) (Object) this)) ci.cancel();
    }

    @Inject(method = "mayUseItemAt", at = @At("HEAD"), cancellable = true)
    private void sre$allowPlacement(BlockPos pos, Direction direction, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        var player = (Player) (Object) this;
        if (RoleInteractionHooks.of(player).allowPlacement(player, stack)) cir.setReturnValue(true);
    }

    @ModifyReturnValue(method = "getMainArm", at = @At("RETURN"))
    private HumanoidArm sre$mainArm(HumanoidArm original) {
        return RoleWorldRules.get().swapHands((Player) (Object) this) ? original.getOpposite() : original;
    }

    @Inject(method = "isSwimming", at = @At("HEAD"), cancellable = true)
    private void sre$swimming(CallbackInfoReturnable<Boolean> cir) {
        if (RoleWorldRules.get().swimming((Player) (Object) this)) cir.setReturnValue(true);
    }

    @Inject(method = "eat(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/food/FoodProperties;)Lnet/minecraft/world/item/ItemStack;",
            at = @At("RETURN"))
    private void sre$afterNutrition(Level world, ItemStack stack, FoodProperties food, CallbackInfoReturnable<ItemStack> cir) {
        if (food != null && (Object) this instanceof ServerPlayer player && player.isAlive() && !player.isSpectator())
            RoleBehaviorEvents.AFTER_NUTRITION.invoker().run(player);
    }

    @WrapMethod(method = "getProjectile")
    private ItemStack sre$filterRestrictedAmmo(ItemStack weaponStack, Operation<ItemStack> original) {
        ItemStack candidate = original.call(weaponStack);
        if (candidate.isEmpty()) return candidate;
        Player self = (Player) (Object) this;
        if (RoleWorldRules.get().allowProjectileAmmo(self, weaponStack, candidate)) {
            return candidate;
        }
        return RoleWorldRules.get().findAllowedProjectileAmmo(self, weaponStack);
    }
}
