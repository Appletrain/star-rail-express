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
}
