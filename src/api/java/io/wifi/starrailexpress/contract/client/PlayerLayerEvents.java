package io.wifi.starrailexpress.contract.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Cooperating cosmetic layers. The caller owns the surrounding pose stack. */
public final class PlayerLayerEvents {
    private PlayerLayerEvents() {}

    public interface Test { boolean hide(AbstractClientPlayer player); }
    public interface BodyYaw { float apply(AbstractClientPlayer player, float yaw, float partialTick); }
    public interface HeadItem {
        boolean draw(ItemInHandRenderer renderer, LivingEntity entity, ItemStack stack, ItemDisplayContext display,
                     boolean left, PoseStack poses, MultiBufferSource buffers, int light);
    }

    public static final Event<Test> HIDE_CAPE = test();
    public static final Event<Test> HIDE_ARM_ARMOR = test();
    public static final Event<BodyYaw> BODY_YAW = EventFactory.createArrayBacked(BodyYaw.class,
            listeners -> (player, yaw, partialTick) -> {
                for (var listener : listeners) yaw = listener.apply(player, yaw, partialTick);
                return yaw;
            });
    public static final Event<HeadItem> HEAD_ITEM = EventFactory.createArrayBacked(HeadItem.class,
            listeners -> (renderer, entity, stack, display, left, poses, buffers, light) -> {
                for (var listener : listeners) {
                    if (listener.draw(renderer, entity, stack, display, left, poses, buffers, light)) return true;
                }
                return false;
            });

    private static Event<Test> test() {
        return EventFactory.createArrayBacked(Test.class, listeners -> player -> {
            for (var listener : listeners) if (listener.hide(player)) return true;
            return false;
        });
    }
}
