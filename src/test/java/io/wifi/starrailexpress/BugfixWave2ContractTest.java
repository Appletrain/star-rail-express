// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.agmas.noellesroles.client.hud.roles.NecromancerHud;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Contract guards for wave-2 gameplay fixes:
 * - Necromancer / Cat Necromancer revive refund (revived killers refund; Cat Killer only on player kill)
 * - Godfather & Refugee role state preservation without re-granting initial items
 * - Bomber 100-coin explosion guarantee & standard killer kill reward
 * - Doctor Defibrillator sparse slot allocation, mark sync order, and charging arm pose
 * - Clockmaker time reduction without global cooldown acceleration
 * - Bandit Throwing Axe close-range spawn height, hitbox, accuracy, and tracking
 * - Furandoru persistent green Pachuri instinct & Pachuri 5-block Furandoru instinct under Role View v2
 */
final class BugfixWave2ContractTest {
    private static String readSource(String relativePath) throws IOException {
        return Files.readString(Path.of(relativePath), StandardCharsets.UTF_8);
    }

    private static JsonObject readIntroLang(String langFile) throws IOException {
        String raw = Files.readString(
                Path.of("src/main/resources/assets/role_modifier_intro/lang/" + langFile),
                StandardCharsets.UTF_8);
        assertFalse(raw.startsWith("\uFEFF"), langFile + " must not have UTF-8 BOM");
        return JsonParser.parseString(raw).getAsJsonObject();
    }

    @Test
    void necromancerAndCatKillerRefundContracts() throws IOException {
        String register = readSource("src/main/java/pro/fazeclan/river/stupid_express/StupidEventRegister.java");
        assertFalse(register.contains("!nc.hasRevived(victim.getUUID())"),
                "Revived killer teammates must refund necromancer revives on death");
        assertTrue(register.contains("SRE.wifiId(\"cat_killer\").equals(deathReason)"),
                "Cat Killer natural psycho-timeout death must not refund revives");
        assertTrue(register.contains("killer == null"),
                "Cat Killer must only refund revives when killed by another player");
    }

    @Test
    void mafiaAndRefugeeRoleRecoveryContracts() throws IOException {
        String mafia = readSource("src/main/java/org/agmas/noellesroles/game/roles/neutral/mafia/MafiaManager.java");
        assertTrue(mafia.contains("savedStateByMember"),
                "MafiaManager must snapshot previous role state on recruitment");
        assertTrue(mafia.contains("if (RefugeeComponent.KEY.get(godfather.level()).isAnyRevivals) { return; }"),
                "MafiaManager#onGodfatherDeath must return before clearing family state during loose-end moment");
        assertTrue(mafia.contains("if (RefugeeComponent.KEY.get(sp.level()).isAnyRevivals) { return; }"),
                "MafiaManager ModdedRoleRemoved must preserve mafia member mappings during loose-end moment");
        assertTrue(mafia.contains("RoleUtils.changeRole(member, prevRole, true, false, false, true)"),
                "MafiaManager must restore previous role with noEventCall=true to avoid re-granting initial items");
        assertTrue(mafia.contains("EconomyEvents.BEFORE_SHOP_PURCHASE.register"),
                "MafiaManager must tag purchased mafia shop items via BEFORE_SHOP_PURCHASE instead of blind inventory scan");
        assertFalse(mafia.contains("OnShopPurchase.EVENT.register"),
                "MafiaManager must not blindly scan inventory in OnShopPurchase and mis-tag original items");
        assertTrue(mafia.contains("MatchCheckpointEvents.CAPTURED.register")
                && mafia.contains("MatchCheckpointEvents.RESTORED.register"),
                "MafiaManager must snapshot and restore family mappings across match rollback checkpoints");
        assertTrue(mafia.contains("pendingOfflineRestores"),
                "MafiaManager must retain saved role state for offline members when godfather dies");

        String refugeeStats = readSource(
                "src/main/java/pro/fazeclan/river/stupid_express/modifier/refugee/cca/PlayerStatsBeforeRefugee.java");
        assertTrue(refugeeStats.contains("captureServerSnapshot"),
                "PlayerStatsBeforeRefugee must capture SRERoleDataPlayerComponent snapshot");
        assertTrue(refugeeStats.contains("restoreServerSnapshot"),
                "PlayerStatsBeforeRefugee must restore SRERoleDataPlayerComponent snapshot");
        assertTrue(refugeeStats.contains("ItemCooldownModifierApi.snapshot")
                && refugeeStats.contains("ItemCooldownModifierApi.restore"),
                "PlayerStatsBeforeRefugee must snapshot and restore item cooldowns");
        assertTrue(refugeeStats.contains("RoleUtils.changeRole(player, resolved, false, false, false, true)"),
                "PlayerStatsBeforeRefugee must silently restore pre-window role without re-granting initial items");
        assertTrue(refugeeStats.contains("inventoryGrants") && refugeeStats.contains("restoreInventoryGrants"),
                "PlayerStatsBeforeRefugee must preserve GrantedStack ownership across inventory save/load");
        assertTrue(refugeeStats.contains("carriedItem") && refugeeStats.contains("restoreTransientItems"),
                "PlayerStatsBeforeRefugee must preserve pre-moment cursor and crafting slot items across rollback");
    }

    @Test
    void bomberExplosionGuaranteeAndClockmakerNoCooldownContracts() throws IOException {
        String bomber = readSource("src/main/java/org/agmas/noellesroles/game/roles/killer/bomber/BomberPlayerComponent.java");
        String bombItem = readSource("src/main/java/org/agmas/noellesroles/content/item/BombItem.java");
        assertFalse(bomber.contains("OnGiveKillerBalance"),
                "BomberPlayerComponent must not override standard killer kill balance");
        assertTrue(bombItem.contains("EXPLOSION_GUARANTEE_REWARD = 100"),
                "BombItem must grant 100-coin guarantee reward on detonation");

        String clockmaker = readSource(
                "src/main/java/org/agmas/noellesroles/game/roles/innocence/clock_maker/ClockmakerPlayerComponent.java");
        assertFalse(clockmaker.contains("accelerateAllCooldowns"),
                "Clockmaker must not accelerate other players' skill or item cooldowns");
    }

    @Test
    void defibrillatorAndThrowingAxeAndInstinctContracts() throws IOException {
        String defib = readSource("src/main/java/org/agmas/noellesroles/content/item/DefibrillatorItem.java");
        assertTrue(defib.contains("ModComponents.DEFIBRILLATOR.get(target)"),
                "DefibrillatorItem must allocate sparse slot via get(target)");
        assertTrue(defib.indexOf("component.defibrillatorMark = true;") < defib.indexOf("component.setProtection(120 * 20);"),
                "defibrillatorMark must be set before setProtection triggers sync");

        String renderMixin = readSource(
                "src/main/java/io/wifi/starrailexpress/mixin/client/SrePlayerRenderAdapterMixin.java");
        assertTrue(renderMixin.contains("showDefibrillatorChargingPose"),
                "SrePlayerRenderAdapterMixin must expose third-person charging arm pose for DefibrillatorItem");

        String axeItem = readSource("src/main/java/org/agmas/noellesroles/content/item/ThrowingAxeItem.java");
        String axeEntity = readSource("src/main/java/org/agmas/noellesroles/content/entity/FlyingAxeEntity.java");
        String entities = readSource("src/main/java/org/agmas/noellesroles/init/ModEntities.java");
        assertTrue(axeItem.contains("user.getEyePosition().subtract(0.0, 0.15, 0.0)"),
                "ThrowingAxeItem must spawn slightly below eye position to avoid 2-block ceiling collisions");
        assertTrue(axeItem.contains("Vec3.directionFromRotation") && axeItem.contains("2.5f, 0.0f"),
                "ThrowingAxeItem must shoot purely along aim vector with zero inaccuracy");
        assertTrue(axeEntity.contains("findHitEntity"),
                "FlyingAxeEntity must override findHitEntity with hit margin");
        assertTrue(entities.contains("EntityDimensions.fixed(0.2F, 0.2F)).trackRangeBlocks(64).trackedUpdateRate(1)"),
                "FLYING_AXE must use compact 0.2x0.2 hitbox and 64-block/1-tick tracking");

        String serverInstinct = readSource("src/main/java/org/agmas/noellesroles/init/NRInstinctVisibility.java");
        String clientInstinct = readSource("src/main/java/org/agmas/noellesroles/client/RoleInstinctRegister.java");
        assertTrue(serverInstinct.contains("FURANDORU_PACHURI_GREEN")
                && serverInstinct.contains("FURANDORU_SAME_ROLE_PINK")
                && serverInstinct.contains("RoleUtils.compareRole(viewerRole, RedHouseRoles.PACHURI)"),
                "NRInstinctVisibility must provide server colors for Furandoru->Pachuri, Furandoru->Furandoru, and Pachuri->Furandoru");
        assertTrue(serverInstinct.indexOf("FURANDORU_SAME_ROLE_PINK") < serverInstinct.indexOf("getFurandoruSafeLine()"),
                "Furandoru->Furandoru pink highlight must run before furandoruSafeTime hide check");
        assertTrue(clientInstinct.contains("getInstinctColorOverride(targetPlayer.getUUID())")
                && clientInstinct.contains("RoleUtils.compareRole(targetRole, RedHouseRoles.FURANDORU)"),
                "RoleInstinctRegister must consume server instinct color overrides and keep Furandoru->Furandoru pink fallback");
    }

    @Test
    void reviveCooldownShowsSecondsAndChargesInEachLanguage() throws IOException {
        var text = (TranslatableContents) NecromancerHud.cooldownText(221, 3).getContents();
        for (String lang : new String[]{"zh_cn.json", "zh_tw.json", "en_us.json"}) {
            var hud = JsonParser.parseString(readSource("src/main/resources/assets/noellesroles/lang/" + lang)).getAsJsonObject();
            String message = hud.get(text.getKey()).getAsString().formatted(text.getArgs());
            assertTrue(message.contains("12") && message.contains("3"), message);

            var intro = readIntroLang(lang);
            assertEquals(intro.get("info.screen.roleid.cat_killer"), intro.get("role.bouns.cat_killer.intro"));
            assertEquals(intro.get("info.screen.roleid.cat_necromancer"), intro.get("role.wifi.cat_necromancer.intro"));
            assertEquals(intro.get("info.screen.roleid.necromancer"), intro.get("role.stupid_express.necromancer.intro"));
        }
    }

    @Test
    void updatedRoleIntroTranslationsAreValidJson() throws IOException {
        JsonObject zhCn = readIntroLang("zh_cn.json");
        JsonObject zhTw = readIntroLang("zh_tw.json");
        JsonObject enUs = readIntroLang("en_us.json");

        assertTrue(zhCn.get("info.screen.roleid.bomber").getAsString().contains("100 金币保底"));
        assertTrue(zhTw.get("info.screen.roleid.bomber").getAsString().contains("100 金幣保底"));
        assertTrue(enUs.get("info.screen.roleid.bomber").getAsString().contains("guaranteed 100 coins"));

        assertTrue(zhCn.get("info.screen.roleid.clockmaker").getAsString().contains("不影响任何人的技能或物品冷却"));
        assertTrue(zhTw.get("info.screen.roleid.clockmaker").getAsString().contains("不影響任何人的技能或物品冷卻"));
        assertTrue(zhCn.get("info.screen.roleid.cat_killer").getAsString().contains("狂暴时间结束自然死亡不返还"));
        assertTrue(zhTw.get("info.screen.roleid.cat_killer").getAsString().contains("狂暴時間結束自然死亡不返還"));
    }
}
