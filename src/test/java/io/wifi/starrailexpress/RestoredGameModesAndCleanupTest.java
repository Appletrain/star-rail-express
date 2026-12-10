// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RestoredGameModesAndCleanupTest {

    @Test
    void sreGameModesDeclaresMurderAndAllSixRestoredModes() throws IOException {
        Set<String> fields = readStaticFieldNames("io/wifi/starrailexpress/api/SREGameModes.class");
        for (String expected : List.of(
                "MURDER", "ROLE_ROTATION", "TNT_TAG", "EVIL_WAR",
                "SUPER_LOOSE_END", "GAMBLER", "ROLE_PICK")) {
            assertTrue(fields.contains(expected), "SREGameModes must declare " + expected);
        }
    }

    @Test
    void restoredModeClassesAndPayloadsHaveZeroClientSideLeaks() throws IOException {
        List<String> serverCommonClasses = List.of(
                "io/wifi/starrailexpress/game/modes/SRERoleRotationGameMode.class",
                "io/wifi/starrailexpress/game/modes/SRETntTagGameMode.class",
                "io/wifi/starrailexpress/game/modes/SREEvilWarGameMode.class",
                "io/wifi/starrailexpress/game/modes/SRESuperLooseEndGameMode.class",
                "io/wifi/starrailexpress/game/modes/SREGamblerGameMode.class",
                "io/wifi/starrailexpress/game/modes/SRERolePickGameMode.class",
                "io/wifi/starrailexpress/network/gamemode/RoleDraftSyncS2CPayload.class",
                "io/wifi/starrailexpress/network/gamemode/RoleDraftSelectC2SPayload.class"
        );
        for (String cls : serverCommonClasses) {
            List<String> leaks = new ArrayList<>();
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(cls)) {
                assertNotNull(in, "Expected compiled class " + cls);
                new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                        return new MethodVisitor(Opcodes.ASM9) {
                            @Override
                            public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                                if (owner.startsWith("net/minecraft/client/")
                                        || owner.contains("/client/")) {
                                    leaks.add(cls + "#" + name + " -> " + owner + "." + mName);
                                }
                            }
                        };
                    }
                }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            }
            assertTrue(leaks.isEmpty(), "Dedicated-server unsafe client leak: " + leaks);
        }
    }

    @Test
    void retiredBloatClassesAndItemsAreRemovedWhileCoreItemsRemain() throws IOException {
        for (String removedClass : List.of(
                "io/wifi/starrailexpress/game/roles/SeekerRole.class",
                "io/wifi/ConfigCompact/ui/TestScreen.class",
                "org/agmas/harpymodloader/commands/ClassChangeTestCommand.class",
                "org/agmas/noellesroles/game/roles/special/dirt/DirtRole.class",
                "org/agmas/noellesroles/content/item/SealedArtifactItem.class",
                "org/agmas/noellesroles/minigame/DevilRouletteGame.class",
                "org/agmas/noellesroles/content/block/DevilRouletteTable.class",
                "org/agmas/noellesroles/content/block/LotteryMachineBlock.class",
                "org/agmas/noellesroles/client/screen/LotteryMachineGui.class",
                "org/agmas/noellesroles/init/ModMenus.class",
                "org/agmas/noellesroles/content/entity/RoleMineEntity.class",
                "org/agmas/noellesroles/content/entity/WheelchairFieldItemEntity.class"
        )) {
            assertNull(getClass().getClassLoader().getResource(removedClass),
                    "Retired class must not be packaged: " + removedClass);
        }

        Set<String> itemFields = readStaticFieldNames("org/agmas/noellesroles/init/ModItems.class");
        for (String kept : List.of("DEFIBRILLATOR", "WHEELCHAIR", "TIME_STOP_CLOCK", "LIGHTUP", "MONITOR_RECOVERY", "TAOMUDING")) {
            assertTrue(itemFields.contains(kept), "Protected Classic Murder / mode item must remain: " + kept);
        }
        for (String retired : List.of(
                "REPAIR_TOOLBOX", "SPARE_PARTS", "RESCUE_FLARE", "ROLE_MINE",
                "SEALED_COIN_OF_ECHOES", "SEALED_ARTIFACTS", "ZHANWEIFU1", "ZHANWEIFU2",
                "MAGNIFYING_GLASS", "CHEWING", "CLIP", "STEEL_BALL", "REVERSING_CARD", "TELEPHONE")) {
            assertFalse(itemFields.contains(retired), "Retired item must be removed: " + retired);
        }
    }

    @Test
    void hotPotatoItemDelegatesTransferToSRETntTagGameMode() throws IOException {
        boolean[] callsTransfer = {false};
        try (InputStream in = getClass().getClassLoader()
                .getResourceAsStream("org/agmas/noellesroles/content/item/HotPotatoItem.class")) {
            assertNotNull(in, "Missing HotPotatoItem.class");
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!"hurtEnemy".equals(name)) {
                        return null;
                    }
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                            if ("io/wifi/starrailexpress/game/modes/SRETntTagGameMode".equals(owner)
                                    && "tryTransferPotato".equals(mName)) {
                                callsTransfer[0] = true;
                            }
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        assertTrue(callsTransfer[0], "HotPotatoItem#hurtEnemy must invoke SRETntTagGameMode.tryTransferPotato");
    }

    private Set<String> readStaticFieldNames(String resourcePath) throws IOException {
        Set<String> names = new HashSet<>();
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(resourcePath)) {
            assertNotNull(in, "Missing class " + resourcePath);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                    if ((access & Opcodes.ACC_STATIC) != 0) {
                        names.add(name);
                    }
                    return null;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return names;
    }
}
