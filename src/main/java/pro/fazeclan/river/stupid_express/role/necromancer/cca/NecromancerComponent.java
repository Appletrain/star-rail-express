// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.role.necromancer.cca;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import pro.fazeclan.river.stupid_express.StupidExpress;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
public class NecromancerComponent implements AutoSyncedComponent {
    public static final ComponentKey<NecromancerComponent> KEY = ComponentRegistry.getOrCreate(StupidExpress.id("necromancer"),
            NecromancerComponent.class);
    private final Level level;
    private int availableRevives;
    private final Set<UUID> revivedPlayers = new HashSet<>();
    public int getAvailableRevives() { return availableRevives; }
    public boolean hasRevived(UUID uuid) { return uuid != null && this.revivedPlayers.contains(uuid); }
    public void markRevived(UUID uuid) {
        if (uuid != null) { this.revivedPlayers.add(uuid); }
    }
    public NecromancerComponent(Level level) { this.level = level; }
    public void sync() { KEY.sync(this.level); }
    public void reset() {
        this.availableRevives = 0;
        this.revivedPlayers.clear();
        sync();
    }
    public void increaseAvailableRevives() { this.availableRevives++; }
    public void decreaseAvailableRevives() { this.availableRevives = Math.max(0, this.availableRevives - 1); }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.availableRevives = tag.contains("available_revivals") ? Math.max(0, tag.getInt("available_revivals")) : 0;
        this.revivedPlayers.clear();
        if (tag.contains("revived_players", Tag.TAG_LIST)) {
            ListTag list = tag.getList("revived_players", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                try {
                    this.revivedPlayers.add(UUID.fromString(list.getString(i)));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("available_revivals", Math.max(0, this.availableRevives));
        ListTag list = new ListTag();
        for (UUID uuid : this.revivedPlayers) {
            list.add(StringTag.valueOf(uuid.toString()));
        }
        tag.put("revived_players", list);
    }
}
