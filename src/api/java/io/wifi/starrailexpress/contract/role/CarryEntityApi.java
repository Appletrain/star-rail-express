package io.wifi.starrailexpress.contract.role;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Optional high-level abstraction for carrying or holding another entity (e.g., princess carry,
 * shoulder carry, kidnap/hold mechanics) built purely on top of SRE's atomic behavior, collision,
 * pose, and camera contracts.
 *
 * <p>This API encapsulates the 8 recurring concerns of carried-entity mechanics without requiring
 * downstream Mixins:
 * <ol>
 *   <li><b>Relationship registry &amp; lookup</b>: add-ons keep ownership of their own state/sync
 *       and expose active carrier/carried pairs via {@link Provider}.</li>
 *   <li><b>Attachment point &amp; frame interpolation</b>: deterministic local-to-world anchor math
 *       ({@link #computeAttachmentPosition}, {@link #computeAttachmentYaw}, {@link #snapCarriedEntity})
 *       supporting both server tick updates and client {@code partialTick} rendering.</li>
 *   <li><b>Automatic physics &amp; travel locking</b>: bridges {@link RoleBehaviorEvents#KEEP_NO_PHYSICS}
 *       and {@link RoleBehaviorEvents#LOCK_TRAVEL} for carried players.</li>
 *   <li><b>Automatic push &amp; collision suppression</b>: lazily wires {@code CollisionRules.notPushable},
 *       {@code CollisionRules.noPush}, {@code CollisionRules.cantPushableBy}, and {@code CanCollideWith}
 *       for carrier/carried pairs with zero idle cost when no provider is registered.</li>
 *   <li><b>Automatic inventory, container, interaction &amp; input locking</b>: bridges
 *       {@link RoleBehaviorEvents#LOCK_INVENTORY}, {@link RoleBehaviorEvents#LOCK_CONTAINER_AND_VEHICLE},
 *       {@link RoleBehaviorEvents#CAN_OPEN_CONTAINER}, and {@link io.wifi.starrailexpress.contract.match.PlayerRuleEvents}
 *       (item use, block use, entity interact, entity attack, movement/jump/sneak input locks).</li>
 *   <li><b>Standardized release condition evaluation</b>: {@link #evaluateRelease} checks missing/removed
 *       entities, death/elimination, spectator transitions, dimension changes, and round end.</li>
 *   <li><b>Third-person pose &amp; held-item presentation</b>: optional built-in carrier arm poses
 *       ({@link CarryPose}) via {@code PlayerPoseRenderRegistry.AFTER_SETUP} and held-item hiding.</li>
 *   <li><b>Camera offset &amp; screen alignment</b>: optional first-person camera offset for the carried
 *       entity plus client container-screen blocking aligned with server {@code CAN_OPEN_CONTAINER}.</li>
 * </ol>
 */
public final class CarryEntityApi {
    private CarryEntityApi() {}

    /** Built-in third-person carrier arm pose presets applied at {@code PlayerPoseRenderRegistry.AFTER_SETUP}. */
    public enum CarryPose {
        /** Do not override the carrier's third-person arm pose. */
        NONE,
        /** Both arms raised forward in a front carry / hold stance. */
        FRONT_HOLD,
        /** Right arm raised to support an entity carried over the shoulder. */
        OVER_SHOULDER,
        /** Add-on supplies its own custom {@code PlayerPoseRenderRegistry.AFTER_SETUP} listener. */
        CUSTOM
    }

    /** Standardized reasons why an active carry relationship should be released. */
    public enum ReleaseReason {
        NONE,
        CARRIER_MISSING,
        CARRIED_MISSING,
        CARRIER_DEAD_OR_ELIMINATED,
        CARRIED_DEAD_OR_ELIMINATED,
        CARRIER_SPECTATOR,
        CARRIED_SPECTATOR,
        DIMENSION_CHANGED,
        ROUND_ENDED,
        MANUAL_RELEASE,
        ESCAPE
    }

    /**
     * Local-space attachment anchor relative to the carrier's position and facing yaw.
     *
     * @param forward          blocks in front of the carrier along yaw
     * @param up               vertical offset from carrier feet Y
     * @param right            lateral offset to the carrier's right
     * @param useHeadYaw       if {@code true}, derive facing from head yaw; otherwise body yaw
     * @param alignCarriedYaw  if {@code true}, {@link #snapCarriedEntity} aligns the carried entity's yaw
     */
    public record Attachment(double forward, double up, double right, boolean useHeadYaw, boolean alignCarriedYaw) {
        public static final Attachment DEFAULT_FRONT_HOLD = new Attachment(0.65D, 0.35D, 0.0D, false, true);
        public static final Attachment DEFAULT_OVER_SHOULDER = new Attachment(-0.20D, 1.35D, 0.42D, false, true);
    }

    /**
     * Declarative policy controlling all automated locks, pose, and camera adjustments for a carry pair.
     */
    public record CarryProfile(
            Attachment attachment,
            boolean lockCarriedPhysics,
            boolean lockCarriedTravel,
            boolean disablePushAndCollision,
            boolean lockCarriedInventory,
            boolean lockCarriedContainerAndHotbar,
            boolean lockCarriedInteractions,
            boolean lockCarriedMovementInput,
            boolean blockCarrierContainers,
            CarryPose carrierPose,
            boolean hideCarrierHeldItems,
            @Nullable Vec3 carriedCameraOffset
    ) {
        public CarryProfile {
            Objects.requireNonNull(attachment, "attachment");
            Objects.requireNonNull(carrierPose, "carrierPose");
        }

        public static final CarryProfile DEFAULT = builder().build();

        public static Builder builder() {
            return new Builder();
        }

        public static final class Builder {
            private Attachment attachment = Attachment.DEFAULT_FRONT_HOLD;
            private boolean lockCarriedPhysics = true;
            private boolean lockCarriedTravel = true;
            private boolean disablePushAndCollision = true;
            private boolean lockCarriedInventory = true;
            private boolean lockCarriedContainerAndHotbar = true;
            private boolean lockCarriedInteractions = true;
            private boolean lockCarriedMovementInput = true;
            private boolean blockCarrierContainers = true;
            private CarryPose carrierPose = CarryPose.FRONT_HOLD;
            private boolean hideCarrierHeldItems = false;
            private @Nullable Vec3 carriedCameraOffset = null;

            public Builder attachment(Attachment attachment) { this.attachment = Objects.requireNonNull(attachment); return this; }
            public Builder lockCarriedPhysics(boolean value) { this.lockCarriedPhysics = value; return this; }
            public Builder lockCarriedTravel(boolean value) { this.lockCarriedTravel = value; return this; }
            public Builder disablePushAndCollision(boolean value) { this.disablePushAndCollision = value; return this; }
            public Builder lockCarriedInventory(boolean value) { this.lockCarriedInventory = value; return this; }
            public Builder lockCarriedContainerAndHotbar(boolean value) { this.lockCarriedContainerAndHotbar = value; return this; }
            public Builder lockCarriedInteractions(boolean value) { this.lockCarriedInteractions = value; return this; }
            public Builder lockCarriedMovementInput(boolean value) { this.lockCarriedMovementInput = value; return this; }
            public Builder blockCarrierContainers(boolean value) { this.blockCarrierContainers = value; return this; }
            public Builder carrierPose(CarryPose pose) { this.carrierPose = Objects.requireNonNull(pose); return this; }
            public Builder hideCarrierHeldItems(boolean value) { this.hideCarrierHeldItems = value; return this; }
            public Builder carriedCameraOffset(@Nullable Vec3 offset) { this.carriedCameraOffset = offset; return this; }

            public CarryProfile build() {
                return new CarryProfile(
                        attachment,
                        lockCarriedPhysics,
                        lockCarriedTravel,
                        disablePushAndCollision,
                        lockCarriedInventory,
                        lockCarriedContainerAndHotbar,
                        lockCarriedInteractions,
                        lockCarriedMovementInput,
                        blockCarrierContainers,
                        carrierPose,
                        hideCarrierHeldItems,
                        carriedCameraOffset
                );
            }
        }
    }

    /** Snapshot of an active carrier/carried pairing. */
    public record CarryLink(LivingEntity carrier, Entity carried, CarryProfile profile) {
        public CarryLink {
            Objects.requireNonNull(carrier, "carrier");
            Objects.requireNonNull(carried, "carried");
            Objects.requireNonNull(profile, "profile");
        }
    }

    /**
     * Stateless adapter backed by an add-on's own synchronized role data or component state.
     * Implementations must be safe to call on both client and server game threads.
     */
    public interface Provider {
        /** Returns the active carry link if {@code entity} is currently being carried, or {@code null}. */
        @Nullable CarryLink carriedBy(Entity entity);

        /** Returns the active carry link if {@code carrier} is currently carrying someone, or {@code null}. */
        @Nullable CarryLink carrying(LivingEntity carrier);
    }

    private static final Map<ResourceLocation, Provider> PROVIDERS = new LinkedHashMap<>();
    private static volatile List<Provider> snapshot = List.of();
    private static final List<Runnable> ACTIVATION_HOOKS = new CopyOnWriteArrayList<>();
    private static volatile boolean activated = false;

    /**
     * Registers a carry-state provider under a unique identifier.
     * Calling this lazily activates SRE's collision/push bridges so unused rounds incur zero overhead.
     */
    public static synchronized void registerProvider(ResourceLocation id, Provider provider) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(provider, "provider");
        if (PROVIDERS.containsKey(id)) {
            throw new IllegalArgumentException("Duplicate carry provider " + id);
        }
        PROVIDERS.put(id, provider);
        snapshot = List.copyOf(PROVIDERS.values());
        if (!activated) {
            activated = true;
            for (Runnable hook : ACTIVATION_HOOKS) {
                hook.run();
            }
        }
    }

    /** Removes a previously registered provider (primarily for tests or reloadable modules). */
    public static synchronized boolean unregisterProvider(ResourceLocation id) {
        if (PROVIDERS.remove(id) == null) return false;
        snapshot = List.copyOf(PROVIDERS.values());
        return true;
    }

    /** Internal runtime hook executed once when the first carry provider is registered. */
    public static synchronized void onFirstProvider(Runnable hook) {
        Objects.requireNonNull(hook, "hook");
        if (activated) {
            hook.run();
        } else {
            ACTIVATION_HOOKS.add(hook);
        }
    }

    public static boolean hasProviders() {
        return !snapshot.isEmpty();
    }

    public static @Nullable CarryLink carriedBy(@Nullable Entity entity) {
        if (entity == null) return null;
        List<Provider> providers = snapshot;
        for (int i = 0, n = providers.size(); i < n; i++) {
            CarryLink link = providers.get(i).carriedBy(entity);
            if (link != null) return link;
        }
        return null;
    }

    public static @Nullable CarryLink carrying(@Nullable LivingEntity carrier) {
        if (carrier == null) return null;
        List<Provider> providers = snapshot;
        for (int i = 0, n = providers.size(); i < n; i++) {
            CarryLink link = providers.get(i).carrying(carrier);
            if (link != null) return link;
        }
        return null;
    }

    public static boolean isCarried(@Nullable Entity entity) {
        return carriedBy(entity) != null;
    }

    public static boolean isCarrying(@Nullable LivingEntity carrier) {
        return carrying(carrier) != null;
    }

    /**
     * Computes the world-space attachment position using linear interpolation across {@code partialTick}.
     * Pass {@code partialTick = 1.0F} on the server tick or the live render partial tick on the client.
     */
    public static Vec3 computeAttachmentPosition(LivingEntity carrier, Attachment attachment, float partialTick) {
        Objects.requireNonNull(carrier, "carrier");
        Objects.requireNonNull(attachment, "attachment");
        double baseX = Mth.lerp(partialTick, carrier.xo, carrier.getX());
        double baseY = Mth.lerp(partialTick, carrier.yo, carrier.getY());
        double baseZ = Mth.lerp(partialTick, carrier.zo, carrier.getZ());
        float yawDeg = computeAttachmentYaw(carrier, attachment, partialTick);
        double yawRad = yawDeg * Mth.DEG_TO_RAD;
        double forwardX = -Math.sin(yawRad);
        double forwardZ = Math.cos(yawRad);
        double rightX = -forwardZ;
        double rightZ = forwardX;
        return new Vec3(
                baseX + forwardX * attachment.forward() + rightX * attachment.right(),
                baseY + attachment.up(),
                baseZ + forwardZ * attachment.forward() + rightZ * attachment.right()
        );
    }

    /** Server-tick convenience overload equivalent to {@code computeAttachmentPosition(carrier, attachment, 1.0F)}. */
    public static Vec3 computeAttachmentPosition(LivingEntity carrier, Attachment attachment) {
        return computeAttachmentPosition(carrier, attachment, 1.0F);
    }

    /** Computes the interpolated carrier reference yaw in degrees for the given attachment. */
    public static float computeAttachmentYaw(LivingEntity carrier, Attachment attachment, float partialTick) {
        Objects.requireNonNull(carrier, "carrier");
        Objects.requireNonNull(attachment, "attachment");
        return attachment.useHeadYaw()
                ? Mth.rotLerp(partialTick, carrier.yHeadRotO, carrier.yHeadRot)
                : Mth.rotLerp(partialTick, carrier.yBodyRotO, carrier.yBodyRot);
    }

    /**
     * Snaps {@code carried} to the carrier's current attachment position, zeroes its velocity and fall distance,
     * and optionally aligns its yaw. Suitable for authoritative server ticks and client visual reconciliation.
     */
    public static void snapCarriedEntity(LivingEntity carrier, Entity carried, Attachment attachment) {
        Vec3 target = computeAttachmentPosition(carrier, attachment, 1.0F);
        carried.setPos(target.x, target.y, target.z);
        carried.setDeltaMovement(Vec3.ZERO);
        carried.resetFallDistance();
        if (attachment.alignCarriedYaw()) {
            float yaw = computeAttachmentYaw(carrier, attachment, 1.0F);
            carried.setYRot(yaw);
            if (carried instanceof LivingEntity living) {
                living.setYBodyRot(yaw);
                living.setYHeadRot(yaw);
            }
        }
    }

    /**
     * Evaluates standard lifecycle release conditions for an active carry link.
     *
     * @param carrier      current carrier entity (may be {@code null} if disconnected/unloaded)
     * @param carried      current carried entity (may be {@code null} if disconnected/unloaded)
     * @param roundRunning whether the current match round is still active
     * @return {@link ReleaseReason#NONE} when the carry should continue, or the triggering release reason
     */
    public static ReleaseReason evaluateRelease(@Nullable LivingEntity carrier, @Nullable Entity carried, boolean roundRunning) {
        if (!roundRunning) return ReleaseReason.ROUND_ENDED;
        if (carrier == null || carrier.isRemoved()) return ReleaseReason.CARRIER_MISSING;
        if (carried == null || carried.isRemoved()) return ReleaseReason.CARRIED_MISSING;
        if (carrier instanceof Player p && p.isSpectator()) return ReleaseReason.CARRIER_SPECTATOR;
        if (carried instanceof Player p && p.isSpectator()) return ReleaseReason.CARRIED_SPECTATOR;
        if (!carrier.isAlive()) return ReleaseReason.CARRIER_DEAD_OR_ELIMINATED;
        if (carried instanceof LivingEntity living && !living.isAlive()) return ReleaseReason.CARRIED_DEAD_OR_ELIMINATED;
        if (carrier.level() != carried.level()) return ReleaseReason.DIMENSION_CHANGED;
        return ReleaseReason.NONE;
    }
}
