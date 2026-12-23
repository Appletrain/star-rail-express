// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.registry;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.wifi.starrailexpress.api.registry.OfferBindings.Source;
import io.wifi.starrailexpress.api.registry.RoleComponents.Entry;
import io.wifi.starrailexpress.shop.OfferKey;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class OfferBindingsTest {
    private static List<Entry> rows(String role) throws IOException {
        var path = Path.of("src/main/resources/data/noellesroles/sre_roles", role + ".json");
        var data = JsonParser.parseString(Files.readString(path)).getAsJsonObject()
                .getAsJsonObject("components").get("starrailexpress:shop_catalog");
        return RoleComponents.Shop.CODEC.parse(JsonOps.INSTANCE, data).getOrThrow().entries();
    }

    private static List<Source> callbacks(List<Entry> entries) {
        return entries.stream().map(e -> new Source(e.item(), e.cost(), e.offerId())).toList();
    }

    @Test void photographerOnlyOffersRegisteredPolaroidItemsAndKeepsFrameCallback() throws IOException {
        var camera = ResourceLocation.parse("exposure_polaroid:instant_camera");
        var film = ResourceLocation.parse("exposure_polaroid:instant_color_slide");
        var frame = ResourceLocation.parse("exposure:photograph_frame");
        var packaged = rows("photographer");
        assertEquals(List.of(camera, film, frame), packaged.stream().map(Entry::item).toList());
        assertEquals(List.of(75, 50, 200), packaged.stream().map(Entry::cost).toList());
        var file = Path.of("src/main/resources/data/noellesroles/sre_roles/photographer.json");
        for (var present : List.of(Set.of(frame), Set.of(camera, frame), Set.of(film, frame), Set.of(camera, film, frame))) {
            var data = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            RoleDataPackReloadListener.resolveOptionalItems(data, present::contains);
            var synced = data.getAsJsonObject("components").get("starrailexpress:shop_catalog");
            var active = RoleComponents.Shop.CODEC.parse(JsonOps.INSTANCE, synced).getOrThrow().entries();
            var expected = packaged.stream().filter(row -> present.contains(row.item())).toList();
            assertEquals(expected, active);
            var plan = OfferBindings.bind(active, packaged, callbacks(expected));
            assertEquals(new OfferBindings.Binding(OfferKey.itemId(frame), expected.size() - 1), plan.getLast());
        }
    }

    @Test void missingRequiredItemsStillReachValidation() {
        var data = JsonParser.parseString("""
                {"components":{"starrailexpress:shop_catalog":{"entries":[
                  {"item":"missing:required","cost":5}, {"item":"missing:explicit","optional":false,"cost":1}
                ]}}}
                """).getAsJsonObject();
        RoleDataPackReloadListener.resolveOptionalItems(data, id -> false);
        assertEquals(2, data.getAsJsonObject("components").getAsJsonObject("starrailexpress:shop_catalog")
                .getAsJsonArray("entries").size());
    }

    @Test void deletingFirstDiscAndReorderingTheRestKeepsItsRealCallback() throws IOException {
        var base = rows("singer");
        var changed = List.of(base.get(4), base.get(3), base.get(1), base.get(2));
        var plan = OfferBindings.bind(changed, base, callbacks(base));
        assertEquals(500, changed.getFirst().cost());
        assertEquals(new OfferBindings.Binding("disc_5", 4), plan.getFirst());
        assertEquals(List.of(4, 3, 1, 2), plan.stream().map(OfferBindings.Binding::source).toList());
    }

    @Test void repricingDoesNotSelectAReplacementFunction() throws IOException {
        for (String role : List.of("nutritionist", "musician_phantom", "singer")) {
            var base = rows(role);
            var changed = base.reversed().stream()
                    .map(e -> new Entry(e.item(), 100, 1, e.offerId())).toList();
            var plan = OfferBindings.bind(changed, base, callbacks(base));
            for (int i = 0; i < plan.size(); i++) {
                assertEquals(base.size() - i - 1, plan.get(i).source());
            }
        }
    }

    @Test void originalAnonymousTableRequiresExactSourceAndFullOrder() throws IOException {
        var item = ResourceLocation.parse("minecraft:fishing_rod");
        var rows = List.of(new Entry(item, 110, 1), new Entry(item, 220, 2));
        assertEquals("legacy/slot_1", OfferBindings.bind(rows, rows, callbacks(rows)).getLast().id());
        assertThrows(IllegalArgumentException.class, () -> OfferBindings.bind(rows.reversed(), rows, callbacks(rows)));
        assertThrows(IllegalArgumentException.class, () -> OfferBindings.bind(rows, rows, callbacks(rows.reversed())));
        assertThrows(IllegalArgumentException.class, () -> OfferBindings.bind(List.of(rows.getLast()), rows, callbacks(rows)));
        var base = rows("singer");
        var old = base.stream().map(e -> new Entry(e.item(), e.cost(), e.maxPurchases())).toList();
        assertEquals(OfferBindings.bind(base, base, callbacks(base)), OfferBindings.bind(old, base, callbacks(base)));
        assertThrows(IllegalArgumentException.class, () -> OfferBindings.bind(old.subList(1, 5), base, callbacks(base)));
    }

    @Test void rejectsDuplicateUnknownOrMismatchedKeysAndNamesTheFaultyRow() throws IOException {
        var rows = rows("singer");
        var disc = rows.getFirst();
        for (var bad : List.of(disc, new Entry(disc.item(), 100, 1, "missing"),
                new Entry(ResourceLocation.parse("minecraft:clock"), 100, 1, "disc_2"))) {
            var error = assertThrows(IllegalArgumentException.class,
                    () -> OfferBindings.bind(List.of(disc, bad), rows, callbacks(rows)));
            assertTrue(error.getMessage().contains("entries[1].offer_id"));
            assertTrue(error.getMessage().contains(bad.offerId()));
        }
        assertThrows(IllegalArgumentException.class, () -> OfferKey.requireId(""));
        assertThrows(IllegalArgumentException.class, () -> OfferKey.requireId("x:other"));
    }

    @Test void sameShortNameInTwoPacksCannotShareQuotaOrCooldown() {
        var item = ResourceLocation.parse("minecraft:clock");
        var left = new OfferKey(ResourceLocation.parse("alpha:watch"), "refresh");
        var right = new OfferKey(ResourceLocation.parse("beta:watch"), "refresh");
        var extend = new OfferKey(left.role(), "extend");
        assertEquals(3, Set.of(left, right, extend).size());
        assertEquals(3, Set.of(left.cooldown(item), right.cooldown(item), extend.cooldown(item)).size());
    }
}
