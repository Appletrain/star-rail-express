// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.creeper;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.game.KillerKnifeShopEntry;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import java.util.List;
public class RainbowCreeperRole extends NormalRole {
    public RainbowCreeperRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
    }
    @Override public int getColor() { return color(); }
    @Override public int color() {
        long lastVisitColorTime = System.currentTimeMillis();
        long cycleMs = 5000;
        float hue = (lastVisitColorTime % cycleMs) / (float) cycleMs;
        return 0xFF000000 | Mth.hsvToRgb(hue, 1.0f, 1.0f);
    }
    @Override public List<ShopEntry> getShopEntries() {
        return List.of(new KillerKnifeShopEntry(130),
                new ShopEntry(TMMItems.LOCKPICK.getDefaultInstance(), 130, ShopEntry.Type.TOOL));
    }
}
