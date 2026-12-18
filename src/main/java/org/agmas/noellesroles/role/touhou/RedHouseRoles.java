// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.role.touhou;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.TouhouRole;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.game.roles.innocence.ghost.GhostPlayerComponent;
import org.agmas.noellesroles.handler.THEventHandler;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role_data.vigilante.HoanMeirinRoleData;
import java.awt.*;
import java.util.List;
public class RedHouseRoles {
  public static final String NAMESPACE = "th_redhouse";
  public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(NAMESPACE, path); }
  public static final ResourceLocation KOAKUMA_ID = id("koakuma");
  public static final ResourceLocation DAIYOUSEI_ID = id("daiyousei");
  public static final ResourceLocation FURANDORU_ID = id("furandoru");
  public static final ResourceLocation REMILIA_ID = id("remilia");
  public static final ResourceLocation BAKA_ID = id("baka");
  public static final ResourceLocation PACHURI_ID = id("pachuri");
  public static final ResourceLocation MAID_SAKUYA_ID = id("maid_sakuya");
  public static final ResourceLocation HOAN_MEIRIN_ID = id("hoan_meirin");
  public static SRERole KOAKUMA = TMMRoles.registerBuiltin(new TouhouRole(KOAKUMA_ID, new Color(175, 94, 83).getRGB(),
          false, false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true),
      "th_redhouse").setNeutralForKiller(true).addTwoWayOpposingRole(ModRoles.PRANKSTER).setCanUseInstinct(true);
  public static SRERole DAIYOUSEI = TMMRoles.registerBuiltin(new TouhouRole(DAIYOUSEI_ID, new Color(171, 216, 167).getRGB(),
          true, false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN_MAX_SPRINT_TICKS, false) {
        @Override public InteractionResult onDropItem(Player player, ItemStack item) {
          if (item.is(ModItems.SHILIJIA))
            return InteractionResult.SUCCESS;
          if (item.is(ModItems.CALMING_TEA))
            return InteractionResult.SUCCESS;
          if (item.is(ModItems.WREATH))
            return InteractionResult.SUCCESS;
          return InteractionResult.PASS;
        }
      }, "th_redhouse").setCanAcrossFog(true).setMoodColor((t) -> new Color(t.getColor()));
  public static SRERole REMILIA = TMMRoles.registerBuiltin(new TouhouRole(REMILIA_ID, new Color(113, 98, 121).getRGB(),
          false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true) {
        @Override public InteractionResult rightClickEntity(Player player, Entity target) {
          if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player))
            return InteractionResult.PASS;
          if (target instanceof PlayerBodyEntity be
              && !org.agmas.noellesroles.content.entity.DoomedSinnerBodyEntity.isDoomedSinnerBody(be)) {
            PlayerBodyEntityComponent bdrc = PlayerBodyEntityComponent.KEY.get(be);
            bdrc.playerRole = THEventHandler.getRandomRole().identifier();
            bdrc.sync();
            be.setDeathReason(THEventHandler.getRandomDeathReason());
          }
          return InteractionResult.PASS;
        }
        @Override public ResourceLocation getPsychoSkin(Player player, boolean isSlim) {
          return SRE.id("textures/entity/custom_psycho/remilia.png");
        }
        @Override public boolean hasCustomPsychoSkin() { return true; }
      }, "th_redhouse").setCanSeeCoin(true).setCanSeeBodyDeathReason(true).setCanSeeBodyRoleInfo(true).setCanSeeBodyKiller(true);
  public static SRERole FURANDORU = TMMRoles.registerBuiltin(new TouhouRole(FURANDORU_ID, new Color(177, 153, 130).getRGB(),
          false, false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true) {
        @Override public void serverTick(ServerPlayer player) {
          if (player.isSpectator())
            return;
          GhostPlayerComponent.KEY.get(player).checkFuranLastStand(SREGameWorldComponent.KEY.get(player.level()));
        }
      }, "th_redhouse").setHiddenForRoleRotation(true)
      .setCanSeeCoin(true).setNeutrals(true).setCanUseInstinctAndNightVision(true).setCanIgnoreBlackout(true);
  public static SRERole MAID_SAKUYA = TMMRoles.registerBuiltin(new TouhouRole(MAID_SAKUYA_ID, new Color(164, 173, 193).getRGB(),
      true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, false
  ), "th_redhouse").setCanSeeCoin(true).setCanSeeTime(true).setDefaultMax(1).setDefaultEnableChance(2000);
  public static SRERole BAKA = TMMRoles.registerBuiltin(new TouhouRole(BAKA_ID, new Color(185, 240, 243).getRGB(),
          true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false), "th_redhouse").setCanSeeCoin(true);
  public static SRERole HOAN_MEIRIN = TMMRoles.registerBuiltin(new TouhouRole(HOAN_MEIRIN_ID, new Color(243, 140, 132).getRGB(),
          true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime() * 3, false), "th_redhouse")
      .setCanAutoAddMoney(true).setVigilanteTeam(true).setSpecialVigilante(true).setCanSeeCoin(true)
      .setRoleData(HoanMeirinRoleData::new).setSpecialMapRole(SRERole.SpecialMapRoleMap.CAN_JUMP);
  public static SRERole PACHURI = TMMRoles.registerBuiltin(new TouhouRole(PACHURI_ID, new Color(184, 144, 182).getRGB(),
          true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false) {
        @Override public void serverTick(ServerPlayer player) {
          if (!GameUtils.isGameRunning(player) || !GameUtils.isPlayerAliveAndSurvival(player))
            return;
          if (player.hasEffect(ModEffects.SKILL_BANED))
            return;
          if (player.level().getGameTime() % 30 == 0) {
            var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
            List<ServerPlayer> target_furans = player.serverLevel().getPlayers((p) -> {
              return GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p) && p.distanceToSqr(player) <= 25
                  && gameWorldComponent.isRole(p, RedHouseRoles.FURANDORU);
            });
            for (ServerPlayer p : target_furans) {
              p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2, true, false, true
              ));
              p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 1, true, false, true
              ));
              p.addEffect(new MobEffectInstance(ModEffects.USED_BANED, 40, 1, true, false, true
              ));
            }
          }
        }
      }, "th_redhouse").setHiddenForRoleRotation(true).setCanSeeCoin(true);
  public static void init() {
  }
}
