// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.diviner;
import java.util.LinkedHashMap;
import java.util.Map;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.SRENetworkMessageUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.content.item.CrystalBallItem;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
public class DivinerPlayerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<DivinerPlayerComponent> KEY = ModComponents.DIVINER;
    private static final int CHANNEL_TICKS = 10 * 20;
    private static final double MOVE_THRESHOLD = 0.15;
    private static final int KILLER_GLOW_TICKS = 1 * 20;
    private static final float BREAK_CHANCE = 0.5f;
    private static final double REVEAL_RANGE = 15.0;
    private static final int REVEAL_CHECK_INTERVAL = 20;
    private final Player player;
    private final Set<UUID> divinedCorpses = new HashSet<>();
    private boolean gaveItem = false;
    private boolean isChanneling = false;
    private int channelTicks = 0;
    private Vec3 channelStartPos;
    private UUID channelBodyId;
    private record PendingClue(UUID killer, String victim) {}
    private final Map<UUID, PendingClue> pendingClues = new LinkedHashMap<>();
    public DivinerPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer p) { return p == this.player; }
    @Override public void init() {
        this.divinedCorpses.clear();
        this.gaveItem = false;
        cancelChannel();
        pendingClues.clear();
        revealCheckTimer = 0;
        sync();
    }
    @Override public void clear() { init(); }
    public void sync() { KEY.sync(this.player); }
    public boolean startChannel(ServerPlayer sp, Entity target) {
        if (sp == null || !GameUtils.isPlayerAliveAndSurvival(sp)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.DIVINER)) { return false; }
        NoellesRolesConfig cfg = NoellesRolesConfig.HANDLER.instance();
        if (sp.getCooldowns().isOnCooldown(ModItems.CRYSTAL_BALL)) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.diviner.cooldown",
                    (getCooldownSec(sp) + 1)).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (isChanneling) { return false; }
        if (!hasCrystalBall(sp)) { return false; }
        if (target instanceof ServerPlayer tp) {
            if (tp.level() != sp.level()) { return false; }
            if (gameWorld.isRole(tp, ModRoles.INSANE_KILLER) && InsaneKillerPlayerComponent.KEY.get(tp).isActive) {
                GameUtils.killPlayer(tp, true, tp, GameConstants.DeathReasons.KNIFE, true);
                setCooldown(sp, cfg);
                playCompleteFx(sp);
                sp.displayClientMessage(Component.translatable("message.noellesroles.diviner.insane_killer")
                        .withStyle(ChatFormatting.DARK_RED), false);
                SRENetworkMessageUtils.sendTitleTime(sp, 8, 60, 20);
                SRENetworkMessageUtils.sendTitle(sp, Component.translatable("message.noellesroles.diviner.insane_killer.title")
                                .withStyle(ChatFormatting.DARK_RED));
                breakCrystalBall(sp);
                return true;
            }
            sp.displayClientMessage(Component.translatable("message.noellesroles.diviner.not_corpse")
                    .withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        if (target instanceof PlayerBodyEntity body && body.level() == sp.level()) {
            if (org.agmas.noellesroles.content.entity.DoomedSinnerBodyEntity.isDoomedSinnerBody(body)) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.diviner.not_corpse")
                        .withStyle(ChatFormatting.GRAY), true);
                return false;
            }
            UUID bodyId = body.getUUID();
            if (divinedCorpses.contains(bodyId)) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.diviner.already")
                        .withStyle(ChatFormatting.GRAY), true);
                return false;
            }
            this.isChanneling = true;
            this.channelTicks = 0;
            this.channelStartPos = sp.position();
            this.channelBodyId = bodyId;
            playChannelStartFx(sp);
            sp.displayClientMessage(Component.translatable("message.noellesroles.diviner.channel_start")
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            return true;
        }
        sp.displayClientMessage(Component.translatable("message.noellesroles.diviner.no_corpse")
                .withStyle(ChatFormatting.GRAY), true);
        return false;
    }
    private void tickChannel(ServerPlayer sp, NoellesRolesConfig cfg) {
        if (!isChanneling) return;
        if (!hasCrystalBall(sp)) {
            cancelChannel();
            sp.displayClientMessage(Component.translatable("message.noellesroles.diviner.corpse_gone")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        double moved = sp.position().distanceTo(channelStartPos);
        if (moved > MOVE_THRESHOLD) {
            cancelChannel();
            sp.displayClientMessage(Component.translatable("message.noellesroles.diviner.channel_moved")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        channelTicks++;
        if (channelTicks % 40 == 0) { playChannelTickFx(sp); }
        if (channelTicks >= CHANNEL_TICKS) { completeDivination(sp, cfg); }
    }
    private void completeDivination(ServerPlayer sp, NoellesRolesConfig cfg) {
        isChanneling = false;
        Entity target = findBodyById(sp, channelBodyId);
        if (!(target instanceof PlayerBodyEntity body)) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.diviner.corpse_gone")
                    .withStyle(ChatFormatting.RED), true);
            channelBodyId = null;
            return;
        }
        divinedCorpses.add(channelBodyId);
        setCooldown(sp, cfg);
        playCompleteFx(sp);
        UUID killerUuid = body.getKillerUuid();
        int deathSeconds = body.tickCount / 20;
        Component deadName = resolveDeadName(sp, body);
        MutableComponent deathTimeMsg = Component.translatable("message.noellesroles.diviner.death_time",
                deadName, formatTime(deathSeconds));
        int clueType = sp.level().random.nextInt(3);
        switch (clueType) {
            case 0 -> revealClueA(sp, body, killerUuid, deathTimeMsg);
            case 1 -> revealClueB(sp, body, killerUuid, deathTimeMsg);
            case 2 -> revealClueC(sp, body, killerUuid, deathTimeMsg);
        }
        breakCrystalBall(sp);
        channelBodyId = null;
    }
    private void revealClueA(ServerPlayer sp, PlayerBodyEntity body, UUID killerUuid, MutableComponent deathTimeMsg) {
        sp.displayClientMessage(deathTimeMsg, false);
        boolean killerAlive;
        if (killerUuid != null && sp.getServer() != null) {
            ServerPlayer killer = sp.getServer().getPlayerList().getPlayer(killerUuid);
            killerAlive = (killer != null && killer.level() == sp.level()
                    && GameUtils.isPlayerAliveAndSurvival(killer));
        } else { killerAlive = false; }
        if (killerAlive) pendingClues.putIfAbsent(body.getUUID(),
                new PendingClue(killerUuid, resolveDeadName(sp, body).getString()));
        MutableComponent aliveMsg = killerAlive
                ? Component.translatable("message.noellesroles.diviner.killer_alive").withStyle(ChatFormatting.GREEN)
                : Component.translatable("message.noellesroles.diviner.killer_dead").withStyle(ChatFormatting.GRAY);
        MutableComponent nameMsg = Component.translatable("message.noellesroles.diviner.killer_name_hidden")
                .withStyle(ChatFormatting.GOLD);
        sp.displayClientMessage(Component.translatable("message.noellesroles.diviner.clue_a",
                aliveMsg, nameMsg).withStyle(ChatFormatting.DARK_PURPLE), false);
        SRENetworkMessageUtils.sendTitleTime(sp, 8, 70, 20);
        SRENetworkMessageUtils.sendTitle(sp, Component.translatable("message.noellesroles.diviner.clue_a_title")
                .withStyle(ChatFormatting.DARK_PURPLE));
        SRENetworkMessageUtils.sendSubtitle(sp, aliveMsg);
    }
    private void revealClueB(ServerPlayer sp, PlayerBodyEntity body, UUID killerUuid, MutableComponent deathTimeMsg) {
        sp.displayClientMessage(deathTimeMsg, false);
        Component killerRole;
        if (killerUuid != null && sp.getServer() != null) {
            ServerPlayer killer = sp.getServer().getPlayerList().getPlayer(killerUuid);
            if (killer != null && killer.level() == sp.level()) {
                SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(sp.level());
                SRERole role = gw != null ? gw.getRole(killer) : null;
                killerRole = role != null
                        ? RoleUtils.getRoleName(role.identifier())
                        : Component.translatable("message.noellesroles.diviner.unknown");
            } else { killerRole = Component.translatable("message.noellesroles.diviner.unknown"); }
        } else { killerRole = Component.translatable("message.noellesroles.diviner.no_killer"); }
        sp.displayClientMessage(Component.translatable("message.noellesroles.diviner.clue_b",
                killerRole).withStyle(ChatFormatting.RED), false);
        SRENetworkMessageUtils.sendTitleTime(sp, 8, 70, 20);
        SRENetworkMessageUtils.sendTitle(sp, Component.translatable("message.noellesroles.diviner.clue_b_title")
                .withStyle(ChatFormatting.RED));
        SRENetworkMessageUtils.sendSubtitle(sp, killerRole);
    }
    private void revealClueC(ServerPlayer sp, PlayerBodyEntity body, UUID killerUuid, MutableComponent deathTimeMsg) {
        sp.displayClientMessage(deathTimeMsg, false);
        if (killerUuid != null && sp.getServer() != null) {
            ServerPlayer killer = sp.getServer().getPlayerList().getPlayer(killerUuid);
            if (killer != null && killer.level() == sp.level() && GameUtils.isPlayerAliveAndSurvival(killer)) {
                killer.addEffect(new MobEffectInstance(MobEffects.GLOWING, KILLER_GLOW_TICKS, 0, false, false, true));
                sp.displayClientMessage(Component.translatable("message.noellesroles.diviner.clue_c")
                        .withStyle(ChatFormatting.GOLD), false);
                SRENetworkMessageUtils.sendTitleTime(sp, 8, 40, 20);
                SRENetworkMessageUtils.sendTitle(sp, Component.translatable("message.noellesroles.diviner.clue_c_title")
                        .withStyle(ChatFormatting.GOLD));
            } else {
                sp.displayClientMessage(Component.translatable("message.noellesroles.diviner.clue_c_gone")
                        .withStyle(ChatFormatting.GRAY), false);
                SRENetworkMessageUtils.sendTitleTime(sp, 8, 40, 20);
                SRENetworkMessageUtils.sendTitle(sp, Component.translatable("message.noellesroles.diviner.clue_c_title")
                        .withStyle(ChatFormatting.GOLD));
                SRENetworkMessageUtils.sendSubtitle(sp, Component.translatable("message.noellesroles.diviner.clue_c_gone")
                                .withStyle(ChatFormatting.GRAY));
            }
        } else {
            sp.displayClientMessage(Component.translatable("message.noellesroles.diviner.clue_c_gone")
                    .withStyle(ChatFormatting.GRAY), false);
            SRENetworkMessageUtils.sendTitleTime(sp, 8, 40, 20);
            SRENetworkMessageUtils.sendTitle(sp, Component.translatable("message.noellesroles.diviner.clue_c_title")
                    .withStyle(ChatFormatting.GOLD));
        }
    }
    private int revealCheckTimer = 0;
    private void tickReveal(ServerPlayer sp) {
        if (pendingClues.isEmpty() || ++revealCheckTimer < REVEAL_CHECK_INTERVAL) return;
        revealCheckTimer = 0;
        var it = pendingClues.values().iterator();
        while (it.hasNext()) {
            PendingClue clue = it.next();
            var killer = sp.serverLevel().getPlayerByUUID(clue.killer());
            boolean alive = killer != null && GameUtils.isPlayerAliveAndSurvival(killer);
            if (alive && sp.distanceToSqr(killer) > REVEAL_RANGE * REVEAL_RANGE) continue;
            it.remove();
            Component result = alive
                    ? Component.translatable("message.noellesroles.diviner.killer_revealed", killer.getDisplayName())
                    : Component.translatable("message.noellesroles.diviner.killer_revealed_dead");
            sp.displayClientMessage(Component.translatable("message.noellesroles.diviner.case", clue.victim(), result)
                    .withStyle(alive ? ChatFormatting.GOLD : ChatFormatting.GRAY), false);
            if (alive) {
                SRENetworkMessageUtils.sendTitleTime(sp, 8, 40, 20);
                SRENetworkMessageUtils.sendTitle(sp, killer.getDisplayName());
            }
        }
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) return;
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(sp.level());
        if (gw == null || !gw.isRunning() || !gw.isRole(sp, ModRoles.DIVINER)
                || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            if (isChanneling) { cancelChannel(); }
            return;
        }
        if (!gaveItem) {
            RoleUtils.giveOrDropItem(sp, ModItems.CRYSTAL_BALL.getDefaultInstance());
            gaveItem = true;
            NoellesRolesConfig cfg = NoellesRolesConfig.HANDLER.instance();
            sp.displayClientMessage(Component.translatable("message.noellesroles.diviner.intro",
                    cfg.divinerCooldown, cfg.divinerCrystalBallPrice), false);
        }
        tickChannel(sp, NoellesRolesConfig.HANDLER.instance());
        tickReveal(sp);
    }
    private void cancelChannel() {
        this.isChanneling = false;
        this.channelTicks = 0;
        this.channelStartPos = null;
        this.channelBodyId = null;
    }
    private Entity findBodyById(ServerPlayer sp, UUID bodyId) {
        if (bodyId != null && sp.level() instanceof ServerLevel sl) { return sl.getEntity(bodyId); }
        return null;
    }
    private boolean hasCrystalBall(ServerPlayer sp) {
        if (sp.getMainHandItem().is(ModItems.CRYSTAL_BALL) || sp.getOffhandItem().is(ModItems.CRYSTAL_BALL)) {
            return true;
        }
        for (ItemStack stack : sp.getInventory().items) {
            if (stack.is(ModItems.CRYSTAL_BALL)) { return true; }
        }
        return false;
    }
    private void breakCrystalBall(ServerPlayer sp) {
        if (sp.level().random.nextFloat() < BREAK_CHANCE) {
            ItemStack toConsume = ItemStack.EMPTY;
            if (sp.getMainHandItem().is(ModItems.CRYSTAL_BALL)) {
                toConsume = sp.getMainHandItem();
            } else if (sp.getOffhandItem().is(ModItems.CRYSTAL_BALL)) {
                toConsume = sp.getOffhandItem();
            } else {
                for (ItemStack stack : sp.getInventory().items) {
                    if (stack.is(ModItems.CRYSTAL_BALL)) {
                        toConsume = stack;
                        break;
                    }
                }
            }
            if (!toConsume.isEmpty()) {
                toConsume.shrink(1);
                sp.displayClientMessage(Component.translatable("message.noellesroles.diviner.break")
                        .withStyle(ChatFormatting.GRAY), true);
            }
        }
    }
    private void setCooldown(ServerPlayer sp, NoellesRolesConfig cfg) {
        sp.getCooldowns().addCooldown(ModItems.CRYSTAL_BALL, GameConstants.getInTicks(0, cfg.divinerCooldown));
    }
    private int getCooldownSec(ServerPlayer sp) {
        ItemCooldowns cooldowns = sp.getCooldowns();
        ItemCooldowns.CooldownInstance cd = cooldowns.cooldowns.get(ModItems.CRYSTAL_BALL);
        if (cd == null) return 0;
        return Math.max(0, (cd.endTime - cooldowns.tickCount + 19) / 20);
    }
    private Component resolveDeadName(ServerPlayer sp, PlayerBodyEntity body) {
        UUID id = body.getPlayerUuid();
        if (id != null && sp.getServer() != null) {
            ServerPlayer dead = sp.getServer().getPlayerList().getPlayer(id);
            if (dead != null) return dead.getDisplayName();
        }
        if (body.getCustomName() != null) return body.getCustomName();
        return Component.translatable("message.noellesroles.diviner.unknown");
    }
    private Component formatTime(int totalSeconds) {
        int mins = totalSeconds / 60;
        int secs = totalSeconds % 60;
        if (mins > 0) {
            return Component.translatable("message.noellesroles.diviner.time_minutes_seconds", mins, secs);
        }
        return Component.translatable("message.noellesroles.diviner.time_seconds", secs);
    }
    private void playChannelStartFx(ServerPlayer sp) {
        if (sp.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, sp.getX(), sp.getY() + 1.5, sp.getZ(), 8, 0.3, 0.3, 0.3, 0.02);
            sl.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.8f, 0.9f);
        }
    }
    private void playChannelTickFx(ServerPlayer sp) {
        if (sp.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.ENCHANT, sp.getX(), sp.getY() + 1.5, sp.getZ(), 12, 0.3, 0.6, 0.3, 0.1);
        }
    }
    private void playCompleteFx(ServerPlayer sp) {
        if (sp.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.ENCHANT, sp.getX(), sp.getY() + 1.2, sp.getZ(), 24, 0.4, 0.6, 0.4, 0.2);
            sl.playSound(null, sp.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.4f);
        }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        var entries = new net.minecraft.nbt.ListTag();
        pendingClues.forEach((body, clue) -> {
            CompoundTag row = new CompoundTag();
            row.putUUID("Body", body);
            row.putUUID("Killer", clue.killer());
            row.putString("Victim", clue.victim());
            entries.add(row);
        });
        tag.put("PendingClues", entries);
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        pendingClues.clear();
        var entries = tag.getList("PendingClues", 10);
        for (int i = 0; i < entries.size(); i++) {
            var row = entries.getCompound(i);
            if (row.hasUUID("Body") && row.hasUUID("Killer")) {
                pendingClues.put(row.getUUID("Body"), new PendingClue(row.getUUID("Killer"), row.getString("Victim")));
            }
        }
        if (tag.hasUUID("pendingRevealKiller") && !tag.getBoolean("killerRevealed")) {
            var id = tag.getUUID("pendingRevealKiller");
            pendingClues.putIfAbsent(id, new PendingClue(id, "?"));
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
