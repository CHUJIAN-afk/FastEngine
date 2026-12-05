package dev.fastengine.probe;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

public final class TimedReloadListener implements PreparableReloadListener {
    private final PreparableReloadListener delegate;

    public TimedReloadListener(PreparableReloadListener delegate) {
        this.delegate = delegate;
    }

    @Override
    public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager resources,
            ProfilerFiller preparationProfiler, ProfilerFiller applicationProfiler,
            Executor preparationExecutor, Executor applicationExecutor) {
        ListenerMeasurement measurement = StartupProbe.get().listener(delegate.getName(), delegate.getClass().getName());
        PreparationBarrier measuredBarrier = new PreparationBarrier() {
            @Override
            public <T> CompletableFuture<T> wait(T value) {
                measurement.prepared = System.nanoTime();
                if (value instanceof CompletableFuture<?> future) {
                    future.whenComplete((result, error) -> measurement.preparationDone = System.nanoTime());
                } else {
                    measurement.preparationDone = measurement.prepared;
                }
                return barrier.wait(value).whenComplete((result, error) -> measurement.barrierReleased = System.nanoTime());
            }
        };
        long start = System.nanoTime();
        try {
            CompletableFuture<Void> future = delegate.reload(measuredBarrier, resources,
                    preparationProfiler, applicationProfiler,
                    measuredExecutor(preparationExecutor, measurement, true),
                    measuredExecutor(applicationExecutor, measurement, false));
            future.whenComplete((result, error) -> {
                measurement.error = error == null ? "" : error.toString();
                measurement.finished = System.nanoTime();
            });
            return future;
        } finally {
            measurement.synchronousNanos = System.nanoTime() - start;
        }
    }

    @Override
    public String getName() {
        return delegate.getName();
    }

    private Executor measuredExecutor(Executor executor, ListenerMeasurement measurement, boolean preparation) {
        return command -> {
            long queued = System.nanoTime();
            executor.execute(() -> {
                long start = System.nanoTime();
                measurement.queuedNanos.add(start - queued);
                measurement.taskCount.increment();
                try {
                    command.run();
                } finally {
                    if (preparation) {
                        measurement.preparationNanos.add(System.nanoTime() - start);
                    } else {
                        measurement.applicationNanos.add(System.nanoTime() - start);
                    }
                }
            });
        };
    }
}
