// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.shop.OfferKey;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;

/** The account lives exactly as long as the match. No player or world is retained on reconnect. */
public final class ShopRound {
    private final Map<UUID, Account> accounts = new HashMap<>();

    ShopRound() {}

    public static boolean inProgress() { return GameLifecycleManager.current() != null; }

    public static Account active(ServerPlayer player) {
        var round = GameLifecycleManager.current();
        if (round == null || round.world != player.serverLevel() || round.phase != GameSession.Phase.ACTIVE) return null;
        return round.shop.account(player.getUUID());
    }

    Account account(UUID player) { return accounts.computeIfAbsent(player, ignored -> new Account()); }

    public record Snapshot(ResourceLocation role, long tick, CompoundTag values) {}

    public static final class Account {
        private final Map<OfferKey, Integer> purchased = new HashMap<>();
        private final Set<OfferKey> uncertain = new HashSet<>();
        private Snapshot disconnected;
        private boolean purchasing;

        public boolean enter() {
            if (purchasing) return false;
            purchasing = true;
            return true;
        }
        public void leave() { purchasing = false; }
        public boolean available(OfferKey key, int limit) {
            return !uncertain.contains(key) && purchased.getOrDefault(key, 0) < limit;
        }
        public void commit(OfferKey key) { purchased.merge(key, 1, Math::addExact); }
        public void requireReview(OfferKey key) { uncertain.add(key); }
        public void disconnect(Snapshot snapshot) { disconnected = snapshot; }
        public Snapshot reconnect() {
            var snapshot = disconnected;
            disconnected = null;
            return snapshot;
        }
    }

    /**
     * A one-use revision for an owner's UI. Issue a new revision after a purchase or
     * after 30 seconds. Never store these tokens in persistent player data.
     */
    public static final class Quotes {
        public static final int LIFETIME_TICKS = 30 * 20;
        private UUID token;
        private Account account;
        private ResourceLocation role;
        private long catalog;
        private long expires;

        public UUID current() { return token; }
        public void clear() { token = null; account = null; role = null; }
        private boolean valid(Account account, ResourceLocation role, long catalog, long now) {
            return token != null && this.account == account && this.role.equals(role)
                    && this.catalog == catalog && now < expires;
        }
        public boolean refresh(Account account, ResourceLocation role, long catalog, long now) {
            if (account == null || role == null) {
                boolean changed = token != null;
                clear();
                return changed;
            }
            if (valid(account, role, catalog, now)) return false;
            this.token = UUID.randomUUID();
            this.account = account;
            this.role = role;
            this.catalog = catalog;
            this.expires = now + LIFETIME_TICKS;
            return true;
        }
        public boolean consume(UUID token, Account account, ResourceLocation role, long catalog, long now) {
            if (!valid(account, role, catalog, now) || !this.token.equals(token)) return false;
            clear();
            return true;
        }
    }
}
