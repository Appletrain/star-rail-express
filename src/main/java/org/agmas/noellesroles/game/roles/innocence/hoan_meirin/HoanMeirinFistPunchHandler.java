// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.hoan_meirin;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AllowPlayerPunching;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.event.OnShieldBroken;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import io.wifi.starrailexpress.game.ServerDisconnect;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public class HoanMeirinFistPunchHandler {
    public static final Map<UUID, PunchRecord> PUNCH_RECORDS = new ConcurrentHashMap<>();
    private static final double SHOCKWAVE_RADIUS = 6.0;
    private static final double SHOCKWAVE_STRENGTH = 2.5;
    public static void applyShockwave(Player epicenter) {
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(epicenter.level());
        if (gw == null || !gw.isRunning()) {
            return;
        }
        Vec3 origin = epicenter.position();
        AABB searchBox = new AABB(origin.x - SHOCKWAVE_RADIUS, origin.y - SHOCKWAVE_RADIUS, origin.z - SHOCKWAVE_RADIUS,
                origin.x + SHOCKWAVE_RADIUS, origin.y + SHOCKWAVE_RADIUS, origin.z + SHOCKWAVE_RADIUS);
        List<Player> nearby = epicenter.level().getEntitiesOfClass(Player.class, searchBox,
                e -> e != epicenter && e.level() == epicenter.level() && GameUtils.isPlayerAliveAndSurvival(e));
        for (Player target : nearby) {
            double dx = target.getX() - origin.x;
            double dy = target.getY() - origin.y;
            double dz = target.getZ() - origin.z;
            double dist3d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist3d >= SHOCKWAVE_RADIUS) {
                continue;
            }
            double horizDist = Math.sqrt(dx * dx + dz * dz);
            double dirX;
            double dirZ;
            if (horizDist < 1.0e-6) {
                double angle = Math.random() * Math.PI * 2;
                dirX = Math.cos(angle);
                dirZ = Math.sin(angle);
            } else {
                dirX = dx / horizDist;
                dirZ = dz / horizDist;
            }
            double falloff = 1.0 - (dist3d / SHOCKWAVE_RADIUS);
            double strength = SHOCKWAVE_STRENGTH * falloff;
            target.knockback(strength, -dirX, -dirZ);
            target.hurtMarked = true;
        }
    }
    public static final int KILL_THRESHOLD = 5;
    public static void register() {
        OnShieldBroken.EVENT.register((player, killer) -> {
            SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(player.level());
            if (gw != null && gw.isRunning()
                    && gw.isRole(player, RedHouseRoles.HOAN_MEIRIN)
                    && GameUtils.isPlayerAliveAndSurvival(player)) {
                var data = io.wifi.starrailexpress.api.data.RoleData.getNullable(
                        org.agmas.noellesroles.role_data.vigilante.HoanMeirinRoleData.class, player);
                if (data != null && data.ownArmorGranted) {
                    data.ownArmorGranted = false;
                }
                HoanMeirinFistPunchHandler.applyShockwave(player);
            }
        });
        AllowPlayerPunching.EVENT.register((player) -> {
            SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(player.level());
            if (gw == null || !gw.isRunning() || player.hasEffect(ModEffects.SAFE_TIME)
                    || !GameUtils.isPlayerAliveAndSurvival(player)) {
                return false;
            }
            if (gw.isRole(player, RedHouseRoles.HOAN_MEIRIN)) {
                ItemStack mainHand = player.getMainHandItem();
                if (mainHand.isEmpty()) {
                    if (player.getCooldowns().isOnCooldown(Items.BARRIER))
                        return false;
                    return true;
                }
            }
            return false;
        });
        AttackEntityCallback.EVENT.register(HoanMeirinFistPunchHandler::onEntityDamaged);
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (victim != null && !victim.level().isClientSide()) {
                UUID victimUuid = victim.getUUID();
                PUNCH_RECORDS.remove(victimUuid);
                PUNCH_RECORDS.values().removeIf(record -> victimUuid.equals(record.targetUUID));
            }
        });
        ModdedRoleRemoved.EVENT.register((player, oldRole) -> {
            if (player != null && !player.level().isClientSide()) {
                PUNCH_RECORDS.remove(player.getUUID());
            }
        });
        ServerDisconnect.round((handler, server) -> {
            if (handler.getPlayer() != null) {
                UUID playerUuid = handler.getPlayer().getUUID();
                PUNCH_RECORDS.remove(playerUuid);
                PUNCH_RECORDS.values().removeIf(record -> playerUuid.equals(record.targetUUID));
            }
        });
    }
    public static InteractionResult onEntityDamaged(Player attacker, Level level, InteractionHand hand, Entity entity,
            EntityHitResult hitResult) {
        if (SRE.isLobby)
            return InteractionResult.PASS;
        var gameWorldComponent = SREGameWorldComponent.KEY.get(level);
        if (gameWorldComponent == null || !gameWorldComponent.isRunning())
            return InteractionResult.PASS;
        if (attacker.hasEffect(ModEffects.SAFE_TIME))
            return InteractionResult.PASS;
        if (!GameUtils.isPlayerAliveAndSurvival(attacker))
            return InteractionResult.PASS;
        if (!(entity instanceof Player victim) || victim.level() != level) { return InteractionResult.PASS; }
        if (!GameUtils.isPlayerAliveAndSurvival(victim))
            return InteractionResult.PASS;
        if (!gameWorldComponent.isRole(attacker, RedHouseRoles.HOAN_MEIRIN))
            return InteractionResult.PASS;
        if (victim.getCooldowns().isOnCooldown(Items.CLOCK)) { return InteractionResult.PASS; }
        ItemStack mainHand = attacker.getMainHandItem();
        if (!mainHand.isEmpty()) { return InteractionResult.PASS; }
        if (attacker.getCooldowns().isOnCooldown(Items.BARRIER))
            return InteractionResult.PASS;
        if (level.isClientSide) { return InteractionResult.SUCCESS; }
        if (attacker.getUUID().equals(entity.getUUID())) { return InteractionResult.PASS; }
        attacker.getCooldowns().addCooldown(Items.BARRIER, 6);
        UUID attackerUUID = attacker.getUUID();
        UUID victimUUID = victim.getUUID();
        PunchRecord record = PUNCH_RECORDS.computeIfAbsent(attackerUUID, k -> new PunchRecord());
        if (!victimUUID.equals(record.targetUUID)) {
            record.targetUUID = victimUUID;
            record.count = 0;
        }
        record.count++;
        int remaining = KILL_THRESHOLD - record.count;
        victim.hurt(attacker.damageSources().playerAttack(attacker), 1.0F);
        if (record.count >= KILL_THRESHOLD) {
            PUNCH_RECORDS.remove(attackerUUID);
            GameUtils.killPlayer(victim, true, attacker, Noellesroles.id("hoan_meirin_attack"));
            sendActionBar(attacker, Component.translatable("message.hoan_meirin_attack.3").withStyle(ChatFormatting.RED));
            return InteractionResult.SUCCESS_NO_ITEM_USED;
        } else {
            ChatFormatting color = remaining == 1 ? ChatFormatting.YELLOW : ChatFormatting.GREEN;
            sendActionBar(attacker, Component.translatable("message.hoan_meirin_attack.general", Component
                            .translatable("[%s/%s]", record.count, KILL_THRESHOLD).withStyle(ChatFormatting.WHITE))
                            .withStyle(color));
            return InteractionResult.SUCCESS_NO_ITEM_USED;
        }
    }
    private static void sendActionBar(Player player, Component message) {
        player.displayClientMessage(message, true
        );
    }
    private static class PunchRecord {
        UUID targetUUID = null;
        int count = 0;
    }
}
