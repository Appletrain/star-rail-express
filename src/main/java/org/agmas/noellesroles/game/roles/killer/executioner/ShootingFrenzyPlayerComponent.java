// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.executioner;
import io.wifi.starrailexpress.game.ProductionBalance;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.event.AllowShootRevolverDrop;
import io.wifi.starrailexpress.event.OnRevolverUsed;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import io.wifi.starrailexpress.network.TriggerStatusBarPayload;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class ShootingFrenzyPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<ShootingFrenzyPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "shooting_frenzy"), ShootingFrenzyPlayerComponent.class, ShootingFrenzyPlayerComponent::new);
    private static final String FRENZY_GUN_TAG = "sre_frenzy_temp_gun";
    private final Player player;
    public boolean inFrenzy = false;
    private ItemStack savedMainhandItem = ItemStack.EMPTY;
    private int savedMainhandSlot = -1;
    public ShootingFrenzyPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    @Override public void init() {
        this.inFrenzy = false;
        this.savedMainhandItem = ItemStack.EMPTY;
        this.savedMainhandSlot = -1;
        this.sync();
    }
    @Override public void clear() {
        if (this.inFrenzy) {
            stopFrenzy();
        } else {
            cleanupFrenzyItems();
        }
        this.init();
    }
    public void sync() { KEY.sync(this.player); }
    private static ItemStack createTaggedFrenzyGun() {
        ItemStack stack = new ItemStack(TMMItems.REVOLVER);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putBoolean(FRENZY_GUN_TAG, true));
        return stack;
    }
    private static boolean isTaggedFrenzyGun(ItemStack stack) {
        if (stack == null || stack.isEmpty())
            return false;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getBoolean(FRENZY_GUN_TAG);
    }
    /** Transfer the pre-frenzy item exactly once, including its restoration slot. */
    public ItemStack takeSavedMainhand() {
        ItemStack result = savedMainhandItem;
        savedMainhandItem = ItemStack.EMPTY;
        savedMainhandSlot = -1;
        return result;
    }
    private void cleanupFrenzyItems() {
        if (player == null || player.level().isClientSide())
            return;
        var preset = ProductionBalance.preset();
        if (preset != null && preset.hasFrenzyEquipment(player)) {
            takeSavedMainhand();
            preset.clearFrenzyEquipment(player);
            return;
        }
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (isTaggedFrenzyGun(inv.getItem(i))) {
                inv.setItem(i, ItemStack.EMPTY);
            }
        }
        if (player.containerMenu != null && isTaggedFrenzyGun(player.containerMenu.getCarried())) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
        }
        if (!savedMainhandItem.isEmpty()) {
            if (savedMainhandSlot >= 0 && savedMainhandSlot < 9 && inv.getItem(savedMainhandSlot).isEmpty()) {
                inv.setItem(savedMainhandSlot, savedMainhandItem.copy());
            } else if (GameUtils.isPlayerAliveAndSurvival(player)) {
                RoleUtils.giveOrDropItem(player, savedMainhandItem);
            }
            savedMainhandItem = ItemStack.EMPTY;
            savedMainhandSlot = -1;
        }
    }
    public boolean startFrenzy() {
        var preset = ProductionBalance.preset();
        if (preset != null && player != null && preset.obsoletePsycho(player)) preset.psychoStopped(player);
        if (player == null || player.level().isClientSide() || !GameUtils.isPlayerAliveAndSurvival(player))
            return false;
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                || !gameWorldComponent.isRole(player, ModRoles.EXECUTIONER)) {
            return false;
        }
        if (inFrenzy)
            return false;
        SREPlayerPsychoComponent psychoComponent = SREPlayerPsychoComponent.KEY.get(player);
        if (psychoComponent.getPsychoTicks() > 0) { return false; }
        this.savedMainhandItem = ItemStack.EMPTY;
        this.savedMainhandSlot = -1;
        if (!player.getMainHandItem().is(TMMItemTags.GUNS)) {
            this.savedMainhandItem = player.getMainHandItem().copy();
            this.savedMainhandSlot = player.getInventory().selected;
            player.setItemInHand(InteractionHand.MAIN_HAND, createTaggedFrenzyGun());
        }
        psychoComponent.setPsychoTicks(GameConstants.getPsychoTimer());
        psychoComponent.setArmour(1);
        psychoComponent.type = 1;
        psychoComponent.sync();
        gameWorldComponent.setPsychosActive(gameWorldComponent.getPsychosActive() + 1);
        SREPlayerShopComponent.addGlobalPsychoCooldown(player);
        SRE.REPLAY_MANAGER.recordSkillUsed(player.getUUID(), BuiltInRegistries.ITEM.getKey(TMMItems.PSYCHO_MODE));
        if (player instanceof ServerPlayer serverPlayer) {
            ServerPlayNetworking.send(serverPlayer, new TriggerStatusBarPayload("Psycho"));
        }
        this.inFrenzy = true;
        if (preset != null && player instanceof ServerPlayer owner && ProductionBalance.frenzy(owner)) {
            preset.psychoStarted(owner);
            preset.equipFrenzy(owner);
        }
        this.sync();
        player.level().playSound(null, player.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.0F, 1.5F);
        if (player.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 1, player.getZ(),
                    30, 0.5, 1.0, 0.5, 0.1);
            serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, player.getX(), player.getY() + 1, player.getZ(),
                    20, 0.5, 1.0, 0.5, 0.05);
        }
        return true;
    }
    public void stopFrenzy() {
        if (!inFrenzy)
            return;
        this.inFrenzy = false;
        cleanupFrenzyItems();
        SREPlayerPsychoComponent psychoComponent = SREPlayerPsychoComponent.KEY.get(player);
        psychoComponent.type = -1;
        psychoComponent.sync();
        this.sync();
    }
    public static boolean isInFrenzy(Player player) {
        if (player == null)
            return false;
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorldComponent == null || !gameWorldComponent.isRole(player, ModRoles.EXECUTIONER))
            return false;
        return KEY.get(player).inFrenzy;
    }
    @Override public void serverTick() {
        if (!inFrenzy)
            return;
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                || !gameWorldComponent.isRole(player, ModRoles.EXECUTIONER)
                || !GameUtils.isPlayerAliveAndSurvival(player)) {
            stopFrenzy();
            return;
        }
        SREPlayerPsychoComponent psychoComponent = SREPlayerPsychoComponent.KEY.get(player);
        if (psychoComponent.getPsychoTicks() <= 0) {
            stopFrenzy();
            return;
        }
        if (player.level() instanceof ServerLevel serverLevel && player.tickCount % 40 == 0) {
            serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, player.getX(), player.getY() + 0.5, player.getZ(),
                    5, 0.3, 0.5, 0.3, 0.02);
        }
    }
    @Override public void clientTick() {
    }
    public static void registerGunNoDropEvent() {
        AllowShootRevolverDrop.EVENT.register((player, target) -> {
            if (isInFrenzy(player)) { return TrueFalseResult.FALSE; }
            return TrueFalseResult.PASS;
        });
    }
    public static void registerFrenzyCooldownEvent() {
        OnRevolverUsed.EVENT.register((player, target) -> {
            boolean production = ProductionBalance.frenzy(player);
            if (production || isInFrenzy(player)) {
                ItemStack mainHandStack = player.getMainHandItem();
                if (mainHandStack.is(TMMItemTags.GUNS)) {
                    int baseCooldown = GameConstants.ITEM_COOLDOWNS.getOrDefault(mainHandStack.getItem(),
                            GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.REVOLVER, 0));
                    player.getCooldowns().addCooldown(mainHandStack.getItem(), production ? 75 : baseCooldown / 2);
                }
                if (target != null && player.level() instanceof ServerLevel serverLevel) {
                    serverLevel.sendParticles(ParticleTypes.FLAME, target.getX(), target.getY() + 1, target.getZ(),
                            15, 0.3, 0.5, 0.3, 0.1);
                    serverLevel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, target.getX(), target.getY() + 1, target.getZ(),
                            10, 0.3, 0.5, 0.3, 0.05);
                    serverLevel.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, target.getX(), target.getY() + 1.5, target.getZ(),
                            20, 0.5, 0.8, 0.5, 0.3);
                    serverLevel.sendParticles(ParticleTypes.PORTAL, target.getX(), target.getY() + 1, target.getZ(),
                            25, 0.4, 0.6, 0.4, 0.5);
                    serverLevel.playSound(null, target.blockPosition().above(1),
                            SoundEvents.ENDER_DRAGON_SHOOT, SoundSource.PLAYERS, 0.8F, 1.2F);
                }
            }
        });
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putBoolean("inFrenzy", this.inFrenzy);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.inFrenzy = tag.getBoolean("inFrenzy");
    }
    @Override public void writeToNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
