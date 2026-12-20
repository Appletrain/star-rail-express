// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;
import com.mojang.authlib.GameProfile;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
public class SREGameRoundEndComponent implements AutoSyncedComponent {
    public static final ComponentKey<SREGameRoundEndComponent> KEY = ComponentRegistry
            .getOrCreate(io.wifi.starrailexpress.SRE.id("round_end"), SREGameRoundEndComponent.class);
    private final Level world;
    public final List<RoundEndData> players = new ArrayList<>();
    private GameUtils.WinStatus winStatus = GameUtils.WinStatus.NONE;
    public ArrayList<UUID> CustomWinnerPlayers = new ArrayList<>();
    /** A personal victory does not automatically make everyone with the same role a winner. */
    public boolean explicitWinners;
    public List<String> CustomWinnerExtraRoleIds = new ArrayList<>();
    public Component CustomWinnerTitle = null;
    public Component CustomWinnerSubtitle = null;
    public String CustomWinnerID = "";
    public int CustomWinnerColor = 0;
    public SREGameRoundEndComponent(Level world) { this.world = world; }
    public void sync() { KEY.sync(this.world); }
    public void resetForNewGame() {
        clearResult();
        sync();
    }
    private void clearResult() {
        players.clear();
        winStatus = WinStatus.NONE;
        CustomWinnerPlayers.clear();
        explicitWinners = false;
        CustomWinnerExtraRoleIds = new ArrayList<>();
        CustomWinnerTitle = null;
        CustomWinnerSubtitle = null;
        CustomWinnerID = "";
        CustomWinnerColor = 0;
    }
    public void setPlayerWin(UUID playerUid, boolean hasWin) {
        if (playerUid == null)
            return;
        for (RoundEndData playerInfo : this.players) {
            if (playerUid.equals(playerInfo.player.getId())) {
                playerInfo.setHasWin(hasWin);
                return;
            }
        }
    }
    public void setRoundEndData(@NotNull List<ServerPlayer> inputPlayers, GameUtils.WinStatus winStatus) {
        this.players.clear();
        for (ServerPlayer player : inputPlayers) {
            this.players.add(new RoundEndData(player.getGameProfile(),
                    !io.wifi.starrailexpress.game.GameUtils.isPlayerAliveAndSurvival(player),
                    explicitWinners && CustomWinnerPlayers.contains(player.getUUID())));
        }
        this.winStatus = winStatus;
        this.sync();
    }
    public Component getCustomWinners() {
        if (CustomWinnerPlayers != null) {
            if (CustomWinnerPlayers.size() > 0) {
                MutableComponent winners = ComponentUtils.formatList(CustomWinnerPlayers, Component.literal(", "), (uid) -> {
                            var p = world.getPlayerByUUID(uid);
                            if (p != null)
                                return p.getName();
                            else
                                return Component.literal("Unknown");
                        });
                return winners;
            }
        }
        return Component.empty();
    }
    public GameUtils.WinStatus getWinStatus() { return winStatus; }
    public void setWinStatus(GameUtils.WinStatus winStatus) {
        this.winStatus = winStatus;
        this.sync();
    }
    @Override public void readFromNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        clearResult();
        for (Tag element : tag.getList("players", 10))
            this.players.add(new RoundEndData((CompoundTag) element));
        int ordinal = tag.getInt("winstatus");
        this.winStatus = ordinal >= 0 && ordinal < WinStatus.values().length ? WinStatus.values()[ordinal] : WinStatus.NONE;
        if (tag.contains("winner_title")) {
            String winner_title = tag.getString("winner_title");
            try {
                this.CustomWinnerTitle = Component.Serializer.fromJson(winner_title, registryLookup);
            } catch (Exception e) { e.printStackTrace(); }
        }
        if (tag.contains("winner_subtitle")) {
            String winner_subtitle = tag.getString("winner_subtitle");
            try {
                this.CustomWinnerSubtitle = Component.Serializer.fromJson(winner_subtitle, registryLookup);
            } catch (Exception e) { e.printStackTrace(); }
        }
        CustomWinnerID = io.wifi.starrailexpress.game.WinnerIds.canonical(tag.getString("winner_id"));
        CustomWinnerColor = tag.getInt("winner_color");
        explicitWinners = tag.getBoolean("winner_explicit");
        for (Tag entry : tag.getList("winner_players", Tag.TAG_COMPOUND)) {
            var data = (CompoundTag) entry;
            if (data.hasUUID("id")) CustomWinnerPlayers.add(data.getUUID("id"));
        }
        for (Tag id : tag.getList("winner_roles", Tag.TAG_STRING)) {
            CustomWinnerExtraRoleIds.add(io.wifi.starrailexpress.game.WinnerIds.canonical(id.getAsString()));
        }
    }
    public boolean didWin(UUID uuid) {
        if (GameUtils.WinStatus.NONE == this.winStatus)
            return false;
        for (RoundEndData detail : this.players) {
            if (!detail.player.getId().equals(uuid))
                continue;
            return detail.hasWin;
        }
        return false;
    }
    @Override public void writeToNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        ListTag list = new ListTag();
        for (RoundEndData detail : this.players)
            list.add(detail.writeToNbt());
        tag.put("players", list);
        var winners = new ListTag();
        for (var id : CustomWinnerPlayers) {
            var entry = new CompoundTag();
            entry.putUUID("id", id);
            winners.add(entry);
        }
        tag.put("winner_players", winners);
        tag.putBoolean("winner_explicit", explicitWinners);
        var roles = new ListTag();
        if (CustomWinnerExtraRoleIds != null) {
            for (var id : CustomWinnerExtraRoleIds) roles.add(net.minecraft.nbt.StringTag.valueOf(id));
        }
        tag.put("winner_roles", roles);
        if (winStatus.equals(WinStatus.CUSTOM) || winStatus.equals(WinStatus.CUSTOM_COMPONENT)
                || (CustomWinnerID != null && !CustomWinnerID.isBlank())) {
            if (CustomWinnerID == null) {
                tag.putString("winner_id", "");
            } else { tag.putString("winner_id", CustomWinnerID); }
            if (CustomWinnerTitle != null) {
                try {
                    tag.putString("winner_title", Component.Serializer.toJson(CustomWinnerTitle, registryLookup));
                } catch (Exception e) {
                    e.printStackTrace();
                    tag.putString("winner_title", "[\"ERROR! " + e.getMessage() + "\"]");
                }
            }
            if (CustomWinnerSubtitle != null) {
                try {
                    tag.putString("winner_subtitle", Component.Serializer.toJson(CustomWinnerSubtitle, registryLookup));
                } catch (Exception e) {
                    e.printStackTrace();
                    tag.putString("winner_subtitle", "[\"ERROR! " + e.getMessage() + "\"]");
                }
            }
            tag.putInt("winner_color", CustomWinnerColor);
        }
        tag.putInt("winstatus", this.winStatus.ordinal());
    }
    public class RoundEndData {
        public GameProfile player;
        public boolean wasDead;
        public boolean hasWin;
        public boolean hasWin() { return this.hasWin; }
        public boolean wasDead() { return this.wasDead; }
        public GameProfile player() { return this.player; }
        public RoundEndData setHasWin(boolean hasWin) {
            this.hasWin = hasWin;
            return this;
        }
        public RoundEndData(GameProfile player, boolean wasDead, boolean hasWin) {
            this.player = player;
            this.wasDead = wasDead;
            this.hasWin = hasWin;
        }
        public RoundEndData(@NotNull CompoundTag tag) {
            this(new GameProfile(tag.getUUID("uuid"), tag.getString("name")), tag.getBoolean("wasDead"),
                    tag.getBoolean("hasWin"));
        }
        public @NotNull CompoundTag writeToNbt() {
            CompoundTag tag = new CompoundTag();
            tag.putUUID("uuid", this.player.getId());
            tag.putString("name", this.player.getName());
            tag.putBoolean("wasDead", this.wasDead);
            tag.putBoolean("hasWin", this.hasWin);
            return tag;
        }
    }
}
