// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.vote;
import io.wifi.starrailexpress.content.vote.VoteManager.VoteBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import java.util.UUID;
public interface VoteOption {
    Component display();
    Component description();
    ResourceLocation typeId();
    boolean isPlayer();
    boolean isItem();
    String resultId();
    class PlayerOption implements VoteOption {
        private final Component displayName;
        private final UUID player;
        private final String resultId;
        private final Component description;
        public PlayerOption(Component text, UUID uuid, String resultId, @Nullable Component desc) {
            this.player = uuid;
            this.displayName = text;
            this.resultId = resultId;
            this.description = desc;
        }
        public PlayerOption(Component text, UUID uuid) { this(text, uuid, "", null); }
        @Deprecated
        public PlayerOption(UUID player) { this(Component.literal(player.toString()), player); }
        public PlayerOption(Player player, String resultId) { this(player.getDisplayName(), player.getUUID(), resultId, null); }
        public PlayerOption(Player player, String resultId, Component description) {
            this(player.getDisplayName(), player.getUUID(), resultId, description);
        }
        public PlayerOption(Player player) {
            this(player.getDisplayName(), player.getUUID(), player.getGameProfile().getName(), null);
        }
        public UUID uuid() { return player; }
        @Override public Component display() { return displayName; }
        @Override public ResourceLocation typeId() { return ResourceLocation.withDefaultNamespace("player"); }
        @Override public boolean isPlayer() { return true; }
        @Override public boolean isItem() { return false; }
        @Override public String resultId() { return resultId; }
        @Override public Component description() { return this.description; }
    }
    record TextOption(Component text, ResourceLocation id, String resultId, @Nullable Component description)
            implements VoteOption {
        public TextOption(Component text) { this(text, ResourceLocation.withDefaultNamespace("text"), "", null); }
        public TextOption(Component text, String resultId) {
            this(text, ResourceLocation.withDefaultNamespace("text"), resultId, null);
        }
        public TextOption(Component text, String resultId, Component description) {
            this(text, ResourceLocation.withDefaultNamespace("text"), resultId, description);
        }
        @Override public Component display() { return text; }
        @Override public ResourceLocation typeId() { return id; }
        @Override public boolean isPlayer() { return false; }
        @Override public boolean isItem() { return false; }
        @Override public String resultId() { return resultId; }
    }
    record ItemOption(ItemStack stack, String resultId, Component description) implements VoteOption {
        public ItemOption(ItemStack stack) { this(stack, "", null); }
        public ItemOption(ItemStack stack, Component description) { this(stack, "", description); }
        @Override public Component display() { return stack.getHoverName(); }
        @Override public ResourceLocation typeId() { return BuiltInRegistries.ITEM.getKey(stack.getItem()); }
        @Override public boolean isPlayer() { return false; }
        @Override public boolean isItem() { return true; }
        @Override public String resultId() { return resultId; }
    }
    static VoteOption player(Player player) { return new PlayerOption(player); }
    static VoteOption player(Player player, Component desc) { return new PlayerOption(player, "", desc); }
    static VoteOption player(Player player, String id, Component desc) { return new PlayerOption(player, id, desc); }
    static VoteOption player(Player player, String id) { return new PlayerOption(player, id); }
    static VoteOption player(Component text, UUID uuid) { return new PlayerOption(text, uuid); }
    static VoteOption player(Component text, UUID uuid, String resultId, Component desc) {
        return new PlayerOption(text, uuid, resultId, desc);
    }
    static VoteOption player(Component text, UUID uuid, String resultId) {
        return new PlayerOption(text, uuid, resultId, null);
    }
    @Deprecated
    static VoteOption player(UUID uuid) { return new PlayerOption(uuid); }
    static VoteOption text(Component text, Component desc) { return new TextOption(text, "", desc); }
    static VoteOption text(Component text) { return new TextOption(text); }
    static VoteOption text(Component text, String resultId) { return new TextOption(text, resultId); }
    static VoteOption text(Component text, String resultId, Component desc) { return new TextOption(text, resultId, desc); }
    static VoteOption item(ItemStack stack, Component desc) { return new ItemOption(stack, "", desc); }
    static VoteOption item(ItemStack stack) { return new ItemOption(stack); }
    static VoteOption item(ItemStack stack, String resultId, Component desc) { return new ItemOption(stack, resultId, desc); }
    static VoteOption item(ItemStack stack, String resultId) { return new ItemOption(stack, resultId, null); }
}
