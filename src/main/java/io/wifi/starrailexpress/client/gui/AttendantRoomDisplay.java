// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.client.ClientAmonState;
import org.agmas.noellesroles.client.ClientEmbalmerState;
import org.agmas.noellesroles.client.ClientSkincrawlerState;
import org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SkinSplitPersonalityComponent;

import java.util.Map;
import java.util.UUID;

/**
 * Resolves the Attendant's crosshair room-number suffix, following visual disguises
 * so disguised players display the disguised identity's spawn room number.
 */
public final class AttendantRoomDisplay {
    private AttendantRoomDisplay() {
    }

    public static @Nullable Component resolveRoomSuffix(
            Player self,
            Player target,
            Component resolvedNametag,
            boolean customName) {
        if (self == null || target == null || self.isSpectator()) {
            return null;
        }
        SREGameWorldComponent game = SREClient.gameComponent;
        if (game == null || !game.isRunning() || !game.isRole(self, ModRoles.ATTENDANT)) {
            return null;
        }
        if (resolvedNametag == null || resolvedNametag.getString().isEmpty()) {
            return null;
        }
        if (isObfuscated(resolvedNametag)) {
            return null;
        }
        UUID targetUuid = target.getUUID();
        UUID amonTarget = ClientAmonState.disguiseTargetFor(targetUuid);
        UUID skincrawlerTarget = ClientSkincrawlerState.stolenSkinFor(targetUuid);
        UUID embalmerTarget = ClientEmbalmerState.isActive()
                ? ClientEmbalmerState.replacement(targetUuid)
                : null;
        MorphlingPlayerComponent morphling = MorphlingPlayerComponent.KEY.getNullable(target);
        UUID morphlingTarget = (morphling != null && morphling.getMorphTicks() > 0) ? morphling.disguise : null;
        SkinSplitPersonalityComponent split = SkinSplitPersonalityComponent.KEY.getNullable(target);
        UUID splitTarget = split == null ? null : split.getSkinToAppearAs();

        Map<UUID, Integer> roomMap = SREClient.getClientRoomMap();
        UUID customMatched = customName ? matchPlayerUuidByDisplayedName(resolvedNametag.getString(), roomMap) : null;

        Integer room = resolveRoomNumber(
                targetUuid,
                amonTarget,
                skincrawlerTarget,
                embalmerTarget,
                morphlingTarget,
                splitTarget,
                customMatched,
                false,
                roomMap);
        if (room == null || room <= 0) {
            return null;
        }
        return Component.translatable("hud.noellesroles.attendant.room_suffix", room)
                .withStyle(ChatFormatting.GOLD);
    }

    static boolean isObfuscated(@Nullable Component component) {
        if (component == null) {
            return false;
        }
        if (component.getStyle().isObfuscated()) {
            return true;
        }
        for (Component sibling : component.getSiblings()) {
            if (isObfuscated(sibling)) {
                return true;
            }
        }
        return false;
    }

    static @Nullable Integer resolveRoomNumber(
            @Nullable UUID targetUuid,
            @Nullable UUID amonTarget,
            @Nullable UUID skincrawlerTarget,
            @Nullable UUID embalmerTarget,
            @Nullable UUID morphlingTarget,
            @Nullable UUID splitPersonalityTarget,
            @Nullable UUID customNameMatchedUuid,
            boolean obfuscated,
            @Nullable Map<UUID, Integer> roomMap) {
        if (obfuscated || roomMap == null || roomMap.isEmpty()) {
            return null;
        }
        UUID identity = resolveVisualIdentityUuid(
                targetUuid,
                amonTarget,
                skincrawlerTarget,
                embalmerTarget,
                morphlingTarget,
                splitPersonalityTarget,
                customNameMatchedUuid);
        if (identity == null) {
            return null;
        }
        Integer room = roomMap.get(identity);
        return (room != null && room > 0) ? room : null;
    }

    static @Nullable UUID resolveVisualIdentityUuid(
            @Nullable UUID targetUuid,
            @Nullable UUID amonTarget,
            @Nullable UUID skincrawlerTarget,
            @Nullable UUID embalmerTarget,
            @Nullable UUID morphlingTarget,
            @Nullable UUID splitPersonalityTarget,
            @Nullable UUID customNameMatchedUuid) {
        if (amonTarget != null) {
            return amonTarget;
        }
        if (skincrawlerTarget != null) {
            return skincrawlerTarget;
        }
        if (embalmerTarget != null) {
            return embalmerTarget;
        }
        if (morphlingTarget != null) {
            return morphlingTarget;
        }
        if (splitPersonalityTarget != null) {
            return splitPersonalityTarget;
        }
        if (customNameMatchedUuid != null) {
            return customNameMatchedUuid;
        }
        return targetUuid;
    }

    private static @Nullable UUID matchPlayerUuidByDisplayedName(String rawDisplayedName, Map<UUID, Integer> roomMap) {
        if (rawDisplayedName == null || roomMap == null || roomMap.isEmpty()) {
            return null;
        }
        String displayedName = ChatFormatting.stripFormatting(rawDisplayedName);
        if (displayedName == null) {
            return null;
        }
        String trimmed = displayedName.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        for (Map.Entry<UUID, PlayerInfo> entry : ClientSkinCache.PLAYER_ENTRIES_CACHE.entrySet()) {
            UUID uuid = entry.getKey();
            PlayerInfo info = entry.getValue();
            if (uuid != null && roomMap.containsKey(uuid) && matchesPlayerInfo(trimmed, info)) {
                return uuid;
            }
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getConnection() != null) {
            for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
                if (info == null || info.getProfile() == null) {
                    continue;
                }
                UUID uuid = info.getProfile().getId();
                if (uuid != null && roomMap.containsKey(uuid) && matchesPlayerInfo(trimmed, info)) {
                    return uuid;
                }
            }
        }
        return null;
    }

    private static boolean matchesPlayerInfo(String displayedName, @Nullable PlayerInfo info) {
        if (info == null || info.getProfile() == null) {
            return false;
        }
        String profileName = info.getProfile().getName();
        if (profileName != null && profileName.equals(displayedName)) {
            return true;
        }
        Component tabName = info.getTabListDisplayName();
        if (tabName != null) {
            String stripped = ChatFormatting.stripFormatting(tabName.getString());
            if (stripped != null && stripped.trim().equals(displayedName)) {
                return true;
            }
        }
        return false;
    }
}
