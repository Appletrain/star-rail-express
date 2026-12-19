// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.role;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.replay.GameReplayManager;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.contract.match.PlayerParticipation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.game.roles.innocence.fool.TarotAssemblyManager;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.MaChenXuPlayerComponent;
import org.agmas.noellesroles.role.BounsRoles;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import pro.fazeclan.river.stupid_express.role.necromancer.cca.NecromancerComponent;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

/** Read the current round on demand. A server can stop and be replaced in the same JVM. */
public final class RoleRuntime {
    private RoleRuntime() {}

    public static int killerCount(int participants) {
        return org.agmas.harpymodloader.commands.RoleCountManager.getKillerCount(participants);
    }

    public static int forcedVigilanteCount() {
        return org.agmas.harpymodloader.commands.RoleCountManager.forcedVigilanteCount;
    }

    public static boolean gunTracersEnabled() {
        return org.agmas.noellesroles.config.NoellesRolesConfig.instance().gunTracerEffect;
    }

    /** Repair obsolete zero player bounds for an opted-in pack without replacing admin settings. */
    public static boolean repairSpawnBounds(String namespace, boolean save) {
        var entries = org.agmas.noellesroles.config.SpawnInfoConfig.instance().roleDetails.maps;
        boolean changed = false;
        for (var role : io.wifi.starrailexpress.api.TMMRoles.ROLES.values()) {
            var id = role.identifier();
            if (!namespace.equals(id.getNamespace()) || !role.canSetSpawnInfoInConfig()) continue;
            var info = entries.get(id);
            if (info == null) {
                entries.put(id, new org.agmas.noellesroles.config.SpawnInfoConfig.SpawnInfo(
                        role.defaultEnableNeedPlayerCount, role.defaultEnableMaxPlayerCount,
                        role.defaultEnableChance, role.defaultMaxCount, role.defaultSpawnMaps));
                changed = true;
                continue;
            }
            if (info.minEnabledPlayer == 0) {
                info.minEnabledPlayer = -1;
                changed = true;
            }
            if (info.maxEnabledPlayer == 0) {
                info.maxEnabledPlayer = -1;
                changed = true;
            }
        }
        if (changed && save) org.agmas.noellesroles.config.SpawnInfoConfig.HANDLER.save();
        return changed;
    }

    public static boolean inOtherworld(ServerPlayer player) {
        var state = MaChenXuPlayerComponent.KEY.getNullable(player);
        return state != null && state.otherworldActive;
    }

    public static boolean inTarotMeeting() { return TarotAssemblyManager.havingMeeting; }

    public static boolean inRevivalTransition(ServerLevel level) {
        var state = RefugeeComponent.KEY.getNullable(level);
        return state != null && (state.isAnyRevivals || state.isPendingRestore);
    }

    /** An auxiliary arena can only enlarge the current playable area. */
    public static void extendPlayArea(ServerLevel level, AABB bounds) {
        if (!level.getServer().isSameThread()) throw new IllegalStateException("Off-thread play area change");
        var areas = AreasWorldComponent.KEY.get(level);
        var area = areas.getPlayArea();
        if (area != null) areas.setPlayArea(area.minmax(bounds));
    }

    /** Restore the shared revival charge and release active casters after a rejected revive. */
    public static void refundNecromancerRevive(ServerPlayer rejected) {
        var level = rejected.serverLevel();
        if (!level.getServer().isSameThread()) throw new IllegalStateException("Off-thread revive refund");
        var game = SREGameWorldComponent.KEY.getNullable(level);
        var state = NecromancerComponent.KEY.getNullable(level);
        if (state == null || game == null || PlayerParticipation.isActive(rejected)) return;
        state.increaseAvailableRevives();
        state.sync();
        for (var player : level.players()) {
            if (!PlayerParticipation.isActive(player)) continue;
            var role = game.getRole(player);
            if (role == null || !(role.identifier().equals(SERoles.NECROMANCER.identifier())
                    || role.identifier().equals(BounsRoles.CAT_NECROMANCER.identifier()))) continue;
            var ability = SREAbilityPlayerComponent.KEY.getNullable(player);
            if (ability != null && ability.hasCooldown()) ability.setCooldown(0);
        }
    }

    public static boolean inLobby() { return SRE.isLobby; }
    public static @Nullable MinecraftServer server() { return SRE.SERVER; }
    public static GameReplayManager replay() { return SRE.REPLAY_MANAGER; }
    public static ResourceLocation id(String path) { return SRE.id(path); }
}
