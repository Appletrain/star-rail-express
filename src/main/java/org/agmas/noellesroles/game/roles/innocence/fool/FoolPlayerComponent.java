// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.fool;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.RoleSkill.RoleSkillContext;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.event.AllowSpectatorPlayerInAreas;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import java.util.*;
public class FoolPlayerComponent implements RoleComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<FoolPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "fool"), FoolPlayerComponent.class, FoolPlayerComponent::new);
    private final Player player;
    public Set<UUID> tarotMembers = new HashSet<>();
    public static final int MAX_TAROT_MEMBERS = 12;
    public int executionerBullets = 1;
    public long tarotCooldownEndTick = 0;
    public UUID hereticTarget = null;
    public long hereticEndTick = 0;
    public boolean starterGunGranted = false;
    public UUID protectionSource = null;
    public boolean inMeeting = false;
    public long meetingStartTick = 0;
    public long meetingEndTick = 0;
    public boolean voteInProgress = false;
    public long voteEndTick = 0;
    public transient Map<UUID, double[]> meetingOriginalPositions = new LinkedHashMap<>();
    public transient Map<UUID, Integer> meetingPuppetIds = new HashMap<>();
    public transient Set<UUID> voteEligibleParticipants = new LinkedHashSet<>();
    public transient Map<UUID, UUID> meetingVotes = new HashMap<>();
    public boolean isPraying = false;
    public long prayStartTick = 0;
    public double prayX, prayY, prayZ;
    public long cloakCooldownEndTick = 0;
    public boolean cloakActive = false;
    public long cloakEndTick = 0;
    public FoolPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    public static void useSkill(RoleSkillContext context) {
        ServerPlayer player = context.player();
        org.agmas.noellesroles.game.roles.innocence.fool.TarotAssemblyManager.startAssembly(player);
    }
    static {
        AllowSpectatorPlayerInAreas.EVENT.register((p) -> {
            if (p != null && TarotAssemblyManager.havingMeeting) {
                final double PADDING = 10;
                double x_min = TarotAssemblyManager.MEETING_X - TarotAssemblySceneBuilder.HALL_HALF_WIDTH - PADDING;
                double x_max = TarotAssemblyManager.MEETING_X + TarotAssemblySceneBuilder.HALL_HALF_WIDTH + PADDING;
                double y_min = TarotAssemblyManager.MEETING_Y - TarotAssemblySceneBuilder.ROOM_HEIGHT - PADDING;
                double y_max = TarotAssemblyManager.MEETING_Y + TarotAssemblySceneBuilder.ROOM_HEIGHT + PADDING;
                double z_min = TarotAssemblyManager.MEETING_Z - TarotAssemblySceneBuilder.HALL_HALF_LENGTH - PADDING;
                double z_max = TarotAssemblyManager.MEETING_Z + TarotAssemblySceneBuilder.HALL_HALF_LENGTH + PADDING;
                return new AABB(new Vec3(x_min, y_min, z_min), new Vec3(x_max, y_max, z_max)).contains(p.position());
            }
            return false;
        });
        AllowPlayerDeathWithKiller.EVENT.register((player, killer, deathReason) -> {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
            if (killer == null)
                return true;
            if (gameWorld.isRole(player, ModRoles.THE_FOOL)) {
                FoolPlayerComponent foolPlayerComponent = KEY.get(player);
                if (foolPlayerComponent.consumeProtection(killer.getUUID())) {
                    if (player instanceof ServerPlayer serverPlayer) {
                        serverPlayer.sendSystemMessage(Component.translatable("message.noellesroles.fool.protection_immune",
                                        killer.getDisplayName().getString()), true);
                        serverPlayer.playNotifySound(SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR, SoundSource.PLAYERS, 1.0f, 1.0f);
                    }
                    if (killer instanceof ServerPlayer serverKiller) {
                        serverKiller.playNotifySound(SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR,
                                SoundSource.PLAYERS, 1.0f, 1.0f);
                        serverKiller.sendSystemMessage(Component.translatable("message.noellesroles.fool.protection_immune",
                                        player.getDisplayName().getString()), true);
                    }
                    return false;
                }
            }
            return true;
        });
    }
    @Override public void init() {
        tarotMembers.clear();
        executionerBullets = 1;
        tarotCooldownEndTick = 0;
        hereticTarget = null;
        hereticEndTick = 0;
        starterGunGranted = false;
        protectionSource = null;
        inMeeting = false;
        meetingStartTick = 0;
        meetingEndTick = 0;
        voteInProgress = false;
        voteEndTick = 0;
        meetingOriginalPositions.clear();
        meetingPuppetIds.clear();
        voteEligibleParticipants.clear();
        meetingVotes.clear();
        isPraying = false;
        prayStartTick = 0;
        cloakCooldownEndTick = 0;
        cloakActive = false;
        cloakEndTick = 0;
        this.sync();
    }
    @Override public void clear() { this.init(); }
    public void sync() { KEY.sync(this.player); }
    public boolean isTarotMember(UUID playerUuid) { return tarotMembers.contains(playerUuid); }
    public boolean addTarotMember(UUID playerUuid) {
        if (tarotMembers.size() >= MAX_TAROT_MEMBERS) { return false; }
        tarotMembers.add(playerUuid);
        this.sync();
        return true;
    }
    public boolean hasActiveHeretic(long currentTick) {
        return hereticTarget != null && (hereticEndTick <= 0 || currentTick < hereticEndTick);
    }
    public boolean isCurrentHeretic(Player target) {
        return hasActiveHeretic(player.level().getGameTime()) && target.getUUID().equals(hereticTarget);
    }
    public void setHeretic(UUID target, long endTick) {
        this.hereticTarget = target;
        this.hereticEndTick = endTick;
        this.sync();
    }
    public void clearHeretic() {
        this.hereticTarget = null;
        this.hereticEndTick = 0;
        this.sync();
    }
    public void clearProtection() {
        this.protectionSource = null;
        this.sync();
    }
    public void beginVotePhase(Collection<UUID> participants, long endTick) {
        this.voteInProgress = true;
        this.voteEndTick = endTick;
        this.voteEligibleParticipants.clear();
        this.voteEligibleParticipants.addAll(participants);
        this.meetingVotes.clear();
        this.sync();
    }
    public void clearVotePhase() {
        this.voteInProgress = false;
        this.voteEndTick = 0;
        this.voteEligibleParticipants.clear();
        this.meetingVotes.clear();
        this.sync();
    }
    public boolean canVote(UUID playerUuid) { return voteEligibleParticipants.contains(playerUuid); }
    public void setProtection(UUID source) {
        this.protectionSource = source;
        this.sync();
    }
    public boolean consumeProtection(UUID attackerUuid) {
        if (protectionSource != null && protectionSource.equals(attackerUuid)) {
            protectionSource = null;
            this.sync();
            return true;
        }
        return false;
    }
    @Override public void writeToNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        ListTag memberList = new ListTag();
        for (UUID uuid : tarotMembers) { memberList.add(StringTag.valueOf(uuid.toString())); }
        tag.put("tarot_members", memberList);
        tag.putInt("executioner_bullets", executionerBullets);
        tag.putLong("tarot_cooldown_end", tarotCooldownEndTick);
        if (hereticTarget != null) {
            tag.putString("heretic_target", hereticTarget.toString());
            tag.putLong("heretic_end_tick", hereticEndTick);
        }
        if (protectionSource != null) { tag.putString("protection_source", protectionSource.toString()); }
        tag.putBoolean("in_meeting", inMeeting);
        tag.putLong("meeting_end_tick", meetingEndTick);
        tag.putBoolean("vote_in_progress", voteInProgress);
        tag.putLong("vote_end_tick", voteEndTick);
        tag.putBoolean("is_praying", isPraying);
        tag.putLong("cloak_cooldown_end", cloakCooldownEndTick);
        tag.putBoolean("cloak_active", cloakActive);
        tag.putLong("cloak_end_tick", cloakEndTick);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tarotMembers.clear();
        if (tag.contains("tarot_members")) {
            ListTag memberList = tag.getList("tarot_members", Tag.TAG_STRING);
            for (int i = 0; i < memberList.size(); i++) {
                try {
                    tarotMembers.add(UUID.fromString(memberList.getString(i)));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        executionerBullets = tag.getInt("executioner_bullets");
        tarotCooldownEndTick = tag.getLong("tarot_cooldown_end");
        if (tag.contains("heretic_target")) {
            try {
                hereticTarget = UUID.fromString(tag.getString("heretic_target"));
                hereticEndTick = tag.getLong("heretic_end_tick");
            } catch (IllegalArgumentException e) {
                hereticTarget = null;
                hereticEndTick = 0;
            }
        } else {
            hereticTarget = null;
            hereticEndTick = 0;
        }
        if (tag.contains("protection_source")) {
            try {
                protectionSource = UUID.fromString(tag.getString("protection_source"));
            } catch (IllegalArgumentException e) { protectionSource = null; }
        } else { protectionSource = null; }
        inMeeting = tag.getBoolean("in_meeting");
        meetingEndTick = tag.getLong("meeting_end_tick");
        voteInProgress = tag.getBoolean("vote_in_progress");
        voteEndTick = tag.getLong("vote_end_tick");
        isPraying = tag.getBoolean("is_praying");
        cloakCooldownEndTick = tag.getLong("cloak_cooldown_end");
        cloakActive = tag.getBoolean("cloak_active");
        cloakEndTick = tag.getLong("cloak_end_tick");
    }
}
