package io.wifi.starrailexpress.contract.match;

import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Optional role catalog and equipment ownership shared with the native balance rules. */
public interface RoleBalancePreset {
    enum Role { MERCENARY, STALKER, BLOOD_FEUDIST, BETTER_VIGILANTE, EXECUTIONER, UNDEAD_LORD, EXAMPLER, NINJA }
    record Benefits(int progress, boolean enabled) {}
    /** Production capability. DEFAULT preserves the native three-way event result. */
    default boolean providesGunDropRule() { return false; }
    default TriState decideGunDrop(boolean hit, boolean executionTarget, boolean frenzy, TriState original) {
        return original;
    }

    boolean assigned(Player player, Role role);
    boolean activeExampler(Player victim, Player examiner);
    boolean contractAttack(Player killer, Player victim);
    boolean canRetaliate(Player mercenary, Player target);
    void rememberAttacker(Player mercenary, Player target);
    Benefits benefits(Player player);
    boolean stalkerAttack(ServerPlayer attacker, Entity target);
    void lastStand(ServerPlayer player);
    boolean obsoletePsycho(Player player);
    void psychoStarted(Player player);
    void psychoStopped(Player player);
    boolean ownsPsychoEquipment(Player player);
    boolean hasFrenzyEquipment(Player player);
    void equipFrenzy(ServerPlayer player);
    void clearFrenzyEquipment(Player player);
}
