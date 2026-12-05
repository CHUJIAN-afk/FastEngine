package dev.fastengine.probe;

import java.util.concurrent.atomic.LongAdder;

public final class ListenerMeasurement {
    final String name;
    final String className;
    final int reload;
    final long start = System.nanoTime();
    final LongAdder preparationNanos = new LongAdder();
    final LongAdder applicationNanos = new LongAdder();
    final LongAdder queuedNanos = new LongAdder();
    final LongAdder taskCount = new LongAdder();
    volatile long prepared;
    volatile long preparationDone;
    volatile long barrierReleased;
    volatile long synchronousNanos;
    volatile long finished;
    volatile String error = "";

    ListenerMeasurement(String name, String className, int reload) {
        this.name = name;
        this.className = className;
        this.reload = reload;
    }

    ProbeSnapshot.Listener snapshot(long origin, long end) {
        boolean complete = finished != 0 && finished <= end;
        long until = complete ? finished : end;
        return new ProbeSnapshot.Listener(name, className, reload, (start - origin) / 1_000_000.0,
                (until - start) / 1_000_000.0,
                prepared == 0 || prepared > end ? -1 : (prepared - start) / 1_000_000.0,
                barrierReleased == 0 || barrierReleased > end || prepared == 0 ? -1 : (barrierReleased - prepared) / 1_000_000.0,
                preparationNanos.sum() / 1_000_000.0, applicationNanos.sum() / 1_000_000.0,
                queuedNanos.sum() / 1_000_000.0, synchronousNanos / 1_000_000.0,
                taskCount.sum(), complete, error, preparationDone == 0 || preparationDone > end ? -1 : (preparationDone - start) / 1_000_000.0);
    }
}
