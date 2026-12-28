// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.mixin.entity;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import io.wifi.starrailexpress.api.registry.RoleWorldRules;

import io.wifi.starrailexpress.api.WorldInteractionRules;
import io.wifi.starrailexpress.contract.match.PlayerRuleEvents;
import net.minecraft.sounds.SoundEvent;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerAFKComponent;
import io.wifi.starrailexpress.event.CanCollideWith;
import io.wifi.starrailexpress.util.CollisionRuntimeCache;
import io.wifi.starrailexpress.util.SRECollisionCacheHolder;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public class EntityMixin implements SRECollisionCacheHolder {
    @Inject(method = "playSound(Lnet/minecraft/sounds/SoundEvent;FF)V", at = @At("HEAD"), cancellable = true)
    private void sre$muteEntity(SoundEvent sound, float volume, float pitch, CallbackInfo ci) {
        if (PlayerRuleEvents.MUTE_ENTITY.invoker().suppress((Entity) (Object) this, sound)) ci.cancel();
    }

    @Shadow
    private Level level;

    @Unique
    private long sre$collisionCacheKey = Long.MIN_VALUE;
    @Unique
    private int sre$collisionCacheFlags;
    @Unique
    private long sre$teamCacheKey = Long.MIN_VALUE;
    @Unique
    @Nullable
    private PlayerTeam sre$cachedTeam;
    @Unique
    @Nullable
    private Level sre$cachedComponentLevel;
    @Unique
    @Nullable
    private SREGameWorldComponent sre$cachedGameWorld;
    @Unique
    @Nullable
    private WorldModifierComponent sre$cachedWorldModifier;

    @Override
    public long sre$getCollisionCacheKey() {
        return this.sre$collisionCacheKey;
    }

    @Override
    public void sre$setCollisionCacheKey(long key) {
        this.sre$collisionCacheKey = key;
    }

    @Override
    public int sre$getCollisionCacheFlags() {
        return this.sre$collisionCacheFlags;
    }

    @Override
    public void sre$setCollisionCacheFlags(int flags) {
        this.sre$collisionCacheFlags = flags;
    }

    @Override
    public long sre$getTeamCacheKey() {
        return this.sre$teamCacheKey;
    }

    @Override
    public void sre$setTeamCacheKey(long key) {
        this.sre$teamCacheKey = key;
    }

    @Override
    public @Nullable PlayerTeam sre$getCachedTeam() {
        return this.sre$cachedTeam;
    }

    @Override
    public void sre$setCachedTeam(@Nullable PlayerTeam team) {
        this.sre$cachedTeam = team;
    }

    @Override
    public @Nullable Level sre$getCachedComponentLevel() {
        return this.sre$cachedComponentLevel;
    }

    @Override
    public void sre$setCachedComponentLevel(@Nullable Level level) {
        this.sre$cachedComponentLevel = level;
    }

    @Override
    public @Nullable SREGameWorldComponent sre$getCachedGameWorld() {
        return this.sre$cachedGameWorld;
    }

    @Override
    public void sre$setCachedGameWorld(@Nullable SREGameWorldComponent component) {
        this.sre$cachedGameWorld = component;
    }

    @Override
    public @Nullable WorldModifierComponent sre$getCachedWorldModifier() {
        return this.sre$cachedWorldModifier;
    }

    @Override
    public void sre$setCachedWorldModifier(@Nullable WorldModifierComponent component) {
        this.sre$cachedWorldModifier = component;
    }

    @WrapMethod(method = "getTeam")
    public @Nullable PlayerTeam sre$cachedGetTeam(Operation<PlayerTeam> original) {
        Level lvl = this.level;
        if (lvl == null) {
            return original.call();
        }
        long key = CollisionRuntimeCache.computeTeamCacheKey(lvl);
        if (this.sre$teamCacheKey == key) {
            return this.sre$cachedTeam;
        }
        PlayerTeam resolved = original.call();
        this.sre$cachedTeam = resolved;
        this.sre$teamCacheKey = key;
        return resolved;
    }

    @Inject(method = "onExplosionHit", at = @At("HEAD"), cancellable = true)
    public void addHurtTagToPlayerWithExplosion(Entity direct, CallbackInfo ci) {
    }

    @Inject(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity$MovementEmission;emitsSounds()Z"))
    public void moving(MoverType p_19973_, Vec3 p_19974_, CallbackInfo ci) {
        Entity self = (Entity) (Object) this;
        if (self instanceof ServerPlayer serverPlayer) {
            SREPlayerAFKComponent.KEY.maybeGet(serverPlayer).ifPresent(SREPlayerAFKComponent::updateActivity);
        }
    }

    @WrapMethod(method = "canCollideWith")
    protected boolean tmm$solid(Entity other, Operation<Boolean> original) {
        if (SRE.isLobby) {
            return original.call(other);
        }
        Entity self = (Entity) (Object) this;
        SREGameWorldComponent gameWorldComponent = CollisionRuntimeCache.getGameWorld(self);
        if (gameWorldComponent != null && gameWorldComponent.isRunning()) {
            TrueFalseResult result = CanCollideWith.ENTITY.invoker().allowCollideWith(self, other);
            if (result == TrueFalseResult.FALSE) {
                return false;
            } else if (result == TrueFalseResult.TRUE) {
                return true;
            }
            if (CollisionRuntimeCache.matchesAnyCanCollideEntity(self, other)) {
                return true;
            }
            if (self instanceof Player sp) {
                TrueFalseResult result2 = CanCollideWith.PLAYER.invoker().allowCollideWith(sp, other);
                if (result2 == TrueFalseResult.FALSE) {
                    return false;
                } else if (result2 == TrueFalseResult.TRUE) {
                    return true;
                }
                if (other instanceof Player so) {
                    if (so.level().isClientSide) {
                        return false;
                    }
                    return CollisionRuntimeCache.canPlayersCollide(sp, so);
                }
            }
        }
        return original.call(other);
    }

    @Inject(method = "canSpawnSprintParticle", at = @At("HEAD"), cancellable = true)
    private void onSpawnSprintParticle(CallbackInfoReturnable<Boolean> ci) {
        if ((Object) this instanceof Player player && RoleWorldRules.get().hideSteps(player)) {
            ci.setReturnValue(false);
        }
    }

    @Inject(method = "playStepSound", at = @At("HEAD"), cancellable = true)
    private void onPlayStepSound(BlockPos pos, BlockState state, CallbackInfo ci) {
        if ((Object) this instanceof Player player
                && (PlayerRuleEvents.SILENT_STEPS.invoker().test(player) || RoleWorldRules.get().hideSteps(player))) {
            ci.cancel();
        }
    }

    @Inject(method = "isInvisibleTo", at = @At("HEAD"), cancellable = true)
    private void sre$restrictViewer(Player viewer, CallbackInfoReturnable<Boolean> result) {
        var entity = (Entity) (Object) this;
        if (entity instanceof Player player) {
            Boolean hidden = RoleWorldRules.get().invisibleTo(player, viewer);
            if (hidden != null) {
                result.setReturnValue(hidden);
                return;
            }
        }
        if (entity instanceof Player p && PlayerRuleEvents.HIDE_FROM.invoker().hide(p, viewer)
                || entity instanceof net.minecraft.world.entity.item.ItemEntity && WorldInteractionRules.hideDrop(entity, viewer)) {
            result.setReturnValue(true);
        }
    }

    @Inject(method = "broadcastToPlayer", at = @At("HEAD"), cancellable = true)
    private void sre$limitTracking(ServerPlayer viewer, CallbackInfoReturnable<Boolean> cir) {
        if (WorldInteractionRules.hideMarker((Entity) (Object) this, viewer)) cir.setReturnValue(false);
    }

    @ModifyReturnValue(method = "isInvisible", at = @At("RETURN"))
    private boolean sre$hidden(boolean original) {
        return original || (Object) this instanceof Player player && RoleWorldRules.get().invisible(player);
    }

    @ModifyReturnValue(method = "isInvisibleTo", at = @At("RETURN"))
    private boolean sre$viewerVisibility(boolean original, Player viewer) {
        return original && !RoleWorldRules.get().seeInvisible(viewer);
    }

    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void sre$entityNotPushable(CallbackInfoReturnable<Boolean> cir) {
        if (io.wifi.starrailexpress.rules.CollisionRules.hasNotPushableRules()
                && CollisionRuntimeCache.isNotPushable((Entity) (Object) this)) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), cancellable = true)
    private void sre$noPush(Entity other, CallbackInfo ci) {
        if (io.wifi.starrailexpress.rules.CollisionRules.hasNoPushRules()
                && CollisionRuntimeCache.blocksPush((Entity) (Object) this, other)) {
            ci.cancel();
        }
    }
}
