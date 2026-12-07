// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.telegrapher;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.packet.CustomNarratorPacket;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.BounsRoles;
import org.jetbrains.annotations.NotNull;
public class TelegrapherPlayerComponent implements RoleComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<TelegrapherPlayerComponent> KEY = ModComponents.TELEGRAPHER;
    public static final int MAX_USES = 6;
    private final Player player;
    public int remainingUses = MAX_USES;
    public TelegrapherPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        this.remainingUses = MAX_USES;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public boolean hasUsesRemaining() { return remainingUses > 0; }
    public boolean useAbility() {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (!gameWorld.isRunning() || !gameWorld.isSkillAvailable
                || !gameWorld.isRole(serverPlayer, BounsRoles.TELEGRAPHER)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        if (!hasUsesRemaining()) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.telegrapher.no_uses")
                            .withStyle(ChatFormatting.RED), false);
            return false;
        }
        ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
        remainingUses--;
        this.sync();
        return true;
    }
    public void sendAnonymousMessage(String message) {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        if (message == null || message.isBlank()) { return; }
        if (!useAbility()) { return; }
        Noellesroles.LOGGER.info("[Telegrapher] {} sent telegraph: {}", player.getName().getString(), message);
        Component titleText = Component.literal(message).withStyle(ChatFormatting.AQUA);
        if (serverPlayer.getServer() != null) {
            for (ServerPlayer targetPlayer : serverPlayer.getServer().getPlayerList().getPlayers()) {
                if (!GameUtils.isPlayerAliveAndSurvival(targetPlayer)) { continue; }
                if (targetPlayer.connection != null && !targetPlayer.hasDisconnected()) {
                    targetPlayer.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(titleText));
                    targetPlayer.connection.send(
                            new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(10, 60, 10));
                }
                ServerPlayNetworking.send(targetPlayer, new CustomNarratorPacket(titleText, false));
            }
        }
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.telegrapher.sent", remainingUses)
                        .withStyle(ChatFormatting.GREEN), false);
    }
    public void sync() {
        if (this.player != null && !this.player.level().isClientSide()) { KEY.sync(this.player); }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("remaining_uses", this.remainingUses);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.remainingUses = tag.contains("remaining_uses") ? Math.max(0, tag.getInt("remaining_uses")) : MAX_USES;
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
