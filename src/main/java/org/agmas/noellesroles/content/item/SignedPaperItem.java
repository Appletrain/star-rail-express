// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.role.ModRoles;
import java.util.List;
public class SignedPaperItem extends Item {
    private static final double RANGE = 16.0;
    public static final double HIGHLIGHT_RANGE_SQR = RANGE * RANGE;
    public static final int HIGHLIGHT_COLOR = 0xFFFFFFFF;
    private static final double FOV_COS_THRESHOLD = Math.cos(Math.toRadians(60));
    public SignedPaperItem(Properties properties) { super(properties); }
    @Override public void inventoryTick(ItemStack itemStack, Level level, Entity entity, int i, boolean bl) {
        if (level.isClientSide())
            return;
        if (!(entity instanceof Player player))
            return;
        Vec3 eyePos = player.getEyePosition();
        Vec3 lookVec = player.getLookAngle();
        List<Player> nearby = level.getEntitiesOfClass(Player.class, new AABB(
                        eyePos.x - RANGE, eyePos.y - RANGE, eyePos.z - RANGE,
                        eyePos.x + RANGE, eyePos.y + RANGE, eyePos.z + RANGE), e -> e != player);
        for (Player target : nearby) {
            if (target.isSpectator())
                continue;
            Vec3 toTarget = target.getEyePosition().subtract(eyePos);
            if (toTarget.lengthSqr() < 1e-6)
                continue;
            double dot = lookVec.dot(toTarget.normalize());
            if (dot > FOV_COS_THRESHOLD && isStarPlayer(target) && level.getGameTime() % 20 == 0) {
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 0, false, false));
                break;
            }
        }
    }
    public static boolean hasMatchingSignedPaper(Player viewer, Player target) {
        if (viewer == null || target == null) {
            return false;
        }
        String targetName = target.getScoreboardName();
        if (targetName == null || targetName.isEmpty()) {
            return false;
        }
        var inventory = viewer.getInventory();
        for (ItemStack stack : inventory.items) {
            if (matchesOwner(stack, targetName)) {
                return true;
            }
        }
        for (ItemStack stack : inventory.offhand) {
            if (matchesOwner(stack, targetName)) {
                return true;
            }
        }
        return false;
    }
    private static boolean matchesOwner(ItemStack stack, String targetName) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof SignedPaperItem)) {
            return false;
        }
        String owner = stack.getOrDefault(io.wifi.starrailexpress.index.SREDataComponentTypes.OWNER, "");
        return targetName.equals(owner);
    }
    public static boolean isStarPlayer(Player player) {
        return SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.SUPERSTAR);
    }
}
