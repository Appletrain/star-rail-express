// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;

import io.netty.buffer.Unpooled;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.registry.OfferTestPacks;
import io.wifi.starrailexpress.api.registry.RoleComponents.Entry;
import io.wifi.starrailexpress.api.registry.RolePacks;
import io.wifi.starrailexpress.api.replay.GameReplayData;
import io.wifi.starrailexpress.api.replay.ReplaySession;
import io.wifi.starrailexpress.cca.DynamicShopComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.LifecycleGameTest.TestPlayer;
import io.wifi.starrailexpress.game.modes.SREMurderGameMode;
import io.wifi.starrailexpress.network.original.StoreBuyPayload;
import io.wifi.starrailexpress.network.original.StoreOfferBuyPayload;
import io.wifi.starrailexpress.shop.OfferKey;
import io.wifi.starrailexpress.shop.ShopPriceSyncServer;
import io.wifi.starrailexpress.shop.ShopPriceTable;
import io.wifi.starrailexpress.shop.ShopPurchaseCooldownTracker;
import io.wifi.starrailexpress.util.ShopEntry;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.musician_phantom.PhantomMusicianPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

public class OfferGameTest implements FabricGameTest {
    private record Context(ServerPlayer player) implements ServerPlayNetworking.Context {
        @Override public MinecraftServer server() { return player.serverLevel().getServer(); }
        @Override public PacketSender responseSender() { return ServerPlayNetworking.getSender(player); }
    }

    private static void match(GameTestHelper test, SRERole role, Consumer<TestPlayer> check) {
        var world = test.getLevel();
        var game = SREGameWorldComponent.KEY.get(world);
        var previous = game.gameMode;
        var mode = new SREMurderGameMode(SRE.id("offer_probe"), 100, 1) {
            @Override public void beforeInitializeGame(ServerLevel level, SREGameWorldComponent state, List<ServerPlayer> players) {}
            @Override public void initializeGame(ServerLevel level, SREGameWorldComponent state, List<ServerPlayer> players) {
                state.addRole(players.getFirst(), role, false);
            }
        };
        try (var player = new TestPlayer(world, "offer_probe")) {
            GameUtils.setForcedReadyPlayers(List.of(player.getUUID()));
            GameUtils.trueStartGame(world, mode, 100);
            GameUtils.initializeGame(world);
            test.assertTrue(game.isRunning() && game.getRole(player) == role, "Failed to start " + role.identifier());
            player.removeEffect(ModEffects.SAFE_TIME);
            SREPlayerShopComponent.KEY.get(player).initializeBalance(2000);
            if (role == ModRoles.SINGER) {
                // The match applies a separate opening cooldown to the singer's skill item.
                player.getCooldowns().removeCooldown(ModItems.SINGER_MUSIC_DISC);
            }
            check.accept(player);
            GameUtils.finalizeGame(world);
        } finally {
            if (game.getGameStatus() != SREGameWorldComponent.GameStatus.INACTIVE) GameUtils.finalizeGame(world);
            game.gameMode = previous;
        }
    }

    private static CompoundTag sync(ServerPlayer player) {
        var tag = new CompoundTag();
        SREPlayerShopComponent.KEY.get(player).writeToSyncNbt(tag, player.registryAccess());
        return tag;
    }

    private static StoreOfferBuyPayload displayed(ServerPlayer player, String id, int price) {
        var role = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
        var packet = new StoreOfferBuyPayload(new OfferKey(role.identifier(), id), price, sync(player).getUUID("OfferTicket"));
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            StoreOfferBuyPayload.CODEC.encode(buf, packet);
            var decoded = StoreOfferBuyPayload.CODEC.decode(buf);
            if (!packet.equals(decoded) || buf.isReadable()) throw new AssertionError("Offer codec mismatch");
            return decoded;
        } finally {
            buf.release();
        }
    }

    private static void buy(ServerPlayer player, String id, int price) {
        StoreOfferBuyPayload.receive(displayed(player, id, price), new Context(player));
    }

    private static void advancePurchaseDebounce(SREPlayerShopComponent shop) {
        advanceShopCooldown(shop, ShopPurchaseCooldownTracker.ANTI_DOUBLE_CLICK_COOLDOWN_TICKS);
    }

    private static void advanceShopCooldown(SREPlayerShopComponent shop, int ticks) {
        for (int t = 0; t < ticks; t++) {
            shop.serverTick();
        }
    }

    private static List<GameReplayData.ReplayEvent> purchases(ServerPlayer player) {
        return SRE.REPLAY_MANAGER.currentReplayData.getTimeline().stream()
                .filter(e -> e.getType() == GameReplayData.EventType.STORE_BUY && player.getUUID().equals(e.getSourcePlayer()))
                .toList();
    }

    private static List<Entry> limited(List<Entry> rows) {
        return rows.stream().map(e -> new Entry(e.item(), e.cost(), 1, e.offerId())).toList();
    }

    private static void catalog(GameTestHelper test, Consumer<OfferTestPacks> exercise,
                                Runnable settled, Runnable restored) {
        var packs = new OfferTestPacks();
        try {
            exercise.accept(packs);
        } catch (RuntimeException | Error failure) {
            packs.close();
            throw failure;
        }
        // Core deliberately retains the ended snapshot through settlement. Use a
        // separate batch per test and let the real next-tick promotion run.
        test.runAfterDelay(2, () -> {
            try (packs) {
                settled.run();
            }
            restored.run();
            test.succeed();
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "photographer_shop")
    public void photographerOffersAndFrameLimit(GameTestHelper test) {
        match(test, ModRoles.PHOTOGRAPHER, player -> {
            var shop = SREPlayerShopComponent.KEY.get(player);
            var offers = ShopContent.getShopEntries(ModRoles.PHOTOGRAPHER_ID);
            var expected = List.of("exposure_polaroid:instant_camera", "exposure_polaroid:instant_color_slide",
                    "exposure:photograph_frame").stream().map(ResourceLocation::parse)
                    .filter(BuiltInRegistries.ITEM::containsKey).toList();
            test.assertTrue(offers.stream().map(e -> BuiltInRegistries.ITEM.getKey(e.stack().getItem())).toList()
                    .equals(expected), "Wrong photographer catalog");
            int balance = shop.balance;
            for (var id : expected) {
                int price = switch (id.getPath()) {
                    case "instant_camera" -> 75;
                    case "instant_color_slide" -> 50;
                    default -> 200;
                };
                buy(player, OfferKey.itemId(id), price);
                balance -= price;
                test.assertTrue(shop.balance == balance && player.getInventory().countItem(BuiltInRegistries.ITEM.get(id)) > 0,
                        "Wrong item or charge for " + id);
            }
            var frame = ResourceLocation.parse("exposure:photograph_frame");
            var frameItem = BuiltInRegistries.ITEM.get(frame);
            test.assertTrue(shop.getPurchaseCooldownRemainingTicks(frameItem)
                            == ShopPurchaseCooldownTracker.ANTI_DOUBLE_CLICK_COOLDOWN_TICKS,
                    "Zero-CD shop item did not receive 0.5s anti-double-click cooldown");
            buy(player, OfferKey.itemId(frame), 200);
            test.assertTrue(shop.balance == balance && player.getInventory().countItem(frameItem) == 1,
                    "Immediate double-click was not blocked by 0.5s anti-double-click cooldown");
            advancePurchaseDebounce(shop);
            buy(player, OfferKey.itemId(frame), 200);
            advancePurchaseDebounce(shop);
            buy(player, OfferKey.itemId(frame), 200);
            test.assertTrue(shop.balance == balance - 200 && player.getInventory().countItem(frameItem) == 2,
                    "Frame callback did not enforce the two-frame limit");
        });
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "offer_effects")
    public void reorderedPotionAndSoundOffers(GameTestHelper test) {
        catalog(test, packs -> {
            for (SRERole role : List.of(ModRoles.NUTRITIONIST, ModRoles.PHANTOM_MUSICIAN)) {
                var id = role.identifier();
                var base = ShopContent.customEntries.get(id);
                var rows = limited(packs.packaged(id)).reversed();
                packs.override(id, rows);
                match(test, role, player -> {
                    var shop = SREPlayerShopComponent.KEY.get(player);
                    var live = ShopContent.getShopEntries(id);
                    int charged = 0;
                    for (int i = 0; i < rows.size(); i++) {
                        Entry row = rows.get(i);
                        if (row.offerId() == null) continue;
                        var expected = base.stream().filter(e -> row.offerId().equals(e.offerId())).findFirst().orElseThrow();
                        var entry = live.get(i);
                        test.assertTrue(row.offerId().equals(entry.offerId()) && row.cost() == expected.price()
                                && ItemStack.matches(entry.stack(), expected.stack()), "Projection " + row.offerId());
                        buy(player, row.offerId(), row.cost());
                        charged += row.cost();
                        if (role == ModRoles.NUTRITIONIST) {
                            var contents = expected.stack().get(DataComponents.POTION_CONTENTS);
                            test.assertTrue(contents != null && player.getInventory().items.stream().anyMatch(item ->
                                            item.is(Items.SPLASH_POTION) && contents.equals(item.get(DataComponents.POTION_CONTENTS))),
                                    "Wrong potion " + row.offerId());
                        } else {
                            var phantom = PhantomMusicianPlayerComponent.KEY.get(player);
                            test.assertTrue(switch (row.offerId()) {
                                case "knife" -> phantom.knifeSoundCooldown == PhantomMusicianPlayerComponent.KNIFE_SOUND_COOLDOWN;
                                case "revolver" -> phantom.revolverSoundCooldown == PhantomMusicianPlayerComponent.REVOLVER_SOUND_COOLDOWN;
                                case "stalker" -> phantom.stalkerSoundCooldown == PhantomMusicianPlayerComponent.STALKER_SOUND_COOLDOWN;
                                case "crowbar" -> phantom.crowbarSoundCooldown == PhantomMusicianPlayerComponent.CROWBAR_SOUND_COOLDOWN;
                                default -> false;
                            }, "Wrong sound " + row.offerId());
                        }
                        var last = purchases(player).getLast();
                        test.assertTrue(id.toString().equals(last.text_a) && row.offerId().equals(last.text_b)
                                && Integer.toString(row.cost()).equals(last.getMessage()), "Replay " + row.offerId());
                        buy(player, row.offerId(), row.cost());
                        test.assertTrue(shop.balance == 2000 - charged && shop.getTotalCost() == charged
                                && !ShopRound.active(player).available(new OfferKey(id, row.offerId()), 1),
                                "Wrong price or limit " + row.offerId());
                    }
                    test.assertTrue(purchases(player).size() == 4, "Expected four distinct callbacks for " + id);
                });
            }
        }, () -> {}, () -> {});
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "offer_backup")
    public void restoreLegacyPriceAndBalanceSnapshot(GameTestHelper test) {
        var id = ModRoles.SINGER_ID;
        var before = ShopPriceSyncServer.current();
        var backup = before.toBytes().clone();
        var playerTag = new CompoundTag();
        playerTag.putInt("Balance", 941);
        var cooldown = new CompoundTag();
        cooldown.putIntArray("minecraft:stick", new int[]{7, 20});
        playerTag.put(SREPlayerShopComponent.NBT_PURCHASE_COOLDOWNS, cooldown);
        var original = playerTag.copy();
        var behavior = ShopContent.getShopEntries(id).stream().map(ShopEntry::offerId).toList();
        catalog(test, packs -> {
            packs.override(id, packs.packaged(id).reversed());
            test.assertTrue(ShopPriceSyncServer.current().get(id.toString()).getFirst().price() == 500, "Stale price table");
            match(test, ModRoles.SINGER, player -> {
                var shop = SREPlayerShopComponent.KEY.get(player);
                shop.readFromSyncNbt(playerTag, player.registryAccess());
                test.assertTrue(shop.balance == 941 && shop.displayedToken() == null
                        && shop.getPurchaseCooldownRemainingTicks(Items.STICK) == 7, "Legacy owner sync");
                var upgraded = sync(player);
                test.assertTrue(upgraded.hasUUID("OfferTicket"), "No one-use ticket issued");
                upgraded.remove("OfferTicket");
                test.assertTrue(original.equals(upgraded), "Changed legacy fields");
                var disk = new CompoundTag();
                shop.writeToNbt(disk, player.registryAccess());
                test.assertTrue(disk.isEmpty(), "Wrote temporary session state to player NBT");
                SingerPlayerComponent.KEY.get(player).init();
                buy(player, "disc_5", 500);
                test.assertTrue(shop.balance == 441, "Upgrade did not spend expected amount");
                shop.readFromSyncNbt(original.copy(), player.registryAccess());
                var recovered = sync(player);
                recovered.remove("OfferTicket");
                test.assertTrue(recovered.equals(original) && playerTag.equals(original), "Legacy snapshot not restored");
            });
        }, () -> {}, () -> {
            var restored = ShopPriceTable.fromBytes(backup);
            test.assertTrue(restored.shops().equals(ShopPriceSyncServer.current().shops()) && before.hash().equals(restored.hash())
                    && behavior.equals(ShopContent.getShopEntries(id).stream().map(ShopEntry::offerId).toList()),
                    "Catalog downgrade changed prices or callbacks");
        });
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "offer_fast_reconnect")
    public void vanillaRemovalBeforeDisconnectKeepsLiveBalance(GameTestHelper test) {
        var world = test.getLevel();
        var server = world.getServer();
        match(test, ModRoles.SINGER, player -> {
            var shop = SREPlayerShopComponent.KEY.get(player);
            SingerPlayerComponent.KEY.get(player).init();
            buy(player, "disc_5", 500);
            shop.setPurchaseCooldown(Items.STICK, 120);
            test.assertTrue(shop.balance == 1500 && shop.getTotalCost() == 500, "Missing first purchase");
            var cookie = CommonListenerCookie.createInitial(player.getGameProfile(), false);
            // Queue channelInactive but do not drain the server queue until after a replacement joins.
            var drained = new java.util.concurrent.atomic.AtomicBoolean();
            java.util.concurrent.CompletableFuture.runAsync(() -> {
                player.channel.close().syncUninterruptibly();
                server.execute(() -> drained.set(true));
            }).join();
            server.getPlayerList().remove(player);
            try (var next = new TestPlayer(world, cookie)) {
                server.managedBlock(drained::get);
                var restored = SREPlayerShopComponent.KEY.get(next);
                test.assertTrue(restored.balance == 1500 && restored.getTotalCost() == 500
                                && restored.getPurchaseCooldownRemainingTicks(Items.STICK) == 120,
                        "Lost transaction state on fast rejoin, balance=" + restored.balance);
                test.assertTrue(ShopRound.active(next).reconnect() == null, "Late disconnect left a second snapshot");
            }
        });
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "offer_reconnect")
    public void sameRoundReconnectAndCatalogBoundary(GameTestHelper test) {
        var role = ModRoles.SINGER_ID;
        catalog(test, packs -> {
            var rows = limited(packs.packaged(role));
            packs.override(role, rows);
            long revision = RolePacks.revision();
            match(test, ModRoles.SINGER, player -> {
                var shop = SREPlayerShopComponent.KEY.get(player);
                var singer = SingerPlayerComponent.KEY.get(player);
                singer.init();
                player.getCooldowns().addCooldown(ModItems.SINGER_MUSIC_DISC, 10);
                buy(player, "disc_5", 500);
                test.assertTrue(shop.balance == 2000 && purchases(player).isEmpty(), "Ignored native skill cooldown");
                player.getCooldowns().removeCooldown(ModItems.SINGER_MUSIC_DISC);
                var quote = displayed(player, "disc_5", 500);
                StoreOfferBuyPayload.receive(quote, new Context(player));
                test.assertTrue(singer.musicType == 5 && shop.balance == 1500, "First purchase");
                shop.setPurchaseCooldown(Items.STICK, 120);
                packs.override(role, rows.reversed());
                test.assertTrue(RolePacks.hasPending() && RolePacks.revision() == revision,
                        "A live game was switched to another catalog");
                var cookie = CommonListenerCookie.createInitial(player.getGameProfile(), false);
                // Fabric delivers DISCONNECT from channelInactive before vanilla removes the player.
                player.channel.close().syncUninterruptibly();
                player.connection.onDisconnect(new DisconnectionDetails(Component.literal("offer reconnect")));
                try (var next = new TestPlayer(test.getLevel(), cookie)) {
                    var restored = SREPlayerShopComponent.KEY.get(next);
                    test.assertTrue(next.isSpectator() && !sync(next).hasUUID("OfferTicket")
                            && restored.balance == 1500 && restored.getTotalCost() == 500
                            && restored.getPurchaseCooldownRemainingTicks(Items.STICK) == 120,
                            "Wrong spectator or account state after reconnect, balance=" + restored.balance);
                    GameUtils.revivePlayer(next, next.getX(), next.getY(), next.getZ());
                    next.removeEffect(ModEffects.SAFE_TIME);
                    var music = SingerPlayerComponent.KEY.get(next);
                    music.init();
                    test.assertTrue(restored.isShopOnCooldown(ModItems.SINGER_MUSIC_DISC)
                                    && !restored.isShopOnCooldown(Items.DIAMOND),
                            "Shared disc cooldown should persist across reconnect without blocking non-disc items");
                    advanceShopCooldown(restored, SingerPlayerComponent.ABILITY_COOLDOWN);
                    StoreOfferBuyPayload.receive(quote, new Context(next));
                    buy(next, "disc_5", 500);
                    test.assertTrue(restored.balance == 1500 && music.musicType == -1 && purchases(next).size() == 1,
                            "Rejoin reset the purchased offer");
                    buy(next, "disc_2", 100);
                    test.assertTrue(restored.balance == 1400 && music.musicType == 2 && purchases(next).size() == 2,
                            "One offer consumed a different offer's quota");
                }
            });
        }, () -> {
            test.assertTrue(!RolePacks.hasPending()
                    && ShopContent.getShopEntries(role).getFirst().offerId().equals("disc_5"), "Missing boundary change");
        }, () -> {});
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "offer_callbacks")
    public void grantRollbackReentryAndReplay(GameTestHelper test) {
        var role = ModRoles.SINGER_ID;
        var original = ShopContent.customEntries.get(role);
        var attempts = new AtomicInteger();
        var changed = new ArrayList<>(original);
        var live = ShopContent.getShopEntries(role);
        var first = live.stream().filter(e -> e.price() == 100 && e.offerId().startsWith("disc_")).findFirst().orElseThrow();
        var callback = original.stream().filter(e -> first.offerId().equals(e.offerId())).findFirst().orElseThrow();
        changed.set(original.indexOf(callback), new ShopEntry(first.offerId(), first.stack(), first.price(), first.type()) {
            @Override public boolean onBuy(Player player) {
                var shop = SREPlayerShopComponent.KEY.get(player);
                shop.tryBuy(live.indexOf(first));
                int n = attempts.incrementAndGet();
                player.getInventory().add(Items.STICK.getDefaultInstance());
                if (n == 2) return true;
                player.getCooldowns().addCooldown(Items.STICK, 200);
                shop.setPurchaseCooldown(Items.STICK, 90);
                if (n == 1) return false;
                throw new IllegalStateException("Injected shop callback failure");
            }
        });
        try {
            ShopContent.customEntries.put(role, changed);
            match(test, ModRoles.SINGER, player -> {
                var shop = SREPlayerShopComponent.KEY.get(player);
                var inventory = player.getInventory();
                var key = BuiltInRegistries.ITEM.getKey(first.stack().getItem());
                var old = displayed(player, first.offerId(), 100);
                DynamicShopComponent.KEY.get(player).setPercentDiscount(key, 50);
                StoreOfferBuyPayload.receive(old, new Context(player));
                test.assertTrue(shop.balance == 2000 && attempts.get() == 0, "Charged stale price");
                var failed = displayed(player, first.offerId(), 50);
                StoreOfferBuyPayload.receive(failed, new Context(player));
                StoreOfferBuyPayload.receive(failed, new Context(player));
                test.assertTrue(attempts.get() == 1 && inventory.countItem(Items.STICK) == 0
                        && !player.getCooldowns().isOnCooldown(Items.STICK) && !shop.isShopOnCooldown(Items.STICK)
                        && shop.balance == 2000 && purchases(player).isEmpty(), "False grant was not rolled back");
                var success = displayed(player, first.offerId(), 50);
                StoreOfferBuyPayload.receive(success, new Context(player));
                StoreOfferBuyPayload.receive(success, new Context(player));
                test.assertTrue(attempts.get() == 2 && inventory.countItem(Items.STICK) == 1
                        && shop.balance == 1950 && purchases(player).size() == 1, "Duplicate charge or grant");
                test.assertTrue(shop.isShopOnCooldown(first) && !shop.isShopOnCooldown(Items.STICK),
                        "Disc shared cooldown should apply to discs only");
                advanceShopCooldown(shop, Math.max(
                        ShopPurchaseCooldownTracker.ANTI_DOUBLE_CLICK_COOLDOWN_TICKS,
                        shop.getShopCooldownRemainingTicks(first)));
                buy(player, first.offerId(), 50);
                buy(player, first.offerId(), 50);
                test.assertTrue(attempts.get() == 3 && inventory.countItem(Items.STICK) == 1
                        && shop.balance == 1950 && shop.getTotalCost() == 50 && purchases(player).size() == 1
                        && !player.getCooldowns().isOnCooldown(Items.STICK) && !shop.isShopOnCooldown(Items.STICK),
                        "Thrown grant leaked or was retried");
            });
        } finally {
            ShopContent.customEntries.put(role, original);
        }
        test.succeed();
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "singer_shared_cooldown")
    public void singerDiscsShareTwoMinutesFromPurchase(GameTestHelper test) {
        catalog(test, packs -> {
            var rows = new ArrayList<>(packs.packaged(ModRoles.SINGER_ID));
            rows.add(new Entry(ResourceLocation.parse("minecraft:music_disc_13"), 50, 1));
            packs.override(ModRoles.SINGER_ID, rows);
            match(test, ModRoles.SINGER, player -> {
                var shop = SREPlayerShopComponent.KEY.get(player);
                var singer = SingerPlayerComponent.KEY.get(player);
                singer.init();
                var discs = ShopContent.getShopEntries(ModRoles.SINGER_ID);
                test.assertTrue(discs.size() == 6, "Expected five Singer discs and a jukebox disc");
                buy(player, "disc_5", 500);
                test.assertTrue(shop.balance == 1500 && singer.isPlayingMusic(), "Disc 5 did not start");
                for (var disc : discs) {
                    test.assertTrue(shop.getShopCooldownRemainingTicks(disc) == 2400
                                    && shop.getShopCooldownRemainingSeconds(disc) == 120,
                            "Expected 120 seconds on " + disc.offerId());
                }
                for (int tick = 1; tick <= 2400; tick++) {
                    shop.serverTick();
                    player.getCooldowns().tick();
                    singer.serverTick();
                    if (tick == 1200 || tick == 2399) {
                        test.assertTrue(!singer.isPlayingMusic() && singer.abilityCooldown == 2400 - tick,
                                "The song must end before the shared cooldown");
                        buy(player, "disc_1", 100);
                        test.assertTrue(shop.balance == 1500 && shop.getShopCooldownRemainingTicks(discs.getFirst()) == 2400 - tick,
                                "Early purchase charged or changed cooldown at tick " + tick);
                    }
                }
                test.assertTrue(discs.stream().noneMatch(shop::isShopOnCooldown), "Cooldown exceeded 120 seconds");
                buy(player, "item/minecraft/music_disc_13", 50);
                test.assertTrue(shop.balance == 1450 && discs.stream().allMatch(d -> shop.getShopCooldownRemainingTicks(d) == 2400),
                        "A jukebox disc must restart the same two-minute cooldown for every disc");
                test.assertFalse(shop.isShopOnCooldown(Items.STICK), "Non-disc item was blocked");
            });
        }, () -> {}, () -> {});
    }

    @GameTest(template = EMPTY_STRUCTURE, batch = "offer_legacy")
    public void invalidAndLegacyCatalogs(GameTestHelper test) {
        var role = ModRoles.SINGER_ID;
        catalog(test, packs -> {
            var original = packs.packaged(role);
            var oldRows = original.stream().map(e -> new Entry(e.item(), e.cost(), e.maxPurchases())).toList();
            packs.override(role, oldRows);
            var before = RolePacks.revision();
            test.assertTrue(ShopContent.getShopEntries(role).getLast().offerId().equals("disc_5"), "Old original not recognized");
            for (String invalid : List.of("disc_2", "unknown")) {
                var changed = new ArrayList<>(original);
                changed.set(0, new Entry(original.getFirst().item(), 100, 1, invalid));
                packs.override(role, changed);
                test.assertTrue(packs.rejected(role, invalid) && RolePacks.revision() == before && !RolePacks.hasPending(),
                        "Invalid overlay was published or lost diagnostics for " + invalid);
            }
            packs.override(role, oldRows.subList(1, oldRows.size()));
            test.assertTrue(packs.rejected(role, "ambiguous") && RolePacks.revision() == before
                    && ShopContent.getShopEntries(role).size() == 5, "Guessed deleted legacy slot");
            var changed = new ArrayList<>(original.subList(1, original.size()).reversed());
            changed.add(1, new Entry(ResourceLocation.parse("minecraft:stick"), 0, 1));
            packs.override(role, changed);
            match(test, ModRoles.SINGER, player -> {
                var shop = SREPlayerShopComponent.KEY.get(player);
                var singer = SingerPlayerComponent.KEY.get(player);
                singer.init();
                var slots = ShopContent.getShopEntries(role);
                test.assertTrue(slots.getFirst().offerId().equals("disc_5") && slots.getFirst().price() == 500,
                        "Reordered offer lost its identity");
                new StoreBuyPayload.Receiver().receive(new StoreBuyPayload(0), new Context(player));
                buy(player, "disc_5", 100);
                test.assertTrue(shop.balance == 2000 && purchases(player).isEmpty(), "Old index or stale price accepted");
                buy(player, "item/minecraft/stick", 0);
                test.assertTrue(shop.balance == 2000 && player.getInventory().countItem(Items.STICK) == 1, "Free grant");
                buy(player, "disc_5", 500);
                var replay = purchases(player).getLast();
                var metadata = new ReplaySession(player.getServer(), SRE.REPLAY_MANAGER.currentReplayData).eventData(replay);
                test.assertTrue(singer.musicType == 5 && shop.balance == 1500 && role.toString().equals(replay.text_a)
                        && "disc_5".equals(replay.text_b) && "500".equals(replay.getMessage())
                        && "disc_5".equals(metadata.get("offer_id")) && role.toString().equals(metadata.get("offer_role")),
                        "500 did not reach disc 5");
                advancePurchaseDebounce(shop);
                test.assertTrue(shop.isShopOnCooldown(ModItems.SINGER_MUSIC_DISC)
                                && !shop.isShopOnCooldown(Items.STICK),
                        "Disc shared cooldown must stay scoped to music discs");
            });
        }, () -> {}, () -> {});
    }
}
