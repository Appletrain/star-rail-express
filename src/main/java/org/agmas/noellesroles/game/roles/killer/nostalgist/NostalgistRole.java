// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.nostalgist;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.ExtraEffectRole;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.KillerKnifeShopEntry;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;
public class NostalgistRole extends ExtraEffectRole {
    public NostalgistRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean canSeeTime) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
    }
    private static boolean isInBackWorld(@NotNull Player player) {
        var comp = NostalgistPlayerComponent.KEY.getNullable(player);
        return comp != null && comp.inBackWorld;
    }
    @Override public List<ShopEntry> getShopEntries() {
        List<ShopEntry> entries = new ArrayList<>();
        entries.add(new KillerKnifeShopEntry(SREConfig.instance().knifePrice) {
            @Override public boolean canDisplay(@NotNull Player player) {
                return !isInBackWorld(player);
            }
        });
        entries.add(new ShopEntry(TMMItems.REVOLVER.getDefaultInstance(),
                SREConfig.instance().revolverPrice, ShopEntry.Type.WEAPON) {
            @Override public boolean canDisplay(@NotNull Player player) {
                return !isInBackWorld(player);
            }
        });
        entries.add(new ShopEntry(TMMItems.GRENADE.getDefaultInstance(),
                SREConfig.instance().grenadePrice, ShopEntry.Type.WEAPON) {
            @Override public boolean canDisplay(@NotNull Player player) {
                return !isInBackWorld(player);
            }
        });
        entries.add(new ShopEntry(ModItems.SHORT_SHOTGUN.getDefaultInstance(),
                SREConfig.instance().shortShotgunPrice, ShopEntry.Type.WEAPON) {
            @Override public boolean canDisplay(@NotNull Player player) {
                return !isInBackWorld(player);
            }
        });
        entries.add(new ShopEntry(TMMItems.PSYCHO_MODE.getDefaultInstance(),
                SREConfig.instance().psychoModePrice, ShopEntry.Type.WEAPON) {
            @Override public boolean canBuy(@NotNull Player player) {
                if (player.getCooldowns().isOnCooldown(TMMItems.PSYCHO_MODE)) { return false; }
                return super.canBuy(player);
            }
            @Override public boolean canDisplay(@NotNull Player player) {
                return !isInBackWorld(player);
            }
            @Override public boolean onBuy(@NotNull Player player) {
                if (player.getCooldowns().isOnCooldown(TMMItems.PSYCHO_MODE)) { return false; }
                return SREPlayerShopComponent.usePsychoMode(player);
            }
        });
        entries.add(new ShopEntry(TMMItems.FIRECRACKER.getDefaultInstance(),
                SREConfig.instance().firecrackerPrice, ShopEntry.Type.TOOL) {
            @Override public boolean canDisplay(@NotNull Player player) {
                return !isInBackWorld(player);
            }
        });
        entries.add(new ShopEntry(TMMItems.LOCKPICK.getDefaultInstance(),
                SREConfig.instance().lockpickPrice, ShopEntry.Type.TOOL) {
            @Override public boolean canDisplay(@NotNull Player player) {
                return !isInBackWorld(player);
            }
        });
        entries.add(new ShopEntry(TMMItems.CROWBAR.getDefaultInstance(),
                SREConfig.instance().crowbarPrice, ShopEntry.Type.TOOL) {
            @Override public boolean canDisplay(@NotNull Player player) {
                return !isInBackWorld(player);
            }
        });
        entries.add(new ShopEntry(TMMItems.BODY_BAG.getDefaultInstance(),
                SREConfig.instance().bodyBagPrice, ShopEntry.Type.TOOL) {
            @Override public boolean canDisplay(@NotNull Player player) {
                return !isInBackWorld(player);
            }
        });
        entries.add(new ShopEntry(TMMItems.BLACKOUT.getDefaultInstance(),
                SREConfig.instance().blackoutPrice, ShopEntry.Type.TOOL) {
            @Override public boolean canDisplay(@NotNull Player player) {
                return !isInBackWorld(player);
            }
            @Override public boolean onBuy(@NotNull Player player) { return SREPlayerShopComponent.useBlackout(player); }
        });
        entries.add(new ShopEntry(new ItemStack(TMMItems.NOTE, 4), SREConfig.instance().notePrice,
                ShopEntry.Type.TOOL));
        return entries;
    }
    @Override public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason,
            boolean forceDeath) {
        var comp = NostalgistPlayerComponent.KEY.getNullable(victim);
        if (comp != null) { comp.resetBackWorldOnExit(); }
        super.onDeath(victim, spawnBody, killer, deathReason, forceDeath);
    }
    @Override public InteractionResult onPickUpItem(Player player, ItemStack item) {
        var comp = NostalgistPlayerComponent.KEY.getNullable(player);
        if (comp != null && comp.isActiveBackWorld()) { return InteractionResult.FAIL; }
        return super.onPickUpItem(player, item);
    }
}
