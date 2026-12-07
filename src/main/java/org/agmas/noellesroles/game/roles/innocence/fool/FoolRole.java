// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.fool;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.init.ModItems;
import java.util.ArrayList;
import java.util.List;
public class FoolRole extends NormalRole {
    public FoolRole(ResourceLocation identifier, int color, boolean isInnocent,
            boolean canUseKiller, MoodType moodType, int maxSprintTime, boolean hideScoreboard) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, hideScoreboard);
    }
    @Override public List<ItemStack> getDefaultItems() {
        List<ItemStack> items = new ArrayList<>(super.getDefaultItems());
        items.add(new ItemStack(ModItems.EXECUTIONER_GUN));
        return items;
    }
    @Override public List<ShopEntry> getShopEntries() {
        List<ShopEntry> entries = new ArrayList<>();
        entries.add(new ShopEntry(new ItemStack(ModItems.HONORED_NOTE), 50, ShopEntry.Type.TOOL));
        entries.add(new ShopEntry(new ItemStack(ModItems.SPIRIT_CLOAK), 175, ShopEntry.Type.TOOL));
        entries.add(new ShopEntry(new ItemStack(ModItems.ZERO_ONE_FIVE_GUN), 150, ShopEntry.Type.TOOL));
        return entries;
    }
    @Override public boolean onUseGun(Player player) { return true; }
    @Override public boolean onGunHit(Player killer, Player victim) {
        if (!(killer instanceof ServerPlayer serverKiller)) return false;
        if (killer.getMainHandItem().getItem() instanceof ExecutionerGunItem
                || (!killer.getMainHandItem().is(TMMItemTags.GUNS)
                        && killer.getOffhandItem().getItem() instanceof ExecutionerGunItem)) {
            return ExecutionerGunItem.handleServerShoot(serverKiller, victim);
        }
        return true;
    }
    @Override public void serverTick(ServerPlayer player) {
        FoolPlayerComponent comp = FoolPlayerComponent.KEY.get(player);
        if (!comp.starterGunGranted) {
            ExecutionerGunItem.ensureExecutionerGun(player);
            comp.executionerBullets = 1;
            comp.starterGunGranted = true;
            comp.sync();
        }
        SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(player.level());
        TarotAssemblyManager.serverTick(player, gameComponent);
        super.serverTick(player);
    }
}
