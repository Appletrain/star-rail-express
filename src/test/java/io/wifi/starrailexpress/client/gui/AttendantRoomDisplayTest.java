// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class AttendantRoomDisplayTest {
    private static final UUID TARGET = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID AMON_VICTIM = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID SKIN_VICTIM = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID EMBALMER_VICTIM = UUID.fromString("00000000-0000-0000-0000-000000000004");
    private static final UUID MORPH_VICTIM = UUID.fromString("00000000-0000-0000-0000-000000000005");
    private static final UUID SPLIT_VICTIM = UUID.fromString("00000000-0000-0000-0000-000000000006");
    private static final UUID CUSTOM_VICTIM = UUID.fromString("00000000-0000-0000-0000-000000000007");

    private static final Map<UUID, Integer> ROOMS = Map.of(
            TARGET, 1,
            AMON_VICTIM, 2,
            SKIN_VICTIM, 3,
            EMBALMER_VICTIM, 4,
            MORPH_VICTIM, 5,
            SPLIT_VICTIM, 6,
            CUSTOM_VICTIM, 7);

    @Test
    void usesRealRoomWhenUndisguised() {
        Integer room = AttendantRoomDisplay.resolveRoomNumber(
                TARGET, null, null, null, null, null, null, false, ROOMS);
        assertEquals(1, room);
    }

    @Test
    void followsDisguisePriorityOrder() {
        assertEquals(2, AttendantRoomDisplay.resolveRoomNumber(
                TARGET, AMON_VICTIM, SKIN_VICTIM, EMBALMER_VICTIM, MORPH_VICTIM, SPLIT_VICTIM, CUSTOM_VICTIM, false, ROOMS));
        assertEquals(3, AttendantRoomDisplay.resolveRoomNumber(
                TARGET, null, SKIN_VICTIM, EMBALMER_VICTIM, MORPH_VICTIM, SPLIT_VICTIM, CUSTOM_VICTIM, false, ROOMS));
        assertEquals(4, AttendantRoomDisplay.resolveRoomNumber(
                TARGET, null, null, EMBALMER_VICTIM, MORPH_VICTIM, SPLIT_VICTIM, CUSTOM_VICTIM, false, ROOMS));
        assertEquals(5, AttendantRoomDisplay.resolveRoomNumber(
                TARGET, null, null, null, MORPH_VICTIM, SPLIT_VICTIM, CUSTOM_VICTIM, false, ROOMS));
        assertEquals(6, AttendantRoomDisplay.resolveRoomNumber(
                TARGET, null, null, null, null, SPLIT_VICTIM, CUSTOM_VICTIM, false, ROOMS));
        assertEquals(7, AttendantRoomDisplay.resolveRoomNumber(
                TARGET, null, null, null, null, null, CUSTOM_VICTIM, false, ROOMS));
    }

    @Test
    void hidesRoomWhenNameIsObfuscatedOrMissing() {
        assertNull(AttendantRoomDisplay.resolveRoomNumber(
                TARGET, null, null, null, MORPH_VICTIM, null, null, true, ROOMS));
        assertNull(AttendantRoomDisplay.resolveRoomNumber(
                TARGET, null, null, null, null, null, null, false, Map.of()));
        assertNull(AttendantRoomDisplay.resolveRoomNumber(
                TARGET, null, null, null, null, null, null, false, Map.of(TARGET, 0)));
    }

    @Test
    void detectsObfuscatedRootAndSiblingComponents() {
        Component plain = Component.literal("Alice");
        Component obfuscatedRoot = Component.literal("??!?!").withStyle(ChatFormatting.OBFUSCATED);
        Component obfuscatedChild = Component.literal("Prefix")
                .append(Component.literal("urscrewed").withStyle(ChatFormatting.OBFUSCATED));

        assertFalse(AttendantRoomDisplay.isObfuscated(plain));
        assertTrue(AttendantRoomDisplay.isObfuscated(obfuscatedRoot));
        assertTrue(AttendantRoomDisplay.isObfuscated(obfuscatedChild));
    }
}
