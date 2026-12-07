// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.role.touhou.roles;
import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import io.wifi.starrailexpress.api.InstinctType;
import io.wifi.starrailexpress.api.RoleSkill.RoleSkillContext;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.Color;
import io.wifi.starrailexpress.util.SRENetworkMessageUtils;
import io.wifi.starrailexpress.api.TouhouRole;
import net.exmo.sre.subtitle.SubtitleS2CPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
public class THUtsuhoRole extends TouhouRole {
    public static final Map<UUID, UtsuhoNeedDrinkInfo> NEED_DRINK_TIME = new ConcurrentHashMap<>();
    private static record UtsuhoNeedDrinkInfo(long time, UUID killerUuid) {
    }
    public static final int SKILL_RANGE = 4;
    public static final int MAX_PLAYER_COUNT = 6;
    public static final int DRINK_THRESHOLD = 10 * 20;
    public THUtsuhoRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
        this.setToggledOnInstinctType(InstinctType.customWithFunction((self, target, selfRole, targetRole) -> {
            if (targetRole != null && ModRoles.isVisibleKillerTeammate(targetRole)) {
                return InstinctType.KILLER_INSTINCT;
            }
            return InstinctType.NONE;
        }));
    }
    @Override public void resetVariables() { NEED_DRINK_TIME.clear(); }
    public static void clearAllRadiation(MinecraftServer server) {
        if (NEED_DRINK_TIME.isEmpty()) { return; }
        if (server != null) {
            for (UUID uuid : new ArrayList<>(NEED_DRINK_TIME.keySet())) {
                ServerPlayer p = server.getPlayerList().getPlayer(uuid);
                if (p != null) { p.removeEffect(MobEffects.GLOWING); }
            }
        }
        NEED_DRINK_TIME.clear();
    }
    public static void tickRadiation(MinecraftServer server) {
        if (server == null || NEED_DRINK_TIME.isEmpty()) { return; }
        ArrayList<UUID> needClear = new ArrayList<>();
        ArrayList<Map.Entry<ServerPlayer, UtsuhoNeedDrinkInfo>> victims = new ArrayList<>();
        for (final var entry : NEED_DRINK_TIME.entrySet()) {
            UUID puid = entry.getKey();
            ServerPlayer p = server.getPlayerList().getPlayer(puid);
            if (p == null) {
                needClear.add(puid);
                continue;
            }
            SREGameWorldComponent gw = SREGameWorldComponent.KEY.getNullable(p.serverLevel());
            if (gw == null || !gw.isRunning() || !GameUtils.isPlayerAliveAndSurvival(p) || p.isInWater()) {
                needClear.add(puid);
                continue;
            }
            UtsuhoNeedDrinkInfo info = entry.getValue();
            long timenow = p.serverLevel().getGameTime();
            if (timenow >= info.time()) {
                victims.add(Map.entry(p, info));
                continue;
            }
            if (timenow % 30 == 0) { p.playNotifySound(NRSounds.C4_BEEP, SoundSource.MASTER, 1f, 1f); }
        }
        for (UUID puid : needClear) {
            if (NEED_DRINK_TIME.remove(puid) != null) {
                ServerPlayer p = server.getPlayerList().getPlayer(puid);
                if (p != null) { p.removeEffect(MobEffects.GLOWING); }
            }
        }
        for (var victimEntry : victims) {
            ServerPlayer p = victimEntry.getKey();
            UtsuhoNeedDrinkInfo info = NEED_DRINK_TIME.remove(p.getUUID());
            if (info != null) {
                p.removeEffect(MobEffects.GLOWING);
                ServerPlayer killer = info.killerUuid() != null ? server.getPlayerList().getPlayer(info.killerUuid()) : null;
                GameUtils.killPlayer(p, true, killer, GameConstants.DeathReasons.RADIATION);
            }
        }
    }
    public static boolean skillHandler(RoleSkillContext context) {
        final var player = context.player();
        final var level = player.serverLevel();
        final var gw = SREGameWorldComponent.KEY.getNullable(level);
        if (gw == null || !gw.isRunning() || !GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
        ArrayList<ServerPlayer> victims = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            if (victims.size() >= MAX_PLAYER_COUNT)
                break;
            if (p.getUUID().equals(player.getUUID()))
                continue;
            if (RoleUtils.isPlayerTheJob(p, THMiscRoles.REIUJI_UTSUHO))
                continue;
            if (!GameUtils.isPlayerAliveAndSurvival(p))
                continue;
            if (p.distanceToSqr(player) <= SKILL_RANGE * SKILL_RANGE) { victims.add(p); }
        }
        final long timenow = level.getGameTime();
        player.addEffect(ModEffects.of(MobEffects.GLOWING, DRINK_THRESHOLD, 1, true, true, true));
        for (var p : victims) {
            p.addEffect(ModEffects.of(MobEffects.GLOWING, DRINK_THRESHOLD, 1, true, true, true));
            NEED_DRINK_TIME.put(p.getUUID(), new UtsuhoNeedDrinkInfo(timenow + DRINK_THRESHOLD, player.getUUID()));
            p.playNotifySound(NRSounds.C4_BEEP, SoundSource.MASTER, 1f, 1f);
            SRENetworkMessageUtils.sendBroadcast(p,
                    Component.translatable("skill.noellesroles.utsuho.victim", DRINK_THRESHOLD / 20));
            SRENetworkMessageUtils.sendCODSubtitleToPlayer(p,
                    Component.translatable("skill.noellesroles.utsuho.victim_warning.title"),
                    Component.translatable("skill.noellesroles.utsuho.victim_warning.subtitle", DRINK_THRESHOLD / 20), 100,
                    Color.RED.getRGB(), false, SubtitleS2CPayload.POS_CENTER);
        }
        player.displayClientMessage(Component.translatable("skill.noellesroles.utsuho.triggered",
                Component.translatable("skill.noellesroles.utsuho").withStyle(ChatFormatting.GOLD), victims.size(),
                DRINK_THRESHOLD / 20).withStyle(ChatFormatting.AQUA), true);
        player.playNotifySound(NRSounds.C4_BEEP, SoundSource.MASTER, 1f, 1f);
        return true;
    }
    public static void playerDrink(Player player) {
        if (!(player instanceof ServerPlayer sp)) { return; }
        if (NEED_DRINK_TIME.remove(sp.getUUID()) != null) {
            sp.removeEffect(MobEffects.GLOWING);
        }
    }
}
