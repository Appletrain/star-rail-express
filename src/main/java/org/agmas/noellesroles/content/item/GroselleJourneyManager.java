// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import org.agmas.noellesroles.init.ModItems;
import io.wifi.starrailexpress.event.EarlyKillPlayer;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModEffects;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public final class GroselleJourneyManager {
    public static final ResourceLocation DEATH_REASON = GameConstants.DeathReasons.GROSELL_TRAVELOG;
    private static final Map<UUID, Banishment> banished = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> banisherToBanished = new ConcurrentHashMap<>();
    private GroselleJourneyManager() {
    }
    private record Banishment(UUID banisher, ResourceKey<Level> dimension, double x, double y, double z, float yaw, float pitch,
            long banishedAtMillis) {
    }
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(GroselleJourneyManager::tick);
        EarlyKillPlayer.FIND_KILLER_EVENT.register((victim, originalKiller, reason, force) -> {
            if (!(victim instanceof ServerPlayer serverVictim)) { return null; }
            Banishment b = banished.get(serverVictim.getUUID());
            if (b == null) { return null; }
            return serverVictim.level().getPlayerByUUID(b.banisher);
        });
        OnGameEnd.EVENT.register((world, gameWorldComponent) -> clearAll(world.getServer()));
    }
    public static boolean isBanished(UUID playerId) { return banished.containsKey(playerId); }
    public static UUID getBanishedByBanisher(UUID banisherId) { return banisherToBanished.get(banisherId); }
    public static boolean banish(ServerPlayer banisher, ServerPlayer target) {
        if (banisher == null || target == null) { return false; }
        if (target.getUUID().equals(banisher.getUUID())) { return false; }
        if (banished.containsKey(target.getUUID())) { return false; }
        if (banisherToBanished.containsKey(banisher.getUUID())) { return false; }
        if (!GameUtils.isPlayerAliveAndSurvival(target) || !GameUtils.isPlayerAliveAndSurvival(banisher)) { return false; }
        NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
        ServerLevel originLevel = target.serverLevel();
        long now = System.currentTimeMillis();
        banished.put(target.getUUID(), new Banishment(banisher.getUUID(), originLevel.dimension(),
                target.getX(), target.getY(), target.getZ(), target.getYRot(), target.getXRot(), now));
        banisherToBanished.put(banisher.getUUID(), target.getUUID());
        spawnBanishFx(originLevel, target.getX(), target.getY() + 1.0, target.getZ());
        target.teleportTo(originLevel, config.grosellTravelogBanishX + 0.5, config.grosellTravelogBanishY,
                config.grosellTravelogBanishZ + 0.5, Set.of(), target.getYRot(), target.getXRot());
        applyRestrictions(target);
        spawnBanishFx(target.serverLevel(), target.getX(), target.getY() + 1.0, target.getZ());
        target.displayClientMessage(Component.translatable("message.noellesroles.grosell_travelog.banished")
                .withStyle(ChatFormatting.DARK_PURPLE), false);
        return true;
    }
    public static void returnPlayer(ServerPlayer player) {
        Banishment b = banished.remove(player.getUUID());
        if (b == null) { return; }
        banisherToBanished.remove(b.banisher);
        doReturn(player, b);
    }
    public static boolean returnPlayerByBanisher(ServerPlayer banisher) {
        UUID banishedId = banisherToBanished.remove(banisher.getUUID());
        if (banishedId == null) { return false; }
        Banishment b = banished.remove(banishedId);
        if (b == null) { return false; }
        ServerLevel world = banisher.serverLevel();
        ServerPlayer target = world.getServer().getPlayerList().getPlayer(banishedId);
        if (target != null) { doReturn(target, b); }
        startReturnCooldown(banisher);
        return true;
    }
    private static void startReturnCooldown(ServerPlayer holder) {
        holder.getCooldowns().addCooldown(ModItems.GROSELL_TRAVELOG,
                NoellesRolesConfig.HANDLER.instance().grosellTravelogCooldownSeconds * 20);
    }
    private static void doReturn(ServerPlayer player, Banishment b) {
        MinecraftServer server = player.server;
        ServerLevel dim = server.getLevel(b.dimension);
        if (dim == null) { dim = player.serverLevel(); }
        spawnBanishFx(player.serverLevel(), player.getX(), player.getY() + 1.0, player.getZ());
        player.teleportTo(dim, b.x, b.y, b.z, Set.of(), b.yaw, b.pitch);
        removeRestrictions(player);
        spawnBanishFx(dim, b.x, b.y + 1.0, b.z);
        player.displayClientMessage(Component.translatable("message.noellesroles.grosell_travelog.returned")
                .withStyle(ChatFormatting.GREEN), true);
    }
    private static void tick(MinecraftServer server) {
        if (banished.isEmpty()) { return; }
        NoellesRolesConfig config = NoellesRolesConfig.HANDLER.instance();
        long autoReturnMillis = config.grosellTravelogAutoReturnSeconds * 1000L;
        long now = System.currentTimeMillis();
        for (UUID id : List.copyOf(banished.keySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(id);
            if (player == null) {
                Banishment b = banished.get(id);
                if (b != null && (now - b.banishedAtMillis) >= autoReturnMillis) {
                    banished.remove(id);
                    banisherToBanished.remove(b.banisher);
                    ServerPlayer holder = server.getPlayerList().getPlayer(b.banisher);
                    if (holder != null) startReturnCooldown(holder);
                }
                continue;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(player)) {
                Banishment b = banished.remove(id);
                if (b != null) { banisherToBanished.remove(b.banisher); }
                continue;
            }
            applyRestrictions(player);
            Banishment b = banished.get(id);
            if (b != null && (now - b.banishedAtMillis) >= autoReturnMillis) {
                banished.remove(id);
                banisherToBanished.remove(b.banisher);
                doReturn(player, b);
                ServerPlayer holder = server.getPlayerList().getPlayer(b.banisher);
                if (holder != null) {
                    startReturnCooldown(holder);
                    holder.displayClientMessage(Component.translatable("item.noellesroles.grosell_travelog.auto_return",
                                    player.getName()).withStyle(ChatFormatting.DARK_PURPLE), true);
                }
            }
        }
    }
    private static void clearAll(MinecraftServer server) {
        if (banished.isEmpty()) { return; }
        for (UUID id : List.copyOf(banished.keySet())) {
            ServerPlayer player = server == null ? null : server.getPlayerList().getPlayer(id);
            if (player != null) {
                returnPlayer(player);
            } else {
                Banishment b = banished.remove(id);
                if (b != null) { banisherToBanished.remove(b.banisher); }
            }
        }
        banisherToBanished.clear();
        banished.clear();
    }
    private static void applyRestrictions(ServerPlayer player) {
        addHiddenEffect(player, ModEffects.SKILL_BANED);
        addHiddenEffect(player, ModEffects.USED_BANED);
        addHiddenEffect(player, ModEffects.INVENTORY_BANED);
    }
    private static void removeRestrictions(ServerPlayer player) {
        player.removeEffect(ModEffects.SKILL_BANED);
        player.removeEffect(ModEffects.USED_BANED);
        player.removeEffect(ModEffects.INVENTORY_BANED);
    }
    private static void addHiddenEffect(ServerPlayer player, Holder<MobEffect> effect) {
        player.addEffect(new MobEffectInstance(effect, 40, 0, false, false, false));
    }
    private static void spawnBanishFx(ServerLevel level, double x, double y, double z) {
        level.sendParticles(ParticleTypes.PORTAL, x, y, z, 50, 0.4, 0.6, 0.4, 0.4);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, x, y, z, 25, 0.3, 0.5, 0.3, 0.05);
        level.playSound(null, BlockPos.containing(x, y, z), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0f, 0.6f);
    }
}
