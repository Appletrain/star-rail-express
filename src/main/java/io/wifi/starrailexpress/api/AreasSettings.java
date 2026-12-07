// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import java.util.ArrayList;
import io.wifi.ConfigCompact.annotation.Category;
import io.wifi.ConfigCompact.annotation.ConfigSync;
import io.wifi.starrailexpress.api.AreasSettingUtils.StoreableAABB;
import io.wifi.starrailexpress.api.AreasSettingUtils.StoreableVec3;
import io.wifi.starrailexpress.game.data.MapStatusBarType;
public class AreasSettings {
    public AreasSettings() {
    }
    public static record MapBlockedBlockSetting(String blockId, int deathTimeForInnocent, int deathTimeForKillers) {
    }
    public static enum FogShape {
        SPHERE, CYLINDER
    }
    public static enum MinecraftWeather {
        clear, rain, thunder
    }
    public static enum BackgroundAmbienceSound {
        train, wind, sand_storm, snow_storm, circus, flower_sea, indoor_music
    }
    @Category("map")
    public boolean noReset = false;
    @Category("map")
    public boolean mustCopy = false;
    @Category("action")
    @ConfigSync(shouldSync = true)
    public boolean canJump = false;
    @Category("action")
    public boolean canInLava = true;
    @Category("action")
    public boolean canSwim = false;
    @Category("action")
    public int deadInDarknessTime = 0;
    @Category("action")
    public ArrayList<MapBlockedBlockSetting> bannedBlock = new ArrayList<>();
    @Category("action")
    public boolean canSimpleSwim = true;
    @Category("action")
    public boolean canUnderWater = true;
    @Category("action")
    public boolean allowInDeepWater = true;
    @Category("action")
    public boolean enableOxygenDrowning = false;
    @Category("action")
    public boolean killerNoDrowing = true;
    @Category("action")
    public ArrayList<String> mobEffects = new ArrayList<>();
    @Category("action")
    public boolean minigameQuestEnabled = false;
    @Category("action")
    public double gravityModifier = 0;
    @Category("action")
    public int fallToDeathHeight = 0;
    @Category("action")
    public MapStatusBarType mapStatusBar = MapStatusBarType.NONE;
    @Category("action")
    public java.util.List<String> initialItems = new java.util.ArrayList<>();
    @Category("visual")
    public boolean snowEnabled = false;
    @Category("visual")
    public boolean sandEnabled = false;
    @Category("visual")
    public boolean fogEnabled = true;
    @Category("visual")
    public float fogEnd = 100.0f;
    @Category("visual")
    public FogShape fogShape = FogShape.SPHERE;
    @Category("visual")
    public MinecraftWeather weather = MinecraftWeather.clear;
    @Category("visual")
    public long time = 18000;
    @Category("visual")
    public boolean daylightCycle = false;
    @Category("visual")
    public boolean weatherCycle = false;
    @Category("sound")
    public boolean haveOutsideSound = false;
    @Category("sound")
    public BackgroundAmbienceSound sceneOutsideSound = BackgroundAmbienceSound.train;
    @Category("meeting")
    public boolean meetingEnabled = false;
    @Category("meeting")
    public boolean meetingNoReporter = false;
    @Category("meeting")
    public boolean meetingVoteEnabled = false;
    public enum VoteResultProcessor {
        KILL, FORCE_KILL, GLOWING, FUNCTION
    }
    @Category("meeting")
    public VoteResultProcessor meetingVoteProcessor = VoteResultProcessor.GLOWING;
    @Category("meeting")
    public int meetingVoteProcessorGlowingTime = 60;
    @Category("meeting")
    public String meetingVoteProcessorFunction = "sre:meeting_vote_result";
    @Category("meeting")
    public StoreableVec3 meetingPosition = new StoreableVec3(0, 0, 0);
    @Category("meeting")
    public StoreableAABB meetingChairScanBox = new StoreableAABB(-12, -3, -12, 12, 3, 12);
    @Category("meeting")
    public int meetingDiscussSeconds = 60;
    @Category("meeting")
    public int meetingCooldownSeconds = 90;
    @Category("meeting")
    public int meetingStartCooldown = 30;
    @Category("meeting")
    public int meetingSpeakCooldownSeconds = 5;
    @Category("meeting")
    public boolean bellMeetingEnabled = false;
    @Category("meeting")
    public int bellMeetingStartCooldown = 120;
    @Category("meeting")
    public int bellMeetingCooldown = 120;
}
