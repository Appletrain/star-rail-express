// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.util;

import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.client.gui.NocturnalUiMotion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.screen.FilterSelectionScreen;
import org.agmas.noellesroles.client.screen.FilterSelectionScreen.CategoryTab;
import org.agmas.noellesroles.client.screen.FilterSelectionScreen.OptionMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Client-side registry, semantic facility categorization, live beacon jewel color mapping,
 * mandatory train-rule lock enforcement, and persistent {@link SREClientConfig#taskStatus}
 * bridge for the Carriage Facility &amp; Task Beacon Wayfinder.
 */
public class TaskInstinctManager {

    /**
     * Emergency sabotage repair ID ({@code ReactorBlock} / {@code WaterValveBlock} / {@code DebrisPileBlock}
     * / urgent sabotage triggers forced on by {@code TaskBlockOverlayRenderer#isActiveSabotageRepairBlock}
     * and {@code TaskOverlayDrawer#isGlobalUpstreamOverlay}).
     */
    public static final int TYPE_EMERGENCY_SABOTAGE = 13;

    /**
     * Emergency assembly bell ID ({@code Blocks.BELL}, forced on by
     * {@code TaskBlockOverlayRenderer} case {@code 24} whenever bell meetings are enabled).
     */
    public static final int TYPE_EMERGENCY_BELL = 24;

    public enum FacilityCategory {
        ALL("all", "screen.starrailexpress.wayfinder.cat.all", 0xFFD0A658),
        NEEDS("needs", "screen.starrailexpress.wayfinder.cat.needs", 0xFF47B384),
        FACILITIES("facilities", "screen.starrailexpress.wayfinder.cat.facilities", 0xFF5EA8D6),
        MAINTENANCE("maintenance", "screen.starrailexpress.wayfinder.cat.maintenance", 0xFFE0A445);

        public final String id;
        public final String translationKey;
        public final int accentColor;

        FacilityCategory(String id, String translationKey, int accentColor) {
            this.id = id;
            this.translationKey = translationKey;
            this.accentColor = accentColor;
        }
    }

    public static HashMap<Integer, Component> TASK_INSTINCTS = defaultTaskInstincts();
    public static HashMap<Integer, Boolean> TASK_STATUS = null;
    private static final HashSet<Integer> MANDATORY_LOCKED_TYPES = defaultMandatoryTypes();

    private static HashSet<Integer> defaultMandatoryTypes() {
        HashSet<Integer> locked = new HashSet<>();
        locked.add(TYPE_EMERGENCY_SABOTAGE);
        locked.add(TYPE_EMERGENCY_BELL);
        return locked;
    }

    public static void resetMandatoryDefaults() {
        MANDATORY_LOCKED_TYPES.clear();
        MANDATORY_LOCKED_TYPES.addAll(defaultMandatoryTypes());
    }

    private static HashMap<Integer, Boolean> getOrLoadTaskStatus() {
        if (TASK_STATUS == null) {
            TASK_STATUS = new HashMap<>(SREClientConfig.instance().taskStatus);
        }
        return TASK_STATUS;
    }

    public static boolean tryRegisterTaskInstinctType(int type, Component name, boolean defaultKey) {
        if (TASK_INSTINCTS.containsKey(type)) {
            return false;
        }
        TASK_INSTINCTS.put(type, name);
        getOrLoadTaskStatus().put(type, defaultKey);
        return true;
    }

    public static void registerTaskInstinctType(int type, Component name, boolean defaultKey)
            throws IllegalArgumentException {
        if (!tryRegisterTaskInstinctType(type, name, defaultKey)) {
            throw new IllegalArgumentException("Duplicated task instinct task type '" + type + "'!");
        }
    }

    public static void setTaskInstinctTypeMandatory(int type, boolean mandatory) {
        if (mandatory) {
            MANDATORY_LOCKED_TYPES.add(type);
        } else {
            MANDATORY_LOCKED_TYPES.remove(type);
        }
    }

    public static boolean isTaskInstinctTypeMandatory(int type) {
        return MANDATORY_LOCKED_TYPES.contains(type);
    }

    public static boolean isTaskInstinctTypeShowable(int type) {
        if (MANDATORY_LOCKED_TYPES.contains(type)) {
            return true;
        }
        return getOrLoadTaskStatus().getOrDefault(type, true);
    }

    /**
     * Classifies a facility/task instinct ID into one of the semantic carriage wayfinder categories.
     */
    public static FacilityCategory classifyFacilityCategory(int type) {
        return switch (type) {
            case 1, 2, 3, 4, 5, 6, 8, 9 -> FacilityCategory.NEEDS;
            case -1, 10, 11, 12, 20, 23, 24 -> FacilityCategory.FACILITIES;
            default -> FacilityCategory.MAINTENANCE;
        };
    }

    /**
     * Resolves the world highlight color for {@code type} (matching {@code TaskBlockOverlayRenderer})
     * lifted through {@link NocturnalUiMotion#liftColorHsl(int, float, float, float)} for dark velvet contrast.
     */
    public static int resolveFacilityBeaconColor(int type) {
        int rawRgb = switch (type) {
            case -1 -> 0xFFF79B; // Room Door (warm brass-gold key glow)
            case 1 -> 0x00FF00;  // Food
            case 2 -> 0xEA5858;  // Drink
            case 3 -> 0x8DEABD;  // Bath
            case 4 -> 0x00FFDC;  // Bed
            case 5 -> 0xFFF200;  // Exercise / Running Machine
            case 6 -> 0xFF7F27;  // Reading / Lecture
            case 8 -> 0xFFAEC9;  // Toilet
            case 9 -> 0x7EFFE4;  // Seat
            case 10 -> 0x7994FF; // Note Block
            case 11 -> 0xFFAEC9; // Vending Machine
            case 12 -> 0xBA55D3; // Supply Crate
            case 13 -> 0xFF5E58; // Mandatory Emergency Sabotage Repair (Reactor / Water Valve / Debris)
            case 16 -> 0xFFA500; // Stove
            case 17 -> 0xC0C0C0; // Dust (achromatic silver preserved)
            case 18 -> 0x009632; // Transport Start
            case 19 -> 0xB42828; // Transport End
            case 20 -> 0xFFFFB4; // Statue / Pray
            case 21 -> 0xADFF2F; // Bush
            case 22 -> 0xDAA520; // Straw Mat / Crop
            case 23 -> 0xE0A445; // Lottery Machine
            case 24 -> 0xFFD700; // Mandatory Emergency Assembly Bell
            case 25 -> 0x35C7D6; // Manhole
            default -> {
                float hue = ((type * 0.6180339887f) % 1.0f + 1.0f) % 1.0f;
                yield NocturnalUiMotion.hslToRgb(hue, 0.68f, 0.60f);
            }
        };
        return NocturnalUiMotion.liftColorHsl(rawRgb, 0.56f, 0.60f, 0.88f);
    }

    public static List<CategoryTab> defaultWayfinderCategoryTabs() {
        List<CategoryTab> tabs = new ArrayList<>(4);
        for (FacilityCategory cat : FacilityCategory.values()) {
            tabs.add(new CategoryTab(cat.id, Component.translatable(cat.translationKey), cat.accentColor));
        }
        return tabs;
    }

    static HashMap<Integer, Component> defaultTaskInstincts() {
        HashMap<Integer, Component> result = new HashMap<>();
        result.put(-1, Component.translatable("hud.noellesroles.task_instinct.render.door"));
        result.put(1, Component.translatable("hud.noellesroles.task_instinct.render.task.food"));
        result.put(2, Component.translatable("hud.noellesroles.task_instinct.render.task.drink"));
        result.put(3, Component.translatable("hud.noellesroles.task_instinct.render.task.bathe"));
        result.put(4, Component.translatable("hud.noellesroles.task_instinct.render.task.bed"));
        result.put(5, Component.translatable("hud.noellesroles.task_instinct.render.task.running_machine"));
        result.put(6, Component.translatable("hud.noellesroles.task_instinct.render.task.lecture"));
        result.put(8, Component.translatable("hud.noellesroles.task_instinct.render.task.toilet"));
        result.put(9, Component.translatable("hud.noellesroles.task_instinct.render.task.seat"));
        result.put(10, Component.translatable("hud.noellesroles.task_instinct.render.task.note_block"));
        result.put(11, Component.translatable("hud.noellesroles.task_instinct.render.vending_machine"));
        result.put(TYPE_EMERGENCY_SABOTAGE,
                Component.translatable("screen.starrailexpress.wayfinder.task.emergency_sabotage"));
        result.put(16, Component.translatable("hud.noellesroles.task_instinct.render.task.stove"));
        result.put(17, Component.translatable("hud.noellesroles.task_instinct.render.task.dust"));
        result.put(18, Component.translatable("hud.noellesroles.task_instinct.render.task.transport.start"));
        result.put(19, Component.translatable("hud.noellesroles.task_instinct.render.task.transport.end"));
        result.put(20, Component.translatable("hud.noellesroles.task_instinct.render.task.pray"));
        result.put(21, Component.translatable("hud.noellesroles.task_instinct.render.task.bush"));
        result.put(22, Component.translatable("hud.noellesroles.task_instinct.render.task.crop"));
        result.put(23, Component.translatable("hud.noellesroles.task_instinct.render.lottery_machine"));
        result.put(TYPE_EMERGENCY_BELL,
                Component.translatable("screen.starrailexpress.wayfinder.task.emergency_bell"));
        result.put(25, Component.translatable("hud.noellesroles.task_instinct.render.manhole"));
        return result;
    }

    /**
     * Deterministic wayfinder display comparator: mandatory train-rule locked beacons appear first
     * so players immediately see non-disableable emergency beacons at the top of {@code ALL},
     * {@code FACILITIES}, and {@code MAINTENANCE}, followed by toggleable entries in ascending ID order.
     */
    public static int compareWayfinderEntryOrder(int typeA, int typeB) {
        boolean lockedA = isTaskInstinctTypeMandatory(typeA);
        boolean lockedB = isTaskInstinctTypeMandatory(typeB);
        if (lockedA != lockedB) {
            return lockedA ? -1 : 1;
        }
        return Integer.compare(typeA, typeB);
    }

    public static void showTaskInstinctChoices(Screen parent) {
        LinkedHashMap<String, Component> optionMap = new LinkedHashMap<>();
        LinkedHashMap<String, OptionMeta> metaMap = new LinkedHashMap<>();
        HashSet<String> defaultOptions = new HashSet<>();

        ArrayList<Map.Entry<Integer, Component>> arr = new ArrayList<>(TASK_INSTINCTS.entrySet());
        arr.sort((a, b) -> compareWayfinderEntryOrder(a.getKey(), b.getKey()));

        for (Map.Entry<Integer, Component> t : arr) {
            int k = t.getKey();
            String key = String.valueOf(k);
            Component name = t.getValue();
            boolean locked = isTaskInstinctTypeMandatory(k);
            boolean status = locked || getOrLoadTaskStatus().getOrDefault(k, true);
            if (status) {
                defaultOptions.add(key);
            }
            optionMap.put(key, name);
            FacilityCategory category = classifyFacilityCategory(k);
            metaMap.put(key, new OptionMeta(category.id, resolveFacilityBeaconColor(k), locked));
        }

        FilterSelectionScreen screen = FilterSelectionScreen.builder(parent)
                .title(Component.translatable("screen.limited_inventory.menu.task_instinct_choices"))
                .subtitle(Component.translatable("screen.limited_inventory.menu.task_instinct_choices.tip"))
                .mandatoryNotice(Component.translatable("screen.limited_inventory.menu.task_instinct_choices.tip"))
                .categories(defaultWayfinderCategoryTabs())
                .options(optionMap)
                .optionMetas(metaMap)
                .multiSelect(true)
                .defaultSelections(defaultOptions)
                .callback(TaskInstinctManager::handleSelected)
                .build();
        Minecraft.getInstance().setScreen(screen);
    }

    private static void handleSelected(Set<String> selected) {
        SREClientConfig.instance().taskStatus.clear();
        for (Map.Entry<Integer, Component> t : TASK_INSTINCTS.entrySet()) {
            try {
                int k = t.getKey();
                String key = String.valueOf(k);
                boolean enabled = isTaskInstinctTypeMandatory(k) || selected.contains(key);
                SREClientConfig.instance().taskStatus.put(k, enabled);
            } catch (Exception e) {
                SRE.LOGGER.error("Error while parse taskinstinct choices.", e);
            }
        }
        SREClientConfig.HANDLER.save();
        TASK_STATUS = new HashMap<>(SREClientConfig.instance().taskStatus);
    }
}
