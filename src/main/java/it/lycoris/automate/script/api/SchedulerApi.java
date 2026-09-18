package it.lycoris.automate.script.api;

import it.lycoris.automate.Automate;
import it.lycoris.automate.processor.annotation.ScriptGlobal;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

@ScriptGlobal("ServerScheduler")
public class SchedulerApi {
    private static final Map<Integer, SyncTask> syncTasks = new ConcurrentHashMap<>();
    private static final AtomicInteger taskIdCounter = new AtomicInteger(0);
    private static final ScheduledExecutorService asyncExecutor = Executors.newScheduledThreadPool(4);
    private static final Map<Integer, ScheduledFuture<?>> asyncTasks = new ConcurrentHashMap<>();

    static {
        ServerTickEvents.END_SERVER_TICK.register(_ -> {
            Iterator<Map.Entry<Integer, SyncTask>> iterator = syncTasks.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<Integer, SyncTask> entry = iterator.next();
                SyncTask task = entry.getValue();

                task.ticksLeft--;
                if (task.ticksLeft <= 0) {
                    try {
                        task.runnable.run();
                    } catch (Throwable t) {
                        Automate.LOG.error("Error executing sync task ID: {}", entry.getKey(), t);
                    }

                    if (task.periodTicks > 0) task.ticksLeft = task.periodTicks;
                    else iterator.remove();
                }
            }
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(_ -> cancelAllStatic());
    }

    public int runLater(int delayTicks, Runnable callback) {
        int id = taskIdCounter.incrementAndGet();
        syncTasks.put(id, new SyncTask(delayTicks, 0, callback));
        return id;
    }

    public int runAtFixedRate(int initialDelayTicks, int periodTicks, Runnable callback) {
        int id = taskIdCounter.incrementAndGet();
        syncTasks.put(id, new SyncTask(initialDelayTicks, periodTicks, callback));
        return id;
    }

    public int runAsyncLater(long delayMillis, Runnable callback) {
        int id = taskIdCounter.incrementAndGet();
        ScheduledFuture<?> future = asyncExecutor.schedule(() -> executeAsync(id, callback), delayMillis, TimeUnit.MILLISECONDS);
        asyncTasks.put(id, future);
        return id;
    }

    public int runAsyncAtFixedRate(long initialDelayMillis, long periodMillis, Runnable callback) {
        int id = taskIdCounter.incrementAndGet();
        ScheduledFuture<?> future = asyncExecutor.scheduleAtFixedRate(() -> executeAsync(id, callback), initialDelayMillis, periodMillis, TimeUnit.MILLISECONDS);
        asyncTasks.put(id, future);
        return id;
    }

    private void executeAsync(int id, Runnable callback) {
        try {
            callback.run();
        } catch (Exception e) {
            Automate.LOG.error("Error executing async task ID: {}", id, e);
        }
    }

    public boolean cancelTask(int id) {
        boolean removedSync = syncTasks.remove(id) != null;

        ScheduledFuture<?> future = asyncTasks.remove(id);
        boolean removedAsync = false;

        if (future != null) {
            future.cancel(false);
            removedAsync = true;
        }

        return removedSync || removedAsync;
    }

    public void cancelAll() {
        cancelAllStatic();
    }

    private static void cancelAllStatic() {
        syncTasks.clear();

        for (ScheduledFuture<?> future : asyncTasks.values()) {
            future.cancel(true);
        }

        asyncTasks.clear();
    }

    private static class SyncTask {
        int ticksLeft;
        final int periodTicks;
        final Runnable runnable;

        SyncTask(int delay, int period, Runnable runnable) {
            this.ticksLeft = delay;
            this.periodTicks = period;
            this.runnable = runnable;
        }
    }
}
