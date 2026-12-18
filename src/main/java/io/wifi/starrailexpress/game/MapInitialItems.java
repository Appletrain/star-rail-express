// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;

import com.google.gson.JsonArray;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/** Map files store each starting stack as a single id;count string. */
public final class MapInitialItems {
    private MapInitialItems() {}

    public static boolean validEntry(Object value) {
        if (!(value instanceof String entry)) return false;
        int separator = entry.indexOf(';');
        if (separator < 1) return false;
        var id = ResourceLocation.tryParse(entry.substring(0, separator));
        if (id == null || id.getPath().isEmpty()) return false;
        try {
            return Integer.parseInt(entry.substring(separator + 1)) > 0;
        } catch (NumberFormatException invalid) {
            return false;
        }
    }

    /** Also accept the comma-only pairs advertised by the original tool. */
    public static String command(String input) {
        JsonArray values = new JsonArray();
        if (!input.isBlank()) {
            String[] parts = input.split(",", -1);
            boolean pairs = !input.contains(";");
            if (pairs && parts.length % 2 != 0) return null;
            for (int i = 0; i < parts.length; i++) {
                String entry = parts[i].trim();
                if (pairs) entry += ";" + parts[++i].trim();
                if (!validEntry(entry)) return null;
                values.add(entry);
            }
        }
        String command = "sre:area_manager set initialItems " + values;
        return command.length() <= FriendlyByteBuf.MAX_STRING_LENGTH ? command : null;
    }
}
