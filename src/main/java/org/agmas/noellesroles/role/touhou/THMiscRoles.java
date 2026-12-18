// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.role.touhou;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import org.agmas.noellesroles.role.touhou.roles.*;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.util.Color;
import net.minecraft.resources.ResourceLocation;
public class THMiscRoles {
  public static final String NAMESPACE = "th_misc";
  public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(NAMESPACE, path); }
  public static final ResourceLocation IBUKI_SUIKA_ID = id("ibuki_suika");
  public static SRERole IBUKI_SUIKA = TMMRoles.registerBuiltin(new THSuikaRole(IBUKI_SUIKA_ID, new Color(149, 76, 24).getRGB(),
          false, true, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN_MAX_SPRINT_TICKS * 100, true)).setDefaultMax(1)
      .setDefaultEnableNeededPlayerCount(18).setDefaultEnableChance(5000);
  public static final ResourceLocation HAKUREI_REIMU_ID = id("hakurei_reimu");
  public static SRERole HAKUREI_REIMU = TMMRoles.registerBuiltin(new THReimuRole(HAKUREI_REIMU_ID, new Color(153, 82, 89).getRGB(),
          false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)).setCanPickUpRevolver(false).setFallDamageImmune(true)
      .setDefaultEnableNeededPlayerCount(18).setDefaultEnableChance(1000);
  public static final ResourceLocation REIUJI_UTSUHO_ID = id("reiuji_utsuho");
  public static SRERole REIUJI_UTSUHO = TMMRoles.registerBuiltin(new THUtsuhoRole(REIUJI_UTSUHO_ID, new Color(87, 86, 71).getRGB(),
          false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)).setDefaultEnableNeededPlayerCount(24)
      .setDefaultEnableChance(1000);
  public static final ResourceLocation SHIKIEIKI_ID = id("shikieiki");
  public static SRERole SHIKIEIKI = TMMRoles.registerBuiltin(new THShikieikiRole(SHIKIEIKI_ID, new Color(87, 79, 117).getRGB(),
          true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, true), "th_hell")
      .setCanPickUpRevolver(false).setVigilanteTeam(true).setSpecialVigilante(true)
      .setDefaultEnableNeededPlayerCount(24).setDefaultEnableChance(3000);
  public static final ResourceLocation KOMACHI_ID = id("onozuka_komachi");
  public static SRERole KOMACHI = TMMRoles.registerBuiltin(new THKomachiRole(KOMACHI_ID, new Color(199, 144, 161).getRGB(),
          false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true), "th_hell").setCanEarnKillerCoinAwardsFromKills(false);
  public static final ResourceLocation TENSHI_ID = id("hinanawi_tenshi");
  public static SRERole TENSHI = TMMRoles.registerBuiltin(new THTenshiRole(TENSHI_ID, new Color(89, 177, 250).getRGB(),
          true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, false));
  public static final ResourceLocation RINNOSUKE_ID = id("morichika_rinnosuke");
  public static SRERole RINNOSUKE = TMMRoles.registerBuiltin(new THRinnosukeRole(RINNOSUKE_ID, new Color(252, 250, 249).getRGB(),
      false, false, SRERole.MoodType.REAL, Integer.MAX_VALUE, true)).setNeutrals(true).setDefaultEnableNeededPlayerCount(12)
      .setDefaultEnableChance(100).setCanUseInstinctAndNightVision(false).setCanPickUpRevolver(false)
      .addTwoWayOpposingRole(MountainRoles.NITORI).setServerGameTickEvent((player, cca) -> {
        if (player.level().getGameTime() % (20 * 60) == 0) { SREPlayerShopComponent.KEY.get(player).award(50, LedgerCategory.ROLE_PASSIVE_INCOME); }
      });
  public static void init() {
  }
}
