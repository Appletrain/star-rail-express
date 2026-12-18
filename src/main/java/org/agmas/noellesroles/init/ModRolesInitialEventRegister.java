// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RolePassive;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.OnRoleSkillUse;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.RicesRoleRhapsody;
import org.agmas.noellesroles.component.InfectedPlayerComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.component.PlayerVolumeComponent;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.game.roles.innocence.accountant.AccountantPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.alchemist.AlchemistPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.attendant.AttendantHandler;
import org.agmas.noellesroles.game.roles.innocence.fortuneteller.FortunetellerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.ghost.GhostPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.monitor.MonitorPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.painter.PainterPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.leather_pig.LeatherPigPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.magician.MagicianPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.salted_fish.SaltedFishPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.return_traveler.ReturnTravelerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.blood_feudist.BloodFeudistPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.dio.DIOPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.executioner.ExecutionerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.MaChenXuPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.manipulator.InControlCCA;
import org.agmas.noellesroles.game.roles.killer.spellbreaker.SpellbreakerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.trapper.TrapperPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.watcher.WatcherPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.wraith_assassin.WraithAssassinPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.candlebearer.CandleBearerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.commander.CommanderHandler;
import org.agmas.noellesroles.game.roles.neutral.mortician.MorticianBodyMakerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.nian_shou.NianShouPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.recorder.RecorderPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.thief.ThiefPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.vulture.VulturePlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.voice_changer.VoiceChangerPlayerComponent;
import org.agmas.noellesroles.game.roles.special.super_loose_end.SuperLooseEndPlayerComponent;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.agmas.noellesroles.role.touhou.THLostForestRoles;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import org.agmas.noellesroles.utils.MCItemsUtils;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.constants.SEItems;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import java.util.UUID;
public class ModRolesInitialEventRegister {
    public static void register() {
        org.agmas.noellesroles.game.roles.killer.undead_lord.UndeadLordHandler.init();
        BloodFeudistPlayerComponent.registerEvents();
        LeatherPigPlayerComponent.registerEvents();
        InControlCCA.registerEvents();
        OnRoleSkillUse.AFTER.register((player, role) -> {
            if (role != null && role.equals(ModRoles.INFECTED)) {
                SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(player);
                if (ability.status == 2) {
                    int acceleratedCooldown = 20 * 10;
                    ability.setSkillCooldown(SRE.id("infected_infect"), acceleratedCooldown);
                    ability.cooldown = acceleratedCooldown;
                    ability.sync();
                }
            } else if (role != null && role.equals(ModRoles.DREAM)) {
                SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(player);
                int cdTicks = getDreamBrewCooldownSeconds() * 20;
                ability.cooldown = cdTicks;
                ability.setSkillCooldown(SRE.id("dream_brew"), cdTicks);
            }
            return true;
        });
        ModdedRoleAssigned.EVENT.register((player, role) -> {
            if (RoleUtils.compareRole(role, ModRoles.CONSPIRATOR)) {
                ModEventsRegister.reJudgeSpectatorsPenalty(player.level());
            }
            if (role.equals(ModRoles.STALKER)) {
                StalkerPlayerComponent stalkerComp = ModComponents.STALKER.get(player);
                if (!stalkerComp.isActiveStalker()) { stalkerComp.clearAll(); }
            } else {
                StalkerPlayerComponent stalkerComp = ModComponents.STALKER.getNullable(player);
                if (stalkerComp != null) { stalkerComp.clearAll(); }
            }
            if (player.getServer() != null) {
                for (ServerPlayer p : player.getServer().getPlayerList().getPlayers()) {
                    if (SREGameWorldComponent.KEY.get(p.level()).isRole(p, ModRoles.RECORDER)) {
                        RecorderPlayerComponent recorder = RecorderPlayerComponent.KEY.getNullable(p);
                        if (recorder != null) {
                            recorder.updateAvailableRoles();
                        }
                    }
                }
            }
            RicesRoleRhapsody.onRoleAssigned(player, role);
            assignRoleSpecifics(player, role);
            SREAbilityPlayerComponent.KEY.get(player).sync();
        });
        ModdedRoleRemoved.EVENT.register((player, role) -> {
            if (RoleUtils.compareRole(role, ModRoles.PHANTOM)) {
                var ability = SREAbilityPlayerComponent.KEY.get(player);
                if (ability.status == 1 && hasPhantomEffect(player, ability)) player.removeEffect(MobEffects.INVISIBILITY);
            }
            if (RoleUtils.compareRole(role, THMiscRoles.SHIKIEIKI)) {
                SREItemUtils.clearItem(player, (stack) -> stack.is(TMMItems.DERRINGER));
            }
        });
    }
    private static NoellesRolesConfig getConfig() {
        return NoellesRolesConfig.HANDLER != null ? NoellesRolesConfig.HANDLER.instance() : null;
    }
    private static int getDreamBrewCooldownSeconds() {
        NoellesRolesConfig cfg = getConfig();
        return cfg != null ? Math.max(0, cfg.dreamBrewCooldownSeconds) : 120;
    }
    private static boolean hasPhantomEffect(Player player, SREAbilityPlayerComponent ability) {
        var effect = player.getEffect(MobEffects.INVISIBILITY);
        // External invisibility can replace the spell while it is active.
        return effect != null && effect.isAmbient() && !effect.isVisible() && effect.getAmplifier() == 0
                && !effect.isInfiniteDuration() && effect.getDuration() <= ability.duration + 1;
    }

    private static void finishPhantom(SREAbilityPlayerComponent ability) {
        ability.duration = 0;
        ability.status = 0;
        ability.cooldown = getPhantomInvisibilityCooldownSeconds() * 20;
        ability.setSkillCooldown(SRE.id("phantom_invisibility"), ability.cooldown);
    }

    private static int getPhantomInvisibilityCooldownSeconds() {
        NoellesRolesConfig cfg = getConfig();
        return cfg != null ? Math.max(0, cfg.phantomInvisibilityCooldown) : 90;
    }
    private static int getPhantomInvisibilityDurationSeconds() {
        NoellesRolesConfig cfg = getConfig();
        return cfg != null ? Math.max(0, cfg.phantomInvisibilityDuration) : 30;
    }
    private static void assignRoleSpecifics(Player player, io.wifi.starrailexpress.api.SRERole role) {
            if (RoleUtils.compareRole(role, THLostForestRoles.KAGUYA) || RoleUtils.compareRole(role, ModRoles.MAGICIAN)) {
                var magicianComponent = MagicianPlayerComponent.KEY.get(player);
                {
                    var psychoComponent = SREPlayerPsychoComponent.KEY.get(player);
                    if (psychoComponent != null) { psychoComponent.init(); }
                    magicianComponent.startDisguiseRandomRole();
                }
                boolean hasCommander = player.getServer().getPlayerList().getPlayers().stream().anyMatch(p -> {
                            SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(p.level());
                            var ro = gw.getRole(p);
                            if (ro != null) { return ro.identifier().equals(ModRoles.COMMANDER_ID); }
                            return false;
                        });
                if (hasCommander) {
                    player.sendSystemMessage(Component.translatable("message.magician.commander_present_joined_channel")
                            .withStyle(ChatFormatting.GOLD));
                }
            }
            if (role.identifier().equals(RedHouseRoles.FURANDORU.identifier())) {
                var tpc = GhostPlayerComponent.KEY.get(player);
                tpc.init();
            }
            if (role.identifier().equals(RedHouseRoles.MAID_SAKUYA.identifier())) {
                SREPlayerShopComponent.KEY.get(player).replaceBalance(100, LedgerCategory.MODIFIER_EFFECT);
            }
            if (role.identifier().equals(ModRoles.JOJO.identifier())) {
                SREPlayerShopComponent.KEY.get(player).replaceBalance(100, LedgerCategory.MODIFIER_EFFECT);
            }
            if (role.identifier().equals(ModRoles.RECORDER.identifier())) {
                var tpc = RecorderPlayerComponent.KEY.get(player);
                tpc.initRecorder();
            }
            if (role.identifier().equals(ModRoles.THIEF.identifier())) {
                int totalPlayers = SREGameWorldComponent.KEY.get(player.level()).getPlayerCount();
                var tpc = ThiefPlayerComponent.KEY.get(player);
                tpc.updateHonorCost(totalPlayers);
            }
            if (role.identifier().equals(ModRoles.WAYFARER.identifier())) {
                MCItemsUtils.clearItem(player);
                RoleUtils.insertStackInFreeSlot(player, ModItems.FAKE_REVOLVER.getDefaultInstance());
                RoleUtils.insertStackInFreeSlot(player, ModItems.FAKE_KNIFE.getDefaultInstance());
                return;
            }
            if (role.identifier().equals(ModRoles.PARTY_KILLER.identifier())) {
                int totalPlayers = SREGameWorldComponent.KEY.get(player.level()).getPlayerCount();
                var partyComponent = org.agmas.noellesroles.game.roles.killer.party.PartyPlayerComponent.KEY.get(player);
                partyComponent.resetThresholdInitialization();
                partyComponent.initThreshold(totalPlayers);
            }
            if (role.identifier().equals(TMMRoles.KILLER.identifier())) {
                if (!SREItemUtils.hasItem(player, TMMItems.KNIFE)) {
                    player.addItem(TMMItems.KNIFE.getDefaultInstance().copy());
                }
                return;
            }
            if (role.identifier().equals(TMMRoles.VIGILANTE.identifier())) {
                if (!SREItemUtils.hasItem(player, TMMItems.REVOLVER)) {
                    player.addItem(TMMItems.REVOLVER.getDefaultInstance().copy());
                }
                return;
            }
            if (role.identifier().equals(ModRoles.ATTENDANT.identifier())) {
                if (player instanceof ServerPlayer sp)
                    SRE.SendRoomInfoToPlayer(sp);
                return;
            }
            if (role.identifier().equals(ModRoles.GUEST_GHOST.identifier())) {
                SREPlayerShopComponent.KEY.get(player).replaceBalance(100, LedgerCategory.MODIFIER_EFFECT);
            }
            NoellesRolesConfig cfg = getConfig();
            if (role.equals(ModRoles.BROADCASTER)) {
                SREPlayerShopComponent playerShopComponent = SREPlayerShopComponent.KEY.get(player);
                playerShopComponent.replaceBalance(200, LedgerCategory.MODIFIER_EFFECT);
                playerShopComponent.sync();
            }
            if (role.equals(ModRoles.EXECUTIONER)) {
                ExecutionerPlayerComponent executionerPlayerComponent = (ExecutionerPlayerComponent) ExecutionerPlayerComponent.KEY
                        .get(player);
                SREPlayerShopComponent playerShopComponent = (SREPlayerShopComponent) SREPlayerShopComponent.KEY.get(player);
                playerShopComponent.replaceBalance(100, LedgerCategory.MODIFIER_EFFECT);
                executionerPlayerComponent.sync();
            }
            if (role.equals(ModRoles.VULTURE)) {
                if (VulturePlayerComponent.KEY.isProvidedBy(player)) {
                    VulturePlayerComponent vulturePlayerComponent = VulturePlayerComponent.KEY.get(player);
                    vulturePlayerComponent.bodiesRequired = Math.max(1, (int) ((player.level().players().size() / 3f)
                            - Math.floor(player.level().players().size() / 6f)));
                    vulturePlayerComponent.sync();
                }
            }
            if (role.equals(ModRoles.PELICAN)) {
                if (PelicanPlayerComponent.KEY.isProvidedBy(player)) {
                    var pelicanComponent = PelicanPlayerComponent.KEY.get(player);
                    int totalPlayers = SREGameWorldComponent.KEY.get(player.level()).getPlayerCount();
                    double percent = cfg != null ? cfg.pelicanEatPercentage : 70.0D;
                    pelicanComponent.requiredEaten = Math.max(1, (int) Math.ceil(totalPlayers * (percent / 100.0D)) - 1);
                    pelicanComponent.sync();
                }
            }
            if (role.equals(ModRoles.INSANE_KILLER)) {
                final var insaneKillerPlayerComponent = InsaneKillerPlayerComponent.KEY.get(player);
                insaneKillerPlayerComponent.sync();
            }
            if (role.equals(ModRoles.RECORDER)) {
                final var recorderPlayerComponent = RecorderPlayerComponent.KEY.get(player);
                recorderPlayerComponent.initializeRoles();
                recorderPlayerComponent.sync();
            }
            if (role.equals(ModRoles.GAMBLER)) {
                org.agmas.noellesroles.game.roles.neutral.gambler.GamblerPlayerComponent gamblerPlayerComponent = org.agmas.noellesroles.game.roles.neutral.gambler.GamblerPlayerComponent.KEY
                        .get(player);
                gamblerPlayerComponent.sync();
            }
            if (role.equals(ModRoles.NOISEMAKER)) {
                org.agmas.noellesroles.game.roles.innocence.noise_maker.NoiseMakerPlayerComponent noiseMakerPlayerComponent = org.agmas.noellesroles.game.roles.innocence.noise_maker.NoiseMakerPlayerComponent.KEY
                        .get(player);
                noiseMakerPlayerComponent.sync();
            }
            if (role.equals(ModRoles.GHOST)) {
                org.agmas.noellesroles.game.roles.innocence.ghost.GhostPlayerComponent ghostPlayerComponent = org.agmas.noellesroles.game.roles.innocence.ghost.GhostPlayerComponent.KEY
                        .get(player);
                ghostPlayerComponent.sync();
            }
            if (role.equals(ModRoles.CANDLE_BEARER)) {
                CandleBearerPlayerComponent candleBearer = CandleBearerPlayerComponent.KEY.get(player);
                RoleUtils.insertStackInFreeSlot(player, Items.CANDLE.getDefaultInstance());
                candleBearer.sync();
            }
            if (role.equals(ModRoles.CAKE_MAKER)) {
                ModComponents.CAKE_MAKER.sync(player);
            }
            if (role.equals(ModRoles.MONITOR)) {
                MonitorPlayerComponent monitorComponent = MonitorPlayerComponent.KEY.get(player);
                monitorComponent.sync();
            }
            if (role.equals(ModRoles.BOMBER)) {
                ModComponents.BOMBER.sync(player);
            }
            if (role.identifier().equals(ModRoles.ELF.identifier())) {
                SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
                shopComponent.replaceBalance(45, LedgerCategory.MODIFIER_EFFECT);
                return;
            }
            if (role.equals(SERoles.ARSONIST)) {
                player.addItem(SEItems.JERRY_CAN.getDefaultInstance().copy());
                player.addItem(SEItems.LIGHTER.getDefaultInstance().copy());
            }
            if (role.equals(ModRoles.PAINTER)) {
                var painterComponent = PainterPlayerComponent.KEY.get(player);
                painterComponent.sync();
            }
            if (role.equals(ModRoles.MORTICIAN_BODYMAKER)) {
                var morticianComponent = MorticianBodyMakerPlayerComponent.KEY.get(player);
                morticianComponent.sync();
            }
            if (role.equals(ModRoles.PHANTOM_MUSICIAN)) {
                var pmComponent = org.agmas.noellesroles.game.roles.neutral.musician_phantom.PhantomMusicianPlayerComponent.KEY
                        .get(player);
                pmComponent.sync();
            }
            if (role.equals(ModRoles.GODFATHER)) {
                if (player instanceof ServerPlayer sp) {
                    for (var p : sp.serverLevel().players()) {
                        if (p != null) { p.playNotifySound(NRSounds.MAFIA, SoundSource.MASTER, 1.0F, 1.0F); }
                    }
                }
            }
    }
    static {
        RoleSkill.register(ModRoles.DOOMED_SINNER, RoleSkill.skill(SRE.id("doomed_sinner_revelation"),
                        "skill.noellesroles.doomed_sinner.revelation", context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) { return false; }
                            ServerPlayer target = context.target() != null
                                    && player.level().getPlayerByUUID(context.target()) instanceof ServerPlayer sp
                                            ? sp
                                            : null;
                            return org.agmas.noellesroles.game.roles.neutral.doomedsinner.DoomedSinnerPlayerComponent
                                    .revealFate(player, target);
                        }).cooldownSeconds(40).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("doomed_sinner_reboot"), "skill.noellesroles.doomed_sinner.reboot", context -> {
                            ServerPlayer player = context.player();
                            if (player.isSpectator()) { return false; }
                            return org.agmas.noellesroles.game.roles.neutral.doomedsinner.DoomedSinnerPlayerComponent
                                    .reboot(player);
                        }).cooldownSeconds(75).shifted(true).showOnHud(true).announceToSelf(true).build());
        RoleSkill.register(ModRoles.INFECTED, RoleSkill.skill(SRE.id("infected_infect"), "skill.noellesroles.infected.infect",
                context -> {
                    ServerPlayer player = context.player();
                    if (!GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
                    UUID targetUuid = context.target();
                    if (targetUuid == null || targetUuid.equals(player.getUUID())) { return false; }
                    Player target = player.level().getPlayerByUUID(targetUuid);
                    if (target == null || target.equals(player)) { return false; }
                    if (!GameUtils.isPlayerAliveAndSurvival(target)) { return false; }
                    if (player.distanceToSqr(target) > 36.0D) { return false; }
                    SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
                    if (gameWorld.isRole(target, ModRoles.INFECTED) || !InfectedPlayerComponent.canDieFromInfection(target)) {
                        return false;
                    }
                    var infection = ModComponents.INFECTED.get(target);
                    if (infection.infectedTicks > 0) { return false; }
                    infection.infect(player);
                    if (infection.infectedTicks <= 0 || !player.getUUID().equals(infection.infector)) { return false; }
                    if (NRSounds.SYRINGE_STAB != null) {
                        player.serverLevel().playSound(null, player.getX(), player.getY(), player.getZ(),
                                NRSounds.SYRINGE_STAB, SoundSource.MASTER, 0.5f, 0.5f);
                    }
                    return true;
                }).cooldownSeconds(80).build());
        RoleSkill.register(ModRoles.PELICAN, RoleSkill.skill(SRE.id("pelican_eat"), "skill.noellesroles.pelican.eat", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    PelicanPlayerComponent comp = PelicanPlayerComponent.KEY.get(player);
                    if (comp == null || context.target() == null)
                        return false;
                    Player candidate = player.level().getPlayerByUUID(context.target());
                    if (!(candidate instanceof ServerPlayer target) || !GameUtils.isPlayerAliveAndSurvival(target)
                            || player.distanceToSqr(target) > 2.15D * 2.15D || !player.hasLineOfSight(target)) {
                        player.displayClientMessage(Component.translatable("message.noellesroles.pelican.no_target")
                                        .withStyle(ChatFormatting.RED), true);
                        return false;
                    }
                    return comp.tryEat(target);
                }).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("pelican_release"), "skill.noellesroles.pelican.release", context -> {
                    PelicanPlayerComponent comp = PelicanPlayerComponent.KEY.get(context.player());
                    return comp != null && comp.releaseLast();
                }).shifted(true).announceToSelf(false).build());
        RoleSkill.register(ModRoles.AMON,
                RoleSkill.skill(SRE.id("amon_plant_seed"), "skill.noellesroles.amon.plant_seed", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    var comp = org.agmas.noellesroles.game.roles.neutral.amon.AmonPlayerComponent.KEY.get(player);
                    if (comp == null)
                        return false;
                    if (!context.skillReady())
                        return false;
                    ServerPlayer target = context.target() == null ? null
                            : (player.level().getPlayerByUUID(context.target()) instanceof ServerPlayer sp ? sp : null);
                    return comp.plantSeed(target);
                }).cooldownSeconds(20).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("amon_usurp"), "skill.noellesroles.amon.usurp", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    var comp = org.agmas.noellesroles.game.roles.neutral.amon.AmonPlayerComponent.KEY.get(player);
                    if (comp == null)
                        return false;
                    if (!comp.isPossessing())
                        return false;
                    return comp.finalizePossession();
                }).shifted(true).announceToSelf(false).build());
        org.agmas.noellesroles.game.roles.killer.warlock.WarlockDomainManager.register();
        RoleSkill.register(ModRoles.WARLOCK,
                RoleSkill.skill(SRE.id("warlock_steal"), "skill.noellesroles.warlock.steal", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    var comp = org.agmas.noellesroles.game.roles.killer.warlock.WarlockPlayerComponent.KEY.get(player);
                    if (comp == null)
                        return false;
                    return comp.trySteal(comp.aimedTarget(player));
                }).cooldownSeconds(18).showOnHud(true).build(),
                RoleSkill.skill(SRE.id("warlock_curse"), "skill.noellesroles.warlock.curse", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    var comp = org.agmas.noellesroles.game.roles.killer.warlock.WarlockPlayerComponent.KEY.get(player);
                    if (comp == null)
                        return false;
                    ServerPlayer target = context.target() != null
                            && player.level().getPlayerByUUID(context.target()) instanceof ServerPlayer sp ? sp : null;
                    return comp.tryCurse(target);
                }).cooldownSeconds(45).showOnHud(true).build());
        RoleSkill.register(ModRoles.DREAM, RoleSkill.skill(SRE.id("dream_brew"), "skill.noellesroles.dream.brew", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    if (!io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvival(player))
                        return false;
                    if (io.wifi.starrailexpress.util.SREItemUtils.hasItem(player, ModItems.DREAM_WINE)) {
                        player.displayClientMessage(net.minecraft.network.chat.Component
                                .translatable("message.noellesroles.dream.brew_already_has")
                                .withStyle(net.minecraft.ChatFormatting.RED), true);
                        return false;
                    }
                    if (!io.wifi.starrailexpress.util.SREItemUtils.insertStackInFreeSlot(player,
                            ModItems.DREAM_WINE.getDefaultInstance())) {
                        player.displayClientMessage(net.minecraft.network.chat.Component
                                .translatable("message.noellesroles.dream.brew_no_space")
                                .withStyle(net.minecraft.ChatFormatting.RED), true);
                        return false;
                    }
                    player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.BREWING_STAND_BREW,
                            net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
                    player.displayClientMessage(net.minecraft.network.chat.Component
                            .translatable("message.noellesroles.dream.brew_done")
                            .withStyle(net.minecraft.ChatFormatting.GREEN), true);
                    return true;
                }).cooldownSeconds(getDreamBrewCooldownSeconds())
                        .showOnHud(true).announceToSelf(true).build());
        RoleSkill.register(ModRoles.YOULU,
                RoleSkill.skill(SRE.id("youlu_freecam"), "skill.noellesroles.youlu.freecam", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    return org.agmas.noellesroles.game.roles.killer.youlu.YouluPlayerComponent.KEY
                            .get(player).useCamSkill(player);
                }).cooldownSeconds(60).showOnHud(true).announceToSelf(true).build());
        RoleSkill.register(ModRoles.DELAYER,
                RoleSkill.skill(SRE.id("delayer_anchor"), "skill.noellesroles.delayer.anchor", context -> {
                    ServerPlayer player = context.player();
                    if (player.isSpectator())
                        return false;
                    if (!GameUtils.isPlayerAliveAndSurvival(player))
                        return false;
                    return ModComponents.DELAYER.get(player).tryBuyAnchor();
                }).cooldownSeconds(120).showOnHud(true).build());
        RoleSkill.registerLegacy(ModRoles.PHANTOM_MUSICIAN, context -> {
            ServerPlayer player = context.player();
            var comp = org.agmas.noellesroles.game.roles.neutral.musician_phantom.PhantomMusicianPlayerComponent.KEY.get(player);
            return comp != null && comp.tryTeleport();
        });
        RoleSkill.register(ModRoles.SEA_KING, RoleSkill.skill(SRE.id("sea_king_aoe"), "skill.noellesroles.sea_king.aoe",
                context -> {
                    ServerPlayer player = context.player();
                    final double radius = 20.0D;
                    final int duration = 5 * 20;
                    int affected = 0;
                    for (var target : player.serverLevel().getEntitiesOfClass(ServerPlayer.class,
                            player.getBoundingBox().inflate(radius),
                            p -> !p.getUUID().equals(player.getUUID()) && GameUtils.isPlayerAliveAndSurvival(p))) {
                        if (player.distanceToSqr(target) > radius * radius) { continue; }
                        if (!(target.isInWater() || target.isUnderWater())) { continue; }
                        target.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, duration, 0, false, true, false));
                        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, duration, 0, false, true, false));
                        target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, duration, 0, false, true, false));
                        target.addEffect(new MobEffectInstance(ModEffects.TURN_BANED, duration, 0, false, true, false));
                        affected++;
                    }
                    player.level().playSound(null, player.blockPosition(),
                            SoundEvents.TRIDENT_RETURN, SoundSource.MASTER, 5.0F, 1.0F);
                    if (affected > 0) {
                        player.displayClientMessage(Component.translatable("message.noellesroles.sea_king.skill_used", affected)
                                        .withStyle(ChatFormatting.AQUA), true);
                    } else {
                        player.displayClientMessage(Component.translatable("message.noellesroles.sea_king.skill_no_target")
                                        .withStyle(ChatFormatting.RED), true);
                    }
                    return true;
                }).cooldownSeconds(60).build());
        RoleSkill.register(ModRoles.CLEANER, RoleSkill.skill(SRE.id("cleaner_cleanup"), "skill.noellesroles.cleaner.cleanup",
                context -> {
                    ServerPlayer player = context.player();
                    var items = player.level().getEntitiesOfClass(ItemEntity.class,
                            player.getBoundingBox().inflate(5.0), (p) -> true);
                    int count = 0;
                    for (var it : items) {
                        it.discard();
                        count++;
                    }
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5F,
                            1.0F + player.level().random.nextFloat() * 0.1F - 0.05F);
                    player.displayClientMessage(Component.translatable("message.noellesroles.cleaner.cleanned", count)
                            .withStyle(ChatFormatting.GOLD), true);
                    return true;
                }).cooldownSeconds(90).build());
        RoleSkill.register(ModRoles.CUCKOO, RoleSkill.skill(SRE.id("cuckoo_place_egg"), "skill.noellesroles.cuckoo.place_egg",
                context -> {
                    ServerPlayer player = context.player();
                    if (!(player instanceof ServerPlayer sp))
                        return false;
                    var comp = org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooPlayerComponent.KEY.get(player);
                    if (comp == null)
                        return false;
                    return comp.placeEgg(sp);
                }).cooldownSeconds(20).build());
        RoleSkill.register(ModRoles.WIND_YAOSE, RoleSkill.skill(SRE.id("wind_yaose_volume"),
                "skill.noellesroles.wind_yaose.volume", context -> {
                    ServerPlayer player = context.player();
                    for (var p : player.level().players()) {
                        if (p.distanceTo(player) <= 30.0) { PlayerVolumeComponent.KEY.get(p).setVolume(600, 0.05f); }
                    }
                    return true;
                }).cooldownSeconds(120).build());
        RoleSkill.register(ModRoles.NOISEMAKER, RoleSkill.skill(SRE.id("noisemaker_ability"),
                "skill.noellesroles.noisemaker.ability", context -> {
                    ServerPlayer player = context.player();
                    var comp = ModComponents.NOISEMAKER.get(player);
                    return comp != null && comp.tryUseAbility();
                }).cooldownSeconds(60).build());
        RoleSkill.register(ModRoles.GHOST, RoleSkill.skill(SRE.id("ghost_invisibility"), "skill.noellesroles.ghost.invisibility",
                context -> {
                    ServerPlayer player = context.player();
                    var comp = org.agmas.noellesroles.game.roles.innocence.ghost.GhostPlayerComponent.KEY.get(player);
                    if (comp == null)
                        return false;
                    if (!comp.abilityUnlocked) {
                        player.displayClientMessage(Component.translatable("message.noellesroles.ghost.not_unlocked")
                                        .withStyle(ChatFormatting.RED), true);
                        return false;
                    }
                    return comp.useAbility();
                }).cooldownSeconds(20).build());
        RoleSkill.register(ModRoles.CANDLE_BEARER, RoleSkill.skill(SRE.id("candlebearer_invisibility"),
                "skill.noellesroles.candlebearer.invisibility", context -> {
                    ServerPlayer player = context.player();
                    var comp = CandleBearerPlayerComponent.KEY.get(player);
                    if (comp == null)
                        return false;
                    return comp.useAbility();
                }).build());
        RoleSkill.register(ModRoles.SPELLBREAKER, RoleSkill.skill(SRE.id("spellbreaker_silence"),
                "skill.noellesroles.spellbreaker.silence", context -> {
                    ServerPlayer player = context.player();
                    return SpellbreakerPlayerComponent.KEY.get(player).useAbility();
                }).cooldownSeconds(130).build());
        RoleSkill.register(ModRoles.ATTENDANT, RoleSkill.skill(SRE.id("attendant_light"), "skill.noellesroles.attendant.light",
                context -> AttendantHandler.tryOpenLight(context.player())).cooldownSeconds(60).build());
        RoleSkill.register(ModRoles.WATCHER, RoleSkill.skill(SRE.id("watcher_stance"), "skill.noellesroles.watcher.stance",
                context -> {
                    ServerPlayer player = context.player();
                    return WatcherPlayerComponent.KEY.get(player).toggleStance();
                }).cooldownSeconds(60).build());
        RoleSkill.register(ModRoles.THIEF, RoleSkill.skill(SRE.id("thief_ability"), "skill.noellesroles.thief.ability",
                        context -> {
                            return ThiefPlayerComponent.KEY.get(context.player()).useAbility();
                        }).build(), RoleSkill.skill(SRE.id("thief_toggle_mode"), "skill.noellesroles.thief.toggle_mode",
                        context -> {
                            ThiefPlayerComponent.KEY.get(context.player()).toggleMode();
                            return true;
                        }).shifted(true).modeSwitch(true).announceToSelf(false).showOnHud(false).build());
        RoleSkill.register(ModRoles.VOICE_CHANGER, RoleSkill.skill(SRE.id("voice_changer_apply"),
                        "skill.noellesroles.voice_changer.apply", context -> {
                            return VoiceChangerPlayerComponent.KEY.get(context.player()).applyVoice();
                        }).cooldownSeconds(60).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("voice_changer_mark"), "skill.noellesroles.voice_changer.mark", context -> {
                            return VoiceChangerPlayerComponent.KEY.get(context.player()).markTarget(context.target());
                        }).shifted(true).cooldownSeconds(20).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("voice_changer_switch"), "skill.noellesroles.voice_changer.switch", context -> {
                            var voice = VoiceChangerPlayerComponent.KEY.get(context.player());
                            return context.player().isShiftKeyDown() ? voice.trySwitchVoiceLevel() : voice.trySwitchVoiceType();
                        }).shifted(true).modeSwitch(true).announceToSelf(false).build());
        RoleSkill.register(ModRoles.ACCOUNTANT, RoleSkill.skill(SRE.id("accountant_ability"),
                        "skill.noellesroles.accountant.ability", context -> {
                            return AccountantPlayerComponent.KEY.get(context.player()).useAbility();
                        }).announceToSelf(false).showOnHud(false).build(), RoleSkill.skill(SRE.id("accountant_toggle_mode"),
                        "skill.noellesroles.accountant.toggle_mode", context -> {
                            return AccountantPlayerComponent.KEY.get(context.player()).tryToggleMode();
                        }).shifted(true).modeSwitch(true).announceToSelf(false).build());
        RoleSkill.register(ModRoles.ALCHEMIST, RoleSkill.skill(SRE.id("alchemist_craft"), "skill.noellesroles.alchemist.craft",
                        context -> {
                            return AlchemistPlayerComponent.KEY.get(context.player()).tryCraftPotion();
                        }).build(), RoleSkill.skill(SRE.id("alchemist_switch_potion"),
                        "skill.noellesroles.alchemist.switch_potion", context -> {
                            return AlchemistPlayerComponent.KEY.get(context.player()).trySwitchPotion();
                        }).shifted(true).modeSwitch(true).announceToSelf(false).showOnHud(false).build());
        RoleSkill.register(ModRoles.BUILDER, RoleSkill.skill(SRE.id("builder_ability"), "skill.noellesroles.builder.ability",
                        context -> {
                            var comp = org.agmas.noellesroles.component.ModComponents.BUILDER.get(context.player());
                            if (comp.isBuildMode()) {
                                return comp.useBuildAbility();
                            } else { return comp.useDemolishAbility(); }
                        }).build(), RoleSkill.skill(SRE.id("builder_toggle_mode"), "skill.noellesroles.builder.toggle_mode",
                        context -> {
                            return ModComponents.BUILDER.get(context.player()).trySwitchMode();
                        }).shifted(true).modeSwitch(true).announceToSelf(false).showOnHud(false).build());
        RoleSkill.register(ModRoles.MORTICIAN_BODYMAKER, RoleSkill.skill(SRE.id("mortician_bodymaker_ability"),
                        "skill.noellesroles.mortician_bodymaker.ability", context -> {
                            return MorticianBodyMakerPlayerComponent.KEY.get(context.player()).useAbility();
                        }).build(), RoleSkill.skill(SRE.id("mortician_bodymaker_toggle_mode"),
                        "skill.noellesroles.mortician_bodymaker.toggle_mode", context -> {
                            return MorticianBodyMakerPlayerComponent.KEY.get(context.player()).tryToggleMode();
                        }).shifted(true).modeSwitch(true).announceToSelf(false).showOnHud(false).build());
        RoleSkill.register(ModRoles.TRAPPER, RoleSkill.skill(SRE.id("trapper_ability"), "skill.noellesroles.trapper.ability",
                        context -> {
                            return TrapperPlayerComponent.KEY.get(context.player()).tryPlaceTrap();
                        }).build(), RoleSkill.skill(SRE.id("trapper_toggle_mode"), "skill.noellesroles.trapper.toggle_mode",
                        context -> {
                            TrapperPlayerComponent.KEY.get(context.player()).switchTrapType();
                            return true;
                        }).shifted(true).modeSwitch(true).announceToSelf(false).showOnHud(false).build());
        RoleSkill.register(ModRoles.IMITATOR, RoleSkill.skill(SRE.id("imitator_ability"), "skill.noellesroles.imitator.ability",
                        context -> {
                            var comp = org.agmas.noellesroles.component.ModComponents.IMITATOR.get(context.player());
                            if (comp.isCopyMode) {
                                if (context.target() != null) {
                                    return comp.tryCopyAbility(context.player(), context.target());
                                }
                                context.player().displayClientMessage(
                                        Component.translatable("message.noellesroles.imitator.copy_mode_hint")
                                                .withStyle(ChatFormatting.YELLOW),
                                        true);
                                return false;
                            }
                            return comp.useActiveAbility(context.player(), context.target());
                        }).build(), RoleSkill.skill(SRE.id("imitator_toggle_slot"), "skill.noellesroles.imitator.toggle_slot",
                        context -> {
                            return ModComponents.IMITATOR.get(context.player()).trySwitchSlot();
                        }).shifted(true).modeSwitch(true).announceToSelf(false).showOnHud(false).build());
        RolePassive.register(ModRoles.PHANTOM, RolePassive.passive(SRE.id("phantom_expiry"),
                "skill.noellesroles.phantom.invisibility", 1, player -> {
                    var ability = SREAbilityPlayerComponent.KEY.get(player);
                    if (ability.status == 1 && (ability.duration == 0 || !hasPhantomEffect(player, ability))) {
                        finishPhantom(ability);
                    }
                }));
        RoleSkill.register(ModRoles.PHANTOM, RoleSkill.skill(SRE.id("phantom_invisibility"),
                "skill.noellesroles.phantom.invisibility", context -> {
                    ServerPlayer player = context.player();
                    var ability = context.abilityCCA();
                    if (ability.status == 1) {
                        if (hasPhantomEffect(player, ability)) player.removeEffect(MobEffects.INVISIBILITY);
                        finishPhantom(ability);
                        player.displayClientMessage(Component.translatable("tip.phantom.exited")
                                .withStyle(ChatFormatting.YELLOW), true);
                        return true;
                    }
                    if (!context.skillReady() || player.hasEffect(MobEffects.INVISIBILITY)) return false;
                    int duration = getPhantomInvisibilityDurationSeconds() * 20;
                    if (duration <= 0 || !player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,
                            duration, 0, true, false, true))) return false;
                    ability.duration = duration;
                    ability.status = 1;
                    return true;
                }).cooldownTicks(getPhantomInvisibilityDurationSeconds() * 20 + 1).toggleable(true).build());
        RoleSkill.register(ModRoles.COMMANDER, RoleSkill.skill(SRE.id("commander_switch_channel"),
                "skill.noellesroles.commander.switch_channel", context -> {
                    return CommanderHandler.trySwitchChannel(context.player());
                }).build());
        RoleSkill.register(ModRoles.BOMBER, RoleSkill.skill(SRE.id("bomber_buy_bomb"), "skill.noellesroles.bomber.buy_bomb",
                context -> {
                    return ModComponents.BOMBER.get(context.player()).tryBuyBomb();
                }).build());
        RoleSkill.register(ModRoles.BLOOD_FEUDIST, RoleSkill.skill(SRE.id("blood_feudist_toggle"),
                "skill.noellesroles.blood_feudist.toggle", context -> {
                    return ModComponents.BLOOD_FEUDIST.get(context.player()).tryToggleEffects();
                }).toggleable(true).build());
        RoleSkill.register(ModRoles.CLOCKMAKER, RoleSkill.skill(SRE.id("clockmaker_use_skill"),
                "skill.noellesroles.clockmaker.use_skill", context -> {
                    return ModComponents.CLOCKMAKER.get(context.player()).useSkill();
                }).build());
        RoleSkill.register(SpecialGameModeRoles.SUPER_LOOSE_END, RoleSkill.skill(SRE.id("super_loose_end_ability"),
                        "skill.noellesroles.super_loose_end.ability", context -> {
                            return SuperLooseEndPlayerComponent.KEY.get(context.player()).tryUseAbility(false);
                        }).build(), RoleSkill.skill(SRE.id("super_loose_end_shift"), "skill.noellesroles.super_loose_end.shift",
                        context -> {
                            return SuperLooseEndPlayerComponent.KEY.get(context.player()).tryUseAbility(true);
                        }).shifted(true).build());
        RoleSkill.register(ModRoles.MA_CHEN_XU,
                RoleSkill.skill(SRE.id("ma_chen_xu_veil"), "hud.noellesroles.ma_chen_xu.skill.veil",
                        context -> MaChenXuPlayerComponent.KEY.get(context.player()).onGhostArt("veil"))
                        .announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("ma_chen_xu_effigy"), "hud.noellesroles.ma_chen_xu.skill.effigy",
                        context -> MaChenXuPlayerComponent.KEY.get(context.player()).onGhostArt("effigy"))
                        .announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("ma_chen_xu_wail"), "hud.noellesroles.ma_chen_xu.skill.wail",
                        context -> MaChenXuPlayerComponent.KEY.get(context.player()).onGhostArt("wail"))
                        .announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("ma_chen_xu_seize"), "hud.noellesroles.ma_chen_xu.skill.seize",
                        context -> MaChenXuPlayerComponent.KEY.get(context.player()).onGhostArt("seize"))
                        .announceToSelf(false).build());
        RoleSkill.register(ModRoles.WRAITH_ASSASSIN,
                RoleSkill.skill(SRE.id("wraith_assault"), "skill.noellesroles.wraith_assassin.assault",
                        context -> WraithAssassinPlayerComponent.KEY.get(context.player()).useAssault(context.player()))
                        .cooldownSeconds(4).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("wraith_wail"), "skill.noellesroles.wraith_assassin.wail",
                        context -> WraithAssassinPlayerComponent.KEY.get(context.player()).useWail(context.player()))
                        .cooldownSeconds(50).showOnHud(true).announceToSelf(false).build(),
                RoleSkill.skill(SRE.id("wraith_manifest"), "skill.noellesroles.wraith_assassin.manifest",
                        context -> WraithAssassinPlayerComponent.KEY.get(context.player()).useManifest(context.player()))
                        .cooldownSeconds(110).showOnHud(true).announceToSelf(false).build());
        RoleSkill.register(ModRoles.SALTED_FISH,
                RoleSkill.skill(SaltedFishPlayerComponent.SKILL_ID, "skill.noellesroles.salted_fish.sunbathe",
                        context -> SaltedFishPlayerComponent.KEY.get(context.player()).useSkill(context.player()))
                        .cooldownTicks(SaltedFishPlayerComponent.COOLDOWN_TICKS)
                        .toggleable(true).showOnHud(true).announceToSelf(false).build());
        RoleSkill.register(ModRoles.RETURN_TRAVELER, RoleSkill.skill(ReturnTravelerPlayerComponent.SKILL_ID,
                        "skill.noellesroles.return_traveler.ability",
                        context -> ReturnTravelerPlayerComponent.KEY.get(context.player()).useAbility())
                        .showOnHud(true).announceToSelf(false).build(), RoleSkill.skill(SRE.id("return_traveler_toggle_mode"),
                        "skill.noellesroles.return_traveler.toggle_mode", context -> {
                            return ReturnTravelerPlayerComponent.KEY.get(context.player()).tryToggleMode();
                        }).shifted(true).modeSwitch(true).announceToSelf(false).build());
        RoleSkill.register(ModRoles.LEATHER_PIG,
                RoleSkill.skill(LeatherPigPlayerComponent.SKILL_ID, "skill.noellesroles.leather_pig.frenzy",
                        context -> LeatherPigPlayerComponent.KEY.get(context.player()).useSkill(context.player()))
                        .cooldownSeconds(LeatherPigPlayerComponent.COOLDOWN_SECONDS)
                        .showOnHud(true).announceToSelf(false).build());
        RoleSkill.register(ModRoles.NIAN_SHOU, RoleSkill.skill(SRE.id("nian_shou_red_packet"),
                "skill.noellesroles.nian_shou.red_packet", context -> {
                    ServerPlayer player = context.player();
                    SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
                    if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isSkillAvailable
                            || !GameUtils.isPlayerAliveAndSurvival(player)) {
                        return false;
                    }
                    UUID targetUuid = context.target();
                    if (targetUuid == null) {
                        player.displayClientMessage(Component.translatable("message.noellesroles.nianshou.no_target")
                                        .withStyle(ChatFormatting.RED), true);
                        return false;
                    }
                    Player target = player.level().getPlayerByUUID(targetUuid);
                    if (!(target instanceof ServerPlayer targetPlayer) || targetPlayer.equals(player)
                            || !GameUtils.isPlayerAliveAndSurvival(targetPlayer)
                            || targetPlayer.level() != player.level()
                            || player.distanceToSqr(targetPlayer) > 36.0D
                            || !player.hasLineOfSight(targetPlayer)) {
                        player.displayClientMessage(Component.translatable("message.noellesroles.nianshou.no_target")
                                        .withStyle(ChatFormatting.RED), true);
                        return false;
                    }
                    NianShouPlayerComponent comp = NianShouPlayerComponent.KEY.getNullable(player);
                    if (comp == null || !comp.tryUseRedPacket()) {
                        player.displayClientMessage(Component.translatable("message.noellesroles.nianshou.no_red_packet")
                                        .withStyle(ChatFormatting.RED), true);
                        return false;
                    }
                    ConfigWorldComponent configWorld = ConfigWorldComponent.KEY.get(targetPlayer.level());
                    configWorld.addRedPacketTimer(targetPlayer.getUUID());
                    player.displayClientMessage(
                            Component.translatable("message.noellesroles.nianshou.red_packet_sent", targetPlayer.getName())
                                    .withStyle(ChatFormatting.GOLD), true);
                    return true;
                }).build());
        RoleSkill.register(ModRoles.FORTUNETELLER, RoleSkill.skill(SRE.id("fortuneteller_protect"),
                "skill.noellesroles.fortuneteller.protect", context -> {
                    ServerPlayer player = context.player();
                    SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
                    if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isSkillAvailable
                            || !GameUtils.isPlayerAliveAndSurvival(player)) {
                        return false;
                    }
                    UUID targetUuid = context.target();
                    if (targetUuid == null)
                        return false;
                    Player target = player.level().getPlayerByUUID(targetUuid);
                    if (!(target instanceof ServerPlayer targetPlayer) || targetPlayer.equals(player)
                            || !GameUtils.isPlayerAliveAndSurvival(targetPlayer)
                            || targetPlayer.level() != player.level()
                            || player.distanceToSqr(targetPlayer) > 36.0D
                            || !player.hasLineOfSight(targetPlayer))
                        return false;
                    return FortunetellerPlayerComponent.KEY.get(player).tryBuyProtection(targetPlayer);
                }).cooldownSeconds(120).build());
        RoleSkill.register(RedHouseRoles.MAID_SAKUYA, RoleSkill.skill(SRE.id("maid_sakuya_timestop"),
                "skill.maid_sakuya.timestop", context -> {
                    ServerPlayer player = context.player();
                    if (player.getCooldowns().isOnCooldown(Items.CLOCK))
                        return false;
                    return TimeStopEffect.tryTriggerStart(player, 20 * 5, Component.translatable("title.maid_sakuya.timestopper")
                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                }).cooldownSeconds(240).build());
        RoleSkill.register(ModRoles.JOJO, RoleSkill.skill(SRE.id("jojo_timestop"), "skill.noellesroles.jojo.timestop",
                context -> {
                    ServerPlayer player = context.player();
                    if (player.getCooldowns().isOnCooldown(Items.CLOCK))
                        return false;
                    return TimeStopEffect.tryTriggerStart(player, 20 * 5,
                            Component.translatable("hud.noellesroles.jojo.the_world")
                                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                }).cooldownSeconds(240).build());
        RoleSkill.register(ModRoles.DIO, RoleSkill.skill(SRE.id("dio_timestop"), "skill.noellesroles.dio.timestop", context -> {
                    return DIOPlayerComponent.KEY.get(context.player()).tryActivateTimeStop();
                }).build());
    }
}
