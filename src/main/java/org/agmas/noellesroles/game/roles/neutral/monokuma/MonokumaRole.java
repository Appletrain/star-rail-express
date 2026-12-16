// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.monokuma;
import io.wifi.starrailexpress.api.CustomWinnerRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.ModRoles;
import java.awt.*;
public class MonokumaRole extends CustomWinnerRole {
  public MonokumaRole() {
    super(ModRoles.MONOKUMA_ID, new Color(128, 128, 128).getRGB(), false, false, MoodType.FAKE, Integer.MAX_VALUE, true);
  }
  @Override public ResourceLocation getPsychoSkin(Player player, boolean isSlim) {
    long timeSlot = System.currentTimeMillis() / 3000;
    if (timeSlot % 2 == 0) {
      return Noellesroles.id("textures/entity/custom_psycho/black_psycho.png");
    } else { return Noellesroles.id("textures/entity/custom_psycho/white_psycho.png"); }
  }
  @Override public boolean hasCustomPsychoSkin() { return true; }
  @Override public void onKill(Player victim, boolean spawnBody, Player killer, ResourceLocation deathReason) {
    if (killer == null)
      return;
    MonokumaPlayerComponent comp = MonokumaPlayerComponent.KEY.getNullable(killer);
    if (comp != null) { comp.onKillPlayer(); }
  }
  @Override public boolean onPsychoGiveItem(Player player, SREPlayerPsychoComponent comp) { return true; }
  @Override public Item getPsychoItem() { return org.agmas.noellesroles.init.ModItems.YINYANG_SWORD; }
  @Override public InteractionResult onPickUpItem(Player player, ItemStack item) {
    var comp = MonokumaPlayerComponent.KEY.getNullable(player);
    if (comp != null && comp.phase == 3) { return InteractionResult.FAIL; }
    return super.onPickUpItem(player, item);
  }
  @Override public boolean didPlayerWin(ServerPlayer player, boolean original, WinStatus winStatus) {
    ServerLevel serverLevel = player.serverLevel();
    SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(serverLevel);
    if (!winStatus.equals(WinStatus.NONE)) {
      if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) { return false; }
      MonokumaPlayerComponent comp = MonokumaPlayerComponent.KEY.getNullable(player);
      if (comp == null || comp.phase != 3) { return false; }
      ServerPlayer nearestPlayer = null;
      double nearestDist = Double.MAX_VALUE;
      for (ServerPlayer p : serverLevel.players()) {
        if (p.getUUID().equals(player.getUUID()))
          continue;
        if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p))
          continue;
        double q = p.distanceToSqr(player);
        if (q < nearestDist) {
          nearestDist = q;
          nearestPlayer = p;
        }
      }
      if (nearestPlayer == null) { return false; }
      SRERole nearestRole = gameComponent.getRole(nearestPlayer);
      if (nearestRole == null)
        return false;
      if (nearestRole.isInnocent() && winStatus.isInnocentWin()) {
        return true;
      } else if (nearestRole.isKiller() && winStatus.isKillerWin()) { return true; }
      return false;
    }
    return original;
  }
}
