// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import io.wifi.starrailexpress.contract.client.AbilityKeyEvents;
import io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi;
import org.agmas.noellesroles.Noellesroles;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import org.agmas.noellesroles.game.roles.neutral.puppeteer.PuppeteerPlayerComponent;
import org.agmas.noellesroles.packet.*;
import org.agmas.noellesroles.role.ModRoles;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
@Environment(EnvType.CLIENT)
public class ClientAbilityHandler {
    private static boolean unifiedSkillHeld;
    private static int heldSlot = -1;
    private static boolean heldForceShifted;
    public static void reset() {
        unifiedSkillHeld = false;
        heldSlot = -1;
        heldForceShifted = false;
    }
    public static void handler(Minecraft client) {
        if (client != null && client.player != null && AbilityKeyEvents.DEFER.invoker().defer(() -> handler(client))) return;
        if (client == null || client.player == null || client.level == null)
            return;
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.getNullable(client.player.level());
        if (gameWorldComponent == null)
            return;
        PuppeteerPlayerComponent puppeteerComp = PuppeteerPlayerComponent.KEY.getNullable(client.player);
        if (puppeteerComp != null && puppeteerComp.isControllingPuppet && client.player.isShiftKeyDown()) {
            if (!GameUtils.isPlayerAliveAndSurvival(client.player))
                return;
            ClientPlayNetworking.send(new PuppeteerC2SPacket(PuppeteerC2SPacket.Action.RETURN_TO_BODY));
            return;
        }
        RicesRoleRhapsodyClient.handleAdmirerContinuousInput(client);
        var currentRole = gameWorldComponent.getRole(client.player);
        if (currentRole != null && gameWorldComponent.isRole(client.player, org.agmas.noellesroles.role.ModRoles.IMITATOR)) {
            var comp = org.agmas.noellesroles.game.roles.killer.imitator.ImitatorPlayerComponent.KEY
                    .getNullable(client.player);
            if (comp == null)
                return;
            if (comp.isCopyMode) {
                var hitResult = client.hitResult;
                if (hitResult != null && hitResult.getType() == net.minecraft.world.phys.HitResult.Type.ENTITY) {
                    net.minecraft.world.phys.EntityHitResult entityHit = (net.minecraft.world.phys.EntityHitResult) hitResult;
                    if (entityHit.getEntity() instanceof net.minecraft.world.entity.player.Player) {
                        var ability = io.wifi.starrailexpress.cca.SREAbilityPlayerComponent.KEY
                                .getNullable(client.player);
                        int copySlot = ability != null ? ability.getSelectedSkill() : 0;
                        reset();
                        ClientPlayNetworking.send(new UnifiedSkillInputC2SPacket(
                                copySlot, RoleSkill.Phase.PRESS, entityHit.getEntity().getUUID(), false));
                        return;
                    }
                }
                client.player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                        "message.noellesroles.imitator.copy_mode_hint").withStyle(net.minecraft.ChatFormatting.YELLOW), true);
                return;
            }
            var currentAbility = comp.getCurrentAbilityRoleId();
            if (currentAbility != null && org.agmas.noellesroles.game.roles.killer.imitator.ImitatorSkillRegistry
                    .isMessageSkill(currentAbility)) {
                int cd = comp.getCurrentSkillCooldown();
                if (cd > 0) {
                    client.player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                            "message.noellesroles.imitator.cooldown", (cd + 19) / 20)
                            .withStyle(net.minecraft.ChatFormatting.RED), true);
                    return;
                }
                if (currentAbility.equals(org.agmas.noellesroles.role.BounsRoles.TELEGRAPHER_ID)) {
                    client.execute(() -> client.setScreen(new org.agmas.noellesroles.client.screen.TelegrapherScreen()));
                } else if (currentAbility.equals(org.agmas.noellesroles.role.ModRoles.BROADCASTER_ID)) {
                    client.execute(() -> client.setScreen(new org.agmas.noellesroles.client.screen.BroadcasterScreen()));
                }
                return;
            }
        }
        if (RoleSkill.hasUnifiedSkills(currentRole)) {
            var ability = io.wifi.starrailexpress.cca.SREAbilityPlayerComponent.KEY.getNullable(client.player);
            int slot = ability != null ? ability.getSelectedSkill() : 0;
            boolean sneaking = client.player.isShiftKeyDown()
                    && !gameWorldComponent.isRole(client.player, ModRoles.THIEF);
            RoleSkill.Definition activeDef = resolveDefinition(currentRole, slot, sneaking);
            if (activeDef != null && activeDef.continuous()) {
                heldSlot = slot;
                heldForceShifted = sneaking;
                unifiedSkillHeld = true;
            } else {
                reset();
            }
            ClientPlayNetworking.send(new UnifiedSkillInputC2SPacket(
                    slot, RoleSkill.Phase.PRESS, findTarget(client), sneaking));
            return;
        }
        if (GKeyRoleSkill.trigger(client, gameWorldComponent, true)) { return; }
        if (RicesRoleRhapsodyClient.onAbilityKeyPressed(client)) { return; }
        if (GKeyRoleSkill.trigger(client, gameWorldComponent, false)) { return; }
        ClientPlayNetworking.send(new AbilityC2SPacket());
    }
    public static void tickContinuousInput(Minecraft client) {
        if (!unifiedSkillHeld) {
            return;
        }
        if (client == null || client.player == null || client.level == null) {
            reset();
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(client.level);
        if (gameWorld == null) {
            reset();
            return;
        }
        var role = gameWorld.getRole(client.player);
        if (!RoleSkill.hasUnifiedSkills(role)) {
            reset();
            return;
        }
        RoleSkill.Definition activeDef = resolveDefinition(role, heldSlot, heldForceShifted);
        if (activeDef == null || !activeDef.continuous()) {
            reset();
            return;
        }
        if (NoellesrolesClient.abilityBind.isDown()) {
            ClientPlayNetworking.send(new UnifiedSkillInputC2SPacket(
                    heldSlot, RoleSkill.Phase.HOLD, findTarget(client), heldForceShifted));
        } else {
            ClientPlayNetworking.send(new UnifiedSkillInputC2SPacket(
                    heldSlot, RoleSkill.Phase.RELEASE, findTarget(client), heldForceShifted));
            reset();
        }
    }
    private static RoleSkill.Definition resolveDefinition(SRERole role, int requestedSlot, boolean shifted) {
        List<RoleSkill.Definition> definitions = RoleSkill.getDefinitions(role);
        if (definitions.isEmpty()) { return null; }
        List<RoleSkill.Definition> applicable = new ArrayList<>();
        for (int i = 0, n = definitions.size(); i < n; i++) {
            RoleSkill.Definition d = definitions.get(i);
            if (d.shifted() == shifted) { applicable.add(d); }
        }
        if (applicable.isEmpty() && shifted) {
            for (int i = 0, n = definitions.size(); i < n; i++) {
                RoleSkill.Definition d = definitions.get(i);
                if (!d.shifted() && !d.modeSwitch()) { applicable.add(d); }
            }
        }
        if (applicable.isEmpty()) { return null; }
        int slot = Math.floorMod(Math.max(0, requestedSlot), applicable.size());
        return applicable.get(slot);
    }
    public static void selectNextSkill(Minecraft client) {
        if (client.player == null || client.level == null) { return; }
        var gameWorld = SREGameWorldComponent.KEY.getNullable(client.level);
        if (gameWorld == null) { return; }
        var role = gameWorld.getRole(client.player);
        if (gameWorld.isRole(client.player, ModRoles.WIZARD)) {
            ClientPlayNetworking.send(new WizardSwitchSpellC2SPacket());
            return;
        }
        var modeSwitch = RoleSkill.getModeSwitchDefinition(role);
        if (modeSwitch.isPresent()) {
            var definitions = RoleSkill.getDefinitions(role);
            var shiftedDefs = definitions.stream().filter(RoleSkill.Definition::shifted).toList();
            ClientPlayNetworking.send(new UnifiedSkillInputC2SPacket(Math.max(0, shiftedDefs.indexOf(modeSwitch.get())),
                    RoleSkill.Phase.PRESS, findTarget(client), true));
            return;
        }
        var ability = io.wifi.starrailexpress.cca.SREAbilityPlayerComponent.KEY.getNullable(client.player);
        int next = (ability != null ? ability.getSelectedSkill() : 0) + 1;
        ClientPlayNetworking.send(new org.agmas.noellesroles.packet.UnifiedSkillSelectC2SPacket(next));
    }
    private static UUID findTarget(Minecraft client) {
        if (client.hitResult instanceof net.minecraft.world.phys.EntityHitResult entityHit
                && entityHit.getEntity() instanceof net.minecraft.world.entity.player.Player target) {
            if (RoleCatalogBridgeSpi.checkTargetAllowed(client.player, target, Noellesroles.id("ability"), true)
                    instanceof RoleCatalogBridgeSpi.TargetVerdict.Blocked) return null;
            return target.getUUID();
        }
        return null;
    }
}
