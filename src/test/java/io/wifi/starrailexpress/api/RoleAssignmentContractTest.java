package io.wifi.starrailexpress.api;

import io.wifi.starrailexpress.PlayerJoinUtils;
import io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent;
import io.wifi.starrailexpress.cca.SRERoleWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.register.SREEventRegister;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.noellesroles.RicesRoleRhapsody;
import org.agmas.noellesroles.game.roles.innocence.noise_maker.NoiseMakerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.undead_lord.UndeadLordHandler;
import org.agmas.noellesroles.init.ModRolesInitialEventRegister;
import org.agmas.noellesroles.init.RoleAssignmentService;
import org.agmas.noellesroles.utils.RoleUtils;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RoleAssignmentContractTest {
    private static List<String> calls(Class<?> type, String method) throws IOException {
        var owner = new ClassNode();
        try (var stream = type.getResourceAsStream(type.getSimpleName() + ".class")) {
            assertNotNull(stream);
            new ClassReader(stream).accept(owner, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        List<String> calls = new ArrayList<>();
        for (var candidate : owner.methods) {
            if (!candidate.name.equals(method) && !candidate.name.startsWith("lambda$" + method + "$")) continue;
            for (var instruction : candidate.instructions) {
                if (instruction instanceof MethodInsnNode call) {
                    calls.add(call.owner.substring(call.owner.lastIndexOf('/') + 1) + "." + call.name);
                }
            }
        }
        assertFalse(calls.isEmpty(), method);
        return calls;
    }

    @Test
    void noiseMakerKeepsCoreRedirectsInTheOriginalAbility() throws IOException {
        var original = calls(NoiseMakerPlayerComponent.class, "useAbility");
        assertEquals(1, Collections.frequency(original, "Player.push"));
        assertEquals(1, Collections.frequency(original, "NoiseMakerPlayerComponent.markShockwavePushed"));
        assertEquals(1, Collections.frequency(calls(NoiseMakerPlayerComponent.class, "tryUseAbility"),
                "NoiseMakerPlayerComponent.useAbility"));
    }

    @Test
    void changeRoleRemovesThenMapsThenAssigns() throws IOException {
        assertTrue(calls(RoleUtils.class, "changeRole").contains("RoleChanges.changeRole"));
        var change = calls(io.wifi.starrailexpress.api.registry.RoleChanges.class, "changeRole");
        String remove = "ModdedRoleRemoved.removeModdedRole";
        String map = "SREGameWorldComponent.addRole";
        String assign = "ModdedRoleAssigned.assignModdedRole";
        String guard = "RoleChanges.denial";
        assertEquals(1, Collections.frequency(change, guard));
        for (int i = 0; i < change.size(); i++) {
            String call = change.get(i);
            if (call.equals(remove) || call.equals(map) || call.equals("RoleChanges.addStats")
                    || call.endsWith(".recordPlayerRoleChange") || call.endsWith(".removeItem")) {
                assertTrue(change.indexOf(guard) < i, call);
            }
        }
        for (String call : List.of(remove, map, assign)) assertEquals(1, Collections.frequency(change, call), call);
        assertTrue(change.indexOf(remove) < change.indexOf(map) && change.indexOf(map) < change.indexOf(assign));
        assertEquals(1, Collections.frequency(change, "RoleChanges.addStats"));
        var managed = calls(io.wifi.starrailexpress.api.registry.RoleChanges.class, "publish");
        for (var call : List.of(remove, assign, "RoleChanges.addStats", "SREGameWorldComponent.syncRoles")) {
            assertEquals(1, Collections.frequency(managed, call), call);
        }
        assertEquals(1, Collections.frequency(calls(io.wifi.starrailexpress.api.registry.RoleChanges.class, "addStats"),
                "PlayerStatsManager.get"));
        assertTrue(change.stream().anyMatch(call -> call.endsWith(".recordPlayerRoleChange")));
    }

    @Test
    void recoveryDoesNotReplayInitialAssignment() throws IOException {
        for (var path : List.of(calls(GameUtils.class, "revivePlayer"), calls(GameUtils.class, "revivePlayerToItsRoom"),
                calls(PlayerJoinUtils.class, "onPlayerJoin"), calls(PlayerJoinUtils.class, "adjustPlayerPosition"),
                calls(SREEventRegister.class, "registerServerPlayConnectionEvents"),
                calls(SRERoleWorldComponent.class, "readFromNbt"), calls(SRERoleDataPlayerComponent.class, "restoreServerSnapshot"))) {
            for (String call : List.of("ModdedRoleAssigned.assignModdedRole", "RoleAssignmentService.assign",
                    "RoleMethodDispatcher.onInit", "RoleInitialItems.addInitialItemsForRole", "RoleUtils.changeRole")) {
                assertFalse(path.contains(call), () -> call + " in " + path);
            }
        }
    }

    @Test
    void mercenarySlotIsInitializedByDispatcherOnly() throws IOException {
        var dispatch = calls(RoleMethodDispatcher.class, "onInit");
        assertEquals(1, Collections.frequency(dispatch, "SRERole.onInit"));
        assertEquals(1, Collections.frequency(dispatch, "SRERoleDataPlayerComponent.init"));
        assertEquals(1, Collections.frequency(dispatch, "SparseRoleSlotKey.get"));
        assertTrue(dispatch.indexOf("SRERole.onInit") < dispatch.indexOf("SRERoleDataPlayerComponent.init"));
        assertTrue(dispatch.indexOf("SRERoleDataPlayerComponent.init") < dispatch.indexOf("SparseRoleSlotKey.get"));
        assertTrue(dispatch.indexOf("RoleComponent.init") > dispatch.indexOf("SparseRoleSlotKey.get"));
        var specifics = calls(ModRolesInitialEventRegister.class, "assignRoleSpecifics");
        assertFalse(specifics.contains("MercenaryPlayerComponent.init"));
        assertFalse(specifics.contains("MercenaryPlayerComponent.sync"));
    }

    @Test
    void assignmentListenersOnlyInitializeManuallyManagedComponents() throws IOException {
        var listeners = calls(ModRolesInitialEventRegister.class, "register");
        listeners.addAll(calls(ModRolesInitialEventRegister.class, "assignRoleSpecifics"));
        listeners.addAll(calls(RicesRoleRhapsody.class, "onRoleAssigned"));
        listeners.addAll(calls(UndeadLordHandler.class, "init"));
        var componentInits = listeners.stream().filter(call -> call.endsWith("Component.init")).sorted().toList();
        assertEquals(List.of("GhostPlayerComponent.init", "PuppeteerPlayerComponent.init",
                "SREPlayerPsychoComponent.init", "SlipperyGhostPlayerComponent.init"), componentInits);
    }

    @Test
    void abilityDefaultsPrecedeRoleAndExternalCallbacksAndAreNeverReapplied() throws IOException {
        var event = calls(ModdedRoleAssigned.class, "static");
        assertEquals(1, Collections.frequency(event, "RoleAssignmentService.assign"));
        assertTrue(event.indexOf("RoleAssignmentService.assign") < event.indexOf("ModdedRoleAssigned.assignModdedRole"));
        var assigned = calls(RoleAssignmentService.class, "assign");
        assertEquals(1, Collections.frequency(assigned, "RoleInitialItems.addInitialItemsForRole"));
        assertEquals(1, Collections.frequency(assigned, "RoleMethodDispatcher.onInit"));
        assertTrue(assigned.indexOf("RoleInitialItems.addInitialItemsForRole") < assigned.indexOf("SREAbilityPlayerComponent.init"));
        assertEquals(1, Collections.frequency(assigned, "SREPlayerShopComponent.initializeBalance"));
        assertEquals(1, Collections.frequency(assigned, "SREAbilityPlayerComponent.init"));
        assertTrue(assigned.indexOf("SREAbilityPlayerComponent.init") < assigned.indexOf("RoleMethodDispatcher.onInit"));
        assertTrue(assigned.indexOf("SREPlayerShopComponent.initializeBalance") < assigned.indexOf("RoleMethodDispatcher.onInit"));
    }
}
