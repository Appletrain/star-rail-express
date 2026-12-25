// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.modifier.refugee.cca;

import io.wifi.starrailexpress.contract.combat.ItemCooldownModifierApi;
import io.wifi.starrailexpress.contract.combat.PlayerEliminationEvents;
import io.wifi.starrailexpress.contract.match.MatchCheckpointApi;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.*;
import io.wifi.starrailexpress.compat.TrainVoicePlugin;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.game.roles.innocence.voodoo.VoodooPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.RoleInitialItems;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.utils.MCItemsUtils;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
public record PlayerStatsBeforeRefugee(
        Vec3 pos,
        int money,
        ListTag inventory,
        Vec2 rotation,
        boolean isAlive,
        float mood,
        int shieldAmount,
        @Nullable UUID voodooTarget,
        @Nullable ResourceLocation roleId,
        @Nullable CompoundTag roleDataSnapshot,
        @Nullable CompoundTag abilitySnapshot,
        @Nullable Map<ResourceLocation, Integer> itemCooldowns,
        @Nullable CompoundTag roleComponentNbt,
        @Nullable CompoundTag roleComponentSyncNbt,
        @Nullable Map<Integer, RoleInitialItems.Grant> inventoryGrants,
        @Nullable ItemStack carriedItem,
        @Nullable List<ItemStack> craftItems) {
    public PlayerStatsBeforeRefugee(Vec3 pos, int money, ListTag inventory, Vec2 rotation, boolean isAlive,
            float mood, int shieldAmount) {
        this(pos, money, inventory, rotation, isAlive, mood, shieldAmount, null, null, null, null, null, null, null, null, null, null);
    }
    public PlayerStatsBeforeRefugee(Vec3 pos, int money, ListTag inventory, Vec2 rotation, boolean isAlive,
            float mood, int shieldAmount, @Nullable UUID voodooTarget) {
        this(pos, money, inventory, rotation, isAlive, mood, shieldAmount, voodooTarget, null, null, null, null, null, null, null, null, null);
    }
    public PlayerStatsBeforeRefugee(
            Vec3 pos,
            int money,
            ListTag inventory,
            Vec2 rotation,
            boolean isAlive,
            float mood,
            int shieldAmount,
            @Nullable UUID voodooTarget,
            @Nullable ResourceLocation roleId,
            @Nullable CompoundTag roleDataSnapshot,
            @Nullable CompoundTag abilitySnapshot,
            @Nullable Map<ResourceLocation, Integer> itemCooldowns,
            @Nullable CompoundTag roleComponentNbt,
            @Nullable CompoundTag roleComponentSyncNbt) {
        this(pos, money, inventory, rotation, isAlive, mood, shieldAmount, voodooTarget, roleId, roleDataSnapshot,
                abilitySnapshot, itemCooldowns, roleComponentNbt, roleComponentSyncNbt, null, null, null);
    }
    public static Consumer<ServerPlayer> beforeLoadFunc = null;
    public static void RegisterDeathEvent() {
        (OnPlayerDeath.EVENT).register((victim, deathReason) -> {
            var level = victim.level();
            var worldModifierComponent = WorldModifierComponent.KEY.get(level);
            if (worldModifierComponent.isModifier(victim.getUUID(), SEModifiers.REFUGEE)) {
                var refugeeComponent = RefugeeComponent.KEY.get(level);
                Vec3 pos = GameUtils.getSpawnPos(AreasWorldComponent.KEY.get(level),
                        GameUtils.roomToPlayer.get(victim.getUUID()));
                if (pos != null) {
                    refugeeComponent.addPendingRevival(victim.getUUID(), pos.x(), pos.y() + 1, pos.z());
                } else { refugeeComponent.addPendingRevival(victim.getUUID(), victim.getX(), victim.getY(), victim.getZ()); }
            }
        });
    }
    public static void LoadToPlayer(ServerPlayer player, PlayerStatsBeforeRefugee playerStats, SRERole role,
            RefugeeComponent refugeeComponent, WorldModifierComponent worldModifierComponent) {
        if (playerStats == null)
            return;
        if (!playerStats.isAlive())
            return;
        HolderLookup.Provider lookup = player.registryAccess();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        PlayerEliminationEvents.BEFORE_REVIVE.invoker().revive(player);
        if (beforeLoadFunc != null) { beforeLoadFunc.accept(player); }
        SRERole targetRole = role;
        if (playerStats.roleId() != null) {
            SRERole resolved = TMMRoles.getRole(playerStats.roleId());
            if (resolved == null) { resolved = RoleUtils.getRole(playerStats.roleId()); }
            if (resolved != null) {
                targetRole = resolved;
                SRERole currentRole = gameWorld.getRole(player);
                if (currentRole != resolved) {
                    if (currentRole != null) {
                        ModdedRoleRemoved.EVENT.invoker().removeModdedRole(player, currentRole);
                    }
                    // 静默恢复亡命徒时刻前的原角色，绝不触发 ModdedRoleAssigned 重发初始道具
                    RoleUtils.changeRole(player, resolved, false, false, false, true);
                }
            }
        }
        if (playerStats.roleDataSnapshot() != null) {
            SRERoleDataPlayerComponent.KEY.get(player).restoreServerSnapshot(playerStats.roleDataSnapshot().copy(), lookup);
        }
        if (targetRole != null && (playerStats.roleComponentNbt() != null || playerStats.roleComponentSyncNbt() != null)) {
            ComponentKey<? extends RoleComponent> ck = targetRole.getComponentKey();
            if (ck != null && ck != SREAbilityPlayerComponent.KEY) {
                RoleComponent rc = ck.getNullable(player);
                if (rc != null) {
                    if (playerStats.roleComponentNbt() != null) {
                        rc.readFromNbt(playerStats.roleComponentNbt().copy(), lookup);
                    }
                    if (playerStats.roleComponentSyncNbt() != null) {
                        rc.readFromSyncNbt(playerStats.roleComponentSyncNbt().copy(), lookup);
                    }
                    ck.sync(player);
                }
            }
        }
        if (playerStats.abilitySnapshot() != null) {
            SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(player);
            ability.readFromSyncNbt(playerStats.abilitySnapshot().copy(), lookup);
            ability.sync();
        }
        if (playerStats.itemCooldowns() != null) {
            ItemCooldownModifierApi.restore(player, playerStats.itemCooldowns());
        }
        MatchCheckpointApi.clearPlayerTransientSlots(player);
        player.getInventory().clearContent();
        player.getInventory().load(playerStats.inventory().copy());
        restoreInventoryGrants(player, playerStats.inventoryGrants());
        restoreTransientItems(player, playerStats.carriedItem(), playerStats.craftItems());
        if (!gameWorld.isRole(player, BounsRoles.BASEBALL_PLAYER)) {
            RoleUtils.clearAllSatisfiedItems(player, TMMItems.BAT);
        }
        player.setSwimming(false);
        player.stopRiding();
        player.stopFallFlying();
        player.stopSleeping();
        player.stopUsingItem();
        player.setShiftKeyDown(false);
        player.setCamera(player);
        player.clearFire();
        SREArmorPlayerComponent bartenderPlayerComponent = SREArmorPlayerComponent.KEY.get(player);
        player.teleportTo(playerStats.pos().x, playerStats.pos().y, playerStats.pos().z);
        player.setPos(playerStats.pos());
        bartenderPlayerComponent.armor = playerStats.shieldAmount;
        if (!GameUtils.isPlayerAliveAndSurvival(player)) {
            SRE.REPLAY_MANAGER.recordPlayerRevival(player.getUUID(), targetRole);
            player.setGameMode(GameType.ADVENTURE);
        }
        player.addEffect(ModEffects.of(ModEffects.SAFE_TIME, 20, 0, true, false, true));
        player.teleportTo(playerStats.pos().x, playerStats.pos().y, playerStats.pos().z);
        player.setPos(playerStats.pos());
        player.setXRot(playerStats.rotation().x);
        player.setYRot(playerStats.rotation().y);
        TrainVoicePlugin.resetPlayer(player.getUUID());
        var shopComponent = SREPlayerShopComponent.KEY.get(player);
        var moodComponent = SREPlayerMoodComponent.KEY.get(player);
        // Balance ledger is already rolled back by MatchCheckpointEvents.RESTORED; restore directly without a spurious delta.
        shopComponent.balance = playerStats.money();
        shopComponent.sync();
        moodComponent.setMood(playerStats.mood());
        moodComponent.sync();
        if (playerStats.voodooTarget() != null) {
            VoodooPlayerComponent voodoo = VoodooPlayerComponent.KEY.getNullable(player);
            if (voodoo != null) {
                voodoo.setTarget(playerStats.voodooTarget());
            }
        }
        PlayerEliminationEvents.AFTER_REVIVE.invoker().revive(player);
    }
    private static void restoreInventoryGrants(ServerPlayer player,
            @Nullable Map<Integer, RoleInitialItems.Grant> grants) {
        if (grants == null || grants.isEmpty()) { return; }
        var inv = player.getInventory();
        int size = inv.getContainerSize();
        for (var entry : grants.entrySet()) {
            int slot = entry.getKey();
            RoleInitialItems.Grant grant = entry.getValue();
            if (slot < 0 || slot >= size || grant == null) { continue; }
            ItemStack stack = inv.getItem(slot);
            if (!stack.isEmpty() && stack.getMaxStackSize() == 1
                    && (Object) stack instanceof RoleInitialItems.GrantedStack equipment) {
                equipment.sre$setGrant(grant);
            }
        }
    }
    private static void restoreTransientItems(ServerPlayer player,
            @Nullable ItemStack carriedItem, @Nullable List<ItemStack> craftItems) {
        if (carriedItem != null && !carriedItem.isEmpty()) {
            returnSnapshotStack(player, carriedItem.copy());
        }
        if (craftItems != null && !craftItems.isEmpty()) {
            for (ItemStack stack : craftItems) {
                if (stack != null && !stack.isEmpty()) {
                    returnSnapshotStack(player, stack.copy());
                }
            }
        }
    }
    private static void returnSnapshotStack(ServerPlayer player, ItemStack stack) {
        if (MCItemsUtils.insertStackInFreeSlot(player, stack)) { return; }
        if (player.getInventory().add(stack)) { return; }
        player.drop(stack, false);
    }
    public static PlayerStatsBeforeRefugee SaveFromPlayer(ServerPlayer player, boolean isAlive) {
        HolderLookup.Provider lookup = player.registryAccess();
        var inventory = player.getInventory();
        ListTag listTag = new ListTag();
        inventory.save(listTag);
        Map<Integer, RoleInitialItems.Grant> inventoryGrants = new HashMap<>();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && stack.getMaxStackSize() == 1
                    && (Object) stack instanceof RoleInitialItems.GrantedStack equipment) {
                RoleInitialItems.Grant grant = equipment.sre$getGrant();
                if (grant != null) {
                    inventoryGrants.put(slot, grant);
                }
            }
        }
        ItemStack carriedSnapshot = ItemStack.EMPTY;
        if (player.containerMenu != null && !player.containerMenu.getCarried().isEmpty()) {
            carriedSnapshot = player.containerMenu.getCarried().copy();
        } else if (player.inventoryMenu != null && !player.inventoryMenu.getCarried().isEmpty()) {
            carriedSnapshot = player.inventoryMenu.getCarried().copy();
        }
        List<ItemStack> craftSnapshots = new ArrayList<>();
        if (player.inventoryMenu != null) {
            var craftSlots = player.inventoryMenu.getCraftSlots();
            for (int i = 0; i < craftSlots.getContainerSize(); i++) {
                ItemStack stack = craftSlots.getItem(i);
                if (!stack.isEmpty()) {
                    craftSnapshots.add(stack.copy());
                }
            }
        }
        var shopComponent = SREPlayerShopComponent.KEY.get(player);
        var moodComponent = SREPlayerMoodComponent.KEY.get(player);
        int armorAmount = SREArmorPlayerComponent.KEY.get(player).getArmor();
        Vec3 pos = player.position();
        Level level = player.level();
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(level);
        var puppeteerBodyEntities = level.getEntitiesOfClass(PuppeteerBodyEntity.class, areas.getPlayArea());
        for (PuppeteerBodyEntity puppeteerBodyEntity : puppeteerBodyEntities) {
            if (puppeteerBodyEntity.getOwner() == player) {
                pos = puppeteerBodyEntity.position();
                break;
            }
        }
        VoodooPlayerComponent voodoo = VoodooPlayerComponent.KEY.getNullable(player);
        UUID voodooTarget = voodoo == null ? null : (voodoo.target != null ? voodoo.target : player.getUUID());
        SRERole role = SREGameWorldComponent.KEY.get(level).getRole(player);
        ResourceLocation roleId = role != null ? role.identifier() : null;
        CompoundTag roleDataSnapshot = SRERoleDataPlayerComponent.KEY.get(player).captureServerSnapshot(lookup);
        CompoundTag abilitySnapshot = new CompoundTag();
        SREAbilityPlayerComponent.KEY.get(player).writeToSyncNbt(abilitySnapshot, lookup);
        Map<ResourceLocation, Integer> itemCooldowns = ItemCooldownModifierApi.snapshot(player);
        CompoundTag roleComponentNbt = null;
        CompoundTag roleComponentSyncNbt = null;
        if (role != null) {
            ComponentKey<? extends RoleComponent> ck = role.getComponentKey();
            if (ck != null && ck != SREAbilityPlayerComponent.KEY) {
                RoleComponent rc = ck.getNullable(player);
                if (rc != null) {
                    CompoundTag nbt = new CompoundTag();
                    rc.writeToNbt(nbt, lookup);
                    if (!nbt.isEmpty()) { roleComponentNbt = nbt; }
                    CompoundTag syncNbt = new CompoundTag();
                    rc.writeToSyncNbt(syncNbt, lookup);
                    if (!syncNbt.isEmpty()) { roleComponentSyncNbt = syncNbt; }
                }
            }
        }
        return new PlayerStatsBeforeRefugee(pos, shopComponent.balance, listTag.copy(), player.getRotationVector(),
                isAlive, moodComponent.getMood(), armorAmount, voodooTarget, roleId, roleDataSnapshot,
                abilitySnapshot, itemCooldowns, roleComponentNbt, roleComponentSyncNbt,
                inventoryGrants.isEmpty() ? null : inventoryGrants,
                carriedSnapshot.isEmpty() ? null : carriedSnapshot,
                craftSnapshots.isEmpty() ? null : craftSnapshots);
    }
}
