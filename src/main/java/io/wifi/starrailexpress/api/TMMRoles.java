// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi;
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
    public static final Map<ResourceLocation, SRERole> ROLES = new HashMap<>();
    public static final int CIVILIAN_MAX_SPRINT_TICKS = GameConstants.getInTicks(0, 10);
    public static final List<ComponentKey<? extends RoleComponent>> COMPONENT_KEYS = new ArrayList<>();
    public static final List<SparseRoleSlotKey<? extends AutoSyncedComponent>> SPARSE_SLOT_KEYS = new ArrayList<>();
    public static final SRERole DISCOVERY_CIVILIAN = registerBuiltin(
            new OriginalRole(SRE.id("discovery_civilian"), 0x5CFF4A, false, false, SRERole.MoodType.NONE, -1, true))
            .setCanPickUpRevolver(false).setNeutrals(true).setCanBeRandomedByOtherRoles(false).setOtherModeRole(true);
    public static final SRERole CIVILIAN = registerBuiltin(new OriginalRole(SRE.id("civilian"), 0x36E51B, true, false,
            SRERole.MoodType.REAL, CIVILIAN_MAX_SPRINT_TICKS, false));
    public static final SRERole VIGILANTE = registerBuiltin(new OriginalRole(SRE.id("vigilante"), 0x1B8AE5, true, false,
            SRERole.MoodType.REAL, CIVILIAN_MAX_SPRINT_TICKS, false) {
        @Override public List<ItemStack> getDefaultItems() { return List.of(new ItemStack(TMMItems.REVOLVER).copy()); }
    }.setVigilanteTeam(true).setDefaultMax(0).setCanSetSpawnInfoInConfig(false));
    public static final SRERole KILLER = registerBuiltin(
            new OriginalRole(SRE.id("killer"), 0xC13838, false, true, SRERole.MoodType.FAKE, -1, true));
    public static final SRERole LOOSE_END = registerBuiltin(
            new LooseEndRole(SRE.id("loose_end"), 0x9F0000, false, false, SRERole.MoodType.NONE, -1, false,
                    new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30 * 20, 2, true, false, true)))
            .setCanSeeTime(true).setCanUseInstinctAndNightVision(true).setCanBeRandomedByOtherRoles(false)
            .setToggledOnInstinctType(InstinctType.OBSERVER_ROLE_COLOR);
    public static class CACHE { public static final ArrayList<SRERole> MAFIA_ROLES = new ArrayList<>(); }
    /** Internal bootstrap for roles shipped with SRE. Omitted from downstream compile headers. */
    public static SRERole registerBuiltin(SRERole role, String... flags) {
        role.addFlag(flags);
        role.registerAs(role.identifier());
        return role;
    }

    static synchronized boolean installNative(SRERole role) {
        var bridge = RoleCatalogBridgeSpi.bridge();
        if (bridge != null && !bridge.allowNativeRole(role.identifier())) return false;
        var existing = ROLES.get(role.identifier());
        if (existing != null && existing != role) {
            throw new IllegalArgumentException("Role already registered: " + role.identifier());
        }
        install(role);
        return true;
    }

    @Deprecated(since = "5.1.0", forRemoval = true)
    public static SRERole registerRole(SRERole role, String... flags) { return registerRole(role.addFlag(flags)); }
    @Deprecated(since = "5.1.0", forRemoval = true)
    public static SRERole registerRole(SRERole role) {
        var bridge = RoleCatalogBridgeSpi.bridge();
        if (bridge != null && !bridge.onLegacyRoleRegisterAttempt(role.identifier())) return role;
        return install(role);
    }
    private static SRERole install(SRERole role) {
        ROLES.put(role.identifier(), role);
        if (role.isMafiaTeam() && !CACHE.MAFIA_ROLES.contains(role)) CACHE.MAFIA_ROLES.add(role);
        if (role.getComponentKey() != null && !COMPONENT_KEYS.contains(role.getComponentKey())) COMPONENT_KEYS.add(role.getComponentKey());
        if (role.getSparseSlotKey() != null && !SPARSE_SLOT_KEYS.contains(role.getSparseSlotKey())) SPARSE_SLOT_KEYS.add(role.getSparseSlotKey());
        return role;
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
    public static SRERole getRole(ResourceLocation id) { return ROLES.getOrDefault(id, null); }
}
