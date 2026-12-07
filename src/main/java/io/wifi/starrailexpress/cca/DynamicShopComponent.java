// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import java.util.HashMap;
import java.util.Map;
public class DynamicShopComponent implements RoleComponent {
    public static final ComponentKey<DynamicShopComponent> KEY = ComponentRegistry.getOrCreate(SRE.id("dynamic_shop"),
            DynamicShopComponent.class);
    private final Player player;
    private final Map<ResourceLocation, PriceModifier> modifiers = new HashMap<>();
    private final Map<ResourceLocation, Integer> purchaseCounts = new HashMap<>();
    public DynamicShopComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return this.player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    @Override public void init() {
        boolean dirty = !this.modifiers.isEmpty() || !this.purchaseCounts.isEmpty();
        this.modifiers.clear();
        this.purchaseCounts.clear();
        if (dirty) {
            this.sync();
        }
    }
    @Override public void clear() { init(); }
    public void sync() {
        if (!this.player.level().isClientSide) { KEY.sync(this.player); }
    }
    public void setPercentDiscount(ResourceLocation item, int percent) {
        int clamped = Math.min(100, percent);
        setModifier(item, (100 - clamped) / 100.0, 0);
    }
    public void setFlatReduction(ResourceLocation item, int amount) { setModifier(item, 1.0, amount); }
    public void setMultiplier(ResourceLocation item, double multiplier) { setModifier(item, Math.max(0.0, multiplier), 0); }
    public void setModifier(ResourceLocation item, double multiplier, int flatReduction) {
        if (item == null) { return; }
        this.modifiers.put(item, new PriceModifier(Math.max(0.0, multiplier), Math.max(0, flatReduction)));
        this.sync();
    }
    public void clearModifier(ResourceLocation item) {
        if (this.modifiers.remove(item) != null) { this.sync(); }
    }
    public void clearAllModifiers() {
        if (!this.modifiers.isEmpty()) {
            this.modifiers.clear();
            this.sync();
        }
    }
    public boolean hasModifier(ResourceLocation item) { return this.modifiers.containsKey(item); }
    public int effectivePrice(ResourceLocation item, int basePrice) {
        PriceModifier modifier = this.modifiers.get(item);
        if (modifier == null) { return basePrice; }
        double price = basePrice * modifier.multiplier - modifier.flatReduction;
        return Math.max(0, (int) Math.round(price));
    }
    public int effectivePrice(@NotNull ShopEntry entry) { return effectivePrice(itemId(entry.stack()), entry.price()); }
    public int getPurchaseCount(ResourceLocation item) { return this.purchaseCounts.getOrDefault(item, 0); }
    public int recordPurchase(ResourceLocation item) {
        if (item == null) { return 0; }
        int next = getPurchaseCount(item) + 1;
        this.purchaseCounts.put(item, next);
        this.sync();
        return next;
    }
    private static ResourceLocation itemId(@NotNull ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()); }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        CompoundTag modifiersTag = new CompoundTag();
        for (Map.Entry<ResourceLocation, PriceModifier> entry : this.modifiers.entrySet()) {
            CompoundTag modifierTag = new CompoundTag();
            modifierTag.putDouble("mul", entry.getValue().multiplier);
            modifierTag.putInt("flat", entry.getValue().flatReduction);
            modifiersTag.put(entry.getKey().toString(), modifierTag);
        }
        tag.put("modifiers", modifiersTag);
        CompoundTag purchasesTag = new CompoundTag();
        for (Map.Entry<ResourceLocation, Integer> entry : this.purchaseCounts.entrySet()) {
            purchasesTag.putInt(entry.getKey().toString(), entry.getValue());
        }
        tag.put("purchases", purchasesTag);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.modifiers.clear();
        CompoundTag modifiersTag = tag.getCompound("modifiers");
        for (String key : modifiersTag.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id == null) { continue; }
            CompoundTag modifierTag = modifiersTag.getCompound(key);
            this.modifiers.put(id, new PriceModifier(modifierTag.getDouble("mul"), modifierTag.getInt("flat")));
        }
        this.purchaseCounts.clear();
        CompoundTag purchasesTag = tag.getCompound("purchases");
        for (String key : purchasesTag.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id != null) { this.purchaseCounts.put(id, purchasesTag.getInt(key)); }
        }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    private record PriceModifier(double multiplier, int flatReduction) {
    }
}
