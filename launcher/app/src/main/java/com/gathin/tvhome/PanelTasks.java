package com.gathin.tvhome;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** One worker for a visible panel. Submit, cancel and close on the UI thread. */
final class PanelTasks implements AutoCloseable {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Executor ui;
    private volatile boolean closed;

    PanelTasks(Executor ui) {
        this.ui = ui;
    }

    static final class Job {
        private Future<?> future;
        private volatile boolean cancelled;

        void cancel() {
            cancelled = true;
            if (future != null) future.cancel(true);
        }
    }

    <T> Job submit(Supplier<T> read, Consumer<T> display) {
        Job job = new Job();
        if (!closed) job.future = worker.submit(() -> {
            T result = read.get();
            if (closed || job.cancelled) return;
            // A binder call can outlive interruption, or Back can overtake a queued result.
            ui.execute(() -> {
                if (!closed && !job.cancelled) display.accept(result);
            });
        });
        return job;
    }

    @Override public void close() {
        closed = true;
        worker.shutdownNow();
    }
}
