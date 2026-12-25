// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.mafia;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.CustomWinnerRole;
import io.wifi.starrailexpress.api.EggRole;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TouhouRole;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SRERoleDataPlayerComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.contract.economy.EconomyEvents;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.ShopPurchaseVerdict;
import io.wifi.starrailexpress.contract.match.MatchCheckpointEvents;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.OnGameEnd;
import io.wifi.starrailexpress.event.OnRevolverUsed;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.network.ServerPacketPreconditions;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import io.wifi.starrailexpress.game.ServerDisconnect;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.harpymodloader.events.ModdedRoleRemoved;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.NRSounds;
import org.agmas.noellesroles.init.RoleInitialItems;
import org.agmas.noellesroles.packet.MafiaActionC2SPacket;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
public final class MafiaManager {
    private record SavedMemberRoleState(
            SRERole role,
            CompoundTag roleDataSnapshot,
            CompoundTag abilitySnapshot,
            @Nullable ComponentKey<? extends RoleComponent> roleComponentKey,
            @Nullable CompoundTag roleComponentNbt,
            @Nullable CompoundTag roleComponentSyncNbt) {
        SavedMemberRoleState deepCopy() {
            return new SavedMemberRoleState(
                    role,
                    roleDataSnapshot == null ? null : roleDataSnapshot.copy(),
                    abilitySnapshot == null ? null : abilitySnapshot.copy(),
                    roleComponentKey,
                    roleComponentNbt == null ? null : roleComponentNbt.copy(),
                    roleComponentSyncNbt == null ? null : roleComponentSyncNbt.copy());
        }
    }
    private record PendingOfflineRestore(
            SRERole mafiaRole,
            SRERole prevRole,
            @Nullable SavedMemberRoleState savedState) {
        PendingOfflineRestore deepCopy() {
            return new PendingOfflineRestore(mafiaRole, prevRole, savedState == null ? null : savedState.deepCopy());
        }
    }
    private record MafiaCheckpointSnapshot(
            Map<UUID, UUID> godfatherByMember,
            Map<UUID, SRERole> previousRoleByMember,
            Map<UUID, SavedMemberRoleState> savedStateByMember,
            Map<UUID, PendingOfflineRestore> pendingOfflineRestores) {}
    private static final Map<UUID, UUID> godfatherByMember = new HashMap<>();
    private static final Map<UUID, SRERole> previousRoleByMember = new HashMap<>();
    private static final Map<UUID, SavedMemberRoleState> savedStateByMember = new HashMap<>();
    private static final Map<UUID, PendingOfflineRestore> pendingOfflineRestores = new HashMap<>();
    private static final Map<UUID, MafiaCheckpointSnapshot> checkpointSnapshots = new HashMap<>();
    private static final String MAFIA_SHOP_TAG = "sre_mafia_shop_item";
    public static void register() {
        PayloadTypeRegistry.playC2S().register(MafiaActionC2SPacket.ID, MafiaActionC2SPacket.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(MafiaActionC2SPacket.ID, (payload, context) -> context.server().execute(
                        () -> handleAction(context.player(), payload.action(), payload.target(), payload.rolePath())));
        OnRevolverUsed.EVENT.register((player, target) -> {
            if (SREGameWorldComponent.KEY.get(player.level()).isRunning()
                    && GameUtils.isPlayerAliveAndSurvival(player)
                    && isGodfather(player)
                    && player.getMainHandItem().is(TMMItems.DERRINGER)) {
                consumeBullet(player);
            }
        });
        GameUtils.CustomWinnersPredicates.add(entry -> {
            if (entry != null && io.wifi.starrailexpress.game.WinnerIds.matches(ModRoles.GODFATHER.identifier(), entry.getValue())
                    && entry.getKey() instanceof ServerPlayer sp) {
                return isMafiaMember(sp);
            }
            return false;
        });
        AllowPlayerDeathWithKiller.EVENT.register((victim, killer, deathReason) -> {
            if (deathReason != null && deathReason.equals(GameConstants.DeathReasons.FELL_OUT_OF_TRAIN))
                return true;
            if (killer instanceof ServerPlayer sk && victim instanceof ServerPlayer sv) {
                if (SREGameWorldComponent.KEY.get(sv.level()).isRunning()
                        && isMafiaMember(sk) && isMafiaMember(sv))
                    return false;
            }
            return true;
        });
        EconomyEvents.BEFORE_SHOP_PURCHASE.register((context, verdict) -> {
            ServerPlayer sp = context.buyer();
            if (sp == null || !SREGameWorldComponent.KEY.get(sp.level()).isRunning() || sp.isSpectator()) {
                return verdict;
            }
            if (!isMafiaMember(sp) || isGodfather(sp)) {
                return verdict;
            }
            if (!(verdict instanceof ShopPurchaseVerdict.AllowStandardItem standard)
                    || standard.grantedStack().isEmpty()) {
                return verdict;
            }
            Item targetItem = standard.grantedStack().getItem();
            if (SREPlayerShopComponent.isInstantSkillItem(targetItem)) {
                return verdict;
            }
            // 杀手小刀走 KillerKnifeShopEntry#onBuy（含耐久刷新与首购折扣），通过买前槽位快照 + 买后差分打标；
            // 其余标准商品直接给待交付 ItemStack 预打标签，避免误标原背包已有武器/炼金药水或与原可堆叠手雷合并。
            if (targetItem == TMMItems.KNIFE) {
                if (context.afterSuccess() != null) {
                    List<ItemStack> beforeSlots = snapshotInventory(sp);
                    context.afterSuccess().accept(() -> markNewlyPurchasedSlots(sp, beforeSlots, targetItem));
                }
                return verdict;
            }
            ItemStack tagged = standard.grantedStack().copy();
            markAsMafiaShopItem(tagged);
            return new ShopPurchaseVerdict.AllowStandardItem(
                    standard.finalPrice(), tagged, standard.postPurchaseCooldownTicks());
        });
        ModdedRoleRemoved.EVENT.register((player, oldRole) -> {
            if (!(player instanceof ServerPlayer sp)) return;
            if (ModRoles.GODFATHER.equals(oldRole)) {
                onGodfatherDeath(sp);
            } else if (oldRole != null && oldRole.isMafiaTeam()) {
                // 亡命徒时刻内的角色变动会被回溯，不可提前清除家族成员映射与还原快照
                if (RefugeeComponent.KEY.get(sp.level()).isAnyRevivals) { return; }
                UUID memberId = sp.getUUID();
                UUID gfId = godfatherByMember.remove(memberId);
                previousRoleByMember.remove(memberId);
                savedStateByMember.remove(memberId);
                pendingOfflineRestores.remove(memberId);
                if (gfId != null && sp.server != null) {
                    ServerPlayer gf = sp.server.getPlayerList().getPlayer(gfId);
                    if (gf != null) {
                        GodfatherComponent gfComp = GodfatherComponent.KEY.getNullable(gf);
                        if (gfComp != null) {
                            gfComp.familyMembers.remove(memberId);
                            gfComp.sync();
                        }
                    }
                }
            }
        });
        MatchCheckpointEvents.CAPTURED.register((windowId, level) -> {
            if (windowId != null) {
                checkpointSnapshots.put(windowId, captureCheckpointSnapshot());
            }
        });
        MatchCheckpointEvents.RESTORED.register((windowId, level, restoredPlayers) -> {
            MafiaCheckpointSnapshot snapshot = windowId == null ? null : checkpointSnapshots.remove(windowId);
            if (snapshot != null) {
                restoreCheckpointSnapshot(snapshot);
            }
        });
        MatchCheckpointEvents.DISCARDED.register((windowId, level) -> {
            if (windowId != null) {
                checkpointSnapshots.remove(windowId);
            }
        });
        ServerDisconnect.round((handler, server) -> {
            ServerPlayer sp = handler.getPlayer();
            if (sp == null) return;
            if (SREGameWorldComponent.KEY.get(sp.level()).isRunning() && isGodfather(sp)) {
                onGodfatherDeath(sp);
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer sp = handler.getPlayer();
            if (sp == null) return;
            PendingOfflineRestore pending = pendingOfflineRestores.remove(sp.getUUID());
            if (pending != null) {
                ModdedRoleRemoved.EVENT.invoker().removeModdedRole(sp, pending.mafiaRole());
                RoleInitialItems.reclaimInitialItems(sp, pending.mafiaRole());
                clearMafiaShopItems(sp);
                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(sp.level());
                if (gameWorld != null && gameWorld.isRunning()
                        && gameWorld.isRole(sp, pending.prevRole())) {
                    restoreMemberRoleState(sp, pending.savedState());
                }
                sp.getInventory().setChanged();
                sp.containerMenu.broadcastChanges();
            }
        });
        GameInitializeEvent.EVENT.register((serverLevel, gameWorldComponent, players) -> clearAll());
        OnGameEnd.EVENT.register((serverLevel, gameWorldComponent) -> clearAll());
    }
    private static List<ItemStack> snapshotInventory(ServerPlayer player) {
        var inv = player.getInventory();
        int size = inv.getContainerSize();
        List<ItemStack> snap = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            snap.add(inv.getItem(i).copy());
        }
        return snap;
    }
    private static void markNewlyPurchasedSlots(ServerPlayer player, List<ItemStack> beforeSlots, Item targetItem) {
        var inv = player.getInventory();
        int size = Math.min(inv.getContainerSize(), beforeSlots.size());
        boolean changed = false;
        for (int i = 0; i < size; i++) {
            ItemStack after = inv.getItem(i);
            if (after.isEmpty() || after.getItem() != targetItem || isMafiaShopItem(after)) {
                continue;
            }
            ItemStack before = beforeSlots.get(i);
            if (before.isEmpty() || before.getItem() != targetItem) {
                markAsMafiaShopItem(after);
                changed = true;
            } else if (after.getCount() > before.getCount()) {
                int delta = after.getCount() - before.getCount();
                ItemStack taggedDelta = after.copyWithCount(delta);
                markAsMafiaShopItem(taggedDelta);
                after.setCount(before.getCount());
                RoleUtils.giveOrDropItem(player, taggedDelta);
                changed = true;
            }
        }
        if (changed) {
            inv.setChanged();
            player.containerMenu.broadcastChanges();
        }
    }
    private static MafiaCheckpointSnapshot captureCheckpointSnapshot() {
        Map<UUID, SavedMemberRoleState> copiedStates = new HashMap<>(savedStateByMember.size());
        savedStateByMember.forEach((id, st) -> copiedStates.put(id, st == null ? null : st.deepCopy()));
        Map<UUID, PendingOfflineRestore> copiedOffline = new HashMap<>(pendingOfflineRestores.size());
        pendingOfflineRestores.forEach((id, st) -> copiedOffline.put(id, st == null ? null : st.deepCopy()));
        return new MafiaCheckpointSnapshot(
                new HashMap<>(godfatherByMember),
                new HashMap<>(previousRoleByMember),
                copiedStates,
                copiedOffline);
    }
    private static void restoreCheckpointSnapshot(MafiaCheckpointSnapshot snapshot) {
        godfatherByMember.clear();
        godfatherByMember.putAll(snapshot.godfatherByMember());
        previousRoleByMember.clear();
        previousRoleByMember.putAll(snapshot.previousRoleByMember());
        savedStateByMember.clear();
        snapshot.savedStateByMember().forEach((id, st) -> savedStateByMember.put(id, st == null ? null : st.deepCopy()));
        pendingOfflineRestores.clear();
        snapshot.pendingOfflineRestores().forEach((id, st) -> pendingOfflineRestores.put(id, st == null ? null : st.deepCopy()));
    }
    private static SavedMemberRoleState captureMemberRoleState(ServerPlayer target, SRERole prevRole) {
        HolderLookup.Provider lookup = target.registryAccess();
        CompoundTag roleDataSnapshot = SRERoleDataPlayerComponent.KEY.get(target).captureServerSnapshot(lookup);
        CompoundTag abilitySnapshot = new CompoundTag();
        SREAbilityPlayerComponent.KEY.get(target).writeToSyncNbt(abilitySnapshot, lookup);
        ComponentKey<? extends RoleComponent> roleComponentKey = null;
        CompoundTag roleComponentNbt = null;
        CompoundTag roleComponentSyncNbt = null;
        if (prevRole != null) {
            ComponentKey<? extends RoleComponent> ck = prevRole.getComponentKey();
            if (ck != null && ck != SREAbilityPlayerComponent.KEY) {
                RoleComponent rc = ck.getNullable(target);
                if (rc != null) {
                    roleComponentKey = ck;
                    CompoundTag nbt = new CompoundTag();
                    rc.writeToNbt(nbt, lookup);
                    if (!nbt.isEmpty()) { roleComponentNbt = nbt; }
                    CompoundTag syncNbt = new CompoundTag();
                    rc.writeToSyncNbt(syncNbt, lookup);
                    if (!syncNbt.isEmpty()) { roleComponentSyncNbt = syncNbt; }
                }
            }
        }
        return new SavedMemberRoleState(prevRole, roleDataSnapshot, abilitySnapshot,
                roleComponentKey, roleComponentNbt, roleComponentSyncNbt);
    }
    private static void restoreMemberRoleState(ServerPlayer member, @Nullable SavedMemberRoleState saved) {
        if (saved == null) { return; }
        HolderLookup.Provider lookup = member.registryAccess();
        if (saved.roleDataSnapshot() != null) {
            SRERoleDataPlayerComponent.KEY.get(member).restoreServerSnapshot(saved.roleDataSnapshot().copy(), lookup);
        }
        if (saved.roleComponentKey() != null) {
            RoleComponent rc = saved.roleComponentKey().getNullable(member);
            if (rc != null) {
                if (saved.roleComponentNbt() != null) {
                    rc.readFromNbt(saved.roleComponentNbt().copy(), lookup);
                }
                if (saved.roleComponentSyncNbt() != null) {
                    rc.readFromSyncNbt(saved.roleComponentSyncNbt().copy(), lookup);
                }
                saved.roleComponentKey().sync(member);
            }
        }
        if (saved.abilitySnapshot() != null) {
            SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(member);
            ability.readFromSyncNbt(saved.abilitySnapshot().copy(), lookup);
            ability.sync();
        }
    }
    private static void handleAction(ServerPlayer player, int action, UUID target, String rolePath) {
        if (player == null || player.server == null)
            return;
        if (!ServerPacketPreconditions.canUseRoleSkill(player, ModRoles.GODFATHER, true, true))
            return;
        if (target == null || target.equals(player.getUUID()))
            return;
        ServerPlayer tgt = player.server.getPlayerList().getPlayer(target);
        if (tgt == null || tgt.level() != player.level() || !GameUtils.isPlayerAliveAndSurvival(tgt))
            return;
        var comp = GodfatherComponent.KEY.get(player);
        long now = player.level().getGameTime();
        if (action == MafiaActionC2SPacket.RECRUIT_ROLE) {
            if (rolePath == null || rolePath.isBlank()) {
                player.displayClientMessage(Component.translatable("message.noellesroles.godfather.cannot_recruit"), true);
                return;
            }
            SRERole newRole = RoleUtils.getRole(rolePath);
            if (newRole == null || !newRole.isMafiaTeam() || newRole.identifier().equals(ModRoles.GODFATHER.identifier())) {
                player.displayClientMessage(Component.translatable("message.noellesroles.godfather.cannot_recruit"), true);
                return;
            }
            if (now < comp.recruitCooldownUntil)
                return;
            if (comp.familyMembers.size() >= comp.recruitLimit)
                return;
            int maxRange = NoellesRolesConfig.HANDLER.instance().mafiaRecruitRange;
            if (maxRange > 0 && player.distanceToSqr(tgt) > (double) maxRange * maxRange) {
                player.displayClientMessage(Component.translatable("message.noellesroles.godfather.cannot_recruit"), true);
                return;
            }
            if (!player.hasLineOfSight(tgt)) {
                player.displayClientMessage(Component.translatable("message.noellesroles.godfather.cannot_recruit"), true);
                return;
            }
            if (!isRecruitable(tgt)) {
                player.displayClientMessage(Component.translatable("message.noellesroles.godfather.cannot_recruit"), true);
                return;
            }
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(tgt.level());
            SRERole prevRole = gameWorld.getRole(tgt);
            SavedMemberRoleState savedState = captureMemberRoleState(tgt, prevRole);
            RoleUtils.changeRole(tgt, newRole);
            if (gameWorld.getRole(tgt) != newRole) {
                player.displayClientMessage(Component.translatable("message.noellesroles.godfather.cannot_recruit"), true);
                return;
            }
            previousRoleByMember.put(target, prevRole);
            savedStateByMember.put(target, savedState);
            godfatherByMember.put(target, player.getUUID());
            comp.familyMembers.add(target);
            comp.recruitCooldownUntil = now + comp.recruitCooldownSeconds * 20L;
            comp.sync();
            RoleUtils.sendWelcomeAnnouncement(tgt, newRole);
            player.displayClientMessage(
                    Component.translatable("message.noellesroles.godfather.recruit_success",
                            tgt.getDisplayName(), Component.translatable("announcement.star.role." + newRole.getIdentifier().getPath()))
                            .withStyle(net.minecraft.ChatFormatting.GREEN), true);
        }
    }
    public static boolean isRecruitable(ServerPlayer p) {
        var role = SREGameWorldComponent.KEY.get(p.level()).getRole(p);
        if (role == null || !role.canBeRandomed())
            return false;
        if (role.isMafiaTeam() || role.isOtherModeRole())
            return false;
        if (role instanceof EggRole || role instanceof TouhouRole || role instanceof CustomWinnerRole)
            return false;
        if (role == ModRoles.PUPPETEER || role == ModRoles.AMON || role == ModRoles.DOOMED_SINNER)
            return false;
        var worldMods = WorldModifierComponent.KEY.getNullable(p.level());
        if (worldMods != null && (worldMods.isModifier(p, SEModifiers.SPLIT_PERSONALITY)
                || worldMods.isModifier(p, SEModifiers.BLACK_WHITE)))
            return false;
        var puppeteer = org.agmas.noellesroles.component.ModComponents.PUPPETEER.getNullable(p);
        if (puppeteer != null && puppeteer.isControllingPuppet)
            return false;
        return true;
    }
    public static boolean isGodfather(ServerPlayer p) {
        return SREGameWorldComponent.KEY.get(p.level()).isRole(p, ModRoles.GODFATHER);
    }
    public static boolean isParasol(ServerPlayer p) {
        return SREGameWorldComponent.KEY.get(p.level()).isRole(p, ModRoles.PARASOL);
    }
    public static boolean isMafiaMember(ServerPlayer p) {
        var role = SREGameWorldComponent.KEY.get(p.level()).getRole(p);
        return role != null && role.isMafiaTeam();
    }
    public static void onGodfatherDeath(ServerPlayer godfather) {
        if (godfather == null || godfather.server == null) { return; }
        // 亡命徒时刻死亡会被回溯，不可提前清除家族映射与成员状态
        if (RefugeeComponent.KEY.get(godfather.level()).isAnyRevivals) { return; }
        UUID gfId = godfather.getUUID();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(godfather.level());
        GodfatherComponent gfComp = GodfatherComponent.KEY.getNullable(godfather);
        if (gfComp != null && !gfComp.familyMembers.isEmpty()) {
            gfComp.familyMembers.clear();
            gfComp.sync();
        }
        for (UUID memberId : new ArrayList<>(godfatherByMember.keySet())) {
            if (!gfId.equals(godfatherByMember.get(memberId))) { continue; }
            godfatherByMember.remove(memberId);
            SRERole prevRole = previousRoleByMember.remove(memberId);
            SavedMemberRoleState savedState = savedStateByMember.remove(memberId);
            if (prevRole == null) { continue; }
            ServerPlayer member = godfather.server.getPlayerList().getPlayer(memberId);
            if (member != null) {
                SRERole currentRole = gameWorld.getRole(member);
                if (currentRole != null && currentRole.isMafiaTeam()) {
                    // 清理教徒专属状态与商店物品，然后以静默恢复模式切回原职业，避免重发初始道具与重置原职业状态
                    ModdedRoleRemoved.EVENT.invoker().removeModdedRole(member, currentRole);
                    RoleInitialItems.reclaimInitialItems(member, currentRole);
                    clearMafiaShopItems(member);
                    if (GameUtils.isPlayerAliveAndSurvival(member)) {
                        RoleUtils.changeRole(member, prevRole, true, false, false, true);
                    } else {
                        SRE.REPLAY_MANAGER.recordPlayerRoleChange(memberId, currentRole, prevRole);
                        gameWorld.addRole(memberId, prevRole, true);
                    }
                    restoreMemberRoleState(member, savedState);
                }
            } else {
                SRERole currentRole = gameWorld.getRole(memberId);
                if (currentRole != null && currentRole.isMafiaTeam()) {
                    SRE.REPLAY_MANAGER.recordPlayerRoleChange(memberId, currentRole, prevRole);
                    gameWorld.addRole(memberId, prevRole, true);
                    pendingOfflineRestores.put(memberId, new PendingOfflineRestore(currentRole, prevRole, savedState));
                }
            }
        }
    }
    public static int getLoadedBullets(ServerPlayer godfather) { return GodfatherComponent.KEY.get(godfather).loadedBullets; }
    public static int getMaxLoadedBullets(ServerPlayer godfather) {
        return GodfatherComponent.KEY.get(godfather).maxLoadedBullets;
    }
    public static void consumeBullet(ServerPlayer godfather) {
        var comp = GodfatherComponent.KEY.get(godfather);
        if (comp.loadedBullets > 0) {
            comp.loadedBullets--;
            comp.sync();
        }
        syncDerringerUsed(godfather, comp.loadedBullets > 0);
    }
    public static boolean tryLoadBullet(ServerPlayer godfather) {
        var comp = GodfatherComponent.KEY.get(godfather);
        if (comp.loadedBullets >= comp.maxLoadedBullets)
            return false;
        comp.loadedBullets++;
        comp.sync();
        syncDerringerUsed(godfather, true);
        return true;
    }
    private static void syncDerringerUsed(ServerPlayer godfather, boolean hasBullets) {
        for (var list : godfather.getInventory().compartments) {
            for (var stack : list) {
                if (stack.is(TMMItems.DERRINGER)) {
                    stack.set(SREDataComponentTypes.USED, !hasBullets);
                    return;
                }
            }
        }
    }
    public static void playSpawnSound(ServerPlayer godfather) {
        for (var p : godfather.serverLevel().players()) {
            if (p != null) { p.playNotifySound(NRSounds.MAFIA, SoundSource.MASTER, 1.0F, 1.0F); }
        }
    }
    public static boolean checkMafiaVictory(ServerLevel level) {
        if (!SREGameWorldComponent.KEY.get(level).isRunning()) { return false; }
        int alive = 0, mafiaAlive = 0;
        for (ServerPlayer p : level.players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p))
                continue;
            alive++;
            if (isMafiaMember(p))
                mafiaAlive++;
        }
        if (mafiaAlive > 0 && alive == mafiaAlive) {
            RoleUtils.customWinnerWin(level, WinStatus.CUSTOM, ModRoles.GODFATHER.identifier().toString(), java.util.OptionalInt.of(ModRoles.GODFATHER.color()));
            return true;
        }
        return false;
    }
    public static boolean shouldPreventGameEnd(ServerLevel level) {
        for (ServerPlayer p : level.players())
            if (GameUtils.isPlayerAliveAndSurvival(p) && isGodfather(p))
                return true;
        return false;
    }
    public static void clearAll() {
        godfatherByMember.clear();
        previousRoleByMember.clear();
        savedStateByMember.clear();
        pendingOfflineRestores.clear();
        checkpointSnapshots.clear();
    }
    public static void markAsMafiaShopItem(ItemStack stack) {
        CustomData customData = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = customData.copyTag();
        tag.putBoolean(MAFIA_SHOP_TAG, true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }
    public static boolean isMafiaShopItem(ItemStack stack) {
        if (stack.isEmpty())
            return false;
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData != null) { return customData.copyTag().getBoolean(MAFIA_SHOP_TAG); }
        return false;
    }
    public static void clearMafiaShopItems(ServerPlayer player) {
        boolean changed = false;
        for (var list : player.getInventory().compartments) {
            for (int i = 0; i < list.size(); i++) {
                if (isMafiaShopItem(list.get(i))) {
                    list.set(i, ItemStack.EMPTY);
                    changed = true;
                }
            }
        }
        if (player.containerMenu != null && isMafiaShopItem(player.containerMenu.getCarried())) {
            player.containerMenu.setCarried(ItemStack.EMPTY);
            changed = true;
        }
        var craftSlots = player.inventoryMenu.getCraftSlots();
        for (int i = 0; i < craftSlots.getContainerSize(); i++) {
            if (isMafiaShopItem(craftSlots.getItem(i))) {
                craftSlots.setItem(i, ItemStack.EMPTY);
                changed = true;
            }
        }
        if (changed) {
            player.getInventory().setChanged();
            player.containerMenu.broadcastChanges();
        }
    }
}
