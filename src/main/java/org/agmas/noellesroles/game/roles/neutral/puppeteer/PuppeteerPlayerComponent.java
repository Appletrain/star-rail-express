// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.puppeteer;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.SREItemUtils;
import io.wifi.starrailexpress.game.ServerDisconnect;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.Harpymodloader;
import org.agmas.harpymodloader.config.HarpyModLoaderConfig;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
public class PuppeteerPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    @Override public Player getPlayer() { return player; }
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<PuppeteerPlayerComponent> KEY = ModComponents.PUPPETEER;
    public static final int COLLECT_COOLDOWN = 3 * 20;
    public static final int PUPPET_CONTROL_TIME = 80 * 20;
    public static final int PUPPET_ABILITY_COOLDOWN = 60 * 20;
    private final Player player;
    public int phase = 0;
    public int collectedBodies = 0;
    public List<UUID> collectedBodyUuids = new ArrayList<>();
    public int collectCooldown = 0;
    public int abilityCooldown = 0;
    public boolean isControllingPuppet = false;
    public int puppetControlTimer = 0;
    public Vec3 originalPosition = Vec3.ZERO;
    public float originalYaw = 0;
    public float originalPitch = 0;
    public UUID bodyEntityUuid = null;
    public UUID puppetEntityUuid = null;
    public UUID puppetSkinUuid = null;
    public SRERole puppetRole = null;
    public boolean isPuppeteerMarked = false;
    public NonNullList<ItemStack> originalInventory = NonNullList.withSize(41, ItemStack.EMPTY);
    public NonNullList<ItemStack> puppetInventory = NonNullList.withSize(41, ItemStack.EMPTY);
    public int usedPuppetCount = 0;
    private static boolean eventsRegistered = false;
    public PuppeteerPlayerComponent(Player player) {
        this.player = player;
        if (player != null && !player.level().isClientSide()) {
            registerEvents();
        }
    }
    public static void registerEvents() {
        if (eventsRegistered) return;
        eventsRegistered = true;
        ServerDisconnect.round((handler, server) -> {
            ServerPlayer sp = handler.getPlayer();
            PuppeteerPlayerComponent comp = KEY.getNullable(sp);
            if (comp == null) return;
            if (comp.isControllingPuppet) {
                comp.returnToBody(false);
            } else {
                comp.removeBodyMarker();
            }
        });
        ModdedRoleRemoved.EVENT.register((removedPlayer, oldRole) -> {
            if (removedPlayer instanceof ServerPlayer sp && oldRole != null
                    && oldRole.identifier().equals(ModRoles.PUPPETEER_ID)) {
                PuppeteerPlayerComponent comp = KEY.getNullable(sp);
                if (comp != null && !comp.isControllingPuppet && comp.isActivePuppeteer()) {
                    comp.clear();
                }
            }
        });
    }
    @Override public void init() {
        this.phase = 1;
        this.collectedBodies = 0;
        this.collectedBodyUuids.clear();
        this.collectCooldown = 0;
        this.abilityCooldown = 0;
        this.isControllingPuppet = false;
        this.puppetControlTimer = 0;
        this.originalPosition = Vec3.ZERO;
        this.originalYaw = 0;
        this.originalPitch = 0;
        this.bodyEntityUuid = null;
        this.puppetEntityUuid = null;
        this.puppetSkinUuid = null;
        this.puppetRole = null;
        this.isPuppeteerMarked = true;
        this.originalInventory = NonNullList.withSize(41, ItemStack.EMPTY);
        this.puppetInventory = NonNullList.withSize(41, ItemStack.EMPTY);
        this.usedPuppetCount = 0;
        this.sync();
    }
    public void clearAll() { this.clear(); }
    public boolean canCollectBody() { return phase == 1 && collectCooldown <= 0 && !isControllingPuppet; }
    public boolean collectBody(UUID bodyOwnerUuid, int totalPlayers) {
        if (bodyOwnerUuid == null || !canCollectBody())
            return false;
        if (!(player instanceof ServerPlayer serverPlayer) || !GameUtils.isPlayerAliveAndSurvival(serverPlayer))
            return false;
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorldComponent.isRunning() || !gameWorldComponent.isRole(serverPlayer, ModRoles.PUPPETEER))
            return false;
        if (serverPlayer.hasEffect(ModEffects.SAFE_TIME) || serverPlayer.hasEffect(ModEffects.SKILL_BANED)
                || serverPlayer.hasEffect(ModEffects.SKILL_FREEZED))
            return false;
        if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                    Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return false;
        }
        collectedBodies++;
        collectedBodyUuids.add(bodyOwnerUuid);
        collectCooldown = COLLECT_COOLDOWN;
        int threshold = Math.max(1, totalPlayers / 6);
        serverPlayer.displayClientMessage(
                Component.translatable("message.noellesroles.puppeteer.collected", collectedBodies, threshold)
                        .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        if (collectedBodies >= threshold) { advanceToPhase2(); }
        player.level().playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.5F, 1.5F);
        this.sync();
        return true;
    }
    public void advanceToPhase2() {
        this.phase = 2;
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.puppeteer.phase2_advance")
                            .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD), true);
            player.level().playSound(null, player.blockPosition(), SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.5F, 1.5F);
        }
        this.sync();
    }
    public boolean canUsePuppetAbility() {
        return phase == 2 && abilityCooldown <= 0 && !isControllingPuppet && usedPuppetCount < collectedBodies;
    }
    public int getRemainingPuppetUses() { return Math.max(0, collectedBodies - usedPuppetCount); }
    public void usePuppetAbility() {
        if (!canUsePuppetAbility())
            return;
        if (!(player instanceof ServerPlayer serverPlayer) || !GameUtils.isPlayerAliveAndSurvival(serverPlayer))
            return;
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorldComponent.isRunning() || !gameWorldComponent.isRole(serverPlayer, ModRoles.PUPPETEER))
            return;
        if (!gameWorldComponent.isSkillAvailable || serverPlayer.hasEffect(ModEffects.SAFE_TIME)
                || serverPlayer.hasEffect(ModEffects.SKILL_BANED) || serverPlayer.hasEffect(ModEffects.SKILL_FREEZED))
            return;
        originalPosition = player.position();
        originalYaw = player.getYRot();
        originalPitch = player.getXRot();
        saveInventory(originalInventory);
        clearInventoryStorage(puppetInventory);
        if (!collectedBodyUuids.isEmpty()) {
            int skinIndex = usedPuppetCount % collectedBodyUuids.size();
            puppetSkinUuid = collectedBodyUuids.get(skinIndex);
        }
        puppetRole = getRandomKillerRole();
        final var playerShopComponent = SREPlayerShopComponent.KEY.get(player);
        int money = 100 + playerShopComponent.balance;
        createBodyMarker(serverPlayer);
        loadInventory(puppetInventory);
        isControllingPuppet = true;
        puppetControlTimer = PUPPET_CONTROL_TIME;
        usedPuppetCount++;
        RoleUtils.changeRole(player, puppetRole, true, false);
        RoleUtils.sendWelcomeAnnouncement(serverPlayer);
        if (playerShopComponent != null) {
            playerShopComponent.replaceBalance(money, LedgerCategory.MODIFIER_EFFECT);
            playerShopComponent.sync();
        }
        int controlSeconds = PUPPET_CONTROL_TIME / 20;
        serverPlayer.displayClientMessage(
                Component.translatable("message.noellesroles.puppeteer.puppet_activated", controlSeconds)
                        .withStyle(ChatFormatting.DARK_PURPLE), true);
        player.level().playSound(null, player.blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 1.0F, 1.0F);
        this.sync();
    }
    private void createBodyMarker(ServerPlayer serverPlayer) {
        ServerLevel world = serverPlayer.serverLevel();
        PuppeteerBodyEntity bodyEntity = new PuppeteerBodyEntity(ModEntities.PUPPETEER_BODY, world);
        bodyEntity.setPos(originalPosition);
        bodyEntity.setYRot(originalYaw);
        bodyEntity.setXRot(originalPitch);
        bodyEntity.setOwner(serverPlayer);
        world.addFreshEntity(bodyEntity);
        bodyEntityUuid = bodyEntity.getUUID();
    }
    private void removeBodyMarker() {
        if (bodyEntityUuid == null)
            return;
        if (!(player.level() instanceof ServerLevel world))
            return;
        Entity entity = world.getEntity(bodyEntityUuid);
        if (entity != null) { entity.discard(); }
        bodyEntityUuid = null;
    }
    private SRERole getRandomKillerRole() {
        final var availableKillerRoles = getAvailableKillerRoles();
        if (availableKillerRoles.isEmpty()) { availableKillerRoles.add(TMMRoles.KILLER); }
        Random random = new Random();
        return availableKillerRoles.get(random.nextInt(availableKillerRoles.size()));
    }
    private List<SRERole> getAvailableKillerRoles() {
        List<SRERole> killerRoles = new ArrayList<>();
        List<String> disabledRoles = HarpyModLoaderConfig.HANDLER.instance().getDisabled();
        AreasWorldComponent areas = AreasWorldComponent.KEY.getNullable(player.level());
        for (SRERole role : Noellesroles.getEnableKillerRoles()) {
            if (role == null || role.identifier() == null)
                continue;
            ResourceLocation id = role.identifier();
            if (disabledRoles != null && disabledRoles.contains(id.toString()))
                continue;
            if (Harpymodloader.ROLE_MAX.getOrDefault(id, 1) <= 0)
                continue;
            if (areas != null && areas.disabledRoles != null
                    && (areas.disabledRoles.contains(id.toString()) || areas.disabledRoles.contains(id.getPath())))
                continue;
            if (id.equals(ModRoles.STALKER_ID) || id.equals(ModRoles.POISONER_ID)
                    || id.equals(ModRoles.EXECUTIONER_ID) || id.equals(ModRoles.WATER_GHOST_ID)
                    || id.equals(ModRoles.INSANE_KILLER_ID) || id.equals(ModRoles.DIO_ID)
                    || id.equals(ModRoles.PUPPETEER_ID))
                continue;
            killerRoles.add(role);
        }
        return killerRoles;
    }
    private void clearInventoryStorage(NonNullList<ItemStack> storage) {
        for (int i = 0; i < storage.size(); i++) {
            storage.set(i, ItemStack.EMPTY);
        }
    }
    private void cleanupPuppetRoleComponent(SRERole role, Player targetPlayer) {
        if (targetPlayer == null || role == null)
            return;
        try {
            var sparseKey = role.getSparseSlotKey();
            if (sparseKey != null) {
                var comp = sparseKey.getNullable(targetPlayer);
                if (comp instanceof RoleComponent rc) {
                    rc.clear();
                }
            }
            var compKey = role.getComponentKey();
            if (compKey != null) {
                RoleComponent rc = compKey.getNullable(targetPlayer);
                if (rc != null) {
                    rc.clear();
                }
            }
        } catch (Exception e) {
            Noellesroles.LOGGER.warn("Failed cleaning puppet role component {} for {}",
                    role.identifier(), targetPlayer.getScoreboardName(), e);
        }
    }
    private void prepareReturn(ServerPlayer serverPlayer) {
        if (puppetRole != null && (!puppetRole.isAutoReset()
                || SREGameWorldComponent.KEY.get(serverPlayer.level()).getRole(serverPlayer) != puppetRole)) {
            cleanupPuppetRoleComponent(puppetRole, serverPlayer);
        }
        var psycho = SREPlayerPsychoComponent.KEY.get(serverPlayer);
        if (psycho.getPsychoTicks() > 0) psycho.stopPsychoAndSync();
        psycho.clear();
    }
    private void saveInventory(NonNullList<ItemStack> storage) {
        for (int i = 0; i < Math.min(storage.size(), player.getInventory().getContainerSize()); i++) {
            storage.set(i, player.getInventory().getItem(i).copy());
        }
    }
    private void loadInventory(NonNullList<ItemStack> storage) {
        player.getInventory().clearContent();
        for (int i = 0; i < Math.min(storage.size(), player.getInventory().getContainerSize()); i++) {
            player.getInventory().setItem(i, storage.get(i).copy());
        }
    }
    public void onPuppetDeath() {
        if (!isControllingPuppet)
            return;
        returnToBody(false);
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.puppeteer.puppet_destroyed")
                            .withStyle(ChatFormatting.RED), true);
        }
    }
    public void onBodyDeath() { this.onBodyDeath(null, GameConstants.DeathReasons.GENERIC); }
    public void onBodyDeath(Player killer, ResourceLocation deathReason) {
        if (!isControllingPuppet)
            return;
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        prepareReturn(serverPlayer);
        removeBodyMarker();
        clearInventoryStorage(puppetInventory);
        loadInventory(originalInventory);
        clearInventoryStorage(originalInventory);
        SREItemUtils.clearItem(serverPlayer, TMMItems.BAT);
        isControllingPuppet = false;
        puppetControlTimer = 0;
        puppetEntityUuid = null;
        puppetSkinUuid = null;
        puppetRole = null;
        SREPlayerShopComponent playerShop = SREPlayerShopComponent.KEY.get(serverPlayer);
        int balance = playerShop.balance;
        SRERole activeRole = SREGameWorldComponent.KEY.get(serverPlayer.level()).getRole(serverPlayer);
        if (activeRole != null && activeRole != ModRoles.PUPPETEER) {
            org.agmas.harpymodloader.events.ModdedRoleRemoved.EVENT.invoker().removeModdedRole(serverPlayer, activeRole);
        }
        RoleUtils.changeRole(serverPlayer, ModRoles.PUPPETEER, true, false, false, true);
        playerShop.replaceBalance(balance, LedgerCategory.MODIFIER_EFFECT);
        playerShop.sync();
        if (originalPosition != null && originalPosition.lengthSqr() > 1.0E-4D) {
            serverPlayer.teleportTo(serverPlayer.serverLevel(), originalPosition.x, originalPosition.y, originalPosition.z,
                    originalYaw, originalPitch);
        }
        GameUtils.killPlayer(serverPlayer, true, killer, deathReason);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.puppeteer.body_died")
                        .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD), false);
        this.sync();
    }
    public boolean isBodyAlive() {
        if (!isControllingPuppet || bodyEntityUuid == null)
            return true;
        if (!(player.level() instanceof ServerLevel world))
            return true;
        Entity bodyMarker = world.getEntity(bodyEntityUuid);
        return bodyMarker != null && bodyMarker.isAlive();
    }
    public void returnToBody(boolean timeout) {
        if (!isControllingPuppet)
            return;
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        prepareReturn(serverPlayer);
        SREItemUtils.clearItem(serverPlayer, TMMItems.BAT);
        clearInventoryStorage(puppetInventory);
        removeBodyMarker();
        serverPlayer.teleportTo(serverPlayer.serverLevel(), originalPosition.x, originalPosition.y, originalPosition.z,
                originalYaw, originalPitch);
        loadInventory(originalInventory);
        clearInventoryStorage(originalInventory);
        SREItemUtils.clearItem(serverPlayer, TMMItems.BAT);
        isControllingPuppet = false;
        puppetControlTimer = 0;
        puppetEntityUuid = null;
        puppetSkinUuid = null;
        puppetRole = null;
        SREPlayerShopComponent playerShop = SREPlayerShopComponent.KEY.get(serverPlayer);
        final var balance = playerShop.balance;
        SRERole activeRole = SREGameWorldComponent.KEY.get(serverPlayer.level()).getRole(serverPlayer);
        if (activeRole != null && activeRole != ModRoles.PUPPETEER) {
            org.agmas.harpymodloader.events.ModdedRoleRemoved.EVENT.invoker().removeModdedRole(serverPlayer, activeRole);
        }
        RoleUtils.changeRole(player, ModRoles.PUPPETEER, true, false, false, true);
        playerShop.replaceBalance(balance, LedgerCategory.MODIFIER_EFFECT);
        playerShop.sync();
        abilityCooldown = PUPPET_ABILITY_COOLDOWN;
        if (timeout) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.puppeteer.puppet_timeout")
                            .withStyle(ChatFormatting.YELLOW), true);
        } else {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.puppeteer.returned_to_body")
                            .withStyle(ChatFormatting.GREEN), true);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
        this.sync();
    }
    public boolean isActivePuppeteer() { return isPuppeteerMarked && phase > 0; }
    public float getCollectCooldownSeconds() { return collectCooldown / 20.0f; }
    public float getAbilityCooldownSeconds() { return abilityCooldown / 20.0f; }
    public float getPuppetControlSeconds() { return puppetControlTimer / 20.0f; }
    public void sync() {
        if (player != null && !player.level().isClientSide()) {
            ModComponents.PUPPETEER.sync(this.player);
        }
    }
    @Override public void serverTick() {
        if (!isActivePuppeteer())
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning()) {
            if (isControllingPuppet) {
                removeBodyMarker();
                isControllingPuppet = false;
                puppetRole = null;
                sync();
            }
            return;
        }
        if (!isControllingPuppet && !gameWorld.isRole(player, ModRoles.PUPPETEER))
            return;
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            if (isControllingPuppet) {
                cleanupPuppetRoleComponent(puppetRole, player);
                removeBodyMarker();
                isControllingPuppet = false;
                puppetRole = null;
                sync();
            }
            return;
        }
        if (collectCooldown > 0) {
            collectCooldown--;
            if (collectCooldown == 0) { sync(); }
        }
        if (abilityCooldown > 0) {
            abilityCooldown--;
            if (abilityCooldown % 20 == 0 || abilityCooldown == 0) { sync(); }
        }
        if (isControllingPuppet) {
            if (!isBodyAlive()) {
                onBodyDeath();
                return;
            }
            if (puppetControlTimer > 0) {
                puppetControlTimer--;
                if (puppetControlTimer % 20 == 0) { sync(); }
                if (puppetControlTimer <= 0) { returnToBody(true); }
            }
        } else {
            if (player.level().getGameTime() % 60 == 0) {
                int clearCount = 0;
                clearCount += SREItemUtils.clearItem(player, TMMItems.KNIFE);
                clearCount += SREItemUtils.clearItem(player, TMMItems.GRENADE);
                clearCount += SREItemUtils.clearItem(player, ModItems.THROWING_KNIFE);
                clearCount += SREItemUtils.clearItem(player, ModItems.ONCE_REVOLVER);
                clearCount += SREItemUtils.clearItem(player, ModItems.PATROLLER_REVOLVER);
                clearCount += SREItemUtils.clearItem(player, TMMItems.REVOLVER);
                clearCount += SREItemUtils.clearItem(player, ModItems.TOXIN);
                clearCount += SREItemUtils.clearItem(player, ModItems.BANDIT_REVOLVER);
                if (clearCount > 0) {
                    player.displayClientMessage(Component.translatable("message.puppeteer.clear_item", clearCount)
                                    .withStyle(ChatFormatting.RED), true);
                }
            }
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (this.phase <= 0) { return; }
        tag.putInt("phase", this.phase);
        tag.putInt("collectedBodies", this.collectedBodies);
        ListTag uuidList = new ListTag();
        for (UUID uuid : collectedBodyUuids) {
            CompoundTag uuidTag = new CompoundTag();
            uuidTag.putUUID("uuid", uuid);
            uuidList.add(uuidTag);
        }
        tag.put("collectedBodyUuids", uuidList);
        tag.putInt("collectCooldown", this.collectCooldown);
        tag.putInt("abilityCooldown", this.abilityCooldown);
        tag.putBoolean("isControllingPuppet", this.isControllingPuppet);
        tag.putInt("puppetControlTimer", this.puppetControlTimer);
        tag.putDouble("originalPosX", this.originalPosition.x);
        tag.putDouble("originalPosY", this.originalPosition.y);
        tag.putDouble("originalPosZ", this.originalPosition.z);
        tag.putFloat("originalYaw", this.originalYaw);
        tag.putFloat("originalPitch", this.originalPitch);
        if (this.bodyEntityUuid != null) { tag.putUUID("bodyEntityUuid", this.bodyEntityUuid); }
        if (this.puppetEntityUuid != null) { tag.putUUID("puppetEntityUuid", this.puppetEntityUuid); }
        if (this.puppetSkinUuid != null) { tag.putUUID("puppetSkinUuid", this.puppetSkinUuid); }
        tag.putBoolean("isPuppeteerMarked", this.isPuppeteerMarked);
        tag.putInt("usedPuppetCount", this.usedPuppetCount);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (!tag.contains("phase")) {
            this.clear();
            return;
        }
        this.phase = tag.contains("phase") ? tag.getInt("phase") : 0;
        this.collectedBodies = tag.contains("collectedBodies") ? tag.getInt("collectedBodies") : 0;
        this.collectedBodyUuids.clear();
        if (tag.contains("collectedBodyUuids")) {
            ListTag uuidList = tag.getList("collectedBodyUuids", 10);
            for (int i = 0; i < uuidList.size(); i++) {
                CompoundTag uuidTag = uuidList.getCompound(i);
                if (uuidTag.contains("uuid")) { this.collectedBodyUuids.add(uuidTag.getUUID("uuid")); }
            }
        }
        this.collectCooldown = tag.contains("collectCooldown") ? tag.getInt("collectCooldown") : 0;
        this.abilityCooldown = tag.contains("abilityCooldown") ? tag.getInt("abilityCooldown") : 0;
        this.isControllingPuppet = tag.contains("isControllingPuppet") && tag.getBoolean("isControllingPuppet");
        this.puppetControlTimer = tag.contains("puppetControlTimer") ? tag.getInt("puppetControlTimer") : 0;
        double posX = tag.contains("originalPosX") ? tag.getDouble("originalPosX") : 0;
        double posY = tag.contains("originalPosY") ? tag.getDouble("originalPosY") : 0;
        double posZ = tag.contains("originalPosZ") ? tag.getDouble("originalPosZ") : 0;
        this.originalPosition = new Vec3(posX, posY, posZ);
        this.originalYaw = tag.contains("originalYaw") ? tag.getFloat("originalYaw") : 0;
        this.originalPitch = tag.contains("originalPitch") ? tag.getFloat("originalPitch") : 0;
        this.bodyEntityUuid = tag.contains("bodyEntityUuid") ? tag.getUUID("bodyEntityUuid") : null;
        this.puppetEntityUuid = tag.contains("puppetEntityUuid") ? tag.getUUID("puppetEntityUuid") : null;
        this.puppetSkinUuid = tag.contains("puppetSkinUuid") ? tag.getUUID("puppetSkinUuid") : null;
        this.isPuppeteerMarked = tag.contains("isPuppeteerMarked") && tag.getBoolean("isPuppeteerMarked");
        this.usedPuppetCount = tag.contains("usedPuppetCount") ? tag.getInt("usedPuppetCount") : 0;
    }
    @Override public void clear() {
        if (player != null && !player.level().isClientSide()) {
            cleanupPuppetRoleComponent(this.puppetRole, player);
            removeBodyMarker();
        }
        this.phase = 0;
        this.collectedBodies = 0;
        this.collectedBodyUuids.clear();
        this.collectCooldown = 0;
        this.abilityCooldown = 0;
        this.isControllingPuppet = false;
        this.puppetControlTimer = 0;
        this.originalPosition = Vec3.ZERO;
        this.originalYaw = 0;
        this.originalPitch = 0;
        this.bodyEntityUuid = null;
        this.puppetEntityUuid = null;
        this.puppetSkinUuid = null;
        this.puppetRole = null;
        this.isPuppeteerMarked = false;
        this.originalInventory = NonNullList.withSize(41, ItemStack.EMPTY);
        this.puppetInventory = NonNullList.withSize(41, ItemStack.EMPTY);
        this.usedPuppetCount = 0;
        this.sync();
    }
    @Override public void clientTick() {
        if (this.collectCooldown > 0) { this.collectCooldown--; }
        if (this.abilityCooldown > 0) { this.abilityCooldown--; }
        if (this.isControllingPuppet && this.puppetControlTimer > 0) { this.puppetControlTimer--; }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
