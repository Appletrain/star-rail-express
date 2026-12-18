package io.wifi.starrailexpress.contract.match;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Optional role catalog and equipment ownership shared with the native balance rules. */
public interface RoleBalancePreset {
    enum Role { MERCENARY, STALKER, BLOOD_FEUDIST, BETTER_VIGILANTE, EXECUTIONER, UNDEAD_LORD, EXAMPLER, NINJA }
    record Benefits(int progress, boolean enabled) {}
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
