// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.cupid;
import io.wifi.starrailexpress.contract.match.PlayerRuleEvents;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnPlayerDeath;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.alchemy.PotionContents;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.ModifierAssigned;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import pro.fazeclan.river.stupid_express.StupidExpressConfig;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.lovers.cca.LoversComponent;
import java.util.UUID;
public class CupidPlayerComponent implements RoleComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<CupidPlayerComponent> KEY = ModComponents.CUPID;
    private final Player player;
    private UUID markedPlayer;
    public CupidPlayerComponent(Player player) { this.player = player; }
    public static void registerEvents() {
        OnPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (!(victim instanceof ServerPlayer deadPlayer)) { return; }
            clearMarksPointingTo(deadPlayer);
            CupidPlayerComponent ownComponent = KEY.getNullable(deadPlayer);
            if (ownComponent != null) { ownComponent.clearMark(); }
        });
        ModifierAssigned.EVENT.register((player, modifier) -> {
            if (modifier.equals(SEModifiers.LOVERS) && player instanceof ServerPlayer lover) { clearMarksPointingTo(lover); }
        });
    }
    public static boolean handleArrowHit(Arrow arrow, ServerPlayer shooter, ServerPlayer target) {
        if (arrow == null || shooter == null || target == null) { return false; }
        if (!isRegenerationArrow(arrow)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(shooter.serverLevel());
        if (gameWorld == null || !gameWorld.isRunning() || !gameWorld.isRole(shooter, ModRoles.CUPID)) { return false; }
        if (!GameUtils.isPlayerAliveAndSurvival(shooter) || shooter.hasEffect(ModEffects.SAFE_TIME)) { return false; }
        if (shooter.serverLevel() != target.serverLevel()) { return false; }
        KEY.get(shooter).tryMarkOrLink(target);
        arrow.discard();
        return true;
    }
    private static boolean isRegenerationArrow(Arrow arrow) {
        PotionContents contents = arrow.getPickupItemStackOrigin()
                .getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
        for (MobEffectInstance effect : contents.getAllEffects()) {
            if (effect.getEffect().equals(MobEffects.REGENERATION)) { return true; }
        }
        return false;
    }
    private static void clearMarksPointingTo(ServerPlayer target) {
        for (ServerPlayer player : target.serverLevel().players()) {
            CupidPlayerComponent component = KEY.getNullable(player);
            if (component != null && target.getUUID().equals(component.markedPlayer)) { component.clearMark(); }
        }
    }
    private static boolean canBecomeLover(ServerPlayer candidate, ServerLevel level, WorldModifierComponent modifiers) {
        if (candidate == null || candidate.serverLevel() != level
                || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(candidate)) {
            return false;
        }
        if (modifiers.isModifier(candidate, SEModifiers.LOVERS)
                || modifiers.isModifier(candidate, SEModifiers.SPLIT_PERSONALITY)) {
            return false;
        }
        LoversComponent loversComp = LoversComponent.KEY.getNullable(candidate);
        if (loversComp != null && loversComp.isLover()) { return false; }
        SRERole role = SREGameWorldComponent.KEY.get(level).getRole(candidate);
        if (role == null) { return false; }
        if (SEModifiers.LOVERS.cannotBeAppliedTo != null && SEModifiers.LOVERS.cannotBeAppliedTo.contains(role)) {
            return false;
        }
        return true;
    }
    private void tryMarkOrLink(ServerPlayer target) {
        if (!(player instanceof ServerPlayer cupid)) { return; }
        ServerLevel level = cupid.serverLevel();
        if (target.equals(cupid)) { return; }
        var guard = PlayerRuleEvents.ALLOW_TARGET.invoker();
        if (!guard.allow(cupid, target, PlayerRuleEvents.Interaction.CUPID_LINK)) return;
        if (markedPlayer != null && level.getPlayerByUUID(markedPlayer) instanceof ServerPlayer first
                && !guard.allow(cupid, first, PlayerRuleEvents.Interaction.CUPID_LINK)) {
            clearMark();
            return;
        }
        WorldModifierComponent modifiers = WorldModifierComponent.KEY.get(level);
        if (!canBecomeLover(target, level, modifiers)) {
            clearMarkIfTarget(target.getUUID());
            return;
        }
        ServerPlayer firstTarget = getValidMarkedPlayer(cupid, modifiers);
        if (firstTarget == null) {
            setMarkedPlayer(target.getUUID());
            target.displayClientMessage(Component.translatable("message.noellesroles.cupid.marked")
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
            return;
        }
        if (firstTarget.getUUID().equals(target.getUUID())) { return; }
        if (bindLovers(firstTarget, target, modifiers)) {
            clearMark();
            cupid.displayClientMessage(Component.translatable("message.noellesroles.cupid.linked",
                    firstTarget.getDisplayName(), target.getDisplayName()).withStyle(ChatFormatting.GOLD), true);
        }
    }
    private ServerPlayer getValidMarkedPlayer(ServerPlayer cupid, WorldModifierComponent modifiers) {
        if (markedPlayer == null) { return null; }
        Player target = cupid.level().getPlayerByUUID(markedPlayer);
        if (!(target instanceof ServerPlayer serverTarget)
                || !canBecomeLover(serverTarget, cupid.serverLevel(), modifiers)) {
            clearMark();
            return null;
        }
        return serverTarget;
    }
    private boolean bindLovers(ServerPlayer first, ServerPlayer second, WorldModifierComponent modifiers) {
        if (first == null || second == null || first.equals(second)) { return false; }
        ServerLevel level = first.serverLevel();
        if (!canBecomeLover(first, level, modifiers) || !canBecomeLover(second, level, modifiers)) {
            return false;
        }
        modifiers.addModifier(first.getUUID(), SEModifiers.LOVERS, false);
        modifiers.addModifier(second.getUUID(), SEModifiers.LOVERS, false);
        modifiers.sync();
        LoversComponent firstLover = LoversComponent.KEY.get(first);
        LoversComponent secondLover = LoversComponent.KEY.get(second);
        firstLover.setLoverAndSync(second.getUUID());
        secondLover.setLoverAndSync(first.getUUID());
        notifyBoundLover(first, second);
        notifyBoundLover(second, first);
        clearMarksPointingTo(first);
        clearMarksPointingTo(second);
        return true;
    }
    private static void notifyBoundLover(ServerPlayer receiver, ServerPlayer partner) {
        boolean knowImmediately = StupidExpressConfig.instance().modifiersSection.loversSection.loversKnowImmediately;
        Component msg = knowImmediately
                ? Component.translatable("tip.stupid_express.lovers.partner", partner.getDisplayName())
                        .withStyle(ChatFormatting.LIGHT_PURPLE)
                : Component.translatable("hud.stupid_express.lovers.notification")
                        .withStyle(ChatFormatting.LIGHT_PURPLE);
        receiver.displayClientMessage(msg, false);
        receiver.playNotifySound(SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.7f, 1.2f);
    }
    private void clearMarkIfTarget(UUID target) {
        if (target != null && target.equals(markedPlayer)) { clearMark(); }
    }
    public void setMarkedPlayer(UUID markedPlayer) {
        this.markedPlayer = markedPlayer;
        sync();
    }
    public void clearMark() {
        this.markedPlayer = null;
        sync();
    }
    public void sync() { KEY.sync(player); }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        markedPlayer = null;
        sync();
    }
    @Override public void clear() { init(); }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (markedPlayer != null) { tag.putUUID("MarkedPlayer", markedPlayer); }
    }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        markedPlayer = tag.contains("MarkedPlayer") ? tag.getUUID("MarkedPlayer") : null;
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        writeToSyncNbt(tag, registryLookup);
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        readFromSyncNbt(tag, registryLookup);
    }
}
