// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.modifier.refugee.cca;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.contract.match.GameLifecycleEvents;
import io.wifi.starrailexpress.contract.match.MatchCheckpointApi;
import io.wifi.starrailexpress.contract.match.MatchCheckpointEvents;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.compat.TrainVoicePlugin;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.RemoveStatusBarPayload;
import io.wifi.starrailexpress.network.TriggerStatusBarPayload;
import io.wifi.starrailexpress.util.SRENetworkMessageUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.game.roles.neutral.monokuma.MonokumaPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModEventsRegister;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.ComponentRegistry;
import org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import org.ladysnake.cca.api.v3.util.CheckEnvironment;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.utils.StupidRoleUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jetbrains.annotations.Nullable;
public class RefugeeComponent implements AutoSyncedComponent, ServerTickingComponent, ClientTickingComponent {
    public static final ComponentKey<RefugeeComponent> KEY = ComponentRegistry.getOrCreate(StupidExpress.id("refugee"),
            RefugeeComponent.class);
    public HashMap<UUID, PlayerStatsBeforeRefugee> players_stats = new HashMap<>();
    private final HashMap<UUID, Map<ResourceLocation, ItemStack>> playersExtraSlots = new HashMap<>();
    private @Nullable UUID checkpointWindowId = null;
    private final Level level;
    @Override public boolean shouldSyncWith(ServerPlayer sp) { return true; }
    public void clear() {
        this.pendingRevivals.clear();
        lastTime = -1;
        isAnyRevivals = false;
        this.pendingWho = null;
        this.isPendingRestore = false;
        this.players_stats.clear();
        this.playersExtraSlots.clear();
        if (this.checkpointWindowId != null) {
            MatchCheckpointApi.discard(this.checkpointWindowId);
            this.checkpointWindowId = null;
        }
    }
    public List<RefugeeData> getPendingRevivals() { return pendingRevivals; }
    private final List<RefugeeData> pendingRevivals = new ArrayList<>();
    public boolean isAnyRevivals = false;
    public boolean isPendingRestore = false;
    private Player pendingWho = null;
    public RefugeeComponent(Level level) { this.level = level; }
    @Override public void serverTick() {
        if (pendingRevivals.isEmpty() && !isPendingRestore) { return; }
        long currentTime = level.getGameTime();
        pendingRevivals.removeIf((data) -> {
            if (data.isDead)
                return true;
            return false;
        });
        boolean timeFrozen = SREGameTimeComponent.KEY.get(level).timeFrozen;
        for (RefugeeData data : new ArrayList<>(pendingRevivals)) {
            if (timeFrozen) {
                data.revivalTime += 1;
                continue;
            }
            if (!data.isRevive && currentTime >= data.revivalTime) {
                reviveLooseEnd(data);
                data.isRevive = true;
            }
            if (data.isRevive && !data.isDead && currentTime >= data.revivalTime + 3000) {
                data.isDead = true;
                for (var player : level.players()) {
                    if (player.getUUID().equals(data.uuid)) {
                        if (GameUtils.isPlayerAliveAndSurvival(player)) {
                            GameUtils.killPlayer(player, true, null, StupidExpress.id("loose_end"), true);
                            break;
                        }
                    }
                }
                this.sync();
            }
        }
        pendingRevivals.removeIf((data) -> {
            if (data.isDead)
                return true;
            return false;
        });
        if (currentTime % 600 == 0) {
            sendCountdownMessages();
            this.sync();
        }
        if (isPendingRestore) {
            isPendingRestore = false;
            afterLooseEndTryRestore(pendingWho);
        }
    }
    private void sendCountdownMessages() {
        if (!(level instanceof ServerLevel serverLevel)) { return; }
        long currentTime = level.getGameTime();
        for (RefugeeData data : pendingRevivals) {
            ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(data.uuid);
            if (player == null) { continue; }
            long ticksRemaining = data.revivalTime - currentTime;
            int secondsRemaining = (int) ((ticksRemaining + 19) / 20);
            if (secondsRemaining == 60 || secondsRemaining == 30 || secondsRemaining == 10) {
                player.sendSystemMessage(Component.translatable("hud.stupid_express.refugee.countdown", secondsRemaining), true);
            }
        }
    }
    public void sync() { KEY.sync(this.level); }
    private int lastTime = -1;
    private void reviveLooseEnd(RefugeeData data) {
        if (!(level instanceof ServerLevel serverLevel)) { return; }
        ServerPlayer player = serverLevel.getServer().getPlayerList().getPlayer(data.uuid);
        if (player == null) { return; }
        var i = GameUtils.roomToPlayer.get(data.uuid);
        if (i == null) { i = 1; }
        MonokumaPlayerComponent.KEY.remove(player);
        WorldModifierComponent.KEY.get(player.serverLevel()).removeModifier(data.uuid, SEModifiers.REFUGEE);
        final var areasWorldComponent = AreasWorldComponent.KEY.get(serverLevel);
        final var roomPosition = areasWorldComponent.getRoomPosition(i);
        player.teleportTo(serverLevel, roomPosition.x, roomPosition.y, roomPosition.z, player.getYRot(), player.getXRot());
        SREArmorPlayerComponent bartenderPlayerComponent = SREArmorPlayerComponent.KEY.get(player);
        int size = serverLevel.getPlayers(GameUtils::isPlayerAliveAndSurvival).size();
        int looseEndArmor = Math.clamp(size / 6, 1, 3);
        player.setGameMode(GameType.ADVENTURE);
        SREWorldBlackoutComponent.KEY.get(player.level()).triggerBlackout();
        var bodies = serverLevel.getAllEntities();
        List<Entity> bodiesToRemove = new ArrayList<>();
        for (var body : bodies) {
            if (body instanceof PlayerBodyEntity bodyEntity) {
                if (bodyEntity.getPlayerUuid().equals(data.uuid)) {
                    bodiesToRemove.add(body);
                    break;
                }
            }
        }
        bodiesToRemove.forEach(Entity::discard);
        player.getInventory().clearContent();
        StupidRoleUtils.changeRole(player, TMMRoles.LOOSE_END, false, false);
        bartenderPlayerComponent.clear();
        bartenderPlayerComponent.setArmor(looseEndArmor);
        SRE.REPLAY_MANAGER.recordPlayerRevival(player.getUUID(), TMMRoles.LOOSE_END);
        StupidRoleUtils.sendWelcomeAnnouncement(player);
        org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager.onLastStand(serverLevel);
        org.agmas.noellesroles.game.roles.neutral.raven.RavenPlayerComponent.onLastStand(serverLevel);
        TrainVoicePlugin.resetPlayer(player.getUUID());
        SREGameTimeComponent gameTimeComponent = SREGameTimeComponent.KEY.get(serverLevel);
        if (lastTime < 0) {
            lastTime = gameTimeComponent.getTime();
            gameTimeComponent.setTime(lastTime + 120 * 20);
        }
        WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(serverLevel);
        worldModifierComponent.removeModifier(player.getUUID(), SEModifiers.REFUGEE);
        player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 5 * 60 * 20, 0, false, false));
        for (final ServerPlayer p : player.getServer().getPlayerList().getPlayers()) {
            SRENetworkMessageUtils.sendSubtitle(p, Component.translatable("title.stupid_express.refugee.subtlte.active")
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
            SRENetworkMessageUtils.sendTitle(p,
                    Component.translatable("title.stupid_express.refugee.active").withStyle(ChatFormatting.DARK_RED));
        }
        serverLevel.players().forEach(p -> {
            ServerPlayNetworking.send(p, new TriggerStatusBarPayload("loose_end"));
            p.playNotifySound(SoundEvents.WITHER_DEATH, SoundSource.PLAYERS, 1.0f, 1.0f);
            p.addEffect(new MobEffectInstance(MobEffects.WEAVING, 150 * 20, 0, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false));
            p.playNotifySound(SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.0f, 1.0f);
            p.displayClientMessage(Component.translatable("hud.stupid_express.refugee.revived", player.getName()), true);
        });
        if (!isAnyRevivals) { SavePlayersStats(); }
        isAnyRevivals = true;
        var gameWorldComponent = SREGameWorldComponent.KEY.get(this.level);
        for (var p : serverLevel.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(p) && gameWorldComponent.isRole(p, ModRoles.PELICAN)) {
                p.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, 3000, 0, false, false, true));
            }
        }
        gameWorldComponent.disableSkillsAndSync();
        this.sync();
    }
    public void SavePlayersStats() {
        if (!(level instanceof ServerLevel serverLevel)) { return; }
        if (this.checkpointWindowId != null) {
            MatchCheckpointApi.discard(this.checkpointWindowId);
            this.checkpointWindowId = null;
        }
        UUID windowId = UUID.randomUUID();
        MatchCheckpointEvents.BEFORE_CAPTURE.invoker().beforeCheckpointCapture(serverLevel, windowId);
        GameLifecycleEvents.BEFORE_REFUGEE_SNAPSHOT.invoker().run(serverLevel);
        List<ServerPlayer> players = serverLevel.getServer().getPlayerList().getPlayers();
        players_stats.clear();
        playersExtraSlots.clear();
        for (var player : players) {
            var ppc = SREPlayerPsychoComponent.KEY.get(player);
            if (ppc.psychoTicks > 0) {
                ppc.stopPsychoAndRefreshPsychoCount(true);
                ppc.sync();
                SREPlayerShopComponent srePlayerShopComponent = SREPlayerShopComponent.KEY.get(player);
                srePlayerShopComponent.award((int) (SREConfig.instance().psychoModePrice * 0.75), LedgerCategory.MODIFIER_EFFECT);
                srePlayerShopComponent.sync();
            }
            boolean isAlive = GameUtils.isPlayerAliveAndSurvival(player);
            if (isAlive) {
                players_stats.put(player.getUUID(), PlayerStatsBeforeRefugee.SaveFromPlayer(player, true));
                playersExtraSlots.put(player.getUUID(), MatchCheckpointApi.snapshotExtraSlots(player));
            }
        }
        this.checkpointWindowId = MatchCheckpointApi.capture(
                serverLevel,
                MatchCheckpointApi.CaptureOptions.defaults()
                        .withWindowId(windowId)
                        .withFireBeforeCaptureEvents(false));
        SREGameWorldComponent.KEY.get(level).sync();
    }
    public void LoadPlayersStats() {
        if (!(level instanceof ServerLevel serverLevel)) { return; }
        List<ServerPlayer> players = serverLevel.getServer().getPlayerList().getPlayers();
        var gameWorldComponent = SREGameWorldComponent.KEY.get(level);
        Set<UUID> playersToRestore = new LinkedHashSet<>();
        for (var player : players) {
            var r = gameWorldComponent.getRole(player);
            if (r != null && (r.identifier().getPath().equals(TMMRoles.LOOSE_END.identifier().getPath())
                    || r.identifier().getPath().equals(ModRoles.MONOKUMA.identifier().getPath()))) {
                continue;
            }
            var data = players_stats.get(player.getUUID());
            if (data != null && data.isAlive()) {
                playersToRestore.add(player.getUUID());
            }
        }
        UUID windowId = this.checkpointWindowId;
        this.checkpointWindowId = null;
        if (windowId != null) {
            MatchCheckpointApi.restore(
                    windowId,
                    serverLevel.getServer(),
                    MatchCheckpointApi.RestoreOptions.defaults()
                            .withRestoredPlayers(playersToRestore, true));
        }
        var entities = serverLevel.getAllEntities();
        var bodies = new HashMap<UUID, PlayerBodyEntity>();
        for (var entity : entities) {
            if (entity instanceof PlayerBodyEntity body) { bodies.put(body.getPlayerUuid(), body); }
        }
        WorldModifierComponent worldModifierComponent = WorldModifierComponent.KEY.get(this.level);
        for (var player : players) {
            var ppc = SREPlayerPsychoComponent.KEY.get(player);
            if (ppc.psychoTicks > 0) { ppc.stopPsychoAndRefreshPsychoCount(false); }
            var r = gameWorldComponent.getRole(player);
            if (r != null) {
                if (r.identifier().getPath().equals(TMMRoles.LOOSE_END.identifier().getPath())
                        || r.identifier().getPath().equals(ModRoles.MONOKUMA.identifier().getPath())) { continue; }
            }
            var data = players_stats.get(player.getUUID());
            if (data != null) {
                PlayerStatsBeforeRefugee.LoadToPlayer(player, data, r, this, worldModifierComponent);
                MatchCheckpointApi.restoreExtraSlots(player, playersExtraSlots.get(player.getUUID()));
                player.getInventory().setChanged();
                player.containerMenu.broadcastChanges();
                var body = bodies.get(player.getUUID());
                if (body != null)
                    body.remove(Entity.RemovalReason.DISCARDED);
            }
        }
        SREGameWorldComponent.KEY.get(level).sync();
        bodies.clear();
    }
    public void onLooseEndDeath(Player who, ResourceLocation deathReason) {
        if (!(who instanceof ServerPlayer sp)) { return; }
        SREGameTimeComponent gameTimeComponent = SREGameTimeComponent.KEY.get(sp.level());
        var gameWorldComponent = SREGameWorldComponent.KEY.get(sp.level());
        var a = sp.serverLevel().players().stream().anyMatch((p) -> {
            if (!GameUtils.isPlayerAliveAndSurvival(p) || p.getUUID().equals(who.getUUID())) { return false; }
            var r = gameWorldComponent.getRole(p);
            if (r != null) {
                if (r.identifier().getPath().equals(TMMRoles.LOOSE_END.identifier().getPath())) { return true; }
            }
            return false;
        });
        if (a) { return; }
        if (lastTime >= 0) {
            gameTimeComponent.setTime(lastTime);
            lastTime = -1;
        }
        // Defer restoration until serverTick so GameMode.killPlayer finishes death drops
        // (including on DISCONNECT) before MatchCheckpointApi clears moment drops and restores snapshots.
        isPendingRestore = true;
        pendingWho = who;
        if (!GameConstants.DeathReasons.DISCONNECT.equals(deathReason)) {
            sp.setGameMode(GameType.SPECTATOR);
        }
    }
    public void afterLooseEndTryRestore(Player who) {
        if (!(who instanceof ServerPlayer sp)) { return; }
        var gameWorldComponent = SREGameWorldComponent.KEY.get(sp.level());
        var a = sp.serverLevel().players().stream().anyMatch((p) -> {
            if (!GameUtils.isPlayerAliveAndSurvival(p) || p.getUUID().equals(who.getUUID())) { return false; }
            var r = gameWorldComponent.getRole(p);
            if (r != null) {
                if (r.identifier().getPath().equals(TMMRoles.LOOSE_END.identifier().getPath())) { return true; }
            }
            return false;
        });
        if (a) { return; }
        if (!sp.hasDisconnected()) {
            sp.setGameMode(GameType.SPECTATOR);
        }
        isAnyRevivals = false;
        StupidExpress.LOGGER.info("Try to restore player's stat");
        for (var rev : this.pendingRevivals) {
            if (rev.uuid.equals(who.getUUID())) { rev.isDead = true; }
        }
        isAnyRevivals = false;
        gameWorldComponent.enableSkillsAndSync();
        for (final ServerPlayer p : sp.getServer().getPlayerList().getPlayers()) {
            SRENetworkMessageUtils.sendTitle(p,
                    Component.translatable("title.stupid_express.refugee.died").withStyle(ChatFormatting.GOLD));
            SRENetworkMessageUtils.sendSubtitle(p, Component.translatable("title.stupid_express.refugee.died.subtitle")
                            .withStyle(ChatFormatting.AQUA));
        }
        sp.getServer().getPlayerList().getPlayers().forEach((p) -> {
            ServerPlayNetworking.send(p, new RemoveStatusBarPayload("loose_end"));
            p.playNotifySound(SoundEvents.ENDER_DRAGON_DEATH, SoundSource.PLAYERS, 1.0f, 1.0f);
            p.addEffect(new MobEffectInstance(ModEffects.BLACK_MONITOR, 40, 0, false, false));
            if (p.hasEffect(MobEffects.WEAVING)) { p.removeEffect(MobEffects.WEAVING); }
            p.displayClientMessage(Component.translatable("gui.stupid_express.refugee.all_death"), true);
            StopSound(p, StupidExpress.SOUND_REGUGEE.getLocation(), SoundSource.AMBIENT);
        });
        LoadPlayersStats();
        players_stats.clear();
        playersExtraSlots.clear();
        ModEventsRegister.reJudgeSpectatorsPenalty(level);
        this.sync();
    }
    public static void StopSound(ServerPlayer serverPlayer, ResourceLocation resourceLocation, SoundSource soundSource) {
        ClientboundStopSoundPacket clientboundStopSoundPacket = new ClientboundStopSoundPacket(resourceLocation, soundSource);
        serverPlayer.connection.send(clientboundStopSoundPacket);
    }
    public void addPendingRevival(UUID uuid, double x, double y, double z) {
        long revivalTime = level.getGameTime() + 2400;
        pendingRevivals.add(new RefugeeData(uuid, revivalTime, false));
        this.sync();
    }
    public long getRevivalTime(UUID uuid) {
        for (RefugeeData data : pendingRevivals) {
            if (data.uuid.equals(uuid)) { return data.revivalTime; }
        }
        return -1;
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void writeSyncPacket(RegistryFriendlyByteBuf buf, ServerPlayer recipient) {
        CompoundTag tag = new CompoundTag();
        this.writeToSyncNbt(tag, buf.registryAccess());
        buf.writeNbt(tag);
    }
    @CheckEnvironment(EnvType.CLIENT)
    public void applySyncPacket(RegistryFriendlyByteBuf buf) {
        CompoundTag tag = buf.readNbt();
        if (tag != null) { this.readFromSyncNbt(tag, buf.registryAccess()); }
    }
    public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        pendingRevivals.clear();
        if (tag.contains("pending_revivals")) {
            ListTag list = tag.getList("pending_revivals", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag item = list.getCompound(i);
                pendingRevivals.add(new RefugeeData(item.getUUID("uuid"), item.getLong("revival_time"),
                        item.getBoolean("is_revive")));
            }
        }
        isAnyRevivals = tag.getBoolean("isAnyRevivals");
    }
    public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        ListTag list = new ListTag();
        for (RefugeeData data : pendingRevivals) {
            CompoundTag item = new CompoundTag();
            item.putUUID("uuid", data.uuid);
            item.putLong("revival_time", data.revivalTime);
            item.putBoolean("is_revive", data.isRevive);
            list.add(item);
        }
        tag.put("pending_revivals", list);
        tag.putBoolean("isAnyRevivals", isAnyRevivals);
    }
    public static class RefugeeData {
        final UUID uuid;
        long revivalTime;
        public boolean isRevive() { return isRevive; }
        public RefugeeData setRevive(boolean revive) {
            isRevive = revive;
            return this;
        }
        public long getRevivalTime() { return revivalTime; }
        public UUID getUuid() { return uuid; }
        boolean isRevive, isDead = false;
        RefugeeData(UUID uuid, long revivalTime, boolean isRevive) {
            this.uuid = uuid;
            this.revivalTime = revivalTime;
            this.isRevive = isRevive;
        }
    }
    public void reset() {
        clear();
        sync();
    }
    public static void register() {
        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, bound) -> {
            if (RoleUtils.isPlayerTheJob(sender, TMMRoles.LOOSE_END) && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sender))
                return false;
            return true;
        });
    }
    @Override public void clientTick() {
        boolean timeFrozen = SREGameTimeComponent.KEY.get(level).timeFrozen;
        if (timeFrozen) {
            for (RefugeeData data : new ArrayList<>(pendingRevivals)) {
                {
                    data.revivalTime++;
                }
            }
        }
    }
}
