// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init;
import io.wifi.starrailexpress.api.RoleCatalog;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.resources.ResourceLocation;
import java.util.UUID;
import net.minecraft.world.item.component.Unbreakable;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.role.ModMeetingRoles;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.agmas.noellesroles.utils.MCItemsUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
public class RoleInitialItems {
    public static final Map<SRERole, List<Supplier<ItemStack>>> INITIAL_ITEMS_MAP = new HashMap<>();
    private static ArrayList<ItemStack> patchedItems(SRERole role, Player player) {
        var patch = role == null ? null : RoleCatalog.active().initialItems(role, player);
        if (patch == null) return null;
        ArrayList<ItemStack> result = new ArrayList<>();
        for (var stack : patch) if (stack != null && !stack.isEmpty()) result.add(stack.copy());
        return result;
    }
    public static List<ItemStack> getInitialItemsForRole(SRERole role, Player player) {
        var patch = patchedItems(role, player);
        if (patch != null) return patch;
        List<ItemStack> result = new ArrayList<>();
        if (role == null) { return result; }
        List<Supplier<ItemStack>> itemSuppliers = RoleInitialItems.INITIAL_ITEMS_MAP.get(role);
        if (itemSuppliers != null) {
            for (Supplier<ItemStack> itemSupplier : itemSuppliers) {
                ItemStack itemStack = itemSupplier.get();
                if (itemStack != null && !itemStack.isEmpty()) { result.add(normalizeInitialItemForRole(role, itemStack)); }
            }
        } else {
            List<ItemStack> defaultItems = role.getDefaultItems();
            if (defaultItems != null) {
                for (ItemStack stack : defaultItems) {
                    if (stack != null && !stack.isEmpty()) { result.add(normalizeInitialItemForRole(role, stack)); }
                }
            }
        }
        return result;
    }
    // Never send role ownership to clients, change item equality or conflate a purchase with a grant.
    // Only distinct equipment is reclaimable. Ordinary stackable supplies may merge with personal items.
    public interface GrantedStack {
        Grant sre$getGrant();
        void sre$setGrant(Grant grant);
    }
    public record Grant(UUID owner, ResourceLocation role) {}

    public static void addInitialItemsForRole(Player player, SRERole role) {
        if (role == null || player.level().isClientSide) return;
        Grant grant = new Grant(player.getUUID(), role.identifier());
        for (var stack : getInitialItemsForRole(role, player)) {
            if (stack.getMaxStackSize() == 1 && (Object) stack instanceof GrantedStack equipment) {
                equipment.sre$setGrant(grant);
            }
            MCItemsUtils.insertStackInFreeSlot(player, stack);
        }
    }

    /** Use both identities so another player's dropped equipment of the same role is safe. */
    public static void reclaimInitialItems(Player player, SRERole role) {
        var grant = new Grant(player.getUUID(), role.identifier());
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if ((Object) inventory.getItem(slot) instanceof GrantedStack equipment && grant.equals(equipment.sre$getGrant())) {
                inventory.setItem(slot, ItemStack.EMPTY);
            }
        }
    }

    public static ArrayList<ItemStack> getInitialItemsForRole(SRERole role) {
        var patch = patchedItems(role, null);
        if (patch != null) return patch;
        ArrayList<ItemStack> result = new ArrayList<>();
        List<Supplier<ItemStack>> itemSuppliers = RoleInitialItems.INITIAL_ITEMS_MAP.get(role);
        if (itemSuppliers != null) {
            for (Supplier<ItemStack> itemSupplier : itemSuppliers) {
                ItemStack itemStack = itemSupplier.get();
                if (itemStack != null && !itemStack.isEmpty()) { result.add(itemStack.copy()); }
            }
        } else {
            List<ItemStack> defaultItems = role.getDefaultItems();
            for (var i : defaultItems) {
                if (i != null && !i.isEmpty()) { result.add(i.copy()); }
            }
        }
        return result;
    }
    private static ItemStack normalizeInitialItemForRole(SRERole role, ItemStack stack) { return stack.copy(); }
    public static void initializeInitialItems() {
        INITIAL_ITEMS_MAP.clear();
        INITIAL_ITEMS_MAP.put(TMMRoles.KILLER, List.of(TMMItems.KNIFE::getDefaultInstance));
        {
            List<Supplier<ItemStack>> items = new ArrayList<>();
            items.add(() -> TMMItems.BAT.getDefaultInstance());
            INITIAL_ITEMS_MAP.put(BounsRoles.BASEBALL_PLAYER, items);
        }
        {
            List<Supplier<ItemStack>> items = new ArrayList<>();
            items.add(() -> TMMItems.GRENADE.getDefaultInstance());
            INITIAL_ITEMS_MAP.put(BounsRoles.BEST_VIGILANTE, items);
        }
        {
            List<Supplier<ItemStack>> items = new ArrayList<>();
            items.add(() -> TMMItems.CROWBAR.getDefaultInstance());
            INITIAL_ITEMS_MAP.put(RedHouseRoles.FURANDORU, items);
        }
        {
            List<Supplier<ItemStack>> items = new ArrayList<>();
            items.add(() -> FunnyItems.BOWEN_BADGE.getDefaultInstance());
            INITIAL_ITEMS_MAP.put(ModRoles.JOJO, items);
        }
        {
            List<Supplier<ItemStack>> items = new ArrayList<>();
            items.add(() -> TMMItems.REVOLVER.getDefaultInstance());
            INITIAL_ITEMS_MAP.put(ModRoles.LEON, items);
        }
        INITIAL_ITEMS_MAP.put(ModRoles.GLITCH_ROBOT, new ArrayList<>());
        List<Supplier<ItemStack>> doctorItems = new ArrayList<>();
        doctorItems.add(() -> ModItems.DEFIBRILLATOR.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.DOCTOR, doctorItems);
        List<Supplier<ItemStack>> elfItems = new ArrayList<>();
        elfItems.add(() -> {
            var item = Items.BOW.getDefaultInstance();
            item.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            return item;
        });
        INITIAL_ITEMS_MAP.put(ModRoles.ELF, elfItems);
        List<Supplier<ItemStack>> cupidItems = new ArrayList<>();
        cupidItems.add(() -> {
            var item = Items.BOW.getDefaultInstance();
            item.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            return item;
        });
        INITIAL_ITEMS_MAP.put(ModRoles.CUPID, cupidItems);
        List<Supplier<ItemStack>> cakeMakerItems = new ArrayList<>();
        cakeMakerItems.add(ModItems.CAKE_INGREDIENTS::getDefaultInstance);
        cakeMakerItems.add(Items.BUNDLE::getDefaultInstance);
        INITIAL_ITEMS_MAP.put(ModRoles.CAKE_MAKER, cakeMakerItems);
        List<Supplier<ItemStack>> doomedSinnerItems = new ArrayList<>();
        doomedSinnerItems.add(Items.BUNDLE::getDefaultInstance);
        INITIAL_ITEMS_MAP.put(ModRoles.DOOMED_SINNER, doomedSinnerItems);
        List<Supplier<ItemStack>> amonItems = new ArrayList<>();
        amonItems.add(Items.BUNDLE::getDefaultInstance);
        amonItems.add(Items.BUNDLE::getDefaultInstance);
        INITIAL_ITEMS_MAP.put(ModRoles.AMON, amonItems);
        {
            List<Supplier<ItemStack>> adventurerItems = new ArrayList<>();
            adventurerItems.add(ModItems.GROSELL_TRAVELOG::getDefaultInstance);
            INITIAL_ITEMS_MAP.put(ModRoles.ADVENTURER, adventurerItems);
        }
        List<Supplier<ItemStack>> ninjaItems = new ArrayList<>();
        ninjaItems.add(() -> {
            ItemStack lockpick = TMMItems.LOCKPICK.getDefaultInstance();
            return lockpick;
        });
        INITIAL_ITEMS_MAP.put(ModRoles.NINJA, ninjaItems);
        List<Supplier<ItemStack>> looseItems = new ArrayList<>();
        looseItems.add(TMMItems.CROWBAR::getDefaultInstance);
        looseItems.add(TMMItems.DERRINGER::getDefaultInstance);
        looseItems.add(TMMItems.KNIFE::getDefaultInstance);
        INITIAL_ITEMS_MAP.put(TMMRoles.LOOSE_END, looseItems);
        List<Supplier<ItemStack>> wayfarerItems = new ArrayList<>();
        wayfarerItems.add(() -> ModItems.FAKE_KNIFE.getDefaultInstance());
        wayfarerItems.add(() -> ModItems.FAKE_REVOLVER.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.WAYFARER, wayfarerItems);
        List<Supplier<ItemStack>> attendantItems = new ArrayList<>();
        attendantItems.add(() -> ModItems.MASTER_KEY_P.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.ATTENDANT, attendantItems);
        List<Supplier<ItemStack>> cleanerItems = new ArrayList<>();
        cleanerItems.add(() -> ModItems.BUCKET_OF_H2SO4.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.CLEANER, cleanerItems);
        List<Supplier<ItemStack>> psychologistItems = new ArrayList<>();
        INITIAL_ITEMS_MAP.put(ModRoles.PSYCHOLOGIST, psychologistItems);
        List<Supplier<ItemStack>> recorderItems = new ArrayList<>();
        recorderItems.add(() -> ModItems.WRITTEN_NOTE.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.RECORDER, recorderItems);
        List<Supplier<ItemStack>> jesterItems = new ArrayList<>();
        jesterItems.add(() -> ModItems.FAKE_KNIFE.getDefaultInstance());
        jesterItems.add(() -> ModItems.FAKE_REVOLVER.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.COMMANDER, jesterItems);
        INITIAL_ITEMS_MAP.put(ModRoles.JESTER, jesterItems);
        List<Supplier<ItemStack>> conductorItems = new ArrayList<>();
        conductorItems.add(() -> ModItems.MASTER_KEY.getDefaultInstance());
        conductorItems.add(() -> Items.SPYGLASS.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.CONDUCTOR, conductorItems);
        List<Supplier<ItemStack>> awesomeBinglusItems = new ArrayList<>();
        awesomeBinglusItems.add(() -> new ItemStack(TMMItems.NOTE, 4));
        INITIAL_ITEMS_MAP.put(ModRoles.AWESOME_BINGLUS, awesomeBinglusItems);
        List<Supplier<ItemStack>> banditItems = new ArrayList<>();
        banditItems.add(() -> ModItems.THROWING_AXE.getDefaultInstance());
        banditItems.add(() -> TMMItems.CROWBAR.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.BANDIT, banditItems);
        List<Supplier<ItemStack>> mercenaryItems = new ArrayList<>();
        mercenaryItems.add(() -> TMMItems.REVOLVER.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.MERCENARY, mercenaryItems);
        List<Supplier<ItemStack>> lostKillerItems = new ArrayList<>();
        lostKillerItems.add(() -> TMMItems.REVOLVER.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.LOST_KILLER, lostKillerItems);
        List<Supplier<ItemStack>> swastItems = new ArrayList<>();
        swastItems.add(() -> TMMItems.SNIPER_RIFLE.getDefaultInstance());
        swastItems.add(() -> TMMItems.MAGNUM_BULLET.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.SWAST, swastItems);
        {
            List<Supplier<ItemStack>> items = new ArrayList<>();
            items.add(() -> TMMItems.REVOLVER.getDefaultInstance());
            INITIAL_ITEMS_MAP.put(ModRoles.GUEST_GHOST, items);
        }
        List<Supplier<ItemStack>> martialArtsInstructorItems = new ArrayList<>();
        martialArtsInstructorItems.add(() -> TMMItems.NUNCHUCK.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.MARTIAL_ARTS_INSTRUCTOR, martialArtsInstructorItems);
        List<Supplier<ItemStack>> seaKingItems = new ArrayList<>();
        Supplier<ItemStack> getDefaultInstance = Items.TRIDENT::getDefaultInstance;
        seaKingItems.add(getDefaultInstance);
        INITIAL_ITEMS_MAP.put(ModRoles.SEA_KING, seaKingItems);
        List<Supplier<ItemStack>> waterGhostItems = new ArrayList<>();
        waterGhostItems.add(() -> {
            ItemStack trident = Items.TRIDENT.getDefaultInstance();
            trident.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            return trident;
        });
        INITIAL_ITEMS_MAP.put(ModRoles.WATER_GHOST, waterGhostItems);
        List<Supplier<ItemStack>> guardItems = new ArrayList<>();
        guardItems.add(() -> ModItems.RIOT_SHIELD.getDefaultInstance());
        guardItems.add(() -> ModItems.BATON.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.GUARD, guardItems);
        INITIAL_ITEMS_MAP.put(ModRoles.SHERIFF, new ArrayList<>());
        INITIAL_ITEMS_MAP.put(ModRoles.GHOST_EYE, new ArrayList<>());
        List<Supplier<ItemStack>> broadcasterItems = new ArrayList<>();
        broadcasterItems.add(() -> ModItems.RADIO.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.BROADCASTER, broadcasterItems);
        List<Supplier<ItemStack>> shadowFalconItems = new ArrayList<>();
        shadowFalconItems.add(() -> ModItems.JETPACK.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.SHADOW_FALCON, shadowFalconItems);
        List<Supplier<ItemStack>> hunterItems = new ArrayList<>();
        hunterItems.add(() -> {
            ItemStack bow = Items.BOW.getDefaultInstance();
            bow.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            return bow;
        });
        INITIAL_ITEMS_MAP.put(ModRoles.HUNTER, hunterItems);
        List<Supplier<ItemStack>> noiseMakerItems = new ArrayList<>();
        noiseMakerItems.add(() -> ModItems.RADIO.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.NOISEMAKER, noiseMakerItems);
        List<Supplier<ItemStack>> painterItems = new ArrayList<>();
        painterItems.add(() -> TMMItems.DRAWING_BOARD.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.PAINTER, painterItems);
        List<Supplier<ItemStack>> traitorItems = new ArrayList<>();
        traitorItems.add(() -> ModItems.SHORT_SHOTGUN.getDefaultInstance());
        traitorItems.add(() -> TMMItems.GRENADE.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(TraitorAndModifiers.TRAITOR, traitorItems);
        List<Supplier<ItemStack>> gangstersItems = new ArrayList<>();
        gangstersItems.add(() -> ModItems.C4.getDefaultInstance());
        gangstersItems.add(() -> ModItems.C4_DETONATOR.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.GANGSTERS, gangstersItems);
        List<Supplier<ItemStack>> godfatherItems = new ArrayList<>();
        godfatherItems.add(() -> {
            ItemStack derringer = TMMItems.DERRINGER.getDefaultInstance();
            derringer.set(io.wifi.starrailexpress.index.SREDataComponentTypes.USED, true);
            return derringer;
        });
        INITIAL_ITEMS_MAP.put(ModRoles.GODFATHER, godfatherItems);
        List<Supplier<ItemStack>> fitterItems = new ArrayList<>();
        fitterItems.add(() -> {
            ItemStack pliers = ModItems.PLIERS.getDefaultInstance();
            pliers.set(DataComponents.UNBREAKABLE, new Unbreakable(true));
            return pliers;
        });
        INITIAL_ITEMS_MAP.put(ModRoles.FITTER, fitterItems);
        List<Supplier<ItemStack>> courierItems = new ArrayList<>();
        courierItems.add(() -> ModItems.COURIER_MAIL.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModRoles.COURIER, courierItems);
        List<Supplier<ItemStack>> dummyBirdItems = new ArrayList<>();
        dummyBirdItems.add(() -> ModItems.FAKE_KNIFE.getDefaultInstance());
        dummyBirdItems.add(() -> ModItems.FAKE_REVOLVER.getDefaultInstance());
        INITIAL_ITEMS_MAP.put(ModMeetingRoles.DUMMY_BIRD, dummyBirdItems);
    }
}
