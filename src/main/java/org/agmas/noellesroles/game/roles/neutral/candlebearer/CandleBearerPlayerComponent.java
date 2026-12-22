// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.candlebearer;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.*;
public class CandleBearerPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<CandleBearerPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "candlebearer"), CandleBearerPlayerComponent.class, CandleBearerPlayerComponent::new);
    public static final int MAX_INVISIBILITY_CHARGES = 5;
    public static final int INVISIBILITY_DURATION_TICKS = 18 * 20;
    public static final int LIVING_CANDLE_COOLDOWN_TICKS = 30;
    public static final int GLOW_DELAY_TICKS = 6 * 20;
    public static final int GLOW_DURATION_TICKS = 5 * 20;
    private final Player player;
    private final Set<UUID> candleLitPlayers = new HashSet<>();
    private final Set<UUID> corpseCandleCompleted = new HashSet<>();
    private final Map<UUID, Integer> pendingPlayerGlow = new HashMap<>();
    private final Map<UUID, Integer> pendingCorpseGlow = new HashMap<>();
    private final List<Integer> pendingCampfireSounds = new ArrayList<>();
    public int invisibilityCharges = 0;
    public int invisibilityTicks = 0;
    public int livingCandleCooldownTicks = 0;
    public int successfulCandles = 0;
    public int requiredCandles = 0;
    public CandleBearerPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    private static int computeRequiredCandles(int totalPlayers) {
        return Math.max(4, totalPlayers / 5 + 1);
    }
    private void resetState() {
        candleLitPlayers.clear();
        corpseCandleCompleted.clear();
        pendingPlayerGlow.clear();
        pendingCorpseGlow.clear();
        pendingCampfireSounds.clear();
        invisibilityTicks = 0;
        livingCandleCooldownTicks = 0;
        successfulCandles = 0;
    }
    @Override public void init() {
        resetState();
        invisibilityCharges = 1;
        int totalPlayers = SREGameWorldComponent.KEY.get(player.level()).getPlayerCount();
        requiredCandles = computeRequiredCandles(totalPlayers);
        sync();
    }
    @Override public void clear() {
        resetState();
        invisibilityCharges = 0;
        requiredCandles = 0;
        sync();
    }
    public void sync() { KEY.sync(player); }
    @Override public boolean shouldSyncWith(ServerPlayer target) { return target == this.player; }
    @Override public void clientTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.CANDLE_BEARER)) {
            return;
        }
        if (invisibilityTicks > 0) { invisibilityTicks--; }
        if (livingCandleCooldownTicks > 0) { livingCandleCooldownTicks--; }
    }
    @Override public void serverTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRole(player, ModRoles.CANDLE_BEARER)) { return; }
        if (!gameWorld.isRunning() || !GameUtils.isPlayerAliveAndSurvival(player)) { return; }
        int totalPlayers = gameWorld.getPlayerCount();
        int newRequired = computeRequiredCandles(totalPlayers);
        if (requiredCandles != newRequired) {
            requiredCandles = newRequired;
            sync();
        }
        boolean changed = false;
        if (invisibilityTicks > 0) {
            invisibilityTicks--;
            if (invisibilityTicks % 20 == 0 || invisibilityTicks <= 0) { changed = true; }
        }
        if (livingCandleCooldownTicks > 0) {
            livingCandleCooldownTicks--;
            if (livingCandleCooldownTicks == 0) { changed = true; }
        }
        if (processGlowTasks()) { changed = true; }
        if (processSuccessSounds()) { changed = true; }
        if (changed) { sync(); }
    }
    public boolean candleLivingPlayer(Player target) {
        if (!(player instanceof ServerPlayer serverPlayer) || target == null) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(serverPlayer, ModRoles.CANDLE_BEARER)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        if (serverPlayer.hasEffect(ModEffects.SKILL_FREEZED)
                || isBlockedBySkillBanDuringLivingCandle(serverPlayer, gameWorld)) {
            return false;
        }
        if (livingCandleCooldownTicks > 0) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.candlebearer.living_cooldown",
                            (livingCandleCooldownTicks + 19) / 20).withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        if (target.level() != serverPlayer.level() || !GameUtils.isPlayerAliveAndSurvival(target)) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.candlebearer.target_not_alive")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (target.getUUID().equals(player.getUUID())) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.candlebearer.cannot_target_self")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (candleLitPlayers.contains(target.getUUID())) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.candlebearer.already_lit",
                            target.getDisplayName()).withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
        candleLitPlayers.add(target.getUUID());
        pendingPlayerGlow.put(target.getUUID(), GLOW_DELAY_TICKS);
        livingCandleCooldownTicks = LIVING_CANDLE_COOLDOWN_TICKS;
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.candlebearer.lit_player",
                        target.getDisplayName()).withStyle(ChatFormatting.GOLD), true);
        sync();
        return true;
    }
    private static boolean isBlockedBySkillBanDuringLivingCandle(ServerPlayer player, SREGameWorldComponent gameWorld) {
        MobEffectInstance skillBan = player.getEffect(ModEffects.SKILL_BANED);
        if (skillBan == null) { return false; }
        var runtime = gameWorld.getModeRuntime();
        boolean isOpeningSafeTimeSkillBan = runtime != null
                && !runtime.isRoleSelectionPending()
                && runtime.isInOpeningSafeTime(player.serverLevel())
                && player.hasEffect(ModEffects.SAFE_TIME)
                && !player.hasEffect(ModEffects.GHOST_CURSE)
                && skillBan.isAmbient()
                && !skillBan.isVisible()
                && !skillBan.showIcon();
        return !isOpeningSafeTimeSkillBan;
    }
    public boolean candleCorpse(PlayerBodyEntity body) {
        if (!(player instanceof ServerPlayer serverPlayer) || body == null || body.isRemoved()) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(serverPlayer, ModRoles.CANDLE_BEARER)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        if (serverPlayer.hasEffect(ModEffects.SAFE_TIME)
                || serverPlayer.hasEffect(ModEffects.SKILL_BANED)
                || serverPlayer.hasEffect(ModEffects.SKILL_FREEZED)) {
            return false;
        }
        if (requiredCandles <= 0 || body.level() != serverPlayer.level()) { return false; }
        if (PlayerBodyEntityComponent.KEY.get(body).isFakeBody) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.candlebearer.cannot_candle_fake_body")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        UUID owner = body.getPlayerUuid();
        if (owner == null) { return false; }
        if (!candleLitPlayers.contains(owner)) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.candlebearer.corpse_not_linked")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (corpseCandleCompleted.contains(owner)) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.candlebearer.corpse_already_lit")
                            .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        ConfigWorldComponent.onPlayerUsedSkill(serverPlayer);
        corpseCandleCompleted.add(owner);
        successfulCandles++;
        boolean gainedCharge = false;
        if (invisibilityCharges < MAX_INVISIBILITY_CHARGES) {
            invisibilityCharges++;
            gainedCharge = true;
        }
        body.level().playSound(null, body.getX(), body.getY() + 0.3, body.getZ(),
                SoundEvents.FLINTANDSTEEL_USE, SoundSource.PLAYERS, 0.8F, 1.1F);
        pendingCorpseGlow.put(owner, GLOW_DELAY_TICKS);
        MutableComponent actionbarMsg = Component.translatable("message.noellesroles.candlebearer.corpse_success",
                        successfulCandles, requiredCandles).withStyle(ChatFormatting.GREEN);
        if (gainedCharge) {
            actionbarMsg = actionbarMsg.append(Component.literal(" | ").withStyle(ChatFormatting.GRAY))
                    .append(Component.translatable("message.noellesroles.candlebearer.charge_gained",
                            invisibilityCharges, MAX_INVISIBILITY_CHARGES).withStyle(ChatFormatting.GOLD));
        }
        serverPlayer.displayClientMessage(actionbarMsg, true);
        if (requiredCandles > 0 && successfulCandles >= requiredCandles && player.level() instanceof ServerLevel serverLevel) {
            broadcastCandleResonateSound(serverLevel);
            RoleUtils.customWinnerWin(serverLevel, GameUtils.WinStatus.CUSTOM, ModRoles.CANDLE_BEARER_ID.toString(),
                    OptionalInt.of(ModRoles.CANDLE_BEARER.color()));
        } else {
            pendingCampfireSounds.add(GLOW_DELAY_TICKS);
            sync();
        }
        return true;
    }
    public boolean useAbility() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning()
                || !gameWorld.isRole(serverPlayer, ModRoles.CANDLE_BEARER)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        if (serverPlayer.hasEffect(ModEffects.SAFE_TIME)
                || serverPlayer.hasEffect(ModEffects.SKILL_BANED)
                || serverPlayer.hasEffect(ModEffects.SKILL_FREEZED)) {
            return false;
        }
        if (invisibilityTicks > 0) {
            serverPlayer.displayClientMessage(Component.translatable("gui.noellesroles.candlebearer.invisible",
                            invisibilityTicks / 20).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (invisibilityCharges <= 0) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.candlebearer.no_charge")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        invisibilityTicks = INVISIBILITY_DURATION_TICKS;
        invisibilityCharges--;
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, INVISIBILITY_DURATION_TICKS, 0, false, false, true));
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.candlebearer.use_invisibility",
                        INVISIBILITY_DURATION_TICKS / 20, invisibilityCharges).withStyle(ChatFormatting.AQUA), true);
        sync();
        return true;
    }
    public boolean isCandleLit(UUID playerId) { return candleLitPlayers.contains(playerId); }
    public boolean isCorpseCandleCompleted(UUID playerId) { return corpseCandleCompleted.contains(playerId); }
    public static boolean checkCandleBearerVictory(ServerLevel serverLevel) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
        if (!gameWorld.isRunning()) { return false; }
        for (ServerPlayer sp : serverLevel.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(sp)) { continue; }
            if (!gameWorld.isRole(sp, ModRoles.CANDLE_BEARER)) { continue; }
            CandleBearerPlayerComponent component = KEY.getNullable(sp);
            if (component != null && component.successfulCandles >= component.requiredCandles && component.requiredCandles > 0) {
                RoleUtils.customWinnerWin(serverLevel, GameUtils.WinStatus.CUSTOM, ModRoles.CANDLE_BEARER_ID.toString(),
                        OptionalInt.of(ModRoles.CANDLE_BEARER.color()));
                return true;
            }
        }
        return false;
    }
    private boolean processGlowTasks() {
        boolean changed = false;
        Iterator<Map.Entry<UUID, Integer>> playerIter = pendingPlayerGlow.entrySet().iterator();
        while (playerIter.hasNext()) {
            Map.Entry<UUID, Integer> entry = playerIter.next();
            int left = entry.getValue() - 1;
            if (left > 0) {
                entry.setValue(left);
                continue;
            }
            Player target = player.level().getPlayerByUUID(entry.getKey());
            if (target != null && GameUtils.isPlayerAliveAndSurvival(target)) {
                target.addEffect(new MobEffectInstance(MobEffects.GLOWING, GLOW_DURATION_TICKS, 0, false, false, true));
            }
            playerIter.remove();
            changed = true;
        }
        Iterator<Map.Entry<UUID, Integer>> corpseIter = pendingCorpseGlow.entrySet().iterator();
        while (corpseIter.hasNext()) {
            Map.Entry<UUID, Integer> entry = corpseIter.next();
            int left = entry.getValue() - 1;
            if (left > 0) {
                entry.setValue(left);
                continue;
            }
            PlayerBodyEntity body = findBodyByOwner(entry.getKey());
            if (body != null && !body.isRemoved()) {
                body.addEffect(new MobEffectInstance(MobEffects.GLOWING, GLOW_DURATION_TICKS, 0, false, false, true));
            }
            corpseIter.remove();
            changed = true;
        }
        return changed;
    }
    private static void broadcastCandleResonateSound(ServerLevel level) {
        var soundHolder = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.BELL_RESONATE);
        long seed = level.getRandom().nextLong();
        for (ServerPlayer sp : level.players()) {
            if (sp.connection == null) { continue; }
            sp.connection.send(new ClientboundSoundPacket(
                    soundHolder, SoundSource.MASTER,
                    sp.getX(), sp.getY(), sp.getZ(), 1.0F, 1.0F, seed));
        }
    }
    private boolean processSuccessSounds() {
        boolean changed = false;
        for (int i = pendingCampfireSounds.size() - 1; i >= 0; i--) {
            int left = pendingCampfireSounds.get(i) - 1;
            if (left > 0) {
                pendingCampfireSounds.set(i, left);
                continue;
            }
            if (player.level() instanceof ServerLevel level) {
                broadcastCandleResonateSound(level);
            }
            pendingCampfireSounds.remove(i);
            changed = true;
        }
        return changed;
    }
    private PlayerBodyEntity findBodyByOwner(UUID owner) {
        if (!(player.level() instanceof ServerLevel level) || owner == null) { return null; }
        List<? extends PlayerBodyEntity> bodies = level.getEntities(
                net.minecraft.world.level.entity.EntityTypeTest.forClass(PlayerBodyEntity.class),
                body -> owner.equals(body.getPlayerUuid())
                        && !body.isRemoved()
                        && !PlayerBodyEntityComponent.KEY.get(body).isFakeBody);
        for (int i = 0, n = bodies.size(); i < n; i++) {
            PlayerBodyEntity body = bodies.get(i);
            if (body.distanceToSqr(player) <= 505.0D * 505.0D) {
                return body;
            }
        }
        return null;
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("InvisibilityCharges", invisibilityCharges);
        tag.putInt("InvisibilityTicks", invisibilityTicks);
        tag.putInt("LivingCandleCooldownTicks", livingCandleCooldownTicks);
        tag.putInt("SuccessfulCandles", successfulCandles);
        tag.putInt("RequiredCandles", requiredCandles);
        ListTag litList = new ListTag();
        for (UUID uuid : candleLitPlayers) { litList.add(StringTag.valueOf(uuid.toString())); }
        tag.put("CandleLitPlayers", litList);
        ListTag corpseList = new ListTag();
        for (UUID uuid : corpseCandleCompleted) { corpseList.add(StringTag.valueOf(uuid.toString())); }
        tag.put("CorpseCandleCompleted", corpseList);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        invisibilityCharges = tag.getInt("InvisibilityCharges");
        invisibilityTicks = tag.getInt("InvisibilityTicks");
        livingCandleCooldownTicks = tag.getInt("LivingCandleCooldownTicks");
        successfulCandles = tag.getInt("SuccessfulCandles");
        requiredCandles = tag.getInt("RequiredCandles");
        candleLitPlayers.clear();
        if (tag.contains("CandleLitPlayers", Tag.TAG_LIST)) {
            ListTag litList = tag.getList("CandleLitPlayers", Tag.TAG_STRING);
            for (Tag t : litList) {
                try {
                    candleLitPlayers.add(UUID.fromString(t.getAsString()));
                } catch (Exception e) {
                    Noellesroles.LOGGER.warn("Failed to parse CandleLitPlayers UUID: {}", t.getAsString(), e);
                }
            }
        }
        corpseCandleCompleted.clear();
        if (tag.contains("CorpseCandleCompleted", Tag.TAG_LIST)) {
            ListTag corpseList = tag.getList("CorpseCandleCompleted", Tag.TAG_STRING);
            for (Tag t : corpseList) {
                try {
                    corpseCandleCompleted.add(UUID.fromString(t.getAsString()));
                } catch (Exception e) {
                    Noellesroles.LOGGER.warn("Failed to parse CorpseCandleCompleted UUID: {}", t.getAsString(), e);
                }
            }
        }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
