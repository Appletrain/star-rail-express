// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.block_entity;
import io.wifi.starrailexpress.util.ShopEntry;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import org.agmas.noellesroles.Noellesroles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
public final class GoodsBindingStorage {
   public static final String DIR_NAME = "goods_bindings";
   public static final String EXTENSION = ".snbt";
   private GoodsBindingStorage() {
   }
   public static String sanitize(String name) {
      if (name == null) { return null; }
      String cleaned = name.trim();
      if (cleaned.toLowerCase().endsWith(EXTENSION)) { cleaned = cleaned.substring(0, cleaned.length() - EXTENSION.length()); }
      cleaned = cleaned.replaceAll("[^A-Za-z0-9_.\\-]", "").replace("..", "");
      if (cleaned.isEmpty() || cleaned.equals(".")) { return null; }
      return cleaned;
   }
   public static Path dir(MinecraftServer server) { return server.getWorldPath(LevelResource.ROOT).resolve(DIR_NAME); }
   public static Path file(MinecraftServer server, String sanitizedName) {
      return dir(server).resolve(sanitizedName + EXTENSION);
   }
   public static boolean exists(MinecraftServer server, String sanitizedName) {
      return Files.isRegularFile(file(server, sanitizedName));
   }
   public static long lastModified(MinecraftServer server, String sanitizedName) {
      Path p = file(server, sanitizedName);
      try {
         if (!Files.isRegularFile(p)) { return -1L; }
         return Files.getLastModifiedTime(p).toMillis();
      } catch (IOException e) { return -1L; }
   }
   public static List<String> listNames(MinecraftServer server) {
      List<String> names = new ArrayList<>();
      Path dir = dir(server);
      if (!Files.isDirectory(dir)) { return names; }
      try (var stream = Files.list(dir)) {
         stream.filter(Files::isRegularFile).map(p -> p.getFileName().toString())
               .filter(n -> n.toLowerCase().endsWith(EXTENSION)).map(n -> n.substring(0, n.length() - EXTENSION.length()))
               .sorted().forEach(names::add);
      } catch (IOException e) {
         Noellesroles.LOGGER.error("[GoodsBinding] 无法列出绑定文件目录: {}", String.valueOf(e));
      }
      return names;
   }
   public static void write(MinecraftServer server, String sanitizedName, CompoundTag tag) throws IOException {
      Path dir = dir(server);
      Files.createDirectories(dir);
      Path target = file(server, sanitizedName);
      Path temp = target.resolveSibling(target.getFileName() + ".tmp");
      String snbt = NbtUtils.structureToSnbt(tag);
      Files.writeString(temp, snbt);
      try {
         Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (Exception atomicFailed) { Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING); }
   }
   public static CompoundTag read(MinecraftServer server, String sanitizedName) {
      Path p = file(server, sanitizedName);
      if (!Files.isRegularFile(p)) { return null; }
      try {
         return NbtUtils.snbtToStructure(Files.readString(p));
      } catch (Exception e) {
         Noellesroles.LOGGER.error("[GoodsBinding] 读取绑定文件失败 {}: {}", sanitizedName, String.valueOf(e));
         return null;
      }
   }
   public static CompoundTag saveEntry(ShopEntry entry, HolderLookup.Provider provider) {
      CompoundTag entryTag = new CompoundTag();
      entryTag.putInt("price", entry.price());
      entryTag.putString("currency", entry.currency().serializedName());
      entryTag.putInt("weight", entry.weight());
      entryTag.put("item", entry.stack().save(provider));
      return entryTag;
   }
   public static Optional<ShopEntry> loadEntry(CompoundTag entry, HolderLookup.Provider provider) {
      if (!entry.contains("item")) { return Optional.empty(); }
      int price = entry.contains("price") ? entry.getInt("price") : 0;
      int weight = entry.contains("weight") ? Math.max(1, entry.getInt("weight")) : 1;
      ShopEntry.Currency currency = entry.contains("currency", Tag.TAG_STRING)
            ? ShopEntry.Currency.fromSerializedName(entry.getString("currency"))
            : ShopEntry.Currency.MONEY;
      try {
         ItemStack item = ItemStack.parse(provider, entry.get("item")).orElse(ItemStack.EMPTY);
         if (item.isEmpty()) { return Optional.empty(); }
         return Optional.of(new ShopEntry(item, price, ShopEntry.Type.TOOL, currency, weight));
      } catch (Exception e) {
         Noellesroles.LOGGER.error("[GoodsBinding] 商品反序列化异常: {}", String.valueOf(e));
         return Optional.empty();
      }
   }
   public static ListTag saveEntries(List<ShopEntry> items, HolderLookup.Provider provider) {
      ListTag list = new ListTag();
      for (ShopEntry entry : items) {
         ItemStack stack = entry.stack();
         if (stack == null || stack.isEmpty()) { continue; }
         list.add(saveEntry(entry, provider));
      }
      return list;
   }
   public static List<ShopEntry> loadEntries(CompoundTag tag, HolderLookup.Provider provider) {
      List<ShopEntry> items = new ArrayList<>();
      if (!tag.contains("shop", Tag.TAG_LIST)) { return items; }
      ListTag list = tag.getList("shop", Tag.TAG_COMPOUND);
      for (Tag t : list) {
         if (t.getId() != Tag.TAG_COMPOUND) { continue; }
         loadEntry((CompoundTag) t, provider).ifPresent(items::add);
      }
      return items;
   }
}
