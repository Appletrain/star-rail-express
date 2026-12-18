// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.monokuma;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.panda.PandaComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.MCItemsUtils;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class MonokumaPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<MonokumaPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            Noellesroles.id("monokuma"), MonokumaPlayerComponent.class, MonokumaPlayerComponent::new);
    public static final int FRENZY_DURATION = 35 * 20;
    public static final double AURA_RANGE = 6.0;
    public static final int AURA_COIN_INTERVAL = 5 * 20;
    public static final int AURA_COIN_AMOUNT = 8;
    public int kill_count = 0;
    private final Player player;
    public int phase = 0;
    public int frenzyTimer = 0;
    public int auraCoinTimer = 0;
    public boolean isMonokumaMarked = false;
    public int aoeChargeTimer = 0;
    public int dashAnimTimer = 0;
    public MonokumaPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    public void sync() { KEY.sync(this.player); }
    @Override public void init() {
        this.phase = 1;
        this.frenzyTimer = 0;
        this.auraCoinTimer = 0;
        this.aoeChargeTimer = 0;
        this.dashAnimTimer = 0;
        this.isMonokumaMarked = true;
        this.kill_count = 0;
        this.sync();
    }
    @Override public void clear() {
        if (this.phase >= 2) { stopFrenzy(); }
        player.removeEffect(ModEffects.INVINCIBLE);
        player.removeEffect(MobEffects.INVISIBILITY);
        player.removeEffect(ModEffects.NO_COLLIDE);
        player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        if (!player.level().isClientSide()) {
            MCItemsUtils.clearItem(player, ModItems.YINYANG_SWORD);
        }
        PandaComponent pandaComponent = PandaComponent.KEY.getNullable(player);
        if (pandaComponent != null) {
            pandaComponent.clear();
        }
        this.phase = 0;
        this.frenzyTimer = 0;
        this.auraCoinTimer = 0;
        this.aoeChargeTimer = 0;
        this.dashAnimTimer = 0;
        this.isMonokumaMarked = false;
        this.kill_count = 0;
        this.sync();
    }
    private void stopFrenzy() {
        if (!(player instanceof ServerPlayer sp))
            return;
        try {
            SREPlayerPsychoComponent psychoComp = SREPlayerPsychoComponent.KEY.get(sp);
            psychoComp.stopPsychoAndRefreshPsychoCount(true);
            psychoComp.sync();
        } catch (Exception e) { Noellesroles.LOGGER.error("停止黑白疯狂 BGM 失败", e); }
        for (ServerPlayer p : sp.serverLevel().players()) {
            if (p.hasEffect(ModEffects.MONOKUMA_FRENZY)) { p.removeEffect(ModEffects.MONOKUMA_FRENZY); }
        }
    }
    public void onHitTriggered() {
        if (phase != 1)
            return;
        if (!(player instanceof ServerPlayer sp))
            return;
        ServerLevel serverLevel = sp.serverLevel();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
        if (!gameWorld.isRunning() || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sp))
            return;
        phase = 2;
        frenzyTimer = FRENZY_DURATION;
        this.kill_count = 0;
        SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.get(player);
        armor.giveArmor();
        sp.addEffect(new MobEffectInstance(ModEffects.NO_COLLIDE, FRENZY_DURATION, 0, false, false, false));
        sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, FRENZY_DURATION, 0, false, false, false));
        MCItemsUtils.clearItem(player, TMMItems.REVOLVER);
        RoleUtils.giveOrDropItem(player, new net.minecraft.world.item.ItemStack(ModItems.YINYANG_SWORD));
        SREPlayerPsychoComponent psychoComp = SREPlayerPsychoComponent.KEY.get(sp);
        psychoComp.startPsycho();
        psychoComp.setPsychoTicks(FRENZY_DURATION);
        for (ServerPlayer p : serverLevel.players()) {
            if (GameUtils.isPlayerAliveAndSurvival(p)) {
                p.addEffect(new MobEffectInstance(ModEffects.MONOKUMA_FRENZY, FRENZY_DURATION + 20, 0, true, false, false));
            }
        }
        MutableComponent append = Component.translatable("message.noellesroles.monokuma.frenzy_start")
                .withStyle(ChatFormatting.GRAY).append(Component.translatable("message.noellesroles.monokuma.frenzy_triggered")
                        .withStyle(ChatFormatting.RED));
        org.agmas.noellesroles.packet.BroadcastMessageS2CPacket packet = new org.agmas.noellesroles.packet.BroadcastMessageS2CPacket(
                append);
        for (ServerPlayer p : serverLevel.players()) {
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, packet);
        }
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 1.0f, 1.0f);
        this.sync();
    }
    public void onKillPlayer() {
        if (phase == 2 && SREGameWorldComponent.KEY.get(player.level()).isRunning()
                && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
            kill_count++;
            if (kill_count >= Math.max(GameUtils.getAlivePlayerCount(player.level()) / 6, 3)) { transformToMonokuma(); }
        }
    }
    private void transformToMonokuma() {
        if (!(player instanceof ServerPlayer sp))
            return;
        kill_count = 0;
        var psychocca = SREPlayerPsychoComponent.KEY.get(this.player);
        psychocca.stopPsychoAndRefreshPsychoCount(true);
        psychocca.sync();
        phase = 3;
        frenzyTimer = 0;
        auraCoinTimer = 0;
        MCItemsUtils.clearItem(player, ModItems.YINYANG_SWORD);
        player.removeEffect(ModEffects.INVINCIBLE);
        player.removeEffect(ModEffects.NO_COLLIDE);
        player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        PandaComponent pandaComponent = PandaComponent.KEY.get(player);
        pandaComponent.isPanda = true;
        pandaComponent.sync();
        player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, -1, 0, true, false, false));
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            player.getInventory().setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
        }
        ServerLevel serverLevel = sp.serverLevel();
        MutableComponent append = Component.translatable("message.noellesroles.monokuma.transform_title")
                .withStyle(ChatFormatting.GRAY).append(Component.translatable("message.noellesroles.monokuma.transform_message")
                        .withStyle(ChatFormatting.BOLD, ChatFormatting.DARK_PURPLE));
        for (ServerPlayer p : serverLevel.players()) {
            org.agmas.noellesroles.packet.BroadcastMessageS2CPacket packet = new org.agmas.noellesroles.packet.BroadcastMessageS2CPacket(
                    append);
            net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, packet);
            if (p.hasEffect(ModEffects.MONOKUMA_FRENZY))
                p.removeEffect(ModEffects.MONOKUMA_FRENZY);
        }
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 1.0f, 0.5f);
        this.sync();
    }
    private void applyAuraEffects(ServerPlayer sp) {
        ServerLevel serverLevel = sp.serverLevel();
        auraCoinTimer++;
        if (auraCoinTimer >= AURA_COIN_INTERVAL) {
            auraCoinTimer = 0;
            for (ServerPlayer target : serverLevel.players()) {
                if (target == sp)
                    continue;
                if (!GameUtils.isPlayerAliveAndSurvival(target))
                    continue;
                if (sp.distanceTo(target) <= AURA_RANGE) {
                    SREPlayerShopComponent.KEY.get(target).award(AURA_COIN_AMOUNT, LedgerCategory.MODIFIER_EFFECT);
                    target.sendSystemMessage(Component.translatable("message.noellesroles.monokuma.aura_coin", AURA_COIN_AMOUNT)
                                    .withStyle(ChatFormatting.GOLD), true);
                }
            }
        }
        if (sp.level().getGameTime() % 100 == 0) {
            for (ServerPlayer target : serverLevel.players()) {
                if (target == sp)
                    continue;
                if (!GameUtils.isPlayerAliveAndSurvival(target))
                    continue;
                if (sp.distanceTo(target) <= AURA_RANGE) {
                    target.addEffect(new MobEffectInstance(ModEffects.INFINITE_STAMINA, 110, 0, true, false, false));
                }
            }
        }
    }
    @Override public void serverTick() {
        if (phase == 0)
            return;
        if (!(player instanceof ServerPlayer sp))
            return;
        var gameComponent = SREGameWorldComponent.KEY.get(player.level());
        if (phase >= 2 && !gameComponent.isRole(player, ModRoles.MONOKUMA)) {
            clear();
            return;
        }
        if (!gameComponent.isRunning())
            return;
        if (!GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)) {
            clear();
            return;
        }
        if (phase == 2) {
            frenzyTimer--;
            if (dashAnimTimer > 0) { dashAnimTimer--; }
            if (frenzyTimer <= 0) {
                GameUtils.forceKillPlayer(player, true, null, GameConstants.DeathReasons.BLACK_WHITE_TIMEOUT);
                clear();
                return;
            }
            if (aoeChargeTimer > 0) {
                YinYangSwordItem.spawnChargeParticles(sp, aoeChargeTimer);
                aoeChargeTimer--;
                this.sync();
                if (aoeChargeTimer <= 0) {
                    YinYangSwordItem.releaseAOE(sp);
                    aoeChargeTimer = 0;
                    this.sync();
                }
            }
            if (frenzyTimer % 200 == 0) { this.sync(); }
        }
        if (phase == 3) {
            applyAuraEffects(sp);
            if (!player.getMainHandItem().isEmpty()) {
                player.getInventory().setItem(player.getInventory().selected, net.minecraft.world.item.ItemStack.EMPTY);
            }
            if (!player.hasEffect(MobEffects.INVISIBILITY)) {
                player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, -1, 0, true, false, false));
            }
        }
    }
    @Override public void clientTick() {
    }
    @Override public void writeToNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("p", phase);
        tag.putInt("f", frenzyTimer);
        tag.putInt("a", aoeChargeTimer);
        tag.putInt("d", dashAnimTimer);
        tag.putBoolean("i", isMonokumaMarked);
    }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.phase = tag.contains("p") ? tag.getInt("p") : 0;
        this.frenzyTimer = tag.contains("f") ? tag.getInt("f") : 0;
        this.aoeChargeTimer = tag.contains("a") ? tag.getInt("a") : 0;
        this.dashAnimTimer = tag.contains("d") ? tag.getInt("d") : 0;
        this.isMonokumaMarked = tag.contains("i") && tag.getBoolean("i");
    }
}
