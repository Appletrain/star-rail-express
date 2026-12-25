// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class TaskOverlayContractTest {
    private static final String CLIENT = "org/agmas/noellesroles/client/";
    private static final String OVERLAY = CLIENT + "TaskBlockOverlayRenderer";

    @Test void disabledTaskVisionSkipsExtensionCallbacksAsWellAsNativeRendering() throws IOException {
        int callbacks = 0;
        for (String type : new String[]{CLIENT + "NoellesrolesClient", OVERLAY}) {
            var node = new ClassNode();
            try (var stream = getClass().getResourceAsStream("/" + type + ".class")) {
                assertNotNull(stream);
                new ClassReader(stream).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            }
            for (var method : node.methods) {
                if (method.name.equals("<clinit>")) continue;
                boolean disabledReturns = false;
                for (var instruction : method.instructions) {
                    if (!(instruction instanceof FieldInsnNode field) || field.getOpcode() != Opcodes.GETSTATIC) continue;
                    if (field.owner.equals(CLIENT + "NoellesrolesClient") && field.name.equals("isTaskInstinctEnabled")
                            && field.getNext() instanceof JumpInsnNode jump && jump.getOpcode() == Opcodes.IFNE
                            && jump.getNext().getOpcode() == Opcodes.RETURN) disabledReturns = true;
                    if (field.owner.equals(OVERLAY) && field.name.equals("AFTER")) {
                        assertTrue(disabledReturns, type + "." + method.name + " bypasses the task vision toggle");
                        callbacks++;
                    }
                }
            }
        }
        assertEquals(1, callbacks, "One extension pass per enabled frame");
    }

    @Test void fallbackTaskOverlayFlushesAtWorldRenderEventsEndAfterShaders() throws IOException {
        var node = new ClassNode();
        try (var stream = getClass().getResourceAsStream("/" + CLIENT + "NoellesrolesClient.class")) {
            assertNotNull(stream);
            new ClassReader(stream).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        boolean registersStart = false;
        boolean registersEnd = false;
        for (var method : node.methods) {
            for (var instruction : method.instructions) {
                if (instruction instanceof FieldInsnNode field
                        && field.owner.equals("net/fabricmc/fabric/api/client/rendering/v1/WorldRenderEvents")) {
                    if (field.name.equals("START")) registersStart = true;
                    if (field.name.equals("END")) registersEnd = true;
                }
            }
        }
        assertTrue(registersStart, "NoellesrolesClient must clear fallback task overlay queue on WorldRenderEvents.START");
        assertTrue(registersEnd, "NoellesrolesClient must flush fallback task overlays on WorldRenderEvents.END after Iris final pass");
    }
}
