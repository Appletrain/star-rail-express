// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.ChargeableItemRegistry;
import io.wifi.starrailexpress.client.render.hud.stamina.StaminaDefaultRenderer;
import io.wifi.starrailexpress.client.render.hud.stamina.StaminaMCStyleRenderer;
import io.wifi.starrailexpress.client.render.hud.stamina.StaminaOldRenderer;
import io.wifi.starrailexpress.client.render.hud.stamina.StaminaSplitStyleRenderer;
import io.wifi.starrailexpress.client.render.hud.stamina.utils.HotbarCooldownRenderer;
import io.wifi.starrailexpress.client.render.hud.stamina.utils.RedScreenRenderer;
import io.wifi.starrailexpress.client.render.hud.stamina.utils.StaminaProvider;
import io.wifi.starrailexpress.util.ProgressProvider;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import org.jetbrains.annotations.NotNull;
public class StaminaRenderer {
	public static SREClientConfig CLIENT_CONFIG = SREClientConfig.instance();
	public static final StaminaProvider staminaProvider = new StaminaProvider();
	public static void renderHud(@NotNull LocalPlayer player, @NotNull GuiGraphics context, float delta) {
		if (staminaProvider == null)
			return;
		RedScreenRenderer.renderScreenRedEffect(context, delta);
		if (CLIENT_CONFIG.showHotbarCooldown) { HotbarCooldownRenderer.render(context, delta); }
		if (CLIENT_CONFIG.showMainhandCooldown) { HotbarCooldownRenderer.renderMainHandCooldown(context, player, delta); }
		if (CLIENT_CONFIG.showMainhandCooldown) { StatusHudRenderer.renderOxygen(context, player, delta); }
		if (player.isSpectator()){ return; }
		ProgressProvider stamina = null;
		ProgressProvider itemCharge = null;
		final var mainHandStack = player.getMainHandItem();
		boolean isChargingWeapon = false;
		if (ChargeableItemRegistry.isChargeableStack(mainHandStack)) {
			ChargeableItemRegistry.ChargeInfo chargeInfo = ChargeableItemRegistry.getChargeInfo(mainHandStack, player);
			if (chargeInfo != null) {
				isChargingWeapon = true;
				itemCharge = ProgressProvider.of(chargeInfo.chargePercentage);
				if (chargeInfo.chargePercentage >= 1.0f) { ChargeableItemRegistry.onFullyCharged(mainHandStack, player); }
			}
		}
		float staminaPercent = 0;
		float maxStamina = staminaProvider.getMaxStamina(player);
		if (maxStamina > 0 && maxStamina < Integer.MAX_VALUE) {
			staminaPercent = staminaProvider.getStaminaPercentage(player);
			stamina = ProgressProvider.of(staminaPercent);
		}
		switch (CLIENT_CONFIG.staminaStyle) {
			case DEFAULT -> StaminaDefaultRenderer.render(player, mainHandStack, context, delta, stamina, itemCharge, isChargingWeapon);
			case OLD_STYLE -> StaminaOldRenderer.render(player, mainHandStack, context, delta, stamina, itemCharge, isChargingWeapon);
			case SPLIT_STYLE ->
				StaminaSplitStyleRenderer.render(player, mainHandStack, context, delta, stamina, itemCharge, isChargingWeapon);
			case MINECRAFT_STYLE ->
				StaminaMCStyleRenderer.render(player, mainHandStack, context, delta, stamina, itemCharge, isChargingWeapon);
			default -> {
			}
		}
	}
	public static void tick() {
		switch (CLIENT_CONFIG.staminaStyle) {
			case DEFAULT:
				StaminaDefaultRenderer.tick();
				break;
			case OLD_STYLE:
				StaminaOldRenderer.tick();
				break;
			case MINECRAFT_STYLE:
				StaminaMCStyleRenderer.tick();
				break;
			case SPLIT_STYLE:
				StaminaSplitStyleRenderer.tick();
				break;
			default:
				break;
		}
	}
	public static void triggerScreenEdgeEffect(int color, long durationMs, float intensity) {
		RedScreenRenderer.triggerScreenEdgeEffect(color, durationMs, intensity);
	}
	public static void triggerScreenEdgeEffect(int rgb) { RedScreenRenderer.triggerScreenEdgeEffect(rgb); }
}
