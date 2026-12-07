// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.modifier.split_personality.cca;
import io.wifi.starrailexpress.api.RoleComponent;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderLookup.Provider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import pro.fazeclan.river.stupid_express.StupidExpress;
import java.util.UUID;
public class SkinSplitPersonalityComponent implements RoleComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<SkinSplitPersonalityComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(StupidExpress.id("skin_split_personality"), SkinSplitPersonalityComponent.class, SkinSplitPersonalityComponent::new);
    private final Player player;
    public UUID getSkinToAppearAs() { return skinToAppearAs; }
    public SkinSplitPersonalityComponent setSkinToAppearAs(UUID skinToAppearAs) {
        this.skinToAppearAs = skinToAppearAs;
        return this;
    }
    private UUID skinToAppearAs = null;
    public SkinSplitPersonalityComponent(Player player, UUID skinToAppearAs) {
        this.player = player;
        this.skinToAppearAs = skinToAppearAs;
    }
    public SkinSplitPersonalityComponent(Player player) { this.player = player; }
    public void clear() {
        skinToAppearAs = null;
        sync();
    }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return true; }
    @Override public void readFromSyncNbt(CompoundTag compoundTag, HolderLookup.Provider provider) {
        if (compoundTag.contains("skin_to_appear_as")) {
            skinToAppearAs = compoundTag.getUUID("skin_to_appear_as");
        } else {
            skinToAppearAs = null;
        }
    }
    @Override public void writeToSyncNbt(CompoundTag compoundTag, HolderLookup.Provider provider) {
        if (skinToAppearAs != null) { compoundTag.putUUID("skin_to_appear_as", skinToAppearAs); }
    }
    public void sync() {
        if (!this.player.level().isClientSide) { KEY.sync(player); }
    }
    @Override public Player getPlayer() { return this.player; }
    @Override public void init() { this.clear(); }
    @Override public void writeToNbt(CompoundTag tag, Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, Provider registryLookup) {
    }
}
