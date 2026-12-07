// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game.roles;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import java.util.List;
public class SeekerRole extends NormalRole {
    public SeekerRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
        addFlag("inner.other_gamemode");
    }
    @Override public List<ShopEntry> getShopEntries() {
        return List.of(
                new ShopEntry(TMMItems.KNIFE.getDefaultInstance(), SREConfig.instance().knifePrice, ShopEntry.Type.WEAPON),
                new ShopEntry(TMMItems.REVOLVER.getDefaultInstance(), SREConfig.instance().revolverPrice,
                        ShopEntry.Type.WEAPON),
                new ShopEntry(TMMItems.GRENADE.getDefaultInstance(), SREConfig.instance().grenadePrice, ShopEntry.Type.WEAPON),
                new ShopEntry(TMMItems.LOCKPICK.getDefaultInstance(), SREConfig.instance().lockpickPrice, ShopEntry.Type.TOOL),
                new ShopEntry(TMMItems.CROWBAR.getDefaultInstance(), SREConfig.instance().crowbarPrice, ShopEntry.Type.TOOL),
                new ShopEntry(TMMItems.BLACKOUT.getDefaultInstance(), SREConfig.instance().blackoutPrice * 2,
                        ShopEntry.Type.TOOL) {
                    @Override public boolean onBuy(Player player) {
                        if (SREPlayerShopComponent.useBlackout(player, 200)) {
                            for (Player p : player.level().players()) {
                                if (p != player && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p)) {
                                    p.addEffect(new MobEffectInstance(MobEffects.GLOWING, (int) (3 * 20), 0, false, true, true));
                                }
                            }
                            return true;
                        }
                        return false;
                    }
                });
    }
}
