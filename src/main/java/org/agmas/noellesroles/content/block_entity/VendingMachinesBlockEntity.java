// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.block_entity;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModBlocks;
import org.jetbrains.annotations.Nullable;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
public class VendingMachinesBlockEntity extends BlockEntity implements GoodsContainer {
   private final List<ShopEntry> items = new ArrayList<>();
   private String boundFile = null;
   private long boundFileMtime = -1L;
   public VendingMachinesBlockEntity(BlockPos pos, BlockState state) {
      super(ModBlocks.VENDING_MACHINES_BLOCK_ENTITY, pos, state);
   }
   @Override public List<ShopEntry> getShops() {
      this.refreshBindingIfNeeded();
      return new ArrayList<ShopEntry>(items);
   }
   public void clearItems() {
      if (!this.items.isEmpty()) {
         this.items.clear();
         this.setChanged();
         this.persistBindingIfNeeded();
      }
   }
   @Override public String getBoundFile() { return this.boundFile; }
   @Override public void setBoundFile(String sanitizedName) {
      this.boundFile = sanitizedName;
      this.boundFileMtime = -1L;
      this.setChanged();
      if (this.level != null) {
         this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_CLIENTS);
      }
      if (sanitizedName != null) { this.refreshBindingIfNeeded(); }
   }
   @Override public CompoundTag toBindingTag(HolderLookup.Provider provider) {
      CompoundTag tag = new CompoundTag();
      tag.put("shop", GoodsBindingStorage.saveEntries(this.items, provider));
      return tag;
   }
   private void refreshBindingIfNeeded() {
      if (this.boundFile == null || this.level == null || this.level.isClientSide()) { return; }
      MinecraftServer server = this.level.getServer();
      if (server == null) { return; }
      long mtime = GoodsBindingStorage.lastModified(server, this.boundFile);
      if (mtime == -1L || mtime == this.boundFileMtime) { return; }
      this.boundFileMtime = mtime;
      CompoundTag tag = GoodsBindingStorage.read(server, this.boundFile);
      if (tag == null) { return; }
      this.items.clear();
      this.items.addAll(GoodsBindingStorage.loadEntries(tag, this.level.registryAccess()));
      this.setChanged();
      this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_CLIENTS);
   }
   private void persistBindingIfNeeded() {
      if (this.boundFile == null || this.level == null || this.level.isClientSide()) { return; }
      MinecraftServer server = this.level.getServer();
      if (server == null) { return; }
      try {
         GoodsBindingStorage.write(server, this.boundFile, this.toBindingTag(this.level.registryAccess()));
         this.boundFileMtime = GoodsBindingStorage.lastModified(server, this.boundFile);
      } catch (IOException e) {
         Noellesroles.LOGGER.error("[VendingMachine] 回写绑定文件失败 {}: {}", this.boundFile, String.valueOf(e));
      }
   }
   @Override public void addItem(ShopEntry shopEntry) {
      this.items.add(shopEntry);
      this.setChanged();
      this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_CLIENTS);
      this.persistBindingIfNeeded();
      if (this.level != null && !this.level.isClientSide()) {
         Noellesroles.LOGGER.debug("[VendingMachine] 添加商品: " + shopEntry.stack().getDisplayName().getString() +
               " 价格: " + shopEntry.price() +
               " 物品为空: " + shopEntry.stack().isEmpty());
      }
   }
   @Override public void removeItem(ItemStack it) {
      this.items.removeIf((itt) -> {
         return itt.stack().getItem().equals(it.getItem());
      });
      this.setChanged();
      this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_CLIENTS);
      this.persistBindingIfNeeded();
   }
   @Override public boolean removeItemStack(int stackid) {
      if (stackid < 0)
         return false;
      if (stackid >= this.items.size())
         return false;
      this.items.remove(stackid);
      this.setChanged();
      this.level.sendBlockUpdated(this.worldPosition, this.getBlockState(), this.getBlockState(), Block.UPDATE_CLIENTS);
      this.persistBindingIfNeeded();
      return true;
   }
   @Override protected void saveAdditional(CompoundTag compoundTag, HolderLookup.Provider provider) {
      super.saveAdditional(compoundTag, provider);
      ListTag list = new ListTag();
      for (int i = 0; i < this.items.size(); ++i) {
         CompoundTag entryTag = new CompoundTag();
         ShopEntry shopEntry = this.items.get(i);
         entryTag.putInt("price", shopEntry.price());
         entryTag.putString("currency", shopEntry.currency().serializedName());
         entryTag.putInt("weight", shopEntry.weight());
         ItemStack itemStack = shopEntry.stack();
         if (itemStack != null && !itemStack.isEmpty()) {
            entryTag.put("item", itemStack.save(provider));
         } else { continue; }
         list.add(entryTag);
      }
      compoundTag.put("shop", list);
      if (this.boundFile != null) { compoundTag.putString("boundFile", this.boundFile); }
   }
   @Override public CompoundTag getUpdateTag(HolderLookup.Provider registryLookup) {
      return this.saveWithoutMetadata(registryLookup);
   }
   @Override public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
      return ClientboundBlockEntityDataPacket.create(this);
   }
   @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider provider) {
      super.loadAdditional(tag, provider);
      items.clear();
      this.boundFile = tag.contains("boundFile", Tag.TAG_STRING) ? tag.getString("boundFile") : null;
      this.boundFileMtime = -1L;
      if (tag.contains("shop", Tag.TAG_LIST)) {
         ListTag shoptags = tag.getList("shop", Tag.TAG_COMPOUND);
         for (var s : shoptags) {
            if (s.getId() == Tag.TAG_COMPOUND) {
               var entry = (CompoundTag) (s);
               int price = 0;
               ItemStack item = ItemStack.EMPTY;
               if (entry.contains("price")) { price = entry.getInt("price"); }
               ShopEntry.Currency currency = ShopEntry.Currency.MONEY;
               if (entry.contains("currency", Tag.TAG_STRING)) {
                  currency = ShopEntry.Currency.fromSerializedName(entry.getString("currency"));
               }
               int weight = entry.contains("weight") ? Math.max(1, entry.getInt("weight")) : 1;
               if (entry.contains("item")) {
                  try {
                     CompoundTag itemTag = entry.getCompound("item");
                     if (itemTag.contains("id") && !itemTag.getString("id").equals("minecraft:air")
                           && itemTag.getByte("count") > 0) {
                        item = ItemStack.parse(provider, entry.get("item")).orElse(ItemStack.EMPTY);
                        if (item.isEmpty()) {
                           Noellesroles.LOGGER.warn("[VendingMachine] 警告: 物品解析失败");
                           continue;
                        }
                     } else {
                        item = ItemStack.EMPTY;
                        Noellesroles.LOGGER.warn("[VendingMachine] 检测到空物品或无效物品");
                        continue;
                     }
                  } catch (Exception e) {
                     Noellesroles.LOGGER.error("[VendingMachine] 物品反序列化异常: " + e.getMessage());
                     item = ItemStack.EMPTY;
                     continue;
                  }
               }
               items.add(new ShopEntry(item, price, ShopEntry.Type.TOOL, currency, weight));
            }
         }
      }
   }
}
