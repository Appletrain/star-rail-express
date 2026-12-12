// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;
import io.wifi.starrailexpress.game.GameLifecycleManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import java.util.concurrent.CopyOnWriteArrayList;

public class Scheduler extends dev.doctor4t.wathe.util.Scheduler {
    private static final CopyOnWriteArrayList<ScheduledTask> tasks = new CopyOnWriteArrayList<>();

    public static void init() {
        dev.doctor4t.wathe.util.Scheduler.init();
        ServerTickEvents.END_SERVER_TICK.register(server -> tick());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> clear());
    }

    public static ScheduledTask schedule(Runnable action, int ticks) {
        ScheduledTask task = new ScheduledTask(ticks, action);
        GameLifecycleManager.track(task);
        tasks.add(task);
        return task;
    }

    static void tick() {
        for (ScheduledTask task : tasks) {
            if (task.tick()) {
                tasks.remove(task);
                GameLifecycleManager.forget(task);
            }
        }
    }

    static void clear() {
        tasks.forEach(ScheduledTask::cancel);
        tasks.clear();
    }
}
