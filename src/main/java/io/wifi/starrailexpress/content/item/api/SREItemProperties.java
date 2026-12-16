// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.item.api;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.SkinUtils;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
public class SREItemProperties {
    public interface HeldLikeBat {
    }
    public interface DoorCustomOpenItem {
    }
    public interface DropWhenDead {
        public default ItemStack onDrop(ServerPlayer player, ItemStack stack) { return stack; }
    }
    public interface DropRevolverWhenDead {
    }
    public interface HeldLikeRevolver {
    }
    public interface TrainWeapon {
    }
    public interface LeftClickHurtable {
        public default InteractionResult onTryHurt(Player attacker, Entity target, ItemStack mainhandItem) {
            return InteractionResult.PASS;
        }
        public default boolean onServerAttack(ServerPlayer attacker, ServerPlayer target, ItemStack mainhandItem) {
            return true;
        }
        public default boolean onServerAttackEntity(ServerPlayer attacker, Entity target, ItemStack mainhandItem) {
            return true;
        }
    }
    public interface LeftClickKillable extends LeftClickHurtable {
        @Override public default boolean onServerAttack(ServerPlayer attacker, ServerPlayer target, ItemStack mainhandItem) {
            if (attacker.getAttackStrengthScale(0.75F) < 1f) { return false; }
            if (GameUtils.isPlayerAliveAndSurvival(attacker) && GameUtils.isPlayerAliveAndSurvival(target)) {
                GameUtils.killPlayer(target, true, attacker, SkinUtils.getItemTypeResourceLocation(mainhandItem));
            }
            return false;
        }
    }
}
