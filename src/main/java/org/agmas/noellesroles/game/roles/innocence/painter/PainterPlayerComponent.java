// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.painter;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class PainterPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<PainterPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "painter"), PainterPlayerComponent.class, PainterPlayerComponent::new);
    public static final int SEEKING_INTERVAL = 240 * 20;
    public static final int SITTING_TIME_THRESHOLD = 40 * 20;
    private final Player player;
    public boolean isActive = false;
    public boolean photoInspirationTriggered = false;
    public boolean gunInspirationTriggered = false;
    public boolean sittingInspirationTriggered = false;
    public int sittingTime = 0;
    private boolean wasSneaking = false;
    public int seekingTimer = 0;
    private boolean friendBonusTriggered = false;
    public PainterPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return this.player; }
    @Override public void init() {
        this.isActive = true;
        this.photoInspirationTriggered = false;
        this.gunInspirationTriggered = false;
        this.sittingInspirationTriggered = false;
        this.sittingTime = 0;
        this.seekingTimer = 0;
        this.wasSneaking = false;
        this.friendBonusTriggered = false;
        this.sync();
    }
    @Override public void clear() { clearAll(); }
    public void clearAll() {
        this.isActive = false;
        this.photoInspirationTriggered = false;
        this.gunInspirationTriggered = false;
        this.sittingInspirationTriggered = false;
        this.sittingTime = 0;
        this.seekingTimer = 0;
        this.wasSneaking = false;
        this.friendBonusTriggered = false;
        this.sync();
    }
    public boolean isActivePainter() {
        if (!isActive || player == null || player.level().isClientSide())
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        return gameWorld.isRunning()
                && gameWorld.isRole(player, ModRoles.PAINTER)
                && GameUtils.isPlayerAliveAndSurvival(player);
    }
    public void giveDrawingBoard() { giveDrawingBoard(false); }
    public void giveDrawingBoard(boolean fromFriend) {
        if (player != null && !player.level().isClientSide()) {
            RoleUtils.giveOrDropItem(player, TMMItems.DRAWING_BOARD.getDefaultInstance());
            if (player instanceof ServerPlayer sp) {
                String key = fromFriend
                        ? "message.noellesroles.painter.friend_drawing_board_received"
                        : "message.noellesroles.painter.drawing_board_received";
                sp.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.GOLD), true);
            }
        }
    }
    public void onItemPickup(String itemId) {
        if (!isActivePainter())
            return;
        if (!photoInspirationTriggered) {
            if (itemId.contains("stacked_photographs") || itemId.contains("photograph")) {
                photoInspirationTriggered = true;
                giveDrawingBoard();
                Noellesroles.LOGGER.info("画家 {} 捡起照片，触发绘画灵感", player.getName().getString());
                sync();
            }
        }
        if (!gunInspirationTriggered) {
            if (itemId.contains("revolver") || itemId.contains("derringer") || itemId.contains("patroller_revolver")) {
                gunInspirationTriggered = true;
                giveDrawingBoard();
                Noellesroles.LOGGER.info("画家 {} 捡起手枪，触发绘画灵感", player.getName().getString());
                sync();
            }
        }
    }
    public void sync() {
        if (player != null && !player.level().isClientSide()) { KEY.sync(this.player); }
    }
    private boolean isWriterPresent() {
        if (player == null || player.level().isClientSide())
            return false;
        ServerLevel level = (ServerLevel) player.level();
        for (Player p : level.players()) {
            if (p == player)
                continue;
            if (!GameUtils.isPlayerAliveAndSurvival(p))
                continue;
            if (SREGameWorldComponent.KEY.get(p.level()).isRole(p, BounsRoles.WRITER)) { return true; }
        }
        return false;
    }
    private boolean isPainterPresent() {
        if (player == null || player.level().isClientSide())
            return false;
        ServerLevel level = (ServerLevel) player.level();
        for (Player p : level.players()) {
            if (p == player)
                continue;
            if (!GameUtils.isPlayerAliveAndSurvival(p))
                continue;
            if (SREGameWorldComponent.KEY.get(p.level()).isRole(p, ModRoles.PAINTER)) { return true; }
        }
        return false;
    }
    @Override public void serverTick() {
        if (!isActivePainter())
            return;
        checkSittingInspiration();
        checkSeekingSkill();
        checkFriendSkill();
    }
    private void checkSittingInspiration() {
        if (sittingInspirationTriggered)
            return;
        boolean isSitting = player.getVehicle() != null
                && player.getVehicle() instanceof io.wifi.starrailexpress.content.block.entity.SeatEntity;
        if (isSitting) {
            sittingTime++;
            if (sittingTime % 20 == 0 && sittingTime <= SITTING_TIME_THRESHOLD) {
            }
            if (sittingTime >= SITTING_TIME_THRESHOLD) {
                sittingInspirationTriggered = true;
                giveDrawingBoard();
                Noellesroles.LOGGER.info("画家 {} 静坐40秒，触发绘画灵感", player.getName().getString());
                sync();
            }
        } else {
            if (sittingTime > 0) { sittingTime = 0; }
        }
    }
    private void checkSeekingSkill() {
        seekingTimer++;
        if (seekingTimer >= SEEKING_INTERVAL) {
            seekingTimer = 0;
            giveDrawingBoard();
            Noellesroles.LOGGER.info("画家 {} 求索技能触发，获得画板", player.getName().getString());
            sync();
        }
    }
    private void checkFriendSkill() {
        if (friendBonusTriggered) {
            return;
        }
        if (isWriterPresent()) {
            giveDrawingBoardToWriters();
            Noellesroles.LOGGER.info("画家 {} 发现作家在场，触发挚友技能", player.getName().getString());
        }
    }
    private void giveDrawingBoardToWriters() {
        if (player == null || player.level().isClientSide() || friendBonusTriggered)
            return;
        friendBonusTriggered = true;
        ServerLevel level = (ServerLevel) player.level();
        for (Player p : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p))
                continue;
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(p.level());
            if (gameWorld.isRole(p, ModRoles.PAINTER)) {
                PainterPlayerComponent comp = KEY.getNullable(p);
                if (comp != null && (p == this.player || !comp.friendBonusTriggered)) {
                    comp.friendBonusTriggered = true;
                    comp.giveDrawingBoard(true);
                    comp.sync();
                }
            }
            if (gameWorld.isRole(p, BounsRoles.WRITER)) {
                RoleUtils.giveOrDropItem(p, TMMItems.DRAWING_BOARD.getDefaultInstance());
                if (p instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.translatable("message.noellesroles.writer.painter_gave_drawing_board")
                                    .withStyle(ChatFormatting.GOLD), true);
                }
            }
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("isActive", this.isActive);
        tag.putBoolean("photoInspirationTriggered", this.photoInspirationTriggered);
        tag.putBoolean("gunInspirationTriggered", this.gunInspirationTriggered);
        tag.putBoolean("sittingInspirationTriggered", this.sittingInspirationTriggered);
        tag.putInt("sittingTime", this.sittingTime);
        tag.putInt("seekingTimer", this.seekingTimer);
        tag.putBoolean("friendBonusTriggered", this.friendBonusTriggered);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.isActive = tag.contains("isActive") && tag.getBoolean("isActive");
        this.photoInspirationTriggered = tag.contains("photoInspirationTriggered") && tag.getBoolean("photoInspirationTriggered");
        this.gunInspirationTriggered = tag.contains("gunInspirationTriggered") && tag.getBoolean("gunInspirationTriggered");
        this.sittingInspirationTriggered = tag.contains("sittingInspirationTriggered") && tag.getBoolean("sittingInspirationTriggered");
        this.sittingTime = tag.contains("sittingTime") ? tag.getInt("sittingTime") : 0;
        this.seekingTimer = tag.contains("seekingTimer") ? tag.getInt("seekingTimer") : 0;
        this.friendBonusTriggered = tag.contains("friendBonusTriggered") && tag.getBoolean("friendBonusTriggered");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
