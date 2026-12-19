// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.registry;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.wifi.starrailexpress.contract.combat.ItemCooldownModifierApi;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RoleInteractionContractTest {
    @Test
    void fishingOnlyRolesDefaultToIgnoringSimulatedPlayersAndNeverCaptureUse() {
        var json = JsonParser.parseString("""
                {"on_fishing_retrieve_handler":"example:catch"}
                """);
        var rule = RoleComponents.Interaction.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertTrue(rule.ignoreFakePlayers());
        assertFalse(rule.captureAcceptedItemUse());
        assertNull(rule.onAcceptedUseHandler());
        assertEquals(ResourceLocation.parse("example:catch"), rule.onFishingRetrieveHandler());
        assertEquals(json, RoleComponents.Interaction.CODEC.encodeStart(JsonOps.INSTANCE, rule).getOrThrow());
    }

    @Test
    void duplicateHandlersNeverOverrideTheFirstBinding() {
        var id = ResourceLocation.parse("test:interaction");
        var uses = new AtomicInteger();
        RoleInteractions.acceptedUse(id, player -> true, (player, hand, stack, hit) -> uses.incrementAndGet());
        assertThrows(IllegalArgumentException.class, () ->
                RoleInteractions.acceptedUse(id, player -> false, (player, hand, stack, hit) -> fail()));
        assertTrue(RoleInteractions.hasUse(id));
        var use = RoleInteractions.use(id);
        assertNotNull(use);
        assertTrue(use.recording().test(null));
        use.accepted().record(null, null, null, null);
        assertEquals(1, uses.get());

        RoleInteractions.fishing(id, rod -> false, action -> action.hasNibble() ? 1 : 0);
        assertThrows(IllegalArgumentException.class, () ->
                RoleInteractions.fishing(id, rod -> true, action -> null));
        assertFalse(RoleInteractions.restrictedRod(null));
        assertTrue(RoleInteractions.hasFishing(id));
        var fishing = RoleInteractions.fishing(id);
        assertNotNull(fishing);
        assertEquals(0, fishing.retrieve(new RoleInteractions.FishingRetrieveContext(null, null, 0)));
        assertEquals(1, fishing.retrieve(new RoleInteractions.FishingRetrieveContext(null, null, 1)));
    }

    @Test
    void temporaryEffectsCannotMultiplyAnAlreadyScaledCooldown() {
        TagKey<Item> tag = TagKey.create(Registries.ITEM, ResourceLocation.parse("test:guns"));
        assertThrows(IllegalArgumentException.class, () ->
                RoleActionContext.addTemporaryCooldownModifier(tag, Float.NaN, player -> true));
        RoleActionContext.addTemporaryCooldownModifier(tag, 0.5f, player -> fail());
        var event = ItemCooldownModifierApi.AFTER_ROLE_RULES.invoker();
        assertEquals(300, event.ticks(null, null, 600, 300));
        assertEquals(0, event.ticks(null, null, 600, 0));
    }
}
