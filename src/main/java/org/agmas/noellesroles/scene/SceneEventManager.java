// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.scene;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.init.NRSounds;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
public final class SceneEventManager {
    private SceneEventManager() {
    }
    private static final class Dwell {
        int ticks;
        long lastTick = Long.MIN_VALUE;
    }
    private static final Map<ResourceKey<Level>, Map<String, Dwell>> DWELL = new HashMap<>();
    private static String dwellKey(String channel, Player player) { return channel + "|" + player.getUUID(); }
    public static int reportDwell(ServerLevel level, Player player, String channel) {
        long now = level.getGameTime();
        Map<String, Dwell> map = DWELL.computeIfAbsent(level.dimension(), k -> new HashMap<>());
        Dwell d = map.computeIfAbsent(dwellKey(channel, player), k -> new Dwell());
        if (d.lastTick == now) {
        } else if (d.lastTick == now - 1) {
            d.ticks++;
        } else { d.ticks = 1; }
        d.lastTick = now;
        return d.ticks;
    }
    public static void resetDwell(ServerLevel level, Player player, String channel) {
        Map<String, Dwell> map = DWELL.get(level.dimension());
        if (map != null) { map.remove(dwellKey(channel, player)); }
    }
    public static int getDwell(ServerLevel level, Player player, String channel) {
        Map<String, Dwell> map = DWELL.get(level.dimension());
        if (map == null) { return 0; }
        Dwell d = map.get(dwellKey(channel, player));
        if (d == null) { return 0; }
        return (d.lastTick >= level.getGameTime() - 1) ? d.ticks : 0;
    }
    private static final Map<ResourceKey<Level>, Long> SABOTAGE_UNTIL = new HashMap<>();
    private static final Set<ResourceKey<Level>> SABOTAGE_TIMEOUT_HANDLED = new HashSet<>();
    private static final Map<ResourceKey<Level>, Long> ALARM_LAST_TICK = new HashMap<>();
    private static final long ALARM_INTERVAL = 40;
    public static void startSabotage(ServerLevel level, int durationTicks) {
        org.agmas.noellesroles.packet.MinigameSessions.clear(level, true);
        long until = durationTicks < 0 ? Long.MAX_VALUE : level.getGameTime() + durationTicks;
        SABOTAGE_UNTIL.put(level.dimension(), until);
    }
    public static void stopSabotage(ServerLevel level) {
        org.agmas.noellesroles.packet.MinigameSessions.clear(level, true);
        SABOTAGE_UNTIL.remove(level.dimension());
        SABOTAGE_TIMEOUT_HANDLED.remove(level.dimension());
        ALARM_LAST_TICK.remove(level.dimension());
    }
    public static boolean isSabotageActive(ServerLevel level) {
        Long until = SABOTAGE_UNTIL.get(level.dimension());
        return until != null && level.getGameTime() < until;
    }
    public static long sabotageRemaining(ServerLevel level) {
        Long until = SABOTAGE_UNTIL.get(level.dimension());
        if (until == null) { return 0; }
        return Math.max(0, until - level.getGameTime());
    }
    public static boolean checkAndHandleSabotageTimeout(ServerLevel level) {
        ResourceKey<Level> dim = level.dimension();
        Long until = SABOTAGE_UNTIL.get(dim);
        if (until == null || level.getGameTime() < until || SABOTAGE_TIMEOUT_HANDLED.contains(dim)) { return false; }
        SABOTAGE_TIMEOUT_HANDLED.add(dim);
        SABOTAGE_UNTIL.remove(dim);
        ALARM_LAST_TICK.remove(dim);
        for (var player : level.players()) {
            if (player.isSpectator()) continue;
            var mood = player.getComponent(io.wifi.starrailexpress.cca.SREPlayerMoodComponent.KEY);
            if (mood != null) { mood.addMood(-0.5f); }
            var gameWorld = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(level);
            var role = gameWorld.getRole(player);
            boolean shouldCooldown = !gameWorld.isKillerTeam(player)
                    || gameWorld.isRole(player, org.agmas.noellesroles.role.ModRoles.MAGICIAN);
            if (shouldCooldown && role != null) { applyHotbarCooldown(player, 15 * 20); }
        }
        return true;
    }
    private static void applyHotbarCooldown(net.minecraft.server.level.ServerPlayer player, int ticks) {
        var cooldowns = player.getCooldowns();
        for (int slot = 0; slot < 9; slot++) {
            var stack = player.getInventory().getItem(slot);
            if (stack.isEmpty()) continue;
            var item = stack.getItem();
            var current = cooldowns.cooldowns.get(item);
            if (current != null && current.endTime - cooldowns.tickCount > ticks) { continue; }
            cooldowns.addCooldown(item, ticks);
        }
    }
    public static void tickSabotageAlarm(ServerLevel level) {
        if (!isSabotageActive(level)) return;
        long now = level.getGameTime();
        Long last = ALARM_LAST_TICK.get(level.dimension());
        if (last != null && now - last < ALARM_INTERVAL) return;
        ALARM_LAST_TICK.put(level.dimension(), now);
        if (!level.players().isEmpty()) {
            var player = level.players().get(0);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    NRSounds.BROKEN_ALARM, SoundSource.MASTER, 0.8F, 1.0F);
        }
    }
    public static void clear(ServerLevel level) {
        DWELL.remove(level.dimension());
        SABOTAGE_UNTIL.remove(level.dimension());
        SABOTAGE_TIMEOUT_HANDLED.remove(level.dimension());
        ALARM_LAST_TICK.remove(level.dimension());
    }
}
