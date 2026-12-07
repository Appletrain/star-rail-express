// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.modifier.knight.cca;
import io.wifi.starrailexpress.api.RoleComponent;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import pro.fazeclan.river.stupid_express.StupidExpress;
import java.util.UUID;
public class KnightComponent implements RoleComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<KnightComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(StupidExpress.id("knight"), KnightComponent.class, KnightComponent::new);
    private final Player player;
    private UUID knight;
    public KnightComponent(Player player) { this.player = player; }
    public UUID getKnight() { return this.knight; }
    public void setKnight(UUID uuid) {
        this.knight = uuid;
        sync();
    }
    public boolean isKnight() { return this.knight != null && this.knight.equals(player.getUUID()); }
    public void init() {
        this.knight = null;
        sync();
    }
    public void sync() { KEY.sync(this.player); }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.knight = tag.contains("knight") ? tag.getUUID("knight") : null;
    }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (this.knight != null) { tag.putUUID("knight", this.knight); }
    }
    @Override public void clear() { this.init(); }
    @Override public Player getPlayer() { return this.player; }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
