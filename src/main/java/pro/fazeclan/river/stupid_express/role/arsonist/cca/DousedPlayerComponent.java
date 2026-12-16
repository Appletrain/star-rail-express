// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.role.arsonist.cca;
import io.wifi.starrailexpress.game.GameUtils;
import java.util.List;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import java.util.UUID;
public class DousedPlayerComponent implements AutoSyncedComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<DousedPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            StupidExpress.id("doused"), DousedPlayerComponent.class, DousedPlayerComponent::new);
    private final Player player;
    private boolean doused = false;
    public int dousedCount = 0;
    public int requiredCount = 1;

    public static final class Counts {
        private Counts() {}
        public static int threshold(int alive) { return Math.max(1, alive * 3 / 10); }
    }

    public void refreshCounts(List<ServerPlayer> alive) {
        int count = 0;
        for (ServerPlayer target : alive) {
            var state = KEY.getNullable(target);
            if (state != null && state.getDoused()) count++;
        }
        int required = Counts.threshold(alive.size());
        if (count == dousedCount && required == requiredCount) return;
        dousedCount = count;
        requiredCount = required;
        sync();
    }

    public static void refreshHud(ServerPlayer viewer) {
        if (GameUtils.isPlayerAliveAndSurvival(viewer)) {
            KEY.get(viewer).refreshCounts(viewer.serverLevel().getPlayers(GameUtils::isPlayerAliveAndSurvival));
        }
    }
    @Nullable
    private UUID burningKiller = null;
    public boolean getDoused() { return this.doused; }
    public void setDoused(boolean douse) {
        this.doused = douse;
        this.sync();
    }
    @Nullable
    public UUID getBurningKiller() { return this.burningKiller; }
    public void setBurningKiller(@Nullable UUID killer) { this.burningKiller = killer; }
    public DousedPlayerComponent(Player player) {
        this.player = player;
        this.doused = false;
    }
    public void sync() { KEY.sync(this.player); }
    public void reset() {
        this.doused = false;
        this.dousedCount = 0;
        this.requiredCount = 1;
        this.burningKiller = null;
        sync();
    }
    @Override public boolean shouldSyncWith(ServerPlayer player) {
        SREGameWorldComponent gamep = SREGameWorldComponent.KEY.getNullable(player.level());
        return gamep != null && gamep.isRole(player, SERoles.ARSONIST);
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.doused = tag.contains("doused") && tag.getBoolean("doused");
        requiredCount = Math.max(1, tag.getInt("requiredCount"));
        this.dousedCount = tag.contains("dousedCount") ? tag.getInt("dousedCount") : 0;
        this.burningKiller = tag.hasUUID("burningKiller") ? tag.getUUID("burningKiller") : null;
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("doused", this.doused);
        tag.putInt("dousedCount", this.dousedCount);
        tag.putInt("requiredCount", requiredCount);
        if (this.burningKiller != null) { tag.putUUID("burningKiller", this.burningKiller); }
    }
}
