// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;
public interface PlayerStaminaGetter {
	float starrailexpress$getStamina();
	void starrailexpress$setStamina(float value);
	default boolean starrailexpress$isStaminaExhausted() { return false; }
	default void starrailexpress$setStaminaExhausted(boolean exhausted) {}
	default void starrailexpress$applySyncedStamina(float value, boolean exhausted) {
		starrailexpress$setStamina(value);
		starrailexpress$setStaminaExhausted(exhausted);
	}
}
