// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.role;
import com.mojang.serialization.Codec;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.*;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.client.gui.RoleAnnouncementTexts;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.FoodDrinkGlowComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.item.StalkerKnifeItem;
import org.agmas.noellesroles.game.roles.innocence.accountant.AccountantPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.adventurer.AdventurerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.adventurer.AdventurerRole;
import org.agmas.noellesroles.game.roles.innocence.alchemist.AlchemistPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.athlete.AthletePlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.avenger.AvengerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.boxer.BoxerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.broadcaster.BroadcasterPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.cake_maker.CakeMakerComponent;
import org.agmas.noellesroles.game.roles.innocence.cake_maker.CakeMakerRole;
import org.agmas.noellesroles.game.roles.innocence.clock_maker.ClockmakerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.detective.AgentPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.driver.DiverPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.fool.TarotAssemblyManager;
import org.agmas.noellesroles.game.roles.innocence.fortuneteller.FortunetellerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.ghost.GhostPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.glitch_robot.GlitchRobotPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.great_detective.GreatDetectivePlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.great_detective.GreatDetectiveRole;
import org.agmas.noellesroles.game.roles.innocence.locksmith_inspiration.LocksmithInspirationComponent;
import org.agmas.noellesroles.game.roles.innocence.magician.MagicianPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.monitor.MonitorPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.mortician.MorticianRole;
import org.agmas.noellesroles.game.roles.innocence.noise_maker.NoiseMakerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.painter.PainterPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.photographer.PhotographerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.psychologist.PsychologistPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.recaller.RecallerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.return_traveler.ReturnTravelerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.salted_fish.SaltedFishPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.super_star.SuperStarPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.veteran.VeteranKnifeHandler;
import org.agmas.noellesroles.game.roles.innocence.voodoo.VoodooPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.bomber.BomberPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.conspirator.ConspiratorPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.executioner.ExecutionerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.ma_chen_xu.MaChenXuPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.manipulator.ManipulatorPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.manipulator.ManipulatorRole;
import org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.ninja.NinjaRole;
import org.agmas.noellesroles.game.roles.killer.nostalgist.NostalgistRole;
import org.agmas.noellesroles.game.roles.killer.spellbreaker.SpellbreakerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.trapper.TrapperPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.undead_lord.UndeadLordRole;
import org.agmas.noellesroles.game.roles.killer.watcher.WatcherRole;
import org.agmas.noellesroles.game.roles.killer.wraith_assassin.WraithAssassinRole;
import org.agmas.noellesroles.game.roles.neutral.admirer.AdmirerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.candlebearer.CandleBearerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.chef.ChefRole;
import org.agmas.noellesroles.game.roles.neutral.doomedsinner.DoomedSinnerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.gambler.GamblerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.gambler.GamblerRole;
import org.agmas.noellesroles.game.roles.neutral.jester.JesterHandler;
import org.agmas.noellesroles.game.roles.neutral.mafia.GodfatherComponent;
import org.agmas.noellesroles.game.roles.neutral.mercenary.MercenaryPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaRole;
import org.agmas.noellesroles.game.roles.neutral.nian_shou.NianShouPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.nian_shou.NianShouRole;
import org.agmas.noellesroles.game.roles.neutral.puppeteer.PuppeteerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.raven.RavenPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.reasoner.ReasonerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.recorder.RecorderPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.thief.ThiefPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.voice_changer.VoiceChangerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.vulture.VulturePlayerComponent;
import org.agmas.noellesroles.game.roles.special.better_vigilante.BetterVigilantePlayerComponent;
import org.agmas.noellesroles.game.roles.vigilante.patroller.PatrollerPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role_data.vigilante.LeonRoleData;
import org.agmas.noellesroles.utils.RandomColorUtil;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import java.awt.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
public class ModRoles {
    @SuppressWarnings("deprecation")
    public static final AttachmentType<String> ENTITY_NOTE_MAKER = AttachmentRegistry.<String>builder().persistent(Codec.STRING)
            .buildAndRegister(Noellesroles.id("entity_note_maker"));
    public static final ResourceLocation MA_CHEN_XU_ID = Noellesroles.id("ma_chen_xu");
    public static ResourceLocation JESTER_ID = Noellesroles.id("jester");
    public static ResourceLocation CONDUCTOR_ID = Noellesroles.id("conductor");
    public static ResourceLocation BARTENDER_ID = Noellesroles.id("bartender");
    public static ResourceLocation NOISEMAKER_ID = Noellesroles.id("noisemaker");
    public static ResourceLocation AWESOME_BINGLUS_ID = Noellesroles.id("awesome_binglus");
    public static ResourceLocation VOODOO_ID = Noellesroles.id("voodoo");
    public static ResourceLocation RECALLER_ID = Noellesroles.id("recaller");
    public static final ResourceLocation BETTER_VIGILANTE_ID = Noellesroles.id("better_vigilante");
    public static ResourceLocation BROADCASTER_ID = Noellesroles.id("broadcaster");
    public static ResourceLocation GHOST_ID = Noellesroles.id("ghost");
    public static ResourceLocation DOCTOR_ID = Noellesroles.id("doctor");
    public static ResourceLocation ATTENDANT_ID = Noellesroles.id("attendant");
    public static ResourceLocation CORONER_ID = Noellesroles.id("coroner");
    public static ResourceLocation PATROLLER_ID = Noellesroles.id("patroller");
    public static final ResourceLocation SHERIFF_ID = Noellesroles.id("sheriff");
    public static final ResourceLocation GHOST_EYE_ID = Noellesroles.id("ghost_eye");
    public static final ResourceLocation LEON_ID = Noellesroles.id("leon");
    public static final ResourceLocation GLITCH_ROBOT_ID = Noellesroles.id("glitch_robot");
    public static final ResourceLocation AVENGER_ID = Noellesroles.id("avenger");
    public static final ResourceLocation PRANKSTER_ID = Noellesroles.id("prankster");
    public static final ResourceLocation ENGINEER_ID = Noellesroles.id("engineer");
    public static final ResourceLocation FIGHTER_ID = Noellesroles.id("fighter");
    public static final ResourceLocation AGENT_ID = Noellesroles.id("agent");
    public static final ResourceLocation ATHLETE_ID = Noellesroles.id("athlete");
    public static final ResourceLocation SUPERSTAR_ID = Noellesroles.id("star");
    public static final ResourceLocation VETERAN_ID = Noellesroles.id("veteran");
    public static final ResourceLocation SINGER_ID = Noellesroles.id("singer");
    public static final ResourceLocation PSYCHOLOGIST_ID = Noellesroles.id("psychologist");
    public static final ResourceLocation PHOTOGRAPHER_ID = Noellesroles.id("photographer");
    public static final ResourceLocation PAINTER_ID = Noellesroles.id("painter");
    public static ResourceLocation ELF_ID = Noellesroles.id("elf");
    public static ResourceLocation WIND_YAOSE_ID = Noellesroles.id("wind_yaose");
    public static ResourceLocation CHEF_ID = Noellesroles.id("chef");
    public static ResourceLocation MAGICIAN_ID = Noellesroles.id("magician");
    public static ResourceLocation CLOCKMAKER_ID = Noellesroles.id("clockmaker");
    public static final ResourceLocation RESCUER_ID = Noellesroles.id("rescuer");
    public static final ResourceLocation FIREFIGHTER_ID = Noellesroles.id("firefighter");
    public static final ResourceLocation ACCOUNTANT_ID = Noellesroles.id("accountant");
    public static final ResourceLocation ALCHEMIST_ID = Noellesroles.id("alchemist");
    public static final ResourceLocation DIVER_ID = Noellesroles.id("diver");
    public static final ResourceLocation SWAST_ID = Noellesroles.id("swast");
    public static final ResourceLocation MARTIAL_ARTS_INSTRUCTOR_ID = Noellesroles.id("martial_arts_instructor");
    public static final ResourceLocation SEA_KING_ID = Noellesroles.id("sea_king");
    public static final ResourceLocation WATER_GHOST_ID = Noellesroles.id("water_ghost");
    public static final ResourceLocation PILOT_ID = Noellesroles.id("pilot");
    public static final ResourceLocation SHADOW_FALCON_ID = Noellesroles.id("shadow_falcon");
    public static final ResourceLocation MEATBALL_ID = Noellesroles.id("meatball");
    public static final ResourceLocation MORTICIAN_ID = Noellesroles.id("mortician");
    public static final ResourceLocation GREAT_DETECTIVE_ID = Noellesroles.id("great_detective");
    public static final ResourceLocation BUILDER_ID = Noellesroles.id("builder");
    public static final ResourceLocation JADE_GENERAL_ID = Noellesroles.id("jade_general");
    public static final ResourceLocation WIZARD_ID = Noellesroles.id("wizard");
    public static final ResourceLocation CAKE_MAKER_ID = Noellesroles.id("cake_maker");
    public static final ResourceLocation ADVENTURER_ID = Noellesroles.id("adventurer");
    public static final ResourceLocation SALTED_FISH_ID = Noellesroles.id("salted_fish");
    public static final ResourceLocation RETURN_TRAVELER_ID = Noellesroles.id("return_traveler");
    public static final ResourceLocation LEATHER_PIG_ID = Noellesroles.id("leather_pig");
    public static final ResourceLocation UNDEAD_LORD_ID = Noellesroles.id("undead_lord");
    public static final ResourceLocation GANGSTERS_ID = Noellesroles.id("gangsters");
    public static final ResourceLocation FITTER_ID = Noellesroles.id("fitter");
    public static ResourceLocation MORPHLING_ID = Noellesroles.id("morphling");
    public static ResourceLocation PARTY_KILLER_ID = Noellesroles.id("party_killer");
    public static ResourceLocation PHANTOM_ID = Noellesroles.id("phantom");
    public static ResourceLocation SWAPPER_ID = Noellesroles.id("swapper");
    public static ResourceLocation EXECUTIONER_ID = Noellesroles.id("executioner");
    public static ResourceLocation SHOOTING_FRENZY_ID = Noellesroles.id("shooting_frenzy");
    public static ResourceLocation GAMBLER_ID = Noellesroles.id("gambler");
    public static ResourceLocation TAMER_ID = Noellesroles.id("tamer");
    public static ResourceLocation HUNTER_ID = Noellesroles.id("hunter");
    public static ResourceLocation POISONER_ID = Noellesroles.id("poisoner");
    public static ResourceLocation SPELLBREAKER_ID = Noellesroles.id("spellbreaker");
    public static ResourceLocation LOCKSMITH_ID = Noellesroles.id("locksmith");
    public static ResourceLocation EXAMPLER_ID = Noellesroles.id("exampler");
    public static final ResourceLocation NINJA_ID = Noellesroles.id("ninja");
    public static ResourceLocation INSANE_KILLER_ID = Noellesroles.id("the_insane_damned_paranoid_killer");
    public static ResourceLocation DELAYER_ID = Noellesroles.id("delayer");
    public static final ResourceLocation CONSPIRATOR_ID = Noellesroles.id("conspirator");
    public static final ResourceLocation CLEANER_ID = Noellesroles.id("cleaner");
    public static final ResourceLocation TRAPPER_ID = Noellesroles.id("trapper");
    public static final ResourceLocation BOMBER_ID = Noellesroles.id("bomber");
    public static final ResourceLocation LOST_KILLER_ID = Noellesroles.id("lost_killer");
    public static final ResourceLocation MANIPULATOR_ID = Noellesroles.id("manipulator");
    public static final ResourceLocation BANDIT_ID = Noellesroles.id("bandit");
    public static final ResourceLocation BLOOD_FEUDIST_ID = Noellesroles.id("blood_feudist");
    public static final ResourceLocation GUEST_GHOST_ID = Noellesroles.id("guest_ghost");
    public static final ResourceLocation SILENCER_ID = Noellesroles.id("silencer");
    public static final ResourceLocation WATCHER_ID = Noellesroles.id("watcher");
    public static final ResourceLocation YOULU_ID = Noellesroles.id("youlu");
    public static final ResourceLocation IMITATOR_ID = Noellesroles.id("imitator");
    public static final ResourceLocation NOSTALGIST_ID = Noellesroles.id("nostalgist");
    public static final ResourceLocation WRAITH_ASSASSIN_ID = Noellesroles.id("wraith_assassin");
    public static final ResourceLocation STALKER_ID = Noellesroles.id("stalker");
    public static final ResourceLocation ADMIRER_ID = Noellesroles.id("admirer");
    public static final ResourceLocation PUPPETEER_ID = Noellesroles.id("puppeteer");
    public static final ResourceLocation MONITOR_ID = Noellesroles.id("monitor");
    public static final ResourceLocation COMMANDER_ID = Noellesroles.id("commander");
    public static final ResourceLocation RECORDER_ID = Noellesroles.id("recorder");
    public static ResourceLocation VULTURE_ID = Noellesroles.id("vulture");
    public static ResourceLocation PELICAN_ID = Noellesroles.id("pelican");
    public static ResourceLocation GODFATHER_ID = Noellesroles.id("godfather");
    public static ResourceLocation MAFIOSO_ID = Noellesroles.id("mafioso");
    public static ResourceLocation JANITOR_ID = Noellesroles.id("janitor");
    public static ResourceLocation NUTRITIONIST_ID = Noellesroles.id("nutritionist");
    public static ResourceLocation PARASOL_ID = Noellesroles.id("parasol");
    public static final ResourceLocation NIAN_SHOU_ID = Noellesroles.id("nianshou");
    public static final ResourceLocation OLDMAN_ID = Noellesroles.id("oldman");
    public static final ResourceLocation THIEF_ID = Noellesroles.id("thief");
    public static final ResourceLocation MERCENARY_ID = Noellesroles.id("mercenary");
    public static final ResourceLocation WARLOCK_ID = Noellesroles.id("warlock");
    public static final ResourceLocation DREAM_ID = Noellesroles.id("dream");
    public static final ResourceLocation EMBALMER_ID = Noellesroles.id("embalmer");
    public static final ResourceLocation SKINCRAWLER_ID = Noellesroles.id("skincrawler");
    public static final ResourceLocation CANDLE_BEARER_ID = Noellesroles.id("candlebearer");
    public static final ResourceLocation RAVEN_ID = Noellesroles.id("raven");
    public static final ResourceLocation REASONER_ID = Noellesroles.id("reasoner");
    public static final ResourceLocation AMON_ID = Noellesroles.id("amon");
    public static final ResourceLocation VOICE_CHANGER_ID = Noellesroles.id("voice_changer");
    public static final ResourceLocation DOOMED_SINNER_ID = Noellesroles.id("doomed_sinner");
    public static final ResourceLocation FORTUNETELLER_ID = Noellesroles.id("fortuneteller");
    public static final ResourceLocation DIVINER_ID = Noellesroles.id("diviner");
    public static final ResourceLocation INFECTED_ID = Noellesroles.id("infected");
    public static final ResourceLocation MORTICIAN_BODYMAKER_ID = Noellesroles.id("mortician_bodymaker");
    public static final ResourceLocation PHANTOM_MUSICIAN_ID = Noellesroles.id("musician_phantom");
    public static final ResourceLocation CUPID_ID = Noellesroles.id("cupid");
    public static final ResourceLocation WAYFARER_ID = Noellesroles.id("wayfarer");
    public static final ResourceLocation DIO_ID = Noellesroles.id("dio");
    public static final ResourceLocation JOJO_ID = Noellesroles.id("jojo");
    public static final ResourceLocation THE_FOOL_ID = Noellesroles.id("the_fool");
    public static final ResourceLocation MONOKUMA_ID = Noellesroles.id("monokuma");
    public static SRERole PILOT = TMMRoles.registerBuiltin(new NormalRole(PILOT_ID, new Color(135, 206, 250).getRGB(), true, false,
            SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setCanSeeCoin(true).setCanBeRandomedByOtherRoles(false).setSpecialMapRole(SRERole.SpecialMapRoleMap.FLY).setDefaultMax(0)
            .setComponentKey(org.agmas.noellesroles.component.ModComponents.PILOT);
    public static SRERole SHADOW_FALCON = TMMRoles.registerBuiltin(new NormalRole(SHADOW_FALCON_ID, new Color(47, 79, 79).getRGB(),
            false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
    )).setCanSeeCoin(true).setCanBeRandomedByOtherRoles(false).setSpecialMapRole(SRERole.SpecialMapRoleMap.FLY).setDefaultMax(1)
            .setComponentKey(org.agmas.noellesroles.component.ModComponents.SHADOW_FALCON);
    public static SRERole MEATBALL = TMMRoles.registerBuiltin(new org.agmas.noellesroles.game.roles.innocence.meatball.MeatballRole(
                    MEATBALL_ID, new Color(205, 133, 63).getRGB(), true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false
            ).addEffect(new MobEffectInstance(ModEffects.MOOD_DRAIN_REDUCTION, 30 * 20, 0, true, false, false
                    )).addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE, 60 * 20, 0, true, false, false
                            ))).setCanSeeCoin(true).setComponentKey(ModComponents.MEATBALL).setDefaultMax(1)
            .setCanBeRandomedByOtherRoles(false).setDefaultEnableChance(2500).setDefaultEnableNeededPlayerCount(12);
    public static SRERole MORTICIAN = TMMRoles.registerBuiltin(new MorticianRole(MORTICIAN_ID, new Color(105, 105, 105).getRGB(),
            true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setCanSeeCoin(true).setComponentKey(ModComponents.MORTICIAN).setDefaultMax(1);
    public static SRERole GREAT_DETECTIVE = TMMRoles.registerBuiltin(new GreatDetectiveRole(GREAT_DETECTIVE_ID,
            new Color(72, 61, 139).getRGB(), true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setComponentKey(GreatDetectivePlayerComponent.KEY).setDefaultMax(1);
    public static SRERole BUILDER = TMMRoles.registerBuiltin(new NormalRole(BUILDER_ID, new Color(205, 133, 63).getRGB(), true,
            false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setCanSeeCoin(true).setComponentKey(ModComponents.BUILDER).setDefaultMax(1)
            .setDefaultEnableChance(7000).setDefaultEnableNeededPlayerCount(12);
    public static SRERole JADE_GENERAL = TMMRoles.registerBuiltin(new EggRole(JADE_GENERAL_ID, new Color(0, 168, 107).getRGB(), true,
            false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setCanSeeCoin(true).setComponentKey(ModComponents.JADE_GENERAL).setDefaultMax(1)
            .setDefaultEnableChance(9000).setDefaultEnableNeededPlayerCount(8);
    public static SRERole WIZARD = TMMRoles.registerBuiltin(new NormalRole(WIZARD_ID, new Color(123, 104, 238).getRGB(), false, true,
            SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
    )).setCanSeeCoin(false).setComponentKey(ModComponents.WIZARD).setCanBeRandomedByOtherRoles(false).setNoCoinSystem(true)
            .setDefaultMax(1).setDefaultEnableChance(2500);
    public static SRERole UNDEAD_LORD = TMMRoles.registerBuiltin(new UndeadLordRole(UNDEAD_LORD_ID, new Color(148, 0, 211).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
            )).setCanSeeCoin(true).setComponentKey(ModComponents.UNDEAD_LORD)
            .setCanBeRandomedByOtherRoles(false).setDefaultMax(1).setDefaultEnableChance(5000)
            .setDefaultEnableNeededPlayerCount(12);
    public static SRERole GUEST_GHOST = TMMRoles.registerBuiltin(new NormalRole(GUEST_GHOST_ID, new Color(175, 245, 130).getRGB(),
            true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), true
    )).setCanSeeCoin(true).setOccupiedRoleCount(2).setVigilanteTeam(true).setCanBeRandomedByOtherRoles(false)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.QIYUCUN).setDefaultMax(0);
    public static SRERole MA_CHEN_XU = TMMRoles.registerBuiltin(new NormalRole(MA_CHEN_XU_ID, new Color(75, 0, 130).getRGB(), false,
            true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
    )).setComponentKey(ModComponents.MA_CHEN_XU).setCanSeeCoin(true).setOccupiedRoleCount(2)
            .setCanBeRandomedByOtherRoles(false).setSpecialMapRole(SRERole.SpecialMapRoleMap.QIYUCUN)
            .setDefaultMax(1).setToggledOnInstinctType(InstinctType.customWithFunction((self, target, selfRole, targetRole) -> {
                        MaChenXuPlayerComponent macComp = MaChenXuPlayerComponent.KEY.get(self);
                        if (macComp != null && macComp.otherworldActive) { return InstinctType.NONE; }
                        return InstinctType.DEFAULT;
                    }));
    public static SRERole DIO = TMMRoles.registerBuiltin(new EggRole(DIO_ID, new Color(255, 215, 0).getRGB(), false, true,
            SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
    )).setCanSeeCoin(true).setComponentKey(ModComponents.DIO).setOccupiedRoleCount(2).setCanSeeBodyDeathReason(true)
            .setCanBeRandomedByOtherRoles(false).setDefaultMax(1);
    public static SRERole JOJO = TMMRoles.registerBuiltin(new EggRole(JOJO_ID, Color.YELLOW.getRGB(), true, false,
            SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setCanSeeCoin(true).setVigilanteTeam(true).setCanBeRandomedByOtherRoles(false).setDefaultMax(0)
            .setCanSetSpawnInfoInConfig(false).setCanPickUpRevolver(true);
    public static SRERole EXAMPLER = TMMRoles.registerBuiltin(new NormalRole(EXAMPLER_ID, new Color(213, 95, 214).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setCanSeeCoin(true).setCanSeeTeammateKillerRole(true)
            .setCanUseInstinctAndNightVision(true).setDefaultMax(1).setDefaultEnableNeededPlayerCount(12)
            .setDefaultEnableChance(400);
    public static SRERole LOCKSMITH = TMMRoles.registerBuiltin(new NormalRole(LOCKSMITH_ID, new Color(100, 200, 200).getRGB(),
                    true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true).setComponentKey(LocksmithInspirationComponent.KEY).setCanSetSpawnInfoInConfig(true)
            .setDefaultMax(0);
    public static SRERole OLDMAN = TMMRoles.registerBuiltin(new ExtraEffectRole(OLDMAN_ID, new Color(112, 146, 190).getRGB(),
                    true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false).addEffect(
                            new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30 * 20, 1, true, false, true
                            ))).setCanSeeCoin(true).setServerGameTickEvent((p, g) -> RoleTickers.oldmanTick(p, g));
    public static SRERole FORTUNETELLER = TMMRoles.registerBuiltin(
            new NormalRole(FORTUNETELLER_ID, new Color(239, 228, 176).getRGB(), true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false)).setComponentKey(FortunetellerPlayerComponent.KEY)
            .setCanSeeCoin(true).setCanSeeTime(false);
    public static SRERole DIVINER = TMMRoles.registerBuiltin(new NormalRole(DIVINER_ID, new Color(148, 0, 211).getRGB(),
                    true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true).setComponentKey(ModComponents.DIVINER).setDefaultMax(1).setDefaultEnableChance(7000);
    public static SRERole SALTED_FISH = TMMRoles.registerBuiltin(new NormalRole(SALTED_FISH_ID, new Color(255, 184, 87).getRGB(),
                    true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false)).setCanSeeCoin(true)
            .setComponentKey(SaltedFishPlayerComponent.KEY).setDefaultMax(1).setDefaultEnableChance(5000);
    public static SRERole RETURN_TRAVELER = TMMRoles.registerBuiltin(
            new EggRole(RETURN_TRAVELER_ID, new Color(120, 200, 180).getRGB(), true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false)).setCanSeeCoin(true)
            .setComponentKey(ReturnTravelerPlayerComponent.KEY).setAutoReset(false).setDefaultMax(1)
            .setDefaultEnableChance(4000);
    public static SRERole LEATHER_PIG = TMMRoles.registerBuiltin(new EggRole(LEATHER_PIG_ID, new Color(255, 158, 170).getRGB(),
                    true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false).setComponentKey(
                            org.agmas.noellesroles.game.roles.innocence.leather_pig.LeatherPigPlayerComponent.KEY))
            .setCanSeeCoin(true).setDefaultMax(1).setDefaultEnableChance(5000).setCanBeRandomedByOtherRoles(false);
    public static final SRERole NINJA = TMMRoles.registerBuiltin(new NinjaRole(NINJA_ID, new Color(44, 44, 44).getRGB(), false, true,
                    SRERole.MoodType.FAKE, Integer.MAX_VALUE, true).setComponentKey(ModComponents.NINJA).setCanSeeCoin(true)
                    .setDefaultMax(1));
    public static SRERole NOSTALGIST = TMMRoles.registerBuiltin(new NostalgistRole(NOSTALGIST_ID, new Color(150, 160, 170).getRGB(),
            false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
    ).addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE, 99999, 0, false, false, false)))
            .setComponentKey(ModComponents.NOSTALGIST).setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false).setDefaultMax(1).setDefaultEnableChance(2500);
    public static SRERole WRAITH_ASSASSIN = TMMRoles.registerBuiltin(new WraithAssassinRole(WRAITH_ASSASSIN_ID,
            new Color(49, 91, 124).getRGB(), false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setComponentKey(ModComponents.WRAITH_ASSASSIN).setCanSeeCoin(true).setCanUseInstinctAndNightVision(true)
            .setCanSeeTeammateKillerRole(true).setCanBeRandomedByOtherRoles(false).setDefaultMax(1).setDefaultEnableChance(2500)
            .setDefaultEnableNeededPlayerCount(12);
    public static SRERole DELAYER = TMMRoles.registerBuiltin(new NormalRole(DELAYER_ID, new Color(100, 100, 200).getRGB(), false,
            true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
    )).setComponentKey(ModComponents.DELAYER).setCanSeeCoin(true).setDefaultMax(1).setDefaultEnableChance(8000);
    public static SRERole ELF = TMMRoles.registerBuiltin(new NormalRole(ELF_ID, new Color(106, 255, 179).getRGB(),
                    true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setVigilanteTeam(true).setCanSeeCoin(true).setCanPickUpRevolver(false).setCanAutoAddMoney(true)
            .setSpecialVigilante(true).setDefaultMax(1).setDefaultEnableChance(7000).setRefreshableSpecialVigilante(1000, true)
            .setCanKillWithBowAndCrossbow(true);
    public static final ResourceLocation GUARD_ID = Noellesroles.id("guard");
    public static SRERole GUARD = TMMRoles.registerBuiltin(new NormalRole(GUARD_ID, new Color(170, 170, 170).getRGB(),
            true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false) {
        @Override public java.util.function.Predicate<net.minecraft.world.item.Item> cantPickupItem(
                net.minecraft.world.entity.player.Player player) {
            return item -> {
                if (item == io.wifi.starrailexpress.index.TMMItems.REVOLVER
                        || item == org.agmas.noellesroles.init.ModItems.PATROLLER_REVOLVER) {
                    if (player.getMainHandItem().is(org.agmas.noellesroles.init.ModItems.BATON))
                        return true;
                    if (player.getOffhandItem().is(org.agmas.noellesroles.init.ModItems.BATON))
                        return true;
                    for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                        if (player.getInventory().getItem(i).is(org.agmas.noellesroles.init.ModItems.BATON))
                            return true;
                    }
                    return false;
                }
                return false;
            };
        }
    }).setCanSeeCoin(true).setCanPickUpRevolver(true).setCanAutoAddMoney(false).setVigilanteTeam(true).setDefaultMax(1)
            .setCanSetSpawnInfoInConfig(false);
    public static SRERole SHERIFF = TMMRoles.registerBuiltin(
            new NormalRole(SHERIFF_ID, 0x1B8AE5, true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false) {
                @Override public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer,
                        ResourceLocation deathReason, boolean forceDeath) {
                    dropUnearnedRevolverOnDeath(victim, this);
                    super.onDeath(victim, spawnBody, killer, deathReason, forceDeath);
                }
            }).setVigilanteTeam(true).setCanPickUpRevolver(true).setCanAutoAddMoney(true)
            .setTaskReward(2, 1, io.wifi.starrailexpress.index.TMMItems.REVOLVER.getDefaultInstance())
            .setTaskRewardMessage("message.noellesroles.sheriff.revolver_received");
    public static SRERole GHOST_EYE = TMMRoles.registerBuiltin(new EggRole(GHOST_EYE_ID, new Color(132, 196, 200).getRGB(),
                    true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false) {
                @Override public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer,
                        ResourceLocation deathReason, boolean forceDeath) {
                    dropUnearnedRevolverOnDeath(victim, this);
                    super.onDeath(victim, spawnBody, killer, deathReason, forceDeath);
                }
            }).setVigilanteTeam(true).setCanPickUpRevolver(true).setCanAutoAddMoney(true)
            .setComponentKey(ModComponents.GHOST_EYE).setSpecialVigilante(true).setDefaultMax(1).setDefaultEnableChance(5000)
            .setDefaultEnableNeededPlayerCount(8)
            .setTaskReward(2, 1, io.wifi.starrailexpress.index.TMMItems.REVOLVER.getDefaultInstance())
            .setTaskRewardMessage("message.noellesroles.ghost_eye.revolver_received");
    private static void dropUnearnedRevolverOnDeath(Player victim, SRERole role) {
        if (!(victim instanceof ServerPlayer sp))
            return;
        if (role.hasReceivedTaskReward(sp.getUUID()))
            return;
        if (sp.getOffhandItem().is(io.wifi.starrailexpress.index.TMMItems.REVOLVER))
            return;
        for (ItemStack stack : sp.getInventory().items) {
            if (stack.is(io.wifi.starrailexpress.index.TMMItems.REVOLVER))
                return;
        }
        sp.drop(io.wifi.starrailexpress.index.TMMItems.REVOLVER.getDefaultInstance().copy(), false);
    }
    public static SRERole WIND_YAOSE = TMMRoles.registerBuiltin(
            new ExtraEffectRole(WIND_YAOSE_ID, new Color(127, 231, 255).getRGB(), false, false, SRERole.MoodType.FAKE,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false).addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30 * 20,
                                    1, true, false, true
                            ))).setCanSeeCoin(true).setCanPickUpRevolver(false).setNeutrals(true)
            .setCanUseInstinctAndNightVision(true).setNeutralForKiller(true)
            .setToggledOnInstinctType(InstinctType.OBSERVER_ROLE_COLOR);
    public static SRERole CHEF = TMMRoles.registerBuiltin(new ChefRole(CHEF_ID, new Color(229, 255, 0).getRGB(),
                    true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeCoin(true).setCanPickUpRevolver(true).setComponentKey(FoodDrinkGlowComponent.KEY)
            .setTaskReward(1, -1, ModItems.FOOD_STUFF.getDefaultInstance()).setTaskRewardSilent(true);
    public static SRERole CAKE_MAKER = TMMRoles.registerBuiltin(
            new CakeMakerRole(CAKE_MAKER_ID, new Color(244, 173, 193).getRGB(), true, false,
                    SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setComponentKey(CakeMakerComponent.KEY).setCanSeeCoin(true).setCanPickUpRevolver(true)
            .setDefaultEnableNeededPlayerCount(8);
    public static SRERole ADVENTURER = TMMRoles.registerBuiltin(
            new AdventurerRole(ADVENTURER_ID, new Color(34, 139, 34).getRGB(), true, false,
                    SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, false))
            .setCanSeeCoin(true).setCanPickUpRevolver(true).setCanJumpManhole(true).setCanAcrossFog(true)
            .setComponentKey(AdventurerPlayerComponent.KEY).setDefaultEnableNeededPlayerCount(6)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.TRAP).setDefaultMax(1).setCanBeRandomedByOtherRoles(false)
            .setEnvironmentalImmunity(true);
    public static SRERole WAYFARER = TMMRoles.registerBuiltin(new NormalRole(WAYFARER_ID, new Color(255, 54, 105).getRGB(),
                    false, false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, false))
            .setCanSeeCoin(true).setNeutrals(true).setCanPickUpRevolver(false)
            .setComponentKey(ModComponents.WAYFARER).setCanUseInstinctAndNightVision(false).setCanSeeBodyDeathReason(true)
            .setDefaultEnableChance(2500).setDefaultEnableNeededPlayerCount(10);
    public static final ResourceLocation CUCKOO_ID = Noellesroles.id("cuckoo");
    public static SRERole CUCKOO = TMMRoles.registerBuiltin(new NormalRole(CUCKOO_ID, new Color(200, 170, 60).getRGB(),
                    false, false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setCanSeeCoin(true).setComponentKey(ModComponents.CUCKOO).setCanBeRandomedByOtherRoles(false)
            .setCanUseInstinctAndNightVision(true).setNeutrals(true).setDefaultMax(1).setDefaultEnableChance(4500);
    public static SRERole JESTER = TMMRoles.registerBuiltin(new NormalRole(JESTER_ID, new Color(186, 85, 211).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true) {
                @Override public ResourceLocation getPsychoSkin(Player player, boolean isSlim) {
                    return SRE.id("textures/entity/custom_psycho/jester.png");
                };
                @Override public boolean hasCustomPsychoSkin() { return true; }
            }).setNeutralForKiller(true).setCanSeeTeammateKillerRole(false).setCanUseInstinctAndNightVision(true)
            .setPassiveIncome(true).setServerGameTickEvent((sp, cca) -> JesterHandler.handler(sp, cca)).setDefaultMax(1)
            .setToggledOnInstinctType(InstinctType.OBSERVER_ROLE_COLOR);
    public static SRERole CONDUCTOR = TMMRoles.registerBuiltin(new NormalRole(CONDUCTOR_ID, new Color(184, 134, 11).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false)).setDefaultMax(1);
    public static SRERole BARTENDER = TMMRoles.registerBuiltin(new NormalRole(BARTENDER_ID, new Color(217, 241, 240).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setComponentKey(FoodDrinkGlowComponent.KEY).setDefaultMax(1);
    public static SRERole NOISEMAKER = TMMRoles.registerBuiltin(new NormalRole(NOISEMAKER_ID, new Color(200, 255, 0).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false) {
                @Override public void onDeathWithBody(Player victim, boolean spawnBody, @Nullable Player killer,
                        ResourceLocation deathReason, PlayerBodyEntity playerBodyEntity) {
                    super.onDeathWithBody(victim, spawnBody, killer, deathReason, playerBodyEntity);
                    SREGameWorldComponent gameWorldComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY
                            .get(victim.level());
                    if (gameWorldComponent.isRole(victim, ModRoles.NOISEMAKER)) {
                        playerBodyEntity.addEffect(new MobEffectInstance(MobEffects.GLOWING, 20 * 60, 0));
                        var serverLevel = victim.level();
                        for (Player p : serverLevel.players()) {
                            if (p.isSpectator()) { continue; }
                            if (!GameUtils.isPlayerAliveAndSurvival(p)) { continue; }
                            if (p instanceof ServerPlayer sp) {
                                sp.connection.send(new net.minecraft.network.protocol.game.ClientboundSoundPacket(
                                        net.minecraft.core.Holder.direct(SoundEvents.WITHER_DEATH), SoundSource.MASTER,
                                        victim.getX(), victim.getY(), victim.getZ(), 3.0F, 1.0F, serverLevel.getRandom().nextLong()));
                            }
                        }
                    }
                }
            }).setComponentKey(NoiseMakerPlayerComponent.KEY).setDefaultMax(1);
    public static SRERole AWESOME_BINGLUS = TMMRoles
            .registerBuiltin(new NormalRole(AWESOME_BINGLUS_ID, new Color(155, 255, 168).getRGB(), true, false,
                    SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false)).setDefaultMax(1);
    public static SRERole VOODOO = TMMRoles.registerBuiltin(new NormalRole(VOODOO_ID, new Color(128, 114, 253).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false)
                    .setComponentKey(VoodooPlayerComponent.KEY)).setDefaultMax(1);
    public static SRERole RECALLER = TMMRoles.registerBuiltin(new NormalRole(RECALLER_ID, new Color(135, 206, 235).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false)
                    .setComponentKey(RecallerPlayerComponent.KEY)).setDefaultMax(1);
    public static SRERole BETTER_VIGILANTE = TMMRoles
            .registerBuiltin(new NormalRole(BETTER_VIGILANTE_ID, new Color(0, 255, 255).getRGB(), true, false,
                    SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false)
                    .setComponentKey(BetterVigilantePlayerComponent.KEY)).setCanBeRandomedByOtherRoles(false).setDefaultMax(0);
    public static SRERole BROADCASTER = TMMRoles.registerBuiltin(new NormalRole(BROADCASTER_ID, new Color(0, 255, 0).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), true)
                    .setComponentKey(BroadcasterPlayerComponent.KEY)).setDefaultMax(1);
    public static SRERole GHOST = TMMRoles.registerBuiltin(new NormalRole(GHOST_ID, new Color(200, 200, 200).getRGB(), true, false,
                    SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), true))
            .setComponentKey(GhostPlayerComponent.KEY).setDefaultMax(1).setHiddenForRoleRotation(true)
            .setBeSeenInstinctType(InstinctType.DEFAULT, InstinctType.NONE);
    public static SRERole DOCTOR = TMMRoles.registerBuiltin(new NormalRole(DOCTOR_ID, new Color(30, 144, 255).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSetSpawnInfoInConfig(true).setDefaultMax(0);
    public static SRERole ATTENDANT = TMMRoles.registerBuiltin(new NormalRole(ATTENDANT_ID, (new Color(198, 185, 36)).getRGB(),
                    true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false));
    public static SRERole PATROLLER = TMMRoles
            .registerBuiltin(new NormalRole(PATROLLER_ID, 0x2F6BFF, true, false, SRERole.MoodType.REAL,
                    io.wifi.starrailexpress.game.GameConstants.getInTicks(0, 10), false)
                    .setVigilanteTeam(true).setComponentKey(PatrollerPlayerComponent.KEY))
            .setCanPickUpRevolver(true).setSpecialVigilante(true).setDefaultMax(1).setDefaultEnableChance(8000)
            .setRefreshableSpecialVigilante(2000, true);
    public static SRERole LEON = TMMRoles.registerBuiltin(new NormalRole(LEON_ID, 0x2E6FB0, true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false).setVigilanteTeam(true).setRoleData(LeonRoleData::new))
            .setCanPickUpRevolver(true).setDefaultMax(1).setDefaultEnableChance(5000).setDefaultEnableNeededPlayerCount(12)
            .setSpecialVigilante(true);
    public static SRERole RESCUER = TMMRoles.registerBuiltin(new NormalRole(RESCUER_ID, new Color(255, 140, 0).getRGB(), true, false,
            SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setCanSeeCoin(true);
    public static SRERole FIREFIGHTER = TMMRoles.registerBuiltin(new NormalRole(FIREFIGHTER_ID, new Color(255, 69, 0).getRGB(), true,
            false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setCanSeeCoin(true);
    public static SRERole ACCOUNTANT = TMMRoles.registerBuiltin(new NormalRole(ACCOUNTANT_ID, new Color(46, 139, 87).getRGB(), true,
            false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setCanSeeCoin(true).setComponentKey(AccountantPlayerComponent.KEY);
    public static SRERole ALCHEMIST = TMMRoles.registerBuiltin(new NormalRole(ALCHEMIST_ID, new Color(128, 0, 128).getRGB(), true,
            false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setCanSeeCoin(true).setComponentKey(AlchemistPlayerComponent.KEY);
    public static SRERole DIVER = TMMRoles.registerBuiltin(new ExtraEffectRole(DIVER_ID, new Color(0, 105, 148).getRGB(), true,
            false, SRERole.MoodType.REAL, Integer.MAX_VALUE, false
    ).addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 30 * 20, 0, true, false, true
            ))).setCanSeeCoin(true).setCanBeRandomedByOtherRoles(false).setComponentKey(DiverPlayerComponent.KEY)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.UNDERWATER).setDefaultMax(0);
    public static SRERole SWAST = TMMRoles.registerBuiltin(new NormalRole(SWAST_ID, new Color(0, 191, 255).getRGB(), true, false,
            SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setCanSeeCoin(true).setVigilanteTeam(true).setCanPickUpRevolver(false).setServerGameTickEvent((player, gameComponent) -> {
                org.agmas.noellesroles.game.roles.vigilante.swast.SwastTickHandler.serverTick(player, gameComponent);
            }).setSpecialVigilante(true).setSpecialMapRole(SRERole.SpecialMapRoleMap.BIGMAP)
            .setDefaultMax(1).setDefaultEnableChance(7000);
    public static SRERole MARTIAL_ARTS_INSTRUCTOR = TMMRoles.registerBuiltin(new NormalRole(MARTIAL_ARTS_INSTRUCTOR_ID,
            new Color(255, 170, 0).getRGB(), true, false, SRERole.MoodType.REAL,
            (int) (TMMRoles.CIVILIAN.getMaxSprintTime() * 2.5), false
    )).setCanSeeCoin(true).setVigilanteTeam(true).setCanPickUpRevolver(false)
            .setSpecialVigilante(true).setDefaultMax(1).setDefaultEnableChance(6000);
    public static SRERole SEA_KING = TMMRoles.registerBuiltin(new ExtraEffectRole(SEA_KING_ID, new Color(0, 180, 216).getRGB(), true,
            false, SRERole.MoodType.REAL, Integer.MAX_VALUE, false
    ).addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 30 * 20, 0, true, false, true
            ))).setCanSeeCoin(true).setVigilanteTeam(true).setCanPickUpRevolver(false)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.UNDERWATER).setDefaultMax(1).setCanKillWithTrident(true);
    public static SRERole WATER_GHOST = TMMRoles.registerBuiltin(new ExtraEffectRole(WATER_GHOST_ID,
            new Color(30, 100, 180).getRGB(), false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
    ).addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 30 * 20, 0, true, false, true
            ))).setComponentKey(ModComponents.WATER_GHOST).setCanSeeCoin(true)
            .setCanBeRandomedByOtherRoles(false).setSpecialMapRole(SRERole.SpecialMapRoleMap.UNDERWATER).setDefaultMax(1)
            .setCanKillWithTrident(true);
    public static SRERole CLEANER = TMMRoles.registerBuiltin(new NormalRole(CLEANER_ID, new Color(255, 1, 124).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true).setCanPickUpRevolver(true));
    public static SRERole MORPHLING = TMMRoles.registerBuiltin(new NormalRole(MORPHLING_ID, new Color(220, 20, 60).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true).setComponentKey(MorphlingPlayerComponent.KEY))
            .setDefaultMax(1);
    public static SRERole SILENCER = TMMRoles.registerBuiltin(new NormalRole(SILENCER_ID, new Color(160, 40, 100).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true).setComponentKey(
                            org.agmas.noellesroles.game.roles.killer.silencer.SilencerPlayerComponent.KEY))
            .setDefaultEnableChance(6000).setDefaultMax(1);
    public static SRERole PARTY_KILLER = TMMRoles.registerBuiltin(new NormalRole(PARTY_KILLER_ID, new Color(255, 105, 180).getRGB(),
            false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE,
            true)).setComponentKey(ModComponents.PARTY).setCanSeeCoin(true).setDefaultMax(1);
    public static SRERole MANIPULATOR = TMMRoles
            .registerBuiltin(new ManipulatorRole(MANIPULATOR_ID, new Color(90, 20, 61).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true).setComponentKey(ManipulatorPlayerComponent.KEY))
            .setDefaultMax(0);
    public static SRERole PHANTOM = TMMRoles.registerBuiltin(new NormalRole(PHANTOM_ID, new Color(80, 5, 5, 192).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true).setComponentKey(ModComponents.ABILITY))
            .setDefaultMax(1);
    public static SRERole SWAPPER = TMMRoles.registerBuiltin(new NormalRole(SWAPPER_ID, new Color(255, 0, 255).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setComponentKey(ModComponents.SWAPPER).setDefaultMax(1);
    public static SRERole EXECUTIONER = TMMRoles.registerBuiltin(new NormalRole(EXECUTIONER_ID, new Color(74, 27, 5).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true) {
                @Override public Item getPsychoItem() {
                    return TMMItems.REVOLVER;
                };
            }.setComponentKey(ExecutionerPlayerComponent.KEY)).setDefaultMax(1);
    public static SRERole GAMBLER = TMMRoles.registerBuiltin(new GamblerRole(GAMBLER_ID, new Color(72, 61, 139).getRGB(), false,
                    false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime(), true))
            .setCanPickUpRevolver(true).setComponentKey(GamblerPlayerComponent.KEY).setNeutrals(true)
            .setBeSeenInstinctType(InstinctType.DEFAULT, InstinctType.NONE).setDefaultMax(1).setHiddenForRoleRotation(true);
    public static SRERole TAMER = TMMRoles.registerBuiltin(new NormalRole(TAMER_ID, new Color(210, 180, 140).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setNeutrals(false).setCanSeeCoin(true).setSpecialMapRole(SRERole.SpecialMapRoleMap.HORSE).setDefaultMax(0)
            .setCanBeRandomedByOtherRoles(false);
    public static SRERole HUNTER = TMMRoles.registerBuiltin(new NormalRole(HUNTER_ID, new Color(160, 82, 45).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)).setNeutrals(false).setCanSeeCoin(true)
            .setSpecialMapRole(SRERole.SpecialMapRoleMap.HORSE).setDefaultMax(1).setCanBeRandomedByOtherRoles(false)
            .setComponentKey(org.agmas.noellesroles.component.ModComponents.HUNTER).setCanKillWithBowAndCrossbow(true);
    public static SRERole POISONER = TMMRoles.registerBuiltin(new NormalRole(POISONER_ID, (new Color(115, 0, 57)).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)).setCanBePoisoned(false)
            .setDefaultEnableChance(5500).setDefaultEnableNeededPlayerCount(12);
    public static SRERole INFECTED = TMMRoles.registerBuiltin(new NormalRole(INFECTED_ID, new Color(66, 181, 0).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)).setNeutralForKiller(true)
            .setCanUseInstinctAndNightVision(true).setDefaultMax(1).setCanSeeCoin(true).setCanBeRandomedByOtherRoles(false)
            .setDefaultEnableChance(5000).setDefaultEnableNeededPlayerCount(12);
    public static SRERole MORTICIAN_BODYMAKER = TMMRoles
            .registerBuiltin(new NormalRole(MORTICIAN_BODYMAKER_ID, new Color(180, 160, 220).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)).setComponentKey(ModComponents.MORTICIAN_BODYMAKER)
            .setNeutralForKiller(true).setCanUseInstinctAndNightVision(true).setCanSeeCoin(true).setDefaultMax(1);
    public static SRERole CUPID = TMMRoles.registerBuiltin(new NormalRole(CUPID_ID, new Color(255, 105, 180).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)).setComponentKey(ModComponents.CUPID)
            .setNeutralForKiller(true).setCanUseInstinctAndNightVision(true).setCanSeeCoin(true).setDefaultMax(1)
            .setDefaultEnableChance(5000).setDefaultEnableNeededPlayerCount(8);
    public static SRERole SPELLBREAKER = TMMRoles
            .registerBuiltin(new NormalRole(SPELLBREAKER_ID, (new Color(132, 46, 170)).getRGB(), false,
                    true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true).setComponentKey(SpellbreakerPlayerComponent.KEY))
            .setCanSeeCoin(true).setDefaultMax(1);
    public static SRERole INSANE_KILLER = TMMRoles.registerBuiltin(new NormalRole(INSANE_KILLER_ID,
                    new Color(255, 0, 0, 192).getRGB(), false, true, SRERole.MoodType.FAKE,
                    Integer.MAX_VALUE, true).setComponentKey(InsaneKillerPlayerComponent.KEY));
    public static SRERole COMMANDER = TMMRoles.registerBuiltin(new NormalRole(COMMANDER_ID, new Color(185, 122, 87).getRGB(),
                    false, false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true))
            .setCanSeeCoin(true).setCanPickUpRevolver(false).setNeutrals(true).setNeutralForKiller(true)
            .setCanUseInstinctAndNightVision(true);
    public static SRERole VULTURE = TMMRoles.registerBuiltin(new NormalRole(VULTURE_ID, new Color(210, 105, 30).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true).setComponentKey(VulturePlayerComponent.KEY))
            .setNeutralForKiller(true).setCanSeeTeammateKillerRole(false).setCanSeeBodyDeathReason(true)
            .setDefaultEnableNeededPlayerCount(8).setDefaultMax(1);
    public static SRERole PELICAN = TMMRoles.registerBuiltin(new NormalRole(PELICAN_ID, new Color(111, 138, 36).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true).setComponentKey(
                            org.agmas.noellesroles.game.roles.neutral.pelican.PelicanPlayerComponent.KEY))
            .setNeutrals(true).setNeutralForKiller(false).setCanSeeTeammateKillerRole(false).setDefaultMax(1)
            .setCanUseInstinctAndNightVision(true).setCanSeeCoin(true).setCanPickUpRevolver(false)
            .setCanBeRandomedByOtherRoles(false).setDefaultEnableNeededPlayerCount(16).setDefaultEnableChance(4000);
    public static SRERole GODFATHER = TMMRoles.registerBuiltin(new EggRole(GODFATHER_ID, new Color(199, 21, 133).getRGB(), false,
                    false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, true).setMafiaTeam(true))
            .setComponentKey(GodfatherComponent.KEY).setNeutrals(true).setCanSeeTeammateKillerRole(false)
            .setCanUseInstinctAndNightVision(true).setCanSeeCoin(true).setOccupiedRoleCount(3).setDefaultMax(1)
            .setCanBeRandomedByOtherRoles(false).setDefaultEnableNeededPlayerCount(18).setDefaultEnableChance(2000)
            .setKillExtraCoinAwards(50);
    public static SRERole MAFIOSO = TMMRoles.registerBuiltin(new EggRole(MAFIOSO_ID, new Color(218, 112, 214).getRGB(), false,
                    false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, true).setMafiaTeam(true))
            .setNeutrals(true).setCanSeeTeammateKillerRole(false).setCanUseInstinctAndNightVision(true)
            .setCanSeeCoin(true).setDefaultMax(0).setCanBeRandomedByOtherRoles(false).setKillExtraCoinAwards(75);
    public static SRERole JANITOR = TMMRoles.registerBuiltin(new EggRole(JANITOR_ID, new Color(255, 105, 180).getRGB(), false,
                    false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, true).setMafiaTeam(true))
            .setNeutrals(true).setCanSeeTeammateKillerRole(false).setCanUseInstinctAndNightVision(true)
            .setCanSeeCoin(true).setDefaultMax(0).setCanBeRandomedByOtherRoles(false).setKillExtraCoinAwards(75);
    public static SRERole NUTRITIONIST = TMMRoles
            .registerBuiltin(new EggRole(NUTRITIONIST_ID, new Color(50, 205, 50).getRGB(), false,
                    false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, true).setMafiaTeam(true))
            .setNeutrals(true).setCanSeeTeammateKillerRole(false).setCanUseInstinctAndNightVision(true)
            .setCanSeeCoin(true).setDefaultMax(0).setCanBeRandomedByOtherRoles(false).setKillExtraCoinAwards(75);
    public static SRERole PARASOL = TMMRoles.registerBuiltin(new EggRole(PARASOL_ID, new Color(0, 139, 139).getRGB(), false,
                    false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, true).setMafiaTeam(true))
            .setNeutrals(true).setCanSeeTeammateKillerRole(false).setCanUseInstinctAndNightVision(true)
            .setCanSeeCoin(true).setDefaultMax(0).setCanBeRandomedByOtherRoles(false).setKillExtraCoinAwards(50);
    public static SRERole CORONER = TMMRoles.registerBuiltin(new NormalRole(CORONER_ID, new Color(122, 122, 122).getRGB(), true,
                    false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false))
            .setCanSeeBodyDeathReason(true).setCanSeeBodyRoleInfo(true).setCanSeeBodyItems(true)
            .setDefaultMax(1).setCanSeeBodyKiller(false);
    public static SRERole AVENGER = TMMRoles.registerBuiltin(new NormalRole(AVENGER_ID, new Color(255, 140, 0).getRGB(), true, false,
            SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    ).setComponentKey(AvengerPlayerComponent.KEY));
    public static SRERole PRANKSTER = TMMRoles.registerBuiltin(new NormalRole(PRANKSTER_ID, new Color(176, 196, 222).getRGB(), false,
            false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime(), true
    )).setNeutralForKiller(true).setCanSeeTeammateKillerRole(false)
            .setBeSeenInstinctType(InstinctType.DEFAULT, InstinctType.NONE);
    public static SRERole ENGINEER = TMMRoles.registerBuiltin(new NormalRole(ENGINEER_ID, new Color(255, 179, 71).getRGB(), true,
            false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    ));;
    public static SRERole FIGHTER = TMMRoles.registerBuiltin(new NormalRole(FIGHTER_ID, new Color(205, 92, 92).getRGB(), true, false,
            SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    ).setComponentKey(BoxerPlayerComponent.KEY));;
    public static SRERole AGENT = TMMRoles.registerBuiltin(new NormalRole(AGENT_ID, new Color(205, 133, 63).getRGB(), true, false,
            SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    ).setComponentKey(AgentPlayerComponent.KEY));;
    public static SRERole ATHLETE = TMMRoles.registerBuiltin(new NormalRole(ATHLETE_ID, new Color(65, 105, 225).getRGB(), true,
            false, SRERole.MoodType.REAL, Integer.MAX_VALUE, false
    )).setComponentKey(AthletePlayerComponent.KEY);
    public static SRERole SUPERSTAR = TMMRoles.registerBuiltin(new NormalRole(SUPERSTAR_ID, new Color(255, 240, 120).getRGB(), true,
            false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    ).setComponentKey(SuperStarPlayerComponent.KEY));
    public static SRERole VETERAN = TMMRoles.registerBuiltin(new NormalRole(VETERAN_ID, new Color(85, 107, 47).getRGB(), true, false,
            SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setCannotKnifeLeftClick(true).setServerGameTickEvent((player, gamecca) -> {
        VeteranKnifeHandler.tick(player);
    });
    public static SRERole SINGER = TMMRoles.registerBuiltin(new NormalRole(SINGER_ID, new Color(255, 105, 180).getRGB(), true, false,
            SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    ).setComponentKey(SingerPlayerComponent.KEY));
    public static SRERole PSYCHOLOGIST = TMMRoles.registerBuiltin(new NormalRole(PSYCHOLOGIST_ID, new Color(64, 224, 208).getRGB(),
            true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    ).setComponentKey(PsychologistPlayerComponent.KEY));
    public static SRERole PHOTOGRAPHER = TMMRoles.registerBuiltin(new NormalRole(PHOTOGRAPHER_ID, new Color(72, 209, 204).getRGB(),
            true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    ).setComponentKey(PhotographerPlayerComponent.KEY));
    public static SRERole PAINTER = TMMRoles.registerBuiltin(new NormalRole(PAINTER_ID, new Color(255, 182, 193).getRGB(), true,
            false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setComponentKey(PainterPlayerComponent.KEY).setCanSeeCoin(true).setDefaultMax(1).setDefaultEnableNeededPlayerCount(12)
            .setDefaultEnableChance(5000);
    public static SRERole CONSPIRATOR = TMMRoles.registerBuiltin(new NormalRole(CONSPIRATOR_ID, new Color(85, 26, 139).getRGB(),
            false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
    ).setComponentKey(ConspiratorPlayerComponent.KEY)).setCanBeRandomedByOtherRoles(false);
    public static SRERole TRAPPER = TMMRoles.registerBuiltin(new NormalRole(TRAPPER_ID, new Color(180, 30, 20).getRGB(), false, true,
            SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
    ).setComponentKey(TrapperPlayerComponent.KEY));
    public static SRERole BOMBER = TMMRoles.registerBuiltin(new NormalRole(BOMBER_ID, new Color(51, 51, 51).getRGB(), false, true,
            SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
    ).setComponentKey(BomberPlayerComponent.KEY));
    public static SRERole LOST_KILLER = TMMRoles.registerBuiltin(new NormalRole(LOST_KILLER_ID, new Color(180, 30, 45).getRGB(),
            false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, false
    )).setOccupiedRoleCount(0).setCanUseInstinctAndNightVision(false).setCanSeeTeammateKillerRole(false)
            .setKillerTeammateScreenVisibility(true, false).setHideRoleInfoWhenSeen(true).setCanBeRandomedByOtherRoles(false)
            .setDefaultMax(1).setDefaultEnableChance(2000).setDefaultEnableNeededPlayerCount(12);
    public static boolean isVisibleKillerTeammate(io.wifi.starrailexpress.api.SRERole role) {
        return role != null && role.isVisibleKillerTeammate();
    }
    public static SRERole STALKER = TMMRoles.registerBuiltin(new NormalRole(STALKER_ID, new Color(47, 79, 79).getRGB(), false, true,
            SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
    ) {
        @Override public void serverTick(ServerPlayer player) {
            if (player.getOffhandItem().getItem() instanceof StalkerKnifeItem) {
                if (player.getMainHandItem().getItem() instanceof StalkerKnifeItem) {
                    if (player.getCooldowns().isOnCooldown(player.getMainHandItem().getItem())
                            && !player.getCooldowns().isOnCooldown(player.getOffhandItem().getItem())) {
                        var temp = player.getMainHandItem();
                        var temp2 = player.getOffhandItem();
                        player.setItemInHand(InteractionHand.MAIN_HAND, temp2);
                        player.setItemInHand(InteractionHand.OFF_HAND, temp);
                    }
                }
            }
            super.serverTick(player);
        }
    }.setComponentKey(StalkerPlayerComponent.KEY)).setMaxSprintTime(StalkerPlayerComponent.MAX_SPRINT_TIME_IntSupplier);
    public static SRERole ADMIRER = TMMRoles.registerBuiltin(new NormalRole(ADMIRER_ID,
            new Color(255, 192, 203).getRGB(), false, false, SRERole.MoodType.FAKE, Integer.MAX_VALUE,
            true)).setComponentKey(AdmirerPlayerComponent.KEY).setNeutralForKiller(true).setCanUseInstinctAndNightVision(true)
            .setCanSeeTeammateKillerRole(false).setToggledOnInstinctType(InstinctType.OBSERVER_ROLE_COLOR);
    public static RandomColorUtil PUPPETEER_COLOR = new RandomColorUtil(50, true);
    public static SRERole PUPPETEER = TMMRoles.registerBuiltin(new NormalRole(PUPPETEER_ID, new Color(138, 43, 226).getRGB(), false,
            false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime(), true
    ) {
        @Override public int getMoodColor() { return PUPPETEER_COLOR.getOrRandomColor(); }
    }).setComponentKey(PuppeteerPlayerComponent.KEY).setAutoReset(false).setNeutralForKiller(true)
            .setCanUseInstinctAndNightVision(true);
    public static SRERole MONITOR = TMMRoles.registerBuiltin(new NormalRole(MONITOR_ID, new Color(32, 201, 151).getRGB(), true,
            false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    ).setComponentKey(MonitorPlayerComponent.KEY).setCanSeeCoin(true)).setDefaultEnableChance(7500);
    public static SRERole RECORDER = TMMRoles.registerBuiltin(new NormalRole(RECORDER_ID, new Color(95, 158, 160).getRGB(), false,
            false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime(), true
    )).setComponentKey(RecorderPlayerComponent.KEY).setCanUseInstinctAndNightVision(true).setNeutrals(true)
            .setDefaultEnableNeededPlayerCount(10);
    public static SRERole GLITCH_ROBOT = TMMRoles.registerBuiltin(new NormalRole(GLITCH_ROBOT_ID, new Color(211, 196, 250).getRGB(),
            true, false, SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, false
    ), "slay_the_spire").setComponentKey(GlitchRobotPlayerComponent.KEY).setCanSeeCoin(true).setCanBePoisoned(false)
            .setDefaultMax(1);
    public static SRERole NIAN_SHOU = TMMRoles.registerBuiltin(new NianShouRole(NIAN_SHOU_ID, new Color(255, 99, 71).getRGB(), false,
            false, SRERole.MoodType.REAL, (int) (TMMRoles.CIVILIAN.getMaxSprintTime() * 1.5), true
    ).setComponentKey(NianShouPlayerComponent.KEY).setCanSeeCoin(true).setNeutrals(true)).setDefaultEnableChance(2000);
    public static SRERole THIEF = TMMRoles.registerBuiltin(new NormalRole(THIEF_ID, new Color(212, 175, 55).getRGB(), false, false,
            SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
    ) {
        @Override public List<ItemStack> getDefaultItems() {
            ArrayList<ItemStack> itemStacks = new ArrayList<>();
            itemStacks.add(new ItemStack(Items.BUNDLE));
            return itemStacks;
        }
    }).setComponentKey(ThiefPlayerComponent.KEY).setCanSeeCoin(true).setNeutrals(true)
            .setCanSeeTeammateKillerRole(false).setDefaultEnableChance(5000)
            .setDefaultEnableNeededPlayerCount(10).setKillExtraCoinAwards(200);
    public static SRERole MERCENARY = TMMRoles.registerBuiltin(new NormalRole(MERCENARY_ID, new Color(176, 128, 96).getRGB(), false,
            false, SRERole.MoodType.FAKE, Integer.MAX_VALUE,
            true)).setComponentKey(MercenaryPlayerComponent.KEY).setCanSeeCoin(true).setNeutrals(true)
            .setCanSeeTeammateKillerRole(false).setCanUseInstinctAndNightVision(false).setDefaultMax(1)
            .setDefaultEnableChance(1000).setDefaultEnableNeededPlayerCount(12)
            .setBeSeenInstinctType(InstinctType.DEFAULT, InstinctType.NONE);
    public static SRERole CANDLE_BEARER = TMMRoles.registerBuiltin(new NormalRole(CANDLE_BEARER_ID,
            new Color(255, 210, 120).getRGB(), false, false, SRERole.MoodType.FAKE, Integer.MAX_VALUE,
            true)).setComponentKey(CandleBearerPlayerComponent.KEY).setCanSeeCoin(true).setNeutrals(true)
            .setCanSeeTeammateKillerRole(false).setCanUseInstinctAndNightVision(true).setDefaultEnableNeededPlayerCount(12)
            .setBeSeenInstinctType(InstinctType.DEFAULT, InstinctType.NONE);
    public static SRERole RAVEN = TMMRoles.registerBuiltin(new NormalRole(RAVEN_ID, new Color(130, 100, 160).getRGB(), false, false,
            SRERole.MoodType.FAKE, Integer.MAX_VALUE,
            true)).setComponentKey(RavenPlayerComponent.KEY).setCanSeeCoin(true).setNeutrals(true)
            .setCanSeeTeammateKillerRole(false).setCanUseInstinctAndNightVision(true).setDefaultEnableNeededPlayerCount(10);
    public static SRERole REASONER = TMMRoles.registerBuiltin(new NormalRole(REASONER_ID, new Color(212, 178, 92).getRGB(), false,
            false, SRERole.MoodType.FAKE, Integer.MAX_VALUE,
            true)).setComponentKey(ReasonerPlayerComponent.KEY).setCanSeeCoin(true).setNeutrals(true)
            .setCanSeeTeammateKillerRole(false).setCanUseInstinctAndNightVision(true)
            .setDefaultMax(1).setDefaultEnableNeededPlayerCount(10).setDefaultEnableChance(6500);
    public static SRERole VOICE_CHANGER = TMMRoles.registerBuiltin(new NormalRole(VOICE_CHANGER_ID, new Color(148, 0, 211).getRGB(),
            false, false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
    )).setComponentKey(VoiceChangerPlayerComponent.KEY).setCanUseInstinctAndNightVision(true)
            .setToggledOnInstinctType(InstinctType.OBSERVER_ROLE_COLOR).setNeutrals(true).setNeutralForKiller(true)
            .setDefaultMax(1);
    public static SRERole AMON = TMMRoles.registerBuiltin(new EggRole(AMON_ID, new Color(120, 110, 140).getRGB(), false, false,
            SRERole.MoodType.FAKE, TMMRoles.CIVILIAN.getMaxSprintTime() * 2, true) {
        @Override public List<ItemStack> getDefaultItems() {
            var itemStacks = new ArrayList<ItemStack>();
            itemStacks.add(Items.BUNDLE.getDefaultInstance());
            return itemStacks;
        }
    }, "lord_of_mysteries").setComponentKey(org.agmas.noellesroles.game.roles.neutral.amon.AmonPlayerComponent.KEY)
            .setNeutrals(true).setNeutralForKiller(false).setCanSeeTeammateKillerRole(false).setCanPickUpRevolver(false)
            .setCanUseInstinctAndNightVision(false).setCanSeeCoin(true).setCanBeRandomedByOtherRoles(false).setDefaultMax(1)
            .setDefaultEnableNeededPlayerCount(10).setDefaultEnableChance(2500);
    public static SRERole DOOMED_SINNER = TMMRoles.registerBuiltin(new EggRole(DOOMED_SINNER_ID, new Color(126, 36, 84).getRGB(),
            false, false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true), "lord_of_mysteries")
            .setComponentKey(DoomedSinnerPlayerComponent.KEY).setNeutrals(true).setCanSeeTeammateKillerRole(false)
            .setCanUseInstinctAndNightVision(true).setCanSeeCoin(true).setDefaultMax(1).setDefaultEnableNeededPlayerCount(12)
            .setDefaultEnableChance(5000);
    public static SRERole MAGICIAN = TMMRoles.registerBuiltin(new NormalRole(MAGICIAN_ID, new Color(255, 165, 0).getRGB(), true,
            false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setComponentKey(MagicianPlayerComponent.KEY).setCanPickUpRevolver(true).setCanSeeCoin(true)
            .setCanSeeTeammateKillerRole(false).setNeutrals(false)
            .setKillerTeammateScreenVisibility(true, true).setCanBeRandomedByOtherRoles(false).setDefaultEnableChance(2500)
            .setDefaultEnableNeededPlayerCount(16).setHiddenForRoleRotation(true);
    public static SRERole CLOCKMAKER = TMMRoles.registerBuiltin(new NormalRole(CLOCKMAKER_ID, new Color(218, 165, 32).getRGB(), true,
            false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), true
    )).setComponentKey(ClockmakerPlayerComponent.KEY).setCanSeeTime(true).setCanSeeCoin(true)
            .setDefaultEnableNeededPlayerCount(12);
    public static SRERole
    BANDIT = TMMRoles.registerBuiltin(new NormalRole(BANDIT_ID, new Color(139, 69, 19).getRGB(), false, true, SRERole.MoodType.FAKE,
            Integer.MAX_VALUE, true
    )).setComponentKey(ModComponents.BANDIT);
    public static SRERole GANGSTERS = TMMRoles.registerBuiltin(new NormalRole(GANGSTERS_ID, new Color(60, 60, 60).getRGB(), false,
            true, SRERole.MoodType.FAKE, Integer.MAX_VALUE,
            true)).setCanSeeCoin(true).setDefaultMax(1).setDefaultEnableNeededPlayerCount(12).setDefaultEnableChance(7500);
    public static SRERole FITTER = TMMRoles.registerBuiltin(new NormalRole(FITTER_ID, new Color(70, 130, 180).getRGB(), true, false,
            SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false)).setCanSeeCoin(true).setDefaultMax(0);
    public static SRERole BLOOD_FEUDIST = TMMRoles.registerBuiltin(new NormalRole(BLOOD_FEUDIST_ID, new Color(178, 34, 34).getRGB(),
            false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
    )).setComponentKey(ModComponents.BLOOD_FEUDIST).setCanSeeCoin(true).setDefaultEnableNeededPlayerCount(12);
    public static SRERole WATCHER = TMMRoles.registerBuiltin(new WatcherRole(WATCHER_ID, new Color(52, 73, 94).getRGB(), false, true,
            SRERole.MoodType.FAKE, Integer.MAX_VALUE,
            true), "slay_the_spire").setComponentKey(ModComponents.WATCHER).setCanSeeCoin(true);
    public static SRERole YOULU = TMMRoles.registerBuiltin(new EggRole(YOULU_ID, new Color(126, 148, 168).getRGB(), false, true,
            SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
    )).setComponentKey(ModComponents.YOULU).setCanSeeCoin(true).setDefaultEnableChance(5000);
    public static SRERole IMITATOR = TMMRoles.registerBuiltin(new NormalRole(IMITATOR_ID, new Color(100, 0, 0).getRGB(), false, true,
            SRERole.MoodType.FAKE, Integer.MAX_VALUE, true) {
        @Override public InteractionResult rightClickEntity(Player player, Entity target) {
            if (!io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player))
                return InteractionResult.PASS;
            if (!(player instanceof net.minecraft.server.level.ServerPlayer sp))
                return InteractionResult.PASS;
            if (target instanceof io.wifi.starrailexpress.content.entity.PlayerBodyEntity body) {
                org.agmas.noellesroles.game.roles.killer.imitator.ImitatorPlayerComponent comp = ModComponents.IMITATOR.get(sp);
                if (!comp.isCharging) {
                    comp.startCharging(body.getUUID());
                    return InteractionResult.SUCCESS;
                }
            }
            return InteractionResult.PASS;
        }
    }).setComponentKey(ModComponents.IMITATOR).setCanSeeCoin(true);
    public static SRERole THE_FOOL = TMMRoles.registerBuiltin(new org.agmas.noellesroles.game.roles.innocence.fool.FoolRole(
                    THE_FOOL_ID, new Color(180, 160, 220).getRGB(), true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false
            ), "lord_of_mysteries").setComponentKey(org.agmas.noellesroles.game.roles.innocence.fool.FoolPlayerComponent.KEY)
            .setCanSeeCoin(true).setCanPickUpRevolver(true).setCanUseSkillWhileSpectator(true).setDefaultMax(1)
            .setCanBeRandomedByOtherRoles(false).setSpecialVigilante(true).setVigilanteTeam(true)
            .setDefaultEnableChance(1500).setDefaultEnableNeededPlayerCount(12);
    public static final SRERole MONOKUMA = TMMRoles.registerBuiltin(new MonokumaRole())
            .setComponentKey(MonokumaPlayerComponent.KEY).setAutoReset(false).setNeutralForKiller(false)
            .setCanSeeTeammateKillerRole(false).setCanPickUpRevolver(false).setNeutrals(true)
            .setCanUseInstinctAndNightVision(false).setCanSeeCoin(true).setDefaultMax(0)
            .setCanBeRandomedByOtherRoles(false).addBothRelatedModifier(SEModifiers.BLACK_WHITE)
            .setAllBeSeenInstinctType(InstinctType.NONE);
    public static final ResourceLocation COURIER_ID = Noellesroles.id("courier");
    public static SRERole COURIER = TMMRoles.registerBuiltin(new NormalRole(COURIER_ID, new Color(210, 180, 140).getRGB(), true,
            false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setDefaultMax(1).setCanSeeCoin(true);
    public static ArrayList<SRERole> SHOW_MONEY_ROLES = new ArrayList<>();
    public static HashMap<SRERole, RoleAnnouncementTexts.RoleAnnouncementText> roleRoleAnnouncementTextHashMap = new HashMap<>();
    public static SRERole WARLOCK = TMMRoles.registerBuiltin(new NormalRole(
            WARLOCK_ID, new java.awt.Color(139, 0, 139).getRGB(), false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
            .setComponentKey(org.agmas.noellesroles.game.roles.killer.warlock.WarlockPlayerComponent.KEY))
            .setCanUseKiller(true).setCanSeeTeammateKillerRole(true).setCanBeRandomedByOtherRoles(false).setDefaultMax(1)
            .setCanUseInstinctAndNightVision(true).setCanSeeCoin(true);
    public static SRERole DREAM = TMMRoles.registerBuiltin(new EggRole(DREAM_ID, new Color(0, 168, 107).getRGB(), false,
            true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true) {
        @Override public boolean onPsychoGiveItem(net.minecraft.world.entity.player.Player player,
                io.wifi.starrailexpress.cca.SREPlayerPsychoComponent psychoComponent) { return true; }
        @Override public net.minecraft.world.item.Item getPsychoItem() {
            return org.agmas.noellesroles.init.ModItems.DREAM_MASK;
        }
    }).setComponentKey(org.agmas.noellesroles.game.roles.killer.dream.DreamPlayerComponent.KEY)
            .setCanUseKiller(true).setCanSeeTeammateKillerRole(true).setCanBeRandomedByOtherRoles(false).setDefaultMax(1)
            .setCanUseInstinctAndNightVision(true).setCanSeeCoin(true).setCanUseSpVanillaWeapon(true);
    public static SRERole EMBALMER = TMMRoles.registerBuiltin(new NormalRole(
            EMBALMER_ID, new java.awt.Color(255, 140, 140).getRGB(), false, false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
            .setComponentKey(org.agmas.noellesroles.game.roles.killer.embalmer.EmbalmerPlayerComponent.KEY))
            .setNeutralForKiller(true).setCanSeeTeammateKillerRole(true)
            .setCanUseInstinctAndNightVision(true).setCanSeeCoin(true).setDefaultEnableChance(4500);
    public static SRERole SKINCRAWLER = TMMRoles.registerBuiltin(new NormalRole(
            SKINCRAWLER_ID, new java.awt.Color(204, 68, 68).getRGB(), false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
            .setComponentKey(org.agmas.noellesroles.game.roles.killer.skincrawler.SkincrawlerPlayerComponent.KEY))
            .setCanUseKiller(true).setCanSeeTeammateKillerRole(true).setCanUseInstinctAndNightVision(true).setCanSeeCoin(true);
    public static SRERole PHANTOM_MUSICIAN = TMMRoles
            .registerBuiltin(new NormalRole(PHANTOM_MUSICIAN_ID, new java.awt.Color(180, 120, 220).getRGB(), false,
                    false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true).setComponentKey(
                            org.agmas.noellesroles.game.roles.neutral.musician_phantom.PhantomMusicianPlayerComponent.KEY))
            .setNeutralForKiller(true).setNeutrals(true).setCanUseInstinctAndNightVision(true).setCanSeeCoin(true)
            .setDefaultMax(1).setToggledOnInstinctType(InstinctType.OBSERVER_ROLE_COLOR);
    public static void init() {
        BounsRoles.init();
        SREPlayerPoisonComponent.canSyncedRolePaths.add(ModRoles.POISONER_ID.getPath());
        SREPlayerPoisonComponent.canSyncedRolePaths.add(ModRoles.BARTENDER_ID.getPath());
        SREArmorPlayerComponent.canSynced.add((entry) -> {
            if (RoleUtils.compareRole(entry.getKey(), ModRoles.BARTENDER)) {
                if (SREGameWorldComponent.isKillerTeamRoleStatic(entry.getValue())) { return false; }
                return true;
            }
            return false;
        });
        SREPlayerMoodComponent.canSyncedRolePaths.add(ModRoles.MA_CHEN_XU_ID.getPath());
        SREPlayerMoodComponent.canSyncedRolePaths.add(ModRoles.WRAITH_ASSASSIN_ID.getPath());
        SREPlayerPoisonComponent.canSyncedRolePaths.add(ModRoles.INFECTED_ID.getPath());
        ModRoles.INFECTED.addTwoWayOpposingRole(ModRoles.POISONER);
        ModRoles.LOST_KILLER.addTwoWayOpposingRole(ModRoles.MAGICIAN);
        ModRoles.LEATHER_PIG.addTwoWayOpposingRole(ModRoles.CONSPIRATOR);
        ModRoles.PELICAN.addTwoWayOpposingRole(SERoles.ARSONIST);
        ModRoles.PELICAN.addTwoWayOpposingRole(ModRoles.CANDLE_BEARER);
        ModRoles.PELICAN.addTwoWayOpposingRole(SERoles.INITIATE);
        ModRoles.GODFATHER.addTwoWayOpposingRole(SERoles.INITIATE);
        ModRoles.PELICAN.addTwoWayOpposingRole(ModRoles.GODFATHER);
        ModRoles.PELICAN.addTwoWayOpposingRole(ModRoles.PUPPETEER);
        ModRoles.PELICAN.addTwoWayOpposingRole(ModRoles.RAVEN);
        RoleSkill.registerLegacy(ModRoles.THE_FOOL, context -> TarotAssemblyManager.tryStartAssembly(context.player()));
        TraitorAndModifiers.init();
        ModifierEffects.init();
    }
    public static ArrayList<SRERole> getAllMafiaRoles() { return TMMRoles.CACHE.MAFIA_ROLES; }
}
