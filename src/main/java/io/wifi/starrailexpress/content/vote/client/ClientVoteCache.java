// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.vote.client;
import io.wifi.starrailexpress.content.vote.VoteOption;
import io.wifi.starrailexpress.content.vote.network.VoteSyncS2CPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import java.util.*;
public class ClientVoteCache {
    private static boolean active;
    private static Component title = Component.empty();
    private static List<VoteOption> options = new ArrayList<>();
    private static long endTick;
    private static boolean showResults;
    private static Map<Integer, Integer> results = Map.of();
    private static int totalVotes;
    private static boolean allowReVote;
    private static int maxSelectCount = 1;
    private static String typeId = "";
    public static void updateFromPacket(VoteSyncS2CPacket packet) {
        if (!packet.active()) {
            clear();
            return;
        }
        active = true;
        title = packet.title();
        if (packet.hasOptions()) { options = new ArrayList<>(packet.options()); }
        endTick = packet.endTick();
        showResults = packet.showResults();
        results = packet.results();
        totalVotes = packet.totalVotes();
        allowReVote = packet.allowReVote();
        maxSelectCount = packet.maxSelectCount();
        typeId = packet.typeId();
    }
    public static void clientTick() {
        if (active) {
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
                if (client.screen instanceof VoteScreen screen) screen.onClose();
            }
        }
    }
    public static boolean isActive() { return active; }
    public static boolean canReOpen() { return active; }
    public static Component getTitle() { return title; }
    public static List<VoteOption> getOptions() { return options; }
    public static boolean isShowResults() { return showResults; }
    public static Map<Integer, Integer> getResults() { return results; }
    public static int getTotalVotes() { return totalVotes; }
    public static boolean isAllowReVote() { return allowReVote; }
    public static int getMaxSelectCount() { return maxSelectCount; }
    public static String getTypeId() { return typeId; }
    public static int getRemainingSeconds() {
        if (endTick == -1)
            return -1;
        if (Minecraft.getInstance().level == null)
            return 0;
        long currentTick = Minecraft.getInstance().level.getGameTime();
        long remainingTicks = endTick - (int) currentTick;
        long seconds = remainingTicks / 20;
        return (int) Math.max(0, seconds);
    }
    private static boolean hasVoted = false;
    private static final Set<Integer> selectedIndices = new LinkedHashSet<>();
    public static boolean hasVoted() { return hasVoted; }
    public static Set<Integer> getSelectedIndices() { return Collections.unmodifiableSet(selectedIndices); }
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
