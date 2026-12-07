// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api.replay;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import java.util.UUID;
public class ReplayEventTypes {
    public interface EventDetails {
    }
    public enum EventType {
        GAME_START, GAME_END, PLAYER_JOIN, PLAYER_LEAVE, PLAYER_KILL, PLAYER_POISONED, TASK_COMPLETE, STORE_BUY, DOOR_LOCK,
        DOOR_UNLOCK, DOOR_OPEN, ARMOR_BREAK, DOOR_CLOSE, LOCKPICK_ATTEMPT, ITEM_USED, MOOD_CHANGE, PSYCHO_STATE_CHANGE,
        BLACKOUT_START, BLACKOUT_END, GRENADE_THROWN, CHANGE_ROLE, PLAYER_REVIVAL, SKILL_RELEASE, BOMB_DEFUSE, BOMB_DETONATE,
        DISGUISE, TRAP_TRIGGERED, DOOR_PRY, DOOR_SEAL, ROPE_PULL, CUSTOM_EVENT
    }
    public record PlayerJoinLeaveDetails(UUID player, String scoreboardName)
            implements EventDetails {
    }
    public record PlayerKillDetails(UUID killerUuid, UUID victimUuid, ResourceLocation deathReason)
            implements EventDetails {
    }
    public record PlayerRevivalDetails(UUID player, String role) implements EventDetails {
    }
    public record ChangeRoleDetails(UUID player, String oldRole, String newRole) implements EventDetails {
    }
    public record PlayerPoisonedDetails(UUID poisonerUuid, UUID victimUuid) implements EventDetails {
    }
    public record TaskCompleteDetails(UUID playerUuid, ResourceLocation taskId) implements EventDetails {
    }
    public record StoreBuyDetails(UUID playerUuid, ResourceLocation itemId, int cost) implements EventDetails {
    }
    public record DoorActionDetails(UUID playerUuid, BlockPos doorPos, boolean success) implements EventDetails {
    }
    public record LockpickAttemptDetails(UUID playerUuid, BlockPos doorPos, boolean success) implements EventDetails {
    }
    public record ItemUsedDetails(UUID playerUuid, ResourceLocation itemId) implements EventDetails {
    }
    public record MoodChangeDetails(UUID playerUuid, int oldMood, int newMood) implements EventDetails {
    }
    public record PsychoStateChangeDetails(UUID playerUuid, int oldState, int newState) implements EventDetails {
    }
    public record BlackoutEventDetails(long duration) implements EventDetails {
    }
    public record GrenadeThrownDetails(UUID playerUuid, BlockPos position) implements EventDetails {
    }
    public record ArmorBreakDetails(UUID playerUuid) implements EventDetails {
    }
    public record CustomEventDetails(Component Message) implements EventDetails {
    }
}
