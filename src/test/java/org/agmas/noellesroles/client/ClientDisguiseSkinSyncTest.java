// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.event.OnGettingPlayerSkin;
import io.wifi.starrailexpress.event.OnGettingPlayerSkin.PlayerSkinResult;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class ClientDisguiseSkinSyncTest {

    private static final PlayerSkin ORIGINAL_WIDE = new PlayerSkin(
            ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png"),
            "https://example.invalid/original",
            ResourceLocation.withDefaultNamespace("textures/cape/original.png"),
            null,
            PlayerSkin.Model.WIDE,
            true
    );

    private static final PlayerSkin ORIGINAL_SLIM = new PlayerSkin(
            ResourceLocation.withDefaultNamespace("textures/entity/player/slim/alex.png"),
            "https://example.invalid/original_slim",
            null,
            null,
            PlayerSkin.Model.SLIM,
            true
    );

    private static final PlayerSkin TARGET_SLIM = new PlayerSkin(
            ResourceLocation.withDefaultNamespace("skins/target_slim"),
            "https://example.invalid/target_slim",
            ResourceLocation.withDefaultNamespace("textures/cape/target.png"),
            null,
            PlayerSkin.Model.SLIM,
            true
    );

    private static final PlayerSkin OTHER_WIDE = new PlayerSkin(
            ResourceLocation.withDefaultNamespace("skins/other_wide"),
            "https://example.invalid/other_wide",
            null,
            null,
            PlayerSkin.Model.WIDE,
            true
    );

    @Test
    void jebModifierOverridesFullPlayerSkinIncludingModelAndCape() {
        UUID jebTarget = UUID.randomUUID();
        var inputs = new ClientDisguiseSkinSync.OverrideInputs(
                null, null, true, jebTarget, null, null, null);

        PlayerSkin resolved = ClientDisguiseSkinSync.resolvePlayerSkin(
                inputs, ORIGINAL_WIDE, Map.of(jebTarget, TARGET_SLIM)::get);

        assertSame(TARGET_SLIM, resolved);
        assertEquals(PlayerSkin.Model.SLIM, resolved.model());
        assertEquals(TARGET_SLIM.texture(), resolved.texture());
        assertEquals(TARGET_SLIM.capeTexture(), resolved.capeTexture());
    }

    @Test
    void jebModifierTakesPrecedenceOverInsaneSplitAndMorphling() {
        UUID jebTarget = UUID.randomUUID();
        UUID insaneTarget = UUID.randomUUID();
        UUID splitTarget = UUID.randomUUID();
        UUID morphTarget = UUID.randomUUID();
        var inputs = new ClientDisguiseSkinSync.OverrideInputs(
                null, null, true, jebTarget, insaneTarget, splitTarget, morphTarget);

        PlayerSkin resolved = ClientDisguiseSkinSync.resolvePlayerSkin(
                inputs, ORIGINAL_WIDE,
                Map.of(jebTarget, TARGET_SLIM, insaneTarget, OTHER_WIDE, splitTarget, OTHER_WIDE, morphTarget, OTHER_WIDE)::get);

        assertSame(TARGET_SLIM, resolved);
    }

    @Test
    void jebWithMissingCachedTargetSkinStopsInsteadOfFallingThrough() {
        UUID missingJebTarget = UUID.randomUUID();
        UUID morphTarget = UUID.randomUUID();
        var inputs = new ClientDisguiseSkinSync.OverrideInputs(
                null, null, true, missingJebTarget, null, null, morphTarget);

        PlayerSkin resolved = ClientDisguiseSkinSync.resolvePlayerSkin(
                inputs, ORIGINAL_WIDE, Map.of(morphTarget, OTHER_WIDE)::get);

        assertNull(resolved);
    }

    @Test
    void jebWithNullTargetDoesNotUseInsaneShuffleButAllowsLowerDisguises() {
        UUID insaneTarget = UUID.randomUUID();
        UUID morphTarget = UUID.randomUUID();
        var inputs = new ClientDisguiseSkinSync.OverrideInputs(
                null, null, true, null, insaneTarget, null, morphTarget);

        PlayerSkin resolved = ClientDisguiseSkinSync.resolvePlayerSkin(
                inputs, ORIGINAL_WIDE, Map.of(insaneTarget, TARGET_SLIM, morphTarget, OTHER_WIDE)::get);

        assertSame(OTHER_WIDE, resolved);
    }

    @Test
    void roleNormalSkinAndPsychoSkinBeatJebAndPreserveOriginalModel() {
        UUID jebTarget = UUID.randomUUID();
        ResourceLocation normalTex = ResourceLocation.fromNamespaceAndPath("starrailexpress", "textures/entity/custom_role.png");
        ResourceLocation psychoTex = ResourceLocation.fromNamespaceAndPath("wathe", "textures/entity/psycho_thin.png");

        var normalInputs = new ClientDisguiseSkinSync.OverrideInputs(
                normalTex, psychoTex, true, jebTarget, null, null, null);
        PlayerSkin normalResolved = ClientDisguiseSkinSync.resolvePlayerSkin(
                normalInputs, ORIGINAL_SLIM, Map.of(jebTarget, OTHER_WIDE)::get);
        assertEquals(normalTex, normalResolved.texture());
        assertEquals(PlayerSkin.Model.SLIM, normalResolved.model());
        assertNull(normalResolved.capeTexture());

        var psychoInputs = new ClientDisguiseSkinSync.OverrideInputs(
                null, psychoTex, true, jebTarget, null, null, null);
        PlayerSkin psychoResolved = ClientDisguiseSkinSync.resolvePlayerSkin(
                psychoInputs, ORIGINAL_SLIM, Map.of(jebTarget, OTHER_WIDE)::get);
        assertEquals(psychoTex, psychoResolved.texture());
        assertEquals(PlayerSkin.Model.SLIM, psychoResolved.model());
        assertNull(psychoResolved.capeTexture());
    }

    @Test
    void insaneShuffleSplitPersonalityAndMorphlingFollowUpstreamPrecedence() {
        UUID insaneTarget = UUID.randomUUID();
        UUID splitTarget = UUID.randomUUID();
        UUID morphTarget = UUID.randomUUID();
        Map<UUID, PlayerSkin> skins = Map.of(
                insaneTarget, TARGET_SLIM,
                splitTarget, OTHER_WIDE,
                morphTarget, TARGET_SLIM
        );

        var insaneInputs = new ClientDisguiseSkinSync.OverrideInputs(
                null, null, false, null, insaneTarget, splitTarget, morphTarget);
        assertSame(TARGET_SLIM, ClientDisguiseSkinSync.resolvePlayerSkin(insaneInputs, ORIGINAL_WIDE, skins::get));

        var splitInputs = new ClientDisguiseSkinSync.OverrideInputs(
                null, null, false, null, null, splitTarget, morphTarget);
        assertSame(OTHER_WIDE, ClientDisguiseSkinSync.resolvePlayerSkin(splitInputs, ORIGINAL_WIDE, skins::get));

        var morphInputs = new ClientDisguiseSkinSync.OverrideInputs(
                null, null, false, null, null, null, morphTarget);
        assertSame(TARGET_SLIM, ClientDisguiseSkinSync.resolvePlayerSkin(morphInputs, ORIGINAL_WIDE, skins::get));
    }

    @Test
    void noActiveOverrideReturnsNullToAllowDefaultPhaseListeners() {
        var inputs = new ClientDisguiseSkinSync.OverrideInputs(
                null, null, false, null, null, null, null);

        assertNull(ClientDisguiseSkinSync.resolvePlayerSkin(inputs, ORIGINAL_WIDE, id -> TARGET_SLIM));
    }

    @Test
    void jebBuiltInFallbackCoversNullAndMissingOnlineTargets() {
        UUID missingJebTarget = UUID.randomUUID();
        var nullInputs = new ClientDisguiseSkinSync.OverrideInputs(
                null, null, true, null, null, null, null);
        PlayerSkin fromNull = ClientDisguiseSkinSync.resolvePlayerSkin(
                nullInputs, ORIGINAL_WIDE, id -> null, () -> TARGET_SLIM);
        assertSame(TARGET_SLIM, fromNull);

        var missingInputs = new ClientDisguiseSkinSync.OverrideInputs(
                null, null, true, missingJebTarget, null, null, null);
        PlayerSkin fromMissing = ClientDisguiseSkinSync.resolvePlayerSkin(
                missingInputs, ORIGINAL_WIDE, id -> null, () -> OTHER_WIDE);
        assertSame(OTHER_WIDE, fromMissing);
    }

    @Test
    void skinWithNullTextureIsRejected() {
        UUID jebTarget = UUID.randomUUID();
        PlayerSkin brokenSkin = new PlayerSkin(null, null, null, null, PlayerSkin.Model.WIDE, true);
        var inputs = new ClientDisguiseSkinSync.OverrideInputs(
                null, null, true, jebTarget, null, null, null);

        assertNull(ClientDisguiseSkinSync.resolvePlayerSkin(inputs, ORIGINAL_WIDE, Map.of(jebTarget, brokenSkin)::get));
    }

    @Test
    void earlyPhaseRunsBeforeDefaultPhaseOnSkinEvent() {
        Event<OnGettingPlayerSkin> event = EventFactory.createArrayBacked(
                OnGettingPlayerSkin.class,
                listeners -> (player, originalSkin) -> {
                    for (OnGettingPlayerSkin listener : listeners) {
                        PlayerSkinResult res = listener.onGetSkin(player, originalSkin);
                        if (res != null && res != PlayerSkinResult.SKIP) {
                            return res;
                        }
                    }
                    return null;
                }
        );

        List<String> order = new ArrayList<>();
        event.register((player, originalSkin) -> {
            order.add("default");
            return PlayerSkinResult.playerSkin(OTHER_WIDE);
        });
        event.addPhaseOrdering(ClientDisguiseSkinSync.EARLY_PHASE, Event.DEFAULT_PHASE);
        event.register(ClientDisguiseSkinSync.EARLY_PHASE, (player, originalSkin) -> {
            order.add("early");
            return PlayerSkinResult.playerSkin(TARGET_SLIM);
        });

        PlayerSkinResult result = event.invoker().onGetSkin(null, ORIGINAL_WIDE);
        assertEquals(List.of("early"), order);
        assertSame(TARGET_SLIM, result.playerSkin);
    }
}
