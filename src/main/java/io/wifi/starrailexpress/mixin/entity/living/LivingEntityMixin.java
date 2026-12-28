// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.entity.living;

import net.minecraft.world.damagesource.DamageSource;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.wifi.starrailexpress.api.registry.RoleEquipment;
import io.wifi.starrailexpress.content.block_entity.PlateTrayBlockEntity;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;
import io.wifi.starrailexpress.api.WorldInteractionRules;
import io.wifi.starrailexpress.api.PlayerActionRules;
import io.wifi.starrailexpress.contract.match.PlayerRuleEvents;
import io.wifi.starrailexpress.contract.role.RoleBehaviorEvents;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.mixin.entity.EntityMixin;
import io.wifi.starrailexpress.rules.CollisionRules;
import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import io.wifi.starrailexpress.util.SRESpatialQuery;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin extends EntityMixin {
    @Inject(method = "releaseUsingItem", at = @At("HEAD"))
    private void sre$releaseItem(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player && !player.getUseItem().isEmpty()
                && !(player.getUseItem().getItem() instanceof org.agmas.noellesroles.content.item.FakeKnifeItem)) {
            PlayerActionRules.notify(player, observer -> observer.releaseCharged(player));
        }
    }

    @WrapOperation(method = "travel", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;getFriction()F"))
    private float sre$travelFriction(net.minecraft.world.level.block.Block block, Operation<Float> original) {
        float base = original.call(block);
        return (Object) this instanceof Player player && player.level().isClientSide()
                ? PlayerActionRules.friction(player, base) : base;
    }

    @Unique
    private static final ResourceLocation KNIFE_KNOCKBACK_ID = SRE.id("knife_knockback_modifier");
    @Unique
    private static final AttributeModifier KNIFE_KNOCKBACK_MODIFIER = new AttributeModifier(
            KNIFE_KNOCKBACK_ID, 0.5f, AttributeModifier.Operation.ADD_VALUE);

    @Unique
    private byte sre$lastKnifeHeldState = -1;

    @Shadow
    protected boolean jumping;

    @Shadow
    public abstract void makeSound(@Nullable SoundEvent sound);

    @Shadow
    public abstract @Nullable AttributeInstance getAttribute(Holder<Attribute> attribute);

    @Shadow
    protected abstract void doPush(Entity entity);

    @Inject(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At("HEAD"), cancellable = true)
    private void sre$guardPlayerEffect(MobEffectInstance effect, Entity source, CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof Player player) {
            if (RoleBehaviorEvents.BLOCK_EFFECT.invoker().blocked(player, effect)) cir.setReturnValue(false);
            else RoleBehaviorEvents.OBSERVE_EFFECT.invoker().observe(player, effect);
        }
    }

    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void sre$livingNotPushable(CallbackInfoReturnable<Boolean> cir) {
        if (CollisionRules.hasNotPushableRules() && CollisionRuntimeCache.isNotPushable((Entity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void sre$preFilterPushEntities(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.isSpectator() || !self.isAlive()) {
            ci.cancel();
            return;
        }
        if ((CollisionRules.hasCantPushableByRules() && CollisionRuntimeCache.isCantPushableBy(self))
                || (CollisionRules.hasNoPushRules() && CollisionRuntimeCache.isNoPush(self))) {
            ci.cancel();
            return;
        }
        PlayerTeam selfTeam = self.getTeam();
        if (selfTeam != null && selfTeam.getCollisionRule() == Team.CollisionRule.NEVER) {
            ci.cancel();
            return;
        }
        Level lvl = self.level();
        if (lvl.isClientSide) {
            Player localPlayer = CollisionRuntimeCache.getClientLocalPlayer(lvl);
            if (localPlayer == null
                    || localPlayer == self
                    || localPlayer.isSpectator()
                    || !localPlayer.isPushable()
                    || !CollisionRuntimeCache.intersectsXZThenY(self.getBoundingBox(), localPlayer.getBoundingBox())) {
                ci.cancel();
                return;
            }
            if (EntitySelector.pushableBy(self).test(localPlayer)) {
                this.doPush(localPlayer);
            }
            ci.cancel();
            return;
        }
        if (lvl instanceof SRESpatialQuery.LevelAccess spatialLevel
                && !spatialLevel.sre$hasIntersectingPushable(self, self.getBoundingBox())) {
            ci.cancel();
        }
    }

    @Inject(method = "onEffectAdded", at = @At("RETURN"))
    private void sre$invalidateCacheOnEffectAdded(MobEffectInstance effect, @Nullable Entity source, CallbackInfo ci) {
        this.sre$invalidateCollisionCache();
    }

    @Inject(method = "onEffectUpdated", at = @At("RETURN"))
    private void sre$invalidateCacheOnEffectUpdated(MobEffectInstance effect, boolean reapply, @Nullable Entity source, CallbackInfo ci) {
        this.sre$invalidateCollisionCache();
    }

    @Inject(method = "onEffectRemoved", at = @At("RETURN"))
    private void sre$invalidateCacheOnEffectRemoved(MobEffectInstance effect, CallbackInfo ci) {
        this.sre$invalidateCollisionCache();
    }

    @Inject(method = "removeEffectNoUpdate", at = @At("RETURN"))
    private void sre$invalidateCacheOnRemoveEffectNoUpdate(Holder<MobEffect> effect, CallbackInfoReturnable<MobEffectInstance> cir) {
        this.sre$invalidateCollisionCache();
    }

    @Inject(method = "decreaseAirSupply", at = @At("HEAD"), cancellable = true)
    private void sre$decreaseAirSupply(int currentAir, CallbackInfoReturnable<Integer> cir) {
        if ((Object) this instanceof Player player) {
            if (player.hasEffect(ModEffects.SAFE_TIME)) {
                cir.setReturnValue(currentAir);
                return;
            }
            if (SREGameWorldComponent.isKillerTeamRoleStatic(CollisionRuntimeCache.getPlayerRole(player))) {
                if (AreasWorldComponent.KEY.get(player.level()).areasSettings.killerNoDrowing) {
                    cir.setReturnValue(currentAir);
                }
            }
        }
    }

    @Inject(method = "tick", at = @At("HEAD"))
    public void tmm$addKnockbackWithKnife(CallbackInfo ci) {
        if ((Object) this instanceof Player player) {
            boolean holdingKnife = player.getMainHandItem().is(TMMItems.KNIFE);
            byte nextState = (byte) (holdingKnife ? 1 : 0);
            if (nextState == this.sre$lastKnifeHeldState && (!holdingKnife || (player.tickCount & 31) != 0)) {
                return;
            }
            this.sre$lastKnifeHeldState = nextState;
            updateAttribute(player.getAttribute(Attributes.ATTACK_KNOCKBACK), KNIFE_KNOCKBACK_MODIFIER, holdingKnife);
        }
    }

    @Unique
    private static void updateAttribute(AttributeInstance attribute, AttributeModifier modifier, boolean addOrKeep) {
        if (attribute != null) {
            boolean alreadyHasModifier = attribute.hasModifier(modifier.id());
            if (addOrKeep && !alreadyHasModifier) {
                attribute.addPermanentModifier(modifier);
            } else if (!addOrKeep && alreadyHasModifier) {
                attribute.removeModifier(modifier);
            }
        }
    }

    @Inject(method = "setSprinting", at = @At("HEAD"), cancellable = true)
    private void sre$restrictSprint(boolean sprinting, CallbackInfo ci) {
        if (sprinting && (Object) this instanceof Player p && (!RoleEquipment.allowSprint(p)
                || PlayerRuleEvents.BLOCK_SPRINT.invoker().test(p)
                || io.wifi.starrailexpress.util.StaminaExhaustionRules.isSprintBlockedByExhaustion(p))) {
            ci.cancel();
        }
    }

    @Inject(method = "updateFallFlying", at = @At("HEAD"), cancellable = true)
    private void sre$keepFlight(CallbackInfo ci) {
        if ((Object) this instanceof Player p && !p.level().isClientSide() && PlayerRuleEvents.MAINTAIN_FLIGHT.invoker().test(p)) ci.cancel();
    }

    @Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
    private void sre$preventTargeting(CallbackInfoReturnable<Boolean> cir) {
        if (WorldInteractionRules.untargetable((net.minecraft.world.entity.Entity) (Object) this)) cir.setReturnValue(false);
    }

    // Capture the portion before a drink turns into a bottle. The effect belongs to the eater.
    @WrapOperation(method = "completeUsingItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;finishUsingItem(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack sre$consumePortion(ItemStack stack, Level level, net.minecraft.world.entity.LivingEntity user,
                                         Operation<ItemStack> original) {
        if (!(user instanceof ServerPlayer player)) return original.call(stack, level, user);
        boolean milk = stack.getItem() instanceof net.minecraft.world.item.MilkBucketItem;
        var portion = PlateTrayBlockEntity.takePortion(stack);
        ItemStack result = original.call(stack, level, user);
        if (milk && player.isAlive() && !player.isSpectator()) RoleBehaviorEvents.AFTER_NUTRITION.invoker().run(player);
        if (!portion.isEmpty() && player.isAlive() && !player.isSpectator()) {
            PlateTrayBlockEntity.consumeSubstances(player, portion);
        }
        return result;
    }

    @ModifyReturnValue(method = "getJumpPower()F", at = @At("RETURN"))
    private float sre$jumpMultiplier(float power) {
        if (!((Object) this instanceof Player player)) return power;
        var movement = RoleEquipment.movement(player);
        return movement == null ? power : power * movement.jumpMultiplier();
    }

    @Inject(method = "hurt", at = @At("RETURN"))
    private void sre$afterDamage(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && amount > 0 && (Object) this instanceof ServerPlayer player)
            RoleBehaviorEvents.AFTER_DAMAGE.invoker().run(player);
    }

    @Inject(method = "stopSleeping", at = @At("HEAD"), cancellable = true)
    private void sre$guardWake(CallbackInfo ci) {
        if ((Object) this instanceof Player player && RoleBehaviorEvents.PREVENT_WAKE.invoker().matches(player)) ci.cancel();
    }
}
