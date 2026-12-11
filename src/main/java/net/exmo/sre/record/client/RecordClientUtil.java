// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.record.client;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
public final class RecordClientUtil {
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter COMPACT_DATE_FORMAT =
            DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private RecordClientUtil() {
    }
    public static Component parseComponent(String json) {
        if (json == null || json.isBlank()) { return Component.empty(); }
        try {
            ClientPacketListener connection = Minecraft.getInstance().getConnection();
            RegistryAccess registryAccess = connection != null ? connection.registryAccess() : RegistryAccess.EMPTY;
            Component component = Component.Serializer.fromJson(json, registryAccess);
            return component == null ? Component.empty() : component;
        } catch (Exception exception) { return Component.literal(json); }
    }
    public static String formatDate(long epochMillis) { return DATE_FORMAT.format(Instant.ofEpochMilli(epochMillis)); }
    public static String formatCompactDate(long epochMillis) {
        return COMPACT_DATE_FORMAT.format(Instant.ofEpochMilli(epochMillis));
    }
    public static String formatFixedClock(long relativeMillis) {
        long totalSeconds = Math.max(0L, relativeMillis / 1000L);
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        return String.format(java.util.Locale.ROOT, "%02d:%02d", minutes, seconds);
    }
}
