// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.config;
import io.wifi.ConfigCompact.ConfigClassHandler;
import io.wifi.ConfigCompact.annotation.ConfigSync;
import io.wifi.starrailexpress.game.GameConstants;
import me.shedaniel.autoconfig.ConfigData;
import me.shedaniel.autoconfig.annotation.Config;
import me.shedaniel.autoconfig.annotation.ConfigEntry;
import me.shedaniel.autoconfig.annotation.ConfigEntry.Category;
import java.util.ArrayList;
import java.util.List;
@Config(name = "noellesroles")
public class NoellesRolesConfig implements ConfigData {
    public static ConfigClassHandler<NoellesRolesConfig> HANDLER = new ConfigClassHandler<>(NoellesRolesConfig.class);
    public boolean insanePlayersSeeMorphs = true;
    public ArrayList<String> maChenXuMaps = new ArrayList<>(List.of("areas_qiyucun"));
    public ArrayList<String> swastMaps = new ArrayList<>(
            List.of("areas1", "areas3", "areas4", "areas7", "areas10", "areas_qiyucun", "areas17", "areas_konggang"));
    public ArrayList<String> underwaterRolesMaps = new ArrayList<>(List.of("areas14"));
    public ArrayList<String> airRolesMaps = new ArrayList<>(List.of("areas_konggang"));
    public ArrayList<String> trapRolesMaps = new ArrayList<>(List.of("areas_shamo"));
    public ArrayList<String> horseRolesMaps = new ArrayList<>(List.of("chaoshengzhilu"));
    @ConfigEntry.Category(value = "detail")
    public int chanceOfTouhouRoles = 40;
    @ConfigEntry.Category(value = "detail")
    public int minPlayerForTouhouRoles = 12;
    @ConfigEntry.Category(value = "detail")
    public int chanceOfEggRoles = 15;
    @ConfigEntry.Category(value = "detail")
    public int minPlayerForEggRoles = 12;
    @ConfigEntry.Category(value = "detail")
    public int minPlayerForSpecialPolice1 = 12;
    @ConfigEntry.Category(value = "detail")
    public int minPlayerForSpecialPolice2 = 18;
    @ConfigEntry.Category(value = "detail")
    public int minPlayerForSpecialPolice3 = 24;
    @ConfigEntry.Category(value = "detail")
    public int minPlayerForSpecialPolice4 = 30;
    @ConfigEntry.Category(value = "detail")
    public int minPlayerForSpecialPolice5 = 36;
    public int generalCooldownTicks = GameConstants.getInTicks(0, 30);
    public boolean enableClientBlood = true;
    public boolean gunTracerEffect = true;
    public boolean accidentalKillPunishment = true;
    public boolean voodooNonKillerDeaths = false;
    public boolean voodooShotLikeEvil = true;
    @ConfigSync(shouldSync = true)
    public boolean executionerCanSelectTarget = false;
    public int morphlingMorphDuration = 35;
    public int morphlingMorphCooldown = 20;
    public int recallerMaxDistance = 50;
    public int recallerMarkCooldown = 10;
    public int recallerTeleportCooldown = 30;
    public int nostalgistBackWorldIncomeInterval = 60;
    public int nostalgistBackWorldIncomeAmount = 35;
    public int nostalgistCollapseReward = 100;
    public int nostalgistCollapseWindupTicks = 30;
    public int jadeGeneralDashBlocks = 5;
    public int jadeGeneralKnockbackBlocks = 2;
    public int jadeGeneralStunCollideSeconds = 4;
    public int jadeGeneralStunSeconds = 2;
    public int ghostEyeScanInterval = 16;
    public int ghostEyeDomainCooldown = 70;
    public int ghostEyeDomainDuration = 6;
    public int ghostEyeDomainRadius = 12;
    public int divinerCooldown = 60;
    public double divinerRange = 4.0;
    public int divinerCrystalBallPrice = 300;
    public int photographerFrameMaxBuy = 2;
    public int photographerFrameBlindSeconds = 3;
    public int photographerFrameCooldownSeconds = 3;
    public double photographerFrameTriggerInflate = 0.25;
    public int photographerFrameMaxTeleports = 8;
    public double photographerFrameMaxDistance = 256.0;
    public double photographerFrameMaxYDistance = 12.0;
    public int dreamMaxHealth = 20;
    public int dreamHealthRegenDelaySeconds = 30;
    public int dreamAxeDamage = 9;
    public int dreamAxeCritDamage = 12;
    public int dreamAxeBerserkDamage = 12;
    public int dreamAxeBerserkCritDamage = 20;
    public double dreamAxeStunSeconds = 1.0;
    public double dreamBerserkStunSeconds = 2.0;
    public int dreamMaskCooldownSeconds = 120;
    public double dreamFearSightDistance = 30.0;
    public double dreamFearSightRadius = 4.0;
    public int dreamBrewCooldownSeconds = 120;
    public int dreamWineDurationSeconds = 10;
    public double dreamBoatRadius = 3.0;
    public int dreamBoatDurationSeconds = 10;
    public int dreamBoatCooldownSeconds = 60;
    public int dreamBlackoutRadius = 30;
    public int dreamLeatherPigReward = 300;
    public int dreamAxePrice = 135;
    public int dreamMaskPrice = 350;
    public int dreamPickaxePrice = 90;
    public int dreamBoatPrice = 100;
    public int dreamBlackoutPrice = 150;
    public int wizardMaxMana = 500;
    public int wizardStartingMana = 120;
    public int wizardManaPerCoin = 1;
    public double wizardStaffKnockback = 1.2;
    public double wizardFireArrowRange = 30.0;
    public int wizardFireArrowMaxPierce = 2;
    public int wizardFireArrowDeathDelaySeconds = 3;
    public double wizardFireArrowCooldownSeconds = 2.0;
    public int wizardArmorMinMana = 200;
    public int wizardShieldDurationSeconds = 120;
    public int wizardFrostMinMana = 200;
    public int wizardFrostSeconds = 4;
    public int wizardFrostCooldownSeconds = 90;
    public double wizardFrostRange = 8.0;
    public int wizardShadowCost = 150;
    public int wizardShadowSeconds = 6;
    public int wizardShadowCooldownSeconds = 90;
    public int wizardExplosionMinMana = 400;
    public int wizardExplosionManaPercentCost = 85;
    public int wizardExplosionCooldownSeconds = 180;
    public double wizardFireballRange = 25.0;
    public double wizardFireballRadius = 3.5;
    public int wizardFireballMaxKills = 3;
    public int wizardPotionManaGain = 150;
    public int wizardPotionImmuneSeconds = 60;
    public int wizardBlinkCost = 80;
    public int wizardBlinkCooldownSeconds = 15;
    public double wizardBlinkDistance = 8.0;
    public int undeadLordReviveCooldownSeconds = 45;
    public int undeadLordMaxActive = 3;
    public int undeadLordHardCap = 8;
    public double undeadLordInfectionDecayPerSecond = 2.0;
    public int undeadLordInfectionDeathDelaySeconds = 3;
    public int undeadLordFogSeconds = 15;
    public double undeadLordFogRadius = 5.0;
    public double undeadLordFogInfectPerSecond = 8.0;
    public int undeadLordCharmLifetimeSeconds = 45;
    public int undeadLordCharmCooldownSeconds = 90;
    public int undeadLordCharmPrice = 200;
    public int undeadLordAmpSeconds = 60;
    public int undeadLordInfectionCoinReward = 25;
    public int undeadLordBoneStaffDurability = 5;
    public int undeadLordBoneStaffRechargeSeconds = 40;
    public double undeadLordBoneStaffInfection = 24.0;
    public int undeadLordBoneStaffPrice = 130;
    public double undeadLordUndeadAttackDamage = 1.0;
    public int grosellTravelogBanishX = -100;
    public int grosellTravelogBanishY = 50;
    public int grosellTravelogBanishZ = 21000;
    public double grosellTravelogChargeSeconds = 1.0;
    public int grosellTravelogAutoReturnSeconds = 60;
    public int grosellTravelogCooldownSeconds = 75;
    public double grosellTravelogRange = 6;
    public int youluAnchorCooldownSeconds = 30;
    public double youluAnchorSpeed = 0.25;
    public int youluAnchorLifetimeSeconds = 25;
    public int youluSmokeCooldownSeconds = 60;
    public double youluSmokeRangeBlocks = 12;
    public double youluSmokeWaveSpeed = 0.5;
    public double youluSmokeHitRadius = 4;
    public int youluSmokeBlindSeconds = 8;
    public double youluCamMaxDistance = 48;
    public int youluCamMaxSeconds = 60;
    public double youluSmokeBallRadius = 7;
    public int youluSmokeBallSeconds = 20;
    public int youluBlackoutRadius = 24;
    public int leonKickCooldown = 12;
    public double leonKickKnockback = 1.5;
    public double leonKickSlowSeconds = 2.5;
    public double leonKickRange = 3.5;
    public int leonBlueHerbAtPlayers = 6;
    public int leonRedHerbAtPlayers = 3;
    public int doomedSinnerMinReasons = 4;
    public int doomedSinnerMaxReasons = 6;
    public int doomedSinnerSamePermanentCount = 3;
    public int doomedSinnerCorpseDespawnSeconds = 15;
    public double doomedSinnerRevealRange = 4.0;
    public int doomedSinnerReviveInvincibleSeconds = 3;
    public int morphlingDummyCooldown = 90;
    public int morphlingDummyLifetime = 10;
    public int phantomInvisibilityDuration = 30;
    public int phantomInvisibilityCooldown = 90;
    public int vultureEatCooldown = 3;
    public int swapperSwapCooldown = 60;
    public int swapperFrontSwapCooldown = 120;
    public double swapperFrontSwapRange = 10.0;
    public double noisemakerShockwaveRange = 8.0;
    public double noisemakerShockwaveKnockback = 1.4;
    public int noisemakerStunSeconds = 2;
    public int manipulatorCooldown = 80;
    public int manipulatorMaxControlRange = 100;
    public int manipulatorControlSeconds = 30;
    public int manipulatorMarkSeconds = 4;
    public int manipulatorMarkRange = 20;
    public int manipulatorMarkNauseaSeconds = 4;
    public int manipulatorMarkReward = 15;
    public int manipulatorTargetDeathReward = 75;
    public boolean skillEchoEventEnabled = false;
    public boolean skillEchoRandomBroadcastEnabled = false;
    public int skillEchoRandomIntervalSeconds = 90;
    public double pelicanEatPercentage = 70.0D;
    public int godfatherStartingBullets = 1;
    public int godfatherMaxLoadedBullets = 3;
    public int mafiaRecruitRange = 16;
    @Category("magic")
    public String credit = "";
    @Category("detail")
    public int chanceOfTaskmaster = 30;
    @Category("detail")
    public int minPlayerForSecretive = 12;
    @Category("detail")
    public int chanceOfSecretive = 20;
    @Category("detail")
    public int minPlayerForLovers = 12;
    @Category("detail")
    public int chanceOfModifierLovers = 10;
    public static NoellesRolesConfig instance() { return HANDLER.instance(); }
}
