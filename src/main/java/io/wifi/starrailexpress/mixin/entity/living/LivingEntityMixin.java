// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.entity.living;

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

    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void sre$preFilterPushEntities(CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (self.isSpectator() || !self.isAlive()) {
            ci.cancel();
            return;
        }
        if (CollisionRules.hasCantPushableByRules() && CollisionRuntimeCache.isCantPushableBy(self)) {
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
}

