// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.events;

import io.wifi.starrailexpress.api.SRERole;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.server.level.ServerPlayer;

/**
 * Compatibility bridge for legacy addons compiled against SRE 4.x (e.g. western_cowboy 3.5.0)
 * that still reference {@code org.agmas.noellesroles.events.OnRoleSkillUse}.
 *
 * <p>Listeners registered here are automatically bridged from
 * {@link io.wifi.starrailexpress.event.OnRoleSkillUse}.
 */
@Deprecated(forRemoval = false)
@FunctionalInterface
public interface OnRoleSkillUse {
    Event<OnRoleSkillUse> BEFORE = createBridgedBefore();
    Event<OnRoleSkillUse> AFTER = createBridgedAfter();

    boolean onUse(ServerPlayer player, SRERole role);

    private static Event<OnRoleSkillUse> createBridgedBefore() {
        Event<OnRoleSkillUse> event = EventFactory.createArrayBacked(OnRoleSkillUse.class, listeners -> (player, role) -> {
            for (OnRoleSkillUse listener : listeners) {
                if (!listener.onUse(player, role)) {
                    return false;
                }
            }
            return true;
        });
        io.wifi.starrailexpress.event.OnRoleSkillUse.BEFORE.register((player, role) -> {
            if (player instanceof ServerPlayer serverPlayer) {
                return event.invoker().onUse(serverPlayer, role);
            }
            return true;
        });
        return event;
    }

    private static Event<OnRoleSkillUse> createBridgedAfter() {
        Event<OnRoleSkillUse> event = EventFactory.createArrayBacked(OnRoleSkillUse.class, listeners -> (player, role) -> {
            for (OnRoleSkillUse listener : listeners) {
                listener.onUse(player, role);
            }
            return true;
        });
        io.wifi.starrailexpress.event.OnRoleSkillUse.AFTER.register((player, role) -> {
            if (player instanceof ServerPlayer serverPlayer) {
                event.invoker().onUse(serverPlayer, role);
            }
            return true;
        });
        return event;
    }
}
