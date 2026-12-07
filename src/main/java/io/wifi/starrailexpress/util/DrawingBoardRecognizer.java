// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;
import io.wifi.utils.ai.SimpleKNN;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
public class DrawingBoardRecognizer {
    private static DrawingBoardRecognizer instance;
    private final SimpleKNN knn;
    private final Map<Integer, byte[][]> categoryPatterns = new HashMap<>();
    private final Map<Integer, Integer> categoryEffectiveColorCount = new HashMap<>();
    public static final int UNKNOWN = -1;
    private static class PixelValidationResult {
        final boolean passed;
        final double extraPixelRatio;
        final double missingPixelRatio;
        PixelValidationResult(boolean passed, double extraPixelRatio, double missingPixelRatio) {
            this.passed = passed;
            this.extraPixelRatio = extraPixelRatio;
            this.missingPixelRatio = missingPixelRatio;
        }
    }
    public static class RecognizeResult {
        public final int category;
        public final int closestCategory;
        public final String hint;
        public final int voteCount;
        public final int totalVotes;
        public final double similarity;
        public RecognizeResult(int category, int closestCategory, String hint, int voteCount, int totalVotes) {
            this(category, closestCategory, hint, voteCount, totalVotes, 0.0);
        }
        public RecognizeResult(int category) { this(category, category, "", 0, 0, 0.0); }
        public RecognizeResult(int category, int closestCategory, String hint) {
            this(category, closestCategory, hint, 0, 0, 0.0);
        }
        public RecognizeResult(int category, int closestCategory, String hint, int voteCount, int totalVotes, double similarity) {
            this.category = category;
            this.closestCategory = closestCategory;
            this.hint = hint;
            this.voteCount = voteCount;
            this.totalVotes = totalVotes;
            this.similarity = similarity;
        }
        public RecognizeResult(int category, double similarity) { this(category, category, "", 0, 0, similarity); }
    }
    public static final int KNIFE = 0;
    public static final int CROWBAR = 1;
    public static final int FIRECRACKER = 2;
    public static final int REVOLVER = 3;
    public static final int NOTE = 4;
    public static final int BODY_BAG = 5;
    public static final int DEFENSE_VIAL = 6;
    public static final int ANTIDOTE = 7;
    public static final int TOXIN = 8;
    public static final int CATALYST = 9;
    public static final int BOTTLE_OF_WATER = 10;
    public static final int LINGSHI = 11;
    public static final int KUNAI = 12;
    public static final int SHURIKEN = 13;
    public static final int HANDCUFFS = 14;
    public static final int NIGHT_VISION = 15;
    public static final int DIVING_HELMET = 16;
    public static final int DIVING_BOOTS = 17;
    public static final int MASTER_KEY_P = 18;
    public static final int DEFIBRILLATOR = 19;
    public static final int BOXING_GLOVE = 20;
    public static final int ANTIDOTE_REAGENT = 21;
    public static final int SMOKE_GRENADE = 22;
    public static final int FLASH_GRENADE = 23;
    public static final int REPAIR_TOOL = 24;
    public static final int SCREWDRIVER = 25;
    public static final int ALARM_TRAP = 26;
    public static final int DELIVERY_BOX = 27;
    public static final int HALLUCINATION = 28;
    public static final int MINT_CANDIES = 29;
    public static final int WHEELCHAIR = 31;
    public static final int SHORT_SHOTGUN = 32;
    public static final int BATON = 33;
    public static final int RADIO = 34;
    public static final int MONITORING_TERMINAL = 35;
    public static final int LOCK = 36;
    public static final int POCKET_WATCH = 37;
    public static final int VITAMIN = 38;
    public static final int FIRE_AXE = 39;
    public static final int THROWING_KNIFE = 40;
    public static final int ROPE = 41;
    public static final int EXTINGUISHER = 42;
    public static final int PASSBOOK = 43;
    public static final int TIME_STOP_CLOCK = 44;
    public static final int SHISYE = 45;
    public static final int PROBLEM_SET = 46;
    public static final int POISON_VIAL = 47;
    public static final int PAPERCLIP = 48;
    public static final int DECOY_GRENADE = 49;
    public static final int CATEGORY_COUNT = 49;
    private static final Map<Integer, Item> CATEGORY_TO_ITEM = new HashMap<>();
    static {
        CATEGORY_TO_ITEM.put(KNIFE, findItem("trainmurdermystery", "knife"));
        CATEGORY_TO_ITEM.put(CROWBAR, findItem("trainmurdermystery", "crowbar"));
        CATEGORY_TO_ITEM.put(FIRECRACKER, findItem("trainmurdermystery", "firecracker"));
        CATEGORY_TO_ITEM.put(REVOLVER, findItem("trainmurdermystery", "revolver"));
        CATEGORY_TO_ITEM.put(NOTE, findItem("trainmurdermystery", "note"));
        CATEGORY_TO_ITEM.put(BODY_BAG, findItem("trainmurdermystery", "body_bag"));
        CATEGORY_TO_ITEM.put(DEFENSE_VIAL, findItem("trainmurdermystery", "defense_vial"));
        CATEGORY_TO_ITEM.put(POISON_VIAL, findItem("trainmurdermystery", "poison_vial"));
        CATEGORY_TO_ITEM.put(ANTIDOTE, findItem("noellesroles", "antidote"));
        CATEGORY_TO_ITEM.put(TOXIN, findItem("noellesroles", "toxin"));
        CATEGORY_TO_ITEM.put(CATALYST, findItem("noellesroles", "catalyst"));
        CATEGORY_TO_ITEM.put(BOTTLE_OF_WATER, findItem("noellesroles", "a_bottle_of_water"));
        CATEGORY_TO_ITEM.put(LINGSHI, findItem("noellesroles", "lingshi"));
        CATEGORY_TO_ITEM.put(KUNAI, findItem("noellesroles", "ninja_knife"));
        CATEGORY_TO_ITEM.put(SHURIKEN, findItem("noellesroles", "ninja_shuriken"));
        CATEGORY_TO_ITEM.put(HANDCUFFS, findItem("noellesroles", "handcuffs"));
        CATEGORY_TO_ITEM.put(NIGHT_VISION, findItem("noellesroles", "night_vision_glasses"));
        CATEGORY_TO_ITEM.put(DIVING_HELMET, findItem("noellesroles", "diving_helmet"));
        CATEGORY_TO_ITEM.put(DIVING_BOOTS, findItem("noellesroles", "diving_boots"));
        CATEGORY_TO_ITEM.put(MASTER_KEY_P, findItem("noellesroles", "master_key_p"));
        CATEGORY_TO_ITEM.put(DEFIBRILLATOR, findItem("noellesroles", "defibrillator"));
        CATEGORY_TO_ITEM.put(BOXING_GLOVE, findItem("noellesroles", "boxing_glove"));
        CATEGORY_TO_ITEM.put(ANTIDOTE_REAGENT, findItem("noellesroles", "antidote_reagent"));
        CATEGORY_TO_ITEM.put(SMOKE_GRENADE, findItem("noellesroles", "smoke_grenade"));
        CATEGORY_TO_ITEM.put(FLASH_GRENADE, findItem("noellesroles", "flash_grenade"));
        CATEGORY_TO_ITEM.put(REPAIR_TOOL, findItem("noellesroles", "reinforcement"));
        CATEGORY_TO_ITEM.put(SCREWDRIVER, findItem("noellesroles", "screwdriver"));
        CATEGORY_TO_ITEM.put(ALARM_TRAP, findItem("noellesroles", "alarm_trap"));
        CATEGORY_TO_ITEM.put(DELIVERY_BOX, findItem("noellesroles", "delivery_box"));
        CATEGORY_TO_ITEM.put(HALLUCINATION, findItem("noellesroles", "hallucination_bottle"));
        CATEGORY_TO_ITEM.put(MINT_CANDIES, findItem("noellesroles", "mint_candies"));
        CATEGORY_TO_ITEM.put(WHEELCHAIR, findItem("noellesroles", "wheelchair"));
        CATEGORY_TO_ITEM.put(SHORT_SHOTGUN, findItem("noellesroles", "short_shotgun"));
        CATEGORY_TO_ITEM.put(BATON, findItem("noellesroles", "baton"));
        CATEGORY_TO_ITEM.put(RADIO, findItem("noellesroles", "radio"));
        CATEGORY_TO_ITEM.put(MONITORING_TERMINAL, findItem("noellesroles", "monitoring_terminal"));
        CATEGORY_TO_ITEM.put(LOCK, findItem("noellesroles", "lock"));
        CATEGORY_TO_ITEM.put(POCKET_WATCH, findItem("noellesroles", "pocket_watch"));
        CATEGORY_TO_ITEM.put(VITAMIN, findItem("noellesroles", "alchemist_buff_potion"));
        CATEGORY_TO_ITEM.put(FIRE_AXE, findItem("noellesroles", "fire_axe"));
        CATEGORY_TO_ITEM.put(THROWING_KNIFE, findItem("noellesroles", "throwing_knife"));
        CATEGORY_TO_ITEM.put(ROPE, findItem("noellesroles", "rope"));
        CATEGORY_TO_ITEM.put(EXTINGUISHER, findItem("noellesroles", "extinguisher"));
        CATEGORY_TO_ITEM.put(PASSBOOK, findItem("noellesroles", "passbook"));
        CATEGORY_TO_ITEM.put(TIME_STOP_CLOCK, findItem("noellesroles", "time_stop_clock"));
        CATEGORY_TO_ITEM.put(SHISYE, findItem("noellesroles", "shisiye"));
        CATEGORY_TO_ITEM.put(PROBLEM_SET, findItem("noellesroles", "problem_set"));
        CATEGORY_TO_ITEM.put(PAPERCLIP, findItem("noellesroles", "noell_paperclip"));
        CATEGORY_TO_ITEM.put(DECOY_GRENADE, findItem("noellesroles", "decoy_grenade"));
    }
    private static Item findItem(String modId, String itemName) {
        try {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(modId, itemName);
            return BuiltInRegistries.ITEM.get(id);
        } catch (Exception e) { return null; }
    }
    private DrawingBoardRecognizer() {
        this.knn = new SimpleKNN(3);
        initializeTrainingData();
        initializeMoreTrainingVariants();
        computeCategoryColorCounts();
    }
    public static DrawingBoardRecognizer getInstance() {
        if (instance == null) { instance = new DrawingBoardRecognizer(); }
        return instance;
    }
    private void initializeTrainingData() {
        byte[][] knife = loadPattern("createKnifePattern");
        knn.addSample(SimpleKNN.matrixToFeature(knife), KNIFE);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createKnifePattern2")), KNIFE);
        categoryPatterns.put(KNIFE, knife);
        byte[][] crowbar = loadPattern("createCrowbarPattern");
        knn.addSample(SimpleKNN.matrixToFeature(crowbar), CROWBAR);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createCrowbarPattern2")), CROWBAR);
        categoryPatterns.put(CROWBAR, crowbar);
        byte[][] firecracker = loadPattern("createFirecrackerPattern");
        knn.addSample(SimpleKNN.matrixToFeature(firecracker), FIRECRACKER);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createFirecrackerPattern2")), FIRECRACKER);
        categoryPatterns.put(FIRECRACKER, firecracker);
        byte[][] revolver = loadPattern("createRevolverPattern");
        knn.addSample(SimpleKNN.matrixToFeature(revolver), REVOLVER);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createRevolverPattern2")), REVOLVER);
        categoryPatterns.put(REVOLVER, revolver);
        byte[][] note = loadPattern("createNotePattern");
        knn.addSample(SimpleKNN.matrixToFeature(note), NOTE);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createNotePattern2")), NOTE);
        categoryPatterns.put(NOTE, note);
        byte[][] bodyBag = loadPattern("createBodyBagPattern");
        knn.addSample(SimpleKNN.matrixToFeature(bodyBag), BODY_BAG);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createBodyBagPattern2")), BODY_BAG);
        categoryPatterns.put(BODY_BAG, bodyBag);
        byte[][] defenseVial = loadPattern("createDefenseVialPattern");
        knn.addSample(SimpleKNN.matrixToFeature(defenseVial), DEFENSE_VIAL);
        categoryPatterns.put(DEFENSE_VIAL, defenseVial);
        byte[][] poisonVial = loadPattern("createPoisonVialPattern");
        knn.addSample(SimpleKNN.matrixToFeature(poisonVial), POISON_VIAL);
        categoryPatterns.put(POISON_VIAL, poisonVial);
        byte[][] antidote = loadPattern("createAntidotePattern");
        knn.addSample(SimpleKNN.matrixToFeature(antidote), ANTIDOTE);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createAntidotePattern2")), ANTIDOTE);
        categoryPatterns.put(ANTIDOTE, antidote);
        byte[][] toxin = loadPattern("createToxinPattern");
        knn.addSample(SimpleKNN.matrixToFeature(toxin), TOXIN);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createToxinPattern2")), TOXIN);
        categoryPatterns.put(TOXIN, toxin);
        byte[][] catalyst = loadPattern("createCatalystPattern");
        knn.addSample(SimpleKNN.matrixToFeature(catalyst), CATALYST);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createCatalystPattern2")), CATALYST);
        categoryPatterns.put(CATALYST, catalyst);
        byte[][] bottle = loadPattern("createBottlePattern");
        knn.addSample(SimpleKNN.matrixToFeature(bottle), BOTTLE_OF_WATER);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createBottlePattern2")), BOTTLE_OF_WATER);
        categoryPatterns.put(BOTTLE_OF_WATER, bottle);
        byte[][] lingshi = loadPattern("createLingshiPattern");
        knn.addSample(SimpleKNN.matrixToFeature(lingshi), LINGSHI);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createLingshiPattern2")), LINGSHI);
        categoryPatterns.put(LINGSHI, lingshi);
        byte[][] kunai = loadPattern("createKunaiPattern");
        knn.addSample(SimpleKNN.matrixToFeature(kunai), KUNAI);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createKunaiPattern2")), KUNAI);
        categoryPatterns.put(KUNAI, kunai);
        byte[][] shuriken = loadPattern("createShurikenPattern");
        knn.addSample(SimpleKNN.matrixToFeature(shuriken), SHURIKEN);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createShurikenPattern2")), SHURIKEN);
        categoryPatterns.put(SHURIKEN, shuriken);
        byte[][] handcuffs = loadPattern("createHandcuffsPattern");
        knn.addSample(SimpleKNN.matrixToFeature(handcuffs), HANDCUFFS);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createHandcuffsPattern2")), HANDCUFFS);
        categoryPatterns.put(HANDCUFFS, handcuffs);
        byte[][] nightVision = loadPattern("createNightVisionPattern");
        knn.addSample(SimpleKNN.matrixToFeature(nightVision), NIGHT_VISION);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createNightVisionPattern2")), NIGHT_VISION);
        categoryPatterns.put(NIGHT_VISION, nightVision);
        byte[][] divingHelmet = loadPattern("createDivingHelmetPattern");
        knn.addSample(SimpleKNN.matrixToFeature(divingHelmet), DIVING_HELMET);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createDivingHelmetPattern2")), DIVING_HELMET);
        categoryPatterns.put(DIVING_HELMET, divingHelmet);
        byte[][] divingBoots = loadPattern("createDivingBootsPattern");
        knn.addSample(SimpleKNN.matrixToFeature(divingBoots), DIVING_BOOTS);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createDivingBootsPattern2")), DIVING_BOOTS);
        categoryPatterns.put(DIVING_BOOTS, divingBoots);
        byte[][] masterKey = loadPattern("createMasterKeyPPattern");
        knn.addSample(SimpleKNN.matrixToFeature(masterKey), MASTER_KEY_P);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createMasterKeyPPattern2")), MASTER_KEY_P);
        categoryPatterns.put(MASTER_KEY_P, masterKey);
        byte[][] defib = loadPattern("createDefibrillatorPattern");
        knn.addSample(SimpleKNN.matrixToFeature(defib), DEFIBRILLATOR);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createDefibrillatorPattern2")), DEFIBRILLATOR);
        categoryPatterns.put(DEFIBRILLATOR, defib);
        byte[][] boxingGlove = loadPattern("createBoxingGlovePattern");
        knn.addSample(SimpleKNN.matrixToFeature(boxingGlove), BOXING_GLOVE);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createBoxingGlovePattern2")), BOXING_GLOVE);
        categoryPatterns.put(BOXING_GLOVE, boxingGlove);
        byte[][] antidoteReagent = loadPattern("createAntidoteReagentPattern");
        knn.addSample(SimpleKNN.matrixToFeature(antidoteReagent), ANTIDOTE_REAGENT);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createAntidoteReagentPattern2")), ANTIDOTE_REAGENT);
        categoryPatterns.put(ANTIDOTE_REAGENT, antidoteReagent);
        byte[][] smokeGrenade = loadPattern("createSmokeGrenadePattern");
        knn.addSample(SimpleKNN.matrixToFeature(smokeGrenade), SMOKE_GRENADE);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createSmokeGrenadePattern2")), SMOKE_GRENADE);
        categoryPatterns.put(SMOKE_GRENADE, smokeGrenade);
        byte[][] flashGrenade = loadPattern("createFlashGrenadePattern");
        knn.addSample(SimpleKNN.matrixToFeature(flashGrenade), FLASH_GRENADE);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createFlashGrenadePattern2")), FLASH_GRENADE);
        categoryPatterns.put(FLASH_GRENADE, flashGrenade);
        byte[][] repairTool = loadPattern("createRepairToolPattern");
        knn.addSample(SimpleKNN.matrixToFeature(repairTool), REPAIR_TOOL);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createRepairToolPattern2")), REPAIR_TOOL);
        categoryPatterns.put(REPAIR_TOOL, repairTool);
        byte[][] screwdriver = loadPattern("createScrewdriverPattern");
        knn.addSample(SimpleKNN.matrixToFeature(screwdriver), SCREWDRIVER);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createScrewdriverPattern2")), SCREWDRIVER);
        categoryPatterns.put(SCREWDRIVER, screwdriver);
        byte[][] alarmTrap = loadPattern("createAlarmTrapPattern");
        knn.addSample(SimpleKNN.matrixToFeature(alarmTrap), ALARM_TRAP);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createAlarmTrapPattern2")), ALARM_TRAP);
        categoryPatterns.put(ALARM_TRAP, alarmTrap);
        byte[][] deliveryBox = loadPattern("createDeliveryBoxPattern");
        knn.addSample(SimpleKNN.matrixToFeature(deliveryBox), DELIVERY_BOX);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createDeliveryBoxPattern2")), DELIVERY_BOX);
        categoryPatterns.put(DELIVERY_BOX, deliveryBox);
        byte[][] hallucination = loadPattern("createHallucinationPattern");
        knn.addSample(SimpleKNN.matrixToFeature(hallucination), HALLUCINATION);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createHallucinationPattern2")), HALLUCINATION);
        categoryPatterns.put(HALLUCINATION, hallucination);
        byte[][] mintCandies = loadPattern("createMintCandiesPattern");
        knn.addSample(SimpleKNN.matrixToFeature(mintCandies), MINT_CANDIES);
        knn.addSample(SimpleKNN.matrixToFeature(createMintCandiesPattern2()), MINT_CANDIES);
        categoryPatterns.put(MINT_CANDIES, mintCandies);
        byte[][] wheelchair = loadPattern("createWheelchairPattern");
        knn.addSample(SimpleKNN.matrixToFeature(wheelchair), WHEELCHAIR);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createWheelchairPattern2")), WHEELCHAIR);
        categoryPatterns.put(WHEELCHAIR, wheelchair);
        byte[][] shotgun = loadPattern("createShortShotgunPattern");
        knn.addSample(SimpleKNN.matrixToFeature(shotgun), SHORT_SHOTGUN);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createShortShotgunPattern2")), SHORT_SHOTGUN);
        categoryPatterns.put(SHORT_SHOTGUN, shotgun);
        byte[][] baton = loadPattern("createBatonPattern");
        knn.addSample(SimpleKNN.matrixToFeature(baton), BATON);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createBatonPattern2")), BATON);
        categoryPatterns.put(BATON, baton);
        byte[][] radio = loadPattern("createRadioPattern");
        knn.addSample(SimpleKNN.matrixToFeature(radio), RADIO);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createRadioPattern2")), RADIO);
        categoryPatterns.put(RADIO, radio);
        byte[][] monitor = loadPattern("createMonitoringTerminalPattern");
        knn.addSample(SimpleKNN.matrixToFeature(monitor), MONITORING_TERMINAL);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createMonitoringTerminalPattern2")), MONITORING_TERMINAL);
        categoryPatterns.put(MONITORING_TERMINAL, monitor);
        byte[][] lock = loadPattern("createLockPattern");
        knn.addSample(SimpleKNN.matrixToFeature(lock), LOCK);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createLockPattern2")), LOCK);
        categoryPatterns.put(LOCK, lock);
        byte[][] pocketWatch = loadPattern("createPocketWatchPattern");
        knn.addSample(SimpleKNN.matrixToFeature(pocketWatch), POCKET_WATCH);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createPocketWatchPattern2")), POCKET_WATCH);
        categoryPatterns.put(POCKET_WATCH, pocketWatch);
        byte[][] vitamin = loadPattern("createVitaminPattern");
        knn.addSample(SimpleKNN.matrixToFeature(vitamin), VITAMIN);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createVitaminPattern2")), VITAMIN);
        categoryPatterns.put(VITAMIN, vitamin);
        byte[][] fireAxe = loadPattern("createFireAxePattern");
        knn.addSample(SimpleKNN.matrixToFeature(fireAxe), FIRE_AXE);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createFireAxePattern2")), FIRE_AXE);
        categoryPatterns.put(FIRE_AXE, fireAxe);
        byte[][] throwingKnife = loadPattern("createThrowingKnifePattern");
        knn.addSample(SimpleKNN.matrixToFeature(throwingKnife), THROWING_KNIFE);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createThrowingKnifePattern2")), THROWING_KNIFE);
        categoryPatterns.put(THROWING_KNIFE, throwingKnife);
        byte[][] rope = loadPattern("createRopePattern");
        knn.addSample(SimpleKNN.matrixToFeature(rope), ROPE);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createRopePattern2")), ROPE);
        categoryPatterns.put(ROPE, rope);
        byte[][] extinguisher = loadPattern("createExtinguisherPattern");
        knn.addSample(SimpleKNN.matrixToFeature(extinguisher), EXTINGUISHER);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createExtinguisherPattern2")), EXTINGUISHER);
        categoryPatterns.put(EXTINGUISHER, extinguisher);
        byte[][] passbook = loadPattern("createPassbookPattern");
        knn.addSample(SimpleKNN.matrixToFeature(passbook), PASSBOOK);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createPassbookPattern2")), PASSBOOK);
        categoryPatterns.put(PASSBOOK, passbook);
        byte[][] timeStopClock = loadPattern("createTimeStopClockPattern");
        knn.addSample(SimpleKNN.matrixToFeature(timeStopClock), TIME_STOP_CLOCK);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createTimeStopClockPattern2")), TIME_STOP_CLOCK);
        categoryPatterns.put(TIME_STOP_CLOCK, timeStopClock);
        byte[][] shisiye = loadPattern("createShisiyePattern");
        knn.addSample(SimpleKNN.matrixToFeature(shisiye), SHISYE);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createShisiyePattern2")), SHISYE);
        categoryPatterns.put(SHISYE, shisiye);
        byte[][] problemSet = loadPattern("createProblemSetPattern");
        knn.addSample(SimpleKNN.matrixToFeature(problemSet), PROBLEM_SET);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createProblemSetPattern2")), PROBLEM_SET);
        categoryPatterns.put(PROBLEM_SET, problemSet);
        byte[][] paperclip = loadPattern("createPaperclipPattern");
        knn.addSample(SimpleKNN.matrixToFeature(paperclip), PAPERCLIP);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createPaperclipPattern2")), PAPERCLIP);
        categoryPatterns.put(PAPERCLIP, paperclip);
        byte[][] decoyGrenade = loadPattern("createDecoyGrenadePattern");
        knn.addSample(SimpleKNN.matrixToFeature(decoyGrenade), DECOY_GRENADE);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createDecoyGrenadePattern2")), DECOY_GRENADE);
        categoryPatterns.put(DECOY_GRENADE, decoyGrenade);
    }
    private void initializeMoreTrainingVariants() {
        knn.addSample(SimpleKNN.matrixToFeature(createPaperclipPattern3()), PAPERCLIP);
        knn.addSample(SimpleKNN.matrixToFeature(loadPattern("createDecoyGrenadePattern3")), DECOY_GRENADE);
    }
    private byte[][] createEmptyCanvas() {
        byte[][] canvas = new byte[16][16];
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) { canvas[y][x] = (byte) COLOR_BACKGROUND_WHITE; }
        }
        return canvas;
    }
            private byte[][] createMintCandiesPattern2() {
        byte[][] p = createEmptyCanvas();
        p[2][9] = 3; p[2][6] = 3;
        p[3][10] = 3; p[3][9] = 3; p[3][8] = 3; p[3][7] = 3; p[3][6] = 3; p[3][5] = 3;
        p[4][11] = 3; p[4][10] = 3; p[4][9] = 3; p[4][8] = 1; p[4][7] = 1; p[4][6] = 1; p[4][5] = 3; p[4][4] = 3;
        p[5][12] = 3; p[5][11] = 3; p[5][10] = 1; p[5][9] = 3; p[5][8] = 1; p[5][7] = 1; p[5][6] = 3; p[5][5] = 3; p[5][4] = 3; p[5][3] = 3;
        p[6][13] = 3; p[6][12] = 3; p[6][11] = 3; p[6][10] = 3; p[6][9] = 3; p[6][8] = 1; p[6][7] = 3; p[6][6] = 3; p[6][5] = 3; p[6][4] = 1; p[6][3] = 3; p[6][2] = 3;
        p[7][12] = 3; p[7][11] = 3; p[7][10] = 3; p[7][9] = 1; p[7][8] = 3; p[7][7] = 3; p[7][6] = 3; p[7][5] = 1; p[7][4] = 1; p[7][3] = 3;
        p[8][12] = 3; p[8][11] = 3; p[8][10] = 1; p[8][9] = 3; p[8][8] = 3; p[8][7] = 3; p[8][6] = 1; p[8][5] = 3; p[8][4] = 3; p[8][3] = 3;
        p[9][13] = 3; p[9][12] = 3; p[9][11] = 3; p[9][10] = 3; p[9][9] = 3; p[9][8] = 3; p[9][7] = 1; p[9][6] = 3; p[9][5] = 3; p[9][4] = 3; p[9][3] = 3; p[9][2] = 3;
        p[10][12] = 3; p[10][11] = 3; p[10][10] = 3; p[10][9] = 3; p[10][8] = 1; p[10][7] = 3; p[10][6] = 3; p[10][5] = 3; p[10][4] = 3; p[10][3] = 3;
        p[11][11] = 3; p[11][10] = 3; p[11][9] = 1; p[11][8] = 1; p[11][7] = 1; p[11][6] = 3;
        p[12][10] = 3; p[12][9] = 3; p[12][8] = 3; p[12][7] = 3; p[12][6] = 3; p[12][5] = 3;
        p[13][9] = 3; p[13][6] = 3;
        return p;
    }
    private byte[][] createPaperclipPattern3() {
        byte[][] p = createEmptyCanvas();
        for (int y = 5; y < 10; y++) p[y][10] = 10;
        for (int x = 5; x < 11; x++) p[5][x] = 10;
        for (int y = 5; y < 10; y++) p[y][5] = 10;
        for (int x = 5; x < 11; x++) p[10][x] = 10;
        return p;
    }
    private static final int COLOR_BLACK = 0;
    private static final int COLOR_PALETTE_WHITE = 1;
    private static final int COLOR_BACKGROUND_WHITE = 16;
    private static final int COLOR_WHITE = COLOR_PALETTE_WHITE;
    private static final int COLOR_RED = 2;
    private static final int COLOR_GREEN = 3;
    private static final int COLOR_BLUE = 4;
    private static final int COLOR_YELLOW = 5;
    private static final int COLOR_GRAY = 10;
    private static final int COLOR_LIGHT_GRAY = 11;
    private static final int COLOR_DARK_RED = 12;
    private static final int COLOR_DARK_GREEN = 13;
    private static final int COLOR_DARK_BLUE = 14;
    private static final int COLOR_BROWN = 15;
    public int recognize(byte[][] pixels) {
        RecognizeResult result = recognizeWithHint(pixels);
        return result.category;
    }
    public RecognizeResult recognizeWithHint(byte[][] pixels) {
        if (pixels == null || pixels.length != 16 || pixels[0].length != 16) { return new RecognizeResult(UNKNOWN); }
        boolean allWhite = true;
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                if ((pixels[y][x] & 0xFF) != COLOR_BACKGROUND_WHITE) {
                    allWhite = false;
                    break;
                }
            }
            if (!allWhite) break;
        }
        if (allWhite) { return new RecognizeResult(UNKNOWN); }
        byte[][] normalizedPixels = normalizeColors(pixels);
        int exactMatch = checkExactMatch(normalizedPixels);
        if (exactMatch != UNKNOWN) { return new RecognizeResult(exactMatch, exactMatch, "", 0, 0, 100.0); }
        double[] features = SimpleKNN.matrixToFeature(normalizedPixels, true);
        Map<Integer, Integer> votes = new java.util.HashMap<>();
        Map<Integer, Integer> euclideanVotes = knn.getVotesByAlgorithm(features, "euclidean");
        for (Map.Entry<Integer, Integer> entry : euclideanVotes.entrySet()) {
            votes.put(entry.getKey(), votes.getOrDefault(entry.getKey(), 0) + entry.getValue() * 6);
        }
        Map<Integer, Integer> histogramVotes = knn.getVotesByAlgorithm(features, "histogram");
        for (Map.Entry<Integer, Integer> entry : histogramVotes.entrySet()) {
            votes.put(entry.getKey(), votes.getOrDefault(entry.getKey(), 0) + entry.getValue() * 5);
        }
        Map<Integer, Integer> colorCountVotes = knn.getVotesByAlgorithm(features, "colorCount");
        for (Map.Entry<Integer, Integer> entry : colorCountVotes.entrySet()) {
            votes.put(entry.getKey(), votes.getOrDefault(entry.getKey(), 0) + entry.getValue() * 3);
        }
        Map<Integer, Integer> shapeVotes = knn.getVotesByAlgorithm(features, "shape");
        for (Map.Entry<Integer, Integer> entry : shapeVotes.entrySet()) {
            votes.put(entry.getKey(), votes.getOrDefault(entry.getKey(), 0) + entry.getValue() * 3);
        }
        Map<Integer, Integer> shapeColorVotes = knn.getVotesByAlgorithm(features, "shapeColor");
        for (Map.Entry<Integer, Integer> entry : shapeColorVotes.entrySet()) {
            votes.put(entry.getKey(), votes.getOrDefault(entry.getKey(), 0) + entry.getValue() * 1);
        }
        Map<Integer, Integer> pureShapeVotes = knn.getVotesByAlgorithm(features, "pureShape");
        for (Map.Entry<Integer, Integer> entry : pureShapeVotes.entrySet()) {
            votes.put(entry.getKey(), votes.getOrDefault(entry.getKey(), 0) + entry.getValue() * 2);
        }
        Map<Integer, Integer> centroidVotes = knn.getVotesByAlgorithm(features, "centroid", 16, 16);
        for (Map.Entry<Integer, Integer> entry : centroidVotes.entrySet()) {
            votes.put(entry.getKey(), votes.getOrDefault(entry.getKey(), 0) + entry.getValue() * 1);
        }
        int totalVoteWeight = 0;
        for (int weight : votes.values()) { totalVoteWeight += weight; }
        int bestLabel = UNKNOWN;
        int bestCount = 0;
        for (Map.Entry<Integer, Integer> entry : votes.entrySet()) {
            if (entry.getValue() > bestCount) {
                bestCount = entry.getValue();
                bestLabel = entry.getKey();
            }
        }
        double bestVoteRatio = totalVoteWeight > 0 ? (double) bestCount / totalVoteWeight : 0.0;
        if (bestCount >= 2 && bestLabel != UNKNOWN) {
            int requiredColors = categoryEffectiveColorCount.getOrDefault(bestLabel, 1);
            if (requiredColors >= 2) {
                int userColors = countEffectiveColors(normalizedPixels);
                if (userColors < 2) {
                    bestCount = 1;
                    bestLabel = UNKNOWN;
                    bestVoteRatio = totalVoteWeight > 0 ? (double) bestCount / totalVoteWeight : 0.0;
                }
            }
        }
        if (bestCount >= 2) {
            double colorMismatchRatio = calculateColorMismatchRatio(normalizedPixels, bestLabel);
            if (colorMismatchRatio > 0.35) {
                bestCount = 1;
                bestVoteRatio = totalVoteWeight > 0 ? (double) bestCount / totalVoteWeight : 0.0;
            }
        }
        boolean pixelValidationPassed = true;
        PixelValidationResult validationResult = null;
        if (bestCount >= 2) {
            validationResult = validatePixelConstraints(normalizedPixels, bestLabel);
            pixelValidationPassed = validationResult.passed;
        }
        if (validationResult != null && !pixelValidationPassed && bestCount >= 2) {
            double extra = validationResult.extraPixelRatio;
            double missing = validationResult.missingPixelRatio;
            double major = Math.max(extra, missing);
            int reduction;
            if (extra >= missing) {
                reduction = (int) Math.ceil(extra * 12.0);
            } else { reduction = (int) Math.ceil(missing * 6.0); }
            if (reduction <= 0 && major > 0) reduction = 1;
            int minPredict = 2;
            int maxReductionAllowed = Math.max(0, bestCount - minPredict);
            reduction = Math.min(reduction, maxReductionAllowed);
            if (major >= 0.50 && maxReductionAllowed > 0) { reduction = Math.max(reduction, Math.min(2, maxReductionAllowed)); }
            bestCount = Math.max(minPredict, bestCount - reduction);
            bestVoteRatio = totalVoteWeight > 0 ? (double) bestCount / totalVoteWeight : 0.0;
        }
        double similarity = 0.0;
        if (totalVoteWeight > 0) {
            double countPart = (double) (bestCount - 2) / (15 - 2);
            countPart = Math.max(0.0, Math.min(1.0, countPart));
            double ratioPart = bestVoteRatio / 0.33;
            ratioPart = Math.max(0.0, Math.min(1.0, ratioPart));
            similarity = ((countPart + ratioPart) / 2.0) * 100.0;
            if (!pixelValidationPassed && bestCount >= 2) { similarity = similarity * 0.7; }
        }
        if (bestCount >= 15 && bestVoteRatio >= 0.33 && pixelValidationPassed) {
            return new RecognizeResult(bestLabel, bestLabel, "", bestCount, totalVoteWeight, 100.0);
        } else if (bestCount >= 2) {
            return new RecognizeResult(UNKNOWN, bestLabel, generateHintMessage(bestLabel), bestCount, totalVoteWeight, similarity);
        } else {
            return new RecognizeResult(UNKNOWN, UNKNOWN, "starrailexpress.drawing_board.hint.out_of_range", bestCount, totalVoteWeight, 0.0);
        }
    }
    private String generateHintMessage(int closestCategory) {
        if (closestCategory == -1) { return ""; }
        return "starrailexpress.drawing_board.hint.closest_category";
    }
    public static String getClosestCategoryTranslationKey(int closestCategory) {
        return "starrailexpress.drawing_board.hint.category_" + closestCategory;
    }
    public int getClosestCategory(byte[][] pixels) {
        if (pixels == null || pixels.length != 16 || pixels[0].length != 16) { return UNKNOWN; }
        boolean allWhite = true;
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                if ((pixels[y][x] & 0xFF) != COLOR_BACKGROUND_WHITE) {
                    allWhite = false;
                    break;
                }
            }
            if (!allWhite) break;
        }
        if (allWhite) { return UNKNOWN; }
        byte[][] normalizedPixels = normalizeColors(pixels);
        double[] features = SimpleKNN.matrixToFeature(normalizedPixels, true);
        int closestId = knn.getClosestCategory(features);
        if (closestId != UNKNOWN) {
            int requiredColors = categoryEffectiveColorCount.getOrDefault(closestId, 1);
            if (requiredColors >= 2) {
                int userColors = countEffectiveColors(normalizedPixels);
                if (userColors < 2) { return UNKNOWN; }
            }
        }
        return closestId;
    }
    private double calculateColorMismatchRatio(byte[][] input, int label) {
        byte[][] pattern = categoryPatterns.get(label);
        if (pattern == null) { return 0.0; }
        int coloredCount = 0;
        int mismatchCount = 0;
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int patternColor = pattern[y][x] & 0xFF;
                int inputColor = input[y][x] & 0xFF;
                boolean patternIsTransparent = patternColor == COLOR_BACKGROUND_WHITE;
                boolean inputIsTransparent = inputColor == COLOR_BACKGROUND_WHITE;
                if (!patternIsTransparent && !inputIsTransparent) {
                    coloredCount++;
                    if (!areColorsCompatible(patternColor, inputColor)) { mismatchCount++; }
                }
            }
        }
        if (coloredCount == 0) { return 0.0; }
        return (double) mismatchCount / coloredCount;
    }
    private PixelValidationResult validatePixelConstraints(byte[][] input, int label) {
        byte[][] pattern = categoryPatterns.get(label);
        if (pattern == null) { return new PixelValidationResult(true, 0, 0); }
        double maxExtraPixelRatio = 0.0;
        double maxMissingPixelRatio = 0.0;
        PixelValidationResult result = validatePixelConstraintsAtOffset(input, pattern, 0, 0);
        if (result.passed) { return result; }
        maxExtraPixelRatio = Math.max(maxExtraPixelRatio, result.extraPixelRatio);
        maxMissingPixelRatio = Math.max(maxMissingPixelRatio, result.missingPixelRatio);
        for (int offset = 1; offset <= 2; offset++) {
            result = validatePixelConstraintsAtOffset(input, pattern, -offset, 0);
            if (result.passed) { return result; }
            maxExtraPixelRatio = Math.max(maxExtraPixelRatio, result.extraPixelRatio);
            maxMissingPixelRatio = Math.max(maxMissingPixelRatio, result.missingPixelRatio);
            result = validatePixelConstraintsAtOffset(input, pattern, offset, 0);
            if (result.passed) { return result; }
            maxExtraPixelRatio = Math.max(maxExtraPixelRatio, result.extraPixelRatio);
            maxMissingPixelRatio = Math.max(maxMissingPixelRatio, result.missingPixelRatio);
            result = validatePixelConstraintsAtOffset(input, pattern, 0, -offset);
            if (result.passed) { return result; }
            maxExtraPixelRatio = Math.max(maxExtraPixelRatio, result.extraPixelRatio);
            maxMissingPixelRatio = Math.max(maxMissingPixelRatio, result.missingPixelRatio);
            result = validatePixelConstraintsAtOffset(input, pattern, 0, offset);
            if (result.passed) { return result; }
            maxExtraPixelRatio = Math.max(maxExtraPixelRatio, result.extraPixelRatio);
            maxMissingPixelRatio = Math.max(maxMissingPixelRatio, result.missingPixelRatio);
            result = validatePixelConstraintsAtOffset(input, pattern, -offset, -offset);
            if (result.passed) { return result; }
            maxExtraPixelRatio = Math.max(maxExtraPixelRatio, result.extraPixelRatio);
            maxMissingPixelRatio = Math.max(maxMissingPixelRatio, result.missingPixelRatio);
            result = validatePixelConstraintsAtOffset(input, pattern, offset, -offset);
            if (result.passed) { return result; }
            maxExtraPixelRatio = Math.max(maxExtraPixelRatio, result.extraPixelRatio);
            maxMissingPixelRatio = Math.max(maxMissingPixelRatio, result.missingPixelRatio);
            result = validatePixelConstraintsAtOffset(input, pattern, -offset, offset);
            if (result.passed) { return result; }
            maxExtraPixelRatio = Math.max(maxExtraPixelRatio, result.extraPixelRatio);
            maxMissingPixelRatio = Math.max(maxMissingPixelRatio, result.missingPixelRatio);
            result = validatePixelConstraintsAtOffset(input, pattern, offset, offset);
            if (result.passed) { return result; }
            maxExtraPixelRatio = Math.max(maxExtraPixelRatio, result.extraPixelRatio);
            maxMissingPixelRatio = Math.max(maxMissingPixelRatio, result.missingPixelRatio);
        }
        return new PixelValidationResult(false, maxExtraPixelRatio, maxMissingPixelRatio);
    }
    private PixelValidationResult validatePixelConstraintsAtOffset(byte[][] input, byte[][] pattern, int xOffset, int yOffset) {
        final double EXTRA_PIXEL_THRESHOLD = 0.50;
        final double MISSING_PIXEL_THRESHOLD = 0.50;
        final double COLOR_MISMATCH_THRESHOLD = 0.40;
        int patternTransparentCount = 0;
        int extraColorCount = 0;
        int patternColoredCount = 0;
        int missingColorCount = 0;
        int colorMismatchCount = 0;
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int patternX = x - xOffset;
                int patternY = y - yOffset;
                if (patternX < 0 || patternX >= 16 || patternY < 0 || patternY >= 16) {
                    int inputColor = input[y][x] & 0xFF;
                    boolean inputIsTransparent = inputColor == 16;
                    patternTransparentCount++;
                    if (!inputIsTransparent) { extraColorCount++; }
                    continue;
                }
                int patternColor = pattern[patternY][patternX] & 0xFF;
                int inputColor = input[y][x] & 0xFF;
                boolean patternIsTransparent = patternColor == COLOR_BACKGROUND_WHITE;
                boolean inputIsTransparent = inputColor == COLOR_BACKGROUND_WHITE;
                if (patternIsTransparent) {
                    patternTransparentCount++;
                    if (!inputIsTransparent) { extraColorCount++; }
                } else {
                    patternColoredCount++;
                    if (inputIsTransparent) {
                        missingColorCount++;
                    } else {
                        if (!areColorsCompatible(patternColor, inputColor)) { colorMismatchCount++; }
                    }
                }
            }
        }
        double extraPixelRatio = 0.0;
        double missingPixelRatio = 0.0;
        boolean passed = true;
        if (patternTransparentCount > 0) {
            double actualExtraRatio = (double) extraColorCount / patternTransparentCount;
            if (actualExtraRatio > EXTRA_PIXEL_THRESHOLD) {
                extraPixelRatio = actualExtraRatio - EXTRA_PIXEL_THRESHOLD;
                passed = false;
            }
        }
        if (patternColoredCount > 0) {
            double actualMissingRatio = (double) missingColorCount / patternColoredCount;
            if (actualMissingRatio > MISSING_PIXEL_THRESHOLD) {
                missingPixelRatio = actualMissingRatio - MISSING_PIXEL_THRESHOLD;
                passed = false;
            }
        }
        if (patternColoredCount > 0) {
            double colorMismatchRatio = (double) colorMismatchCount / patternColoredCount;
            if (colorMismatchRatio > COLOR_MISMATCH_THRESHOLD) { return new PixelValidationResult(false, 0, 0); }
        }
        return new PixelValidationResult(passed, extraPixelRatio, missingPixelRatio);
    }
    private byte[][] normalizeColors(byte[][] pixels) {
        byte[][] result = createEmptyCanvas();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int color = pixels[y][x] & 0xFF;
                int normalized = color;
                if (color == COLOR_GRAY) { normalized = COLOR_LIGHT_GRAY; }
                else if (color == COLOR_DARK_RED) { normalized = COLOR_BROWN; }
                else if (color == COLOR_DARK_BLUE) { normalized = COLOR_BLUE; }
                else if (color == COLOR_DARK_GREEN) { normalized = COLOR_GREEN; }
                result[y][x] = (byte) normalized;
            }
        }
        return result;
    }
    private static int normalizeColor(int color) {
        if (color == COLOR_GRAY) return COLOR_LIGHT_GRAY;
        if (color == COLOR_DARK_RED) return COLOR_BROWN;
        if (color == COLOR_DARK_BLUE) return COLOR_BLUE;
        if (color == COLOR_DARK_GREEN) return COLOR_GREEN;
        return color;
    }
    private static int countEffectiveColors(byte[][] canvas) {
        Set<Integer> colors = new HashSet<>();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int color = canvas[y][x] & 0xFF;
                if (color != COLOR_BACKGROUND_WHITE) { colors.add(normalizeColor(color)); }
            }
        }
        return colors.size();
    }
    private void computeCategoryColorCounts() {
        for (Map.Entry<Integer, byte[][]> entry : categoryPatterns.entrySet()) {
            int category = entry.getKey();
            byte[][] pattern = entry.getValue();
            int count = countEffectiveColors(pattern);
            categoryEffectiveColorCount.put(category, count);
        }
    }
    public static Item getItemForCategory(int category) { return CATEGORY_TO_ITEM.get(category); }
    public static String getTranslationKey(int category) {
        if (category == UNKNOWN) return "starrailexpress.drawing_board.recognize.unknown";
        return "starrailexpress.drawing_board.recognize.item_" + category;
    }
    public static String getCategoryName(int category) { return getTranslationKey(category); }
    public static int getCategoryCount() { return CATEGORY_COUNT; }
    public byte[][] getPatternForCategory(int category) {
        byte[][] original = categoryPatterns.get(category);
        if (original == null) return null;
        byte[][] copy = createEmptyCanvas();
        for (int y = 0; y < 16; y++) { System.arraycopy(original[y], 0, copy[y], 0, 16); }
        return copy;
    }
    public int[] getAvailableCategories() { return categoryPatterns.keySet().stream().mapToInt(Integer::intValue).toArray(); }
    private boolean areColorsCompatible(int color1, int color2) {
        int norm1 = normalizeColorGroup(color1);
        int norm2 = normalizeColorGroup(color2);
        return norm1 == norm2;
    }
    private int normalizeColorGroup(int color) {
        if (color == COLOR_GRAY) { return COLOR_LIGHT_GRAY; }
        if (color == COLOR_DARK_RED) { return COLOR_BROWN; }
        if (color == COLOR_DARK_BLUE) { return COLOR_BLUE; }
        if (color == COLOR_DARK_GREEN) { return COLOR_GREEN; }
        return color;
    }
    private int checkExactMatch(byte[][] normalizedPixels) {
        int bestCategory = UNKNOWN;
        int bestDiff = Integer.MAX_VALUE;
        for (Map.Entry<Integer, byte[][]> entry : categoryPatterns.entrySet()) {
            int category = entry.getKey();
            byte[][] pattern = entry.getValue();
            int differences = 0;
            for (int y = 0; y < 16 && differences <= 4; y++) {
                for (int x = 0; x < 16 && differences <= 4; x++) {
                    int patternColor = pattern[y][x] & 0xFF;
                    int inputColor = normalizedPixels[y][x] & 0xFF;
                    boolean patternIsTransparent = (patternColor == COLOR_BACKGROUND_WHITE);
                    boolean inputIsTransparent = (inputColor == COLOR_BACKGROUND_WHITE);
                    if (patternIsTransparent && inputIsTransparent) { continue; }
                    if (patternIsTransparent != inputIsTransparent) {
                        differences++;
                    } else {
                        if (!areColorsCompatible(patternColor, inputColor)) { differences++; }
                    }
                }
            }
            if (differences <= 4 && differences < bestDiff) {
                bestDiff = differences;
                bestCategory = category;
            }
        }
        return bestCategory;
    }
    private static Map<String, byte[][]> PATTERN_CACHE;
    private static synchronized byte[][] loadPattern(String name) {
        if (PATTERN_CACHE == null) {
            PATTERN_CACHE = new HashMap<>();
            try (var in = DrawingBoardRecognizer.class.getResourceAsStream("/assets/starrailexpress/patterns/drawing_board_patterns.txt")) {
                if (in != null) {
                    var reader = new java.io.BufferedReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
                    String line;
                    while ((line = reader.readLine()) != null) {
                        int eq = line.indexOf('=');
                        if (eq <= 0) continue;
                        String key = line.substring(0, eq).trim();
                        String hex = line.substring(eq + 1).trim();
                        if (hex.length() != 512) continue;
                        byte[][] grid = new byte[16][16];
                        for (int i = 0; i < 256; i++) {
                            grid[i >> 4][i & 15] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
                        }
                        PATTERN_CACHE.put(key, grid);
                    }
                }
            } catch (Exception e) { throw new IllegalStateException("Failed loading drawing_board_patterns.txt", e); }
        }
        byte[][] srcGrid = PATTERN_CACHE.get(name);
        if (srcGrid == null) {
            byte[][] empty = new byte[16][16];
            for (int y = 0; y < 16; y++) java.util.Arrays.fill(empty[y], (byte) COLOR_BACKGROUND_WHITE);
            return empty;
        }
        byte[][] copy = new byte[16][16];
        for (int r = 0; r < 16; r++) { System.arraycopy(srcGrid[r], 0, copy[r], 0, 16); }
        return copy;
    }
}
