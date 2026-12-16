// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud.roles;

import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import net.exmo.sre.camera.client.AdvancedCameraDirector;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import org.agmas.noellesroles.client.hud.CommonClientHudRenderer;
import org.agmas.noellesroles.client.hud.MapStatusBarHudRenderer;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.game.roles.killer.wizard.WizardPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;

/**
 * Wizard center mana micro-track &amp; bottom-right grimoire status plaque.
 *
 * <p>Coordinates vertically with {@link MapStatusBarHudRenderer#isRenderedThisFrame()} so the center
 * mana gauge lifts cleanly when an environmental map status bar is also active.</p>
 */
public class WizardHud {
    private static final ResourceLocation MANA_ICON = Noellesroles.id("stamina/mana_potion_icon");
    private static final int OUTER_WIDTH = 124;
    private static final int OUTER_HEIGHT = 5;
    private static final int ICON_SIZE = 9;
    private static final int ICON_GAP = 5;
    private static final int MANA_FILL_MAIN = 0xFF9C72F0;
    private static final int MANA_FILL_SHEEN = 0xFFCBAEFF;

    private record SpellState(Component text, int color) {
    }

    public static void register() {
        RoleHudRenderCallback.EVENT.register(ModRoles.WIZARD_ID, (context, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || client.screen != null || client.options.hideGui
                    || SREClient.isPlayerSpectator() || AdvancedCameraDirector.shouldOverride()) {
                return;
            }
            if (!SREClient.shouldUseTrainHud()) {
                return;
            }
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(client.player.level());
            if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(client.player, ModRoles.WIZARD)) {
                return;
            }
            WizardPlayerComponent comp = WizardPlayerComponent.KEY.getNullable(client.player);
            if (comp == null) {
                return;
            }

            Font font = client.font;
            int screenWidth = context.guiWidth();
            int screenHeight = context.guiHeight();

            // 1. Center Mana Micro-Track (lifts above MapStatusBarHudRenderer when environmental bar is active)
            int centerY = MapStatusBarHudRenderer.isRenderedThisFrame() ? (screenHeight - 57) : (screenHeight - 45);
            int outerX = screenWidth / 2 - OUTER_WIDTH / 2;
            int outerY = centerY - OUTER_HEIGHT / 2;

            int iconTrayX = outerX - ICON_SIZE - ICON_GAP - 2;
            int iconTrayY = centerY - (ICON_SIZE + 2) / 2;
            TrainHudChrome.drawChamferPlaque(
                    context, iconTrayX, iconTrayY, ICON_SIZE + 2, ICON_SIZE + 2,
                    TrainHudChrome.activeSurfaceSubTop(),
                    TrainHudChrome.activeSurfaceSubBottom(),
                    TrainHudChrome.activeBrassDim(),
                    TrainHudChrome.activeBrass());
            context.blitSprite(MANA_ICON, iconTrayX + 1, iconTrayY + 1, ICON_SIZE, ICON_SIZE);

            float maxMana = Math.max(1f, comp.maxMana());
            float percent = Mth.clamp(comp.mana / maxMana, 0f, 1f);
            int innerW = OUTER_WIDTH - 2;
            int fillWidth = Math.round(innerW * percent);

            context.fill(outerX, outerY, outerX + OUTER_WIDTH, outerY + OUTER_HEIGHT, TrainHudChrome.activeBrassDark());
            context.fill(outerX + 1, outerY + 1, outerX + OUTER_WIDTH - 1, outerY + OUTER_HEIGHT - 1, TrainHudChrome.GROOVE_BG);
            if (fillWidth > 0) {
                context.fill(outerX + 1, outerY + 1, outerX + 1 + fillWidth, outerY + OUTER_HEIGHT - 1, MANA_FILL_MAIN);
                context.fill(outerX + 1, outerY + 1, outerX + 1 + fillWidth, outerY + 2, MANA_FILL_SHEEN);
            }

            // 2. Bottom-right Spell & Mana Grimoire Plaque
            NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
            Component spell = Component.translatable(
                    "hud.noellesroles.wizard.spell." + comp.selectedSpell.name().toLowerCase());
            SpellState spellState = getSpellStatus(comp, client, config);
            Component manaText = Component.translatable(
                    "hud.noellesroles.wizard.mana", Math.round(comp.mana), Math.round(maxMana), spell);

            String manaStr = TrainHudChrome.cleanPlainText(manaText);
            String stateStr = spellState != null ? TrainHudChrome.cleanPlainText(spellState.text()) : "";
            int manaW = font.width(manaStr);
            int stateW = stateStr.isEmpty() ? 0 : font.width(stateStr);
            int padX = 6;
            int padY = 4;
            int rows = stateStr.isEmpty() ? 1 : 2;
            int plaqueW = Math.max(manaW, stateW) + padX * 2;
            int plaqueH = padY * 2 + rows * font.lineHeight + (rows - 1) * 2;
            int plaqueX = screenWidth - plaqueW - 6;
            int plaqueY = screenHeight - plaqueH - 18 - CommonClientHudRenderer.BOTTOM_RIGHT_HUD_LIFT;

            TrainHudChrome.drawChamferPlaque(
                    context, plaqueX, plaqueY, plaqueW, plaqueH,
                    TrainHudChrome.activeSurfaceSubTop(),
                    TrainHudChrome.activeSurfaceSubBottom(),
                    TrainHudChrome.activeBrassDim(),
                    TrainHudChrome.activeBrass());

            int cy = plaqueY + padY;
            int rightX = plaqueX + plaqueW - padX;
            if (!stateStr.isEmpty() && spellState != null) {
                TrainHudChrome.drawSafeString(
                        context, font, stateStr, rightX - stateW, cy, spellState.color(), true);
                cy += font.lineHeight + 2;
            }
            TrainHudChrome.drawSafeString(
                    context, font, manaStr, rightX - manaW, cy, TrainHudChrome.TEXT_PRIMARY, true);
        });
    }

    private static SpellState getSpellStatus(WizardPlayerComponent comp, Minecraft client, NoellesRolesConfig config) {
        int mana = Math.round(comp.mana);
        Component cdText;
        switch (comp.selectedSpell) {
            case ARMOR -> {
                if (comp.armorUsed) {
                    return new SpellState(Component.translatable("hud.wizard.armor_used"), TrainHudChrome.TEXT_MUTED);
                }
                if (mana < config.wizardArmorMinMana) {
                    return new SpellState(
                            Component.translatable("hud.wizard.no_mana", config.wizardArmorMinMana),
                            TrainHudChrome.STATE_DANGER_TEXT);
                }
                return new SpellState(Component.translatable("hud.wizard.ready"), TrainHudChrome.STATE_SAFE);
            }
            case FROST -> {
                cdText = cooldownText(comp.frostCooldownTicks);
                if (cdText != null) {
                    return new SpellState(
                            Component.translatable("hud.wizard.cooldown", cdText), TrainHudChrome.STATE_FROZEN);
                }
                if (mana < config.wizardFrostMinMana) {
                    return new SpellState(
                            Component.translatable("hud.wizard.no_mana", config.wizardFrostMinMana),
                            TrainHudChrome.STATE_DANGER_TEXT);
                }
                return new SpellState(Component.translatable("hud.wizard.ready"), TrainHudChrome.STATE_SAFE);
            }
            case SHADOW -> {
                SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(client.player.level());
                boolean isBlackout = blackout != null && blackout.isBlackoutActive();
                cdText = cooldownText(comp.shadowCooldownTicks);
                if (cdText != null) {
                    return new SpellState(
                            Component.translatable("hud.wizard.cooldown", cdText), TrainHudChrome.STATE_FROZEN);
                }
                if (!isBlackout) {
                    return new SpellState(
                            Component.translatable("hud.wizard.shadow_only_blackout"), TrainHudChrome.STATE_WARN);
                }
                if (mana < config.wizardShadowCost) {
                    return new SpellState(
                            Component.translatable("hud.wizard.no_mana", config.wizardShadowCost),
                            TrainHudChrome.STATE_DANGER_TEXT);
                }
                return new SpellState(Component.translatable("hud.wizard.ready"), TrainHudChrome.STATE_SAFE);
            }
            case EXPLOSION -> {
                cdText = cooldownText(comp.explosionCooldownTicks);
                if (cdText != null) {
                    return new SpellState(
                            Component.translatable("hud.wizard.cooldown", cdText), TrainHudChrome.STATE_FROZEN);
                }
                if (mana < config.wizardExplosionMinMana) {
                    return new SpellState(
                            Component.translatable("hud.wizard.no_mana", config.wizardExplosionMinMana),
                            TrainHudChrome.STATE_DANGER_TEXT);
                }
                return new SpellState(Component.translatable("hud.wizard.ready"), TrainHudChrome.STATE_SAFE);
            }
            case BLINK -> {
                cdText = cooldownText(comp.blinkCooldownTicks);
                if (cdText != null) {
                    return new SpellState(
                            Component.translatable("hud.wizard.cooldown", cdText), TrainHudChrome.STATE_FROZEN);
                }
                if (mana < config.wizardBlinkCost) {
                    return new SpellState(
                            Component.translatable("hud.wizard.no_mana", config.wizardBlinkCost),
                            TrainHudChrome.STATE_DANGER_TEXT);
                }
                return new SpellState(Component.translatable("hud.wizard.ready"), TrainHudChrome.STATE_SAFE);
            }
        }
        return null;
    }

    private static Component cooldownText(int ticks) {
        if (ticks <= 0) {
            return null;
        }
        return Component.literal((ticks + 19) / 20 + "s");
    }
}
