// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.blood_feudist;
import io.wifi.starrailexpress.game.ProductionBalance;
import io.wifi.starrailexpress.contract.match.RoleBalancePreset.Role;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.events.ModdedRoleAssigned;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.CommonTickingComponent;
public class BloodFeudistPlayerComponent implements RoleComponent, CommonTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<BloodFeudistPlayerComponent> KEY = ModComponents.BLOOD_FEUDIST;
    @Override public Player getPlayer() { return player; }
    private final Player player;
    private int accidentalKillCount = 0;
    private boolean gotSpeed1 = false;
    private boolean gotHaste2 = false;
    private boolean gotExtra150 = false;
    private boolean gotSpeed2 = false;
    private boolean gotImmunity = false;
    private boolean speedEnabled = false;
    private boolean hasteEnabled = false;
    public BloodFeudistPlayerComponent(Player player) { this.player = player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    private boolean hasAnyState() {
        return accidentalKillCount != 0 || gotSpeed1 || gotHaste2 || gotExtra150
                || gotSpeed2 || gotImmunity || speedEnabled || hasteEnabled;
    }
    private void removeManagedEffects() {
        player.removeEffect(MobEffects.MOVEMENT_SPEED);
        player.removeEffect(MobEffects.DIG_SPEED);
    }
    private void refreshEffect(Holder<MobEffect> effect, int amplifier) {
        MobEffectInstance current = player.getEffect(effect);
        if (current == null || current.getAmplifier() != amplifier || current.getDuration() <= 20) {
            player.addEffect(new MobEffectInstance(effect, 60, amplifier, false, false, true));
        }
    }
    @Override public void init() {
        this.accidentalKillCount = 0;
        this.gotSpeed1 = false;
        this.gotHaste2 = false;
        this.gotExtra150 = false;
        this.gotSpeed2 = false;
        this.gotImmunity = false;
        this.speedEnabled = false;
        this.hasteEnabled = false;
        if (!player.level().isClientSide()) {
            removeManagedEffects();
        }
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public void sync() { ModComponents.BLOOD_FEUDIST.sync(this.player); }
    @Override public void tick() {
        if (ProductionBalance.assigned(player, Role.BLOOD_FEUDIST)) return;
        if (player.level().isClientSide) { return; }
        var gwc = SREGameWorldComponent.KEY.get(this.player.level());
        if (!gwc.isRunning() || !gwc.isRole(player, ModRoles.BLOOD_FEUDIST)) {
            if (hasAnyState()) {
                clear();
            }
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            if (speedEnabled || hasteEnabled) {
                speedEnabled = false;
                hasteEnabled = false;
                removeManagedEffects();
                sync();
            }
            return;
        }
        if (gotSpeed2 && speedEnabled) {
            refreshEffect(MobEffects.MOVEMENT_SPEED, 1);
        } else if (gotSpeed1 && speedEnabled) {
            refreshEffect(MobEffects.MOVEMENT_SPEED, 0);
        }
        if (gotHaste2 && hasteEnabled) {
            refreshEffect(MobEffects.DIG_SPEED, 1);
        }
        if (gotImmunity) { clearNegativeEffects(); }
    }
    private void clearNegativeEffects() {
        player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        player.removeEffect(MobEffects.DIG_SLOWDOWN);
        player.removeEffect(MobEffects.CONFUSION);
        player.removeEffect(MobEffects.BLINDNESS);
        player.removeEffect(MobEffects.DARKNESS);
        player.removeEffect(MobEffects.UNLUCK);
        player.removeEffect(MobEffects.GLOWING);
    }
    public void onAccidentalKill() {
        if (ProductionBalance.assigned(player, Role.BLOOD_FEUDIST)) return;
        if (player.level().isClientSide())
            return;
        var gwc = SREGameWorldComponent.KEY.get(this.player.level());
        if (!gwc.isRunning() || !gwc.isRole(player, ModRoles.BLOOD_FEUDIST)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return;
        }
        accidentalKillCount++;
        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
        shop.award(100, LedgerCategory.KILL_BOUNTY);
        if (player instanceof ServerPlayer sp) {
            ConfigWorldComponent.onPlayerUsedSkill( sp);
            sp.sendSystemMessage(Component.translatable("message.noellesroles.blood_feudist.accidental_kill_bonus", 100)
                    .withStyle(net.minecraft.ChatFormatting.GOLD));
        }
        applyRewards();
        sync();
    }
    private void applyRewards() {
        if (accidentalKillCount >= 1 && !gotSpeed1) {
            gotSpeed1 = true;
            if (player instanceof ServerPlayer sp) {
                sp.sendSystemMessage(Component.translatable("message.noellesroles.blood_feudist.speed1")
                        .withStyle(net.minecraft.ChatFormatting.GREEN));
            }
        }
        if (accidentalKillCount >= 2 && !gotHaste2) {
            gotHaste2 = true;
            player.level().playSound(null, player.blockPosition(),
                    SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.MASTER, 3.0F, 1.0F);
            if (player instanceof ServerPlayer sp) {
                sp.sendSystemMessage(Component.translatable("message.noellesroles.blood_feudist.haste2")
                        .withStyle(net.minecraft.ChatFormatting.GREEN));
            }
        }
        if (accidentalKillCount >= 3 && !gotExtra150) {
            gotExtra150 = true;
            SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(player);
            shop.award(150, LedgerCategory.KILL_BOUNTY);
            if (player instanceof ServerPlayer sp) {
                sp.sendSystemMessage(Component.translatable("message.noellesroles.blood_feudist.extra150")
                        .withStyle(net.minecraft.ChatFormatting.GOLD));
            }
        }
        if (accidentalKillCount >= 4 && !gotSpeed2) {
            gotSpeed2 = true;
            player.level().playSound(null, player.blockPosition(),
                    SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.MASTER, 3.0F, 1.0F);
            if (player instanceof ServerPlayer sp) {
                sp.sendSystemMessage(Component.translatable("message.noellesroles.blood_feudist.speed2")
                        .withStyle(net.minecraft.ChatFormatting.GREEN));
            }
        }
        if (accidentalKillCount >= 5 && !gotImmunity) {
            gotImmunity = true;
            clearNegativeEffects();
            player.level().playSound(null, player.blockPosition(),
                    SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, SoundSource.MASTER, 3.0F, 1.0F);
            if (player instanceof ServerPlayer sp) {
                sp.sendSystemMessage(Component.translatable("message.noellesroles.blood_feudist.immunity")
                        .withStyle(net.minecraft.ChatFormatting.GREEN));
            }
        }
    }
    public static void registerEvents() {
        ModdedRoleAssigned.EVENT.register((player, role) -> {
            if (role != null && role.identifier().equals(ModRoles.BLOOD_FEUDIST_ID)) {
                BloodFeudistPlayerComponent comp = org.agmas.noellesroles.component.ModComponents.BLOOD_FEUDIST.get(player);
                if (comp.gotImmunity) { comp.clearNegativeEffects(); }
            }
        });
        ModdedRoleRemoved.EVENT.register((removedPlayer, oldRole) -> {
            if (removedPlayer != null && !removedPlayer.level().isClientSide()
                    && oldRole != null && oldRole.identifier().equals(ModRoles.BLOOD_FEUDIST_ID)) {
                BloodFeudistPlayerComponent comp = org.agmas.noellesroles.component.ModComponents.BLOOD_FEUDIST.getNullable(removedPlayer);
                if (comp != null && comp.hasAnyState()) { comp.clear(); }
            }
        });
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (victim != null && !victim.level().isClientSide()) {
                var gwc = SREGameWorldComponent.KEY.get(victim.level());
                if (gwc.isRole(victim, ModRoles.BLOOD_FEUDIST)) {
                    BloodFeudistPlayerComponent comp = org.agmas.noellesroles.component.ModComponents.BLOOD_FEUDIST.getNullable(victim);
                    if (comp != null && comp.hasAnyState()) { comp.clear(); }
                }
            }
        });
        OnGameEnd.EVENT.register((serverLevel, gameWorldComponent) -> {
            for (ServerPlayer sp : serverLevel.players()) {
                BloodFeudistPlayerComponent comp = org.agmas.noellesroles.component.ModComponents.BLOOD_FEUDIST.getNullable(sp);
                if (comp != null && comp.hasAnyState()) { comp.clear(); }
            }
        });
    }
    private io.wifi.starrailexpress.contract.match.RoleBalancePreset.Benefits benefits() {
        return ProductionBalance.assigned(player, Role.BLOOD_FEUDIST) ? ProductionBalance.preset().benefits(player) : null;
    }
    public int getAccidentalKillCount() {
        var state = benefits();
        return state == null ? accidentalKillCount : state.progress();
    }
    public boolean hasSpeed1() {
        var state = benefits();
        return state == null ? gotSpeed1 : state.progress() >= 1;
    }
    public boolean hasHaste2() {
        var state = benefits();
        return state == null ? gotHaste2 : state.progress() >= 2;
    }
    public boolean hasSpeed2() {
        var state = benefits();
        return state == null ? gotSpeed2 : state.progress() >= 4;
    }
    public boolean hasImmunity() {
        var state = benefits();
        return state == null ? gotImmunity : state.progress() >= 5;
    }
    public void toggleEffects() { tryToggleEffects(); }
    public boolean tryToggleEffects() {
        if (player.level().isClientSide())
            return false;
        var gwc = SREGameWorldComponent.KEY.get(this.player.level());
        if (!gwc.isRunning() || !gwc.isRole(player, ModRoles.BLOOD_FEUDIST)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            return false;
        }
        if (!gotSpeed1 && !gotSpeed2 && !gotHaste2) {
            if (player instanceof ServerPlayer sp) {
                sp.sendSystemMessage(Component.translatable("message.noellesroles.blood_feudist.no_effects")
                        .withStyle(net.minecraft.ChatFormatting.RED));
            }
            return false;
        }
        boolean anyEnabled = false;
        if ((gotSpeed1 || gotSpeed2) && speedEnabled) { anyEnabled = true; }
        if (gotHaste2 && hasteEnabled) { anyEnabled = true; }
        boolean newState = !anyEnabled;
        if (gotSpeed1 || gotSpeed2) { speedEnabled = newState; }
        if (gotHaste2) { hasteEnabled = newState; }
        if (!newState) {
            player.removeEffect(MobEffects.MOVEMENT_SPEED);
            player.removeEffect(MobEffects.DIG_SPEED);
        }
        sync();
        if (player instanceof ServerPlayer sp) {
            if (newState) {
                sp.sendSystemMessage(Component.translatable("message.noellesroles.blood_feudist.effects_enabled")
                        .withStyle(net.minecraft.ChatFormatting.GREEN));
            } else {
                sp.sendSystemMessage(Component.translatable("message.noellesroles.blood_feudist.effects_disabled")
                        .withStyle(net.minecraft.ChatFormatting.GRAY));
            }
        }
        return true;
    }
    public boolean isSpeedEnabled() {
        var state = benefits();
        return state == null ? speedEnabled : state.enabled() && state.progress() >= 1;
    }
    public boolean isHasteEnabled() {
        var state = benefits();
        return state == null ? hasteEnabled : state.enabled() && state.progress() >= 2;
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registryLookup) {
        tag.putInt("accidentalKillCount", this.accidentalKillCount);
        tag.putBoolean("gotSpeed1", this.gotSpeed1);
        tag.putBoolean("gotHaste2", this.gotHaste2);
        tag.putBoolean("gotExtra150", this.gotExtra150);
        tag.putBoolean("gotSpeed2", this.gotSpeed2);
        tag.putBoolean("gotImmunity", this.gotImmunity);
        tag.putBoolean("speedEnabled", this.speedEnabled);
        tag.putBoolean("hasteEnabled", this.hasteEnabled);
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registryLookup) {
        this.accidentalKillCount = tag.contains("accidentalKillCount") ? tag.getInt("accidentalKillCount") : 0;
        this.gotSpeed1 = tag.contains("gotSpeed1") && tag.getBoolean("gotSpeed1");
        this.gotHaste2 = tag.contains("gotHaste2") && tag.getBoolean("gotHaste2");
        this.gotExtra150 = tag.contains("gotExtra150") && tag.getBoolean("gotExtra150");
        this.gotSpeed2 = tag.contains("gotSpeed2") && tag.getBoolean("gotSpeed2");
        this.gotImmunity = tag.contains("gotImmunity") && tag.getBoolean("gotImmunity");
        this.speedEnabled = tag.contains("speedEnabled") && tag.getBoolean("speedEnabled");
        this.hasteEnabled = tag.contains("hasteEnabled") && tag.getBoolean("hasteEnabled");
    }
}
