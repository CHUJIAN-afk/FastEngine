package dev.fastengine.probe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.util.profiling.InactiveProfiler;
import org.junit.jupiter.api.Test;

class TimedReloadListenerTest {
    @Test
    void preservesPreparationBarrierAndOriginalCompletionFuture() {
        CompletableFuture<Void> release = new CompletableFuture<>();
        AtomicBoolean applied = new AtomicBoolean();
        AtomicReference<CompletableFuture<Void>> original = new AtomicReference<>();
        PreparableReloadListener delegate = (barrier, resources, preparationProfiler, applicationProfiler, preparationExecutor, applicationExecutor) -> {
            CompletableFuture<Void> result = CompletableFuture.supplyAsync(() -> "prepared", preparationExecutor)
                    .thenCompose(barrier::wait).thenAcceptAsync(value -> {
                        assertEquals("prepared", value);
                        applied.set(true);
                    }, applicationExecutor);
            original.set(result);
            return result;
        };
        PreparableReloadListener.PreparationBarrier barrier = new PreparableReloadListener.PreparationBarrier() {
            @Override
            public <T> CompletableFuture<T> wait(T value) {
                return release.thenApply(ignored -> value);
            }
        };

        CompletableFuture<Void> result = new TimedReloadListener(delegate).reload(barrier, null,
                InactiveProfiler.INSTANCE, InactiveProfiler.INSTANCE, Runnable::run, Runnable::run);

        assertSame(original.get(), result);
        assertFalse(result.isDone());
        assertFalse(applied.get());
        release.complete(null);
        result.join();
        assertTrue(applied.get());
    }

    @Test
    void preservesExceptionalCompletion() {
        IllegalStateException failure = new IllegalStateException("reload failed");
        CompletableFuture<Void> original = CompletableFuture.failedFuture(failure);
        PreparableReloadListener delegate = (barrier, resources, preparationProfiler, applicationProfiler, preparationExecutor, applicationExecutor) -> original;

        CompletableFuture<Void> result = new TimedReloadListener(delegate).reload(null, null,
                InactiveProfiler.INSTANCE, InactiveProfiler.INSTANCE, Runnable::run, Runnable::run);

        assertSame(original, result);
        assertSame(failure, assertThrows(CompletionException.class, result::join).getCause());
    }

    @Test
    void snapshotsUnfinishedListenerWithoutInventingBarrierTimes() {
        ListenerMeasurement measurement = new ListenerMeasurement("pending", "test.Pending", 2);
        ProbeSnapshot.Listener snapshot = measurement.snapshot(measurement.start - 1_000_000, measurement.start + 4_000_000);

        assertEquals(1, snapshot.startMs());
        assertEquals(4, snapshot.wallMs());
        assertEquals(-1, snapshot.preparationElapsedMs());
        assertEquals(-1, snapshot.preparationDoneMs());
        assertEquals(-1, snapshot.barrierWaitMs());
        assertFalse(snapshot.complete());
    }
}
