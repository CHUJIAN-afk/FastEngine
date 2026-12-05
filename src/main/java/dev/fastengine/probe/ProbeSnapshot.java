package dev.fastengine.probe;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record ProbeSnapshot(
        int schemaVersion,
        Instant startedAt,
        String outcome,
        double jvmUptimeAtProbeMs,
        double jvmUptimeAtEndMs,
        double observedStartupMs,
        double recorderSetupMs,
        Map<String, String> environment,
        List<Mod> mods,
        List<Phase> phases,
        List<Listener> listeners,
        List<String> warnings) {

    public record Mod(String id, String version) {
    }

    public record Phase(String name, double startMs, double durationMs, boolean complete, String error) {
    }

    public record Listener(
            String name,
            String className,
            int reload,
            double startMs,
            double wallMs,
            double preparationElapsedMs,
            double barrierWaitMs,
            double preparationTaskMs,
            double applicationTaskMs,
            double queuedTaskMs,
            double synchronousCallMs,
            long taskCount,
            boolean complete,
            String error,
            double preparationDoneMs) {
    }
}
