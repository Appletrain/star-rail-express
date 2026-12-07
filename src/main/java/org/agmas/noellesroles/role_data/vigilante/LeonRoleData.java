// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.role_data.vigilante;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.api.impl.SimpleRoleData;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
public class LeonRoleData extends SimpleRoleData {
    public LeonRoleData(RoleDataContext context) { super(context); }
    public boolean blueHerbGiven = false;
    public boolean redHerbGiven = false;
    @Override public void init() {
        this.blueHerbGiven = false;
        this.redHerbGiven = false;
        if (this.player != null && !this.player.level().isClientSide()) {
            this.sync();
        }
    }
    @Override public void clear() { this.init(); }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld.getGameStatus() != SREGameWorldComponent.GameStatus.ACTIVE
                || !gameWorld.isRole(serverPlayer, ModRoles.LEON)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return;
        }
        long alive = GameUtils.getAlivePlayerCount(player.level());
        if (!blueHerbGiven && alive <= NoellesRolesConfig.HANDLER.instance().leonBlueHerbAtPlayers) {
            blueHerbGiven = true;
            sync();
            giveHerb(serverPlayer, ModItems.LEON_BLUE_HERB.getDefaultInstance(),
                    "message.noellesroles.leon.blue_herb_received", ChatFormatting.AQUA);
        }
        if (!redHerbGiven && alive <= NoellesRolesConfig.HANDLER.instance().leonRedHerbAtPlayers) {
            redHerbGiven = true;
            sync();
            giveHerb(serverPlayer, ModItems.LEON_RED_HERB.getDefaultInstance(),
                    "message.noellesroles.leon.red_herb_received", ChatFormatting.RED);
        }
    }
    private void giveHerb(ServerPlayer serverPlayer, ItemStack stack, String messageKey, ChatFormatting color) {
        RoleUtils.giveOrDropItem(serverPlayer, stack);
        serverPlayer.displayClientMessage(Component.translatable(messageKey).withStyle(color), false);
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("blueHerbGiven", blueHerbGiven);
        tag.putBoolean("redHerbGiven", redHerbGiven);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        blueHerbGiven = tag.contains("blueHerbGiven") && tag.getBoolean("blueHerbGiven");
        redHerbGiven = tag.contains("redHerbGiven") && tag.getBoolean("redHerbGiven");
    }
}
