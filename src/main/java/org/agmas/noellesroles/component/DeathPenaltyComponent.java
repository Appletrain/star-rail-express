// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.component;
import io.wifi.starrailexpress.contract.combat.IdentityRestrictions;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.util.SRENBTUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.innocence.fool.FoolPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.fool.TarotAssemblyManager;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
public class DeathPenaltyComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    private static final List<Predicate<Level>> SUSTAIN_RULES = new CopyOnWriteArrayList<>();
    private static final Set<UUID> ADMIN_FREE_CAM_HINTED = ConcurrentHashMap.newKeySet();

    /** Notify OP2+ players about {@code /nr_free_cam} at most once per connection. */
    public static void sendAdminFreeCamHintOnce(Player player) {
        if (player != null && player.hasPermissions(2) && ADMIN_FREE_CAM_HINTED.add(player.getUUID())) {
            player.sendSystemMessage(Component.translatable("message.noellesroles.admin.free_cam_hint")
                    .withStyle(ChatFormatting.YELLOW));
        }
    }

    public static void clearAdminHint(UUID uuid) {
        if (uuid != null) {
            ADMIN_FREE_CAM_HINTED.remove(uuid);
        }
    }

    public static void clearAllAdminHints() {
        ADMIN_FREE_CAM_HINTED.clear();
    }
    public static void registerSustainRule(Predicate<Level> rule) {
        if (rule != null) {
            SUSTAIN_RULES.add(rule);
        }
    }
    public static boolean hasExternalSustain(Level level) {
        if (level == null || SUSTAIN_RULES.isEmpty()) {
            return false;
        }
        for (int i = 0, n = SUSTAIN_RULES.size(); i < n; i++) {
            if (SUSTAIN_RULES.get(i).test(level)) {
                return true;
            }
        }
        return false;
    }
    private final Player player;
    public long penaltyExpiry = 0;
    public UUID limitCameraUUID = null;
    public boolean morePenalty = true;
    public Vec3 limitPos = null;
    public boolean chatEnabled = true;
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<DeathPenaltyComponent> KEY = ModComponents.DEATH_PENALTY;
    public void clearAll() { this.init(); }
    public void check() {
        if (!this.hasTimedPenalty()) {
            return;
        } else {
            if (GameUtils.isPlayerAliveAndSurvival(this.player)) {
                this.init();
                return;
            }
            if (this.penaltyExpiry < 0) {
                SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
                if (this.penaltyExpiry != -2) {
                    if (limitPos != null) { return; }
                    if (limitCameraUUID != null) {
                        Level level = this.player.level();
                        if (level instanceof ServerLevel serverLevel) {
                            Entity cameraEntity = serverLevel.getEntity(limitCameraUUID);
                            if (cameraEntity != null && cameraEntity.isAlive() && !(cameraEntity instanceof ServerPlayer)) {
                                return;
                            }
                            if (cameraEntity instanceof ServerPlayer cameraPlayer
                                    && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(cameraPlayer)) { return; }
                        }
                    }
                }
                if (hasExternalSustain(player.level())) {
                    return;
                }
                boolean CONSPIRATOR_alive = false;
                for (Player p : player.level().players()) {
                    if (gameWorldComponent.isRole(p, ModRoles.CONSPIRATOR) && GameUtils.isPlayerAliveAndSurvival(p)) {
                        CONSPIRATOR_alive = true;
                    }
                    if (CONSPIRATOR_alive) {
                        if (this.penaltyExpiry == -2) {
                            this.penaltyExpiry = -1;
                            this.limitCameraUUID = null;
                            this.limitPos = null;
                            player.displayClientMessage(
                                    Component.translatable("message.noellesroles.penalty.limit.god_job_couple")
                                            .withStyle(ChatFormatting.RED), true);
                            sendAdminFreeCamHintOnce(player);
                            sync();
                        }
                        return;
                    }
                }
                if (!this.identityRestrictions.hidden(false, player.level().getGameTime())) {
                    player.displayClientMessage(
                            Component.translatable("message.noellesroles.penalty.unlimit").withStyle(ChatFormatting.GREEN), true);
                }
                this.init();
                return;
            } else {
                if (player.level().getGameTime() >= this.penaltyExpiry) {
                    if (!this.identityRestrictions.hidden(false, player.level().getGameTime())) {
                        player.displayClientMessage(Component.translatable("message.noellesroles.penalty.unlimit")
                                .withStyle(ChatFormatting.GREEN), true);
                    }
                    this.init();
                    return;
                }
            }
        }
    }
    public DeathPenaltyComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    public void setPenaltyWithPositionLimit(long durationTicks, Vec3 pos, boolean morePenalty) {
        if (!(player instanceof ServerPlayer sp)) { return; }
        if (durationTicks < 0) {
            this.penaltyExpiry = -1;
        } else { this.penaltyExpiry = player.level().getGameTime() + durationTicks; }
        if (pos != null) {
            this.limitPos = pos;
            sp.teleportTo(pos.x, pos.y, pos.z);
        }
        this.limitCameraUUID = null;
        this.morePenalty = morePenalty;
        sync();
    }
    public void sync() { ModComponents.DEATH_PENALTY.sync(player); }
    public void setPenaltyWithCameraLimit(long durationTicks, Entity cameraEntity, boolean morePenalty) {
        if (!(player instanceof ServerPlayer sp)) { return; }
        if (durationTicks < 0) {
            this.penaltyExpiry = -1;
        } else { this.penaltyExpiry = player.level().getGameTime() + durationTicks; }
        if (cameraEntity != null) {
            this.limitCameraUUID = cameraEntity.getUUID();
            sp.setCamera(cameraEntity);
        }
        this.limitPos = null;
        this.morePenalty = morePenalty;
        sync();
    }
    public void setPenalty(long durationTicks, boolean morePenalty) {
        this.morePenalty = morePenalty;
        if (durationTicks < 0) {
            this.penaltyExpiry = -1;
            sync();
            return;
        }
        this.penaltyExpiry = player.level().getGameTime() + durationTicks;
        sync();
    }
    public boolean hasStrictPenalty() {
        return this.hasPenalty() && (!chatEnabled || (this.limitCameraUUID != null || this.limitPos != null));
    }
    public final IdentityRestrictions identityRestrictions = new IdentityRestrictions(this::sync);
    public boolean hasPenalty() {
        long now = currentGameTime();
        return identityRestrictions.hidden(hasTimedPenalty(), now);
    }
    /**
     * Returns {@code -1} when an indefinite penalty/restriction applies, {@code 0} when no penalty is active,
     * or the maximum remaining ticks across timed upstream penalty and timed {@link IdentityRestrictions}.
     */
    public long getDisplayPenaltyRemainingTicks() {
        long now = currentGameTime();
        long timedRemaining = 0L;
        if (this.penaltyExpiry < 0L) {
            return -1L;
        } else if (this.penaltyExpiry > 0L) {
            long rem = this.penaltyExpiry - now;
            if (rem > 0L) {
                timedRemaining = rem;
            } else if (this.morePenalty) {
                return -1L;
            }
        }
        long restrictionRemaining = this.identityRestrictions.remainingTicks(now);
        if (restrictionRemaining < 0L) {
            return -1L;
        }
        return Math.max(timedRemaining, restrictionRemaining);
    }
    private long currentGameTime() {
        return player != null && player.level() != null ? player.level().getGameTime() : 0L;
    }
    private boolean hasTimedPenalty() {
        if (this.penaltyExpiry == 0)
            return false;
        if (this.penaltyExpiry < 0) { return true; }
        if (player.level().getGameTime() >= this.penaltyExpiry && morePenalty) { this.penaltyExpiry = -2; }
        return true;
    }
    @Override public void init() {
        boolean dirty = this.penaltyExpiry != 0 || this.limitPos != null || this.limitCameraUUID != null || !this.chatEnabled;
        this.penaltyExpiry = 0;
        if (!player.level().isClientSide) {
            if (limitCameraUUID != null) {
                if (player instanceof ServerPlayer sp) { sp.setCamera(sp); }
            }
        }
        this.limitPos = null;
        this.limitCameraUUID = null;
        this.chatEnabled = true;
        if (this.player.hasEffect(ModEffects.MOVE_BANED)) {
            int duration = this.player.getEffect(ModEffects.MOVE_BANED).getDuration();
            if (duration >= 60 * 20 || duration == -1) { this.player.removeEffect(ModEffects.MOVE_BANED); }
        }
        if (this.player.hasEffect(ModEffects.USED_BANED)) {
            int duration = this.player.getEffect(ModEffects.USED_BANED).getDuration();
            if (duration >= 60 * 20 || duration == -1) { this.player.removeEffect(ModEffects.USED_BANED); }
        }
        if (dirty) {
            sync();
        }
    }
    @Override public void clear() { this.init(); }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        identityRestrictions.read(tag, currentGameTime());
        this.penaltyExpiry = tag.getLong("penaltyExpiry");
        if (tag.contains("chatEnabled")) {
            this.chatEnabled = tag.getBoolean("chatEnabled");
        } else { this.chatEnabled = true; }
        if (tag.contains("pos", CompoundTag.TAG_COMPOUND)) {
            this.limitPos = SRENBTUtils.tagToVec3(tag.getCompound("pos"));
        } else { this.limitPos = null; }
    }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        identityRestrictions.write(tag, currentGameTime());
        tag.putLong("penaltyExpiry", this.penaltyExpiry);
        if (this.limitCameraUUID != null || this.limitPos != null) { tag.putBoolean("chatEnabled", false); }
        if (limitPos != null) { tag.put("pos", SRENBTUtils.vec3ToTag(limitPos)); }
    }
    @Override public void serverTick() {
        if (!SREGameWorldComponent.KEY.get(this.player.level()).isRunning()) {
            if (this.hasTimedPenalty()) { this.clear(); }
            return;
        }
        this.check();
        if (player != null) {
            if (player instanceof ServerPlayer sp && !TarotAssemblyManager.isInTarotMeeting(sp)) {
                if (limitCameraUUID != null) {
                    Entity currentCamera = sp.getCamera();
                    if (currentCamera == null || !currentCamera.getUUID().equals(limitCameraUUID)) {
                        var target = sp.serverLevel().getEntity(limitCameraUUID);
                        boolean flag = target != null && target.isAlive();
                        if (target instanceof ServerPlayer cp && !GameUtils.isPlayerAliveAndSurvival(cp)) { flag = false; }
                        if (flag) {
                            sp.setCamera(target);
                        } else { sp.setCamera(sp); }
                    }
                }
                if (limitPos != null) {
                    if (player.level().getGameTime() % 20 == 0) {
                        if (player.distanceToSqr(limitPos) >= 2) { player.teleportTo(limitPos.x, limitPos.y, limitPos.z); }
                    }
                }
                if (limitPos != null || limitCameraUUID != null) {
                    if (!player.hasEffect(ModEffects.MOVE_BANED) || player.level().getGameTime() % 30 == 0) {
                        player.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, (int) (40), 0, false, true, false
                        ));
                        player.addEffect(new MobEffectInstance(ModEffects.USED_BANED, (int) (40), 0, false, true, false
                        ));
                    }
                }
            }
        }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void clientTick() {
        if (player != null && isTarotMeetingClientActive(player)) {
            return;
        }
        if (limitPos != null && limitCameraUUID == null) {
            if (player.distanceToSqr(limitPos) >= 1) { player.setPos(limitPos); }
        }
    }
    private static boolean isTarotMeetingClientActive(Player player) {
        if (TarotAssemblyManager.isInTarotMeeting(player)) {
            return true;
        }
        FoolPlayerComponent foolComp = FoolPlayerComponent.KEY.getNullable(player);
        return foolComp != null && foolComp.inMeeting;
    }
    public static boolean hasStrictPenalty(Player p) { var c = KEY.getNullable(p); return c != null && c.hasStrictPenalty(); }
    public static boolean hasPenalty(Player p) { var c = KEY.getNullable(p); return c != null && c.hasPenalty(); }
}
