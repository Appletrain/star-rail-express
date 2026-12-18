package io.wifi.starrailexpress.contract.match;

/** Gameplay durations use 20 ticks per second, independent of the current server tick rate. */
public final class RoundTime {
    private RoundTime() {}

    public static int ticks(int minutes, int seconds) {
        return (minutes * 60 + seconds) * 20;
    }
}
