// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event.client;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
import io.wifi.starrailexpress.util.TrueFalseAndCustomResult;
public class CommonInstinctEvents {
    public static Event<InnerOnGetInstinctHighlight> ALIVE_COMMON_AFTER_EVENT = createArrayBacked(
            InnerOnGetInstinctHighlight.class, listeners -> (self, target, isInstinctEnabled) -> {
                if (target == null)
                    return TrueFalseAndCustomResult.pass();
                for (InnerOnGetInstinctHighlight listener : listeners) {
                    var color = listener.getInstinctHighlight(self, target, isInstinctEnabled);
                    if (color != null && !color.isPass()) { return color; }
                }
                return TrueFalseAndCustomResult.pass();
            });
    public static Event<InnerOnGetInstinctHighlight> ALIVE_COMMON_MIDDLE_EVENT = createArrayBacked(
            InnerOnGetInstinctHighlight.class, listeners -> (self, target, isInstinctEnabled) -> {
                if (target == null)
                    return TrueFalseAndCustomResult.pass();
                for (InnerOnGetInstinctHighlight listener : listeners) {
                    var color = listener.getInstinctHighlight(self, target, isInstinctEnabled);
                    if (color != null && !color.isPass()) { return color; }
                }
                return TrueFalseAndCustomResult.pass();
            });
    public static Event<InnerOnGetInstinctHighlight> ALIVE_COMMON_BEFORE_EVENT = createArrayBacked(
            InnerOnGetInstinctHighlight.class, listeners -> (self, target, isInstinctEnabled) -> {
                if (target == null)
                    return TrueFalseAndCustomResult.pass();
                for (InnerOnGetInstinctHighlight listener : listeners) {
                    var color = listener.getInstinctHighlight(self, target, isInstinctEnabled);
                    if (color != null && !color.isPass()) { return color; }
                }
                return TrueFalseAndCustomResult.pass();
            });
    public static Event<InnerOnGetInstinctHighlight> SPECTATOR_COMMON_EVENT = createArrayBacked(
            InnerOnGetInstinctHighlight.class, listeners -> (self, target, isInstinctEnabled) -> {
                if (target == null)
                    return TrueFalseAndCustomResult.pass();
                for (InnerOnGetInstinctHighlight listener : listeners) {
                    var color = listener.getInstinctHighlight(self, target, isInstinctEnabled);
                    if (color != null && !color.isPass()) { return color; }
                }
                return TrueFalseAndCustomResult.pass();
            });
    public interface InnerOnGetInstinctHighlight {
        TrueFalseAndCustomResult<Integer> getInstinctHighlight(LocalPlayer self, Entity target, boolean isInstinctEnabled);
    }
}
