// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.imitator;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.entity.DoomedSinnerBodyEntity;
import org.agmas.noellesroles.game.roles.innocence.builder.BuilderWallPositions;
import org.agmas.noellesroles.packet.BuilderRemoveWallS2CPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
public class ImitatorPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<ImitatorPlayerComponent> KEY = ModComponents.IMITATOR;
    private final Player player;
    public static final int MAX_SLOTS = 3;
    public static final int MAX_CHARGE_TICKS = 60;
    public static final int COPY_ACTION_COOLDOWN = 60 * 20;
    public static final double COPY_RANGE = 6.0D;
    public final ResourceLocation[] slotRoleId = new ResourceLocation[MAX_SLOTS];
    public final int[] slotFillOrder = new int[MAX_SLOTS];
    public final int[] slotCooldown = new int[MAX_SLOTS];
    public int activeSlotIndex = 0;
    public int filledSlots = 0;
    private int nextFillOrder = 0;
    public ResourceLocation tempCopiedRoleId = null;
    public int tempCopiedUsesRemaining = 0;
    public int tempSkillCooldown = 0;
    public boolean useTemp = false;
    public boolean isCopyMode = false;
    public int copyActionCooldown = 0;
    public boolean isCharging = false;
    public int chargeTicks = 0;
    private UUID chargingCorpseUuid = null;
    public final Set<UUID> markedCorpses = new HashSet<>();
    public boolean imitRecallerPlaced = false;
    public double imitRecallerX = 0, imitRecallerY = 0, imitRecallerZ = 0;
    public int imitBoxerInvulnTicks = 0;
    private static final class ActiveBuilderWall {
        final UUID wallId;
        final Set<BlockPos> positions;
        int ticksLeft;
        ActiveBuilderWall(UUID wallId, Set<BlockPos> positions, int ticksLeft) {
            this.wallId = wallId;
            this.positions = positions;
            this.ticksLeft = ticksLeft;
        }
    }
    private static final class ActiveGlitchCloud {
        final Vec3 center;
        final double radius;
        int ticksLeft;
        ActiveGlitchCloud(Vec3 center, double radius, int ticksLeft) {
            this.center = center;
            this.radius = radius;
            this.ticksLeft = ticksLeft;
        }
    }
    private final List<ActiveBuilderWall> activeBuilderWalls = new ArrayList<>();
    private final List<ActiveGlitchCloud> activeGlitchClouds = new ArrayList<>();
    public ImitatorPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        clearBuilderWalls();
        activeGlitchClouds.clear();
        for (int i = 0; i < MAX_SLOTS; i++) {
            slotRoleId[i] = null;
            slotFillOrder[i] = 0;
            slotCooldown[i] = 0;
        }
        activeSlotIndex = 0;
        filledSlots = 0;
        nextFillOrder = 0;
        tempCopiedRoleId = null;
        tempCopiedUsesRemaining = 0;
        tempSkillCooldown = 0;
        useTemp = false;
        copyActionCooldown = 0;
        isCharging = false;
        chargeTicks = 0;
        chargingCorpseUuid = null;
        markedCorpses.clear();
        imitRecallerPlaced = false;
        imitRecallerX = imitRecallerY = imitRecallerZ = 0;
        imitBoxerInvulnTicks = 0;
        isCopyMode = false;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public void addBuilderWall(UUID wallId, Set<BlockPos> positions, int durationTicks) {
        if (wallId == null || positions == null || positions.isEmpty() || durationTicks <= 0)
            return;
        activeBuilderWalls.add(new ActiveBuilderWall(wallId, positions, durationTicks));
    }
    public void addGlitchCloud(Vec3 center, double radius, int durationTicks) {
        if (center == null || radius <= 0 || durationTicks <= 0)
            return;
        ActiveGlitchCloud cloud = new ActiveGlitchCloud(center, radius, durationTicks);
        activeGlitchClouds.add(cloud);
        applyGlitchCloudEffect(cloud);
    }
    private void clearBuilderWalls() {
        if (activeBuilderWalls.isEmpty())
            return;
        ServerLevel level = player instanceof ServerPlayer sp ? sp.serverLevel() : null;
        for (ActiveBuilderWall wall : activeBuilderWalls) {
            BuilderWallPositions.removeWall(wall.positions);
            if (level != null) {
                BuilderRemoveWallS2CPacket removePacket = new BuilderRemoveWallS2CPacket(wall.wallId);
                for (ServerPlayer p : level.players()) {
                    ServerPlayNetworking.send(p, removePacket);
                }
            }
        }
        activeBuilderWalls.clear();
    }
    private void tickActiveBuilderWalls() {
        if (activeBuilderWalls.isEmpty())
            return;
        ServerLevel level = player instanceof ServerPlayer sp ? sp.serverLevel() : null;
        Iterator<ActiveBuilderWall> it = activeBuilderWalls.iterator();
        while (it.hasNext()) {
            ActiveBuilderWall wall = it.next();
            wall.ticksLeft--;
            if (wall.ticksLeft <= 0) {
                BuilderWallPositions.removeWall(wall.positions);
                if (level != null) {
                    BuilderRemoveWallS2CPacket removePacket = new BuilderRemoveWallS2CPacket(wall.wallId);
                    for (ServerPlayer p : level.players()) {
                        ServerPlayNetworking.send(p, removePacket);
                    }
                }
                it.remove();
            }
        }
    }
    private void tickActiveGlitchClouds() {
        if (activeGlitchClouds.isEmpty())
            return;
        Iterator<ActiveGlitchCloud> it = activeGlitchClouds.iterator();
        while (it.hasNext()) {
            ActiveGlitchCloud cloud = it.next();
            cloud.ticksLeft--;
            if (cloud.ticksLeft <= 0) {
                it.remove();
                continue;
            }
            if (cloud.ticksLeft % 10 == 0) {
                applyGlitchCloudEffect(cloud);
            }
        }
    }
    private void applyGlitchCloudEffect(ActiveGlitchCloud cloud) {
        if (!(player instanceof ServerPlayer self))
            return;
        ServerLevel level = self.serverLevel();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level);
        if (gameWorld == null || !gameWorld.isRunning())
            return;
        double rSq = cloud.radius * cloud.radius;
        for (ServerPlayer target : level.players()) {
            if (target.equals(self) || !GameUtils.isPlayerAliveAndSurvival(target) || gameWorld.isKillerTeam(target))
                continue;
            double dx = target.getX() - cloud.center.x;
            double dz = target.getZ() - cloud.center.z;
            if (Math.abs(target.getY() - cloud.center.y) <= 2.5 && (dx * dx + dz * dz) <= rSq) {
                MobEffectInstance existing = target.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
                if (existing == null || existing.getAmplifier() < 2 || existing.getDuration() <= 40) {
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 2, false, false, true));
                }
            }
        }
    }
    public void sync() { KEY.sync(this.player); }
    public boolean tryCopyAbility(ServerPlayer self, UUID targetUUID) {
        if (self == null || !GameUtils.isPlayerAliveAndSurvival(self))
            return false;
        if (copyActionCooldown > 0) {
            self.displayClientMessage(Component.translatable("message.noellesroles.imitator.cooldown",
                    (copyActionCooldown + 19) / 20).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (targetUUID == null || targetUUID.equals(self.getUUID())) {
            self.displayClientMessage(Component.translatable("message.noellesroles.imitator.no_target")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        Player target = self.level().getPlayerByUUID(targetUUID);
        if (target == null || target.equals(self) || !GameUtils.isPlayerAliveAndSurvival(target)
                || self.distanceToSqr(target) > COPY_RANGE * COPY_RANGE) {
            self.displayClientMessage(Component.translatable("message.noellesroles.imitator.no_target")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(self.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(self, ModRoles.IMITATOR))
            return false;
        SRERole role = gameWorld.getRole(target);
        if (role == null)
            return false;
        if (!role.isInnocent()) {
            self.displayClientMessage(Component.translatable("message.noellesroles.imitator.copy_fail_not_innocent")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        ResourceLocation roleId = role.identifier();
        if (!ImitatorSkillRegistry.isImitatable(roleId)) {
            self.displayClientMessage(Component.translatable("message.noellesroles.imitator.copy_fail")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        tempCopiedRoleId = roleId;
        tempCopiedUsesRemaining = 3;
        tempSkillCooldown = 0;
        useTemp = true;
        isCopyMode = false;
        copyActionCooldown = COPY_ACTION_COOLDOWN;
        imitRecallerPlaced = false;
        self.displayClientMessage(Component.translatable("message.noellesroles.imitator.copy_success",
                Component.translatable("announcement.star.role." + role.identifier().getPath()), tempCopiedUsesRemaining)
                .withStyle(ChatFormatting.GREEN), true);
        this.sync();
        return true;
    }
    public void startCharging(UUID corpseEntityUuid) {
        if (isCharging || corpseEntityUuid == null)
            return;
        if (!(player instanceof ServerPlayer sp))
            return;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.IMITATOR)
                || !GameUtils.isPlayerAliveAndSurvival(sp))
            return;
        Entity corpse = sp.serverLevel().getEntity(corpseEntityUuid);
        if (!(corpse instanceof PlayerBodyEntity) || DoomedSinnerBodyEntity.isDoomedSinnerBody(corpse)
                || sp.distanceToSqr(corpse) > COPY_RANGE * COPY_RANGE)
            return;
        if (markedCorpses.contains(corpseEntityUuid)) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.imitator.corpse_already_read")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        isCharging = true;
        chargeTicks = 0;
        chargingCorpseUuid = corpseEntityUuid;
        sp.displayClientMessage(Component.translatable("message.noellesroles.imitator.eat_start")
                .withStyle(ChatFormatting.YELLOW), true);
        this.sync();
    }
    public void cancelCharging() {
        if (!isCharging)
            return;
        isCharging = false;
        chargeTicks = 0;
        chargingCorpseUuid = null;
        this.sync();
    }
    private void completeEat() {
        isCharging = false;
        chargeTicks = 0;
        if (!(player instanceof ServerPlayer sp))
            return;
        if (chargingCorpseUuid == null) {
            this.sync();
            return;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.IMITATOR)
                || !GameUtils.isPlayerAliveAndSurvival(sp)) {
            chargingCorpseUuid = null;
            this.sync();
            return;
        }
        var bodies = sp.level().getEntities(EntityTypeTest.forExactClass(PlayerBodyEntity.class), sp.getBoundingBox().inflate(10),
                body -> body.getUUID().equals(chargingCorpseUuid));
        if (bodies.isEmpty()) {
            chargingCorpseUuid = null;
            this.sync();
            return;
        }
        PlayerBodyEntity corpse = bodies.getFirst();
        if (DoomedSinnerBodyEntity.isDoomedSinnerBody(corpse) || sp.distanceToSqr(corpse) > COPY_RANGE * COPY_RANGE) {
            chargingCorpseUuid = null;
            this.sync();
            return;
        }
        UUID deadPlayerUuid = corpse.getPlayerUuid();
        if (deadPlayerUuid == null) {
            chargingCorpseUuid = null;
            this.sync();
            return;
        }
        var role = gameWorld.getRole(deadPlayerUuid);
        if (role == null) {
            chargingCorpseUuid = null;
            this.sync();
            return;
        }
        markCorpse(corpse);
        if (!role.isInnocent()) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.imitator.copy_fail_not_innocent")
                    .withStyle(ChatFormatting.RED), true);
            chargingCorpseUuid = null;
            this.sync();
            return;
        }
        ResourceLocation roleId = role.identifier();
        if (!ImitatorSkillRegistry.isImitatable(roleId)) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.imitator.copy_fail")
                    .withStyle(ChatFormatting.RED), true);
            chargingCorpseUuid = null;
            this.sync();
            return;
        }
        int slotIndex;
        if (filledSlots < MAX_SLOTS) {
            slotIndex = -1;
            for (int i = 0; i < MAX_SLOTS; i++) {
                if (slotRoleId[i] == null) {
                    slotIndex = i;
                    break;
                }
            }
            if (slotIndex == -1)
                slotIndex = 0;
            filledSlots++;
        } else {
            slotIndex = getOldestSlotIndex();
            sp.displayClientMessage(Component.translatable("message.noellesroles.imitator.slot_replaced")
                    .withStyle(ChatFormatting.YELLOW), true);
        }
        slotRoleId[slotIndex] = roleId;
        slotCooldown[slotIndex] = 0;
        slotFillOrder[slotIndex] = nextFillOrder++;
        activeSlotIndex = slotIndex;
        useTemp = false;
        isCopyMode = false;
        chargingCorpseUuid = null;
        copyActionCooldown = Math.max(copyActionCooldown, 40);
        sp.displayClientMessage(Component.translatable("message.noellesroles.imitator.eat_complete",
                Component.translatable("announcement.star.role." + role.identifier().getPath()))
                .withStyle(ChatFormatting.GREEN), true);
        this.sync();
    }
    private void markCorpse(PlayerBodyEntity corpse) {
        markedCorpses.add(corpse.getUUID());
        corpse.addEffect(new MobEffectInstance(MobEffects.GLOWING, 20000, 0, false, false, false));
    }
    public void switchSlot() { trySwitchSlot(); }
    public boolean trySwitchSlot() {
        java.util.List<Integer> options = new java.util.ArrayList<>();
        if (tempCopiedRoleId != null)
            options.add(-1);
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (slotRoleId[i] != null)
                options.add(i);
        }
        options.add(-2);
        int currentOpt = isCopyMode ? -2 : (useTemp ? -1 : activeSlotIndex);
        int currentIdx = options.indexOf(currentOpt);
        if (currentIdx < 0)
            currentIdx = 0;
        int nextIdx = (currentIdx + 1) % options.size();
        int nextOpt = options.get(nextIdx);
        isCopyMode = (nextOpt == -2);
        useTemp = (nextOpt == -1);
        if (nextOpt >= 0)
            activeSlotIndex = nextOpt;
        if (player instanceof ServerPlayer sp) {
            if (isCopyMode) {
                int cd = copyActionCooldown;
                if (cd > 0) {
                    sp.displayClientMessage(Component.translatable("message.noellesroles.imitator.copy_mode_switch_cd",
                            (cd + 19) / 20, Component.keybind("key.noellesroles.ability"))
                            .withStyle(ChatFormatting.RED), true);
                } else {
                    sp.displayClientMessage(Component.translatable("message.noellesroles.imitator.copy_mode_switch_ready",
                            Component.keybind("key.noellesroles.ability"))
                            .withStyle(ChatFormatting.YELLOW), true);
                }
            } else if (useTemp && tempCopiedRoleId != null) {
                int cd = tempSkillCooldown;
                Component roleName = Component.translatable("announcement.star.role." + tempCopiedRoleId.getPath());
                if (cd > 0) {
                    sp.displayClientMessage(Component.translatable("message.noellesroles.imitator.slot_switch_temp_cd",
                            roleName, tempCopiedUsesRemaining, (cd + 19) / 20)
                            .withStyle(ChatFormatting.GREEN), true);
                } else {
                    sp.displayClientMessage(Component.translatable("message.noellesroles.imitator.slot_switch_temp",
                            roleName, tempCopiedUsesRemaining)
                            .withStyle(ChatFormatting.GREEN), true);
                }
            } else {
                ResourceLocation slotRole = slotRoleId[activeSlotIndex];
                Component name = slotRole != null
                        ? Component.translatable("announcement.star.role." + slotRole.getPath())
                        : Component.translatable("message.noellesroles.imitator.slot_none");
                int cd = slotCooldown[activeSlotIndex];
                if (cd > 0 && slotRole != null) {
                    sp.displayClientMessage(Component.translatable("message.noellesroles.imitator.slot_switch_cd",
                            activeSlotIndex + 1, name, (cd + 19) / 20).withStyle(ChatFormatting.AQUA), true);
                } else {
                    sp.displayClientMessage(Component.translatable("message.noellesroles.imitator.slot_switch",
                            activeSlotIndex + 1, name).withStyle(ChatFormatting.AQUA), true);
                }
            }
        }
        this.sync();
        return nextOpt != currentOpt;
    }
    public boolean useActiveAbility(ServerPlayer self, @Nullable UUID target) {
        if (self == null || !GameUtils.isPlayerAliveAndSurvival(self))
            return false;
        ResourceLocation roleId;
        boolean isTemp;
        boolean validActiveSlot = activeSlotIndex >= 0 && activeSlotIndex < MAX_SLOTS;
        if (useTemp && tempCopiedRoleId != null) {
            roleId = tempCopiedRoleId;
            isTemp = true;
        } else if (!useTemp && validActiveSlot && slotRoleId[activeSlotIndex] != null) {
            roleId = slotRoleId[activeSlotIndex];
            isTemp = false;
        } else if (tempCopiedRoleId != null) {
            roleId = tempCopiedRoleId;
            isTemp = true;
        } else {
            self.displayClientMessage(Component.translatable("message.noellesroles.imitator.no_ability")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (ImitatorSkillRegistry.isMessageSkill(roleId)) {
            self.displayClientMessage(Component.translatable("message.noellesroles.imitator.use_screen")
                    .withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        int currentCd = isTemp ? tempSkillCooldown : (validActiveSlot ? slotCooldown[activeSlotIndex] : 0);
        if (currentCd > 0) {
            self.displayClientMessage(Component.translatable("message.noellesroles.imitator.cooldown",
                    (currentCd + 19) / 20).withStyle(ChatFormatting.RED), true);
            return false;
        }
        boolean isPermanent = !isTemp;
        ImitatorSkillRegistry.SkillResult result = ImitatorSkillRegistry.execute(roleId, self, target, this, isPermanent);
        switch (result) {
            case SUCCESS -> {
                applySkillCooldownAndConsume(roleId, isPermanent);
                this.sync();
                return true;
            }
            case HANDLED -> {
                this.sync();
                return true;
            }
            case FAIL -> {
                return false;
            }
        }
        return false;
    }
    public boolean useMessageAbility(ServerPlayer self, String message) {
        if (self == null || !GameUtils.isPlayerAliveAndSurvival(self))
            return false;
        ResourceLocation roleId;
        boolean isTemp;
        boolean validActiveSlot = activeSlotIndex >= 0 && activeSlotIndex < MAX_SLOTS;
        if (useTemp && tempCopiedRoleId != null) {
            roleId = tempCopiedRoleId;
            isTemp = true;
        } else if (!useTemp && validActiveSlot && slotRoleId[activeSlotIndex] != null) {
            roleId = slotRoleId[activeSlotIndex];
            isTemp = false;
        } else if (tempCopiedRoleId != null) {
            roleId = tempCopiedRoleId;
            isTemp = true;
        } else { return false; }
        if (!ImitatorSkillRegistry.isMessageSkill(roleId))
            return false;
        int currentCd = isTemp ? tempSkillCooldown : (validActiveSlot ? slotCooldown[activeSlotIndex] : 0);
        if (currentCd > 0) {
            self.displayClientMessage(Component.translatable("message.noellesroles.imitator.cooldown",
                    (currentCd + 19) / 20).withStyle(ChatFormatting.RED), true);
            return false;
        }
        boolean isPermanent = !isTemp;
        ImitatorSkillRegistry.SkillResult result = ImitatorSkillRegistry.executeMessage(roleId, self, message, this, isPermanent);
        if (result == ImitatorSkillRegistry.SkillResult.SUCCESS) {
            applySkillCooldownAndConsume(roleId, isPermanent);
            this.sync();
            return true;
        }
        return false;
    }
    public void applySkillCooldownAndConsume(ResourceLocation roleId, boolean isPermanent) {
        int cd = ImitatorSkillRegistry.getCooldown(roleId);
        if (!isPermanent && tempCopiedRoleId != null && tempCopiedRoleId.equals(roleId)) {
            tempSkillCooldown = cd;
            tempCopiedUsesRemaining--;
            if (tempCopiedUsesRemaining <= 0) {
                tempCopiedRoleId = null;
                tempCopiedUsesRemaining = 0;
                tempSkillCooldown = 0;
                imitRecallerPlaced = false;
                useTemp = false;
            }
        } else if (activeSlotIndex >= 0 && activeSlotIndex < MAX_SLOTS) {
            slotCooldown[activeSlotIndex] = cd;
        }
    }
    public int getCurrentSkillCooldown() {
        if (useTemp && tempCopiedRoleId != null)
            return tempSkillCooldown;
        if (!useTemp && activeSlotIndex >= 0 && activeSlotIndex < MAX_SLOTS && slotRoleId[activeSlotIndex] != null)
            return slotCooldown[activeSlotIndex];
        if (tempCopiedRoleId != null)
            return tempSkillCooldown;
        return 0;
    }
    public boolean hasAnyAbility() {
        if (tempCopiedRoleId != null)
            return true;
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (slotRoleId[i] != null)
                return true;
        }
        return false;
    }
    public ResourceLocation getCurrentAbilityRoleId() {
        if (useTemp && tempCopiedRoleId != null)
            return tempCopiedRoleId;
        if (!useTemp && activeSlotIndex >= 0 && activeSlotIndex < MAX_SLOTS && slotRoleId[activeSlotIndex] != null)
            return slotRoleId[activeSlotIndex];
        if (tempCopiedRoleId != null)
            return tempCopiedRoleId;
        return null;
    }
    public ResourceLocation getSlotRoleId(int index) {
        if (index < 0 || index >= MAX_SLOTS)
            return null;
        return slotRoleId[index];
    }
    public int getSlotCooldown(int index) {
        if (index < 0 || index >= MAX_SLOTS)
            return 0;
        return slotCooldown[index];
    }
    public boolean isSlotUnlimited(int index) {
        if (index < 0 || index >= MAX_SLOTS)
            return false;
        return slotRoleId[index] != null;
    }
    public int getSlotUsesRemaining(int index) { return 0; }
    public boolean isImitatorInvulnerable() { return imitBoxerInvulnTicks > 0; }
    private int getOldestSlotIndex() {
        int oldest = 0;
        int minOrder = Integer.MAX_VALUE;
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (slotRoleId[i] != null && slotFillOrder[i] < minOrder) {
                minOrder = slotFillOrder[i];
                oldest = i;
            }
        }
        return oldest;
    }
    @Override public void serverTick() {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning()) {
            clearBuilderWalls();
            activeGlitchClouds.clear();
            if (isCharging) {
                cancelCharging();
            }
            return;
        }
        tickActiveBuilderWalls();
        tickActiveGlitchClouds();
        if (!gameWorld.isRole(player, ModRoles.IMITATOR) || !GameUtils.isPlayerAliveAndSurvival(player)) {
            if (isCharging) {
                cancelCharging();
            }
            return;
        }
        boolean needSync = false;
        if (copyActionCooldown > 0) {
            copyActionCooldown--;
            if (copyActionCooldown == 0)
                needSync = true;
        }
        if (tempSkillCooldown > 0) {
            tempSkillCooldown--;
            if (tempSkillCooldown == 0)
                needSync = true;
        }
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (slotCooldown[i] > 0) {
                slotCooldown[i]--;
                if (slotCooldown[i] == 0)
                    needSync = true;
            }
        }
        if (imitBoxerInvulnTicks > 0) {
            imitBoxerInvulnTicks--;
            if (imitBoxerInvulnTicks == 0) {
                if (player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.translatable("message.noellesroles.imitator.boxer_ended")
                            .withStyle(ChatFormatting.GRAY), true);
                }
                needSync = true;
            }
        }
        if (isCharging) {
            boolean validCharge = false;
            if (player instanceof ServerPlayer sp && chargingCorpseUuid != null && !markedCorpses.contains(chargingCorpseUuid)) {
                Entity corpse = sp.serverLevel().getEntity(chargingCorpseUuid);
                if (corpse instanceof PlayerBodyEntity && !corpse.isRemoved()
                        && !DoomedSinnerBodyEntity.isDoomedSinnerBody(corpse)
                        && sp.distanceToSqr(corpse) <= COPY_RANGE * COPY_RANGE) {
                    validCharge = true;
                }
            }
            if (!validCharge) {
                cancelCharging();
                if (player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.translatable("message.noellesroles.imitator.eat_cancel")
                            .withStyle(ChatFormatting.RED), true);
                }
                return;
            }
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 10, 255, false, false, false));
            chargeTicks++;
            if (chargeTicks >= MAX_CHARGE_TICKS) { completeEat(); }
        }
        if (needSync)
            sync();
    }
    @Override public void clientTick() {
        if (copyActionCooldown > 1)
            copyActionCooldown--;
        if (tempSkillCooldown > 1)
            tempSkillCooldown--;
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (slotCooldown[i] > 1)
                slotCooldown[i]--;
        }
        if (imitBoxerInvulnTicks > 0)
            imitBoxerInvulnTicks--;
        if (isCharging && chargeTicks < MAX_CHARGE_TICKS)
            chargeTicks++;
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        for (int i = 0; i < MAX_SLOTS; i++) {
            if (slotRoleId[i] != null) {
                tag.putString("slot" + i + "Role", slotRoleId[i].toString());
                tag.putInt("slot" + i + "Order", slotFillOrder[i]);
                tag.putInt("slot" + i + "Cd", slotCooldown[i]);
            }
        }
        tag.putInt("activeSlot", activeSlotIndex);
        tag.putInt("filledSlots", filledSlots);
        tag.putInt("nextFillOrder", nextFillOrder);
        if (tempCopiedRoleId != null) {
            tag.putString("tempRole", tempCopiedRoleId.toString());
            tag.putInt("tempUses", tempCopiedUsesRemaining);
            tag.putInt("tempCd", tempSkillCooldown);
        }
        tag.putBoolean("useTemp", useTemp);
        tag.putBoolean("isCopyMode", isCopyMode);
        tag.putInt("copyActionCd", copyActionCooldown);
        tag.putBoolean("isCharging", isCharging);
        tag.putInt("chargeTicks", chargeTicks);
        ListTag markedList = new ListTag();
        for (UUID id : markedCorpses) { markedList.add(StringTag.valueOf(id.toString())); }
        tag.put("markedCorpses", markedList);
        tag.putBoolean("imitRecPlaced", imitRecallerPlaced);
        tag.putDouble("imitRecX", imitRecallerX);
        tag.putDouble("imitRecY", imitRecallerY);
        tag.putDouble("imitRecZ", imitRecallerZ);
        tag.putInt("imitBoxerInvuln", imitBoxerInvulnTicks);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        for (int i = 0; i < MAX_SLOTS; i++) {
            String key = "slot" + i + "Role";
            if (tag.contains(key)) {
                ResourceLocation parsed = ResourceLocation.tryParse(tag.getString(key));
                slotRoleId[i] = parsed;
                if (parsed != null) {
                    slotFillOrder[i] = tag.getInt("slot" + i + "Order");
                    slotCooldown[i] = tag.getInt("slot" + i + "Cd");
                } else {
                    slotFillOrder[i] = 0;
                    slotCooldown[i] = 0;
                }
            } else {
                slotRoleId[i] = null;
                slotFillOrder[i] = 0;
                slotCooldown[i] = 0;
            }
        }
        activeSlotIndex = tag.contains("activeSlot") ? tag.getInt("activeSlot") : 0;
        if (activeSlotIndex < 0 || activeSlotIndex >= MAX_SLOTS) { activeSlotIndex = 0; }
        filledSlots = tag.contains("filledSlots") ? tag.getInt("filledSlots") : 0;
        nextFillOrder = tag.contains("nextFillOrder") ? tag.getInt("nextFillOrder") : 0;
        if (tag.contains("tempRole")) {
            ResourceLocation parsedTemp = ResourceLocation.tryParse(tag.getString("tempRole"));
            tempCopiedRoleId = parsedTemp;
            if (parsedTemp != null) {
                tempCopiedUsesRemaining = tag.getInt("tempUses");
                tempSkillCooldown = tag.getInt("tempCd");
            } else {
                tempCopiedUsesRemaining = 0;
                tempSkillCooldown = 0;
            }
        } else {
            tempCopiedRoleId = null;
            tempCopiedUsesRemaining = 0;
            tempSkillCooldown = 0;
        }
        useTemp = tag.contains("useTemp") && tag.getBoolean("useTemp");
        isCopyMode = tag.contains("isCopyMode") && tag.getBoolean("isCopyMode");
        copyActionCooldown = tag.contains("copyActionCd") ? tag.getInt("copyActionCd") : 0;
        isCharging = tag.contains("isCharging") && tag.getBoolean("isCharging");
        chargeTicks = tag.contains("chargeTicks") ? tag.getInt("chargeTicks") : 0;
        markedCorpses.clear();
        if (tag.contains("markedCorpses")) {
            ListTag markedList = tag.getList("markedCorpses", Tag.TAG_STRING);
            for (int i = 0; i < markedList.size(); i++) {
                String rawUuid = markedList.getString(i);
                try {
                    markedCorpses.add(UUID.fromString(rawUuid));
                } catch (IllegalArgumentException e) {
                    Noellesroles.LOGGER.warn("Invalid marked corpse UUID in Imitator sync NBT: {}", rawUuid, e);
                }
            }
        }
        imitRecallerPlaced = tag.contains("imitRecPlaced") && tag.getBoolean("imitRecPlaced");
        imitRecallerX = tag.contains("imitRecX") ? tag.getDouble("imitRecX") : 0;
        imitRecallerY = tag.contains("imitRecY") ? tag.getDouble("imitRecY") : 0;
        imitRecallerZ = tag.contains("imitRecZ") ? tag.getDouble("imitRecZ") : 0;
        imitBoxerInvulnTicks = tag.contains("imitBoxerInvuln") ? tag.getInt("imitBoxerInvuln") : 0;
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
