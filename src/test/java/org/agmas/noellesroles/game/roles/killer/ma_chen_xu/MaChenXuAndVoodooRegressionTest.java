// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.ma_chen_xu;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class MaChenXuAndVoodooRegressionTest {

    @Test
    void maChenXuDeathHandlersExemptVoodooLoverArsonistAndSystemDeaths() throws IOException {
        ClassNode node = readClass("org/agmas/noellesroles/game/roles/killer/ma_chen_xu/MaChenXuEventHandler");

        MethodNode bypassMethod = node.methods.stream()
                .filter(m -> "bypassesOtherworldProtection".equals(m.name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing bypassesOtherworldProtection helper"));

        boolean callsBypassesPsychoArmor = false;
        Set<String> checkedDeathReasonFields = new HashSet<>();
        for (AbstractInsnNode insn : bypassMethod.instructions) {
            if (insn instanceof MethodInsnNode call
                    && "io/wifi/starrailexpress/rules/ArmorRules".equals(call.owner)
                    && "bypassesPsychoArmor".equals(call.name)) {
                callsBypassesPsychoArmor = true;
            }
            if (insn instanceof FieldInsnNode f
                    && "io/wifi/starrailexpress/game/GameConstants$DeathReasons".equals(f.owner)) {
                checkedDeathReasonFields.add(f.name);
            }
        }
        assertTrue(callsBypassesPsychoArmor,
                "bypassesOtherworldProtection must delegate VOODOO/BROKEN_HEART/IGNITED to ArmorRules.bypassesPsychoArmor");
        assertTrue(checkedDeathReasonFields.containsAll(Set.of("FELL_OUT_OF_TRAIN", "DISCONNECT", "DEATH_AFK")),
                "bypassesOtherworldProtection must exempt system deaths, found: " + checkedDeathReasonFields);

        long guardedDeathLambdas = node.methods.stream()
                .filter(m -> m.name.startsWith("lambda$register$") && m.desc.endsWith(")Z"))
                .filter(m -> invokesMethod(m, "org/agmas/noellesroles/game/roles/killer/ma_chen_xu/MaChenXuEventHandler",
                        "bypassesOtherworldProtection"))
                .count();
        assertEquals(2L, guardedDeathLambdas,
                "Both AllowPlayerDeath and AfterShieldAllowPlayerDeath handlers in MaChenXuEventHandler must check bypassesOtherworldProtection");
    }

    @Test
    void voodooDeathHandlerNeverClearsTargetToNull() throws IOException {
        ClassNode node = readClass("org/agmas/noellesroles/game/roles/innocence/voodoo/VoodooDeathHandler");
        boolean sawSetTarget = false;
        for (MethodNode method : node.methods) {
            AbstractInsnNode prev = null;
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof MethodInsnNode call
                        && "org/agmas/noellesroles/game/roles/innocence/voodoo/VoodooPlayerComponent".equals(call.owner)
                        && "setTarget".equals(call.name)) {
                    sawSetTarget = true;
                    assertFalse(prev != null && prev.getOpcode() == Opcodes.ACONST_NULL,
                            "VoodooDeathHandler must reset target to self UUID instead of null in " + method.name);
                }
                if (insn.getOpcode() >= 0) {
                    prev = insn;
                }
            }
        }
        assertTrue(sawSetTarget, "VoodooDeathHandler must still clear bound target after triggering");
    }

    @Test
    void voodooAndLengxiaoWidgetsDoNotReturnEarlyWhenTargetIsNull() throws IOException {
        for (String cls : List.of(
                "org/agmas/noellesroles/client/widget/VoodooPlayerWidget",
                "org/agmas/noellesroles/client/widget/LengxiaoPlayerWidget")) {
            ClassNode node = readClass(cls);
            MethodNode renderWidget = node.methods.stream()
                    .filter(m -> "renderWidget".equals(m.name))
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("Missing renderWidget in " + cls));

            Set<Integer> targetSlots = new HashSet<>();
            boolean sawTargetField = false;
            int faceDrawCalls = 0;

            AbstractInsnNode[] insns = renderWidget.instructions.toArray();
            for (int i = 0; i < insns.length; i++) {
                AbstractInsnNode insn = insns[i];
                if (insn instanceof FieldInsnNode f
                        && "org/agmas/noellesroles/game/roles/innocence/voodoo/VoodooPlayerComponent".equals(f.owner)
                        && "target".equals(f.name)) {
                    sawTargetField = true;
                    AbstractInsnNode next = nextRealInsn(insn.getNext());
                    if (next instanceof VarInsnNode store && store.getOpcode() == Opcodes.ASTORE) {
                        targetSlots.add(store.var);
                    } else if (next instanceof JumpInsnNode jump && jump.getOpcode() == Opcodes.IFNULL) {
                        AbstractInsnNode targetInsn = nextRealInsn(jump.label);
                        assertFalse(targetInsn instanceof InsnNode && targetInsn.getOpcode() == Opcodes.RETURN,
                                cls + "#renderWidget must not early-return immediately after reading null voodoo target");
                    }
                }
                if (insn instanceof VarInsnNode load && load.getOpcode() == Opcodes.ALOAD && targetSlots.contains(load.var)) {
                    AbstractInsnNode next = nextRealInsn(insn.getNext());
                    if (next instanceof JumpInsnNode jump && jump.getOpcode() == Opcodes.IFNULL) {
                        AbstractInsnNode targetInsn = nextRealInsn(jump.label);
                        assertFalse(targetInsn instanceof InsnNode && targetInsn.getOpcode() == Opcodes.RETURN,
                                cls + "#renderWidget must not early-return when voodoo target local is null");
                    }
                }
                if (insn instanceof MethodInsnNode m
                        && m.owner.endsWith("PlayerFaceRenderer")
                        && "draw".equals(m.name)) {
                    faceDrawCalls++;
                }
            }
            assertTrue(sawTargetField, cls + " must read VoodooPlayerComponent.target");
            assertTrue(faceDrawCalls >= 2, cls + " must draw player faces in both ready and cooldown/safe-time branches");
        }
    }

    private static boolean invokesMethod(MethodNode method, String owner, String name) {
        for (AbstractInsnNode insn : method.instructions) {
            if (insn instanceof MethodInsnNode call && owner.equals(call.owner) && name.equals(call.name)) {
                return true;
            }
        }
        return false;
    }

    private static AbstractInsnNode nextRealInsn(AbstractInsnNode start) {
        AbstractInsnNode cur = start;
        while (cur != null && cur.getOpcode() < 0) {
            cur = cur.getNext();
        }
        return cur;
    }

    private static AbstractInsnNode nextRealInsn(LabelNode label) {
        return nextRealInsn((AbstractInsnNode) label);
    }

    private static ClassNode readClass(String internalName) throws IOException {
        try (InputStream in = MaChenXuAndVoodooRegressionTest.class.getClassLoader()
                .getResourceAsStream(internalName + ".class")) {
            assertNotNull(in, "Missing class: " + internalName);
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            return node;
        }
    }
}
