// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import io.wifi.starrailexpress.api.registry.RolePacks;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import java.util.*;
public class TMMRoles {
    public static final Map<ResourceLocation, SRERole> ROLES = RolePacks.view();
    public static final int CIVILIAN_MAX_SPRINT_TICKS = GameConstants.getInTicks(0, 10);
    public static final List<ComponentKey<? extends RoleComponent>> COMPONENT_KEYS = CACHE.COMPONENTS;
    public static final List<SparseRoleSlotKey<? extends AutoSyncedComponent>> SPARSE_SLOT_KEYS = CACHE.SLOTS;
    public static final SRERole DISCOVERY_CIVILIAN = new OriginalRole(SRE.id("discovery_civilian"), 0x5CFF4A, false, false, SRERole.MoodType.NONE, -1, true)
            .setCanPickUpRevolver(false).setNeutrals(true).setCanBeRandomedByOtherRoles(false).setOtherModeRole(true);
    public static final SRERole CIVILIAN = new OriginalRole(SRE.id("civilian"), 0x36E51B, true, false,
            SRERole.MoodType.REAL, CIVILIAN_MAX_SPRINT_TICKS, false);
    public static final SRERole VIGILANTE = new OriginalRole(SRE.id("vigilante"), 0x1B8AE5, true, false,
            SRERole.MoodType.REAL, CIVILIAN_MAX_SPRINT_TICKS, false) {
        @Override public List<ItemStack> getDefaultItems() { return List.of(new ItemStack(TMMItems.REVOLVER).copy()); }
    }.setVigilanteTeam(true).setDefaultMax(0).setCanSetSpawnInfoInConfig(false);
    public static final SRERole KILLER = new OriginalRole(SRE.id("killer"), 0xC13838, false, true, SRERole.MoodType.FAKE, -1, true);
    public static final SRERole LOOSE_END = new LooseEndRole(SRE.id("loose_end"), 0x9F0000, false, false, SRERole.MoodType.NONE, -1, false,
            new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30 * 20, 2, true, false, true))
            .setCanSeeTime(true).setCanUseInstinctAndNightVision(true).setCanBeRandomedByOtherRoles(false)
            .setToggledOnInstinctType(InstinctType.OBSERVER_ROLE_COLOR);
    /** Access to the caches must not bootstrap the native roles in a service-only provider. */
    public static class CACHE {
        public static final ArrayList<SRERole> MAFIA_ROLES = new ArrayList<>();
        private static final List<ComponentKey<? extends RoleComponent>> COMPONENTS = new ArrayList<>();
        private static final List<SparseRoleSlotKey<? extends AutoSyncedComponent>> SLOTS = new ArrayList<>();

        /** Capture before provider construction, since fluent role setters may populate these lists. */
        public static final class Registration {
            private final List<SRERole> mafia = new ArrayList<>(MAFIA_ROLES);
            private final List<ComponentKey<? extends RoleComponent>> components = new ArrayList<>(COMPONENTS);
            private final List<SparseRoleSlotKey<? extends AutoSyncedComponent>> slots = new ArrayList<>(SLOTS);

            public void reject(Collection<SRERole> invalid, Collection<SRERole> accepted) {
                for (var role : invalid) {
                    if (!mafia.contains(role)) MAFIA_ROLES.removeIf(candidate -> candidate == role);
                    var key = role.getComponentKey();
                    if (key != null && !components.contains(key)
                            && accepted.stream().noneMatch(other -> key.equals(other.getComponentKey()))) COMPONENTS.remove(key);
                    var slot = role.getSparseSlotKey();
                    if (slot != null && !slots.contains(slot)
                            && accepted.stream().noneMatch(other -> slot.equals(other.getSparseSlotKey()))) SLOTS.remove(slot);
                }
            }

            public void restore() {
                MAFIA_ROLES.clear();
                MAFIA_ROLES.addAll(mafia);
                COMPONENTS.clear();
                COMPONENTS.addAll(components);
                SLOTS.clear();
                SLOTS.addAll(slots);
            }
        }
    }
    public static void addRoleComponents(ComponentKey<? extends RoleComponent> componentKeyToAdd) {
        if (componentKeyToAdd != null && !COMPONENT_KEYS.contains(componentKeyToAdd)) COMPONENT_KEYS.add(componentKeyToAdd);
    }
    public static void addRoleComponents(SparseRoleSlotKey<? extends AutoSyncedComponent> slotKeyToAdd) {
        if (slotKeyToAdd != null && !SPARSE_SLOT_KEYS.contains(slotKeyToAdd)) SPARSE_SLOT_KEYS.add(slotKeyToAdd);
    }
    public static HashSet<String> getAllFlags() {
        HashSet<String> filters = new HashSet<>();
        for (var it : ROLES.values()) filters.addAll(it.getFlags());
        return filters;
    }
    public static SRERole getRole(ResourceLocation id) { return ROLES.get(RolePacks.canonical(id)); }
}
