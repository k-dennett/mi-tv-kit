package com.gathin.tvhome;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.Assert.*;

public class PanelTasksTest {
    private final BlockingQueue<Runnable> ui = new LinkedBlockingQueue<>();

    private Runnable delivery() throws Exception {
        Runnable task = ui.poll(3, TimeUnit.SECONDS);
        assertNotNull(task);
        return task;
    }

    @Test public void recyclingAnIconDiscardsItsOldResultEvenAfterPosting() throws Exception {
        List<String> shown = new ArrayList<>();
        try (PanelTasks tasks = new PanelTasks(ui::add)) {
            PanelTasks.Job old = tasks.submit(() -> "first", shown::add);
            Runnable late = delivery();
            old.cancel();
            tasks.submit(() -> "second", shown::add);
            delivery().run();
            late.run();
            assertEquals(List.of("second"), shown);
        }
    }

    @Test public void backBeforeDeliveryCannotReopenAPanel() throws Exception {
        PanelTasks tasks = new PanelTasks(ui::add);
        try {
            tasks.submit(() -> "done", value -> fail("closed panel updated"));
            Runnable pending = delivery();
            tasks.close();
            pending.run();
            tasks.submit(() -> "late", value -> fail("closed panel reopened"));
        } finally {
            tasks.close();
        }
    }

    @Test public void lateSystemCallCannotPostBackToAClosedPanel() throws Exception {
        PanelTasks tasks = new PanelTasks(ui::add);
        CountDownLatch started = new CountDownLatch(1), ended = new CountDownLatch(1);
        tasks.submit(() -> {
            started.countDown();
            try { Thread.sleep(5000); }
            catch (InterruptedException ignored) { /* simulate a system returning despite cancellation */ }
            ended.countDown();
            return 1;
        }, value -> fail("late delivery"));
        assertTrue(started.await(3, TimeUnit.SECONDS));
        tasks.close();
        tasks.close();
        assertTrue(ended.await(3, TimeUnit.SECONDS));
        assertTrue(ui.isEmpty());
    }

    @Test public void closingInterruptsTheActiveReadAndDropsTheQueue() throws Exception {
        CountDownLatch started = new CountDownLatch(1), interrupted = new CountDownLatch(1);
        AtomicBoolean secondRead = new AtomicBoolean();
        try (PanelTasks tasks = new PanelTasks(ui::add)) {
            tasks.submit(() -> {
                started.countDown();
                try { new CountDownLatch(1).await(); }
                catch (InterruptedException expected) { interrupted.countDown(); }
                return "late";
            }, value -> fail());
            assertTrue(started.await(3, TimeUnit.SECONDS));
            tasks.submit(() -> secondRead.getAndSet(true), value -> fail());
        }
        assertTrue(interrupted.await(3, TimeUnit.SECONDS));
        assertFalse(secondRead.get());
        assertTrue(ui.isEmpty());
    }
}
