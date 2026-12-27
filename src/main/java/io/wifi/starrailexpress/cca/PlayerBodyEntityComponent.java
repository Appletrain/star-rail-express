// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.game.forensic.ForensicCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.RoleVisibilityService;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.gui.PlayerBodyEntityContainer;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.UUID;
public class PlayerBodyEntityComponent implements RoleComponent, ServerTickingComponent {
    public static final ComponentKey<PlayerBodyEntityComponent> KEY = ComponentRegistry.getOrCreate(SRE.id("body_entity"),
            PlayerBodyEntityComponent.class);
    public ResourceLocation playerRole = TMMRoles.CIVILIAN.identifier();
    public boolean vultured = false;
    public boolean isFakeBody = false;
    public PlayerBodyEntity playerBodyEntity;
    private String ownerName;
    private UUID killer;
    private UUID conspiratorEvidence;
    private ForensicCategory category;
    public ForensicCategory getForensicCategory() { return category; }
    private String deathReason = "";
    private final PlayerBodyEntityContainer corpseInventory = new PlayerBodyEntityContainer(54);
    public UUID skinUuid = null;
    public PlayerBodyEntityComponent(PlayerBodyEntity playerBodyEntity) { this.playerBodyEntity = playerBodyEntity; }
    public PlayerBodyEntityContainer getCorpseInventory() { return corpseInventory; }
    public String getOwnerName() { return ownerName; }
    public UUID getKillerUuid() { return killer; }
    public void setKillerUuid(UUID uuid) { setKillerUuid(uuid, true); }
    public void setKillerUuid(UUID uuid, boolean sync) {
        this.killer = uuid;
        if (sync && !playerBodyEntity.level().isClientSide) { sync(); }
    }
    public UUID getConspiratorEvidenceUuid() { return conspiratorEvidence; }
    public void setConspiratorEvidenceUuid(UUID uuid) { setConspiratorEvidenceUuid(uuid, true); }
    public void setConspiratorEvidenceUuid(UUID uuid, boolean sync) {
        this.conspiratorEvidence = uuid;
        if (sync && !playerBodyEntity.level().isClientSide) { sync(); }
    }
    public String getDeathReason() { return deathReason; }
    public void setDeathReason(String reason) { setDeathReason(reason, true); }
    public void setDeathReason(String reason, boolean sync) {
        this.deathReason = reason != null ? reason : "";
        if (sync && !playerBodyEntity.level().isClientSide) { sync(); }
    }
    @Override public void init() { this.sync(); }
    @Override public boolean shouldSyncWith(ServerPlayer sp) { return true; }
    @Override public void clear() {
        this.playerRole = TMMRoles.CIVILIAN.identifier();
        this.vultured = false;
        this.isFakeBody = false;
        this.killer = null;
        this.conspiratorEvidence = null;
        this.deathReason = "";
        for (int i = 0; i < 54; i++) { corpseInventory.setItem(i, ItemStack.EMPTY); }
        this.sync();
    }
    @Override public Player getPlayer() { return null; }
    public void sync() { KEY.sync(this.playerBodyEntity); }
    @Override public void writeToNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    public void writeToNbtFromBody(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putString("playerRole", playerRole.toString());
        tag.putBoolean("vultured", vultured);
        tag.putBoolean("isFakeBody", isFakeBody);
        if (killer != null) { tag.putUUID("Killer", killer); }
        if (conspiratorEvidence != null) { tag.putUUID("ConspiratorEvidence", conspiratorEvidence); }
        tag.putString("DeathReason", deathReason);
        ListTag items = new ListTag();
        for (int i = 0; i < 54; i++) {
            ItemStack stack = corpseInventory.getItem(i);
            if (!stack.isEmpty()) {
                if (stack.getCount() <= 0) { continue; }
                if (stack.getCount() > 99) { stack.setCount(99); }
                CompoundTag itemTag = new CompoundTag();
                Tag itemItemTag = stack.save(registryLookup);
                itemTag.put("Item", itemItemTag);
                itemTag.putByte("Slot", (byte) i);
                items.add(itemTag);
            }
        }
        tag.put("CorpseInventory", items);
    }
    @Override public void readFromNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    public void readFromNbtFromBody(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.playerRole = ResourceLocation.tryParse(tag.getString("playerRole"));
        if (this.playerRole == null)
            this.playerRole = TMMRoles.CIVILIAN.identifier();
        this.vultured = tag.getBoolean("vultured");
        this.isFakeBody = tag.getBoolean("isFakeBody");
        if (tag.hasUUID("Killer")) {
            killer = tag.getUUID("Killer");
        } else { killer = null; }
        if (tag.hasUUID("ConspiratorEvidence")) {
            conspiratorEvidence = tag.getUUID("ConspiratorEvidence");
        } else { conspiratorEvidence = null; }
        deathReason = tag.getString("DeathReason");
        for (int i = 0; i < 54; i++) { corpseInventory.setItem(i, ItemStack.EMPTY); }
        if (tag.contains("CorpseInventory", Tag.TAG_LIST)) {
            ListTag items = tag.getList("CorpseInventory", Tag.TAG_COMPOUND);
            for (int i = 0; i < items.size(); i++) {
                CompoundTag itemTag = items.getCompound(i);
                int slot = itemTag.getByte("Slot") & 255;
                if (slot >= 0 && slot < 54) {
                    if (itemTag.contains("Item")) {
                        ItemStack stack = ItemStack.parse(registryLookup, itemTag.getCompound("Item")).orElse(ItemStack.EMPTY);
                        if (!stack.isEmpty()) {
                            if (stack.getCount() <= 0) {
                                stack = ItemStack.EMPTY;
                            } else if (stack.getCount() > 99) { stack.setCount(99); }
                        }
                        corpseInventory.setItem(slot, stack);
                    }
                }
            }
        }
    }
    @Override public void writeToSyncNbtWithPlayer(CompoundTag tag, HolderLookup.Provider registryLookup, ServerPlayer recipient) {
        writeToSyncNbt(tag, registryLookup);
        if (vultured || playerBodyEntity.level() != recipient.level()) return;
        var access = RoleVisibilityService.get(recipient.serverLevel()).bodyAccess(recipient);
        if (access.role() && playerRole != null) tag.putString("playerRole", playerRole.toString());
        if (access.killer() && killer != null) tag.putUUID("Killer", killer);
        if (access.reason()) {
            tag.putBoolean("isFakeBody", isFakeBody);
            if (conspiratorEvidence != null) tag.putUUID("ConspiratorEvidence", conspiratorEvidence);
            if (deathReason != null) tag.putString("DeathReason", deathReason);
        } else if (access.category() && deathReason != null) {
            var cause = ForensicCategory.fromDeathReason(ResourceLocation.tryParse(deathReason));
            tag.putString("category", cause.name());
        }
    }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (ownerName != null) tag.putString("oname", ownerName);
        tag.putBoolean("vultured", vultured);
        if (skinUuid != null) { tag.putUUID("skin", skinUuid); }
    }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.ownerName = tag.contains("oname") ? tag.getString("oname") : "";
        this.playerRole = tag.contains("playerRole") ? ResourceLocation.tryParse(tag.getString("playerRole")) : null;
        if (this.playerRole == null)
            this.playerRole = TMMRoles.DISCOVERY_CIVILIAN.identifier();
        this.vultured = tag.contains("vultured") && tag.getBoolean("vultured");
        this.isFakeBody = tag.contains("isFakeBody") && tag.getBoolean("isFakeBody");
        if (tag.hasUUID("Killer")) {
            killer = tag.getUUID("Killer");
        } else { killer = null; }
        if (tag.hasUUID("skin")) { this.skinUuid = tag.getUUID("skin"); }
        if (tag.hasUUID("ConspiratorEvidence")) {
            conspiratorEvidence = tag.getUUID("ConspiratorEvidence");
        } else { conspiratorEvidence = null; }
        deathReason = tag.getString("DeathReason");
        category = null;
        if (tag.contains("category")) {
            for (var value : ForensicCategory.values()) {
                if (value.name().equals(tag.getString("category"))) category = value;
            }
        }
    }
    @Override public void serverTick() {
    }
    public void setOwnerName(String scoreboardName) { setOwnerName(scoreboardName, true); }
    public void setOwnerName(String scoreboardName, boolean sync) {
        this.ownerName = scoreboardName;
        if (sync)
            sync();
    }
    public void setSkinUuid(UUID player) {
        this.skinUuid = player;
        sync();
    }
    public UUID getSkinUuid() { return this.skinUuid; }
}
