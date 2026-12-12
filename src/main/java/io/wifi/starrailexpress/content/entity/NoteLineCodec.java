// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.entity;

import net.minecraft.network.chat.Component;

/**
 * Wire-compatible codec for translatable {@link NoteEntity} lines.
 * Kept separate from {@link NoteEntity} so pure unit tests can invoke it without initializing
 * {@code SynchedEntityData} before Minecraft bootstrap.
 */
public final class NoteLineCodec {
    public static final String TRANSLATABLE_LINE_PREFIX = "\0tr:";

    private NoteLineCodec() {}

    public static String translatableLine(String translationKey) {
        return TRANSLATABLE_LINE_PREFIX + translationKey;
    }

    public static Component resolveLineComponent(String rawLine) {
        if (rawLine != null && rawLine.startsWith(TRANSLATABLE_LINE_PREFIX)) {
            String key = rawLine.substring(TRANSLATABLE_LINE_PREFIX.length());
            if (!key.isEmpty()) {
                return Component.translatable(key);
            }
        }
        return Component.literal(rawLine == null ? "" : rawLine);
    }
}
