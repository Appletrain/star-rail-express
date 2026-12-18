// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud;
import io.wifi.starrailexpress.contract.client.HudVisibilityGate;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.CoinDisplayApi;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.*;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import io.wifi.utils.client.betterrender.FakeHudRenderCallback;
import io.wifi.utils.client.betterrender.OptimizedTextRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemCooldowns.CooldownInstance;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.client.ReturnTravelerHudRenderer;
import org.agmas.noellesroles.client.WayfarerHudRenderer;
import org.agmas.noellesroles.client.event.CommonHudRenderCallback;
import org.agmas.noellesroles.client.event.MutableComponentResult;
import org.agmas.noellesroles.client.event.OnMessageBelowMoneyRenderer;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.client.hud.roles.BroadcasterHud;
import org.agmas.noellesroles.component.InfectedPlayerComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.entity.WheelchairEntity;
import org.agmas.noellesroles.content.item.RiotShieldHandler;
import org.agmas.noellesroles.game.roles.innocence.accountant.AccountantPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.alchemist.AlchemistPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.athlete.AthletePlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.attendant.AttendantHandler;
import org.agmas.noellesroles.game.roles.innocence.clock_maker.ClockmakerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.fortuneteller.FortunetellerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.ghost.GhostPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.locksmith_inspiration.LocksmithInspirationComponent;
import org.agmas.noellesroles.game.roles.killer.blood_feudist.BloodFeudistPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.MaChenXuPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.ninja.NinjaPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.shadow_falcon.ShadowFalconPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.watcher.WatcherPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.candlebearer.CandleBearerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.commander.CommanderHudRender;
import org.agmas.noellesroles.game.roles.neutral.mercenary.MercenaryPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.recorder.RecorderPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.thief.ThiefPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.MountainRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.agmas.noellesroles.role_data.vigilante.HoanMeirinRoleData;
import org.agmas.noellesroles.utils.MessageDetail;
import java.awt.*;
import java.util.ArrayList;
import java.util.UUID;
import java.util.function.BiConsumer;
import static org.agmas.noellesroles.client.NoellesrolesClient.abilityBind;
@Environment(EnvType.CLIENT)
public class CommonClientHudRenderer {
  static ArrayList<BiConsumer<FakeGuiGraphics, DeltaTracker>> roleRenderConsumers = null;
  static SRERole lastRenderRole = null;
  public static int effectStartY = 0;
  public static final int INFO_LINES_TOP_Y = 20;
  public static final int BOTTOM_RIGHT_HUD_LIFT = 34;
  public static MessageDetail foldHelpDisplayTip = new MessageDetail(Component
      .translatable("noellesroles.hud.fold_help_display_tip", Component.keybind("key.noellesroles.show_help_display"))
      .withStyle(ChatFormatting.GRAY), false);
  public static MessageDetail creditText = new MessageDetail(Component
      .translatableWithFallback("noellesroles.hud.credit", "Modded Version Author: ").append(Component.literal("残月列车团队"))
      .withStyle(ChatFormatting.AQUA), true);
  public static MessageDetail showHelpDisplayTip = new MessageDetail(Component
      .translatable("noellesroles.hud.show_help_display_tip", Component.keybind("key.noellesroles.show_help_display"))
      .withStyle(ChatFormatting.GRAY), true);
  public static int renderMessagesBelowMoney(Minecraft client, FakeGuiGraphics guiGraphics,
      DeltaTracker deltaTracker, boolean inventory) {
    if (!inventory && HudVisibilityGate.suppressed(HudVisibilityGate.Layer.INFO_LINES)) return INFO_LINES_TOP_Y;
    boolean gameRunning = SREClient.gameComponent != null && SREClient.gameComponent.isRunning();
    if (inventory && gameRunning) {
      return INFO_LINES_TOP_Y;
    }
    if (!inventory && !SREClientConfig.instance().showInfoLinesInHud) {
      return TrainHudChrome.renderUnifiedTopRightStatusStrip(
          guiGraphics, client.font, 6,
          null, java.util.List.of(), java.util.List.of(), java.util.List.of(),
          false, null);
    }

    MutableComponentResult texts = OnMessageBelowMoneyRenderer.EVENT.invoker().onRenderer(client, guiGraphics, deltaTracker);
    java.util.List<MessageDetail> infoLines = texts.mutipleContent;
    boolean expanded = NoellesrolesClient.isShowHelpDisplay && !(inventory && gameRunning);

    String modeText = null;
    String mapText = null;
    java.util.ArrayList<TrainHudChrome.TelegraphEntry> alertRows = new java.util.ArrayList<>(2);
    java.util.ArrayList<TrainHudChrome.TelegraphEntry> gameplayRows = new java.util.ArrayList<>(4);
    java.util.ArrayList<String> metaRows = new java.util.ArrayList<>(2);
    java.util.ArrayList<TrainHudChrome.TelegraphEntry> metaEntries = new java.util.ArrayList<>(2);

    for (MessageDetail detail : infoLines) {
      if (detail == null || detail.mutableComponent() == null) {
        continue;
      }
      Component comp = detail.mutableComponent();
      String key = TrainHudChrome.translationKeyOf(comp);
      String clean = TrainHudChrome.cleanPlainText(comp);
      if (clean.isEmpty()) {
        continue;
      }
      if ("message.tip.game_mode".equals(key)) {
        modeText = TrainHudChrome.extractShortLabel(comp);
      } else if ("message.tip.map_name".equals(key)) {
        mapText = TrainHudChrome.extractMapShortName(comp);
      } else if ("message.tip.voice_setting".equals(key)) {
        if (expanded) {
          metaRows.add(clean);
          metaEntries.add(TrainHudChrome.createTelegraphEntry(comp, 0, false));
        }
      } else if ("message.tip.is_taskpoint_able".equals(key)) {
        alertRows.add(TrainHudChrome.createTelegraphEntry(comp, 0, true));
      } else {
        int alertLevel = TrainHudChrome.detectAlertLevel(comp);
        if (alertLevel > 0) {
          alertRows.add(TrainHudChrome.createTelegraphEntry(comp, alertLevel, false));
        } else if (!expanded && detail.briefly()) {
          alertRows.add(TrainHudChrome.createTelegraphEntry(comp, 1, false));
        } else if (expanded) {
          gameplayRows.add(TrainHudChrome.createTelegraphEntry(comp, 0, false));
        }
      }
    }

    if (gameRunning && expanded) {
      Component foldComp = foldHelpDisplayTip.mutableComponent();
      metaRows.add(TrainHudChrome.cleanPlainText(foldComp));
      metaEntries.add(TrainHudChrome.createTelegraphEntry(foldComp, 0, false));
    }

    if (inventory) {
      String headerText = TrainHudChrome.formatMatchHeader(modeText, mapText);
      String foldKeyHint = gameRunning
          ? TrainHudChrome.cleanPlainText(Component.keybind("key.noellesroles.show_help_display"))
          : null;
      return TrainHudChrome.renderConductorTelegraphCard(
          guiGraphics, client.font, 24,
          headerText, alertRows, gameplayRows, metaRows,
          expanded, foldKeyHint);
    }
    TrainHudChrome.TelegraphEntry collapsedHelpEntry = (gameRunning && !expanded)
        ? TrainHudChrome.createTelegraphEntry(showHelpDisplayTip.mutableComponent(), 0, false)
        : null;
    return TrainHudChrome.renderUnifiedTopRightStatusStripEntries(
        guiGraphics, client.font, 6,
        null, alertRows, gameplayRows, metaEntries,
        expanded, collapsedHelpEntry);
  }
  public static void registerFather() {
    FakeHudRenderCallback.EVENT.register((guiGraphics, trueDeltaTracker) -> {
      if (!OptimizedTextRenderer.INSTANCE.isTickDirty())
        return;
      DeltaTracker deltaTracker = DeltaTracker.ONE;
      final Minecraft client = Minecraft.getInstance();
      final Font font = client.font;
      if (client.player == null)
        return;
      if (SREClient.gameComponent == null) { return; }
      final LocalPlayer player = client.player;
      TrainHudChrome.beginTopCenterTick();
      {
        RoleNameRenderer.renderHud(font, player, guiGraphics, deltaTracker);
        LobbyPlayersRenderer.renderHud(font, player, guiGraphics);
      }
      {
        io.wifi.starrailexpress.client.gui.MapDetailsRenderer.beginHudTick();
        RoundTextRenderer.renderHud(font, client, player, guiGraphics, deltaTracker.getRealtimeDeltaTicks());
        if (client.screen == null && io.wifi.starrailexpress.client.gui.MapDetailsRenderer.isAuditPreviewBriefingActive()) {
          io.wifi.starrailexpress.client.gui.MapDetailsRenderer.renderAuditPreviewIfNotRenderedThisTick(
              font, player, guiGraphics, deltaTracker.getRealtimeDeltaTicks());
        }
      }
      {
        TimeRenderer.renderHud(font, player, guiGraphics, deltaTracker.getGameTimeDeltaPartialTick(true));
      }
      {
        if (Minecraft.getInstance().screen == null)
          HudStoreRenderer.renderHud(font, player, guiGraphics, deltaTracker.getGameTimeDeltaPartialTick(true));
      }
      {
        guiGraphics.pose().pushPose();
        guiGraphics.pose().translate(SREClientConfig.instance().moodLeftOffset, SREClientConfig.instance().moodTopOffset, 0);
        HudMoodRenderer.renderHud(player, font, guiGraphics, deltaTracker);
        MiniGameHudRenderer.render(player, font, guiGraphics, trueDeltaTracker);
        guiGraphics.pose().popPose();
      }
      {
        if (client.screen == null && RiotShieldHandler.isBlockingWithRiotShield(player)) {
          Component shieldMessage = RiotShieldHandler.getShieldBlockingMessage();
          int screenWidth = guiGraphics.guiWidth();
          guiGraphics.drawCenteredString(font, shieldMessage, screenWidth / 2, guiGraphics.guiHeight() / 2 + 30, 0xFFFFFF);
        }
      }
      {
        if (client.screen == null) { effectStartY = renderMessagesBelowMoney(client, guiGraphics, deltaTracker, false); }
      }
      {
        if (client.screen == null && SREClient.gameComponent.isRunning()) {
          MobEffectInstance safeEffect = client.player.getEffect(ModEffects.SAFE_TIME);
          if (safeEffect != null) {
            int safeBottom = TrainHudChrome.drawSafeTimeCapsule(
                guiGraphics, client.font, guiGraphics.guiWidth() / 2,
                TrainHudChrome.getTickTopCursorY(), safeEffect.getDuration() / 20);
            TrainHudChrome.advanceTickTopCursorY(safeBottom + 1);
          }
        }
        TrainHudChrome.commitTopCenterTick();
      }
      {
        BroadcasterHud.renderBroadcast(guiGraphics, deltaTracker);
      }
      OtherRolesRegister.warningOffset = 0;
      try {
        var consumer1 = CommonHudRenderCallback.EVENT.getConsumer();
        if (consumer1 != null && !consumer1.isEmpty()) {
          consumer1.forEach((c) -> {
            c.accept(guiGraphics, deltaTracker);
          });
        }
        SRERole role = SREClient.getCachedPlayerRole();
        if (role != null && client.screen == null) {
          if (role != lastRenderRole) {
            roleRenderConsumers = RoleHudRenderCallback.EVENT.getConsumer(role.identifier());
            lastRenderRole = role;
          }
          SKILLS.beginRole();
          try {
            if (roleRenderConsumers != null) {
              roleRenderConsumers.forEach(c -> c.accept(guiGraphics, deltaTracker));
            }
            SKILLS.render(guiGraphics, font);
          } catch (Exception e) {
            RoleHudRenderCallback.EVENT.removeConsumer(role.identifier());
            roleRenderConsumers = null;
            SRE.LOGGER.error("[ROLE HUD ERROR] Error while render role hud of {}. Removed it.", role.identifier(), e);
            client.player.displayClientMessage(Component.translatable("[CLIENT ERROR] Error while rendering Role Hud for %s.\n%s",
                    role.identifier().toString(), e.getMessage()).withStyle(ChatFormatting.RED), false);
            client.player.displayClientMessage(Component.translatable("[CLIENT ERROR] Error while rendering Role Hud for %s.\n%s",
                    role.identifier().toString(), e.getMessage()).withStyle(ChatFormatting.RED), true);
          }
        } else {
          SKILLS.render(guiGraphics, font);
        }
      } finally {
        SKILLS.clear();
      }
    });
  }
  public static void registerRenderersEvent() {
    registerFather();
    UnifiedSkillHud.register();
    MurderTimeHud.register();
    registerSons();
    OtherRolesRegister.registerSons();
  }
  public static void registerSons() {
    RoleHudRenderCallback.EVENT.register(ModRoles.STALKER_ID, (context, tickCounter) -> {
      var client = Minecraft.getInstance();
      if (client.player == null)
        return;
      StalkerPlayerComponent stalkerComp = StalkerPlayerComponent.KEY.getNullable(client.player);
      if (stalkerComp == null || !stalkerComp.isActiveStalker())
        return;
      if (!SREClient.isPlayerAliveAndInSurvival())
        return;
      int screenHeight = client.getWindow().getGuiScaledHeight();
      int x = 10;
      int y = screenHeight - 80;
      Font textRenderer = client.font;
      Component phaseText = switch (stalkerComp.phase) {
        case 1 -> Component.translatable("hud.noellesroles.stalker.phase1").withStyle(ChatFormatting.DARK_PURPLE);
        case 2 -> Component.translatable("hud.noellesroles.stalker.phase2").withStyle(ChatFormatting.RED);
        case 3 -> Component.translatable("hud.noellesroles.stalker.phase3").withStyle(ChatFormatting.DARK_RED);
        default -> Component.empty();
      };
      context.drawString(textRenderer, phaseText, x, y, 0xFFFFFF);
      y += 12;
      int maxEnergy = stalkerComp.phase == 1 ? stalkerComp.getPhase1EnergyRequired()
          : stalkerComp.getPhase2EnergyRequired();
      Component energyText = Component.translatable("hud.noellesroles.stalker.energy", stalkerComp.energy, maxEnergy);
      context.drawString(textRenderer, energyText, x, y, 0xAAAAAA);
      y += 12;
      if (stalkerComp.phase == 1) {
        Component immunityText = stalkerComp.immunityUsed
            ? Component.translatable("hud.noellesroles.stalker.immunity_used").withStyle(ChatFormatting.GRAY)
            : Component.translatable("hud.noellesroles.stalker.immunity_available").withStyle(ChatFormatting.GREEN);
        context.drawString(textRenderer, immunityText, x, y, 0xFFFFFF);
        y += 12;
      }
      if (stalkerComp.phase >= 2) {
        Component killsText = Component.translatable("hud.noellesroles.stalker.kills",
            stalkerComp.phase2Kills, stalkerComp.getPhase2KillsRequired());
        context.drawString(textRenderer, killsText, x, y, 0xFF6666);
        y += 12;
      }
      if (stalkerComp.phase >= 2 && client.player.getCooldowns().isOnCooldown(client.player.getMainHandItem().getItem())) {
        var cooldowns = client.player.getCooldowns();
        CooldownInstance cooldown = cooldowns.cooldowns.get(client.player.getMainHandItem().getItem());
        if (cooldown != null) {
          String cooldownTime = String.format("%.1f", (cooldown.endTime - cooldowns.tickCount) / 20.);
          Component cooldownText = Component.translatable("hud.noellesroles.stalker.attack_cooldown", cooldownTime)
              .withStyle(ChatFormatting.RED);
          context.drawString(textRenderer, cooldownText, x, y, 0xFF0000);
          y += 12;
        }
      }
      if (stalkerComp.phase == 3) {
        int seconds = stalkerComp.phase3Timer / 20;
        int minutes = seconds / 60;
        seconds %= 60;
        Component timerText = Component.translatable("hud.noellesroles.stalker.timer",
            String.format("%d:%02d", minutes, seconds));
        int color = stalkerComp.phase3Timer < 600 ? 0xFF0000 : 0xFFAA00;
        context.drawString(textRenderer, timerText, x, y, color);
        y += 12;
      }
      if (stalkerComp.isGazing) {
        Component gazingText = Component.translatable("hud.noellesroles.stalker.gazing", stalkerComp.gazingTargetCount)
            .withStyle(ChatFormatting.YELLOW);
        context.drawString(textRenderer, gazingText, x, y, 0xFFFFFF);
        y += 12;
      }
      if (stalkerComp.isDashOnCooldown()) {
        Component dashText = Component.translatable("hud.noellesroles.stalker.dash_cooldown",
            String.format("%.1f", stalkerComp.getDashCooldownSeconds())).withStyle(ChatFormatting.YELLOW);
        context.drawString(textRenderer, dashText, x, y, 0xFFFFFF);
        y += 12;
      }
      if (stalkerComp.isCharging) {
        float chargeSeconds = stalkerComp.getChargeSeconds();
        float maxSeconds = StalkerPlayerComponent.MAX_CHARGE_TIME / 20.0f;
        Component chargeText = Component.translatable("hud.noellesroles.stalker.charging",
            String.format("%.1f", chargeSeconds), String.format("%.1f", maxSeconds));
        int chargeColor = chargeSeconds >= 1.0f ? 0x00FF00 : 0xFFFF00;
        context.drawString(textRenderer, chargeText, x, y, chargeColor);
      }
      if (stalkerComp.isDashing) {
        Component dashText = Component.translatable("hud.noellesroles.stalker.dashing")
            .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
        context.drawString(textRenderer, dashText, x, y, 0xFFFFFF);
      }
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.MA_CHEN_XU_ID, (context, tickCounter) -> {
      var client = Minecraft.getInstance();
      if (client.player == null || client.screen != null)
        return;
      MaChenXuPlayerComponent component = MaChenXuPlayerComponent.KEY.getNullable(client.player);
      if (component == null || !GameUtils.isPlayerAliveAndSurvival(client.player) || component.stage <= 0)
        return;
      Font textRenderer = client.font;
      int screenHeight = context.guiHeight();
      int screenWidth = context.guiWidth();

      int nextThreshold = switch (component.stage) {
        case 1 -> component.STAGE_2_THRESHOLD;
        case 2 -> component.STAGE_3_THRESHOLD;
        case 3 -> component.STAGE_4_THRESHOLD;
        default -> -1;
      };
      Component phaseText = Component.translatable("hud.noellesroles.ma_chen_xu.phase",
          Component.translatable("hud.noellesroles.ma_chen_xu.phase" + component.stage));
      Component subPhaseText = nextThreshold > 0
          ? Component.translatable("hud.noellesroles.ma_chen_xu.evolution_progress", component.totalSanLoss, nextThreshold)
          : Component.translatable("hud.noellesroles.ma_chen_xu.total_san_loss", component.totalSanLoss);
      Component selNameText = Component.translatable("message.noellesroles.ma_chen_xu.now_sel_skill",
          component.getSelectedArtName().copy().withColor(TrainHudChrome.STATE_FROZEN));
      Component cdText = component.getNowCooldownText();
      Component inputTip = Component.translatable("message.noellesroles.ma_chen_xu.input_tip",
          NoellesrolesClient.nextAbilityBind.getTranslatedKeyMessage(),
          NoellesrolesClient.abilityBind.getTranslatedKeyMessage());
      boolean skillBanned = client.player.hasEffect(ModEffects.SKILL_BANED);

      int slotSize = 18, slotGap = 3, iconOff = 1;
      int slotsTotalW = MaChenXuPlayerComponent.ART_ORDER.length * slotSize
          + (MaChenXuPlayerComponent.ART_ORDER.length - 1) * slotGap;
      int maxLeftW = Math.max(106, screenWidth / 2 - 98);
      int contentW = Math.max(slotsTotalW, Math.max(
          Math.max(textRenderer.width(phaseText), textRenderer.width(subPhaseText)),
          Math.max(textRenderer.width(selNameText), textRenderer.width(inputTip))));
      if (cdText != null) {
        contentW = Math.max(contentW, textRenderer.width(cdText));
      }
      int padX = 5, padY = 4;
      int panelW = Math.min(maxLeftW, Math.max(102, contentW + padX * 2));
      int contentH = 11 + (nextThreshold > 0 ? (11 + 5 + 4) : 11) + (slotSize + 4)
          + (!component.minorTricks.isEmpty() ? 15 : 0)
          + 11 + (cdText != null ? 11 : 0) + 11
          + (skillBanned ? 11 : 0)
          + (component.otherworldActive ? (11 + 5 + 3) : (component.turbidRainActive ? 11 : 0));
      int panelH = padY * 2 + contentH;
      int panelX = 6;
      int bottomLimit = io.wifi.starrailexpress.client.StatusEffectRenderer.resolveBottomLeftTopY(screenHeight);
      int panelY = Math.max(36, bottomLimit - panelH);

      TrainHudChrome.drawChamferPlaque(
          context, panelX, panelY, panelW, panelH,
          TrainHudChrome.activeSurfaceTop(),
          TrainHudChrome.activeSurfaceBottom(),
          TrainHudChrome.activeBrassDim(),
          TrainHudChrome.activeBrass());

      int x = panelX + padX;
      int innerW = panelW - padX * 2;
      int y = panelY + padY;
      int roleCol = io.wifi.starrailexpress.client.gui.NocturnalUiMotion.liftColorHsl(
          ModRoles.MA_CHEN_XU.color(), 0.68f, 0.36f, 0.86f);

      TrainHudChrome.drawSafeString(context, textRenderer, phaseText, x, y, roleCol, true);
      y += 11;
      if (nextThreshold > 0) {
        TrainHudChrome.drawSafeString(context, textRenderer, subPhaseText, x, y, TrainHudChrome.activeBrassHi(), true);
        y += 11;
        float pct = Math.max(0f, Math.min(1f, (float) component.totalSanLoss / nextThreshold));
        int barW = Math.min(innerW, 92), barH = 4;
        int fillColor = pct >= 0.85f ? TrainHudChrome.STATE_DANGER : pct >= 0.5f ? roleCol : 0xFF9C72F0;
        context.fill(x - 1, y - 1, x + barW + 1, y + barH + 1, TrainHudChrome.activeBrassDark());
        context.fill(x, y, x + barW, y + barH, TrainHudChrome.GROOVE_BG);
        if (pct > 0f) {
          context.fill(x, y, x + Math.round(barW * pct), y + barH, fillColor);
        }
        y += barH + 5;
      } else {
        TrainHudChrome.drawSafeString(context, textRenderer, subPhaseText, x, y, TrainHudChrome.STATE_DANGER_TEXT, true);
        y += 11;
      }

      String selectedArt = component.getSelectedArtId();
      for (int i = 0; i < MaChenXuPlayerComponent.ART_ORDER.length; i++) {
        String art = MaChenXuPlayerComponent.ART_ORDER[i];
        int sx = x + i * (slotSize + slotGap);
        int sy = y;
        boolean unlocked = component.ghostSkills.contains(art);
        boolean selected = art.equals(selectedArt);
        int cd = component.getArtCooldown(art);
        context.fill(sx, sy, sx + slotSize, sy + slotSize, TrainHudChrome.SLOT_WELL_TOP);
        int slotBorder = selected ? TrainHudChrome.activeSelectionBrassHi() : TrainHudChrome.activeBrassDark();
        context.fill(sx - 1, sy - 1, sx + slotSize + 1, sy, slotBorder);
        context.fill(sx - 1, sy + slotSize, sx + slotSize + 1, sy + slotSize + 1, slotBorder);
        context.fill(sx - 1, sy, sx, sy + slotSize, slotBorder);
        context.fill(sx + slotSize, sy, sx + slotSize + 1, sy + slotSize, slotBorder);

        net.minecraft.world.item.ItemStack icon = switch (art) {
          case "veil" -> net.minecraft.world.item.Items.INK_SAC.getDefaultInstance();
          case "effigy" -> net.minecraft.world.item.Items.ARMOR_STAND.getDefaultInstance();
          case "wail" -> net.minecraft.world.item.Items.GOAT_HORN.getDefaultInstance();
          case "seize" -> net.minecraft.world.item.Items.FISHING_ROD.getDefaultInstance();
          default -> net.minecraft.world.item.Items.SOUL_SAND.getDefaultInstance();
        };
        if (!unlocked) {
          context.setColor(0.3f, 0.3f, 0.3f, 1f);
          context.renderFakeItem(icon, sx + iconOff, sy + iconOff);
          context.setColor(1f, 1f, 1f, 1f);
          context.fill(sx, sy, sx + slotSize, sy + slotSize, 0xA8060A14);
          TrainHudChrome.drawSafeString(context, textRenderer, "×", sx + 6, sy + 5, TrainHudChrome.TEXT_MUTED, false);
        } else if (cd > 0) {
          context.setColor(0.35f, 0.35f, 0.35f, 1f);
          context.renderFakeItem(icon, sx + iconOff, sy + iconOff);
          context.setColor(1f, 1f, 1f, 1f);
          context.fill(sx, sy, sx + slotSize, sy + slotSize, 0x88060A14);
          String cdSec = String.valueOf(cd / 20);
          TrainHudChrome.drawSafeString(context, textRenderer, cdSec,
              sx + (slotSize - textRenderer.width(cdSec)) / 2, sy + 5, TrainHudChrome.STATE_DANGER_TEXT, true);
        } else {
          context.renderFakeItem(icon, sx + iconOff, sy + iconOff);
        }
      }
      y += slotSize + 4;

      if (!component.minorTricks.isEmpty()) {
        int miniSize = 12, miniGap = 2;
        for (int i = 0; i < component.minorTricks.size(); i++) {
          String mt = component.minorTricks.get(i);
          int msx = x + i * (miniSize + miniGap);
          int msy = y;
          int mcd = component.getArtCooldown(mt);
          context.fill(msx, msy, msx + miniSize, msy + miniSize, TrainHudChrome.SLOT_WELL_TOP);
          net.minecraft.world.item.ItemStack mIcon = switch (mt) {
            case "parasite" -> net.minecraft.world.item.Items.SCULK_VEIN.getDefaultInstance();
            case "push" -> net.minecraft.world.item.Items.WIND_CHARGE.getDefaultInstance();
            case "echo" -> net.minecraft.world.item.Items.ECHO_SHARD.getDefaultInstance();
            default -> net.minecraft.world.item.Items.SOUL_SAND.getDefaultInstance();
          };
          if (mcd > 0) {
            context.setColor(0.4f, 0.4f, 0.4f, 1f);
            context.renderFakeItem(mIcon, msx - 1, msy - 1);
            context.setColor(1f, 1f, 1f, 1f);
            context.fill(msx, msy, msx + miniSize, msy + miniSize, 0x78060A14);
          } else {
            context.renderFakeItem(mIcon, msx - 1, msy - 1);
            context.fill(msx + miniSize - 3, msy + 1, msx + miniSize - 1, msy + 3, TrainHudChrome.STATE_SAFE);
          }
        }
        y += miniSize + 3;
      }

      TrainHudChrome.drawSafeString(context, textRenderer, selNameText, x, y, TrainHudChrome.activeBrassHi(), true);
      y += 11;
      if (cdText != null) {
        TrainHudChrome.drawSafeString(context, textRenderer, cdText, x, y, TrainHudChrome.TEXT_SECONDARY, true);
        y += 11;
      }
      String cleanTip = TrainHudChrome.cleanPlainText(inputTip);
      if (textRenderer.width(cleanTip) > innerW) {
        cleanTip = textRenderer.plainSubstrByWidth(cleanTip, Math.max(24, innerW));
      }
      TrainHudChrome.drawSafeString(context, textRenderer, cleanTip, x, y, TrainHudChrome.TEXT_MUTED, true);
      y += 11;
      if (skillBanned) {
        TrainHudChrome.drawSafeString(context, textRenderer,
            Component.translatable("message.tip.cant_use_skill"), x, y, TrainHudChrome.STATE_DANGER_TEXT, true);
        y += 11;
      }
      if (component.otherworldActive) {
        Component liShiJieText = Component.translatable("hud.noellesroles.ma_chen_xu.li_shi_jie_active",
            component.otherworldDuration / 20);
        TrainHudChrome.drawSafeString(context, textRenderer, liShiJieText, x, y, TrainHudChrome.STATE_DANGER_TEXT, true);
        y += 11;
        int dur = component.stage >= 4 ? MaChenXuPlayerComponent.ULTIMATE_DURATION_STAGE_4
            : MaChenXuPlayerComponent.ULTIMATE_DURATION_STAGE_3;
        float opct = Math.max(0f, Math.min(1f, (float) component.otherworldDuration / dur));
        int barW = Math.min(innerW, 92), barH = 4;
        context.fill(x - 1, y - 1, x + barW + 1, y + barH + 1, TrainHudChrome.activeBrassDark());
        context.fill(x, y, x + barW, y + barH, TrainHudChrome.GROOVE_BG);
        if (opct > 0f) {
          context.fill(x, y, x + Math.round(barW * opct), y + barH, TrainHudChrome.STATE_DANGER);
        }
      } else if (component.turbidRainActive) {
        TrainHudChrome.drawSafeString(context, textRenderer,
            Component.translatable("message.noellesroles.ma_chen_xu.turbid_rain_activated"),
            x, y, TrainHudChrome.STATE_FROZEN, true);
      }

      if (component.permanentShield) {
        String shieldStr = TrainHudChrome.cleanPlainText(
            Component.translatable("message.noellesroles.ma_chen_xu.shield"));
        SKILLS.line(Component.literal(shieldStr), TrainHudChrome.activeBrassHi());
      }
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.GLITCH_ROBOT_ID, (context, tickCounter) -> {
      Minecraft client = Minecraft.getInstance();
      if (client == null || client.player == null)
        return;
      Component text = null;
      int color = 0xFFFFFFFF;
      if (!client.player.getSlot(103).get().is(ModItems.NIGHT_VISION_GLASSES))
        return;
      text = Component.translatable("info.glitch_robot.take_off_glasses.tip", Component.keybind("key.noellesroles.ability"));
      SKILLS.line(text, color);
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.NOISEMAKER_ID, (context, tickCounter) -> {
      Minecraft client = Minecraft.getInstance();
      if (client.player == null)
        return;
      Component text = null;
      int color = 0xFFFFFFFF;
      SREAbilityPlayerComponent abilityComponent = SREAbilityPlayerComponent.KEY.getNullable(client.player);
      if (abilityComponent == null)
        return;
      MobEffectInstance luckEff = client.player.getEffect(MobEffects.LUCK);
      if (luckEff != null) {
        int seconds = luckEff.getDuration() / 20;
        text = Component.translatable("gui.noellesroles.noisemaker.during", seconds);
        color = 0x00fff7;
      } else if (abilityComponent.cooldown > 0) {
        int seconds = (abilityComponent.cooldown + 19) / 20;
        text = Component.translatable("gui.noellesroles.noisemaker.cooldown", seconds);
        color = 0xFF5555;
      } else {
        text = Component.translatable("gui.noellesroles.noisemaker.ready");
        color = 0x55FF55;
      }
      SKILLS.line(text, color);
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.GHOST_ID, (context, tickCounter) -> {
      Minecraft client = Minecraft.getInstance();
      if (client.player == null)
        return;
      Component text = null;
      int color = 0xFFFFFFFF;
      if (client.player.hasEffect(ModEffects.SKILL_BANED))
        return;
      GhostPlayerComponent ghostComponent = GhostPlayerComponent.KEY.getNullable(client.player);
      if (ghostComponent == null)
        return;
      SREAbilityPlayerComponent abilityComponent = SREAbilityPlayerComponent.KEY.getNullable(client.player);
      int cooldownTicks = ghostComponent.cooldown;
      if (abilityComponent != null) {
        cooldownTicks = Math.max(cooldownTicks, abilityComponent.cooldown);
        cooldownTicks = Math.max(cooldownTicks,
            abilityComponent.getSkillState(SRE.id("ghost_invisibility")).cooldown);
      }
      if (!ghostComponent.abilityUnlocked) {
        text = Component.translatable("gui.noellesroles.ghost.locked");
        color = 0xFFFF00;
      } else if (ghostComponent.invisibilityTicks > 0) {
        int seconds = (ghostComponent.invisibilityTicks) / 20;
        text = Component.translatable("gui.noellesroles.ghost.during", seconds);
        color = 0x00fff7;
      } else if (cooldownTicks > 0) {
        int seconds = (cooldownTicks + 19) / 20;
        text = Component.translatable("gui.noellesroles.ghost.cooldown", seconds);
        color = 0xFF5555;
      } else {
        text = Component.translatable("gui.noellesroles.ghost.unlocked");
        color = 0x55FF55;
      }
      SKILLS.line(text, color);
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.SPELLBREAKER_ID, (context, tickCounter) -> {
      Minecraft client = Minecraft.getInstance();
      if (client.player == null)
        return;
      Component text = null;
      int color = 0xFFFFFFFF;
      if (client.player.hasEffect(ModEffects.SKILL_BANED))
        return;
      SREAbilityPlayerComponent spellbreakerPlayerComponent = SREAbilityPlayerComponent.KEY.getNullable(client.player);
      if (spellbreakerPlayerComponent == null)
        return;
      if (!spellbreakerPlayerComponent.canUseAbility()) {
        text = Component.translatable("gui.noellesroles.spellbreaker.locked");
        color = 0xFFFF00;
      } else if (spellbreakerPlayerComponent.cooldown > 0) {
        int seconds = (spellbreakerPlayerComponent.cooldown) / 20;
        text = Component.translatable("gui.noellesroles.spellbreaker.cooldown", seconds);
        color = 0xFF5555;
      } else {
        text = Component.translatable("gui.noellesroles.spellbreaker.unlocked");
        color = 0x55FF55;
      }
      SKILLS.line(text, color);
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.INFECTED_ID, (context, tickCounter) -> {
      Minecraft client = Minecraft.getInstance();
      if (client.player == null) { return; }
      SREAbilityPlayerComponent abilityComponent = SREAbilityPlayerComponent.KEY.getNullable(client.player);
      InfectedPlayerComponent infectedComponent = ModComponents.INFECTED.getNullable(client.player);
      if (abilityComponent == null || infectedComponent == null) { return; }
      Component infectedTimeText;
      int infectedTimeColor;
      boolean isAccelerated = infectedComponent.spreadAccelerated;
      if (isAccelerated) {
        infectedTimeText = Component.translatable("gui.noellesroles.infected.time.unlocked")
            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        infectedTimeColor = 0xFFD700;
      } else {
        infectedTimeText = Component.translatable("gui.noellesroles.infected.time.locked").withStyle(ChatFormatting.GRAY);
        infectedTimeColor = 0x888888;
      }
      SKILLS.line(infectedTimeText, infectedTimeColor);
      if (abilityComponent.maxCharges > 0) {
        Component chargesText = Component.translatable("gui.noellesroles.infected.charges",
            abilityComponent.charges, abilityComponent.maxCharges).withStyle(ChatFormatting.AQUA);
        SKILLS.above(chargesText, 0x55FFFF);
      }
      Component cooldownText;
      int cooldownColor;
      if (abilityComponent.cooldown > 0) {
        int seconds = (abilityComponent.cooldown + 19) / 20;
        cooldownText = Component.translatable("gui.noellesroles.infected.cooldown", seconds).withStyle(ChatFormatting.RED);
        cooldownColor = 0xFF5555;
      } else {
        cooldownText = Component.translatable("gui.noellesroles.infected.ready").withStyle(ChatFormatting.GREEN);
        cooldownColor = 0x55FF55;
      }
      SKILLS.line(cooldownText, cooldownColor);
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.CANDLE_BEARER_ID, (context, tickCounter) -> {
      Minecraft client = Minecraft.getInstance();
      if (client.player == null) { return; }
      CandleBearerPlayerComponent component = CandleBearerPlayerComponent.KEY.getNullable(client.player);
      if (component == null) { return; }
      Component progressText = Component.translatable("gui.noellesroles.candlebearer.progress", component.successfulCandles,
          component.requiredCandles).withStyle(ChatFormatting.GOLD);
      SKILLS.line(progressText, Color.WHITE.getRGB());
      Component chargeText = Component.translatable("gui.noellesroles.candlebearer.charges", component.invisibilityCharges,
          CandleBearerPlayerComponent.MAX_INVISIBILITY_CHARGES).withStyle(ChatFormatting.YELLOW);
      SKILLS.line(chargeText, Color.WHITE.getRGB());
      Component livingCandleText;
      int livingCandleColor;
      if (component.livingCandleCooldownTicks > 0) {
        livingCandleText = Component.translatable("gui.noellesroles.candlebearer.living_cooldown",
            (component.livingCandleCooldownTicks + 19) / 20);
        livingCandleColor = 0xFFAA00;
      } else {
        livingCandleText = Component.translatable("gui.noellesroles.candlebearer.living_ready");
        livingCandleColor = 0x55FF55;
      }
      SKILLS.line(livingCandleText, livingCandleColor);
      Component stateText;
      int stateColor;
      if (component.invisibilityTicks > 0) {
        stateText = Component.translatable("gui.noellesroles.candlebearer.invisible", component.invisibilityTicks / 20);
        stateColor = 0x00fff7;
      } else {
        stateText = Component.translatable("gui.noellesroles.candlebearer.ready",
            NoellesrolesClient.abilityBind.getTranslatedKeyMessage());
        stateColor = 0x55FF55;
      }
      SKILLS.line(stateText, stateColor);
    });
    CommanderHudRender.register();
    ReturnTravelerHudRenderer.registerRendererEvent();
    WayfarerHudRenderer.registerRendererEvent();
    RoleHudRenderCallback.EVENT.register(ModRoles.RECORDER.identifier(), (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client.player == null)
        return;
      var abpc = RecorderPlayerComponent.KEY.getNullable(client.player);
      if (abpc == null)
        return;
      Component text = Component.translatable("hud.noellesroles.recorder.requirement", abpc.requiredCorrectCount)
          .withStyle(ChatFormatting.GOLD);
      Component text2 = Component.translatable("hud.noellesroles.recorder.process",
              abpc.getCorrectGuesses(), abpc.requiredCorrectCount).withStyle(ChatFormatting.YELLOW);
      SKILLS.line(text2, Color.WHITE.getRGB());
      SKILLS.above(text, Color.WHITE.getRGB());
      return;
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.CLOCKMAKER_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client.player == null)
        return;
      var abpc = ClockmakerPlayerComponent.KEY.getNullable(client.player);
      if (abpc == null)
        return;
      Component text = Component.translatable("hud.noellesroles.clockmaker.use",
              NoellesrolesClient.abilityBind.getTranslatedKeyMessage()).withStyle(ChatFormatting.GOLD);
      if (abpc.isUsingSkill) {
        text = Component.translatable("hud.noellesroles.clockmaker.already_using").withStyle(ChatFormatting.DARK_AQUA);
      }
      SKILLS.line(text, Color.WHITE.getRGB());
      return;
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.CLEANER_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client.player == null)
        return;
      var abpc = SREAbilityPlayerComponent.KEY.getNullable(client.player);
      if (abpc == null)
        return;
      if (abpc.cooldown > 0) {
        var text = Component.translatable("hud.cleaner.cooldown", abpc.cooldown / 20).withStyle(ChatFormatting.AQUA);
        SKILLS.line(text, Color.WHITE.getRGB());
      } else {
        var text = Component.translatable("hud.cleaner.ready", NoellesrolesClient.abilityBind.getTranslatedKeyMessage())
            .withStyle(ChatFormatting.AQUA);
        SKILLS.line(text, Color.WHITE.getRGB());
      }
      return;
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.NINJA_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client.player == null)
        return;
      NinjaPlayerComponent ninjaComp = NinjaPlayerComponent.KEY.getNullable(client.player);
      if (ninjaComp == null)
        return;
      Component text = null;
      int color = 0xFFFFFFFF;
      if (ninjaComp.isAbilityActive()) {
        int seconds = (int) Math.ceil(ninjaComp.getDurationSeconds());
        text = Component.translatable("hud.noellesroles.ninja.active", seconds);
        color = 0xFF5555;
      } else if (ninjaComp.isOnCooldown()) {
        int seconds = (int) Math.ceil(ninjaComp.getCooldownSeconds());
        text = Component.translatable("hud.noellesroles.ninja.cooldown", seconds);
        color = 0xFF5555;
      } else {
        text = Component.translatable("hud.noellesroles.ninja.ready");
        color = 0xFF5555;
      }
      SKILLS.line(text, color);
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.JOJO_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client.player == null)
        return;
      var abpc = SREAbilityPlayerComponent.KEY.getNullable(client.player);
      if (abpc == null)
        return;
      if (abpc.cooldown > 0) {
        var text = Component.translatable("hud.jojo.cooldown", abpc.cooldown / 20).withStyle(ChatFormatting.AQUA);
        SKILLS.line(text, Color.WHITE.getRGB());
      } else {
        var THE_WORLD = Component.translatable("hud.noellesroles.jojo.the_world").withStyle(ChatFormatting.GOLD,
            ChatFormatting.BOLD);
        var text = Component.translatable("hud.jojo.ready", NoellesrolesClient.abilityBind.getTranslatedKeyMessage(), THE_WORLD)
            .withStyle(ChatFormatting.GREEN);
        SKILLS.line(text, Color.WHITE.getRGB());
      }
      return;
    });
    RoleHudRenderCallback.EVENT.register(RedHouseRoles.MAID_SAKUYA_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client.player == null)
        return;
      var abpc = SREAbilityPlayerComponent.KEY.getNullable(client.player);
      if (abpc == null)
        return;
      if (abpc.cooldown > 0) {
        var text = Component.translatable("hud.maid_sakuya.cooldown", abpc.cooldown / 20).withStyle(ChatFormatting.AQUA);
        SKILLS.line(text, Color.WHITE.getRGB());
      } else {
        var text = Component.translatable("hud.maid_sakuya.ready", NoellesrolesClient.abilityBind.getTranslatedKeyMessage())
            .withStyle(ChatFormatting.AQUA);
        SKILLS.line(text, Color.WHITE.getRGB());
      }
      return;
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.ATHLETE_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client.player == null)
        return;
      var abpc = AthletePlayerComponent.KEY.getNullable(client.player);
      if (abpc == null)
        return;
      if (abpc.speedTicks > 0) {
        var text = Component.translatable("hud.noellesroles.athlete.active", abpc.speedTicks / 20)
            .withStyle(ChatFormatting.AQUA);
        SKILLS.line(text, Color.WHITE.getRGB());
      } else if (abpc.cooldown > 0) {
        var text = Component.translatable("hud.noellesroles.athlete.cooldown", abpc.cooldown / 20).withStyle(ChatFormatting.RED);
        SKILLS.line(text, Color.WHITE.getRGB());
      } else {
        var text = Component
            .translatable("hud.noellesroles.athlete.ready", NoellesrolesClient.abilityBind.getTranslatedKeyMessage())
            .withStyle(ChatFormatting.GREEN);
        SKILLS.line(text, Color.WHITE.getRGB());
      }
      return;
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.LOCKSMITH_ID, (guiGraphics, deltaTracker) -> {
      Minecraft client = Minecraft.getInstance();
      if (client == null || client.player == null || client.screen != null)
        return;
      if (!GameUtils.isPlayerAliveAndSurvival(client.player))
        return;
      LocksmithInspirationComponent component = ModComponents.LOCKSMITH_INSPIRATION.getNullable(client.player);
      if (component == null)
        return;
      String textStr = TrainHudChrome.cleanPlainText(Component.translatable("hud.noellesroles.locksmith.inspiration",
          component.getInspirationPoints(), LocksmithInspirationComponent.MAX_POINTS));
      SKILLS.line(Component.literal(textStr), TrainHudChrome.activeBrassHi());
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.WATCHER_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client.player == null)
        return;
      int screenHeight = guiGraphics.guiHeight();
      var font = client.font;
      int yOffset = screenHeight - 10 - BOTTOM_RIGHT_HUD_LIFT - font.lineHeight;
      var abpc = SREArmorPlayerComponent.KEY.getNullable(client.player);
      var wtpc = WatcherPlayerComponent.KEY.getNullable(client.player);
      if (wtpc == null)
        return;
      {
        int armor = abpc != null ? abpc.armor : 0;
        var text = Component.translatable("hud.bartender.has_armor", armor).withStyle(ChatFormatting.GOLD);
        guiGraphics.drawString(font, text, 10, yOffset - font.lineHeight - 4, Color.WHITE.getRGB());
      }
      {
        if (wtpc.getCooldown() > 0) {
          var text = Component.translatable("message.noellesroles.watcher.on_cooldown", wtpc.getCooldown() / 20)
              .withStyle(ChatFormatting.AQUA);
          SKILLS.line(text, Color.WHITE.getRGB());
        }
        {
          var text = Component.translatable("hud.noellesroles.watcher.stance_angry", wtpc.getCooldown() / 20)
              .withStyle(ChatFormatting.YELLOW);
          if (wtpc.isInCalmStance()) {
            text = Component.translatable("hud.noellesroles.watcher.stance_calm", wtpc.getCooldown() / 20)
                .withStyle(ChatFormatting.GREEN);
          }
          SKILLS.line(text, Color.WHITE.getRGB());
        }
      }
      return;
    });
    RoleHudRenderCallback.EVENT.register(RedHouseRoles.HOAN_MEIRIN_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client == null || client.player == null || !GameUtils.isPlayerAliveAndSurvival(client.player))
        return;
      int screenHeight = guiGraphics.guiHeight();
      var font = client.font;
      int yOffset = screenHeight - 10 - BOTTOM_RIGHT_HUD_LIFT - font.lineHeight;
      var abpc = RoleData.getNullable(HoanMeirinRoleData.class, client.player);
      if (abpc == null)
        return;
      var shpc = SREArmorPlayerComponent.KEY.getNullable(client.player);
      {
        int armor = shpc != null ? shpc.armor : 0;
        var text = Component.translatable("hud.hoan_meirin.armor", armor).withStyle(ChatFormatting.GOLD);
        guiGraphics.drawString(font, text, 10, yOffset - font.lineHeight - 4, Color.WHITE.getRGB());
      }
      if (abpc.loneyTime > 5 * 20) {
        var text1 = Component.translatable("hud.hoan_meirin.lonely_value",
                Component.literal(String.format("%ds", (60 - abpc.loneyTime / 20))).withStyle(ChatFormatting.RED))
            .withStyle(ChatFormatting.YELLOW);
        SKILLS.line(text1, Color.WHITE.getRGB());
        var text2 = Component.translatable("hud.hoan_meirin.lonely_tip").withStyle(ChatFormatting.GOLD);
        SKILLS.line(text2, Color.WHITE.getRGB());
      }
      if (client.player.hasEffect(MobEffects.LEVITATION)) {
        var text = Component.translatable("hud.hoan_meirin.ready_stop", NoellesrolesClient.abilityBind.getTranslatedKeyMessage())
            .withStyle(ChatFormatting.AQUA);
        SKILLS.line(text, Color.WHITE.getRGB());
      } else if (abpc.cooldown > 0) {
        var text = Component.translatable("hud.hoan_meirin.cooldown", abpc.cooldown / 20).withStyle(ChatFormatting.RED);
        SKILLS.line(text, Color.WHITE.getRGB());
      } else {
        var text = Component.translatable("hud.hoan_meirin.ready", NoellesrolesClient.abilityBind.getTranslatedKeyMessage())
            .withStyle(ChatFormatting.GREEN);
        SKILLS.line(text, Color.WHITE.getRGB());
      }
      return;
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.WIND_YAOSE_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client.player == null)
        return;
      var abpc = SREAbilityPlayerComponent.KEY.getNullable(client.player);
      if (abpc == null)
        return;
      if (abpc.cooldown > 0) {
        var text = Component.translatable("hud.wind_yaose.cooldown", abpc.cooldown / 20).withStyle(ChatFormatting.AQUA);
        SKILLS.line(text, Color.WHITE.getRGB());
      } else {
        var text = Component.translatable("hud.wind_yaose.ready", NoellesrolesClient.abilityBind.getTranslatedKeyMessage())
            .withStyle(ChatFormatting.AQUA);
        SKILLS.line(text, Color.WHITE.getRGB());
      }
      return;
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.JADE_GENERAL_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client.player == null)
        return;
      var ability = SREAbilityPlayerComponent.KEY.getNullable(client.player);
      if (ability == null)
        return;
      if (ability.cooldown > 0) {
        double seconds = ability.cooldown / 20.0;
        var text = Component.translatable("hud.jade_general.cooldown", String.format("%.1f", seconds))
            .withStyle(ChatFormatting.RED);
        SKILLS.line(text, Color.WHITE.getRGB());
      } else {
        var text = Component.translatable("hud.jade_general.ready").withStyle(ChatFormatting.GREEN);
        SKILLS.line(text, Color.WHITE.getRGB());
      }
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.EXAMPLER_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client.player == null)
        return;
      var abpc = SREAbilityPlayerComponent.KEY.getNullable(client.player);
      var psc = SREPlayerShopComponent.KEY.getNullable(client.player);
      if (abpc == null || psc == null)
        return;
      if (abpc.cooldown > 0) {
        var text = Component.translatable("hud.exampler.cooldown", abpc.cooldown / 20).withStyle(ChatFormatting.RED);
        SKILLS.line(text, Color.WHITE.getRGB());
      } else {
        if (psc.balance < 100) {
          var text = Component.translatable("hud.exampler.money").withStyle(ChatFormatting.YELLOW);
          SKILLS.line(text, Color.WHITE.getRGB());
        } else {
          var allneiJuanSkill = Component.translatable("hud.exampler.all_neijuan",
                  NoellesrolesClient.abilityBind.getTranslatedKeyMessage()).withStyle(ChatFormatting.GOLD);
          SKILLS.line(allneiJuanSkill, Color.WHITE.getRGB());
          var text = Component.translatable("hud.exampler.ready").withStyle(ChatFormatting.AQUA);
          SKILLS.line(text, Color.WHITE.getRGB());
        }
      }
      var chargeText = Component.translatable("hud.exampler.charges", abpc.status).withStyle(ChatFormatting.GOLD);
      SKILLS.above(chargeText, Color.WHITE.getRGB());
      return;
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.FORTUNETELLER_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client.player == null || client.level == null)
        return;
      var abpc = SREAbilityPlayerComponent.KEY.getNullable(client.player);
      var fpc = FortunetellerPlayerComponent.KEY.getNullable(client.player);
      if (abpc == null || fpc == null)
        return;
      if (!fpc.protectedPlayers.isEmpty()) {
        for (var po : fpc.protectedPlayers) {
          var pl = client.level.getPlayerByUUID(po.player);
          if (pl == null)
            continue;
          var text = Component.translatable("hud.fortuneteller.protecting_line",
                  Component.literal(pl.getName().getString()).withStyle(ChatFormatting.GREEN),
                  Component.literal((po.time / 20) + "s").withStyle(ChatFormatting.YELLOW)).withStyle(ChatFormatting.GOLD);
          SKILLS.above(text, Color.WHITE.getRGB());
        }
        var text = Component.translatable("hud.fortuneteller.protecting_above").withStyle(ChatFormatting.AQUA);
        SKILLS.line(text, Color.WHITE.getRGB());
      }
      if (abpc.cooldown > 0) {
        var text = Component.translatable("hud.fortuneteller.cooldown", abpc.cooldown / 20).withStyle(ChatFormatting.YELLOW);
        SKILLS.line(text, Color.WHITE.getRGB());
      } else {
        var text = Component.translatable("hud.fortuneteller.ready", NoellesrolesClient.abilityBind.getTranslatedKeyMessage())
            .withStyle(ChatFormatting.YELLOW);
        SKILLS.line(text, Color.WHITE.getRGB());
      }
      return;
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.OLDMAN_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client == null || client.player == null)
        return;
      if (client.player.getVehicle() != null && client.player.getVehicle() instanceof WheelchairEntity) {
        var text = Component.translatable("hud.oldman.get_back", NoellesrolesClient.abilityBind.getTranslatedKeyMessage())
            .withStyle(ChatFormatting.AQUA);
        SKILLS.line(text, Color.WHITE.getRGB());
      }
      return;
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.BARTENDER_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client == null || client.player == null)
        return;
      var comc = SREArmorPlayerComponent.KEY.getNullable(client.player);
      if (comc == null)
        return;
      if (comc.getArmor() <= 0)
        return;
      var text = Component.translatable("hud.bartender.has_armor", comc.getArmor()).withStyle(ChatFormatting.GOLD);
      SKILLS.line(text, Color.WHITE.getRGB());
      return;
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.ATTENDANT_ID, (guiGraphics, deltaTracker) -> {
      Minecraft client = Minecraft.getInstance();
      if (client == null || client.player == null)
        return;
      var comc = SREAbilityPlayerComponent.KEY.getNullable(client.player);
      if (comc == null)
        return;
      var text = Component.literal("");
      if (comc.cooldown <= 0) {
        text.append(Component.translatable("hud.noellesroles.attendant.available",
            Component.keybind("key.noellesroles.ability"), AttendantHandler.ATTENDANT_LIGHT_DISTANCE)
            .withStyle(ChatFormatting.GOLD));
      } else {
        text.append(Component.translatable("hud.noellesroles.attendant.cooldown", (comc.cooldown / 20))
            .withStyle(ChatFormatting.RED));
      }
      SKILLS.line(text, Color.WHITE.getRGB());
      return;
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.THIEF_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client.player == null)
        return;
      var thiefComponent = ThiefPlayerComponent.KEY.getNullable(client.player);
      if (thiefComponent == null)
        return;
      Component progress = Component.translatable("message.thief.honor_cost",
          CoinDisplayApi.getDisplayedBalance(client.player).orElse(0), thiefComponent.honorCost)
          .withStyle(ChatFormatting.GOLD);
      Component modeText;
      if (thiefComponent.currentMode == ThiefPlayerComponent.MODE_STEAL_MONEY) {
        modeText = Component.translatable("hud.thief.mode.money").withStyle(ChatFormatting.GOLD);
      } else if (thiefComponent.currentMode == ThiefPlayerComponent.MODE_STEAL_ITEM) {
        modeText = Component.translatable("hud.thief.mode.item").withStyle(ChatFormatting.AQUA);
      } else { modeText = Component.translatable("hud.thief.mode.sell").withStyle(ChatFormatting.LIGHT_PURPLE); }
      if (client.player.hasEffect(ModEffects.SAFE_TIME)) {
        var cdText = Component.translatable("hud.noellesroles.safe_time", thiefComponent.cooldown / 20)
            .withStyle(ChatFormatting.RED);
        SKILLS.above(cdText, Color.WHITE.getRGB());
      } else if (thiefComponent.cooldown > 0) {
        var cdText = Component.translatable("hud.thief.cooldown", thiefComponent.cooldown / 20).withStyle(ChatFormatting.RED);
        SKILLS.above(cdText, Color.WHITE.getRGB());
      } else {
        var readyText = Component.translatable("hud.thief.ready", NoellesrolesClient.abilityBind.getTranslatedKeyMessage())
            .withStyle(ChatFormatting.GREEN);
        SKILLS.above(readyText, Color.WHITE.getRGB());
      }
      var modeInfo = Component.translatable("hud.thief.current_mode").withStyle(ChatFormatting.WHITE);
      SKILLS.above(modeInfo.copy().append(modeText), Color.WHITE.getRGB());
      var toggleText = Component.translatable("hud.thief.toggle_mode",
              NoellesrolesClient.nextAbilityBind.getTranslatedKeyMessage()).withStyle(ChatFormatting.GRAY);
      SKILLS.above(toggleText, Color.WHITE.getRGB());
      SKILLS.above(progress, Color.WHITE.getRGB());
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.MERCENARY_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client == null || client.player == null || SREClient.gameComponent == null) { return; }
      if (!SREClient.gameComponent.isRole(client.player, ModRoles.MERCENARY)) { return; }
      var mercenary = MercenaryPlayerComponent.KEY.getNullable(client.player);
      if (mercenary == null) { return; }
      var armorComp = SREArmorPlayerComponent.KEY.getNullable(client.player);
      int armor = armorComp != null ? armorComp.getArmor() : 0;
      var armorText = Component.translatable("hud.mercenary.shields", armor).withStyle(ChatFormatting.AQUA);
      SKILLS.above(armorText, Color.WHITE.getRGB());
      Component progress = Component.translatable("hud.mercenary.progress", mercenary.contractKillCount,
          mercenary.requiredContractKills).withStyle(ChatFormatting.GOLD);
      SKILLS.above(progress, Color.WHITE.getRGB());
      if (mercenary.contractActive && mercenary.contractTargetUuid != null) {
        UUID targetUuid = mercenary.contractTargetUuid;
        var target = client.level == null ? null : client.level.getPlayerByUUID(targetUuid);
        var targetLabel = Component.translatable("hud.mercenary.target", mercenary.contractTargetName)
            .withStyle(ChatFormatting.RED);
        SKILLS.above(targetLabel, Color.WHITE.getRGB(),
            target instanceof net.minecraft.client.player.AbstractClientPlayer clientTarget ? clientTarget.getSkin().texture() : null);
      } else {
        Component idle = Component.translatable("hud.mercenary.idle").withStyle(ChatFormatting.GREEN);
        SKILLS.above(idle, Color.WHITE.getRGB());
      }
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.BLOOD_FEUDIST_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client == null || client.player == null)
        return;
      BloodFeudistPlayerComponent bfComponent = ModComponents.BLOOD_FEUDIST.getNullable(client.player);
      if (bfComponent == null)
        return;
      var killText = Component.translatable("hud.blood_feudist.accidental_kills", bfComponent.getAccidentalKillCount())
          .withStyle(ChatFormatting.RED);
      SKILLS.above(killText, Color.WHITE.getRGB());
      if (bfComponent.hasSpeed1() || bfComponent.hasSpeed2()) {
        Component speedLabel = bfComponent.hasSpeed2() ? Component.translatable("hud.blood_feudist.speed2")
            : Component.translatable("hud.blood_feudist.speed1");
        Component speedStatus = bfComponent.isSpeedEnabled()
            ? Component.translatable("hud.blood_feudist.enabled").withStyle(ChatFormatting.GREEN)
            : Component.translatable("hud.blood_feudist.disabled").withStyle(ChatFormatting.GRAY);
        Component speedText = Component.literal("").append(speedLabel).append(speedStatus);
        SKILLS.above(speedText, Color.WHITE.getRGB());
      }
      if (bfComponent.hasHaste2()) {
        Component hasteLabel = Component.translatable("hud.blood_feudist.haste2");
        Component hasteStatus = bfComponent.isHasteEnabled()
            ? Component.translatable("hud.blood_feudist.enabled").withStyle(ChatFormatting.GREEN)
            : Component.translatable("hud.blood_feudist.disabled").withStyle(ChatFormatting.GRAY);
        Component hasteText = Component.literal("").append(hasteLabel).append(hasteStatus);
        SKILLS.above(hasteText, Color.WHITE.getRGB());
      }
      var readyText = Component.translatable("hud.blood_feudist.toggle_effects",
              NoellesrolesClient.abilityBind.getTranslatedKeyMessage()).withStyle(ChatFormatting.YELLOW);
      SKILLS.above(readyText, Color.WHITE.getRGB());
    });
    RoleHudRenderCallback.EVENT.register(MountainRoles.NITORI_ID, (guiGraphics, deltaTracker) -> {
      // The standard exchange row already shows its own SkillState cooldown.
      if (RoleSkill.getDefinitions(MountainRoles.NITORI).stream()
          .anyMatch(RoleSkill.Definition::showOnHud)) return;
      var client = Minecraft.getInstance();
      if (client == null || client.player == null)
        return;
      var cca = SREAbilityPlayerComponent.KEY.getNullable(client.player);
      if (cca == null)
        return;
      Component modeText;
      if (cca.getCooldown() > 0) {
        modeText = Component.translatable("message.sre.skill.cooldown", cca.getCooldownStr()).withStyle(ChatFormatting.YELLOW);
      } else {
        modeText = Component.translatable("message.sre.skill.use_tip", abilityBind.getTranslatedKeyMessage(),
                Component.translatable("skill.noellesroles.nitori_exchange").withStyle(ChatFormatting.GREEN))
            .withStyle(ChatFormatting.AQUA);
      }
      SKILLS.above(modeText, Color.WHITE.getRGB());
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.ACCOUNTANT_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client == null || client.player == null)
        return;
      var accountantComponent = AccountantPlayerComponent.KEY.getNullable(client.player);
      if (accountantComponent == null)
        return;
      Component modeText;
      if (accountantComponent.getCurrentMode() == AccountantPlayerComponent.MODE_INCOME) {
        modeText = Component.translatable("hud.accountant.mode.income").withStyle(ChatFormatting.GOLD);
      } else { modeText = Component.translatable("hud.accountant.mode.expense").withStyle(ChatFormatting.AQUA); }
      var modeInfo = Component.translatable("hud.accountant.current_mode").withStyle(ChatFormatting.WHITE);
      SKILLS.above(modeInfo.copy().append(modeText), Color.WHITE.getRGB());
      Component skillText = Component.translatable("hud.accountant.skill_cost", 175).withStyle(ChatFormatting.GOLD);
      SKILLS.above(skillText, Color.WHITE.getRGB());
      int remainingSeconds = accountantComponent.getPassiveIncomeRemainingSeconds();
      Component incomeText = Component.translatable("hud.accountant.passive_income", remainingSeconds)
          .withStyle(ChatFormatting.YELLOW);
      SKILLS.above(incomeText, Color.WHITE.getRGB());
      var toggleText = Component.translatable("hud.accountant.toggle_mode",
              NoellesrolesClient.nextAbilityBind.getTranslatedKeyMessage()).withStyle(ChatFormatting.GRAY);
      SKILLS.above(toggleText, Color.WHITE.getRGB());
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.ALCHEMIST_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client == null)
        return;
      if (client.player == null)
        return;
      if (SREClient.gameComponent == null || !SREClient.gameComponent.isRole(client.player, ModRoles.ALCHEMIST)) { return; }
      var alchemistComponent = AlchemistPlayerComponent.KEY.getNullable(client.player);
      if (alchemistComponent == null)
        return;
      int currentPotionIndex = alchemistComponent.getCurrentPotionIndex();
      Component potionName = Component.translatable("potion.noellesroles."
          + AlchemistPlayerComponent.getPotionKey(currentPotionIndex));
      Component potionLabel = Component.translatable("hud.alchemist.current_potion").withStyle(ChatFormatting.WHITE);
      SKILLS.above(potionLabel.copy().append(potionName), Color.WHITE.getRGB());
      int goldCost = AlchemistPlayerComponent.getPotionCost(currentPotionIndex);
      Component costText = Component.translatable("hud.alchemist.craft_cost", goldCost,
          AlchemistPlayerComponent.MATERIALS_TO_CRAFT).withStyle(ChatFormatting.GOLD);
      SKILLS.above(costText, Color.WHITE.getRGB());
      int craftCount = alchemistComponent.getCurrentPotionCraftCount();
      int maxCraftCount = AlchemistPlayerComponent.MAX_CRAFT_COUNT;
      Component countText = Component.translatable("hud.alchemist.craft_count", craftCount, maxCraftCount)
          .withStyle(ChatFormatting.LIGHT_PURPLE);
      SKILLS.above(countText, Color.WHITE.getRGB());
      if (client.player.isShiftKeyDown()) {
        int remainingSeconds = alchemistComponent.getMaterialGatherRemainingSeconds();
        Component gatherText = Component.translatable("hud.alchemist.gather_countdown", remainingSeconds)
            .withStyle(ChatFormatting.YELLOW);
        SKILLS.above(gatherText, Color.WHITE.getRGB());
      }
      var toggleText = Component.translatable("hud.alchemist.switch_potion",
              NoellesrolesClient.nextAbilityBind.getTranslatedKeyMessage()).withStyle(ChatFormatting.GRAY);
      SKILLS.above(toggleText, Color.WHITE.getRGB());
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.DIVER_ID, (context, tickCounter) -> {
      var client = Minecraft.getInstance();
      if (client == null || client.player == null || !GameUtils.isPlayerAliveAndSurvival(client.player))
        return;
      var abilityKey = NoellesrolesClient.abilityBind.getTranslatedKeyMessage();
      var tipText = Component.translatable("hud.diver.remove_equipment_tip", abilityKey).withStyle(ChatFormatting.AQUA);
      SKILLS.line(tipText, 0xFFFFFFFF);
    });
    RoleHudRenderCallback.EVENT.register(BounsRoles.CREEPER_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client == null || client.player == null || SREClient.gameComponent == null) { return; }
      if (!SREClient.gameComponent.isRole(client.player, BounsRoles.CREEPER)) { return; }
      var creeperComponent = ModComponents.CREEPER.getNullable(client.player);
      if (creeperComponent == null) { return; }
      if (creeperComponent.ignited) {
        int secondsLeft = creeperComponent.igniteTimeLeft / 20;
        var countdownText = Component.translatable("hud.creeper.countdown", secondsLeft).withStyle(ChatFormatting.RED);
        SKILLS.line(countdownText, Color.WHITE.getRGB());
        var abilityKey = NoellesrolesClient.abilityBind.getTranslatedKeyMessage();
        var instantText = Component.translatable("hud.creeper.instant_detonate", abilityKey).withStyle(ChatFormatting.GOLD);
        SKILLS.line(instantText, Color.WHITE.getRGB());
      } else {
        var abilityKey = NoellesrolesClient.abilityBind.getTranslatedKeyMessage();
        var igniteText = Component.translatable("hud.creeper.ignite", abilityKey).withStyle(ChatFormatting.GREEN);
        SKILLS.line(igniteText, Color.WHITE.getRGB());
      }
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.SHADOW_FALCON_ID, (guiGraphics, deltaTracker) -> {
      var client = Minecraft.getInstance();
      if (client == null || client.player == null || SREClient.gameComponent == null) { return; }
      if (!SREClient.gameComponent.isRole(client.player, ModRoles.SHADOW_FALCON)) { return; }
      var shadowFalconComponent = ShadowFalconPlayerComponent.KEY.getNullable(client.player);
      if (shadowFalconComponent == null) { return; }
      int shieldLayers = shadowFalconComponent.temporaryShield;
      var shieldText = Component.translatable("hud.noellesroles.shadow_falcon.shield", shieldLayers)
          .withStyle(ChatFormatting.AQUA);
      SKILLS.above(shieldText, Color.WHITE.getRGB());
      if (shadowFalconComponent.isPredationActive) {
        int secondsLeft = shadowFalconComponent.skillTicks / 20;
        var activeText = Component.translatable("hud.noellesroles.shadow_falcon.active", secondsLeft)
            .withStyle(ChatFormatting.GOLD);
        SKILLS.above(activeText, Color.WHITE.getRGB());
        if (shadowFalconComponent.temporaryShield > 0) {
          var shieldStatusText = Component.translatable("hud.noellesroles.shadow_falcon.shield_active")
              .withStyle(ChatFormatting.GREEN);
          SKILLS.above(shieldStatusText, Color.WHITE.getRGB());
        }
      } else if (shadowFalconComponent.cooldown > 0) {
        int secondsLeft = shadowFalconComponent.cooldown / 20;
        var cooldownText = Component.translatable("hud.noellesroles.shadow_falcon.cooldown", secondsLeft)
            .withStyle(ChatFormatting.RED);
        SKILLS.above(cooldownText, Color.WHITE.getRGB());
      } else {
        var abilityKey = NoellesrolesClient.abilityBind.getTranslatedKeyMessage();
        var readyText = Component.translatable("hud.noellesroles.shadow_falcon.ready", abilityKey)
            .withStyle(ChatFormatting.GREEN);
        SKILLS.above(readyText, Color.WHITE.getRGB());
      }
    });
    RoleHudRenderCallback.EVENT.register(ModRoles.MORTICIAN_BODYMAKER_ID, (guiGraphics, tickCounter) -> {
      var client = Minecraft.getInstance();
      if (client.player == null)
        return;
      if (!SREClient.isPlayerAliveAndInSurvival())
        return;
      var morticianComponent = ModComponents.MORTICIAN_BODYMAKER.getNullable(client.player);
      if (morticianComponent == null)
        return;
      Component modeLabel = Component.translatable("message.noellesroles.mortician_bodymaker.current_mode");
      Component modeText = switch (morticianComponent.currentMode) {
        case 0 ->
          Component.translatable("hud.noellesroles.mortician_bodymaker.mode.drag").withStyle(ChatFormatting.GOLD);
        case 1 ->
          Component.translatable("hud.noellesroles.mortician_bodymaker.mode.funeral").withStyle(ChatFormatting.RED);
        case 2 ->
          Component.translatable("hud.noellesroles.mortician_bodymaker.mode.clean").withStyle(ChatFormatting.AQUA);
        default -> Component.empty();
      };
      Component fullModeText = modeLabel.copy().append(modeText);
      SKILLS.above(fullModeText, 0xFFFFFF);
      if (morticianComponent.cooldown > 0) {
        int secondsLeft = (morticianComponent.cooldown + 19) / 20;
        var ct = Component.translatable("hud.noellesroles.mortician_bodymaker.skill_cooldown", secondsLeft)
            .withStyle(ChatFormatting.RED);
        SKILLS.above(ct, 0xFFFFFF);
      }
      if (morticianComponent.bodyCreationCooldown > 0) {
        int secondsLeft = (morticianComponent.bodyCreationCooldown + 19) / 20;
        var ct = Component.translatable("hud.noellesroles.mortician_bodymaker.create_cooldown", secondsLeft)
            .withStyle(ChatFormatting.DARK_PURPLE);
        SKILLS.above(ct, 0xFFFFFF);
      }
      if (morticianComponent.draggedBodyUuid != null) {
        var ct = Component.translatable("hud.noellesroles.mortician_bodymaker.dragging").withStyle(ChatFormatting.GRAY);
        SKILLS.above(ct, 0xFFFFFF);
      }
      var toggleText = Component.translatable("hud.mortician_bodymaker.toggle_mode",
              NoellesrolesClient.nextAbilityBind.getTranslatedKeyMessage()).withStyle(ChatFormatting.GRAY);
      SKILLS.above(toggleText, 0xFFFFFF);
    });
  }
}
