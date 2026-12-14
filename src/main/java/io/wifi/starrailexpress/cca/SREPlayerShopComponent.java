// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;
import io.wifi.starrailexpress.SRE;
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
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.init.NRSounds;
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
    public void addToBalance(int amount) {
        if (tryConvertWizardBalance(amount)) { return; }
        this.setBalance(this.balance + amount);
    }
    public void setBalance(int amount) {
        if (tryConvertWizardBalance(amount)) { return; }
        if (this.balance != amount) {
            this.balance = amount;
            this.sync();
        }
    }
    private boolean tryConvertWizardBalance(int amount) {
        if (this.player.level().isClientSide) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(this.player.level());
        if (gameWorld == null) { return false; }
        var role = gameWorld.getRole(this.player);
        if (role == null || !role.hasNoCoinSystem()) { return false; }
        if (role == org.agmas.noellesroles.role.ModRoles.WIZARD && amount > 0) {
            org.agmas.noellesroles.component.ModComponents.WIZARD.get(this.player).addMana(
                    amount * org.agmas.noellesroles.config.NoellesRolesConfig.HANDLER.instance().wizardManaPerCoin);
        }
        if (this.balance != 0) {
            this.balance = 0;
            this.sync();
        }
        return true;
    }
    public void tryBuy(int index) {
        if (index < 0 || index >= getShopEntries().size())
            return;
        ShopEntry entry = getShopEntries().get(index);
        if (this.player.hasEffect(ModEffects.SAFE_TIME)) {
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
        if (this.player.hasEffect(ModEffects.SHOP_BANNED)) {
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
        final int price = DynamicShopComponent.KEY.get(this.player).effectivePrice(entry);
        boolean isOnCooldown = this.isShopOnCooldown(entry);
        boolean haveEnoughBalance = this.balance >= price;
        entry.setFailedMessage(null);
        if (haveEnoughBalance && !isOnCooldown
                && entry.canDisplay(this.player) && entry.canBuy(this.player) && !entry.isSafeTime(this.player)
                && entry.onBuy(this.player)) {
            this.total_cost += price;
            this.balance -= price;
            if (entry.stack().is(TMMItems.GRENADE)) { this.grenadeLastPurchaseTime = player.level().getGameTime(); }
            applyPurchaseCooldownOnBuy(entry);
            if (this.player instanceof ServerPlayer player) {
                player.connection.send(
                        new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(TMMSounds.UI_SHOP_BUY),
                                SoundSource.PLAYERS, player.getX(), player.getY(), player.getZ(), 1.0f,
                                0.9f + this.player.getRandom().nextFloat() * 0.2f, player.getRandom().nextLong()));
                SRE.REPLAY_MANAGER.recordStoreBuy(player.getUUID(),
                        BuiltInRegistries.ITEM.getKey(entry.stack().getItem()), entry.stack().getCount(), price);
            }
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
    /**
     * Instant-trigger shop skill items (non-handheld abilities whose personal/global cooldown lives on {@link ItemCooldowns}).
     * Physical weapons/tools are excluded so handheld usage CD never blocks or displays on shop cards.
     */
    public static boolean isInstantSkillItem(@Nullable Item item) {
        if (item == null) { return false; }
        return item == TMMItems.PSYCHO_MODE
                || item == TMMItems.BLACKOUT
                || item == TMMItems.MONITOR_BROKEN
                || item == ModItems.LIGHTUP
                || item == ModItems.MONITOR_RECOVERY
                || item == ModItems.DREAM_BLACKOUT
                || item == ModItems.TAOMUDING
                || item == ModItems.SINGER_MUSIC_DISC;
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
        } else if (item == ModItems.SHORT_SHOTGUN) {
            dedicatedTicks = 30 * 20;
        }
        int tableTicks = 0;
        Integer coreCd = GameConstants.ITEM_COOLDOWNS.get(item);
        if (coreCd != null && coreCd > 0) {
            tableTicks = coreCd;
        } else {
            Integer nrCd = ModItems.ITEM_COOLDOWNS.get(item);
            if (nrCd != null && nrCd > 0) {
                tableTicks = nrCd;
            }
        }
        return ShopPurchaseCooldownTracker.resolveDurationTicks(
                entry.getPurchaseCooldownTicks(), dedicatedTicks, tableTicks,
                SREConfig.instance().defaultShopPurchaseCooldown);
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
        SREWorldBlackoutComponent blackCCA = SREWorldBlackoutComponent.KEY.get(player.level());
        if (blackCCA.blackOutRemainingTicks > 0)
            return false;
        boolean triggered = blackCCA.triggerBlackout(true, duration);
        if (triggered) {
            player.level().players().forEach(
                    p -> p.getCooldowns().addCooldown(TMMItems.BLACKOUT, GameConstants.getBlackoutCooldownGlobal()));
            SRE.REPLAY_MANAGER.recordSkillUsed(player.getUUID(), BuiltInRegistries.ITEM.getKey(TMMItems.BLACKOUT));
            player.getCooldowns().addCooldown(TMMItems.BLACKOUT, GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.BLACKOUT, 0));
        }
        return triggered;
    }
    public static boolean useMonitorBroken(@NotNull Player player, int duration) {
        SREMonitorWorldComponent monitorCCA = SREMonitorWorldComponent.KEY.get(player.level());
        if (monitorCCA.brokenTime > 0)
            return false;
        boolean triggered = monitorCCA.triggerBroken(true, duration);
        if (triggered) {
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    NRSounds.SHORT_CIRCUIT, SoundSource.MASTER, 5.0F, 1.0F);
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
            SRE.REPLAY_MANAGER.recordSkillUsed(player.getUUID(), BuiltInRegistries.ITEM.getKey(TMMItems.PSYCHO_MODE));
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
