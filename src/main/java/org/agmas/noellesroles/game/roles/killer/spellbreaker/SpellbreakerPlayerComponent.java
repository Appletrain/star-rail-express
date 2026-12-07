// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.spellbreaker;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.content.entity.SilenceTotemEntity;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import java.util.UUID;
public class SpellbreakerPlayerComponent implements RoleComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<SpellbreakerPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "spellbreaker"), SpellbreakerPlayerComponent.class, SpellbreakerPlayerComponent::new);
    public static final int ABILITY_COOLDOWN = 130 * 20;
    public static final int ABILITY_DURATION = 30 * 20;
    public static final double ABILITY_RADIUS = 50.0D;
    public static final int POTION_DURATION = 15 * 20;
    public static final int HIT_SKILL_BAN_DURATION = 20 * 20;
    private final Player player;
    private UUID activeTotemUuid = null;
    public SpellbreakerPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    public static void registerEvents() {
    }
    public boolean useAbility() {
        if (!(player instanceof ServerPlayer serverPlayer) || !(player.level() instanceof ServerLevel serverLevel)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isSkillAvailable
                || !gameWorld.isRole(player, ModRoles.SPELLBREAKER)
                || !GameUtils.isPlayerAliveAndSurvival(player)) { return false; }
        if (player.hasEffect(ModEffects.SKILL_BANED) || player.hasEffect(ModEffects.SKILL_FREEZED)) { return false; }
        int affected = 0;
        AABB area = player.getBoundingBox().inflate(ABILITY_RADIUS);
        for (ServerPlayer target : serverLevel.getEntitiesOfClass(ServerPlayer.class, area,
                p -> p != serverPlayer && GameUtils.isPlayerAliveAndSurvival(p))) {
            if (target.distanceToSqr(player) > ABILITY_RADIUS * ABILITY_RADIUS || !isNonKiller(target, gameWorld)) { continue; }
            target.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, ABILITY_DURATION, 0, false, false, true));
            target.addEffect(new MobEffectInstance(ModEffects.INVENTORY_BANED, ABILITY_DURATION, 0, false, false, true));
            target.addEffect(new MobEffectInstance(ModEffects.DREAMCORE_FILTER, ABILITY_DURATION, 0, false, false, false));
            target.displayClientMessage(Component.translatable("message.noellesroles.spellbreaker.area_silenced")
                            .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            affected++;
        }
        serverLevel.playSound(null, player.blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0F, 0.7F);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.spellbreaker.ability_used", affected)
                        .withStyle(ChatFormatting.DARK_PURPLE), true);
        return true;
    }
    public static boolean consumePendingSkillFail(ServerPlayer serverPlayer) {
        if (serverPlayer == null || !serverPlayer.hasEffect(ModEffects.NEXT_SKILL_BANED)) return false;
        serverPlayer.addEffect(new MobEffectInstance(ModEffects.SKILL_BANED, HIT_SKILL_BAN_DURATION, 0, false, false, true));
        serverPlayer.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, HIT_SKILL_BAN_DURATION, 0, false, false, true));
        serverPlayer.removeEffect(ModEffects.NEXT_SKILL_BANED);
        serverPlayer.displayClientMessage(
                Component.translatable("message.noellesroles.spellbreaker.skill_failed",HIT_SKILL_BAN_DURATION/20)
                        .withStyle(ChatFormatting.RED), true);
        serverPlayer.playNotifySound(SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0F, 0.7F);
        return true;
    }
    public void setActiveTotem(SilenceTotemEntity totem) {
        if (totem == null) { return; }
        if (activeTotemUuid != null && !activeTotemUuid.equals(totem.getUUID())
                && player.level() instanceof ServerLevel serverLevel) {
            UUID prev = activeTotemUuid;
            activeTotemUuid = null;
            Entity oldEntity = serverLevel.getEntity(prev);
            if (oldEntity != null) { oldEntity.discard(); }
        }
        this.activeTotemUuid = totem.getUUID();
        sync();
    }
    public boolean isActiveTotem(UUID uuid) { return uuid != null && uuid.equals(activeTotemUuid); }
    public void clearActiveTotem(UUID uuid) {
        if (isActiveTotem(uuid)) {
            activeTotemUuid = null;
            sync();
        }
    }
    public void discardActiveTotem(ServerLevel level) {
        UUID totemId = activeTotemUuid;
        if (totemId == null) { return; }
        activeTotemUuid = null;
        Entity entity = level.getEntity(totemId);
        if (entity != null) { entity.discard(); }
        sync();
    }
    public static boolean isNonKiller(Player target, SREGameWorldComponent gameWorld) {
        return gameWorld.getRole(target) != null && !gameWorld.canUseKillerFeatures(target);
    }
    @Override public void init() {
        if (activeTotemUuid != null && player.level() instanceof ServerLevel serverLevel) {
            discardActiveTotem(serverLevel);
            return;
        }
        activeTotemUuid = null;
        sync();
    }
    @Override public void clear() { init(); }
    public void sync() {
        if (!player.level().isClientSide) { KEY.sync(player); }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (activeTotemUuid != null) { tag.putUUID("ActiveTotemUuid", activeTotemUuid); }
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        activeTotemUuid = tag.hasUUID("ActiveTotemUuid") ? tag.getUUID("ActiveTotemUuid") : null;
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
