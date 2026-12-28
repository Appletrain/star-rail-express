package io.wifi.starrailexpress.contract.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel.ArmPose;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Physical client player pose and hand/body rendering hooks.
 * All events declared in this registry are invoked directly by StarRailExpress client mixins.
 */
public final class PlayerPoseRenderRegistry {
    private PlayerPoseRenderRegistry() {}
    public interface Pose { ArmPose resolve(AbstractClientPlayer player, InteractionHand hand, ArmPose current); }
    public interface Hand { ItemStack resolve(AbstractClientPlayer player, InteractionHand hand, ItemStack current); }

    /** Invoked at {@code PlayerRenderer#getArmPose} tail to override the resolved {@link ArmPose}. */
    public static final Event<Pose> ARM_POSE = EventFactory.createArrayBacked(Pose.class,
            listeners -> (player, hand, pose) -> {
                for (var listener : listeners) pose = listener.resolve(player, hand, pose);
                return pose;
            });
    /** Invoked in {@code ItemInHandRenderer} to transform the item stack rendered in first-person hands. */
    public static final Event<Hand> FIRST_PERSON = EventFactory.createArrayBacked(Hand.class,
            listeners -> (player, hand, stack) -> {
                for (var listener : listeners) stack = listener.resolve(player, hand, stack);
                return stack;
            });

    public interface Rotation {
        void apply(AbstractClientPlayer player, PoseStack poses, float yaw, float partialTick);
    }
    /** Invoked at {@code LivingEntityRenderer#setupRotations} tail for {@link AbstractClientPlayer} instances. */
    public static final Event<Rotation> AFTER_ROTATIONS = EventFactory.createArrayBacked(Rotation.class,
            listeners -> (player, poses, yaw, partialTick) -> {
                for (var listener : listeners) listener.apply(player, poses, yaw, partialTick);
            });

    public interface ModelSetup {
        void apply(PlayerModel<?> model, LivingEntity entity, float walk, float speed, float age, float yaw, float pitch);
    }
    /** Invoked directly by SRE at {@code PlayerModel#setupAnim(LivingEntity, float, float, float, float, float)} HEAD. */
    public static final Event<ModelSetup> BEFORE_SETUP = EventFactory.createArrayBacked(ModelSetup.class,
            listeners -> (model, entity, walk, speed, age, yaw, pitch) -> {
                for (var listener : listeners) listener.apply(model, entity, walk, speed, age, yaw, pitch);
            });
    /** Invoked directly by SRE at {@code PlayerModel#setupAnim(LivingEntity, float, float, float, float, float)} TAIL. */
    public static final Event<ModelSetup> AFTER_SETUP = EventFactory.createArrayBacked(ModelSetup.class,
            listeners -> (model, entity, walk, speed, age, yaw, pitch) -> {
                for (var listener : listeners) listener.apply(model, entity, walk, speed, age, yaw, pitch);
            });

    public interface Viewmodel {
        void render(float partialTick, PoseStack poses, MultiBufferSource.BufferSource buffers, LocalPlayer player, int light);
    }
    /** Invoked in {@code ItemInHandRenderer#renderHandsWithItems} right before default hand rendering. */
    public static final Event<Viewmodel> BEFORE_HANDS = EventFactory.createArrayBacked(Viewmodel.class,
            listeners -> (partialTick, poses, buffers, player, light) -> {
                for (var listener : listeners) listener.render(partialTick, poses, buffers, player, light);
            });

    public interface HeldItem {
        boolean render(EntityModel<?> model, LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm, PoseStack poses, MultiBufferSource buffers, int light);
    }
    /** Invoked at {@code ItemInHandLayer#renderArmWithItem} HEAD; return {@code true} to replace vanilla item rendering. */
    public static final Event<HeldItem> HELD_ITEM = EventFactory.createArrayBacked(HeldItem.class,
            listeners -> (model, entity, stack, context, arm, poses, buffers, light) -> {
                for (var listener : listeners) if (listener.render(model, entity, stack, context, arm, poses, buffers, light)) return true;
                return false;
            });

    public interface HandsLayer {
        void render(EntityModel<?> model, LivingEntity entity, PoseStack poses, MultiBufferSource buffers, int light);
    }
    /** Invoked at {@code ItemInHandLayer#render} TAIL to append extra third-person hand overlays. */
    public static final Event<HandsLayer> AFTER_HELD_ITEMS = EventFactory.createArrayBacked(HandsLayer.class,
            listeners -> (model, entity, poses, buffers, light) -> {
                for (var listener : listeners) listener.render(model, entity, poses, buffers, light);
            });

    public interface Visibility {
        boolean hide(LivingEntity entity);
    }
    /** Invoked at {@code ItemInHandLayer#render} HEAD; return {@code true} to suppress third-person held items. */
    public static final Event<Visibility> HIDE_HELD_ITEMS = EventFactory.createArrayBacked(Visibility.class,
            listeners -> (entity) -> {
                for (var listener : listeners) if (listener.hide(entity)) return true;
                return false;
            });

    public interface PlayerRender {
        boolean render(AbstractClientPlayer player, float partialTick, PoseStack poses, MultiBufferSource buffers, int light);
    }
    /** Invoked at {@code LivingEntityRenderer#render} HEAD for {@link AbstractClientPlayer}; return {@code true} to cancel vanilla rendering. */
    public static final Event<PlayerRender> BEFORE_PLAYER = EventFactory.createArrayBacked(PlayerRender.class,
            listeners -> (player, partialTick, poses, buffers, light) -> {
                for (var listener : listeners) if (listener.render(player, partialTick, poses, buffers, light)) return true;
                return false;
            });
}
