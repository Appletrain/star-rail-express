// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.role.touhou.roles;
import io.wifi.starrailexpress.api.TouhouRole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.init.FunnyItems;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import java.util.List;
public class THRinnosukeRole extends TouhouRole {
  public THRinnosukeRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
      MoodType moodType, int maxSprintTime, boolean canSeeTime) {
    super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, canSeeTime);
  }
  private static final ItemStack ATTENDANT_LANTERN = Items.LANTERN.getDefaultInstance();
  private static final List<ShopEntry> SHOP = List.of(
      new ShopEntry(ModItems.RADIO.getDefaultInstance(), 200, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.MONITORING_TERMINAL.getDefaultInstance(), 200, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.ANTIDOTE_REAGENT.getDefaultInstance(), 100, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.ANTIDOTE.getDefaultInstance(), 150, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.createPillStack(false), 150, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.PURIFY_BOMB.getDefaultInstance(), 400, ShopEntry.Type.TOOL),
      new ShopEntry(ATTENDANT_LANTERN, 75, ShopEntry.Type.TOOL) {
        @Override public boolean onBuy(@NotNull Player player) {
          return RoleUtils.insertStackInFreeSlot(player, ATTENDANT_LANTERN.copy());
        }
      },
      new ShopEntry(ModItems.MINT_CANDIES.getDefaultInstance(), 150, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.ALCHEMIST_BUFF_POTION.getDefaultInstance(), 250, ShopEntry.Type.TOOL),
      new ShopEntry(Items.BUNDLE.getDefaultInstance(), 300, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.NEWSPAPER.getDefaultInstance(), 200, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.ALARM_TRAP.getDefaultInstance(), 100, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.MASTER_KEY_P.getDefaultInstance(), 300, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.LOCK_ITEM.getDefaultInstance(), 300, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.REINFORCEMENT.getDefaultInstance(), 300, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.DECOY_GRENADE.getDefaultInstance(), 200, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.FLARE.getDefaultInstance(), 100, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.FLASH_GRENADE.getDefaultInstance(), 400, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.BLANK_CARTRIDGE.getDefaultInstance(), 300, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.SMOKE_GRENADE.getDefaultInstance(), 400, ShopEntry.Type.TOOL),
      new ShopEntry(TMMItems.CROWBAR.getDefaultInstance(), 35, ShopEntry.Type.TOOL),
      new ShopEntry(TMMItems.LOCKPICK.getDefaultInstance(), 200, ShopEntry.Type.TOOL),
      new ShopEntry(TMMItems.BODY_BAG.getDefaultInstance(), 150, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.ROPE.getDefaultInstance(), 300, ShopEntry.Type.TOOL),
      new ShopEntry(TMMItems.DRAWING_BOARD.getDefaultInstance(), 500, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.EXTINGUISHER.getDefaultInstance(), 400, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.PASSBOOK.getDefaultInstance(), 200, ShopEntry.Type.TOOL),
      new ShopEntry(TMMItems.IRON_DOOR_KEY.getDefaultInstance(), 150, ShopEntry.Type.TOOL),
      new ShopEntry(new ItemStack(Items.FIREWORK_ROCKET, 6), 300, ShopEntry.Type.TOOL),
      new ShopEntry(ModItems.BLOOD_BOTTLE.getDefaultInstance(), 200, ShopEntry.Type.TOOL),
      new ShopEntry(TMMItems.FIRECRACKER.getDefaultInstance(), 50, ShopEntry.Type.TOOL),
      new ShopEntry(FunnyItems.PROBLEM_SET.getDefaultInstance(), 100, ShopEntry.Type.TOOL),
      new ShopEntry(TMMItems.OLD_FASHIONED.getDefaultInstance(), 50, ShopEntry.Type.TOOL),
      new ShopEntry(TMMItems.MOJITO.getDefaultInstance(), 50, ShopEntry.Type.TOOL),
      new ShopEntry(TMMItems.MARTINI.getDefaultInstance(), 50, ShopEntry.Type.TOOL),
      new ShopEntry(TMMItems.COSMOPOLITAN.getDefaultInstance(), 50, ShopEntry.Type.TOOL),
      new ShopEntry(TMMItems.CHAMPAGNE.getDefaultInstance(), 50, ShopEntry.Type.TOOL),
      new ShopEntry(FunnyItems.SHISIYE.getDefaultInstance(), 500, ShopEntry.Type.TOOL),
      new ShopEntry(Items.GLOW_BERRIES.getDefaultInstance(), 75, ShopEntry.Type.TOOL),
      new ShopEntry(Items.BEEF.getDefaultInstance(), 50, ShopEntry.Type.TOOL),
      new ShopEntry(Items.MUSHROOM_STEW.getDefaultInstance(), 50, ShopEntry.Type.TOOL),
      new ShopEntry(Items.BREAD.getDefaultInstance(), 50, ShopEntry.Type.TOOL),
      new ShopEntry(Items.POTATO.getDefaultInstance(), 50, ShopEntry.Type.TOOL),
      new ShopEntry(Items.POISONOUS_POTATO.getDefaultInstance(), 50, ShopEntry.Type.TOOL)
  );
  @Override public List<ShopEntry> getShopEntries() { return SHOP; }
  @Override public void serverGameTickEvent(ServerPlayer player, SREGameWorldComponent gameWorldComponent) {
    if (!GameUtils.isPlayerAliveAndSurvival(player)) { return; }
    super.serverGameTickEvent(player, gameWorldComponent);
  }
  @Override public InteractionResult onDropItem(Player player, ItemStack item) {
    if (item.is(TMMItems.LETTER) || item.is(TMMItems.KEY) || item.is(ModItems.BOMB) || item.is(FunnyItems.HOT_POTATO))
      return InteractionResult.FAIL;
    return InteractionResult.SUCCESS;
  }
}
