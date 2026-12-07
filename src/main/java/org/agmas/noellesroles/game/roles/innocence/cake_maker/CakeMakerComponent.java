// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.cake_maker;
import com.mojang.math.Transformation;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerMoodComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.PlayerStaminaGetter;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.scene.MapStatusBarRuntime;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public final class CakeMakerComponent implements RoleComponent, ServerTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<CakeMakerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(Noellesroles.id("cake_maker"), CakeMakerComponent.class, CakeMakerComponent::new);
    private static final int SMOKER_DURATION_TICKS  = 40 * 20;
    private static final int SMOKER_COOLDOWN_TICKS  = 60 * 20;
    private static final int WAIT_SHORT_TICKS = 60;
    private static final int WAIT_LONG_TICKS  = 100;
    private static final int CAKE_PLACEMENT_TICKS = 60 * 20;
    private static final int EAT_COOLDOWN_TICKS   = 600;
    private static final int SPEED_DURATION_TICKS = 12 * 20;
    private static final int MAX_CAKE_BITES       = 6;
    private static final int MOOD_RESTORE_PCT     = 30;
    private static final int STATUS_BAR_MAX       = 20;
    private static final double INTERACT_DISTANCE_SQ = 16.0;
    private static final int WHEAT_NEEDED  = 3;
    private static final int SUGAR_NEEDED  = 2;
    private static final int MILK_NEEDED   = 3;
    public static final String SMOKER_ENTITY_TAG = "cake_maker_smoker";
    private static final double INTERACTION_WIDTH  = 1.3;
    private static final double INTERACTION_HEIGHT = 1.3;
    public static final class SmokerEntityInfo {
        public final UUID ownerUuid;
        public Display.BlockDisplay displayEntity;
        public Interaction interactionEntity;
        public SmokerEntityInfo(UUID ownerUuid) { this.ownerUuid = ownerUuid; }
    }
    private static final Map<UUID, SmokerEntityInfo> SMOKER_ENTITIES = new ConcurrentHashMap<>();
    public static final String CAKE_ENTITY_TAG = "cake_maker_cake";
    private static final double CAKE_INTERACTION_WIDTH  = 1.1;
    private static final double CAKE_INTERACTION_HEIGHT = 0.7;
    public static final class CakeEntityInfo {
        public final UUID cakeId;
        public final UUID ownerUuid;
        public Display.BlockDisplay displayEntity;
        public Interaction interactionEntity;
        public CakeEntityInfo(UUID cakeId, UUID ownerUuid) {
            this.cakeId = cakeId;
            this.ownerUuid = ownerUuid;
        }
    }
    private static final Map<UUID, CakeEntityInfo> CAKE_ENTITIES = new ConcurrentHashMap<>();
    private final Player player;
    public int cooldown;
    public int smokerTicks;
    public int smokerIdle;
    public int lockedTicks;
    public int stage;
    public int wheat;
    public int sugar;
    public int milk;
    public BlockPos smokerPos;
    public UUID smokerId;
    public UUID interactionEntityId;
    public final Map<UUID, Cake> cakes = new HashMap<>();
    public final Map<UUID, Integer> eatCooldowns = new HashMap<>();
    public CakeMakerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        cooldown           = 0;
        smokerTicks        = 0;
        smokerIdle         = 0;
        lockedTicks        = 0;
        stage              = 0;
        wheat              = 0;
        sugar              = 0;
        milk               = 0;
        smokerPos          = null;
        smokerId           = null;
        interactionEntityId = null;
    }
    @Override public void clear() {
        removeSmoker();
        for (Map.Entry<UUID, Cake> entry : cakes.entrySet()) { removeCakeEntities(entry.getKey(), entry.getValue()); }
        cakes.clear();
        eatCooldowns.clear();
        init();
        sync();
    }
    public void onDeath() {
        removeSmoker();
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider provider) {
        tag.putInt("cooldown", cooldown);
        tag.putInt("smoker", smokerTicks);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider provider) {
        cooldown    = tag.getInt("cooldown");
        smokerTicks = tag.getInt("smoker");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider provider) { }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider provider) { }
    @Override public void serverTick() {
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(player.level());
        if (gw == null || !gw.isRunning() || !gw.isRole(player, ModRoles.CAKE_MAKER)) {
            if (smokerId != null) { removeSmoker(); }
            return;
        }
        boolean needSync = false;
        if (cooldown > 0) {
            cooldown--;
            if (cooldown % 20 == 0 || cooldown == 0) needSync = true;
        }
        if (smokerId != null && lockedTicks == 0 && smokerIdle > 0) {
            smokerIdle--;
            if (smokerIdle == 0) {
                if (player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.translatable("message.noellesroles.cake_maker.smoker_idle")
                                    .withStyle(ChatFormatting.RED), true);
                }
                removeSmoker();
                needSync = false;
            }
        }
        if (smokerTicks > 0) {
            smokerTicks--;
            if (smokerTicks == 0 && smokerId != null) {
                removeSmoker();
                needSync = false;
            } else if (smokerTicks % 20 == 0 || smokerTicks == 0) {
                needSync = true;
            }
        }
        if (needSync) { sync(); }
        if (!eatCooldowns.isEmpty()) {
            eatCooldowns.replaceAll((id, t) -> t - 1);
            eatCooldowns.values().removeIf(t -> t <= 0);
        }
        long now = player.level().getGameTime();
        boolean cakeRemoved = cakes.entrySet().removeIf(entry -> {
            Cake cake = entry.getValue();
            if (now - cake.placedGameTime >= CAKE_PLACEMENT_TICKS) {
                removeCakeEntities(entry.getKey(), cake);
                return true;
            }
            return false;
        });
        if (cakeRemoved) { sendMessage("message.noellesroles.cake_maker.cake_disappeared"); }
        if (lockedTicks > 0 && --lockedTicks == 0) { onLockedPeriodEnd(); }
    }
    private void onLockedPeriodEnd() {
        player.level().playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1.0F, 1.0F);
        if (stage == 1) {
            stage = 2;
            sendMessage("message.noellesroles.cake_maker.add_egg_sugar");
        } else if (stage == 3) {
            stage = 4;
            sendMessage("message.noellesroles.cake_maker.add_milk");
        } else if (stage == 5) { giveCakeAndCleanUp(); }
    }
    private void giveCakeAndCleanUp() {
        RoleUtils.giveOrDropItem(player, Items.CAKE.getDefaultInstance());
        removeSmoker();
        sendMessage("message.noellesroles.cake_maker.complete");
    }
    public boolean useSmoker() {
        if (!(player instanceof ServerPlayer sp) || !GameUtils.isPlayerAliveAndSurvival(sp)) { return false; }
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(sp.level());
        if (gw == null || !gw.isRunning() || !gw.isRole(sp, ModRoles.CAKE_MAKER)) { return false; }
        if (player.getMainHandItem().is(Items.CAKE)) { return placeCake(); }
        if (cooldown > 0 || smokerId != null || !sp.getMainHandItem().is(Items.SMOKER)) {
            return false;
        }
        smokerPos   = sp.blockPosition();
        smokerId    = UUID.randomUUID();
        cooldown    = SMOKER_COOLDOWN_TICKS;
        smokerIdle  = 40 * 20;
        stage       = 0;
        wheat       = 0;
        sugar       = 0;
        milk        = 0;
        lockedTicks = 0;
        var level = sp.serverLevel();
        double x = smokerPos.getX() + 0.5;
        double y = smokerPos.getY();
        double z = smokerPos.getZ() + 0.5;
        var displayEntity = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
        displayEntity.setBlockState(Blocks.SMOKER.defaultBlockState());
        displayEntity.setPos(x, y, z);
        displayEntity.setTransformation(new Transformation(new Vector3f(0, 0, 0), new Quaternionf(),
                new Vector3f(1.0f, 1.0f, 1.0f), new Quaternionf()
        ));
        displayEntity.addTag(SMOKER_ENTITY_TAG);
        level.addFreshEntity(displayEntity);
        var interactionEntity = new Interaction(EntityType.INTERACTION, level);
        interactionEntity.setWidth((float) INTERACTION_WIDTH);
        interactionEntity.setHeight((float) INTERACTION_HEIGHT);
        interactionEntity.setPos(x, y, z);
        interactionEntity.addTag(SMOKER_ENTITY_TAG);
        level.addFreshEntity(interactionEntity);
        SmokerEntityInfo info = new SmokerEntityInfo(sp.getUUID());
        info.displayEntity = displayEntity;
        info.interactionEntity = interactionEntity;
        SMOKER_ENTITIES.put(interactionEntity.getUUID(), info);
        interactionEntityId = interactionEntity.getUUID();
        sync();
        sp.displayClientMessage(Component.translatable("message.noellesroles.cake_maker.smoker_ready")
                        .withStyle(ChatFormatting.GOLD), true);
        return true;
    }
    private boolean placeCake() {
        if (!(player instanceof ServerPlayer sp) || !GameUtils.isPlayerAliveAndSurvival(sp)) { return false; }
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(sp.level());
        if (gw == null || !gw.isRunning() || !gw.isRole(sp, ModRoles.CAKE_MAKER)) { return false; }
        BlockPos pos = sp.blockPosition();
        if (!sp.serverLevel().getBlockState(pos.below()).isSolidRender(sp.serverLevel(), pos.below())
                || !sp.serverLevel().getBlockState(pos).isAir()) { return false; }
        UUID id = UUID.randomUUID();
        var level = sp.serverLevel();
        double x = pos.getX() + 0.5;
        double y = pos.getY();
        double z = pos.getZ() + 0.5;
        var displayEntity = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, level);
        displayEntity.setBlockState(Blocks.CAKE.defaultBlockState().setValue(CakeBlock.BITES, 0));
        displayEntity.setPos(x, y, z);
        displayEntity.setTransformation(new Transformation(new Vector3f(0, 0, 0), new Quaternionf(),
                new Vector3f(1.0f, 1.0f, 1.0f), new Quaternionf()
        ));
        displayEntity.addTag(CAKE_ENTITY_TAG);
        level.addFreshEntity(displayEntity);
        var interactionEntity = new Interaction(EntityType.INTERACTION, level);
        interactionEntity.setWidth((float) CAKE_INTERACTION_WIDTH);
        interactionEntity.setHeight((float) CAKE_INTERACTION_HEIGHT);
        interactionEntity.setPos(x, y, z);
        interactionEntity.addTag(CAKE_ENTITY_TAG);
        level.addFreshEntity(interactionEntity);
        CakeEntityInfo info = new CakeEntityInfo(id, sp.getUUID());
        info.displayEntity = displayEntity;
        info.interactionEntity = interactionEntity;
        CAKE_ENTITIES.put(interactionEntity.getUUID(), info);
        Cake cake = new Cake(pos, sp.level().getGameTime());
        cake.displayEntity = displayEntity;
        cake.interactionEntityId = interactionEntity.getUUID();
        cakes.put(id, cake);
        sp.getMainHandItem().shrink(1);
        return true;
    }
    public boolean eat(Entity clickedEntity, ServerPlayer eater) {
        if (clickedEntity == null || eater == null || !GameUtils.isPlayerAliveAndSurvival(eater)) { return false; }
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(eater.level());
        if (gw == null || !gw.isRunning()) { return false; }
        if (eater.level() != clickedEntity.level() || eater.distanceToSqr(clickedEntity) > INTERACT_DISTANCE_SQ) {
            return false;
        }
        if (eatCooldowns.getOrDefault(eater.getUUID(), 0) > 0) { return false; }
        CakeEntityInfo info = CAKE_ENTITIES.get(clickedEntity.getUUID());
        if (info == null) return false;
        Cake cake = cakes.get(info.cakeId);
        if (cake == null) return false;
        eatCooldowns.put(eater.getUUID(), EAT_COOLDOWN_TICKS);
        eater.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, SPEED_DURATION_TICKS, 0));
        eater.addEffect(new MobEffectInstance(ModEffects.INFINITE_STAMINA, SPEED_DURATION_TICKS, 0, false, false, false));
        var mood = SREPlayerMoodComponent.KEY.get(eater);
        mood.setMood(Math.min(1.0F, mood.getMood() + MOOD_RESTORE_PCT / 100.0F));
        var eaterRole = gw.getRole(eater);
        if (eaterRole != null) {
            int maxSprint = eaterRole.getMaxSprintTime(eater);
            ((PlayerStaminaGetter) eater).starrailexpress$setStamina(maxSprint);
        }
        MapStatusBarRuntime.addWarmth(eater, STATUS_BAR_MAX);
        MapStatusBarRuntime.addThirst(eater, STATUS_BAR_MAX);
        MapStatusBarRuntime.addHunger(eater, STATUS_BAR_MAX);
        MapStatusBarRuntime.addPollution(eater, -STATUS_BAR_MAX);
        cake.bites++;
        if (cake.bites > MAX_CAKE_BITES) {
            removeCakeEntities(info.cakeId, cake);
            cakes.remove(info.cakeId);
        } else if (cake.displayEntity != null && !cake.displayEntity.isRemoved()) {
            cake.displayEntity.setBlockState(
                    Blocks.CAKE.defaultBlockState().setValue(CakeBlock.BITES, Math.min(cake.bites, MAX_CAKE_BITES)));
        }
        return true;
    }
    public boolean addIngredient(Player p, Entity clickedEntity) {
        if (p == null || clickedEntity == null || !GameUtils.isPlayerAliveAndSurvival(p)) { return false; }
        if (!p.getUUID().equals(this.player.getUUID())) { return false; }
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(p.level());
        if (gw == null || !gw.isRunning() || !gw.isRole(p, ModRoles.CAKE_MAKER)) { return false; }
        if (p.level() != clickedEntity.level() || p.distanceToSqr(clickedEntity) > INTERACT_DISTANCE_SQ) { return false; }
        if (smokerId == null || smokerPos == null || lockedTicks > 0) { return false; }
        if (interactionEntityId == null || !interactionEntityId.equals(clickedEntity.getUUID())) { return false; }
        var held = p.getMainHandItem();
        boolean accepted = false;
        if (stage == 0 && held.is(Items.WHEAT) && wheat < WHEAT_NEEDED) {
            if (wheat == 0) { startCookingTimer(); }
            wheat++;
            accepted = true;
            if (wheat == WHEAT_NEEDED) { waitFor(1, WAIT_SHORT_TICKS); }
        } else if (stage == 2 && held.is(ModItems.CAKE_EGG) && sugar == 0) {
            stage = 21;
            accepted = true;
        } else if (stage == 21 && held.is(Items.SUGAR) && sugar < SUGAR_NEEDED) {
            sugar++;
            accepted = true;
            if (sugar == SUGAR_NEEDED) { waitFor(3, WAIT_SHORT_TICKS); }
        } else if (stage == 4 && held.is(ModItems.CAKE_MILK_BUCKET) && milk < MILK_NEEDED) {
            milk++;
            accepted = true;
            if (milk == MILK_NEEDED) { waitFor(5, WAIT_LONG_TICKS); }
        }
        if (!accepted) {
            p.displayClientMessage(Component.translatable("message.noellesroles.cake_maker.wrong_ingredient")
                            .withStyle(ChatFormatting.RED), true);
            return true;
        }
        held.shrink(1);
        smokerIdle = 40 * 20;
        return true;
    }
    private void waitFor(int nextStage, int ticks) {
        stage       = nextStage;
        lockedTicks = ticks;
    }
    private void startCookingTimer() {
        smokerTicks = SMOKER_DURATION_TICKS;
        sync();
    }
    public void sync() { KEY.sync(player); }
    @Override public boolean shouldSyncWith(ServerPlayer target) { return target == this.player; }
    private void sendMessage(String key) {
        if (player instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.GREEN), true);
        }
    }
    private void removeSmoker() {
        if (interactionEntityId != null) {
            SmokerEntityInfo info = SMOKER_ENTITIES.remove(interactionEntityId);
            if (info != null) {
                if (info.displayEntity != null && !info.displayEntity.isRemoved()) {
                    info.displayEntity.remove(Entity.RemovalReason.DISCARDED);
                }
                if (info.interactionEntity != null && !info.interactionEntity.isRemoved()) {
                    info.interactionEntity.remove(Entity.RemovalReason.DISCARDED);
                }
            }
        }
        clearSmokerFields();
    }
    private void clearSmokerFields() {
        smokerId            = null;
        smokerPos           = null;
        interactionEntityId = null;
        smokerIdle          = 0;
        smokerTicks         = 0;
        lockedTicks         = 0;
        stage               = 0;
        wheat               = 0;
        sugar               = 0;
        milk                = 0;
        sync();
    }
    private static void clearOwnerSmoker(ServerLevel level, UUID ownerUuid, UUID interactionId) {
        if (level == null || ownerUuid == null || level.getServer() == null) { return; }
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(ownerUuid);
        if (owner != null) {
            CakeMakerComponent comp = KEY.getNullable(owner);
            if (comp != null && interactionId.equals(comp.interactionEntityId)) {
                comp.clearSmokerFields();
            }
        }
    }
    private static void clearOwnerCake(ServerLevel level, UUID ownerUuid, UUID cakeId) {
        if (level == null || ownerUuid == null || cakeId == null || level.getServer() == null) { return; }
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(ownerUuid);
        if (owner != null) {
            CakeMakerComponent comp = KEY.getNullable(owner);
            if (comp != null) {
                comp.cakes.remove(cakeId);
            }
        }
    }
    private static boolean belongsToLevel(ServerLevel level, Entity primary, Entity secondary) {
        if (level == null) { return false; }
        if (primary != null && !primary.isRemoved()) { return primary.level() == level; }
        if (secondary != null && !secondary.isRemoved()) { return secondary.level() == level; }
        return true;
    }
    public static boolean isSmokerInteractionEntity(Entity entity) {
        return entity instanceof Interaction && SMOKER_ENTITIES.containsKey(entity.getUUID());
    }
    public static UUID getSmokerOwner(Entity entity) {
        SmokerEntityInfo info = SMOKER_ENTITIES.get(entity.getUUID());
        return info != null ? info.ownerUuid : null;
    }
    public static void removeAllSmokerEntities(ServerLevel level) {
        var iter = SMOKER_ENTITIES.entrySet().iterator();
        while (iter.hasNext()) {
            var entry = iter.next();
            SmokerEntityInfo info = entry.getValue();
            if (!belongsToLevel(level, info.displayEntity, info.interactionEntity)) { continue; }
            if (info.displayEntity != null && !info.displayEntity.isRemoved()) {
                info.displayEntity.remove(Entity.RemovalReason.DISCARDED);
            }
            if (info.interactionEntity != null && !info.interactionEntity.isRemoved()) {
                info.interactionEntity.remove(Entity.RemovalReason.DISCARDED);
            }
            iter.remove();
            clearOwnerSmoker(level, info.ownerUuid, entry.getKey());
        }
    }
    public static int removeSmokerEntitiesInRange(ServerLevel level, BlockPos origin, float range) {
        int cleared = 0;
        double rangeSq = range * range;
        var iter = SMOKER_ENTITIES.entrySet().iterator();
        while (iter.hasNext()) {
            var entry = iter.next();
            SmokerEntityInfo info = entry.getValue();
            if (!belongsToLevel(level, info.displayEntity, info.interactionEntity)) { continue; }
            Entity refEntity = (info.displayEntity != null && !info.displayEntity.isRemoved())
                    ? info.displayEntity
                    : info.interactionEntity;
            if (refEntity != null && !refEntity.isRemoved()) {
                double dx = refEntity.getX() - origin.getX();
                double dy = refEntity.getY() - origin.getY();
                double dz = refEntity.getZ() - origin.getZ();
                if (dx * dx + dy * dy + dz * dz <= rangeSq) {
                    if (info.displayEntity != null && !info.displayEntity.isRemoved()) {
                        info.displayEntity.remove(Entity.RemovalReason.DISCARDED);
                    }
                    if (info.interactionEntity != null && !info.interactionEntity.isRemoved()) {
                        info.interactionEntity.remove(Entity.RemovalReason.DISCARDED);
                    }
                    iter.remove();
                    clearOwnerSmoker(level, info.ownerUuid, entry.getKey());
                    cleared++;
                }
            } else {
                iter.remove();
                clearOwnerSmoker(level, info.ownerUuid, entry.getKey());
            }
        }
        return cleared;
    }
    public static final class Cake {
        final BlockPos pos;
        int bites;
        long placedGameTime;
        Display.BlockDisplay displayEntity;
        UUID interactionEntityId;
        Cake(BlockPos pos, long gameTime) {
            this.pos = pos;
            this.placedGameTime = gameTime;
        }
    }
    private static void removeCakeEntities(UUID cakeId, Cake cake) {
        if (cake.interactionEntityId != null) {
            CakeEntityInfo info = CAKE_ENTITIES.remove(cake.interactionEntityId);
            if (info != null) {
                if (info.displayEntity != null && !info.displayEntity.isRemoved()) {
                    info.displayEntity.remove(Entity.RemovalReason.DISCARDED);
                }
                if (info.interactionEntity != null && !info.interactionEntity.isRemoved()) {
                    info.interactionEntity.remove(Entity.RemovalReason.DISCARDED);
                }
            }
        }
    }
    public static boolean isCakeInteractionEntity(Entity entity) {
        return entity instanceof Interaction && CAKE_ENTITIES.containsKey(entity.getUUID());
    }
    public static UUID getCakeOwner(Entity entity) {
        CakeEntityInfo info = CAKE_ENTITIES.get(entity.getUUID());
        return info != null ? info.ownerUuid : null;
    }
    public static UUID getCakeId(Entity entity) {
        CakeEntityInfo info = CAKE_ENTITIES.get(entity.getUUID());
        return info != null ? info.cakeId : null;
    }
    public static void removeAllCakeEntities(ServerLevel level) {
        var iter = CAKE_ENTITIES.entrySet().iterator();
        while (iter.hasNext()) {
            var entry = iter.next();
            CakeEntityInfo info = entry.getValue();
            if (!belongsToLevel(level, info.displayEntity, info.interactionEntity)) { continue; }
            if (info.displayEntity != null && !info.displayEntity.isRemoved()) {
                info.displayEntity.remove(Entity.RemovalReason.DISCARDED);
            }
            if (info.interactionEntity != null && !info.interactionEntity.isRemoved()) {
                info.interactionEntity.remove(Entity.RemovalReason.DISCARDED);
            }
            iter.remove();
            clearOwnerCake(level, info.ownerUuid, info.cakeId);
        }
    }
    public static int removeCakeEntitiesInRange(ServerLevel level, BlockPos origin, float range) {
        int cleared = 0;
        double rangeSq = range * range;
        var iter = CAKE_ENTITIES.entrySet().iterator();
        while (iter.hasNext()) {
            var entry = iter.next();
            CakeEntityInfo info = entry.getValue();
            if (!belongsToLevel(level, info.displayEntity, info.interactionEntity)) { continue; }
            Entity refEntity = (info.displayEntity != null && !info.displayEntity.isRemoved())
                    ? info.displayEntity
                    : info.interactionEntity;
            if (refEntity != null && !refEntity.isRemoved()) {
                double dx = refEntity.getX() - origin.getX();
                double dy = refEntity.getY() - origin.getY();
                double dz = refEntity.getZ() - origin.getZ();
                if (dx * dx + dy * dy + dz * dz <= rangeSq) {
                    if (info.displayEntity != null && !info.displayEntity.isRemoved()) {
                        info.displayEntity.remove(Entity.RemovalReason.DISCARDED);
                    }
                    if (info.interactionEntity != null && !info.interactionEntity.isRemoved()) {
                        info.interactionEntity.remove(Entity.RemovalReason.DISCARDED);
                    }
                    iter.remove();
                    clearOwnerCake(level, info.ownerUuid, info.cakeId);
                    cleared++;
                }
            } else {
                iter.remove();
                clearOwnerCake(level, info.ownerUuid, info.cakeId);
            }
        }
        return cleared;
    }
}
