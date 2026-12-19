// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;
import io.wifi.starrailexpress.game.ProductionBalance;
import io.wifi.starrailexpress.contract.match.RoleBalancePreset.Role;
import io.wifi.starrailexpress.game.SuccessfulShopEffectScope;

import io.wifi.starrailexpress.contract.role.RoleBehaviorEvents;
import io.wifi.starrailexpress.api.RoundRules;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.internal.BuiltinRoleModuleHooks;
import io.wifi.starrailexpress.contract.economy.EconomyEvents;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.*;
import net.minecraft.world.item.ItemStack;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.ShopContent;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.shop.ShopPurchaseCooldownTracker;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemCooldowns;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.List;
public class SREPlayerShopComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final ComponentKey<SREPlayerShopComponent> KEY = ComponentRegistry.getOrCreate(SRE.id("shop"),
            SREPlayerShopComponent.class);
    public static final String NBT_PURCHASE_COOLDOWNS = "PurchaseCooldowns";
    private final Player player;
    public int balance = 0;
    public long grenadeLastPurchaseTime = Long.MIN_VALUE;
    public int total_cost = 0;
    private final java.util.Map<String, Integer> rolePurchases = new java.util.HashMap<>();
    private final ShopPurchaseCooldownTracker purchaseCooldowns = new ShopPurchaseCooldownTracker();
    public SREPlayerShopComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return this.player; }
    public void sync() { KEY.sync(this.player); }
    @Override public void init() {
        boolean dirty = this.balance != 0 || this.grenadeLastPurchaseTime != Long.MIN_VALUE
                || this.total_cost != 0 || !this.purchaseCooldowns.isEmpty();
        this.balance = 0;
        this.grenadeLastPurchaseTime = Long.MIN_VALUE;
        this.total_cost = 0;
        this.purchaseCooldowns.clear();
        rolePurchases.clear();
        if (dirty) {
            this.sync();
        }
    }
    @Override public void clear() { init(); }
    public int getTotalCost() { return this.total_cost; }
    public int getTotalCostAndClear() {
        int r = this.total_cost;
        this.total_cost = 0;
        return r;
    }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    // Compatibility for already published callers using classify() with the original (I)V methods.
    // Consume this classification once. Closing the scope also handles a cancelled legacy call.
    private LedgerCategory pendingCategory;
    public final class IncomeScope implements AutoCloseable {
        private final LedgerCategory previous = pendingCategory;
        private IncomeScope(LedgerCategory category) { pendingCategory = category; }
        @Override public void close() { pendingCategory = previous; }
    }
    public IncomeScope classify(LedgerCategory category) { return new IncomeScope(category); }

    private LedgerCategory consumeCategory() {
        LedgerCategory category = pendingCategory == null ? LedgerCategory.MODIFIER_EFFECT : pendingCategory;
        pendingCategory = null;
        return category;
    }

    /** Old binaries may still use a one-shot IncomeScope. New calls carry their category directly. */
    @Deprecated(since = "5.1.0", forRemoval = true)
    public void addToBalance(int amount) {
        award(amount, consumeCategory());
    }

    @Deprecated(since = "5.1.0", forRemoval = true)
    public void setBalance(int amount) {
        replaceBalance(amount, consumeCategory());
    }

    public void award(int amount, LedgerCategory category) {
        mutateBalance(amount, category, EconomyEvents.ADDITION, null);
    }

    public void initializeBalance(int amount) {
        replaceBalance(amount, LedgerCategory.INITIAL_GRANT);
    }

    public void replaceBalance(int amount, LedgerCategory category) {
        if (!(player instanceof ServerPlayer)) {
            balance = amount;
            return;
        }
        // Administrative replacements and round initialization are not earned income.
        mutateBalance(Math.subtractExact(amount, balance), category,
                EconomyEvents.REPLACEMENT, null);
    }

    public int mutateBalance(int requestedDelta, LedgerCategory category, ResourceLocation sourceId,
            @Nullable ServerPlayer counterparty) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            balance += requestedDelta;
            return requestedDelta;
        }
        if (!serverPlayer.serverLevel().getServer().isSameThread()) {
            throw new IllegalStateException("Shop mutations require the server thread");
        }
        int previous = balance;
        // Negative balances are intentional in Evil War and some add-ons.
        var context = new BalanceMutationContext(serverPlayer, previous, requestedDelta, Integer.MIN_VALUE,
                category, sourceId, counterparty);
        var plan = EconomyEvents.MODIFY_BALANCE_MUTATION.invoker().modifyMutation(context,
                new BalanceMutationPlan(requestedDelta, context.defaultMinBalanceFloor()));
        var game = SREGameWorldComponent.KEY.getNullable(player.level());
        var role = game == null ? null : game.getRole(player);
        if (role != null && role.hasNoCoinSystem()) {
            if (plan.adjustedDelta() > 0) BuiltinRoleModuleHooks.get().convertCoins(player, plan.adjustedDelta());
            balance = 0;
        } else {
            balance = plan.applyTo(previous);
        }
        int applied = Math.subtractExact(balance, previous);
        if (applied != 0) {
            sync();
            EconomyEvents.BALANCE_COMMITTED.invoker().onBalanceCommitted(context, applied, balance);
        }
        return applied;
    }

    public void tryBuy(int index) {
        try (var scope = SuccessfulShopEffectScope.begin(player)) {
            if (!(player instanceof ServerPlayer buyer) || index < 0 || index >= getShopEntries().size())
                return;
            ShopEntry entry = getShopEntries().get(index);
            var currentRole = SREGameWorldComponent.KEY.get(player.level()).getRole(player);
            if (currentRole == null) return;
            var menu = io.wifi.starrailexpress.api.registry.RolePacks.components(currentRole.identifier())
                    .get(io.wifi.starrailexpress.api.registry.RoleComponents.SHOP);
            String offerKey = currentRole.identifier() + "/" + index;
            if (menu != null && (index >= menu.entries().size()
                    || rolePurchases.getOrDefault(offerKey, 0) >= menu.entries().get(index).maxPurchases())) return;
            if (BuiltinRoleModuleHooks.get().safeTime(player)) {
                this.player.displayClientMessage(Component.translatable("message.tip.purchase_failed_with_reason",
                                        Component.translatable("message.tip.purchase_failed.safe_time"))
                                .withStyle(ChatFormatting.DARK_RED), true);
                if (this.player instanceof ServerPlayer serverPlayer) {
                    serverPlayer.connection.send(new ClientboundSoundPacket(
                            BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL),
                            SoundSource.PLAYERS, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(), 1.0f,
                            0.9f + this.player.getRandom().nextFloat() * 0.2f, serverPlayer.getRandom().nextLong()));
                }
                return;
            }
            if (BuiltinRoleModuleHooks.get().shopBanned(player)) {
                this.player.displayClientMessage(Component.translatable("message.tip.purchase_failed_with_reason",
                                        Component.translatable("message.tip.purchase_failed.shop_banned"))
                                .withStyle(ChatFormatting.DARK_RED), true);
                if (this.player instanceof ServerPlayer serverPlayer) {
                    serverPlayer.connection.send(new ClientboundSoundPacket(
                            BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL),
                            SoundSource.PLAYERS, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(), 1.0f,
                            0.9f + this.player.getRandom().nextFloat() * 0.2f, serverPlayer.getRandom().nextLong()));
                }
                return;
            }
            if (entry.stack().is(TMMItems.GRENADE) && this.grenadeLastPurchaseTime == 0L) {
                this.purchaseCooldowns.removeCooldown(BuiltInRegistries.ITEM.getKey(TMMItems.GRENADE));
                this.grenadeLastPurchaseTime = Long.MIN_VALUE;
            }
            int quote = DynamicShopComponent.KEY.get(this.player).effectivePrice(entry);
            var itemId = BuiltInRegistries.ITEM.getKey(entry.stack().getItem());
            List<Runnable> afterSuccess = new java.util.ArrayList<>();
            var context = new ShopPurchaseContext(buyer, itemId, index, quote,
                    entry.stack().copy(), player.level().getGameTime(), entry, afterSuccess::add);
            var verdict = EconomyEvents.BEFORE_SHOP_PURCHASE.invoker().onBeforePurchase(context,
                    new ShopPurchaseVerdict.AllowStandardItem(quote, entry.stack().copy(), -1));
            if (verdict instanceof ShopPurchaseVerdict.Deny deny) {
                if (deny.denialReasonTranslationKey() != null) {
                    buyer.displayClientMessage(Component.translatable(deny.denialReasonTranslationKey())
                            .withStyle(ChatFormatting.DARK_RED), true);
                }
                if (deny.triggerClientDenialShake()) {
                    buyer.playNotifySound(TMMSounds.UI_SHOP_BUY_FAIL, SoundSource.PLAYERS, 1, 1);
                }
                return;
            }
            int price = verdict.finalPrice();
            if (price < 0) return;
            boolean isOnCooldown = this.isShopOnCooldown(entry);
            boolean haveEnoughBalance = this.balance >= price;
            entry.setFailedMessage(null);
            if (haveEnoughBalance && !isOnCooldown
                    && entry.canDisplay(this.player) && entry.canBuy(this.player) && !entry.isSafeTime(this.player)
                    && EconomyEvents.ALLOW_PURCHASE.invoker().allow(context, price)
                    && grantPurchase(entry, verdict)) {
                this.total_cost += price;
                if (menu != null) rolePurchases.merge(offerKey, 1, Integer::sum);
                if (entry.stack().is(TMMItems.GRENADE)) { this.grenadeLastPurchaseTime = player.level().getGameTime(); }
                if (verdict.postPurchaseCooldownTicks() < 0) applyPurchaseCooldownOnBuy(entry);
                else this.purchaseCooldowns.addCooldown(itemId, verdict.postPurchaseCooldownTicks());
                // Record the offer first. The committed balance delta is authoritative for accounting.
                SRE.REPLAY_MANAGER.recordStoreBuy(buyer.getUUID(), itemId, entry.stack().getCount(), price);
                int applied = mutateBalance(-price, LedgerCategory.SHOP_PURCHASE, itemId, null);
                if (this.player instanceof ServerPlayer player) {
                    player.connection.send(
                            new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY),
                                    SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0f,
                                    0.9f + this.player.getRandom().nextFloat() * 0.2f, player.getRandom().nextLong()));
                    EconomyEvents.PURCHASE_COMMITTED.invoker().committed(context, price);
                    afterSuccess.forEach(Runnable::run);
                }
                if (applied != 0) return; // mutateBalance already synchronized balance and cooldown.
            } else {
                Component reason = null;
                boolean customMessageShown = false;
                if (isOnCooldown) {
                    int remainingSec = this.getShopCooldownRemainingSeconds(entry);
                    if (remainingSec > 0 && !usesItemCooldownAsShopCooldown(entry)) {
                        this.player.displayClientMessage(Component.translatable("message.tip.purchase_cooldown",
                                        remainingSec).withStyle(ChatFormatting.DARK_RED), true);
                        customMessageShown = true;
                    } else {
                        reason = Component.translatable("message.tip.purchase_failed.cooldown");
                    }
                } else if (!haveEnoughBalance) {
                    reason = Component.translatable("message.tip.purchase_failed.not_enough_money");
                } else { reason = entry.getFailedMessage(); }
                if (!customMessageShown) {
                    if (reason != null) {
                        this.player.displayClientMessage(Component.translatable("message.tip.purchase_failed_with_reason", reason)
                                        .withStyle(ChatFormatting.DARK_RED), true);
                    } else {
                        this.player.displayClientMessage(
                                Component.translatable("message.tip.purchase_failed").withStyle(ChatFormatting.DARK_RED), true);
                    }
                }
                if (this.player instanceof ServerPlayer player) {
                    player.connection.send(new ClientboundSoundPacket(
                            BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY_FAIL), SoundSource.PLAYERS,
                            player.getX(), player.getY(), player.getZ(), 1.0f,
                            0.9f + this.player.getRandom().nextFloat() * 0.2f, player.getRandom().nextLong()));
                }
            }
            this.sync();
        }
    }
    private boolean grantPurchase(ShopEntry entry, ShopPurchaseVerdict verdict) {
        if (verdict instanceof ShopPurchaseVerdict.AllowInstantEffect effect) {
            if (effect.instantServerEffect() instanceof EconomyEvents.CheckedEffect checked) return checked.activate();
            effect.instantServerEffect().run();
            return true;
        }
        var standard = (ShopPurchaseVerdict.AllowStandardItem) verdict;
        return ItemStack.matches(entry.stack(), standard.grantedStack())
                ? entry.onBuy(player) : entry.grantStack(player, standard.grantedStack());
    }

    /**
     * Instant-trigger shop skill items (non-handheld abilities whose personal/global cooldown lives on {@link ItemCooldowns}).
     * Physical weapons/tools are excluded so handheld usage CD never blocks or displays on shop cards.
     */
    public static boolean isInstantSkillItem(@Nullable Item item) {
        if (item == null) { return false; }
        return item == TMMItems.PSYCHO_MODE
                || item == TMMItems.BLACKOUT
                || item == TMMItems.MONITOR_BROKEN
                || BuiltinRoleModuleHooks.get().isInstantSkill(item);
    }
    public static boolean usesItemCooldownAsShopCooldown(@Nullable ShopEntry entry) {
        if (entry == null || entry.stack().isEmpty()) { return false; }
        return entry.usesItemCooldownAsShopCooldown() || isInstantSkillItem(entry.stack().getItem());
    }
    public static int resolvePurchaseCooldownTicks(@NotNull ShopEntry entry) {
        if (entry.stack().isEmpty()) { return 0; }
        Item item = entry.stack().getItem();
        int dedicatedTicks = -1;
        if (item == TMMItems.GRENADE || item == TMMItems.STICKY_GRENADE || item == TMMItems.TIMED_GRENADE) {
            dedicatedTicks = Math.max(0, SREConfig.instance().grenadePurchaseCooldown) * 20;
        } else {
            dedicatedTicks = BuiltinRoleModuleHooks.get().dedicatedCooldown(item);
        }
        int tableTicks = 0;
        Integer coreCd = GameConstants.ITEM_COOLDOWNS.get(item);
        if (coreCd != null && coreCd > 0) {
            tableTicks = coreCd;
        } else {
            Integer nrCd = BuiltinRoleModuleHooks.get().itemCooldown(item);
            if (nrCd != null && nrCd > 0) {
                tableTicks = nrCd;
            }
        }
        return ShopPurchaseCooldownTracker.resolveDurationTicks(
                entry.getPurchaseCooldownTicks(), dedicatedTicks, tableTicks);
    }
    private void applyPurchaseCooldownOnBuy(@NotNull ShopEntry entry) {
        if (entry.stack().isEmpty()) { return; }
        // Instant skills set their exact personal/role/global skill cooldown in onBuy unless explicitly overridden.
        if (usesItemCooldownAsShopCooldown(entry) && entry.getPurchaseCooldownTicks() < 0) {
            return;
        }
        int cdTicks = resolvePurchaseCooldownTicks(entry);
        if (cdTicks > 0) {
            this.purchaseCooldowns.addCooldown(BuiltInRegistries.ITEM.getKey(entry.stack().getItem()), cdTicks);
        }
    }
    public void setPurchaseCooldown(@Nullable Item item, int durationTicks) {
        if (item == null) { return; }
        if (this.purchaseCooldowns.addCooldown(BuiltInRegistries.ITEM.getKey(item), durationTicks)) {
            this.sync();
        }
    }
    public void removePurchaseCooldown(@Nullable Item item) {
        if (item == null) { return; }
        if (this.purchaseCooldowns.removeCooldown(BuiltInRegistries.ITEM.getKey(item))) {
            this.sync();
        }
    }
    public void clearPurchaseCooldowns() {
        boolean dirty = this.purchaseCooldowns.clear();
        if (this.grenadeLastPurchaseTime != Long.MIN_VALUE) {
            this.grenadeLastPurchaseTime = Long.MIN_VALUE;
            dirty = true;
        }
        if (dirty) { this.sync(); }
    }
    public int getPurchaseCooldownRemainingTicks(@Nullable Item item) {
        if (item == null) { return 0; }
        return this.purchaseCooldowns.getRemainingTicks(BuiltInRegistries.ITEM.getKey(item));
    }
    public int getPurchaseCooldownRemainingSeconds(@Nullable Item item) {
        if (item == null) { return 0; }
        return this.purchaseCooldowns.getRemainingSeconds(BuiltInRegistries.ITEM.getKey(item));
    }
    public float getPurchaseCooldownPercent(@Nullable Item item, float partialTick) {
        if (item == null) { return 0.0f; }
        return this.purchaseCooldowns.getCooldownPercent(BuiltInRegistries.ITEM.getKey(item), partialTick);
    }
    public boolean isShopOnCooldown(@Nullable ShopEntry entry) {
        if (entry == null || entry.stack().isEmpty()) { return false; }
        Item item = entry.stack().getItem();
        if (this.purchaseCooldowns.isOnCooldown(BuiltInRegistries.ITEM.getKey(item))) { return true; }
        return usesItemCooldownAsShopCooldown(entry) && this.player.getCooldowns().isOnCooldown(item);
    }
    public boolean isShopOnCooldown(@Nullable Item item) {
        if (item == null) { return false; }
        if (this.purchaseCooldowns.isOnCooldown(BuiltInRegistries.ITEM.getKey(item))) { return true; }
        return isInstantSkillItem(item) && this.player.getCooldowns().isOnCooldown(item);
    }
    public float getShopCooldownPercent(@Nullable ShopEntry entry, float partialTick) {
        if (entry == null || entry.stack().isEmpty()) { return 0.0f; }
        Item item = entry.stack().getItem();
        float pct = this.purchaseCooldowns.getCooldownPercent(BuiltInRegistries.ITEM.getKey(item), partialTick);
        if (usesItemCooldownAsShopCooldown(entry)) {
            pct = Math.max(pct, this.player.getCooldowns().getCooldownPercent(item, partialTick));
        }
        return pct;
    }
    public float getShopCooldownPercent(@Nullable Item item, float partialTick) {
        if (item == null) { return 0.0f; }
        float pct = this.purchaseCooldowns.getCooldownPercent(BuiltInRegistries.ITEM.getKey(item), partialTick);
        if (isInstantSkillItem(item)) {
            pct = Math.max(pct, this.player.getCooldowns().getCooldownPercent(item, partialTick));
        }
        return pct;
    }
    public int getShopCooldownRemainingSeconds(@Nullable ShopEntry entry) {
        if (entry == null || entry.stack().isEmpty()) { return 0; }
        Item item = entry.stack().getItem();
        int sec = this.purchaseCooldowns.getRemainingSeconds(BuiltInRegistries.ITEM.getKey(item));
        if (usesItemCooldownAsShopCooldown(entry)) {
            sec = Math.max(sec, resolveItemCooldownRemainingSeconds(this.player.getCooldowns(), item));
        }
        return sec;
    }
    public int getShopCooldownRemainingSeconds(@Nullable Item item) {
        if (item == null) { return 0; }
        int sec = this.purchaseCooldowns.getRemainingSeconds(BuiltInRegistries.ITEM.getKey(item));
        if (isInstantSkillItem(item)) {
            sec = Math.max(sec, resolveItemCooldownRemainingSeconds(this.player.getCooldowns(), item));
        }
        return sec;
    }
    private static int resolveItemCooldownRemainingSeconds(@NotNull ItemCooldowns cooldowns, @NotNull Item item) {
        ItemCooldowns.CooldownInstance instance = cooldowns.cooldowns.get(item);
        if (instance == null) { return 0; }
        int remainingTicks = instance.endTime - cooldowns.tickCount;
        return remainingTicks <= 0 ? 0 : (remainingTicks + 19) / 20;
    }
    private @NotNull List<ShopEntry> getShopEntries() {
        final var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        final var role = gameWorldComponent.getRole(player);
        if (gameWorldComponent != null && role != null && GameUtils.isPlayerAliveAndSurvival(player)) {
            final var shopEntries = ShopContent.getShopEntries(role.getIdentifier());
            if (shopEntries != null && !shopEntries.isEmpty()) { return shopEntries; }
        }
        return List.of();
    }
    @Override public void clientTick() {
        this.purchaseCooldowns.tick();
    }
    @Override public void serverTick() {
        this.purchaseCooldowns.tick();
    }
    public static boolean useBlackoutWithMultiplier(@NotNull Player player, double multtiplier) {
        return useBlackout(player, (int) ((double) SREWorldBlackoutComponent.getMaxDuration(player.level()) * multtiplier));
    }
    public static boolean useBlackout(@NotNull Player player, int duration) {
        boolean ninja = ProductionBalance.active(player, Role.NINJA);
        if (ninja) duration = 10 * 20;
        var override = RoleBehaviorEvents.blackoutFor(player);
        if (override != null) return override.activate(player, duration);
        SREWorldBlackoutComponent blackCCA = SREWorldBlackoutComponent.KEY.get(player.level());
        if (blackCCA.blackOutRemainingTicks > 0)
            return false;
        boolean triggered = blackCCA.triggerBlackout(true, duration);
        if (triggered) {
            int cooldown = RoundRules.active().blackoutCooldown(GameConstants.getBlackoutCooldownGlobal());
            if (cooldown > 0) player.level().players().forEach(p -> {
                if (RoleBehaviorEvents.blackoutFor(p) == null) p.getCooldowns().addCooldown(TMMItems.BLACKOUT, cooldown);
            });
            SRE.REPLAY_MANAGER.recordSkillUsed(player.getUUID(), BuiltInRegistries.ITEM.getKey(TMMItems.BLACKOUT));
            player.getCooldowns().addCooldown(TMMItems.BLACKOUT, GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.BLACKOUT, 0));
        }
        if (ninja && triggered) completeCooldown(player, Role.NINJA, TMMItems.BLACKOUT, 45 * 20);
        return triggered;
    }
    private static void completeCooldown(Player player, Role role, Item item, int ticks) {
        SuccessfulShopEffectScope.completeSuccessfulEffect(player, () -> {
            if (ProductionBalance.active(player, role)) player.getCooldowns().addCooldown(item, ticks);
        });
    }
    public static boolean useMonitorBroken(@NotNull Player player, int duration) {
        SREMonitorWorldComponent monitorCCA = SREMonitorWorldComponent.KEY.get(player.level());
        if (monitorCCA.brokenTime > 0)
            return false;
        boolean triggered = monitorCCA.triggerBroken(true, duration);
        if (triggered) {
            BuiltinRoleModuleHooks.get().monitorSound(player);
            player.level().players().forEach(p -> p.getCooldowns().addCooldown(TMMItems.MONITOR_BROKEN,
                            GameConstants.getMonitorBrokenCooldownGlobal()));
            SRE.REPLAY_MANAGER.recordSkillUsed(player.getUUID(), BuiltInRegistries.ITEM.getKey(TMMItems.MONITOR_BROKEN));
            player.getCooldowns().addCooldown(TMMItems.MONITOR_BROKEN,
                    GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.MONITOR_BROKEN, 0));
        }
        return triggered;
    }
    public static boolean useBlackout(@NotNull Player player) {
        return useBlackout(player, SREWorldBlackoutComponent.getMaxDuration(player.level()));
    }
    public static void addGlobalPsychoCooldown(Player player) {
        var gamecca = SREGameWorldComponent.getInstance(player);
        for (var p : player.level().players()) {
            if (GameUtils.isPlayerAliveAndSurvival(p) && gamecca.isKillerTeam(p)) {
                if (!p.getCooldowns().isOnCooldown(TMMItems.PSYCHO_MODE) && !p.getUUID().equals(player.getUUID())) {
                    p.getCooldowns().addCooldown(TMMItems.PSYCHO_MODE, SREConfig.instance().psychoGlobalCooldown * 20);
                }
            }
        }
    }
    public static boolean usePsychoMode(@NotNull Player player, double multtiplier, int armour) {
        boolean started = SREPlayerPsychoComponent.KEY.get(player).startPsycho(multtiplier, armour);
        if (started) {
            player.getCooldowns().addCooldown(TMMItems.PSYCHO_MODE,
                    GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.PSYCHO_MODE, 0));
            addGlobalPsychoCooldown(player);
            BuiltinRoleModuleHooks.get().psychoStarted(player);
            SRE.REPLAY_MANAGER.recordSkillUsed(player.getUUID(), BuiltInRegistries.ITEM.getKey(TMMItems.PSYCHO_MODE));
        }
        if (started && ProductionBalance.active(player, Role.BLOOD_FEUDIST)) {
            completeCooldown(player, Role.BLOOD_FEUDIST, TMMItems.PSYCHO_MODE, 90 * 20);
        }
        return started;
    }
    public static boolean usePsychoMode_time(@NotNull Player player, int time, int armour) {
        boolean started = SREPlayerPsychoComponent.KEY.get(player).startPsycho_time(time, armour);
        if (started) {
            player.getCooldowns().addCooldown(TMMItems.PSYCHO_MODE,
                    GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.PSYCHO_MODE, 0));
            SRE.REPLAY_MANAGER.recordSkillUsed(player.getUUID(), BuiltInRegistries.ITEM.getKey(TMMItems.PSYCHO_MODE));
        }
        return started;
    }
    public static boolean usePsychoMode(@NotNull Player player, double multtiplier) {
        return usePsychoMode(player, multtiplier, 1);
    }
    public static boolean usePsychoMode(@NotNull Player player) { return usePsychoMode(player, 1d); }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("Balance", this.balance);
        this.purchaseCooldowns.writeToNbt(tag, NBT_PURCHASE_COOLDOWNS);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.balance = tag.getInt("Balance");
        this.purchaseCooldowns.readFromNbt(tag, NBT_PURCHASE_COOLDOWNS);
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
