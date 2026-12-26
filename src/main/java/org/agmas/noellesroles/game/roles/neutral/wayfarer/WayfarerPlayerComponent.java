// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.wayfarer;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.AfterShieldAllowPlayerDeath;
import io.wifi.starrailexpress.event.OnPlayerKilledPlayer;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.GameUtils.WinStatus;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.SREItemUtils;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.content.entity.DoomedSinnerBodyEntity;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.ModNBTUtils;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.OptionalInt;
import java.util.UUID;
public class WayfarerPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    @Override public Player getPlayer() { return player; }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<WayfarerPlayerComponent> KEY = ModComponents.WAYFARER;
    private final Player player;
    public int phase = 0;
    public Vec3 pos;
    public UUID killer;
    public ResourceLocation deathReason;
    public WayfarerPlayerComponent(Player player) { this.player = player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    @Override public void init() {
        this.phase = 0;
        this.killer = null;
        this.deathReason = null;
        this.pos = null;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public void sync() {
        if (player != null && !player.level().isClientSide()) {
            KEY.sync(this.player);
        }
    }
    @Override public void serverTick() {
        if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
        var level = this.player.level();
        var gameWorld = SREGameWorldComponent.KEY.get(level);
        if (!gameWorld.isRunning() || !gameWorld.isRole(this.player, ModRoles.WAYFARER))
            return;
        if (this.phase == 1) {
            if (level.getGameTime() % 20 == 0) {
                if (this.killer != null) {
                    var killerP = level.getPlayerByUUID(this.killer);
                    if (killerP == null || this.deathReason == null || !GameUtils.isPlayerAliveAndSurvival(killerP)) {
                        this.stopFindKiller_KillerDead();
                    }
                }
            }
        } else if (this.phase == 3) {
            if (player.isSleeping()) {
                this.finishAndWin();
                return;
            }
        }
    }
    private void finishAndWin() {
        this.phase = 4;
        if (this.player instanceof ServerPlayer sp) {
            RoleUtils.customWinnerWin(sp.serverLevel(), WinStatus.CUSTOM, ModRoles.WAYFARER_ID.toString(),
                    OptionalInt.of(ModRoles.WAYFARER.getColor()));
        }
        this.sync();
    }
    private void stopFindKiller_KillerDead() {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                    Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
        }
        this.phase = 0;
        this.killer = null;
        this.deathReason = null;
        SREItemUtils.clearItem(player, TMMItems.KNIFE);
        SREItemUtils.clearItem(player, ModItems.FAKE_KNIFE);
        SREItemUtils.clearItem(player, ModItems.FAKE_REVOLVER);
        RoleUtils.insertStackInFreeSlot(player, ModItems.FAKE_KNIFE.getDefaultInstance());
        RoleUtils.insertStackInFreeSlot(player, ModItems.FAKE_REVOLVER.getDefaultInstance());
        player.displayClientMessage(
                Component.translatable("message.noellesroles.wayfarer.killer_died").withStyle(ChatFormatting.RED), true);
        this.sync();
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putInt("phase", this.phase);
        ModNBTUtils.writePos(tag, "pos", pos);
        if (this.deathReason != null) { tag.putString("death_reason", this.deathReason.toString()); }
        if (this.killer != null) { tag.putUUID("killer", this.killer); }
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.phase = tag.contains("phase") ? tag.getInt("phase") : 0;
        this.pos = ModNBTUtils.readPos(tag, "pos", null);
        this.deathReason = tag.contains("death_reason") ? ResourceLocation.tryParse(tag.getString("death_reason"))
                : null;
        if (tag.contains("killer")) {
            this.killer = tag.hasUUID("killer") ? tag.getUUID("killer") : null;
        } else { this.killer = null; }
    }
    @Override public void clientTick() {
    }
    public static void registerEvents() {
        AfterShieldAllowPlayerDeath.EVENT.register((victim, deathReason) -> {
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(victim.level());
            if (gameWorldComponent.isRole(victim, ModRoles.WAYFARER)) {
                SREItemUtils.clearItem(victim, TMMItems.KNIFE);
                var wayC = WayfarerPlayerComponent.KEY.get(victim);
                if (wayC.phase == 2) {
                    if (deathReason != null && wayC.deathReason != null
                            && deathReason.getPath().equals(wayC.deathReason.getPath())) {
                        if (wayC.startPhaseThree(deathReason)) {
                            return false;
                        }
                    } else {
                        victim.displayClientMessage(Component.translatable("message.noellesroles.wayfarer.phase.2.failed")
                                        .withStyle(ChatFormatting.RED), true);
                    }
                    return true;
                }
            }
            return true;
        });
        OnPlayerKilledPlayer.CONFIRMED.register((victim, killer, reason) -> {
            if (killer == null)
                return;
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(victim.level());
            if (gameWorldComponent.isRole(killer, ModRoles.WAYFARER)) {
                SREItemUtils.clearItem(killer, TMMItems.KNIFE);
                var wayC = WayfarerPlayerComponent.KEY.get(killer);
                if (wayC.phase == 1) {
                    if (victim.getUUID().equals(wayC.killer)) {
                        wayC.startPhaseTwo();
                        return;
                    } else {
                        wayC.init();
                        GameUtils.killPlayer(killer, true, null, Noellesroles.id("wayfarer_error"));
                        return;
                    }
                }
            }
        });
        UseEntityCallback.EVENT.register((player, level, interactionHand, entity, entityHitResult) -> {
            if (interactionHand != InteractionHand.MAIN_HAND)
                return InteractionResult.PASS;
            if (!(entity instanceof PlayerBodyEntity be) || DoomedSinnerBodyEntity.isDoomedSinnerBody(be))
                return InteractionResult.PASS;
            if (!GameUtils.isPlayerAliveAndSurvival(player))
                return InteractionResult.PASS;
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(level);
            if (!gameWorldComponent.isRunning() || !gameWorldComponent.isRole(player, ModRoles.WAYFARER))
                return InteractionResult.PASS;
            if (player.hasEffect(ModEffects.SAFE_TIME) || player.hasEffect(ModEffects.SKILL_BANED)
                    || player.hasEffect(ModEffects.SKILL_FREEZED))
                return InteractionResult.PASS;
            var wayC = WayfarerPlayerComponent.KEY.get(player);
            if (wayC.phase != 0)
                return InteractionResult.PASS;
            if (!gameWorldComponent.isSkillAvailable) {
                player.displayClientMessage(
                        Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
                return InteractionResult.PASS;
            }
            if (level.isClientSide)
                return InteractionResult.SUCCESS;
            if (be.getPlayerUuid() == null)
                return InteractionResult.PASS;
            PlayerBodyEntityComponent bodyDeathReasonComponent = PlayerBodyEntityComponent.KEY.get(be);
            if (bodyDeathReasonComponent.isFakeBody) {
                player.displayClientMessage(Component.translatable("message.noellesroles.wayfarer.cannot_interact_fake_body")
                                .withStyle(ChatFormatting.RED), true);
                return InteractionResult.FAIL;
            }
            Player targetVictim = level.getPlayerByUUID(be.getPlayerUuid());
            UUID killerUid = be.getKillerUuid();
            Player targetKiller = killerUid != null ? level.getPlayerByUUID(killerUid) : null;
            if (targetKiller == null || !GameUtils.isPlayerAliveAndSurvival(targetKiller)) {
                player.displayClientMessage(Component.translatable("message.noellesroles.wayfarer.select.killer_died")
                                .withStyle(ChatFormatting.RED), true);
                return InteractionResult.FAIL;
            }
            wayC.startFindKiller(be, targetVictim, targetKiller, bodyDeathReasonComponent);
            return InteractionResult.SUCCESS;
        });
    }
    public boolean startPhaseThree(ResourceLocation trueDeathReason) {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorldComponent.isRunning()) {
            return false;
        }
        if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                    Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (this.pos == null) {
            return false;
        }
        this.phase = 3;
        this.killer = null;
        this.deathReason = null;
        player.level().playSound(null, player.blockPosition(), SoundEvents.END_PORTAL_SPAWN, SoundSource.MASTER, 3.0F, 1.0F);
        this.player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 100, 1, false, false, true));
        this.player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 10, false, false, true));
        SREItemUtils.clearItem(player, TMMItems.KNIFE);
        SREItemUtils.clearItem(player, ModItems.FAKE_KNIFE);
        SREItemUtils.clearItem(player, ModItems.FAKE_REVOLVER);
        RoleUtils.insertStackInFreeSlot(player, ModItems.FAKE_KNIFE.getDefaultInstance());
        RoleUtils.insertStackInFreeSlot(player, ModItems.FAKE_REVOLVER.getDefaultInstance());
        player.displayClientMessage(
                Component.translatable("message.noellesroles.wayfarer.phase.2.finish").withStyle(ChatFormatting.GOLD), true);
        PlayerBodyEntity body = TMMEntities.PLAYER_BODY.create(this.player.level());
        if (body != null) {
            body.setPlayerUuid(player.getUUID());
            Vec3 spawnPos = player.position().add(player.getLookAngle().normalize().scale(1.0));
            body.moveTo(spawnPos.x(), player.getY(), spawnPos.z(), player.getYHeadRot(), 0.0F);
            body.setYRot(player.getYHeadRot());
            body.setYHeadRot(player.getYHeadRot());
            player.level().addFreshEntity(body);
            PlayerBodyEntityComponent component = PlayerBodyEntityComponent.KEY.get(body);
            component.setOwnerName(player.getScoreboardName(), false);
            ResourceLocation effectiveReason = trueDeathReason != null ? trueDeathReason : GameConstants.DeathReasons.GENERIC;
            component.setDeathReason(effectiveReason.toString(), false);
            component.playerRole = ModRoles.WAYFARER_ID;
            component.isFakeBody = true;
            component.sync();
        }
        this.player.teleportTo(this.pos.x, this.pos.y, this.pos.z);
        this.sync();
        return true;
    }
    public void startPhaseTwo() {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                    Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
        }
        this.phase = 2;
        this.killer = null;
        SREItemUtils.clearItem(player, TMMItems.KNIFE);
        SREItemUtils.clearItem(player, ModItems.FAKE_KNIFE);
        SREItemUtils.clearItem(player, ModItems.FAKE_REVOLVER);
        RoleUtils.insertStackInFreeSlot(player, ModItems.FAKE_KNIFE.getDefaultInstance());
        RoleUtils.insertStackInFreeSlot(player, ModItems.FAKE_REVOLVER.getDefaultInstance());
        player.displayClientMessage(
                Component.translatable("message.noellesroles.wayfarer.phase.1.finish").withStyle(ChatFormatting.GOLD), true);
        this.sync();
    }
    public void startFindKiller(PlayerBodyEntity be, @Nullable Player targetVictim, @NotNull Player targetKiller,
            PlayerBodyEntityComponent bodyDeathReasonComponent) {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorldComponent.isSkillAvailable) {
            player.displayClientMessage(
                    Component.translatable("message.tip.skill_disabled").withStyle(ChatFormatting.RED), true);
            return;
        }
        boolean hasKey = false;
        boolean hasInited = SREItemUtils.countItem(this.player, TMMItems.KEY) > 0;
        if (!hasInited) {
            if (targetVictim != null) {
                for (var item : targetVictim.getInventory().items) {
                    if (item.is(TMMItems.KEY)) {
                        hasKey = true;
                        RoleUtils.insertStackInFreeSlot(player, item.copy());
                        break;
                    }
                }
            }
            if (!hasKey) {
                int roomNumber = GameUtils.roomToPlayer.getOrDefault(be.getPlayerUuid(), 0);
                String roomName = "Room " + roomNumber;
                ItemStack itemStack = new ItemStack(TMMItems.KEY);
                var keyLore = new ItemLore(Component.literal(roomName).toFlatList(
                                net.minecraft.network.chat.Style.EMPTY.withItalic(false).withColor(16747520)));
                itemStack.set(DataComponents.LORE, keyLore);
                RoleUtils.insertStackInFreeSlot(player, itemStack);
            }
            var item = TMMItems.INIT_ITEMS.LETTER.getDefaultInstance();
            if (player instanceof ServerPlayer sp) {
                if (targetVictim != null) {
                    if (targetVictim instanceof ServerPlayer targetServerVictim)
                        TMMItems.INIT_ITEMS.LETTER_UpdateItemFunc.accept(item, targetServerVictim);
                } else { TMMItems.INIT_ITEMS.LETTER_UpdateItemFunc.accept(item, sp); }
            }
            RoleUtils.insertStackInFreeSlot(player, item);
        }
        this.pos = be.position();
        SREItemUtils.clearItem(player, ModItems.FAKE_KNIFE);
        SREItemUtils.clearItem(player, ModItems.FAKE_REVOLVER);
        SREItemUtils.clearItem(player, TMMItems.KNIFE);
        RoleUtils.insertStackInFreeSlot(player, TMMItems.KNIFE.getDefaultInstance());
        this.phase = 1;
        this.killer = targetKiller.getUUID();
        this.player.displayClientMessage(Component.translatable("message.noellesroles.wayfarer.start_find_killer",
                targetKiller.getName()), true);
        ResourceLocation parsedReason = be.getDeathReason() != null ? ResourceLocation.tryParse(be.getDeathReason()) : null;
        this.deathReason = parsedReason != null ? parsedReason : GameConstants.DeathReasons.GENERIC;
        this.sync();
    }
}
