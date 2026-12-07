// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.block_entity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.block.SupplyCrateBlock;
import org.agmas.noellesroles.init.ModBlocks;
import org.jetbrains.annotations.Nullable;
import java.util.*;
public class SupplyCrateBlockEntity extends BlockEntity {
    private final List<SupplyCrateEntry> configItems = new ArrayList<>();
    private final List<ItemStack> currentItems = new ArrayList<>();
    private int refreshIntervalTicks = 200;
    private boolean refreshAllSimultaneously = false;
    private boolean sharedSupplies = false;
    private long lastRefreshTick = -1;
    private final Set<UUID> claimedPlayers = new HashSet<>();
    public SupplyCrateBlockEntity(BlockPos pos, BlockState state) { super(ModBlocks.SUPPLY_CRATE_BLOCK_ENTITY, pos, state); }
    public static void tick(Level level, BlockPos pos, BlockState state, SupplyCrateBlockEntity entity) {
        if (level.isClientSide()) return;
        long currentTick = level.getGameTime();
        if (entity.lastRefreshTick < 0) { entity.lastRefreshTick = currentTick; }
        long elapsed = currentTick - entity.lastRefreshTick;
        if (elapsed >= entity.refreshIntervalTicks && entity.refreshIntervalTicks > 0) {
            entity.refreshItems(level);
            entity.lastRefreshTick = currentTick;
        }
    }
    private void refreshItems(Level level) {
        currentItems.clear();
        claimedPlayers.clear();
        if (configItems.isEmpty()) return;
        if (refreshAllSimultaneously) {
            for (SupplyCrateEntry entry : configItems) {
                ItemStack stack = createItemStack(entry.itemId(), entry.count());
                if (!stack.isEmpty()) { currentItems.add(stack); }
            }
        } else {
            double totalWeight = configItems.stream().mapToDouble(SupplyCrateEntry::probability).sum();
            if (totalWeight <= 0) return;
            double random = level.getRandom().nextDouble() * totalWeight;
            double cumulative = 0;
            for (SupplyCrateEntry entry : configItems) {
                cumulative += entry.probability();
                if (random <= cumulative) {
                    ItemStack stack = createItemStack(entry.itemId(), entry.count());
                    if (!stack.isEmpty()) { currentItems.add(stack); }
                    break;
                }
            }
        }
        setChanged();
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.getChunkSource().blockChanged(worldPosition);
            if (!sharedSupplies) {
                BlockState currentState = level.getBlockState(worldPosition);
                if (currentState.hasProperty(SupplyCrateBlock.OPENED) && currentState.getValue(SupplyCrateBlock.OPENED)) {
                    level.setBlockAndUpdate(worldPosition, currentState.setValue(SupplyCrateBlock.OPENED, false));
                }
            }
        }
    }
    private ItemStack createItemStack(String itemId, int count) {
        try {
            ResourceLocation rl = ResourceLocation.tryParse(itemId);
            if (rl == null) return ItemStack.EMPTY;
            var item = BuiltInRegistries.ITEM.get(rl);
            if (item == null) return ItemStack.EMPTY;
            return new ItemStack(item, Math.max(1, count));
        } catch (Exception e) {
            Noellesroles.LOGGER.warn("[SupplyCrate] 无法创建物品: {}", itemId);
            return ItemStack.EMPTY;
        }
    }
    public List<ItemStack> claimItems(Player player) {
        if (currentItems.isEmpty()) return Collections.emptyList();
        if (sharedSupplies) {
            return new ArrayList<>(currentItems);
        } else {
            if (claimedPlayers.contains(player.getUUID())) { return Collections.emptyList(); }
            claimedPlayers.add(player.getUUID());
            setChanged();
            return new ArrayList<>(currentItems);
        }
    }
    public boolean hasItems(Player player) {
        if (currentItems.isEmpty()) return false;
        if (sharedSupplies) return true;
        return !claimedPlayers.contains(player.getUUID());
    }
    public List<SupplyCrateEntry> getConfigItems() { return Collections.unmodifiableList(configItems); }
    public void setConfigItems(List<SupplyCrateEntry> items) {
        configItems.clear();
        configItems.addAll(items);
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }
    public int getRefreshIntervalTicks() { return refreshIntervalTicks; }
    public void setRefreshIntervalTicks(int ticks) {
        this.refreshIntervalTicks = Math.max(20, ticks);
        setChanged();
    }
    public boolean isRefreshAllSimultaneously() { return refreshAllSimultaneously; }
    public void setRefreshAllSimultaneously(boolean v) {
        this.refreshAllSimultaneously = v;
        setChanged();
    }
    public boolean isSharedSupplies() { return sharedSupplies; }
    public void setSharedSupplies(boolean v) {
        this.sharedSupplies = v;
        setChanged();
    }
    public List<ItemStack> getCurrentItems() { return Collections.unmodifiableList(currentItems); }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.saveAdditional(tag, provider);
        ListTag configList = new ListTag();
        for (SupplyCrateEntry entry : configItems) {
            CompoundTag entryTag = new CompoundTag();
            entryTag.putString("itemId", entry.itemId());
            entryTag.putInt("count", entry.count());
            entryTag.putDouble("probability", entry.probability());
            configList.add(entryTag);
        }
        tag.put("configItems", configList);
        ListTag currentList = new ListTag();
        for (ItemStack stack : currentItems) {
            if (!stack.isEmpty()) { currentList.add(stack.save(provider)); }
        }
        tag.put("currentItems", currentList);
        tag.putInt("refreshIntervalTicks", refreshIntervalTicks);
        tag.putBoolean("refreshAllSimultaneously", refreshAllSimultaneously);
        tag.putBoolean("sharedSupplies", sharedSupplies);
        tag.putLong("lastRefreshTick", lastRefreshTick);
        ListTag claimedList = new ListTag();
        for (UUID uuid : claimedPlayers) {
            CompoundTag uuidTag = new CompoundTag();
            uuidTag.putUUID("uuid", uuid);
            claimedList.add(uuidTag);
        }
        tag.put("claimedPlayers", claimedList);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
        super.loadAdditional(tag, provider);
        configItems.clear();
        if (tag.contains("configItems", Tag.TAG_LIST)) {
            ListTag list = tag.getList("configItems", Tag.TAG_COMPOUND);
            for (Tag t : list) {
                CompoundTag entryTag = (CompoundTag) t;
                String itemId = entryTag.getString("itemId");
                int count = entryTag.getInt("count");
                double probability = entryTag.getDouble("probability");
                configItems.add(new SupplyCrateEntry(itemId, count, probability));
            }
        }
        currentItems.clear();
        if (tag.contains("currentItems", Tag.TAG_LIST)) {
            ListTag list = tag.getList("currentItems", Tag.TAG_COMPOUND);
            for (Tag t : list) {
                ItemStack stack = ItemStack.parse(provider, t).orElse(ItemStack.EMPTY);
                if (!stack.isEmpty()) { currentItems.add(stack); }
            }
        }
        refreshIntervalTicks = tag.getInt("refreshIntervalTicks");
        if (refreshIntervalTicks <= 0) refreshIntervalTicks = 200;
        refreshAllSimultaneously = tag.getBoolean("refreshAllSimultaneously");
        sharedSupplies = tag.getBoolean("sharedSupplies");
        lastRefreshTick = tag.getLong("lastRefreshTick");
        claimedPlayers.clear();
        if (tag.contains("claimedPlayers", Tag.TAG_LIST)) {
            ListTag list = tag.getList("claimedPlayers", Tag.TAG_COMPOUND);
            for (Tag t : list) {
                CompoundTag uuidTag = (CompoundTag) t;
                claimedPlayers.add(uuidTag.getUUID("uuid"));
            }
        }
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registryLookup) {
        return this.saveWithoutMetadata(registryLookup);
    }
    @Override public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
    public record SupplyCrateEntry(String itemId, int count, double probability) {}
}
