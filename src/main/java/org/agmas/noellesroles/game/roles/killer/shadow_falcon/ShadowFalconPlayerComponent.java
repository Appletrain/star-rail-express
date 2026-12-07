// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.shadow_falcon;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
public class ShadowFalconPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<ShadowFalconPlayerComponent> KEY = ModComponents.SHADOW_FALCON;
    public static final int INITIAL_COOLDOWN = 1200;
    public static final int SKILL_DURATION = 400;
    public static final int SKILL_COOLDOWN = 4800;
    private static final double AIR_CHECK_DISTANCE = 0.1;
    private static final AtomicBoolean EVENTS_REGISTERED = new AtomicBoolean(false);
    static { registerEvents(); }
    public static void registerEvents() {
        if (!EVENTS_REGISTERED.compareAndSet(false, true)) { return; }
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            ShadowFalconPlayerComponent comp = KEY.getNullable(victim);
            if (comp != null) { comp.cleanupPredationOnExit(); }
        });
        ModdedRoleRemoved.EVENT.register((player, role) -> {
            if (RoleUtils.compareRole(role, ModRoles.SHADOW_FALCON)) {
                ShadowFalconPlayerComponent comp = KEY.getNullable(player);
                if (comp != null) { comp.cleanupPredationOnExit(); }
            }
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            ShadowFalconPlayerComponent comp = KEY.getNullable(handler.getPlayer());
            if (comp != null) { comp.cleanupPredationOnExit(); }
        });
    }
    private final Player player;
    public int cooldown = INITIAL_COOLDOWN;
    public int skillTicks = 0;
    public boolean isPredationActive = false;
    public int temporaryShield = 0;
    public boolean shieldBroken = false;
    private boolean wasInAir = false;
    public ShadowFalconPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        cleanupPredationEffectsAndFlight();
        this.cooldown = INITIAL_COOLDOWN;
        this.skillTicks = 0;
        this.isPredationActive = false;
        this.temporaryShield = 0;
        this.shieldBroken = false;
        this.wasInAir = false;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    private void revokeFlightSafely() {
        if (player instanceof ServerPlayer serverPlayer
                && !serverPlayer.isCreative()
                && !serverPlayer.isSpectator()) {
            boolean changed = false;
            if (serverPlayer.getAbilities().mayfly) {
                serverPlayer.getAbilities().mayfly = false;
                changed = true;
            }
            if (serverPlayer.getAbilities().flying) {
                serverPlayer.getAbilities().flying = false;
                changed = true;
            }
            if (changed) { serverPlayer.onUpdateAbilities(); }
        }
    }
    private void removeOwnShieldLayer() {
        if (temporaryShield > 0) {
            temporaryShield = 0;
            SREArmorPlayerComponent armorComp = SREArmorPlayerComponent.KEY.getNullable(player);
            if (armorComp != null && armorComp.getArmor() > 0) { armorComp.removeArmor(); }
        }
    }
    private void cleanupPredationEffectsAndFlight() {
        if (player.level().isClientSide()) { return; }
        if (isPredationActive || skillTicks > 0 || player.hasEffect(MobEffects.WEAKNESS)) {
            player.removeEffect(MobEffects.WEAKNESS);
        }
        revokeFlightSafely();
        removeOwnShieldLayer();
    }
    public void cleanupPredationOnExit() {
        boolean hadState = isPredationActive || skillTicks > 0 || temporaryShield > 0 || shieldBroken;
        cleanupPredationEffectsAndFlight();
        this.isPredationActive = false;
        this.skillTicks = 0;
        this.temporaryShield = 0;
        this.shieldBroken = false;
        this.wasInAir = false;
        if (hadState) { this.sync(); }
    }
    public boolean canUseAbility() { return cooldown <= 0 && !isPredationActive; }
    public boolean useAbility() {
        if (!canUseAbility()) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRole(player, ModRoles.SHADOW_FALCON)) { return false; }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
        if (player instanceof ServerPlayer serverPlayer) {
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, SKILL_DURATION, 0, false, false, false));
            serverPlayer.getAbilities().mayfly = true;
            serverPlayer.getAbilities().flying = true;
            serverPlayer.onUpdateAbilities();
        }
        this.isPredationActive = true;
        this.skillTicks = SKILL_DURATION;
        this.temporaryShield = 0;
        this.shieldBroken = false;
        this.cooldown = SKILL_COOLDOWN;
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.shadow_falcon.predation_activated"),
                    true);
        }
        this.sync();
        return true;
    }
    public boolean removeJetpack() {
        if (!GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.SHADOW_FALCON)) {
            return false;
        }
        boolean removedSomething = false;
        MutableComponent removedMessage = null;
        ItemStack chestplate = player.getInventory().getArmor(2);
        if (chestplate.is(ModItems.JETPACK)) {
            ItemStack jetpack = chestplate.copy();
            player.getInventory().armor.set(2, ItemStack.EMPTY);
            if (!player.getInventory().add(jetpack)) {
                player.getInventory().armor.set(2, jetpack);
                if (player instanceof ServerPlayer serverPlayer) {
                    serverPlayer.displayClientMessage(
                            Component.translatable("message.noellesroles.shadow_falcon.inventory_full"), true);
                }
                return false;
            }
            removedSomething = true;
            removedMessage = Component.translatable("message.noellesroles.shadow_falcon.jetpack_removed");
        }
        ItemStack currentChest = player.getInventory().getArmor(2);
        if (currentChest.is(net.minecraft.world.item.Items.ELYTRA)) {
            ItemStack elytra = currentChest.copy();
            player.getInventory().armor.set(2, ItemStack.EMPTY);
            if (!player.getInventory().add(elytra)) {
                player.getInventory().armor.set(2, elytra);
                if (player instanceof ServerPlayer serverPlayer) {
                    serverPlayer.displayClientMessage(
                            Component.translatable("message.noellesroles.shadow_falcon.inventory_full"), true);
                }
                return false;
            }
            MutableComponent elytraComponent = Component.translatable("message.noellesroles.shadow_falcon.elytra_removed");
            removedMessage = removedMessage == null ? elytraComponent
                    : removedMessage.append(", ").append(elytraComponent);
            removedSomething = true;
        }
        if (!removedSomething || removedMessage == null) {
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.shadow_falcon.no_jetpack"), true);
            }
            return false;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(removedMessage, true);
        }
        this.sync();
        return true;
    }
    @SuppressWarnings("deprecation")
    public boolean isInAir() {
        double feetY = player.getY();
        double checkY = feetY - AIR_CHECK_DISTANCE;
        int x = (int) Math.floor(player.getX());
        int z = (int) Math.floor(player.getZ());
        var level = player.level();
        var blockPos = new net.minecraft.core.BlockPos(x, (int) Math.floor(checkY), z);
        var blockState = level.getBlockState(blockPos);
        return !blockState.isSolid() || blockState.isAir();
    }
    public void giveTemporaryShield() {
        if (isPredationActive && skillTicks > 0 && temporaryShield == 0 && !shieldBroken) {
            temporaryShield = 1;
            SREArmorPlayerComponent armorComp = SREArmorPlayerComponent.KEY.get(player);
            armorComp.addArmor(1);
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.shadow_falcon.shield_gained"),
                        true);
            }
            this.sync();
        }
    }
    public void onShieldBroken(boolean landed) {
        if (temporaryShield > 0) {
            shieldBroken = true;
            if (landed) {
                removeOwnShieldLayer();
                if (player instanceof ServerPlayer serverPlayer) {
                    serverPlayer.displayClientMessage(
                            Component.translatable("message.noellesroles.shadow_falcon.shield_lost_landed"), true);
                }
            } else {
                temporaryShield = 0;
            }
            this.sync();
        }
    }
    public void onShieldBroken() { onShieldBroken(false); }
    public float getCooldownSeconds() { return cooldown / 20.0f; }
    public float getSkillSeconds() { return skillTicks / 20.0f; }
    public void sync() { ModComponents.SHADOW_FALCON.sync(this.player); }
    @Override public void serverTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(player, ModRoles.SHADOW_FALCON)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            cleanupPredationOnExit();
            return;
        }
        if (this.cooldown > 0) {
            this.cooldown--;
            if (this.cooldown % 200 == 0 || this.cooldown == 0) { this.sync(); }
        }
        if (this.skillTicks > 0) {
            this.skillTicks--;
            boolean currentlyInAir = isInAir();
            if (wasInAir && !currentlyInAir && temporaryShield > 0) { onShieldBroken(true); }
            if (currentlyInAir && temporaryShield == 0 && !shieldBroken) { giveTemporaryShield(); }
            wasInAir = currentlyInAir;
            if (this.skillTicks <= 0) { endPredation(); }
        } else { wasInAir = isInAir(); }
    }
    private void endPredation() {
        this.isPredationActive = false;
        player.removeEffect(MobEffects.WEAKNESS);
        revokeFlightSafely();
        boolean hadShield = temporaryShield > 0 && !shieldBroken;
        if (hadShield) { removeOwnShieldLayer(); }
        if (player instanceof ServerPlayer serverPlayer) {
            if (hadShield) {
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.shadow_falcon.predation_ended"),
                        true);
            } else {
                serverPlayer.displayClientMessage(
                        Component.translatable("message.noellesroles.shadow_falcon.predation_ended_shield_broken"), true);
            }
        }
        this.shieldBroken = false;
        this.sync();
    }
    public static void onDeathGiveJetpacks(Player deadPlayer) {
        if (!(deadPlayer instanceof ServerPlayer))
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(deadPlayer.level());
        if (gameWorld == null || !gameWorld.isRunning())
            return;
        if (!gameWorld.isRole(deadPlayer, ModRoles.SHADOW_FALCON))
            return;
        List<ServerPlayer> killerPlayers = new ArrayList<>();
        for (Player p : deadPlayer.level().players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p))
                continue;
            if (p == deadPlayer)
                continue;
            if (!(p instanceof ServerPlayer))
                continue;
            SREGameWorldComponent pGameWorld = SREGameWorldComponent.KEY.get(p.level());
            if (pGameWorld != null) {
                var role = pGameWorld.getRole(p);
                if (role != null && !role.isInnocent() && role.canUseKiller()) { killerPlayers.add((ServerPlayer) p); }
            }
        }
        for (ServerPlayer killer : killerPlayers) {
            var jetpackStack = ModItems.JETPACK.getDefaultInstance();
            RoleUtils.giveOrDropItem(killer, jetpackStack);
            killer.displayClientMessage(
                    Component.translatable("message.noellesroles.shadow_falcon.jetpack_gifted", deadPlayer.getName())
                            .withStyle(net.minecraft.ChatFormatting.GOLD), true);
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("cooldown", this.cooldown);
        tag.putInt("skillTicks", this.skillTicks);
        tag.putBoolean("isPredationActive", this.isPredationActive);
        tag.putInt("temporaryShield", this.temporaryShield);
        tag.putBoolean("shieldBroken", this.shieldBroken);
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.cooldown = tag.contains("cooldown") ? tag.getInt("cooldown") : INITIAL_COOLDOWN;
        this.skillTicks = tag.contains("skillTicks") ? tag.getInt("skillTicks") : 0;
        this.isPredationActive = tag.contains("isPredationActive") && tag.getBoolean("isPredationActive");
        this.temporaryShield = tag.contains("temporaryShield") ? tag.getInt("temporaryShield") : 0;
        this.shieldBroken = tag.contains("shieldBroken") && tag.getBoolean("shieldBroken");
    }
    @Override public void clientTick() {
        if (this.cooldown > 1) { this.cooldown--; }
        if (this.skillTicks > 0) { this.skillTicks--; }
    }
}
