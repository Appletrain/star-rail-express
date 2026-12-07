// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.avenger;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
public class AvengerPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<AvengerPlayerComponent> KEY = ModComponents.AVENGER;
    private final Player player;
    public UUID targetPlayer = null;
    public boolean activated = false;
    public UUID killerUuid = null;
    public String targetName = "";
    public boolean bound = false;
    public AvengerPlayerComponent(Player player) { this.player = player; }
    @Override public void init() {
        this.targetPlayer = null;
        this.activated = false;
        this.killerUuid = null;
        this.targetName = "";
        this.bound = false;
        bindRandomTarget();
        this.sync();
    }
    @Override public void clear() {
        this.targetPlayer = null;
        this.activated = false;
        this.killerUuid = null;
        this.targetName = "";
        this.bound = false;
        this.sync();
    }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return player == this.player; }
    public void bindTarget(UUID target, String name) {
        this.targetPlayer = target;
        this.targetName = name;
        this.bound = true;
        this.sync();
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.avenger.bound", name)
                            .withStyle(ChatFormatting.GOLD), true);
        }
    }
    public void bindRandomTarget() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (!gameWorld.isRole(player, ModRoles.AVENGER)) { return; }
        List<UUID> innocentPlayers = new ArrayList<>();
        gameWorld.getRoles().forEach((uuid, role) -> {
            if (uuid.equals(player.getUUID()))
                return;
            Player targetPlayer = player.level().getPlayerByUUID(uuid);
            if (targetPlayer == null)
                return;
            if ((role.isInnocent() || (role.isNeutrals() && !role.isNeutralForKiller())) && !role.isKillerTeam()
                && GameUtils.isPlayerAliveAndSurvival(targetPlayer)) { innocentPlayers.add(uuid); }
        });
        if (!innocentPlayers.isEmpty()) {
            Collections.shuffle(innocentPlayers);
            UUID targetUuid = innocentPlayers.get(0);
            Player target = player.level().getPlayerByUUID(targetUuid);
            if (target != null) { bindTarget(targetUuid, target.getName().getString()); }
        }
    }
    public void activate(UUID killer) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (activated || gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(player, ModRoles.AVENGER)
                || !GameUtils.isPlayerAliveAndSurvival(player))
            return;
        this.activated = true;
        this.killerUuid = killer;
        if (player instanceof ServerPlayer serverPlayer) {
            ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.avenger.activated", targetName)
                            .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), false);
            ItemStack revolver = new ItemStack(TMMItems.REVOLVER);
            RoleUtils.giveOrDropItem(serverPlayer, revolver);
            if (killer != null) {
                Player killerPlayer = serverPlayer.level().getPlayerByUUID(killer);
                if (killerPlayer == null && serverPlayer.server != null) {
                    killerPlayer = serverPlayer.server.getPlayerList().getPlayer(killer);
                }
                if (killerPlayer != null) {
                    serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.avenger.killer_revealed",
                                    killerPlayer.getName().getString()).withStyle(ChatFormatting.RED), true);
                }
            } else {
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.avenger.unknown_killer")
                                .withStyle(ChatFormatting.GRAY), true);
            }
        }
        this.sync();
    }
    public boolean isTargetAlive() {
        if (targetPlayer == null)
            return false;
        Player target = player.level().getPlayerByUUID(targetPlayer);
        return target != null && GameUtils.isPlayerAliveAndSurvival(target);
    }
    public String getKillerName() {
        if (killerUuid == null)
            return "";
        Player killer = player.level().getPlayerByUUID(killerUuid);
        if (killer == null && player instanceof ServerPlayer sp && sp.server != null) {
            killer = sp.server.getPlayerList().getPlayer(killerUuid);
        }
        return killer != null ? killer.getName().getString() : "";
    }
    public void sync() { ModComponents.AVENGER.sync(this.player); }
    @Override public void serverTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.AVENGER))
            return;
        if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
        if (activated)
            return;
        if (targetPlayer == null || !bound)
            return;
        var refugeeC = RefugeeComponent.KEY.get(player.level());
        boolean isRefugeeAlive = false;
        if (refugeeC.isAnyRevivals) { isRefugeeAlive = true; }
        if (!gameWorld.isSkillAvailable) { return; }
        if (!isRefugeeAlive) {
            if (!isTargetAlive()) { activate(null); }
        }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (targetPlayer != null) { tag.putUUID("targetPlayer", targetPlayer); }
        tag.putBoolean("activated", activated);
        if (killerUuid != null) { tag.putUUID("killerUuid", killerUuid); }
        tag.putString("targetName", targetName);
        tag.putBoolean("bound", bound);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.targetPlayer = tag.hasUUID("targetPlayer") ? tag.getUUID("targetPlayer") : null;
        this.activated = tag.getBoolean("activated");
        this.killerUuid = tag.hasUUID("killerUuid") ? tag.getUUID("killerUuid") : null;
        this.targetName = tag.getString("targetName");
        this.bound = tag.getBoolean("bound");
    }
}
