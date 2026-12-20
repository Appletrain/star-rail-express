// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.amon;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.item.CocktailItem;
import io.wifi.starrailexpress.event.AllowPlayerControlled;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.network.ServerPacketPreconditions;
import io.wifi.starrailexpress.network.TriggerStatusBarPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.HoneyBottleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.AmonFinaleS2CPacket;
import org.agmas.noellesroles.packet.AmonSkinS2CPacket;
import org.agmas.noellesroles.packet.BroadcastMessageS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import pro.fazeclan.river.stupid_express.constants.SEItems;
import java.util.*;
public final class AmonPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<AmonPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            Noellesroles.id("amon"), AmonPlayerComponent.class, AmonPlayerComponent::new);
    public static final int INCUBATION_TICKS = 75 * 20;
    private static final int POSSESSION_REQUIRED_TICKS = 60 * 20;
    public static final int FINALE_TICKS = 80 * 20;
    private static final double PLANT_RADIUS_SQR = 10.0 * 10.0;
    private static final double USURP_RADIUS_SQR = 15.0 * 15.0;
    private static final TagKey<net.minecraft.world.item.Item> FOOD_DRINK_TAG = TagKey.create(
            Registries.ITEM, ResourceLocation.fromNamespaceAndPath("noellesroles", "food_drink"));
    private final Player player;
    private final Map<UUID, Integer> seeds = new HashMap<>();
    private final Set<UUID> maturedHosts = new HashSet<>();
    private UUID disguiseTarget;
    public UUID possessTarget;
    private int possessTicks;
    private Vec3 homePos;
    private float homeYRot;
    private double prePossessionScale = Double.NaN;
    public int usurpCount;
    public boolean hasUsurped;
    public int seedCap = 2;
    public int controlCount;
    public static final int MAX_CONTROL_COUNT = 3;
    public boolean finalePhase;
    public int finaleTicks;
    public int reserveLives;
    public int clientSeeds;
    public int clientMatured;
    public final Set<UUID> clientMaturedHosts = new HashSet<>();
    public UUID clientPossessTarget;
    public AmonPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer target) { return this.player == target; }
    public void sync() { KEY.sync(player); }
    private static int computeSeedCap(SREGameWorldComponent game) {
        if (game == null) { return 2; }
        int count = game.getPlayerCount() > 0 ? game.getPlayerCount() : game.getStartingPlayerCount();
        return Math.max(1, count / 6);
    }
    @Override public void init() {
        seeds.clear();
        maturedHosts.clear();
        disguiseTarget = null;
        possessTarget = null;
        possessTicks = 0;
        homePos = null;
        prePossessionScale = Double.NaN;
        usurpCount = 0;
        hasUsurped = false;
        seedCap = computeSeedCap(SREGameWorldComponent.KEY.get(player.level()));
        controlCount = 0;
        finalePhase = false;
        finaleTicks = 0;
        reserveLives = 0;
        clientSeeds = 0;
        clientMatured = 0;
        clientMaturedHosts.clear();
        clientPossessTarget = null;
        sync();
    }
    @Override public void clear() {
        cleanupOnDeathOrDisconnect(false);
        seeds.clear();
        maturedHosts.clear();
        disguiseTarget = null;
        possessTarget = null;
        possessTicks = 0;
        homePos = null;
        prePossessionScale = Double.NaN;
        usurpCount = 0;
        hasUsurped = false;
        seedCap = 2;
        controlCount = 0;
        finalePhase = false;
        finaleTicks = 0;
        reserveLives = 0;
        clientSeeds = 0;
        clientMatured = 0;
        clientMaturedHosts.clear();
        clientPossessTarget = null;
        sync();
    }
    public void cleanupOnDeathOrDisconnect() {
        cleanupOnDeathOrDisconnect(true);
    }
    private void cleanupOnDeathOrDisconnect(boolean sendSync) {
        clearDisguise();
        if (player instanceof ServerPlayer amon) {
            if (possessTarget != null && amon.level() instanceof ServerLevel level) {
                freePossessedTargetEffects(level, possessTarget);
            }
            clearPossessionEffects(amon);
            if (finalePhase && amon.level() instanceof ServerLevel level) {
                if (amon.getAttribute(Attributes.SCALE) != null) { amon.getAttribute(Attributes.SCALE).setBaseValue(1.0D); }
                broadcastFinale(level, false);
            } else if (amon.getAttribute(Attributes.SCALE) != null && !Double.isNaN(prePossessionScale)) {
                amon.getAttribute(Attributes.SCALE).setBaseValue(prePossessionScale);
            }
        }
        possessTarget = null;
        possessTicks = 0;
        homePos = null;
        prePossessionScale = Double.NaN;
        finalePhase = false;
        finaleTicks = 0;
        reserveLives = 0;
        if (sendSync) { sync(); }
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer amon))
            return;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(amon.level());
        if (!game.isRole(amon, ModRoles.AMON)) {
            if (finalePhase || !seeds.isEmpty() || !maturedHosts.isEmpty() || disguiseTarget != null
                    || possessTarget != null || !Double.isNaN(prePossessionScale)) {
                clear();
            }
            return;
        }
        if (!game.isRunning()) {
            if (finalePhase || possessTarget != null || disguiseTarget != null || !Double.isNaN(prePossessionScale)) {
                clear();
            }
            return;
        }
        boolean alive = GameUtils.isPlayerAliveAndSurvival(amon);
        if (finalePhase) {
            if (alive) {
                tickFinale(amon, game);
            } else {
                cleanupOnDeathOrDisconnect();
            }
            return;
        }
        if (!alive) {
            if (possessTarget != null || disguiseTarget != null || !Double.isNaN(prePossessionScale)) {
                cleanupOnDeathOrDisconnect();
            }
            return;
        }
        if (possessTarget != null) { handlePossessionTick(amon); }
        boolean changed = false;
        int expectedCap = computeSeedCap(game);
        if (seedCap != expectedCap) {
            seedCap = expectedCap;
            changed = true;
        }
        Iterator<Map.Entry<UUID, Integer>> it = seeds.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Integer> entry = it.next();
            Player host = amon.level().getPlayerByUUID(entry.getKey());
            if (host == null || !GameUtils.isPlayerAliveAndSurvival(host)) {
                it.remove();
                changed = true;
                continue;
            }
            int ticks = entry.getValue() + 1;
            if (ticks >= INCUBATION_TICKS) {
                it.remove();
                if (controlCount >= MAX_CONTROL_COUNT) {
                    Player hostPlayer = amon.level().getPlayerByUUID(entry.getKey());
                    if (hostPlayer instanceof ServerPlayer sh && GameUtils.isPlayerAliveAndSurvival(sh)) {
                        directParasiteKill(sh);
                        changed = true;
                    }
                } else {
                    maturedHosts.add(entry.getKey());
                    amon.displayClientMessage(Component.translatable("message.noellesroles.amon.seed_matured")
                            .withStyle(ChatFormatting.DARK_PURPLE), true);
                }
                changed = true;
            } else { entry.setValue(ticks); }
        }
        if (maturedHosts.removeIf(uuid -> {
            Player host = amon.level().getPlayerByUUID(uuid);
            return host == null || !GameUtils.isPlayerAliveAndSurvival(host);
        })) { changed = true; }
        if (changed || amon.tickCount % 200 == 0)
            sync();
    }
    public boolean plantSeed(ServerPlayer target) {
        if (!(player instanceof ServerPlayer amon))
            return false;
        if (!ServerPacketPreconditions.canUseRoleSkill(amon, ModRoles.AMON, true, true)) {
            return false;
        }
        if (seeds.size() + maturedHosts.size() >= seedCap) {
            amon.displayClientMessage(Component.translatable("message.noellesroles.amon.cap_reached", seedCap)
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (target == null || target == amon || target.level() != amon.level()
                || !GameUtils.isPlayerAliveAndSurvival(target)
                || seeds.containsKey(target.getUUID()) || maturedHosts.contains(target.getUUID())
                || amon.distanceToSqr(target) > PLANT_RADIUS_SQR || !amon.hasLineOfSight(target)) {
            amon.displayClientMessage(Component.translatable("message.noellesroles.amon.no_target")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        seeds.put(target.getUUID(), 0);
        io.wifi.starrailexpress.util.SRENetworkMessageUtils.sendCODSubtitleToPlayerTop(amon,
                Component.translatable("message.noellesroles.amon.seed_planted").withStyle(ChatFormatting.DARK_PURPLE),
                Component.empty(), 60);
        sync();
        return true;
    }
    public boolean setPossessTarget(UUID targetUuid) {
        if (!(player instanceof ServerPlayer amon) || !(amon.level() instanceof ServerLevel level))
            return false;
        if (io.wifi.starrailexpress.api.TargetSelectionFilter.isServerTargetBlocked(amon, targetUuid)) {
            return false;
        }
        if (!ServerPacketPreconditions.canUseRoleSkill(amon, ModRoles.AMON, true, true)) {
            return false;
        }
        if (finalePhase || possessTarget != null)
            return false;
        if (controlCount >= MAX_CONTROL_COUNT) {
            amon.displayClientMessage(Component.translatable("message.noellesroles.amon.control_limit_reached")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (targetUuid == null || !maturedHosts.contains(targetUuid)) { return false; }
        Player hostPlayer = level.getPlayerByUUID(targetUuid);
        if (!(hostPlayer instanceof ServerPlayer host) || !GameUtils.isPlayerAliveAndSurvival(host)) {
            maturedHosts.remove(targetUuid);
            sync();
            return false;
        }
        if (!AllowPlayerControlled.EVENT.invoker().allowControlled(amon, host)) {
            amon.displayClientMessage(Component.translatable("message.noellesroles.amon.no_target")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (amon.distanceToSqr(host) > USURP_RADIUS_SQR) {
            amon.displayClientMessage(Component.translatable("message.noellesroles.amon.usurp_too_far")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        homePos = amon.position();
        homeYRot = amon.getYHeadRot();
        possessTarget = targetUuid;
        possessTicks = 0;
        refreshPossessionEffects(amon);
        applyVictimPossessionEffects(host);
        shrinkForPossession(amon);
        amon.teleportTo(level, host.getX(), host.getY(), host.getZ(), host.getYRot(), host.getXRot());
        amon.displayClientMessage(Component.translatable("message.noellesroles.amon.possess_start", host.getName())
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        host.playNotifySound(SoundEvents.SCULK_SHRIEKER_SHRIEK, SoundSource.PLAYERS, 0.9f, 0.7f);
        host.displayClientMessage(Component.translatable("message.noellesroles.amon.possessed_victim")
                .withStyle(ChatFormatting.DARK_PURPLE), false);
        host.displayClientMessage(Component.translatable("message.noellesroles.amon.possessed_victim")
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        sync();
        return true;
    }
    public boolean isPossessing() { return possessTarget != null; }
    private void handlePossessionTick(ServerPlayer amon) {
        if (!(amon.level() instanceof ServerLevel level))
            return;
        Player t = level.getPlayerByUUID(possessTarget);
        if (!(t instanceof ServerPlayer target) || !GameUtils.isPlayerAliveAndSurvival(target)
                || !AllowPlayerControlled.EVENT.invoker().allowControlled(amon, target)) {
            cancelPossession(amon, "message.noellesroles.amon.possession_lost");
            return;
        }
        possessTicks++;
        if (possessTicks == 1 || possessTicks % 10 == 0) {
            refreshPossessionEffects(amon);
            applyVictimPossessionEffects(target);
        }
        if (possessTicks == 1 || possessTicks % 4 == 0 || target.distanceToSqr(amon) > 1.0D) {
            target.teleportTo(level, amon.getX(), amon.getY(), amon.getZ(), amon.getYRot(), amon.getXRot());
        }
    }
    public boolean finalizePossession() {
        if (!(player instanceof ServerPlayer amon) || !(amon.level() instanceof ServerLevel level))
            return false;
        if (possessTarget == null)
            return false;
        if (!ServerPacketPreconditions.canUseRoleSkill(amon, ModRoles.AMON, false, true)) {
            return false;
        }
        UUID targetUuid = possessTarget;
        Player t = level.getPlayerByUUID(targetUuid);
        if (!(t instanceof ServerPlayer target) || !GameUtils.isPlayerAliveAndSurvival(target)) {
            cancelPossession(amon, "message.noellesroles.amon.possession_lost");
            return false;
        }
        if (possessTicks < POSSESSION_REQUIRED_TICKS) {
            int seconds = Math.max(1, (POSSESSION_REQUIRED_TICKS - possessTicks + 19) / 20);
            amon.displayClientMessage(Component.translatable("message.noellesroles.amon.possess_wait", seconds)
                    .withStyle(ChatFormatting.DARK_PURPLE), true);
            return false;
        }
        Vec3 targetPos = target.position();
        float targetYRot = target.getYRot();
        float targetXRot = target.getXRot();
        Vec3 home = homePos != null ? homePos : amon.position();
        clearPossessionEffects(amon);
        freePossessedTargetEffects(target);
        spawnOwnBody(amon, level, home, homeYRot);
        GameUtils.forceKillPlayer(target, false, null, GameConstants.DeathReasons.AMON_USURP);
        amon.teleportTo(level, targetPos.x, targetPos.y, targetPos.z, targetYRot, targetXRot);
        setDisguise(targetUuid);
        usurpCount++;
        hasUsurped = true;
        controlCount++;
        seeds.remove(targetUuid);
        maturedHosts.remove(targetUuid);
        possessTarget = null;
        possessTicks = 0;
        homePos = null;
        amon.displayClientMessage(Component.translatable("message.noellesroles.amon.usurp_done")
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        sync();
        return true;
    }
    private void cancelPossession(ServerPlayer amon, String msgKey) {
        if (possessTarget != null && amon.level() instanceof ServerLevel level) {
            freePossessedTargetEffects(level, possessTarget);
        }
        clearPossessionEffects(amon);
        if (homePos != null && amon.level() instanceof ServerLevel level) {
            amon.teleportTo(level, homePos.x, homePos.y, homePos.z, homeYRot, 0f);
        }
        possessTarget = null;
        possessTicks = 0;
        homePos = null;
        if (msgKey != null) { amon.displayClientMessage(Component.translatable(msgKey).withStyle(ChatFormatting.RED), true); }
        sync();
    }
    private void applyVictimPossessionEffects(ServerPlayer target) {
        target.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, 25, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.TURN_BANED, 25, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.USED_BANED, 25, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.INVENTORY_BANED, 25, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, 25, 0, false, false, false));
        target.addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE, 25, 0, false, false, false));
        target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 25, 0, false, false, false));
        target.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 25, 0, false, false, false));
    }
    private void freePossessedTargetEffects(ServerLevel level, UUID targetUuid) {
        if (targetUuid == null) { return; }
        Player t = level.getPlayerByUUID(targetUuid);
        if (t instanceof ServerPlayer target) { freePossessedTargetEffects(target); }
    }
    private void freePossessedTargetEffects(ServerPlayer target) {
        target.removeEffect(ModEffects.MOVE_BANED);
        target.removeEffect(ModEffects.TURN_BANED);
        target.removeEffect(ModEffects.USED_BANED);
        target.removeEffect(ModEffects.INVENTORY_BANED);
        target.removeEffect(ModEffects.SKILL_BANED);
        target.removeEffect(ModEffects.NO_COLLIDE);
        target.removeEffect(MobEffects.BLINDNESS);
        target.removeEffect(MobEffects.DARKNESS);
    }
    private void refreshPossessionEffects(ServerPlayer amon) {
        amon.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, false, false, false));
        amon.addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, 40, 0, false, false, false));
        amon.addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE, 40, 0, false, false, false));
    }
    private void clearPossessionEffects(ServerPlayer amon) {
        amon.removeEffect(MobEffects.INVISIBILITY);
        amon.removeEffect(ModEffects.INVINCIBLE);
        amon.removeEffect(ModEffects.NO_COLLIDE);
        restorePossessionScale(amon);
    }
    private void shrinkForPossession(ServerPlayer amon) {
        if (amon.getAttribute(Attributes.SCALE) == null || !Double.isNaN(prePossessionScale)) { return; }
        prePossessionScale = amon.getAttribute(Attributes.SCALE).getBaseValue();
        amon.getAttribute(Attributes.SCALE).setBaseValue(prePossessionScale * 0.45D);
    }
    private void restorePossessionScale(ServerPlayer amon) {
        if (amon.getAttribute(Attributes.SCALE) == null || Double.isNaN(prePossessionScale)) { return; }
        amon.getAttribute(Attributes.SCALE).setBaseValue(prePossessionScale);
        prePossessionScale = Double.NaN;
    }
    public boolean tryDeathTransfer() {
        if (!(player instanceof ServerPlayer amon))
            return false;
        while (true) {
            UUID host = pickAliveMaturedHost(amon);
            if (host == null)
                return false;
            if (usurp(host)) {
                amon.displayClientMessage(Component.translatable("message.noellesroles.amon.death_transfer")
                        .withStyle(ChatFormatting.DARK_PURPLE), true);
                return true;
            }
        }
    }
    private UUID pickAliveMaturedHost(ServerPlayer amon) {
        UUID best = null;
        double bestDist = Double.MAX_VALUE;
        Iterator<UUID> it = maturedHosts.iterator();
        while (it.hasNext()) {
            UUID uuid = it.next();
            Player host = amon.level().getPlayerByUUID(uuid);
            if (host == null || !GameUtils.isPlayerAliveAndSurvival(host)) {
                it.remove();
                continue;
            }
            double d = amon.distanceToSqr(host);
            if (d < bestDist) {
                bestDist = d;
                best = uuid;
            }
        }
        return best;
    }
    private boolean usurp(UUID hostUuid) {
        if (!(player instanceof ServerPlayer amon))
            return false;
        if (!(amon.level() instanceof ServerLevel level))
            return false;
        Player hostPlayer = level.getPlayerByUUID(hostUuid);
        if (!(hostPlayer instanceof ServerPlayer host) || !GameUtils.isPlayerAliveAndSurvival(host)) {
            seeds.remove(hostUuid);
            maturedHosts.remove(hostUuid);
            return false;
        }
        if (possessTarget != null) {
            freePossessedTargetEffects(level, possessTarget);
            clearPossessionEffects(amon);
            possessTarget = null;
            possessTicks = 0;
            homePos = null;
        } else {
            restorePossessionScale(amon);
        }
        Vec3 amonOldPos = amon.position();
        float amonOldYRot = amon.getYHeadRot();
        GameUtils.forceKillPlayer(host, false, null, GameConstants.DeathReasons.AMON_USURP);
        spawnOwnBody(amon, level, amonOldPos, amonOldYRot);
        teleportToRandomRoomIfAvailable(amon);
        setDisguise(hostUuid);
        usurpCount++;
        hasUsurped = true;
        controlCount++;
        seeds.remove(hostUuid);
        maturedHosts.remove(hostUuid);
        amon.displayClientMessage(Component.translatable("message.noellesroles.amon.usurp_done")
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        sync();
        return true;
    }
    private static void teleportToRandomRoomIfAvailable(ServerPlayer amon) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.getNullable(amon.level());
        if (areas != null && areas.getRoomCount() > 0) {
            GameUtils.teleportToRandomRoom(amon);
        }
    }
    private void directParasiteKill(ServerPlayer target) {
        if (!(player instanceof ServerPlayer amon) || !(amon.level() instanceof ServerLevel level))
            return;
        if (!GameUtils.isPlayerAliveAndSurvival(target))
            return;
        Vec3 targetPos = target.position();
        float targetYRot = target.getYRot();
        GameUtils.forceKillPlayer(target, false, null, GameConstants.DeathReasons.AMON_USURP);
        spawnOwnBody(amon, level, targetPos, targetYRot);
        amon.displayClientMessage(Component.translatable("message.noellesroles.amon.direct_parasite")
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        sync();
    }
    private void spawnOwnBody(ServerPlayer amon, ServerLevel level, Vec3 pos, float yRot) {
        PlayerBodyEntity body = TMMEntities.PLAYER_BODY.create(level);
        if (body == null)
            return;
        double bodyScale = Double.isNaN(prePossessionScale) ? amon.getAttributeValue(Attributes.SCALE) : prePossessionScale;
        if (body.getAttribute(Attributes.SCALE) != null) {
            body.getAttribute(Attributes.SCALE).setBaseValue(bodyScale);
        }
        PlayerBodyEntityComponent bodycca = body.getComponent();
        bodycca.setDeathReason(GameConstants.DeathReasons.AMON_USURP.toString(), false);
        body.setPlayerUuid(amon.getUUID());
        bodycca.setOwnerName(amon.getScoreboardName(), false);
        body.moveTo(pos.x, pos.y, pos.z, yRot, 0f);
        body.setYRot(yRot);
        body.setYHeadRot(yRot);
        level.addFreshEntity(body);
        bodycca.playerRole = ModRoles.AMON.identifier();
        bodycca.sync();
    }
    /** Current server-side skin owner, or null if no disguise is active. */
    public UUID getDisguiseTarget() {
        return disguiseTarget;
    }
    private void setDisguise(UUID hostUuid) {
        disguiseTarget = hostUuid;
        if (!(player instanceof ServerPlayer amon) || !(amon.level() instanceof ServerLevel level))
            return;
        AmonSkinS2CPacket packet = new AmonSkinS2CPacket(amon.getUUID(), hostUuid);
        for (ServerPlayer p : level.players()) { ServerPlayNetworking.send(p, packet); }
    }
    public void clearDisguise() {
        if (disguiseTarget == null)
            return;
        disguiseTarget = null;
        if (!(player instanceof ServerPlayer amon) || !(amon.level() instanceof ServerLevel level))
            return;
        AmonSkinS2CPacket packet = new AmonSkinS2CPacket(amon.getUUID(), null);
        for (ServerPlayer p : level.players()) { ServerPlayNetworking.send(p, packet); }
    }
    public static GameUtils.WinStatus handleGameEnd(ServerLevel level, GameUtils.WinStatus pendingStatus) {
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(level);
        boolean block = false;
        for (ServerPlayer p : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p) || !game.isRole(p, ModRoles.AMON))
                continue;
            AmonPlayerComponent comp = KEY.getNullable(p);
            if (comp == null) continue;
            if (comp.finalePhase) {
                block = true;
            } else if (pendingStatus != GameUtils.WinStatus.NONE && !comp.maturedHosts.isEmpty()) {
                io.wifi.starrailexpress.game.EndEvaluation.onContinuation(level, comp::startFinale);
                block = true;
            }
        }
        return block ? GameUtils.WinStatus.NONE : GameUtils.WinStatus.NOT_MODIFY;
    }
    private void startFinale() {
        if (finalePhase) { return; }
        if (!(player instanceof ServerPlayer amon) || !(amon.level() instanceof ServerLevel level))
            return;
        finalePhase = true;
        finaleTicks = FINALE_TICKS;
        reserveLives = maturedHosts.size();
        if (possessTarget != null) {
            freePossessedTargetEffects(level, possessTarget);
            clearPossessionEffects(amon);
            possessTarget = null;
            possessTicks = 0;
            homePos = null;
        }
        if (amon.getAttribute(Attributes.SCALE) != null) {
            amon.getAttribute(Attributes.SCALE).setBaseValue(1.0D);
        }
        prePossessionScale = Double.NaN;
        maturedHosts.clear();
        seeds.clear();
        applyGlow(amon);
        stealItems(amon, level);
        broadcastFinale(level, true);
        sync();
    }
    private void broadcastFinale(ServerLevel level, boolean active) {
        AmonFinaleS2CPacket finalePacket = new AmonFinaleS2CPacket(active);
        for (ServerPlayer p : level.players()) {
            ServerPlayNetworking.send(p, finalePacket);
            if (active) {
                ServerPlayNetworking.send(p, new BroadcastMessageS2CPacket(
                        Component.translatable("message.noellesroles.amon.finale_start")
                                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD)));
                ServerPlayNetworking.send(p, new TriggerStatusBarPayload("AmonFinale"));
                level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.MASTER, 1.0F, 0.8F);
            }
        }
    }
    private void tickFinale(ServerPlayer amon, SREGameWorldComponent game) {
        applyGlow(amon);
        if (countOtherAlive(amon) == 0) {
            declareWin(amon);
            return;
        }
        finaleTicks--;
        if (finaleTicks <= 0) {
            declareWin(amon);
            return;
        }
        if (finaleTicks % 20 == 0)
            sync();
    }
    private void applyGlow(ServerPlayer amon) {
        if (!amon.hasEffect(MobEffects.GLOWING)) {
            amon.addEffect(new MobEffectInstance(MobEffects.GLOWING, FINALE_TICKS + 40, 0, false, false, false));
        }
    }
    private int countOtherAlive(ServerPlayer amon) {
        int n = 0;
        for (ServerPlayer p : amon.serverLevel().players()) {
            if (p != amon && GameUtils.isPlayerAliveAndSurvival(p))
                n++;
        }
        return n;
    }
    private void declareWin(ServerPlayer amon) {
        if (!(amon.level() instanceof ServerLevel level))
            return;
        finalePhase = false;
        broadcastFinale(level, false);
        RoleUtils.customWinnerWin(level, GameUtils.WinStatus.CUSTOM,
                ModRoles.AMON_ID.toString(), OptionalInt.of(ModRoles.AMON.color()));
    }
    public void endFinaleOnDeath() {
        if (!finalePhase)
            return;
        finalePhase = false;
        finaleTicks = 0;
        if (player instanceof ServerPlayer amon && amon.level() instanceof ServerLevel level) {
            if (amon.getAttribute(Attributes.SCALE) != null) { amon.getAttribute(Attributes.SCALE).setBaseValue(1.0D); }
            broadcastFinale(level, false);
        }
        sync();
    }
    public boolean tryFinaleEscape() {
        if (!(player instanceof ServerPlayer amon) || reserveLives <= 0)
            return false;
        reserveLives--;
        blinkAway(amon);
        amon.addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, 40, 0, false, false, false));
        amon.addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE, 40, 0, false, false, false));
        amon.displayClientMessage(Component.translatable("message.noellesroles.amon.finale_escape", reserveLives)
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        sync();
        return true;
    }
    private void blinkAway(ServerPlayer amon) { teleportToRandomRoomIfAvailable(amon); }
    private void stealItems(ServerPlayer amon, ServerLevel level) {
        for (ServerPlayer p : level.players()) {
            if (p == amon || !GameUtils.isPlayerAliveAndSurvival(p))
                continue;
            Inventory inv = p.getInventory();
            int maxSlots = Math.min(36, inv.getContainerSize());
            List<Integer> slots = new ArrayList<>();
            for (int i = 0; i < maxSlots; i++) {
                ItemStack s = inv.getItem(i);
                if (s.isEmpty() || isProtectedItem(s))
                    continue;
                slots.add(i);
            }
            if (slots.isEmpty())
                continue;
            int slot = slots.get(amon.getRandom().nextInt(slots.size()));
            if (slot < 0 || slot >= 36)
                continue;
            ItemStack stack = inv.getItem(slot);
            if (stack.isEmpty())
                continue;
            ItemStack stolen = stack.copy();
            boolean keepVictimCopy = stack.is(TMMItemTags.GUNS) || stack.is(Items.BOW);
            if (insertStolenItem(amon, stolen) && !keepVictimCopy) {
                inv.setItem(slot, ItemStack.EMPTY);
            }
        }
    }
    private boolean insertStolenItem(ServerPlayer amon, ItemStack stolen) {
        if (stolen == null || stolen.isEmpty()) { return false; }
        if (RoleUtils.insertStackInFreeSlot(amon, stolen)) { return true; }
        return insertIntoBundle(amon, stolen);
    }
    private boolean insertIntoBundle(ServerPlayer amon, ItemStack stack) {
        int maxSlots = Math.min(36, amon.getInventory().getContainerSize());
        for (int i = 0; i < maxSlots; i++) {
            ItemStack bundle = amon.getInventory().getItem(i);
            if (!bundle.is(Items.BUNDLE)) { continue; }
            BundleContents.Mutable contents = new BundleContents.Mutable(
                    bundle.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY));
            ItemStack attempt = stack.copy();
            int inserted = contents.tryInsert(attempt);
            if (inserted > 0 && attempt.isEmpty()) {
                bundle.set(DataComponents.BUNDLE_CONTENTS, contents.toImmutable());
                return true;
            }
        }
        return false;
    }
    private boolean isProtectedItem(ItemStack s) {
        return s.is(TMMItems.KEY) || s.is(TMMItems.IRON_DOOR_KEY) || s.is(TMMItems.LETTER)
                || s.is(ModItems.LETTER_ITEM) || s.is(ModItems.COURIER_MAIL) || s.is(ModItems.RECEIVED_MAIL) || isFoodOrDrink(s);
    }
    private boolean isFoodOrDrink(ItemStack s) {
        return s.get(DataComponents.FOOD) != null || s.getItem() instanceof CocktailItem || s.getItem() instanceof PotionItem
                || s.getItem() instanceof HoneyBottleItem || s.is(FOOD_DRINK_TAG) || s.is(SEItems.DRINKS);
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt("Seeds", seeds.size());
        tag.putInt("Matured", maturedHosts.size());
        net.minecraft.nbt.ListTag maturedList = new net.minecraft.nbt.ListTag();
        for (UUID u : maturedHosts) { maturedList.add(net.minecraft.nbt.StringTag.valueOf(u.toString())); }
        tag.put("MaturedHosts", maturedList);
        if (possessTarget != null)
            tag.putUUID("Possess", possessTarget);
        tag.putInt("UsurpCount", usurpCount);
        tag.putBoolean("HasUsurped", hasUsurped);
        tag.putInt("SeedCap", seedCap);
        tag.putInt("ControlCount", controlCount);
        tag.putBoolean("Finale", finalePhase);
        tag.putInt("FinaleTicks", finaleTicks);
        tag.putInt("Reserve", reserveLives);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider provider) {
        clientSeeds = tag.getInt("Seeds");
        clientMatured = tag.getInt("Matured");
        clientMaturedHosts.clear();
        net.minecraft.nbt.ListTag maturedList = tag.getList("MaturedHosts", net.minecraft.nbt.Tag.TAG_STRING);
        for (int i = 0; i < maturedList.size(); i++) {
            try {
                clientMaturedHosts.add(UUID.fromString(maturedList.getString(i)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        clientPossessTarget = tag.hasUUID("Possess") ? tag.getUUID("Possess") : null;
        usurpCount = tag.getInt("UsurpCount");
        hasUsurped = tag.getBoolean("HasUsurped");
        seedCap = tag.getInt("SeedCap");
        controlCount = tag.getInt("ControlCount");
        finalePhase = tag.getBoolean("Finale");
        finaleTicks = tag.getInt("FinaleTicks");
        reserveLives = tag.getInt("Reserve");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider provider) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider provider) {
    }
}
