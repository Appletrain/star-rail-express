// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.minigame;
import net.minecraft.network.chat.Component;
public record QuestMinigame(String id, Component displayName) {
    public static QuestMinigame of(String id, String translationKey) {
        return new QuestMinigame(id, Component.translatable(translationKey));
    }
}
