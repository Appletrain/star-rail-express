// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress;
import io.wifi.ConfigCompact.ConfigClassHandler;
import io.wifi.ConfigCompact.annotation.ConfigSync;
import me.shedaniel.autoconfig.ConfigData;
import me.shedaniel.autoconfig.annotation.Config;
import me.shedaniel.autoconfig.annotation.ConfigEntry;
import me.shedaniel.autoconfig.annotation.ConfigEntry.Gui.Tooltip;
import java.util.ArrayList;
@Config(name = "starrailexpress")
public class SREConfig implements ConfigData {
    /** Loaded before the role catalog is built. Change between server starts. */
    public enum BalanceProfile { PRODUCTION_V5, CLASSIC }
    @ConfigEntry.Category(value = "gamemodes")
    public BalanceProfile balanceProfile = BalanceProfile.PRODUCTION_V5;
    public static ConfigClassHandler<SREConfig> HANDLER = new ConfigClassHandler<>(SREConfig.class);
    @ConfigEntry.Category(value = "gamemodes")
    public int defaultStartTimeForMurder = 10;
    @ConfigEntry.Category(value = "gamemodes")
    public float gamblerModeGamblerPercent = 0.9f;
    @ConfigEntry.Category(value = "gamemodes")
    public int gamblerModeGamblerKillTime = 90;
    @ConfigEntry.Category(value = "gamemodes")
    public int customRoleModeForceSelectTime = 20;
    @ConfigEntry.Category(value = "gamemodes")
    public int superLooseEndClockStopTick = 40;
    @ConfigEntry.Category(value = "gamemodes")
    public int superLooseEndClockCooldownTick = 140;
    @ConfigEntry.Category(value = "gamemodes")
    public int evilWarKillGroupNumber = 7;
    @ConfigEntry.Category(value = "gamemodes")
    @Tooltip
    public boolean enforceMatchGuards = true;
    @ConfigEntry.Category(value = "gamemodes")
    @Tooltip
    public boolean hideRandomRoleInRoleRotation = true;
    @ConfigEntry.Category(value = "gamemodes")
    public int roleRotationPerPlayerPerRoleTime = 3;
    @ConfigEntry.Category(value = "gamemodes")
    public boolean roleRotationForceRoleSettings = false;
    @ConfigEntry.Category(value = "commands")
    public int customRolePermission = 2;
    @ConfigEntry.Category(value = "commands")
    public int entityInteractionBlockEntityPlayerPermission = 2;
    @ConfigEntry.Category(value = "commands")
    public int entityInteractionBlockEntityPermission = 2;
    @ConfigEntry.Category(value = "commands")
    public int startGameRequiredPermission = 1;
    @ConfigEntry.Category(value = "commands")
    public int stopGameRequiredPermission = 2;
    @ConfigEntry.Category(value = "commands")
    public int switchMapRequiredPermission = 1;
    @ConfigEntry.Category(value = "commands")
    public int meetingVoteProcessorFunctionPermission = 2;
    @ConfigEntry.Category(value = "commands")
    public int modifyEnableStatusRequiredPermission = 1;
    @ConfigEntry.Category(value = "commands")
    public int changeRoleRequiredPermission = 2;
    @ConfigEntry.Category(value = "commands")
    public int changeModifierRequiredPermission = 2;
    @ConfigEntry.Category(value = "commands")
    public int forceRoleRequiredPermission = 2;
    @ConfigEntry.Category(value = "commands")
    public int forceModifierRequiredPermission = 2;
    @ConfigEntry.Category(value = "commands")
    public int forceTeamRequiredPermission = 2;
    @ConfigEntry.Category(value = "commands")
    public int spawnInfoConfigRequiredPermission = 1;
    @ConfigEntry.Category(value = "commands")
    public int killRequiredPermission = 2;
    @ConfigEntry.Category(value = "commands")
    public int gameKillRequiredPermission = 2;
    @ConfigEntry.Category(value = "commands")
    public int gameKickRequiredPermission = 2;
    @ConfigEntry.Category(value = "commands")
    public int gameUtilsRequiredPermission = 2;
    @ConfigEntry.Category(value = "commands")
    public int forceResetRequiredPermission = 2;
    @ConfigEntry.Category(value = "commands")
    public int cooldownCommandsRequiredPermission = 2;
    @ConfigEntry.Category(value = "map")
    @Tooltip
    public int mapRandomCount = -1;
    @ConfigEntry.Category(value = "map")
    public boolean allowRandomChooseMapNotInMapConfig = false;
    @ConfigEntry.Category(value = "map")
    @Tooltip(count = 3)
    public boolean isLobby = false;
    @ConfigEntry.Category(value = "map")
    @Tooltip(count = 2)
    @ConfigSync(shouldSync = true)
    public boolean shouldOpenDoorHaveCollision = true;
    @ConfigEntry.Category(value = "shop")
    @ConfigSync(shouldSync = true)
    public int knifePrice = 130;
    @ConfigEntry.Category(value = "shop")
    @ConfigSync(shouldSync = true)
    @Tooltip(count = 2)
    public boolean knifeDurabilityMode = true;
    @ConfigEntry.Category(value = "shop")
    public boolean knifeBrokenWhenNotAvailable = true;
    @ConfigSync(shouldSync = true)
    @ConfigEntry.Category(value = "shop")
    public int revolverPrice = 285;
    @ConfigSync(shouldSync = true)
    @ConfigEntry.Category(value = "shop")
    public int grenadePrice = 330;
    @ConfigSync(shouldSync = true)
    @ConfigEntry.Category(value = "shop")
    public int stickyGrenadePrice = 300;
    @ConfigSync(shouldSync = true)
    @ConfigEntry.Category(value = "shop")
    public int timedGrenadePrice = 350;
    @ConfigSync(shouldSync = true)
    @ConfigEntry.Category(value = "shop")
    public int psychoModePrice = 400;
    @ConfigSync(shouldSync = true)
    @ConfigEntry.Category(value = "shop")
    public int poisonVialPrice = 80;
    @ConfigSync(shouldSync = true)
    @ConfigEntry.Category(value = "shop")
    public int scorpionPrice = 40;
    @ConfigSync(shouldSync = true)
    @ConfigEntry.Category(value = "shop")
    public int firecrackerPrice = 10;
    @ConfigSync(shouldSync = true)
    @ConfigEntry.Category(value = "shop")
    public int lockpickPrice = 80;
    @ConfigSync(shouldSync = true)
    @ConfigEntry.Category(value = "shop")
    public int crowbarPrice = 35;
    @ConfigSync(shouldSync = true)
    @ConfigEntry.Category(value = "shop")
    public int bodyBagPrice = 100;
    @ConfigSync(shouldSync = true)
    @ConfigEntry.Category(value = "shop")
    public int blackoutPrice = 120;
    @ConfigSync(shouldSync = true)
    @ConfigEntry.Category(value = "shop")
    public int monitorBrokenPrice = 60;
    @ConfigSync(shouldSync = true)
    @ConfigEntry.Category(value = "shop")
    public int shortShotgunPrice = 300;
    @ConfigSync(shouldSync = true)
    @ConfigEntry.Category(value = "shop")
    public int notePrice = 10;
    @ConfigSync(shouldSync = true)
    @ConfigEntry.Category(value = "shop")
    public int sheriffBulletPrice = 55;
    @ConfigSync(shouldSync = true)
    @ConfigEntry.Category(value = "shop")
    public int sheriffBulletMaxCarry = 4;
    @ConfigEntry.Category(value = "cooldowns")
    public int knifeCooldown = 30;
    @ConfigEntry.Category(value = "cooldowns")
    public int revolverCooldown = 15;
    @ConfigEntry.Category(value = "cooldowns")
    public int derringerCooldown = 1;
    @ConfigEntry.Category(value = "cooldowns")
    public int grenadeCooldown = 30;
    @ConfigEntry.Category(value = "cooldowns")
    public int grenadePurchaseCooldown = 30;
    @ConfigEntry.Category(value = "cooldowns")
    public int lockpickCooldown = 180;
    @ConfigEntry.Category(value = "cooldowns")
    public int crowbarCooldown = 45;
    @ConfigEntry.Category(value = "cooldowns")
    public int bodyBagCooldown = 300;
    @ConfigEntry.Category(value = "cooldowns")
    public int psychoModeCooldown = 230;
    @ConfigEntry.Gui.Excluded
    private boolean migratedWeaponCooldowns;
    @ConfigEntry.Gui.Excluded
    private boolean migratedCooldownDefaultsV2;
    @ConfigEntry.Gui.Excluded
    private boolean migratedPassiveMoneyInterval;
    @ConfigEntry.Gui.Excluded
    private boolean migratedChatReplayDefaults;
    @ConfigEntry.Category(value = "cooldowns")
    public int bloodFeudistPsychoCooldown = 60;
    @ConfigEntry.Category(value = "cooldowns")
    public int blackoutCooldown = 180;
    @ConfigEntry.Category(value = "cooldowns")
    public int blackoutCooldownGlobal = 70;
    @ConfigEntry.Category(value = "cooldowns")
    public int monitorBrokenCooldown = 180;
    @ConfigEntry.Category(value = "cooldowns")
    public int monitorBrokenCooldownGlobal = 40;
    @ConfigEntry.Category(value = "cooldowns")
    public int psychoGlobalCooldown = 15;
    @ConfigEntry.Category(value = "cooldowns")
    public int sheriffRevolverReloadCooldown = 12;
    @ConfigEntry.Category(value = "modifiers")
    @Tooltip(count = 2)
    public int splitPersonalityMax = 0;
    @ConfigSync(shouldSync = true)
    public int bartenderGlowDuration = 40;
    @ConfigSync(shouldSync = true)
    public int furandoruSafeTime = 6 * 60;
    public int safeTimeCooldown = 30;
    public int startingMoney = 100;
    public int passiveMoneyAmount = 5;
    public int passiveMoneyInterval = 30;
    public int civilianPassiveMoneyAmount = 5;
    public int civilianPassiveMoneyInterval = 60;
    public int killerTaskIncome = 5;
    public int civilianTaskReward = 50;
    public int minigameBlockCooldownSeconds = 200;
    public int minigameTaskIntervalSeconds = 75;
    @Tooltip
    public boolean minigameTaskRotationMode = true;
    public boolean minigameTaskParallelMode = true;
    public int minigameRotationCoinBonus = 0;
    public int moneyPerKill = 100;
    public int grenadeMoneyPerKill = 80;
    public int grenadeMaxMoneyReward = 375;
    public int grenadeMaxHurtPlayers = 8;
    public int psychoModeArmor = 1;
    public int psychoModeDuration = 30;
    public int firecrackerDuration = 15;
    public int blackoutMaxDuration = 25;
    public int monitorBrokenDuration = 30;
    public float blackoutRandomRangePercent = 0.32f;
    public boolean enableAutoTrainReset = false;
    public boolean verboseTrainResetLogs = true;
    public boolean logGameEvent = true;
    @Tooltip
    public boolean sendChatReplayOnGameEnd = true;
    @Tooltip
    public boolean sendSpectatorReplayEventsToChat = true;
    public boolean savePlayerBodyItems = true;
    @ConfigEntry.Category(value = "items")
    public boolean enableBrokenGunDropWhenKillerKillsGunHolder = false;
    @ConfigEntry.Category(value = "items")
    public int brokenGunDropChanceWhenKillerKillsGunHolder = 60;
    @ConfigEntry.Category(value = "items")
    public boolean enableBrokenGunDropWhenKillerShootsPlayer = false;
    @ConfigEntry.Category(value = "items")
    public int brokenGunDropChanceWhenKillerShootsPlayer = 60;
    @ConfigSync(shouldSync = true)
    public boolean disablePlayerMountain = true;
    @ConfigEntry.Category(value = "forensic")
    @ConfigSync(shouldSync = true)
    public boolean enableForensicEvidence = true;
    @ConfigEntry.Category(value = "forensic")
    @ConfigSync(shouldSync = true)
    public boolean forensicShowWeaponCategory = false;
    @ConfigEntry.Category(value = "forensic")
    @ConfigSync(shouldSync = true)
    public boolean forensicShowCorpseFacing = true;
    @ConfigEntry.Category(value = "forensic")
    public boolean forensicBloodTrail = true;
    @ConfigEntry.Category(value = "forensic")
    public int bloodTrackWetDistance = 8;
    @ConfigEntry.Category(value = "forensic")
    public int forensicBloodTrailSeconds = 5;
    @ConfigEntry.Category(value = "forensic")
    @ConfigSync(shouldSync = true)
    public boolean forensicShowDeathOrder = false;
    @ConfigEntry.Category(value = "forensic")
    @ConfigSync(shouldSync = true)
    public boolean forensicShowDragMark = true;
    @ConfigEntry.Category(value = "forensic")
    public boolean forensicDoorMark = false;
    public static class AutoPresetInfo {
        public int advanceCount = 0;
        public String presetName = "";
        public AutoPresetInfo() {
        }
        public AutoPresetInfo(String present, int advanceCount) {
            this.advanceCount = advanceCount;
            this.presetName = present;
        }
    }
    @ConfigEntry.Category(value = "presents")
    @Tooltip(count = 2)
    public boolean enableRoundBasedAutoPreset = false;
    @ConfigEntry.Category(value = "presents")
    @Tooltip
    public ArrayList<AutoPresetInfo> roundBasedPreset = getDefaultAutoPresetInfos();
    @ConfigEntry.Category(value = "presents")
    @Tooltip(count = 3)
    public String roundBasedPresetAllRoles = "";
    @ConfigEntry.Category(value = "presents")
    public int roundBasedCurrentRound = 0;
    @ConfigEntry.Category(value = "presents")
    public String roundBasedCurrentPreset = "";
    @ConfigEntry.Category(value = "stats")
    public boolean isStatsEnabled = true;
    @ConfigEntry.Category(value = "stats")
    public boolean isStatsSyncEnabled = true;
    @ConfigEntry.Category(value = "stats")
    public boolean isTeammedStatsSyncEnabled = true;
    @ConfigEntry.Category(value = "sync")
    public boolean mysqlPlayerSyncEnabled = false;
    @ConfigEntry.Category(value = "sync")
    public String mysqlSyncHost = "127.0.0.1";
    @ConfigEntry.Category(value = "sync")
    public int mysqlSyncPort = 3306;
    @ConfigEntry.Category(value = "sync")
    public String mysqlSyncDatabase = "starrailexpress";
    @ConfigEntry.Category(value = "sync")
    public String mysqlSyncUsername = "root";
    @ConfigEntry.Category(value = "sync")
    public String mysqlSyncPassword = "";
    @ConfigEntry.Category(value = "sync")
    public String mysqlSyncTablePrefix = "sre_";
    @ConfigEntry.Category(value = "sync")
    public boolean mysqlSyncUseSsl = false;
    @ConfigEntry.Category(value = "sync")
    public int mysqlSyncPoolSize = 4;
    @ConfigEntry.Category(value = "sync")
    public int mysqlSyncConnectTimeoutMs = 5000;
    @ConfigEntry.Category(value = "sponsor")
    @Tooltip(count = 2)
    public String sponsorListUrl = "";
    @ConfigEntry.Category(value = "progression")
    public boolean enableProgressionSystem = false;
    @ConfigEntry.Category(value = "progression")
    public boolean progressionSyncServerEnabled = false;
    @ConfigEntry.Category(value = "progression")
    public boolean enableWeeklyTasks = true;
    @ConfigEntry.Category(value = "progression")
    public int dailyTaskCount = 6;
    @ConfigEntry.Category(value = "progression")
    public int weeklyTaskCount = 6;
    @ConfigEntry.Category(value = "skin")
    public boolean isItemSkinEnabled = true;
    @ConfigEntry.Category(value = "skin")
    public boolean isItemSkinManagementEnabled = false;
    @ConfigEntry.Category(value = "skin")
    public boolean itemSkinSyncServerEnabled = false;
    @ConfigEntry.Category(value = "afk")
    public boolean afkKickEnabled = true;
    @ConfigEntry.Category(value = "afk")
    public boolean afkDeathEnabled = true;
    @ConfigEntry.Category(value = "afk")
    public int afkThresholdSeconds = (int) (4.5 * 60);
    @ConfigEntry.Category(value = "afk")
    public int afkDeathSeconds = (int) (5 * 60);
    @ConfigEntry.Category(value = "afk")
    public int afkWarningSeconds = 4 * 60;
    @ConfigEntry.Category(value = "afk")
    public int afkSleepySeconds = 3 * 60;
    @ConfigEntry.Category(value = "friendly_teammate_kill")
    public boolean teamKillViolationEnabled = false;
    @ConfigEntry.Category(value = "friendly_teammate_kill")
    public int teamKillViolationThreshold = 2;
    @ConfigEntry.Category(value = "friendly_teammate_kill")
    public int teamKillViolationWindowSeconds = 60;
    @ConfigEntry.Category(value = "friendly_teammate_kill")
    public String teamKillViolationMcFunction = "starrailexpress:teamkill_violation";
    public boolean enableRoster = true;
    public static boolean isUltraPerfMode() { return SREClientConfig.instance().ultraPerfMode; }
    public void reload() {
        HANDLER.load();
        instance().init();
    }
    public void reset() { HANDLER.reset(); }
    boolean applyMigrations() {
        boolean changed = false;
        if (!migratedWeaponCooldowns) {
            // AutoConfig keeps the values written by earlier releases. Migrate only their defaults, once.
            if (grenadeCooldown == 300) grenadeCooldown = 30;
            if (psychoModeCooldown == 275) psychoModeCooldown = 230;
            migratedWeaponCooldowns = true;
            changed = true;
        }
        if (!migratedCooldownDefaultsV2) {
            if (psychoModeCooldown == 90 || psychoModeCooldown == 275) psychoModeCooldown = 230;
            if (psychoGlobalCooldown == 20) psychoGlobalCooldown = 15;
            if (blackoutCooldownGlobal == 40) blackoutCooldownGlobal = 70;
            migratedCooldownDefaultsV2 = true;
            changed = true;
        }
        if (!migratedPassiveMoneyInterval) {
            if (passiveMoneyInterval == 15) passiveMoneyInterval = 30;
            migratedPassiveMoneyInterval = true;
            changed = true;
        }
        if (!migratedChatReplayDefaults) {
            sendChatReplayOnGameEnd = true;
            sendSpectatorReplayEventsToChat = true;
            migratedChatReplayDefaults = true;
            changed = true;
        }
        return changed;
    }
    public void init() {
        if (applyMigrations()) {
            HANDLER.save();
        }
    }
    public static SREConfig instance() { return HANDLER.instance(); }
    public ArrayList<AutoPresetInfo> getDefaultAutoPresetInfos() {
        ArrayList<AutoPresetInfo> arr = new ArrayList<>();
        arr.add(new AutoPresetInfo("low_level", 3));
        arr.add(new AutoPresetInfo("medium_level", 5));
        arr.add(new AutoPresetInfo("high_level", 5));
        return arr;
    }
}
