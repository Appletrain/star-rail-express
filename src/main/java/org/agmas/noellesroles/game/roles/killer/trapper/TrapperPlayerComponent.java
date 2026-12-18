// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.trapper;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.Scheduler;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.entity.MudTrapEntity;
import org.agmas.noellesroles.content.entity.TripwireTrapEntity;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
public class TrapperPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<TrapperPlayerComponent> KEY = ModComponents.TRAPPER;
    public static final int PLACE_COOLDOWN_TICKS = 35 * 20;
    public static final int WINDUP_TICKS = 20;
    public static final int MAX_TRIPWIRES = 4;
    public static final int MAX_TOTAL_TRAPS = 5;
    public static final int MUD_COST = 25;
    public static final int NET_GUN_COST = 200;
    public static final int NET_GUN_COOLDOWN_SECONDS = 150;
    public static final int NET_GUN_COOLDOWN_TICKS = NET_GUN_COOLDOWN_SECONDS * 20;
    public static final double MAX_WIRE_LENGTH = 8.0;
    public static final double MIN_WIRE_SPACING = 2.0;
    public static final double MAX_PLACE_DISTANCE = 8.0;
    public static final int TRAP_TYPE_TRIPWIRE = 0;
    public static final int TRAP_TYPE_MUD = 1;
    public static final int TRAP_TYPE_NET = 2;
    public static final int TRAP_TYPE_COUNT = 3;
    private final Player player;
    public int selectedTrapType = TRAP_TYPE_TRIPWIRE;
    public int tripwireCooldownTicks = 0;
    public int mudCooldownTicks = 0;
    public int netGunCooldownTicks = 0;
    public boolean hasNetGun = false;
    public boolean isTrapperMarked = false;
    private boolean windupActive = false;
    private int windupGeneration = 0;
    private final List<UUID> placedTripwires = new ArrayList<>();
    private final List<UUID> placedMuds = new ArrayList<>();
    public int syncedTripwireCount = 0;
    public int syncedTotalCount = 0;
    public TrapperPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    private void discardAllPlacedTraps() {
        if (player.level() instanceof ServerLevel serverLevel) {
            for (UUID id : placedTripwires) {
                Entity e = serverLevel.getEntity(id);
                if (e != null) { e.discard(); }
            }
            for (UUID id : placedMuds) {
                Entity e = serverLevel.getEntity(id);
                if (e != null) { e.discard(); }
            }
        }
        this.placedTripwires.clear();
        this.placedMuds.clear();
    }
    private void resetState(boolean markedActive) {
        this.windupGeneration++;
        discardAllPlacedTraps();
        this.selectedTrapType = TRAP_TYPE_TRIPWIRE;
        this.tripwireCooldownTicks = 0;
        this.mudCooldownTicks = 0;
        this.netGunCooldownTicks = 0;
        this.hasNetGun = false;
        this.isTrapperMarked = markedActive;
        this.windupActive = false;
        this.syncedTripwireCount = 0;
        this.syncedTotalCount = 0;
    }
    @Override public void init() {
        resetState(true);
        this.sync();
    }
    @Override public void clear() {
        resetState(false);
        if (!player.level().isClientSide()) { player.removeEffect(ModEffects.MOVE_BANED); }
        this.sync();
    }
    public void clearAll() { clear(); }
    public void sync() { ModComponents.TRAPPER.sync(this.player); }
    public boolean isActiveTrapper() { return isTrapperMarked; }
    public int getSelectedTrapType() { return selectedTrapType; }
    public void switchTrapType() {
        this.selectedTrapType = (this.selectedTrapType + 1) % TRAP_TYPE_COUNT;
        this.sync();
        if (player instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.translatable(getTrapTypeName()).withStyle(ChatFormatting.GOLD), true);
        }
    }
    public String getTrapTypeName() {
        return switch (selectedTrapType) {
            case TRAP_TYPE_MUD -> "hud.noellesroles.trapper.type.mud";
            case TRAP_TYPE_NET -> "hud.noellesroles.trapper.type.net";
            default -> "hud.noellesroles.trapper.type.tripwire";
        };
    }
    public boolean tryPlaceTrap() {
        if (!(player instanceof ServerPlayer sp) || !(player.level() instanceof ServerLevel serverLevel)) { return false; }
        if (!GameUtils.isPlayerAliveAndSurvival(sp)) { return false; }
        if (selectedTrapType == TRAP_TYPE_NET) { return buyNetGun(sp); }
        if (windupActive) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.windup")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        boolean tripwire = selectedTrapType == TRAP_TYPE_TRIPWIRE;
        int cooldown = tripwire ? tripwireCooldownTicks : mudCooldownTicks;
        if (cooldown > 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.on_cooldown",
                    Math.max(1, (cooldown + 19) / 20)).withStyle(ChatFormatting.RED), true);
            return false;
        }
        pruneTraps(serverLevel);
        if (placedTripwires.size() + placedMuds.size() >= MAX_TOTAL_TRAPS) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.total_limit",
                    MAX_TOTAL_TRAPS).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (tripwire) {
            if (placedTripwires.size() >= MAX_TRIPWIRES) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.tripwire_limit",
                        MAX_TRIPWIRES).withStyle(ChatFormatting.RED), true);
                return false;
            }
            if (validateTripwire(sp, serverLevel) == null) { return false; }
        } else {
            if (SREPlayerShopComponent.KEY.get(sp).balance < MUD_COST) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.no_money",
                        MUD_COST).withStyle(ChatFormatting.RED), true);
                return false;
            }
            if (findGroundSpot(sp, serverLevel) == null) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.no_ground")
                        .withStyle(ChatFormatting.RED), true);
                return false;
            }
        }
        startWindup(sp, serverLevel, tripwire);
        return true;
    }
    private void startWindup(ServerPlayer sp, ServerLevel serverLevel, boolean tripwire) {
        final int gen = ++this.windupGeneration;
        windupActive = true;
        sp.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, WINDUP_TICKS, 0, false, false, true));
        sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.windup_start")
                .withStyle(ChatFormatting.YELLOW), true);
        serverLevel.playSound(null, sp.blockPosition(), SoundEvents.SCULK_CLICKING, SoundSource.PLAYERS, 0.8f, 0.8f);
        for (int j = 0; j < 12; j++) {
            double angle = Math.PI * 2 * j / 12;
            serverLevel.sendParticles(ParticleTypes.WAX_ON,
                    sp.getX() + Math.cos(angle) * 0.8, sp.getY() + 0.2, sp.getZ() + Math.sin(angle) * 0.8, 1, 0, 0.05, 0, 0.01);
        }
        Scheduler.schedule(() -> {
            if (this.windupGeneration != gen || !this.isTrapperMarked) { return; }
            windupActive = false;
            if (!sp.isAlive() || sp.isSpectator() || !GameUtils.isPlayerAliveAndSurvival(sp)) { return; }
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
            if (!gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.TRAPPER)) { return; }
            if (tripwire) {
                finishPlaceTripwire(sp, serverLevel);
            } else { finishPlaceMud(sp, serverLevel); }
        }, WINDUP_TICKS);
    }
    private BlockHitResult findWallAnchor(ServerPlayer sp, ServerLevel serverLevel) {
        Vec3 eyePos = sp.getEyePosition();
        Vec3 endPos = eyePos.add(sp.getViewVector(1.0f).scale(MAX_PLACE_DISTANCE));
        BlockHitResult hit = serverLevel.clip(new ClipContext(
                eyePos, endPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp));
        if (hit.getType() != HitResult.Type.BLOCK) { return null; }
        if (hit.getDirection().getAxis().isVertical()) { return null; }
        return hit;
    }
    private record WireGeometry(Direction outward, Vec3 anchor, double length) {
    }
    private WireGeometry validateTripwire(ServerPlayer sp, ServerLevel serverLevel) {
        BlockHitResult hit = findWallAnchor(sp, serverLevel);
        if (hit == null) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.need_wall")
                    .withStyle(ChatFormatting.RED), true);
            return null;
        }
        Direction outward = hit.getDirection();
        Vec3 anchor = hit.getLocation().add(outward.getStepX() * 0.05, 0, outward.getStepZ() * 0.05);
        Vec3 rayEnd = anchor.add(outward.getStepX() * MAX_WIRE_LENGTH, 0, outward.getStepZ() * MAX_WIRE_LENGTH);
        BlockHitResult far = serverLevel.clip(new ClipContext(
                anchor, rayEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp));
        double length = far.getType() == HitResult.Type.BLOCK
                ? far.getLocation().distanceTo(anchor) - 0.05
                : MAX_WIRE_LENGTH;
        if (length < 0.5) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.wire_too_short")
                    .withStyle(ChatFormatting.RED), true);
            return null;
        }
        if (wireTooClose(serverLevel, anchor, outward, length)) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.wire_too_close")
                    .withStyle(ChatFormatting.RED), true);
            return null;
        }
        return new WireGeometry(outward, anchor, length);
    }
    private static boolean wireTooClose(ServerLevel serverLevel, Vec3 anchor, Direction outward, double length) {
        Vec3 end = anchor.add(outward.getStepX() * length, 0, outward.getStepZ() * length);
        AABB newWireBox = new AABB(anchor, end).inflate(TripwireTrapEntity.WIRE_HALF_THICKNESS);
        AABB searchBox = newWireBox.inflate(MIN_WIRE_SPACING + 0.5);
        for (TripwireTrapEntity existing : serverLevel.getEntitiesOfClass(TripwireTrapEntity.class, searchBox)) {
            if (existing.getBoundingBox().inflate(MIN_WIRE_SPACING).intersects(newWireBox)) { return true; }
        }
        return false;
    }
    private void finishPlaceTripwire(ServerPlayer sp, ServerLevel serverLevel) {
        WireGeometry geo = validateTripwire(sp, serverLevel);
        if (geo == null) { return; }
        Direction outward = geo.outward();
        Vec3 anchor = geo.anchor();
        double length = geo.length();
        TripwireTrapEntity wire = new TripwireTrapEntity(ModEntities.TRIPWIRE_TRAP, serverLevel);
        wire.setPos(anchor.x, anchor.y, anchor.z);
        wire.setupWire(sp, outward, length);
        serverLevel.addFreshEntity(wire);
        placedTripwires.add(wire.getUUID());
        tripwireCooldownTicks = PLACE_COOLDOWN_TICKS;
        serverLevel.playSound(null, anchor.x, anchor.y, anchor.z, SoundEvents.TRIPWIRE_ATTACH, SoundSource.PLAYERS, 1.0f, 1.0f);
        serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK, anchor.x, anchor.y, anchor.z, 15,
                Math.abs(outward.getStepX()) * length / 2 + 0.1, 0.1, Math.abs(outward.getStepZ()) * length / 2 + 0.1, 0.02);
        sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.tripwire_placed")
                .withStyle(ChatFormatting.GREEN), true);
        sync();
    }
    private BlockHitResult findGroundSpot(ServerPlayer sp, ServerLevel serverLevel) {
        Vec3 eyePos = sp.getEyePosition();
        Vec3 endPos = eyePos.add(sp.getViewVector(1.0f).scale(MAX_PLACE_DISTANCE));
        BlockHitResult hit = serverLevel.clip(new ClipContext(
                eyePos, endPos, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, sp));
        if (hit.getType() != HitResult.Type.BLOCK) { return null; }
        return hit;
    }
    private void finishPlaceMud(ServerPlayer sp, ServerLevel serverLevel) {
        BlockHitResult hit = findGroundSpot(sp, serverLevel);
        if (hit == null) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.no_ground")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(sp);
        if (shop.balance < MUD_COST) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.no_money",
                    MUD_COST).withStyle(ChatFormatting.RED), true);
            return;
        }
        shop.award(-MUD_COST, LedgerCategory.MODIFIER_EFFECT);
        Vec3 spawnPos = new Vec3(hit.getBlockPos().getX() + 0.5, hit.getBlockPos().getY() + 1.05, hit.getBlockPos().getZ() + 0.5);
        MudTrapEntity mud = new MudTrapEntity(ModEntities.MUD_TRAP, serverLevel);
        mud.setPos(spawnPos.x, spawnPos.y, spawnPos.z);
        mud.setOwner(sp);
        serverLevel.addFreshEntity(mud);
        placedMuds.add(mud.getUUID());
        mudCooldownTicks = PLACE_COOLDOWN_TICKS;
        sp.playNotifySound(SoundEvents.MUD_PLACE, SoundSource.PLAYERS, 0.8f, 0.8f);
        sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.mud_placed", MUD_COST)
                .withStyle(ChatFormatting.GREEN), true);
        sync();
    }
    private boolean buyNetGun(ServerPlayer sp) {
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(sp.level());
        if (gw == null || !gw.isRunning() || !gw.isRole(sp, ModRoles.TRAPPER)) { return false; }
        if (hasNetGun) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.net_gun_owned")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(sp);
        if (shop.balance < NET_GUN_COST) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.no_money",
                    NET_GUN_COST).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!RoleUtils.insertStackInFreeSlot(sp, ModItems.TRAPPER_NET_GUN.getDefaultInstance())) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.inventory_full")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        shop.award(-NET_GUN_COST, LedgerCategory.MODIFIER_EFFECT);
        hasNetGun = true;
        netGunCooldownTicks = NET_GUN_COOLDOWN_TICKS;
        if (sp.level() instanceof ServerLevel serverLevel) {
            serverLevel.playSound(null, sp.blockPosition(),
                    SoundEvents.CROSSBOW_LOADING_END.value(), SoundSource.PLAYERS, 1.0f, 1.0f);
        }
        sp.displayClientMessage(Component.translatable("message.noellesroles.trapper.net_gun_bought",
                NET_GUN_COST).withStyle(ChatFormatting.GOLD), true);
        sync();
        return true;
    }
    private void pruneTraps(ServerLevel serverLevel) {
        pruneList(serverLevel, placedTripwires);
        pruneList(serverLevel, placedMuds);
    }
    private static void pruneList(ServerLevel serverLevel, List<UUID> list) {
        Iterator<UUID> it = list.iterator();
        while (it.hasNext()) {
            Entity entity = serverLevel.getEntity(it.next());
            if (entity == null || entity.isRemoved()) { it.remove(); }
        }
    }
    @Override public void clientTick() {
        if (tripwireCooldownTicks > 0) { tripwireCooldownTicks--; }
        if (mudCooldownTicks > 0) { mudCooldownTicks--; }
        if (netGunCooldownTicks > 0) { netGunCooldownTicks--; }
    }
    @Override public void serverTick() {
        if (!isActiveTrapper()) { return; }
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(player.level());
        if (gw == null || !gw.isRunning() || !gw.isRole(player, ModRoles.TRAPPER)) {
            clear();
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) { return; }
        boolean dirty = false;
        if (tripwireCooldownTicks > 0) {
            tripwireCooldownTicks--;
            if (tripwireCooldownTicks == 0) { dirty = true; }
        }
        if (mudCooldownTicks > 0) {
            mudCooldownTicks--;
            if (mudCooldownTicks == 0) { dirty = true; }
        }
        if (netGunCooldownTicks > 0) {
            netGunCooldownTicks--;
            if (netGunCooldownTicks == 0) { dirty = true; }
        }
        if (player.tickCount % 20 == 0 && player.level() instanceof ServerLevel serverLevel) {
            pruneTraps(serverLevel);
            int newTripwire = placedTripwires.size();
            int newTotal = newTripwire + placedMuds.size();
            if (newTripwire != syncedTripwireCount || newTotal != syncedTotalCount) {
                syncedTripwireCount = newTripwire;
                syncedTotalCount = newTotal;
                dirty = true;
            }
        }
        boolean anyCooldown = tripwireCooldownTicks > 0 || mudCooldownTicks > 0 || netGunCooldownTicks > 0;
        if (dirty || (anyCooldown && player.tickCount % 200 == 0)) { sync(); }
    }
    @Override public void writeToNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("selectedTrapType", this.selectedTrapType);
        tag.putInt("tripwireCooldownTicks", this.tripwireCooldownTicks);
        tag.putInt("mudCooldownTicks", this.mudCooldownTicks);
        tag.putInt("netGunCooldownTicks", this.netGunCooldownTicks);
        tag.putBoolean("hasNetGun", this.hasNetGun);
        tag.putBoolean("isTrapperMarked", this.isTrapperMarked);
    }
    @Override public void readFromNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.selectedTrapType = tag.contains("selectedTrapType") ? tag.getInt("selectedTrapType") : TRAP_TYPE_TRIPWIRE;
        this.tripwireCooldownTicks = tag.getInt("tripwireCooldownTicks");
        this.mudCooldownTicks = tag.getInt("mudCooldownTicks");
        this.netGunCooldownTicks = tag.getInt("netGunCooldownTicks");
        this.hasNetGun = tag.getBoolean("hasNetGun");
        this.isTrapperMarked = tag.contains("isTrapperMarked") && tag.getBoolean("isTrapperMarked");
    }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("selectedTrapType", this.selectedTrapType);
        tag.putInt("tripwireCooldownTicks", this.tripwireCooldownTicks);
        tag.putInt("mudCooldownTicks", this.mudCooldownTicks);
        tag.putInt("netGunCooldownTicks", this.netGunCooldownTicks);
        tag.putBoolean("hasNetGun", this.hasNetGun);
        tag.putInt("syncedTripwireCount", this.syncedTripwireCount);
        tag.putInt("syncedTotalCount", this.syncedTotalCount);
    }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.selectedTrapType = tag.contains("selectedTrapType") ? tag.getInt("selectedTrapType") : TRAP_TYPE_TRIPWIRE;
        this.tripwireCooldownTicks = tag.getInt("tripwireCooldownTicks");
        this.mudCooldownTicks = tag.getInt("mudCooldownTicks");
        this.netGunCooldownTicks = tag.getInt("netGunCooldownTicks");
        this.hasNetGun = tag.getBoolean("hasNetGun");
        this.syncedTripwireCount = tag.getInt("syncedTripwireCount");
        this.syncedTotalCount = tag.getInt("syncedTotalCount");
    }
}
