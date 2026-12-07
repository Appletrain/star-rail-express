// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.List;
public class MagnetItem extends Item {
    private static final double PULL_RADIUS = 8.0D;
    private static final double PULL_SPEED = 0.6D;
    private static final double SNAP_DISTANCE = 1.0D;
    public MagnetItem(Properties properties) { super(properties); }
    @Override public void inventoryTick(ItemStack itemStack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide())
            return;
        if (!(entity instanceof Player player))
            return;
        if (entity.isSpectator())
            return;
        Vec3 center = player.position().add(0, player.getBbHeight() / 2.0D, 0);
        AABB area = player.getBoundingBox().inflate(PULL_RADIUS);
        List<ItemEntity> items = level.getEntitiesOfClass(ItemEntity.class, area,
                item -> item.isAlive() && !item.hasPickUpDelay());
        for (ItemEntity item : items) {
            Vec3 toPlayer = center.subtract(item.position());
            double distance = toPlayer.length();
            if (distance < 1.0E-4D)
                continue;
            if (distance <= SNAP_DISTANCE) {
                item.setPos(player.getX(), player.getY(), player.getZ());
                continue;
            }
            Vec3 velocity = toPlayer.scale(PULL_SPEED / distance);
            item.setDeltaMovement(velocity);
            item.hasImpulse = true;
        }
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.noellesroles.magnet.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
