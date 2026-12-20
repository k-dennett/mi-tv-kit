package com.gathin.tvhome;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** One worker for a visible panel. Submit, cancel and close on the UI thread. */
final class PanelTasks implements AutoCloseable {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Set<Delivery<?>> pending = new HashSet<>();
    private volatile Executor ui;

    PanelTasks(Executor ui) {
        this.ui = ui;
    }

    interface Job {
        void cancel();
    }

    // The worker may outlive a screen during a system call. Keep the view callback
    // in a detachable slot, never in the worker or in the posted Runnable itself.
    private final class Delivery<T> implements Job {
        private Future<?> future;
        private Consumer<T> display;

        Delivery(Consumer<T> display) {
            this.display = display;
        }

        @Override public void cancel() {
            pending.remove(this);
            display = null;
            if (future != null) future.cancel(true);
            future = null;
        }

        void deliver(T value) {
            pending.remove(this);
            Consumer<T> target = display;
            display = null;
            future = null;
            if (target != null) target.accept(value);
        }
    }

    <T> Job submit(Supplier<T> read, Consumer<T> display) {
        if (ui == null) return () -> {};
        Delivery<T> job = new Delivery<>(display);
        pending.add(job);
        job.future = worker.submit(() -> {
            T result = read.get();
            Executor target = ui;
            if (target != null && !Thread.currentThread().isInterrupted()) {
                target.execute(() -> job.deliver(result));
            }
        });
        return job;
    }

    @Override public void close() {
        ui = null;
        for (Job job : pending.toArray(new Job[0])) job.cancel();
        worker.shutdownNow();
    }
}
