// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.vote.client;

import io.wifi.starrailexpress.content.vote.VoteOption;
import io.wifi.starrailexpress.content.vote.network.VoteSyncS2CPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ClientVoteCache {
    private static boolean active;
    private static Component title = Component.empty();
    private static List<VoteOption> options = new ArrayList<>();
    private static long endTick;
    private static int auditRemainingSecondsOverride = Integer.MIN_VALUE;
    private static boolean showResults;
    private static Map<Integer, Integer> results = Map.of();
    private static int totalVotes;
    private static boolean allowReVote;
    private static int maxSelectCount = 1;
    private static String typeId = "";
    private static boolean hasVoted = false;
    private static final Set<Integer> selectedIndices = new LinkedHashSet<>();

    public static void updateFromPacket(VoteSyncS2CPacket packet) {
        if (!packet.active()) {
            clear();
            return;
        }
        active = true;
        auditRemainingSecondsOverride = Integer.MIN_VALUE;
        title = packet.title();
        if (packet.hasOptions()) {
            options = new ArrayList<>(packet.options());
        }
        endTick = packet.endTick();
        showResults = packet.showResults();
        results = packet.results();
        totalVotes = packet.totalVotes();
        allowReVote = packet.allowReVote();
        maxSelectCount = packet.maxSelectCount();
        typeId = packet.typeId();
    }

    /**
     * Headless- and singleplayer-safe deterministic ballot session seeder for UI visual audits and unit tests
     * (avoids touching {@code VoteSyncS2CPacket.<clinit>} / Minecraft {@code Bootstrap}).
     */
    public static void seedAuditSession(
            Component sessionTitle,
            List<VoteOption> sessionOptions,
            int remainingSeconds,
            boolean displayResults,
            Map<Integer, Integer> tallyResults,
            int totalVoteCount,
            boolean revoteAllowed,
            int maxSelections,
            @Nullable Collection<Integer> preselected
    ) {
        active = true;
        title = sessionTitle != null ? sessionTitle : Component.empty();
        options = sessionOptions != null ? new ArrayList<>(sessionOptions) : new ArrayList<>();
        auditRemainingSecondsOverride = remainingSeconds;
        endTick = -1L;
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.level != null && remainingSeconds >= 0) {
                endTick = mc.level.getGameTime() + remainingSeconds * 20L;
            }
        } catch (Throwable ignored) {
        }
        showResults = displayResults;
        results = tallyResults != null ? Map.copyOf(tallyResults) : Map.of();
        totalVotes = totalVoteCount;
        allowReVote = revoteAllowed;
        maxSelectCount = Math.max(1, maxSelections);
        typeId = "audit_emergency_ballot";
        selectedIndices.clear();
        if (preselected != null && !preselected.isEmpty()) {
            selectedIndices.addAll(preselected);
            hasVoted = true;
        } else {
            hasVoted = false;
        }
    }

    public static void clientTick() {
        if (active) {
            if (auditRemainingSecondsOverride != Integer.MIN_VALUE) {
                return;
            }
            Minecraft client = Minecraft.getInstance();
            if (client.level == null) {
                clear();
                return;
            }
            if (endTick == -1) {
                active = false;
                return;
            }
            if (client.level.getGameTime() > endTick + 30) {
                clear();
                if (client.screen instanceof VoteScreen screen) {
                    screen.onClose();
                }
            }
        }
    }

    public static boolean isActive() {
        return active;
    }

    public static boolean canReOpen() {
        return active;
    }

    public static Component getTitle() {
        return title;
    }

    public static List<VoteOption> getOptions() {
        return options;
    }

    public static boolean isShowResults() {
        return showResults;
    }

    public static Map<Integer, Integer> getResults() {
        return results;
    }

    public static int getTotalVotes() {
        return totalVotes;
    }

    public static boolean isAllowReVote() {
        return allowReVote;
    }

    public static int getMaxSelectCount() {
        return maxSelectCount;
    }

    public static String getTypeId() {
        return typeId;
    }

    public static int getRemainingSeconds() {
        if (auditRemainingSecondsOverride != Integer.MIN_VALUE) {
            return auditRemainingSecondsOverride;
        }
        if (endTick == -1) {
            return -1;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) {
            return 0;
        }
        long currentTick = mc.level.getGameTime();
        long remainingTicks = endTick - (int) currentTick;
        long seconds = remainingTicks / 20;
        return (int) Math.max(0, seconds);
    }

    public static boolean hasVoted() {
        return hasVoted;
    }

    public static Set<Integer> getSelectedIndices() {
        return Collections.unmodifiableSet(selectedIndices);
    }

    public static void onVoteSubmitted(Collection<Integer> indices) {
        hasVoted = true;
        selectedIndices.clear();
        selectedIndices.addAll(indices);
    }

    public static void clear() {
        active = false;
        title = Component.empty();
        options = new ArrayList<>();
        endTick = 0;
        auditRemainingSecondsOverride = Integer.MIN_VALUE;
        showResults = false;
        results = Map.of();
        totalVotes = 0;
        allowReVote = false;
        maxSelectCount = 1;
        typeId = "";
        hasVoted = false;
        selectedIndices.clear();
    }
}
