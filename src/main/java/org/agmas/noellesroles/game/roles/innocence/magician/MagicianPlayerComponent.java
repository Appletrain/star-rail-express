// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.magician;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.RoleVisibilityService;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.TriggerStatusBarPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.touhou.THLostForestRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import java.util.ArrayList;
import java.util.Collections;
public class MagicianPlayerComponent implements RoleComponent, ServerTickingComponent {
    private static final int BLACKOUT_NIGHT_VISION_DURATION_TICKS = 260;
    private static final int BLACKOUT_NIGHT_VISION_REFRESH_THRESHOLD_TICKS = 220;
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<MagicianPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "magician"), MagicianPlayerComponent.class, MagicianPlayerComponent::new);
    private final Player player;
    public ResourceLocation disguiseRoleId = null;
    private boolean blackoutNightVisionGranted = false;
    @Override public Player getPlayer() { return player; }
    public MagicianPlayerComponent(Player player) { this.player = player; }
    public static void registerVisibility() {
        for (var role : java.util.List.of(ModRoles.MAGICIAN_ID, THLostForestRoles.KAGUYA_ID)) {
            RoleVisibilityService.registerDisguise(role, target -> {
                var state = KEY.getNullable(target);
                return state == null || state.disguiseRoleId == null ? null : TMMRoles.ROLES.get(state.disguiseRoleId);
            });
        }
    }
    private static boolean isWearingWorkingNightGlasses(ServerPlayer serverPlayer) {
        ItemStack head = serverPlayer.getItemBySlot(EquipmentSlot.HEAD);
        return head.is(ModItems.NIGHT_VISION_GLASSES) && head.getDamageValue() < head.getMaxDamage();
    }
    public static void syncBlackoutEffects(ServerPlayer serverPlayer, boolean blackoutActive) {
        if (serverPlayer == null) { return; }
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(serverPlayer.level());
        boolean eligible = blackoutActive && gw.isRunning()
                && gw.isRole(serverPlayer, ModRoles.MAGICIAN)
                && GameUtils.isPlayerAliveAndSurvival(serverPlayer);
        MagicianPlayerComponent comp = eligible ? KEY.get(serverPlayer) : KEY.getNullable(serverPlayer);
        if (eligible) {
            serverPlayer.removeEffect(MobEffects.DARKNESS);
            serverPlayer.removeEffect(MobEffects.BLINDNESS);
            MobEffectInstance currentNv = serverPlayer.getEffect(MobEffects.NIGHT_VISION);
            if (currentNv == null
                    || (!currentNv.isInfiniteDuration() && currentNv.getDuration() < BLACKOUT_NIGHT_VISION_REFRESH_THRESHOLD_TICKS)) {
                serverPlayer.addEffect(new MobEffectInstance(
                        MobEffects.NIGHT_VISION, BLACKOUT_NIGHT_VISION_DURATION_TICKS, 0, false, false, false));
            }
            if (comp != null) { comp.blackoutNightVisionGranted = true; }
        } else if (comp != null && comp.blackoutNightVisionGranted) {
            comp.blackoutNightVisionGranted = false;
            if (!isWearingWorkingNightGlasses(serverPlayer)) {
                serverPlayer.removeEffect(MobEffects.NIGHT_VISION);
            }
        }
    }
    @Override public boolean shouldSyncWith(ServerPlayer sp) { return player == sp; }
    public boolean startFakePsycho() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return false; }
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (!gameWorldComponent.isRunning() || !gameWorldComponent.isSkillAvailable
                || !gameWorldComponent.isRole(serverPlayer, ModRoles.MAGICIAN)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        var psychoComponent = SREPlayerPsychoComponent.KEY.get(serverPlayer);
        if (psychoComponent == null) { return false; }
        if (psychoComponent.psychoTicks > 0) { return false; }
        if (!RoleUtils.insertStackInFreeSlot(serverPlayer, ModItems.FAKE_BAT.getDefaultInstance())) { return false; }
        psychoComponent.setPsychoTicks(GameConstants.getPsychoTimer());
        psychoComponent.setArmour(GameConstants.getPsychoModeArmour());
        gameWorldComponent.setPsychosActive(gameWorldComponent.getPsychosActive() + 1);
        ServerPlayNetworking.send(serverPlayer, new TriggerStatusBarPayload("Psycho"));
        sync();
        return true;
    }
    public ResourceLocation getDisguiseRoleId() { return disguiseRoleId; }
    public void startDisguiseRandomRole() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return; }
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (!gameWorldComponent.isRunning()
                || !(gameWorldComponent.isRole(serverPlayer, ModRoles.MAGICIAN)
                        || gameWorldComponent.isRole(serverPlayer, THLostForestRoles.KAGUYA))
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return;
        }
        ArrayList<ResourceLocation> killerRoles = new ArrayList<>();
        killerRoles.add(ModRoles.MORPHLING_ID);
        killerRoles.add(ModRoles.BLOOD_FEUDIST_ID);
        killerRoles.add(ModRoles.WATCHER_ID);
        killerRoles.add(ModRoles.EXECUTIONER_ID);
        killerRoles.add(ModRoles.SWAPPER_ID);
        killerRoles.add(ModRoles.IMITATOR_ID);
        killerRoles.add(ModRoles.PARTY_KILLER_ID);
        killerRoles.add(ModRoles.STALKER_ID);
        killerRoles.add(ModRoles.BANDIT_ID);
        killerRoles.add(ModRoles.CLEANER_ID);
        killerRoles.add(ModRoles.TRAPPER_ID);
        killerRoles.add(ModRoles.INSANE_KILLER_ID);
        killerRoles.add(ModRoles.PHANTOM_ID);
        killerRoles.add(SERoles.AVARICIOUS.identifier());
        killerRoles.add(ModRoles.DELAYER_ID);
        killerRoles.add(ModRoles.SILENCER_ID);
        killerRoles.add(ModRoles.SKINCRAWLER_ID);
        killerRoles.add(ModRoles.EXAMPLER_ID);
        killerRoles.add(ModRoles.YOULU_ID);
        killerRoles.add(ModRoles.WARLOCK_ID);
        if (killerRoles.isEmpty()) { killerRoles.add(TMMRoles.KILLER.identifier()); }
        if (!killerRoles.isEmpty()) {
            Collections.shuffle(killerRoles);
            ResourceLocation disguiseRole = killerRoles.getFirst();
            this.setDisguiseRoleId(disguiseRole);
            player.displayClientMessage(Component.translatable("message.magician.you_are_playing_as")
                    .append(Component.translatable("announcement.star.role." + disguiseRole.getPath()))
                    .withStyle(ChatFormatting.GOLD), true);
            SRE.LOGGER.info("Player {} is disguising role {}", player.getScoreboardName(), disguiseRole);
        }
    }
    public void setDisguiseRoleId(ResourceLocation roleId) {
        if (player == null || player.level().isClientSide()) { return; }
        this.disguiseRoleId = roleId;
        this.sync();
        SREGameWorldComponent.KEY.get(player.level()).syncRoles();
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return; }
        // Assignment may precede the switch out of spectator mode. Retry until assigned.
        if (disguiseRoleId == null
                && SREGameWorldComponent.KEY.get(serverPlayer.level()).getGameStatus()
                        == SREGameWorldComponent.GameStatus.ACTIVE) {
            startDisguiseRandomRole();
        }
        SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.getNullable(serverPlayer.level());
        syncBlackoutEffects(serverPlayer, blackout != null && blackout.isBlackoutActive());
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (tag.contains("DisguiseRoleId")) {
            this.disguiseRoleId = ResourceLocation.tryParse(tag.getString("DisguiseRoleId"));
        } else { this.disguiseRoleId = null; }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (this.disguiseRoleId != null) { tag.putString("DisguiseRoleId", this.disguiseRoleId.toString()); }
    }
    @Override public void init() {
        disguiseRoleId = null;
        if (blackoutNightVisionGranted) {
            blackoutNightVisionGranted = false;
            if (player instanceof ServerPlayer serverPlayer && !isWearingWorkingNightGlasses(serverPlayer)) {
                serverPlayer.removeEffect(MobEffects.NIGHT_VISION);
            }
        }
        sync();
    }
    public void sync() {
        if (this.player != null && !this.player.level().isClientSide()) { KEY.sync(this.player); }
    }
    @Override public void clear() { this.init(); }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
