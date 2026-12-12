// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 狙击枪装弹契约测试（门禁 2）：
 * 确保客户端按键入口、服务端 RELOAD 逻辑、双端冷却常量与三语提示文案保持一致，避免再次出现孤立未接线的装弹方法。
 */
class SniperReloadContractTest {

    private static final String INPUT_HANDLER = "io/wifi/starrailexpress/client/InputHandler";
    private static final String SNIPER_ITEM = "io/wifi/starrailexpress/content/item/SniperRifleItem";
    private static final String SNIPER_RECEIVER = "io/wifi/starrailexpress/network/original/SniperShootPayload$Receiver";

    private record MethodCall(String owner, String name, String desc) {}

    private record MethodInspection(List<MethodCall> calls, List<Object> constants, List<Integer> intOperands) {}

    private static MethodInspection inspectMethod(String internalClassName, String targetMethodName) throws IOException {
        List<MethodCall> calls = new ArrayList<>();
        List<Object> constants = new ArrayList<>();
        List<Integer> ints = new ArrayList<>();
        boolean[] found = {false};
        try (var in = SniperReloadContractTest.class.getClassLoader()
                .getResourceAsStream(internalClassName + ".class")) {
            assertNotNull(in, "Missing class resource: " + internalClassName);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!targetMethodName.equals(name) || (access & Opcodes.ACC_BRIDGE) != 0) {
                        return null;
                    }
                    found[0] = true;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String callName, String callDesc, boolean isInterface) {
                            calls.add(new MethodCall(owner, callName, callDesc));
                        }

                        @Override
                        public void visitLdcInsn(Object value) {
                            constants.add(value);
                        }

                        @Override
                        public void visitIntInsn(int opcode, int operand) {
                            ints.add(operand);
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        assertTrue(found[0], "Method not found: " + internalClassName + "#" + targetMethodName);
        return new MethodInspection(calls, constants, ints);
    }

    @Test
    void inputHandlerRegistersReloadKeybindAndCallsTryReload() throws IOException {
        MethodInspection clinit = inspectMethod(INPUT_HANDLER, "<clinit>");
        assertTrue(clinit.constants().contains("key.starrailexpress.sniper_reload"),
                "InputHandler must register key.starrailexpress.sniper_reload");
        assertTrue(clinit.intOperands().contains(GLFW.GLFW_KEY_R),
                "Sniper reload keybind must default to GLFW_KEY_R");

        MethodInspection tick = inspectMethod(INPUT_HANDLER, "onClientTick");
        assertTrue(tick.calls().contains(new MethodCall(
                        SNIPER_ITEM, "tryReloadFromKeybind", "(Lnet/minecraft/world/entity/player/Player;)V")),
                "InputHandler#onClientTick must invoke SniperRifleItem#tryReloadFromKeybind");
    }

    @Test
    void reloadCooldownMatchesBetweenClientAndServer() throws IOException {
        assertEquals(2, SniperRifleItem.MAX_AMMO);
        assertEquals(120, SniperRifleItem.RELOAD_COOLDOWN_TICKS);

        MethodInspection clientReload = inspectMethod(SNIPER_ITEM, "tryReloadFromKeybind");
        assertTrue(clientReload.intOperands().contains(SniperRifleItem.RELOAD_COOLDOWN_TICKS),
                "Client reload cooldown must use SniperRifleItem.RELOAD_COOLDOWN_TICKS (120)");
        assertFalse(clientReload.intOperands().contains(100),
                "Client reload cooldown must not drift back to legacy 100 ticks");

        MethodInspection serverReceive = inspectMethod(SNIPER_RECEIVER, "receive");
        assertTrue(serverReceive.intOperands().contains(SniperRifleItem.RELOAD_COOLDOWN_TICKS),
                "Server RELOAD handler must apply SniperRifleItem.RELOAD_COOLDOWN_TICKS (120)");
    }

    @Test
    void langFilesExposeReloadKeyAndConsistentBulletTooltip() throws IOException {
        Path langDir = Path.of("src/main/resources/assets/starrailexpress/lang");
        for (String file : List.of("zh_cn.json", "en_us.json", "zh_tw.json")) {
            JsonObject json = JsonParser.parseString(
                    Files.readString(langDir.resolve(file), StandardCharsets.UTF_8)).getAsJsonObject();
            assertTrue(json.has("key.starrailexpress.sniper_reload"),
                    file + " missing key.starrailexpress.sniper_reload");
            String bulletTooltip = json.get("item.trainmurdermystery.magnum_bullet.tooltip").getAsString();
            assertTrue(bulletTooltip.contains("R"),
                    file + " magnum_bullet.tooltip must instruct players to press R");
            assertFalse(bulletTooltip.contains("打开物品栏") || bulletTooltip.contains("打開物品欄")
                            || bulletTooltip.toLowerCase().contains("inventory"),
                    file + " magnum_bullet.tooltip must not reference removed inventory-click reload");
        }
    }
}
