// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.jade_general;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.wifi.starrailexpress.content.block.SmallDoorBlock;
import io.wifi.starrailexpress.content.block_entity.DoorBlockEntity;
import io.wifi.starrailexpress.content.block_entity.SmallDoorBlockEntity;
import io.wifi.starrailexpress.content.block_entity.TicketGateBlockEntity;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class JadeGeneralDoorKickTest {

    private record Call(String owner, String name, String desc) {}

    @BeforeAll
    static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static List<Call> collectCalls(String internalClassName, String methodName) throws IOException {
        List<Call> calls = new ArrayList<>();
        boolean[] found = {false};
        try (var in = JadeGeneralDoorKickTest.class.getClassLoader()
                .getResourceAsStream(internalClassName + ".class")) {
            assertNotNull(in, "Missing class resource: " + internalClassName);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    if (!methodName.equals(name) || (access & Opcodes.ACC_BRIDGE) != 0) {
                        return null;
                    }
                    found[0] = true;
                    return new MethodVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitMethodInsn(int opcode, String owner, String callName, String callDesc, boolean isInterface) {
                            calls.add(new Call(owner, callName, callDesc));
                        }
                    };
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        assertTrue(found[0], "Method not found: " + internalClassName + "#" + methodName);
        return calls;
    }

    private static List<String> collectMethodNames(String internalClassName) throws IOException {
        List<String> names = new ArrayList<>();
        try (var in = JadeGeneralDoorKickTest.class.getClassLoader()
                .getResourceAsStream(internalClassName + ".class")) {
            assertNotNull(in, "Missing class resource: " + internalClassName);
            new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                @Override
                public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                    names.add(name);
                    return null;
                }
            }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return names;
    }

    private static final class ProbeDoorEntity extends DoorBlockEntity {
        int toggleBlocksCalls = 0;
        int toggleSoundCalls = 0;
        boolean stateOpen;

        ProbeDoorEntity(BlockPos pos, BlockState state) {
            super(BlockEntityType.BARREL, pos, state);
            this.stateOpen = state.getValue(SmallDoorBlock.OPEN);
        }

        void forceLastUpdate(long tick) {
            this.lastUpdate = tick;
        }

        @Override
        public void toggle(boolean silent, int ticks) {
            if (this.isBlasted()) {
                return;
            }
            this.open = !this.open;
            this.stateOpen = this.open;
            if (!silent) {
                this.toggleSoundCalls++;
            }
            this.toggleBlocks();
        }

        @Override
        protected void toggleBlocks() {
            this.toggleBlocksCalls++;
        }
    }

    @Test
    void needsForceBreakOpenCoversAllClosedAndDesyncedDoorStates() {
        BlockState closedState = Blocks.BARREL.defaultBlockState().setValue(SmallDoorBlock.OPEN, false);
        BlockState openState = Blocks.BARREL.defaultBlockState().setValue(SmallDoorBlock.OPEN, true);

        SmallDoorBlockEntity door = new SmallDoorBlockEntity(BlockEntityType.BARREL, BlockPos.ZERO, closedState);
        door.setKeyName("locked:alarmed:reinforced:101");
        door.setJammed(1200);
        door.setCooldown(10);
        assertTrue(JadeGeneralDoorKicker.needsForceBreakOpen(closedState, door),
                "Closed locked/jammed/reinforced door on cooldown must be eligible for force-kick");

        // Abnormal state: blasted but still closed -> still eligible to break open
        door.setBlasted(true);
        assertTrue(JadeGeneralDoorKicker.needsForceBreakOpen(closedState, door),
                "Abnormal blasted-but-closed door must still be kicked open");

        // Desynced state: block entity says open, block state says closed -> still kick open
        door.setOpen(true);
        assertTrue(JadeGeneralDoorKicker.needsForceBreakOpen(closedState, door),
                "Desynced door with closed blockstate must still be kicked open");

        // Fully open door -> do not re-trigger break-open
        assertFalse(JadeGeneralDoorKicker.needsForceBreakOpen(openState, door),
                "Already open door must not be broken again");
    }

    @Test
    void doorBlastClearsJamCooldownForcesOpenAndSupportsSilentLinkedDoors() {
        BlockState closedState = Blocks.BARREL.defaultBlockState().setValue(SmallDoorBlock.OPEN, false);
        ProbeDoorEntity door = new ProbeDoorEntity(BlockPos.ZERO, closedState);
        door.setJammed(1200);
        door.setCooldown(10);
        door.setBlasted(true); // simulate abnormal blasted-while-closed state
        door.forceLastUpdate(42L);

        door.blast(false);

        assertTrue(door.isOpen(), "blast must force closed door open");
        assertTrue(door.stateOpen, "blast must toggle blocks to open");
        assertTrue(door.isBlasted(), "blast must mark door permanently blasted (no auto-close)");
        assertFalse(door.isJammed(), "blast must clear lockpick jam timer");
        assertFalse(door.isInCooldown(), "blast must clear interaction cooldown");
        assertEquals(1, door.toggleBlocksCalls);
        assertEquals(1, door.toggleSoundCalls);

        ProbeDoorEntity linkedDoor = new ProbeDoorEntity(BlockPos.ZERO.east(), closedState);
        linkedDoor.setJammed(1200);
        linkedDoor.blast(true);
        assertTrue(linkedDoor.isOpen());
        assertTrue(linkedDoor.isBlasted());
        assertFalse(linkedDoor.isJammed());
        assertEquals(1, linkedDoor.toggleBlocksCalls);
        assertEquals(0, linkedDoor.toggleSoundCalls, "Silent linked door blast must not spam toggle sound");
    }

    @Test
    void ticketGateBlastedStatePersistsAndResetsForNewRound() throws Exception {
        BlockState closedGate = Blocks.BARREL.defaultBlockState().setValue(SmallDoorBlock.OPEN, false);
        TicketGateBlockEntity gate = new TicketGateBlockEntity(BlockEntityType.BARREL, BlockPos.ZERO, closedGate);
        assertFalse(gate.isBlasted());

        gate.blast();
        assertTrue(gate.isBlasted());

        CompoundTag tag = new CompoundTag();
        var saveMethod = TicketGateBlockEntity.class.getDeclaredMethod("saveAdditional", CompoundTag.class, HolderLookup.Provider.class);
        saveMethod.setAccessible(true);
        saveMethod.invoke(gate, tag, null);
        assertTrue(tag.getBoolean("Blasted"), "Blasted flag must serialize into TicketGateBlockEntity NBT");

        TicketGateBlockEntity reloaded = new TicketGateBlockEntity(BlockEntityType.BARREL, BlockPos.ZERO, closedGate);
        var loadMethod = TicketGateBlockEntity.class.getDeclaredMethod("loadAdditional", CompoundTag.class, HolderLookup.Provider.class);
        loadMethod.setAccessible(true);
        loadMethod.invoke(reloaded, tag, null);
        assertTrue(reloaded.isBlasted(), "Blasted flag must deserialize from TicketGateBlockEntity NBT");

        assertTrue(reloaded.resetForNewRound(), "First round reset should clear blasted state");
        assertFalse(reloaded.isBlasted());
        assertFalse(reloaded.resetForNewRound(), "Second round reset should report no change");

        // Ensure openTicks field stays zeroed after reset
        Field openTicksField = TicketGateBlockEntity.class.getDeclaredField("openTicks");
        openTicksField.setAccessible(true);
        assertEquals(0, openTicksField.getInt(reloaded));
    }

    @Test
    void jadeGeneralRemovesAllDoorPermissionGuardsAndUsesCrowbarBlastFlow() throws IOException {
        String compCls = "org/agmas/noellesroles/game/roles/innocence/jade_general/JadeGeneralPlayerComponent";
        String kickerCls = "org/agmas/noellesroles/game/roles/innocence/jade_general/JadeGeneralDoorKicker";
        List<String> compMethods = collectMethodNames(compCls);
        List<String> kickerMethods = collectMethodNames(kickerCls);
        assertFalse(compMethods.contains("canKickOpenDoor") || kickerMethods.contains("canKickOpenDoor"),
                "Jade General must not gate door kicking with canKickOpenDoor");
        assertFalse(compMethods.contains("hasMatchingDoorKey") || kickerMethods.contains("hasMatchingDoorKey"),
                "Jade General must not check door keys when kicking doors");

        List<Call> useSkillCalls = collectCalls(compCls, "useSkill");
        int useKickIdx = indexOfCall(useSkillCalls, "kickOpenNearbyDoors");
        int useDashIdx = indexOfCall(useSkillCalls, "applyDashVelocity");
        assertTrue(useKickIdx >= 0 && useDashIdx >= 0 && useKickIdx < useDashIdx,
                "useSkill must kick open nearby doors before applying initial dash velocity");

        List<Call> tickCalls = collectCalls(compCls, "serverTick");
        int tickKickIdx = indexOfCall(tickCalls, "kickOpenNearbyDoors");
        int tickDashIdx = indexOfCall(tickCalls, "applyDashVelocity");
        assertTrue(tickKickIdx >= 0 && tickDashIdx >= 0 && tickKickIdx < tickDashIdx,
                "serverTick must kick open nearby doors before applying dash velocity");

        List<Call> openBlockCalls = collectCalls(kickerCls, "openBlock");
        assertTrue(openBlockCalls.stream().anyMatch(c -> c.name().equals("breakOpenSmallDoor")),
                "openBlock must handle SmallDoorBlock family");
        assertTrue(openBlockCalls.stream().anyMatch(c -> c.name().equals("breakOpenVanillaDoor")),
                "openBlock must handle vanilla DoorBlock family (including iron/cockpit/ticket gates)");

        List<Call> smallDoorCalls = collectCalls(kickerCls, "breakOpenSmallDoor");
        assertTrue(smallDoorCalls.stream().anyMatch(c -> c.name().equals("triggerAlarmTrap")),
                "Option A: kicking alarmed door should trigger/clear alarm trap");
        assertTrue(smallDoorCalls.stream().anyMatch(c -> c.name().equals("consumeReinforcement")),
                "Option A: kicking reinforced door must clear reinforcement");
        assertTrue(smallDoorCalls.stream().anyMatch(c -> c.name().equals("clearDoorLocks")),
                "Option A: kicking locked door must remove LockEntity and locked: prefix");
        assertTrue(smallDoorCalls.stream().anyMatch(c -> c.name().equals("setJammed")),
                "Option A: kicking lockpick-jammed door must clear jammed timer");
        assertTrue(smallDoorCalls.stream().anyMatch(c -> c.name().equals("blast") && c.desc().equals("(Z)V")),
                "Kicked SmallDoorBlock must blast open like crowbar without auto-close");

        List<Call> vanillaDoorCalls = collectCalls(kickerCls, "breakOpenVanillaDoor");
        assertTrue(vanillaDoorCalls.stream().anyMatch(c -> c.name().equals("setOpen")),
                "Ordinary DoorBlock (including iron/cockpit doors) must be forced open via DoorBlock#setOpen");
        assertTrue(vanillaDoorCalls.stream().anyMatch(c -> c.owner().endsWith("TicketGateBlockEntity") && c.name().equals("blast")),
                "TicketGateBlock must be marked blasted so it does not auto-close");

        List<Call> resetCalls = collectCalls(
                "io/wifi/starrailexpress/game/ChunkSectionPaletteResetEngine",
                "resetStatefulPointInLoadedChunk");
        assertTrue(resetCalls.stream().anyMatch(c -> c.owner().endsWith("TicketGateBlockEntity") && c.name().equals("resetForNewRound")),
                "Map reset must reset blasted TicketGateBlockEntity between rounds");

        List<Call> ticketGateCalls = collectCalls(
                "io/wifi/starrailexpress/content/block/TicketGateBlock",
                "handleGateOpen");
        assertTrue(ticketGateCalls.stream().anyMatch(c -> c.owner().endsWith("TicketGateBlockEntity") && c.name().equals("isBlasted")),
                "TicketGateBlock must ignore ticket interactions once blasted open");
    }

    @Test
    void jadeGeneralDescriptionsMatchNewUnrestrictedKickBehavior() throws IOException {
        JsonObject zhCn = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/assets/role_modifier_intro/lang/zh_cn.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject zhTw = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/assets/role_modifier_intro/lang/zh_tw.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject enUs = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/assets/role_modifier_intro/lang/en_us.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        JsonObject story = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/assets/role_stories/lang/zh_cn.json"), StandardCharsets.UTF_8)).getAsJsonObject();

        String zhIntro = zhCn.get("role.noellesroles.jade_general.intro").getAsString();
        assertFalse(zhIntro.contains("无钥匙不能踢开"), "zh_cn intro should no longer claim guest doors require keys");
        assertTrue(zhIntro.contains("撬棍"), "zh_cn intro should mention crowbar-like permanent open");

        String twIntro = zhTw.get("role.noellesroles.jade_general.intro").getAsString();
        assertFalse(twIntro.contains("無鑰匙不能踢開"), "zh_tw intro should no longer claim guest doors require keys");

        String enIntro = enUs.get("role.noellesroles.jade_general.intro").getAsString();
        assertFalse(enIntro.contains("respects locked doors"), "en_us intro should no longer claim locked doors block kick");
        assertTrue(enIntro.contains("crowbar"), "en_us intro should mention crowbar-like permanent open");

        String storyText = story.get("star.story.role.jade_general").getAsString();
        assertFalse(storyText.contains("没上铁锁的普通木门"), "story should match unrestricted door kick");
    }

    private static int indexOfCall(List<Call> calls, String methodName) {
        for (int i = 0; i < calls.size(); i++) {
            if (methodName.equals(calls.get(i).name())) {
                return i;
            }
        }
        return -1;
    }
}
