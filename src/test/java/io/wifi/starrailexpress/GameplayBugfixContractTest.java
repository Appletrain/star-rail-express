// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Contract guards for SP_KNIFE left-click block, Attendant room display,
 * and Gambler Mode starter one-shot revolver (Option A).
 */
final class GameplayBugfixContractTest {
    private static String readSource(String relativePath) throws IOException {
        return Files.readString(Path.of(relativePath), StandardCharsets.UTF_8);
    }

    private static JsonObject readLang(String langFile) throws IOException {
        String raw = Files.readString(
                Path.of("src/main/resources/assets/noellesroles/lang/" + langFile),
                StandardCharsets.UTF_8);
        assertFalse(raw.startsWith("\uFEFF"), langFile + " must not have UTF-8 BOM");
        return JsonParser.parseString(raw).getAsJsonObject();
    }

    @Test
    void spKnifeBlocksLeftClickRegardlessOfRoleOnBothSides() throws IOException {
        String playerMixin = readSource("src/main/java/io/wifi/starrailexpress/mixin/entity/player/PlayerEntityMixin.java");
        String serverMixin = readSource("src/main/java/io/wifi/starrailexpress/mixin/entity/player/ServerPlayerEntityMixin.java");
        String worldRules = readSource("src/main/java/org/agmas/noellesroles/rules/BuiltinWorldRules.java");

        assertTrue(playerMixin.contains("instanceof org.agmas.noellesroles.content.item.SPKnifeItem"),
                "PlayerEntityMixin#attack must block SPKnifeItem left-click on both sides");
        assertTrue(serverMixin.contains("instanceof org.agmas.noellesroles.content.item.SPKnifeItem"),
                "ServerPlayerEntityMixin#attack must cancel SPKnifeItem left-click");
        assertTrue(worldRules.contains("attacker.getMainHandItem().is(org.agmas.noellesroles.init.ModItems.SP_KNIFE)"),
                "BuiltinWorldRules#blockAttack must guard SP_KNIFE directly");
        assertTrue(worldRules.contains("WheelchairEntity"),
                "BuiltinWorldRules#blockAttack must unwrap wheelchair riders before player check");
    }

    @Test
    void attendantRoomSyncAndDisplayContracts() throws IOException {
        String sreClient = readSource("src/main/java/io/wifi/starrailexpress/client/SREClient.java");
        String roleNameRenderer = readSource("src/main/java/io/wifi/starrailexpress/client/gui/RoleNameRenderer.java");

        assertTrue(sreClient.contains("CLIENT_ROOM_TO_PLAYER"),
                "SREClient must isolate client room cache from integrated server static map");
        assertTrue(sreClient.contains("updateClientRoomMap(snapshot)"),
                "SyncRoomToPlayerPayload receiver must update client room cache on main thread");
        assertTrue(sreClient.contains("clearClientRoomMap()"),
                "SREClient must clear client room cache on disconnect/join/game finish");
        assertTrue(roleNameRenderer.contains("AttendantRoomDisplay.resolveRoomSuffix"),
                "RoleNameRenderer must append Attendant room suffix after nameplate resolution");
    }

    @Test
    void gamblerModeStarterRevolverContracts() throws IOException {
        String gamblerMode = readSource("src/main/java/io/wifi/starrailexpress/game/modes/SREGamblerGameMode.java");
        String gamblerRole = readSource("src/main/java/org/agmas/noellesroles/game/roles/neutral/gambler/GamblerRole.java");
        String gamblerHandler = readSource("src/main/java/org/agmas/noellesroles/game/roles/neutral/gambler/GamblerHandler.java");
        String gunShoot = readSource("src/main/java/io/wifi/starrailexpress/network/original/GunShootPayload.java");
        String serverMixin = readSource("src/main/java/io/wifi/starrailexpress/mixin/entity/player/ServerPlayerEntityMixin.java");
        String postman = readSource("src/main/java/org/agmas/noellesroles/client/screen/PostmanScreenHandler.java");
        String thief = readSource("src/main/java/org/agmas/noellesroles/game/roles/neutral/thief/ThiefPlayerComponent.java");

        assertTrue(gamblerMode.contains("STARTER_REVOLVER_TAG"), "SREGamblerGameMode must tag starter revolver");
        assertTrue(gamblerMode.contains("createStarterRevolver()"), "SREGamblerGameMode#gameStarted must grant starter revolver");
        assertTrue(gamblerRole.contains("SREGamblerGameMode.isStarterRevolver(mainHand)"),
                "GamblerRole#onUseGun must allow non-sneak shooting for mode starter revolver");
        assertTrue(gamblerRole.contains("SREGamblerGameMode.clearStarterRevolvers(sp)"),
                "GamblerRole#onUseGun must clear starter revolver before dropAndClearAllGuns");
        assertTrue(gamblerHandler.contains("SREGamblerGameMode.clearStarterRevolvers"),
                "GamblerHandler must destroy starter revolver on death and role removal");
        assertTrue(gunShoot.contains("isGamblerModeStarter"),
                "GunShootPayload must guard starter revolver ownership and suppress full-revolver drop");
        assertTrue(serverMixin.contains("SREGamblerGameMode.isStarterRevolver"),
                "ServerPlayerEntityMixin must block dropping Gambler Mode starter revolver");
        assertTrue(postman.contains("SREGamblerGameMode.isStarterRevolver"),
                "PostmanScreenHandler must block trading Gambler Mode starter revolver");
        assertTrue(thief.contains("SREGamblerGameMode.isStarterRevolver"),
                "ThiefPlayerComponent must block stealing Gambler Mode starter revolver");
    }

    @Test
    void newLocalizationKeysExistAcrossAllThreeLanguages() throws IOException {
        JsonObject zhCn = readLang("zh_cn.json");
        JsonObject zhTw = readLang("zh_tw.json");
        JsonObject enUs = readLang("en_us.json");

        String[] keys = {
                "hud.noellesroles.attendant.room_suffix",
                "item.noellesroles.gambler_mode_once_revolver",
                "item.lores.noellesroles.gambler_mode_once_revolver.line1",
                "item.lores.noellesroles.gambler_mode_once_revolver.line2"
        };
        for (String key : keys) {
            assertTrue(zhCn.has(key), "zh_cn missing " + key);
            assertTrue(zhTw.has(key), "zh_tw missing " + key);
            assertTrue(enUs.has(key), "en_us missing " + key);
        }
        assertEquals(" [%s号房]", zhCn.get("hud.noellesroles.attendant.room_suffix").getAsString());
        assertEquals(" [%s號房]", zhTw.get("hud.noellesroles.attendant.room_suffix").getAsString());
        assertEquals(" [Room %s]", enUs.get("hud.noellesroles.attendant.room_suffix").getAsString());
    }

    @Test
    void wheelchairDurabilitySyncAndDismountContracts() throws IOException {
        String entity = readSource("src/main/java/org/agmas/noellesroles/content/entity/WheelchairEntity.java");
        String item = readSource("src/main/java/org/agmas/noellesroles/content/item/WheelchairItem.java");
        String ability = readSource("src/main/java/org/agmas/noellesroles/AbilityHandler.java");

        assertTrue(entity.contains("DEFAULT_DURABILITY = 90"),
                "WheelchairEntity default durability must match WheelchairItem max damage (90)");
        assertTrue(entity.contains("DATA_DURABILITY"),
                "WheelchairEntity must sync durability via SynchedEntityData");
        assertTrue(entity.contains("breakAndDismountOnServer"),
                "WheelchairEntity must handle durability depletion and dismount authoritatively on server");
        int tickRiddenIdx = entity.indexOf("protected void tickRidden(");
        assertTrue(tickRiddenIdx > 0, "WheelchairEntity#tickRidden must exist");
        String tickRiddenBody = entity.substring(tickRiddenIdx, entity.indexOf("protected Vec3 getRiddenInput(", tickRiddenIdx));
        assertFalse(tickRiddenBody.contains("this.discard()"),
                "WheelchairEntity#tickRidden must never discard entity on client side");
        assertFalse(tickRiddenBody.contains("stopRiding()"),
                "WheelchairEntity#tickRidden must never dismount rider on client side");
        assertTrue(item.contains("setDurability("),
                "WheelchairItem must apply initial durability via setDurability");
        int oldmanIdx = ability.indexOf("ModRoles.OLDMAN");
        assertTrue(oldmanIdx > 0, "AbilityHandler must handle OLDMAN wheelchair pickup");
        String oldmanBody = ability.substring(oldmanIdx, ability.indexOf("ModRoles.NOSTALGIST", oldmanIdx));
        assertTrue(oldmanBody.indexOf("player.stopRiding()") < oldmanBody.indexOf("we.discard()"),
                "AbilityHandler must dismount OLDMAN before discarding WheelchairEntity");
    }

    @Test
    void thiefModeSwitchUsesDefaultPKeyAndBlocksShiftG() throws IOException {
        String client = readSource("src/main/java/org/agmas/noellesroles/client/NoellesrolesClient.java");
        String abilityHandler = readSource("src/main/java/org/agmas/noellesroles/client/ClientAbilityHandler.java");
        String keyMixin = readSource("src/main/java/io/wifi/starrailexpress/mixin/client/SreKeybindAdapterMixin.java");
        String keyRestrictions = readSource("src/main/java/io/wifi/starrailexpress/client/BuiltinKeyRestrictions.java");
        String packetReceiver = readSource("src/main/java/org/agmas/noellesroles/init/ModPacketsReciever.java");

        assertTrue(client.contains("GLFW.GLFW_KEY_P"),
                "NoellesrolesClient#nextAbilityBind must default to GLFW_KEY_P");
        assertFalse(client.contains("GLFW.GLFW_KEY_Y"),
                "NoellesrolesClient#nextAbilityBind must no longer default to GLFW_KEY_Y");
        assertTrue(keyMixin.contains("key.noellesroles.next_ability") && keyMixin.contains("key.socialInteractions"),
                "SreKeybindAdapterMixin must keep next_ability prioritized over vanilla socialInteractions on P");
        assertTrue(keyRestrictions.contains("key == options.keySocialInteractions"),
                "BuiltinKeyRestrictions must suppress vanilla socialInteractions by identity during gameplay");
        assertTrue(abilityHandler.contains("!gameWorldComponent.isRole(client.player, ModRoles.THIEF)"),
                "ClientAbilityHandler must prevent Shift+G from toggling Thief mode");
        assertTrue(packetReceiver.contains("if (gwc.isRole(player, ModRoles.THIEF))"),
                "ModPacketsReciever must keep legacy ability packets from toggling Thief mode via sneak");

        JsonObject zhCnIntro = JsonParser.parseString(readSource(
                "src/main/resources/assets/role_modifier_intro/lang/zh_cn.json")).getAsJsonObject();
        JsonObject zhTwIntro = JsonParser.parseString(readSource(
                "src/main/resources/assets/role_modifier_intro/lang/zh_tw.json")).getAsJsonObject();
        JsonObject enUsIntro = JsonParser.parseString(readSource(
                "src/main/resources/assets/role_modifier_intro/lang/en_us.json")).getAsJsonObject();

        assertFalse(zhCnIntro.get("info.screen.roleid.thief").getAsString().contains("Shift+技能"),
                "zh_cn thief intro must not instruct Shift+skill mode switching");
        assertTrue(zhCnIntro.get("info.screen.roleid.thief").getAsString().contains("默认 P"),
                "zh_cn thief intro must document default P switch key");
        assertFalse(zhTwIntro.get("info.screen.roleid.thief").getAsString().contains("Shift+技能"),
                "zh_tw thief intro must not instruct Shift+skill mode switching");
        assertTrue(zhTwIntro.get("info.screen.roleid.thief").getAsString().contains("默認 P"),
                "zh_tw thief intro must document default P switch key");
        assertTrue(enUsIntro.get("info.screen.roleid.thief").getAsString().contains("(default: P)"),
                "en_us thief intro must document default P switch key");
        assertFalse(enUsIntro.toString().contains("(default: Y)"),
                "en_us intros must not retain stale (default: Y) switch key references");
    }
}
