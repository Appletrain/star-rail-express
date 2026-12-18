// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game.roles;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.InstinctType;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.special.super_loose_end.SuperLooseEnd;
import java.awt.*;
public class SpecialGameModeRoles {
  public static final SRERole CUSTOM_PENDING = registerRole(
      new NormalRole(SRE.wifiId("custom_pending"), 0x5CFF4A, false, false, SRERole.MoodType.NONE, -1, true),
      "inner.other_gamemode").setCanPickUpRevolver(false).setNeutrals(true).setNeutralForKiller(false)
      .setCanBeRandomedByOtherRoles(false).setDefaultMax(0).setOtherModeRole(true);
  public static SRERole SUPER_LOOSE_END = TMMRoles.registerBuiltin(new SuperLooseEnd(SRE.xiaoheihandId("super_loose_end"),
      new Color(0xFF77AA).getRGB(), false, false, SRERole.MoodType.NONE, -1, true))
      .setComponentKey(ModComponents.SUPER_LOOSE_END).setCanSeeCoin(true).setCanUseInstinctAndNightVision(true)
      .setCanAutoAddMoney(true).setDefaultMax(0).setCanBeRandomedByOtherRoles(false).setOtherModeRole(true)
      .setToggledOnInstinctType(InstinctType.OBSERVER_ROLE_COLOR);
  public static SRERole registerRole(SRERole role) { return TMMRoles.registerBuiltin(role); }
  public static SRERole registerRole(SRERole role, String... flags) { return TMMRoles.registerBuiltin(role, flags); }
  public static void init() {
  }
}
