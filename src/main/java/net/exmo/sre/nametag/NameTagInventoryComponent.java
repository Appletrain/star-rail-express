// SPDX-License-Identifier: GPL-3.0-or-later
package net.exmo.sre.nametag;
import io.wifi.starrailexpress.contract.record.TitleProviderSpi;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import java.util.ArrayList;
public class NameTagInventoryComponent implements RoleComponent {
    public static final ComponentKey<NameTagInventoryComponent> KEY = ComponentRegistry.getOrCreate(
            SRE.id("nametag_inventory"), NameTagInventoryComponent.class);
    private final Player player;
    public ArrayList<String> nameTags = new ArrayList<>();
    public String CurrentNameTag = "";
    public NameTagInventoryComponent(Player player) { this.player = player; }
    public static void disableGlobalNetworkSync() {}
    public void disableNetworkSync() {}
    public MutableComponent generate() {
        var prefix = TitleProviderSpi.EVENT.invoker().prefix(player, CurrentNameTag);
        if (prefix != null) return prefix.getString().isEmpty() ? null : prefix.copy();
        ArrayList<MutableComponent> toAddNameTags = new ArrayList<>();
        if (getPlayer().isSpectator()) { toAddNameTags.add(Component.translatable("starrailexpress.tag.spectator")); }
        if (CurrentNameTag != null && !CurrentNameTag.isBlank()) { toAddNameTags.add(Component.translatable(CurrentNameTag)); }
        if (!toAddNameTags.isEmpty()) {
            return ComponentUtils.formatList(toAddNameTags, Component.literal(" "), t -> t).copy().append(" ");
        }
        return null;
    }
    @Override public boolean shouldSyncWith(ServerPlayer p) { return this.player == p || TitleProviderSpi.EVENT.invoker().publicTitle(); }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider provider) {
        nameTags.clear();
        nameTags.addAll(tag.getList("nameTags", Tag.TAG_STRING).stream().map(Tag::getAsString).toList());
        CurrentNameTag = tag.getString("CurrentNameTag");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag list = new ListTag();
        for (String nt : nameTags) list.add(StringTag.valueOf(nt));
        tag.put("nameTags", list);
        tag.putString("CurrentNameTag", CurrentNameTag);
    }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        this.nameTags.clear();
        this.CurrentNameTag = "";
        syncChange();
    }
    @Override public void clear() { this.init(); }
    private void syncChange() {
        sync();
        if (!player.level().isClientSide()) TitleProviderSpi.EVENT.invoker().changed(player);
    }
    public void sync() { if (!this.player.level().isClientSide()) KEY.sync(this.player); }
    public void addNameTag(String nameTag) {
        if (!nameTags.contains(nameTag)) {
            nameTags.add(nameTag);
            syncChange();
        }
    }
    public void removeNameTag(String nameTag) {
        if (nameTags.remove(nameTag)) {
            if (nameTag.equals(CurrentNameTag)) CurrentNameTag = "";
            syncChange();
        }
    }
    public void setCurrentNameTag(String nameTag) {
        if (nameTags.contains(nameTag)) {
            CurrentNameTag = nameTag;
            syncChange();
        }
    }
    public String getCurrentNameTag() { return CurrentNameTag; }
    public boolean isNetworkSyncEnabled() { return false; }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) { writeToNbt(tag, lookup); }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider lookup) { readFromNbt(tag, lookup); }
}
