// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.handler;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.CoinOperationApi;
import io.wifi.starrailexpress.api.CoinOperationApi.Operation;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.TargetSelectionFilter;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMinigameTaskComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.content.item.api.SREItemProperties.TrainWeapon;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnGameTrueStarted;
import io.wifi.starrailexpress.event.OnKillPlayerTriggered;
import io.wifi.starrailexpress.event.OnPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.util.SRENetworkMessageUtils;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.lovers.cca.LoversComponent;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.item.BowenBadgeItem;
import org.agmas.noellesroles.content.item.RopeItem;
import org.agmas.noellesroles.init.FunnyItems;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.touhou.MountainRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.agmas.noellesroles.role.touhou.THLostForestRoles;
import org.agmas.noellesroles.role.touhou.THMagicForestRoles;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import org.agmas.noellesroles.role.touhou.roles.THReimuRole;
import org.agmas.noellesroles.role.touhou.roles.THSuikaRole;
import org.agmas.noellesroles.role.touhou.roles.THUtsuhoRole;
import org.agmas.noellesroles.utils.PlayerAim;
import org.agmas.noellesroles.utils.RoleUtils;
import java.util.concurrent.atomic.AtomicBoolean;
public class TouhouHandlers {
  private static final AtomicBoolean REGISTERED = new AtomicBoolean(false);
  private static final AtomicBoolean INIT_EVENTS_REGISTERED = new AtomicBoolean(false);
  private static final AtomicBoolean EVENTS_REGISTERED = new AtomicBoolean(false);
  private static final AtomicBoolean SKILLS_REGISTERED = new AtomicBoolean(false);
  public static final SparseRoleSlotKey<ReimuFlightComponent> REIMU_FLIGHT_KEY = SparseRoleSlotKey.getOrCreate(
          Noellesroles.id("reimu_flight"), ReimuFlightComponent.class, ReimuFlightComponent::new);
  public static boolean isReimuFlying(Player player) {
    if (player == null || !GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
    SREGameWorldComponent gw = SREGameWorldComponent.KEY.getNullable(player.level());
    if (gw == null || !gw.isRunning() || !gw.isRole(player, THMiscRoles.HAKUREI_REIMU)) { return false; }
    ReimuFlightComponent comp = REIMU_FLIGHT_KEY.getNullable(player);
    if (comp != null && comp.flying) { return true; }
    return player.getAbilities().flying;
  }
  public static class ReimuFlightComponent implements RoleComponent {
    private final Player player;
    public boolean flying = false;
    public ReimuFlightComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer recipient) { return true; }
    @Override public void init() {
      if (this.flying) {
        this.flying = false;
        sync();
      }
      if (player instanceof ServerPlayer sp) {
        THReimuRole.resetFlightAbilities(sp);
      }
    }
    @Override public void clear() { init(); }
    public void sync() {
      if (!player.level().isClientSide) { REIMU_FLIGHT_KEY.sync(player); }
    }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
      tag.putBoolean("flying", this.flying);
    }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
      this.flying = tag.getBoolean("flying");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
  }
  public static void register() {
    if (!REGISTERED.compareAndSet(false, true)) { return; }
    registerSkills();
    registerEvents();
    registerInitEvents();
  }
  public static void registerInitEvents() {
    if (!INIT_EVENTS_REGISTERED.compareAndSet(false, true)) { return; }
    ModdedRoleRemoved.EVENT.register((player, role) -> {
      if (role == null || !(player instanceof ServerPlayer sp)) { return; }
      if (RoleUtils.compareRole(role, THMiscRoles.IBUKI_SUIKA)) {
        THSuikaRole.restore(sp);
      } else if (RoleUtils.compareRole(role, THMiscRoles.HAKUREI_REIMU)) {
        THReimuRole.resetFlightAbilities(sp);
        SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.getNullable(sp);
        if (ability != null && ability.duration > 0) {
          ability.duration = 0;
          ability.sync();
        }
        ReimuFlightComponent comp = REIMU_FLIGHT_KEY.getNullable(sp);
        if (comp != null && comp.flying) {
          comp.flying = false;
          comp.sync();
        }
      }
    });
    ServerTickEvents.END_SERVER_TICK.register(server -> {
      THUtsuhoRole.tickRadiation(server);
      for (ServerPlayer sp : server.getPlayerList().getPlayers()) {
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.getNullable(sp.level());
        boolean isFlyingReimu = gw != null && gw.isRunning()
                && gw.isRole(sp, THMiscRoles.HAKUREI_REIMU)
                && GameUtils.isPlayerAliveAndSurvival(sp)
                && sp.getAbilities().flying;
        if (isFlyingReimu) {
          ReimuFlightComponent comp = REIMU_FLIGHT_KEY.get(sp);
          if (!comp.flying) {
            comp.flying = true;
            comp.sync();
          }
        } else {
          ReimuFlightComponent comp = REIMU_FLIGHT_KEY.getNullable(sp);
          if (comp != null && comp.flying) {
            comp.flying = false;
            comp.sync();
          }
        }
      }
    });
    GameInitializeEvent.EVENT.register((serverLevel, gameWorldComponent, readyPlayerList) -> {
      THUtsuhoRole.clearAllRadiation(serverLevel.getServer());
    });
    OnGameEnd.EVENT.register((serverLevel, gameWorldComponent) -> {
      THUtsuhoRole.clearAllRadiation(serverLevel.getServer());
    });
    OnGameTrueStarted.EVENT.register((serverLevel) -> {
      final var modifierCca = WorldModifierComponent.KEY.get(serverLevel);
      final var gameCca = SREGameWorldComponent.getInstance(serverLevel);
      for (final var player : serverLevel.players()) {
        final var role = RoleUtils.getPlayerRole(player);
        {
          if (RoleUtils.compareRole(role, THLostForestRoles.KAGUYA)) {
            if (modifierCca.isModifier(player, SEModifiers.LOVERS)
                && LoversComponent.KEY.get(player).getLoverAsPlayer() != null) { continue; }
            Player mokou = null;
            for (final Player p : player.level().players()) {
              if (!modifierCca.isModifier(p.getUUID(), SEModifiers.LOVERS)
                  && gameCca.isRole(p.getUUID(), THLostForestRoles.MOKOU)) { mokou = p; }
            }
            if (mokou != null) {
              modifierCca.addModifier(player.getUUID(), SEModifiers.LOVERS, false);
              modifierCca.addModifier(mokou.getUUID(), SEModifiers.LOVERS, false);
              LoversComponent.KEY.get(player).setLoverAndSync(mokou.getUUID());
              LoversComponent.KEY.get(mokou).setLoverAndSync(player.getUUID());
              modifierCca.sync();
            } else {
              SRE.LOGGER.warn("Cannot find mokou for kaguya {}", player.getScoreboardName());
            }
          }
        }
      }
    });
  }
  public static void registerEvents() {
    if (!EVENTS_REGISTERED.compareAndSet(false, true)) { return; }
    MountainRoles.registerDynamicShops();
    OnKillPlayerTriggered.EVENT.register((victim, spawnBody, killer, deathreason, forceKill) -> {
      if (GameConstants.DeathReasons.FALL_DAMAGE.equals(deathreason)) {
        if (RoleUtils.isPlayerTheJob(victim, THMiscRoles.HAKUREI_REIMU)) { return TrueFalseResult.FALSE; }
        if (RoleUtils.isPlayerTheJob(victim, THMagicForestRoles.KIRISAME_MARISA)) { return TrueFalseResult.FALSE; }
      }
      return TrueFalseResult.PASS;
    });
    OnKillPlayerTriggered.EVENT.register((victim, spawnBody, killer, deathReasosn, forceKill) -> {
      if (forceKill || killer == null || deathReasosn == null)
        return TrueFalseResult.PASS;
      if (!RoleUtils.isPlayerTheJob(killer, THMiscRoles.SHIKIEIKI))
        return TrueFalseResult.PASS;
      boolean isGunKill = GameConstants.DeathReasons.DERRINGER.equals(deathReasosn)
          || GameConstants.DeathReasons.REVOLVER.equals(deathReasosn)
          || GameConstants.DeathReasons.GUN_SHOT.equals(deathReasosn)
          || GameConstants.DeathReasons.ZERO_ONE_FIVE.equals(deathReasosn)
          || GameConstants.DeathReasons.SHORT_SHOTGUN.equals(deathReasosn);
      if (isGunKill) {
        if (victim.level().equals(killer.level()) && victim.distanceToSqr(killer) <= 6 * 6) {
          var mainhandItem = victim.getMainHandItem();
          var offhandItem = victim.getOffhandItem();
          if (mainhandItem.getItem() instanceof TrainWeapon || mainhandItem.is(TMMItemTags.GUNS)
              || mainhandItem.is(TMMItemTags.BOWS) || offhandItem.getItem() instanceof TrainWeapon
              || offhandItem.is(TMMItemTags.GUNS) || offhandItem.is(TMMItemTags.BOWS)) { return TrueFalseResult.TRUE; }
        }
        var cca = SREAbilityPlayerComponent.KEY.getNullable(killer);
        if (cca == null || cca.duration <= 0 || cca.targetUUID == null) { return TrueFalseResult.FALSE; }
        if (victim.getUUID().equals(cca.targetUUID)) { return TrueFalseResult.TRUE; }
        return TrueFalseResult.FALSE;
      }
      return TrueFalseResult.PASS;
    });
    OnPlayerDeathWithKiller.EVENT.register((player, killer, deathReason) -> {
      var gameWorldComponent = SREGameWorldComponent.KEY.getNullable(player.level());
      if (gameWorldComponent == null || !gameWorldComponent.isGameRunning(player)) {
        return;
      }
      boolean killerIsAliveKomachi = killer != null
          && gameWorldComponent.isRole(killer, THMiscRoles.KOMACHI)
          && GameUtils.isPlayerAliveAndSurvival(killer);
      boolean hasOtherAliveKomachi = false;
      for (var p : player.level().players()) {
        if (!p.getUUID().equals(player.getUUID())
            && (killer == null || !p.getUUID().equals(killer.getUUID()))
            && gameWorldComponent.isRole(p, THMiscRoles.KOMACHI)
            && GameUtils.isPlayerAliveAndSurvival(p)) {
          hasOtherAliveKomachi = true;
          break;
        }
      }
      if (killerIsAliveKomachi || hasOtherAliveKomachi) {
        var vshop = SREPlayerShopComponent.KEY.get(player);
        int buyCosts = vshop.getTotalCostAndClear();
        if (killerIsAliveKomachi) {
          int totaladd = Math.min(500, buyCosts + vshop.balance / 2);
          if (totaladd > 0) {
            SREPlayerShopComponent.KEY.get(killer).award(totaladd, LedgerCategory.KILL_BOUNTY);
          }
        }
        if (hasOtherAliveKomachi) {
          int totaladd = Math.min(300, (int) ((float) buyCosts * 0.1f));
          if (totaladd > 0) {
            for (var p : player.level().players()) {
              if (!p.getUUID().equals(player.getUUID())
                  && (killer == null || !p.getUUID().equals(killer.getUUID()))
                  && gameWorldComponent.isRole(p, THMiscRoles.KOMACHI)
                  && GameUtils.isPlayerAliveAndSurvival(p)) {
                SREPlayerShopComponent.KEY.get(p).award(totaladd, LedgerCategory.KILL_BOUNTY);
              }
            }
          }
        }
      }
      for (var p : player.level().players()) {
        if (!p.getUUID().equals(player.getUUID())
            && (killer == null || !p.getUUID().equals(killer.getUUID()))) {
          if (gameWorldComponent.isRole(p, THMiscRoles.TENSHI)) {
            if (!GameUtils.isPlayerAliveAndSurvival(p)) {
              continue;
            }
            if (!p.level().equals(player.level())) {
              continue;
            }
            if (p.getCooldowns().isOnCooldown(Items.BARRIER)) {
              continue;
            } else {
              p.getCooldowns().addCooldown(Items.BARRIER, 30 * 20);
              if (p instanceof ServerPlayer sp) {
                var title = Component.translatable("message.tenshi.killer_killed.title")
                        .withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
                var subtitle = Component.translatable("message.tenshi.killer_killed.subtitle", 30);
                SRENetworkMessageUtils.sendCODSubtitleToPlayer(sp, title, subtitle, 100,
                        0xFFFF0000, false, net.exmo.sre.subtitle.SubtitleS2CPayload.POS_CENTER);
                sp.displayClientMessage(title.copy()
                        .append(Component.literal(" - ").withStyle(ChatFormatting.GRAY))
                        .append(subtitle.copy().withStyle(ChatFormatting.YELLOW)), true);
                sp.playNotifySound(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_PLING.value(),
                        net.minecraft.sounds.SoundSource.PLAYERS, 1.0F, 0.7F);
              }
            }
          }
        }
      }
    });
  }
  public static void registerSkills() {
    if (!SKILLS_REGISTERED.compareAndSet(false, true)) { return; }
    RoleSkill.register(THMiscRoles.REIUJI_UTSUHO,
        RoleSkill.skill(SRE.id("utsuho"), "skill.noellesroles.utsuho", THUtsuhoRole::skillHandler)
            .announceToSelf().showOnHud(true).cooldownSeconds(120).build());
    RoleSkill.register(THMiscRoles.IBUKI_SUIKA,
        RoleSkill.skill(SRE.id("suika_big"), "skill.noellesroles.suika.big", THSuikaRole::handleSkillBig).announceToSelf()
            .showOnHud(true).cooldownSeconds(60).build(),
        RoleSkill.skill(SRE.id("suika_small"), "skill.noellesroles.suika.small", THSuikaRole::handleSkillSmall)
            .announceToSelf().cooldownSeconds(60).showOnHud(true).shifted(true).build());
    RoleSkill.register(THMagicForestRoles.KIRISAME_MARISA,
        RoleSkill.skill(SRE.id("marisa_magic"), "skill.noellesroles.marisa_magic", context -> {
          final var player = context.player();
          final var level = player.serverLevel();
          final var gw = SREGameWorldComponent.KEY.getNullable(level);
          if (gw == null || !gw.isRunning() || !GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
          for (var p : level.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(p)) {
              if (!p.getUUID().equals(player.getUUID()) && p.distanceToSqr(player) <= 6 * 6) {
                p.addEffect(ModEffects.of(MobEffects.MOVEMENT_SLOWDOWN, 5 * 20, 1, true, false, true));
                p.setRemainingFireTicks(5 * 20);
              }
            }
          }
          return true;
        }).announceToSelf(true).cooldownSeconds(60).showOnHud(true).shifted(false).build());
    RoleSkill.register(THMiscRoles.HAKUREI_REIMU, RoleSkill.skill(SRE.id("reimu_flying"), "skill.noellesroles.reimu", context -> {
          final var player = context.player();
          final var level = player.serverLevel();
          final var gw = SREGameWorldComponent.KEY.getNullable(level);
          if (gw == null || !gw.isRunning() || !GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
          var abilityCCA = SREAbilityPlayerComponent.KEY.get(player);
          var areas = AreasWorldComponent.KEY.getNullable(level);
          if (areas == null || !areas.areasSettings.canJump) {
            if (!context.skillReady()) {
              abilityCCA.showUnavailableMessage(context.skillId());
              return false;
            }
            player.displayClientMessage(
                Component.translatable("skill.noellesroles.reimu.rush").withStyle(ChatFormatting.RED), true);
            player.addEffect(ModEffects.of(ModEffects.NO_COLLIDE, 20, 0, true, false, false));
            BowenBadgeItem.fowardAndKnockbackPlayerNearby(player.level(), player, 3f);
            return true;
          }
          if (abilityCCA.duration > 0) {
            abilityCCA.duration = 0;
            abilityCCA.sync();
            THReimuRole.stopFlying(player);
            return true;
          }
          if (!context.skillReady()) {
            abilityCCA.showUnavailableMessage(context.skillId());
            return false;
          }
          abilityCCA.duration = THReimuRole.MAX_DURATION;
          abilityCCA.sync();
          THReimuRole.startFlying(player);
          return true;
        }).noAnnouncement().toggleable(true).showOnHud(false).cooldownTicks(THReimuRole.FLY_COOLDOWN).build());
    RoleSkill.register(RedHouseRoles.KOAKUMA, RoleSkill.skill(SRE.id("koakuma"), "skill.noellesroles.koakuma", context -> {
          var targetId = context.target();
          if (targetId == null)
            return false;
          final var player = context.player();
          final var level = player.serverLevel();
          final var gw = SREGameWorldComponent.KEY.getNullable(level);
          if (gw == null || !gw.isRunning() || !GameUtils.isPlayerAliveAndSurvival(player))
            return false;
          final var target = level.getPlayerByUUID(targetId);
          if (target == null || target.equals(player) || !target.level().equals(level)
              || !GameUtils.isPlayerAliveAndSurvival(target) || player.distanceToSqr(target) > 36.0D)
            return false;
          var abilityCCA = SREAbilityPlayerComponent.KEY.get(player);
          abilityCCA.targetUUID = target.getUUID();
          abilityCCA.sync();
          return true;
        }).withTarget().announceToSelf().showOnHud(true).cooldownTicks(20 * 120).build());
    RoleSkill.register(RedHouseRoles.DAIYOUSEI, RoleSkill.skill(SRE.id("daiyouse"), "skill.noellesroles.daiyouse", context -> {
          var targetId = context.target();
          if (targetId == null)
            return false;
          final var player = context.player();
          final var level = player.serverLevel();
          final var gw = SREGameWorldComponent.KEY.getNullable(level);
          if (gw == null || !gw.isRunning() || !GameUtils.isPlayerAliveAndSurvival(player))
            return false;
          final var target = level.getPlayerByUUID(targetId);
          if (target == null || target.equals(player) || !target.level().equals(level)
              || !GameUtils.isPlayerAliveAndSurvival(target) || player.distanceToSqr(target) > 36.0D)
            return false;
          var targetRole = RoleUtils.getPlayerRole(target);
          if (targetRole == null)
            return false;
          {
            var taskcca = SREPlayerTaskComponent.KEY.get(target);
            var moodcca = SREPlayerMoodComponent.KEY.get(target);
            var minigameComponent = SREPlayerMinigameTaskComponent.KEY.get(target);
            if (!taskcca.tasks.isEmpty()) {
              taskcca.tasks.clear();
              taskcca.parallelTaskTypes.clear();
              taskcca.parallelTaskGenerated = false;
              taskcca.nextTaskTimer = 20;
              taskcca.currentTaskAge = 0;
              taskcca.sync();
            } else if (minigameComponent.pendingMinigameTasks > 0) {
              minigameComponent.pendingMinigameTasks = 0;
              minigameComponent.targetMinigameId = null;
              minigameComponent.sync();
            }
            moodcca.addMood(0.4f);
          }
          return true;
        }).withTarget().announceToSelf().showOnHud(true).cooldownTicks(20 * 60).build());
    RoleSkill.register(THMiscRoles.SHIKIEIKI,
        RoleSkill.skill(SRE.id("shikieiki"), "skill.noellesroles.shikieiki.instinct", context -> {
          final int GAP = 15 * 20;
          final int TIME = 60 * 20;
          final int COOLDOWN_TIME = 45 * 20;
          final var player = context.player();
          final var level = player.serverLevel();
          final var gw = SREGameWorldComponent.KEY.getNullable(level);
          if (gw == null || !gw.isRunning() || !GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
          final var cca = SREAbilityPlayerComponent.KEY.get(player);
          if (cca.hasCooldown()) { return false; }
          if (context.target() == null)
            return false;
          final var target = level.getPlayerByUUID(context.target());
          if (target == null || target.equals(player) || !target.level().equals(level)
              || !GameUtils.isPlayerAliveAndSurvival(target))
            return false;
          cca.cooldown = COOLDOWN_TIME;
          var killInfo = GameUtils.getPlayerLastKillInfo(target);
          if (killInfo != null && level.getGameTime() - killInfo.time() <= GAP) {
            player.displayClientMessage(
                Component.translatable("message.shikieiki.skill.success").withStyle(ChatFormatting.GREEN), true);
            cca.targetUUID = target.getUUID();
            cca.duration = TIME;
            cca.sync();
            return true;
          }
          player.displayClientMessage(
              Component.translatable("message.shikieiki.skill.failed").withStyle(ChatFormatting.RED), true);
          cca.sync();
          return true;
        }).noCastCCA(true).announceToSelf(false).build());
    RoleSkill.register(THMiscRoles.KOMACHI_ID,
        RoleSkill.skill(SRE.id("komachi_rush"), "skill.noellesroles.komachi_rush", context -> {
          final var player = context.player();
          final var gw = SREGameWorldComponent.KEY.getNullable(player.serverLevel());
          if (gw == null || !gw.isRunning() || !GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
          player.addEffect(ModEffects.of(ModEffects.NO_COLLIDE, 20, 0, true, false, false));
          BowenBadgeItem.fowardAndKnockbackPlayerNearby(player.level(), player, 2.5f);
          return true;
        }).announceToSelf(true).cooldownSeconds(60).showOnHud(true).shifted(false).build(),
        RoleSkill.skill(SRE.id("komachi_pull"), "skill.noellesroles.komachi_pull", context -> {
          final var player = context.player();
          final var level = player.serverLevel();
          final var gw = SREGameWorldComponent.KEY.getNullable(level);
          if (gw == null || !gw.isRunning() || !GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
          var target = PlayerAim.find(player, 20.0D, 0.5D, candidate -> !candidate.hasEffect(ModEffects.SAFE_TIME)
              && !TargetSelectionFilter.isServerTargetBlocked(player, candidate.getUUID()));
          if (target == null) {
            player.displayClientMessage(
                Component.translatable("item.noellesroles.rope.no_target").withStyle(ChatFormatting.YELLOW), true);
            return false;
          }
          // Prefer an unobstructed spot in front of the caster; when hugging a wall, fall back to the caster's position.
          var forward = Vec3.directionFromRotation(0.0F, player.getYHeadRot());
          for (double distance : new double[]{1.0D, 0.8D, 0.65D}) {
            var destination = player.position().add(forward.scale(distance));
            var box = target.getBoundingBox().move(destination.subtract(target.position()));
            if (!level.getWorldBorder().isWithinBounds(box) || !level.noCollision(target, box)) continue;
            target.setLastHurtByMob(player);
            target.setLastHurtByPlayer(player);
            RopeItem.teleportPlayer(target, destination.x, destination.y, destination.z);
            return true;
          }
          var fallbackPos = player.position();
          var fallbackBox = target.getBoundingBox().move(fallbackPos.subtract(target.position()));
          if (!level.getWorldBorder().isWithinBounds(fallbackBox)) { return false; }
          target.setLastHurtByMob(player);
          target.setLastHurtByPlayer(player);
          RopeItem.teleportPlayer(target, fallbackPos.x, fallbackPos.y, fallbackPos.z);
          return true;
        }).cooldownSeconds(90).announceToSelf(true).showOnHud(true).shifted(true).build());
    RoleSkill.register(MountainRoles.NITORI, RoleSkill.skill(SRE.id("nitori_exchange"), "skill.noellesroles.nitori_exchange",
        context -> {
          if (context.target() == null) { return false; }
          final var player = context.player();
          final var level = player.serverLevel();
          final var gw = SREGameWorldComponent.KEY.getNullable(level);
          if (gw == null || !gw.isRunning() || !GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
          var target = level.getPlayerByUUID(context.target());
          if (target == null || target.equals(player) || !target.level().equals(level)
              || !GameUtils.isPlayerAliveAndSurvival(target) || player.distanceToSqr(target) > 36.0D) {
            player.displayClientMessage(Component.translatable(
                "message.noellesroles.nitori_exchange.failed.no_target"), true);
            return false;
          }
          ItemStack it = player.getMainHandItem();
          if (it == null || it.isEmpty() || isNitoriRestrictedItem(it)) {
            player.displayClientMessage(Component.translatable(
                "message.noellesroles.nitori_exchange.failed.noitem"), true);
            return false;
          }
          if (CoinOperationApi.isBlocked(Operation.FORCED_EXCHANGE, target, player)) return false;
          var targetShop = SREPlayerShopComponent.KEY.get(target);
          var selfShop = SREPlayerShopComponent.KEY.get(player);
          if (targetShop.balance < 200) {
            player.displayClientMessage(Component.translatable(
                "message.noellesroles.nitori_exchange.failed.nomoney"), true);
            return false;
          }
          if (RoleUtils.insertStackInFreeSlot(target, it.copy())) {
            targetShop.award(-200, LedgerCategory.MODIFIER_EFFECT);
            targetShop.sync();
            selfShop.award(200, LedgerCategory.MODIFIER_EFFECT);
            selfShop.sync();
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.displayClientMessage(Component.translatable(
                "message.noellesroles.nitori_exchange.success", it.getDisplayName()), true);
            return true;
          }
          return false;
        }).withTarget().showOnHud(true).announceToSelf(false).cooldownSeconds(30).build());
  }
  private static boolean isNitoriRestrictedItem(ItemStack it) {
    return it.is(TMMItems.LETTER) || it.is(TMMItems.KEY) || it.is(ModItems.BOMB) || it.is(FunnyItems.HOT_POTATO)
        || it.is(ModItems.COURIER_MAIL) || it.is(ModItems.PASSBOOK) || it.is(ModItems.WRITTEN_NOTE)
        || it.is(ModItems.CONSPIRACY_PAGE);
  }
}
