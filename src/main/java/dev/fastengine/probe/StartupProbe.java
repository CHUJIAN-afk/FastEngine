package dev.fastengine.probe;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import jdk.jfr.FlightRecorder;
import jdk.jfr.Recording;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.loading.FMLLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class StartupProbe {
    private static final StartupProbe INSTANCE = new StartupProbe();
    private final Logger logger = LoggerFactory.getLogger("FastEngine");
    private final AtomicBoolean started = new AtomicBoolean();
    private final AtomicBoolean finished = new AtomicBoolean();
    private final AtomicInteger reloadCount = new AtomicInteger();
    private final Map<String, Long> activePhases = new ConcurrentHashMap<>();
    private final List<ProbeSnapshot.Phase> phases = new CopyOnWriteArrayList<>();
    private final List<ListenerMeasurement> listeners = new CopyOnWriteArrayList<>();
    private final List<String> warnings = new CopyOnWriteArrayList<>();
    private long origin;
    private long uptimeAtStart;
    private Instant startedAt;
    private double recorderSetupMs;
    private Recording recording;
    private ScheduledExecutorService timeout;
    private Path directory;

    public static StartupProbe get() {
        return INSTANCE;
    }

    public void start() {
        if (!Boolean.getBoolean("fastengine.disabled") && started.compareAndSet(false, true)) {
            origin = System.nanoTime();
            startedAt = Instant.now();
            uptimeAtStart = ManagementFactory.getRuntimeMXBean().getUptime();
            directory = Path.of(System.getProperty("fastengine.reportDir",
                    FMLPaths.GAMEDIR.get().resolve("logs").resolve("fastengine").toString()));
            if (!"false".equalsIgnoreCase(System.getProperty("fastengine.jfr"))) {
                long setup = System.nanoTime();
                if (FlightRecorder.isAvailable()) {
                    recording = new Recording();
                    recording.setName("FastEngine startup");
                    recording.setMaxSize(128L * 1024 * 1024);
                    recording.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(20));
                    recording.enable("jdk.NativeMethodSample").withPeriod(Duration.ofMillis(20));
                    recording.enable("jdk.GarbageCollection");
                    recording.enable("jdk.GCPhasePause");
                    recording.enable("jdk.CPULoad").withPeriod(Duration.ofSeconds(1));
                    recording.enable("jdk.ClassLoadingStatistics").withPeriod(Duration.ofSeconds(1));
                    recording.enable("jdk.FileRead").withThreshold(Duration.ofMillis(10)).withStackTrace();
                    recording.enable("jdk.JavaMonitorEnter").withThreshold(Duration.ofMillis(20)).withStackTrace();
                    recording.enable("jdk.ThreadPark").withThreshold(Duration.ofMillis(20)).withStackTrace();
                    recording.start();
                } else {
                    warnings.add("JFR is unavailable in this Java runtime; only stage and resource measurements were collected.");
                }
                recorderSetupMs = (System.nanoTime() - setup) / 1_000_000.0;
            } else {
                warnings.add("JFR was disabled with -Dfastengine.jfr=false.");
            }
            mark("Probe ready");
            timeout = Executors.newSingleThreadScheduledExecutor(task -> {
                Thread thread = new Thread(task, "FastEngine startup timeout");
                thread.setDaemon(true);
                return thread;
            });
            timeout.schedule(() -> finish("startup_timeout"), Integer.getInteger("fastengine.timeoutSeconds", 300), TimeUnit.SECONDS);
            Runtime.getRuntime().addShutdownHook(new Thread(() -> finish("process_exit_before_title"), "FastEngine shutdown report"));
            logger.info("Startup probe enabled; reports will be saved to {}", directory.toAbsolutePath());
        }
    }

    public boolean isRunning() {
        return started.get() && !finished.get();
    }

    public void mark(String name) {
        if (isRunning()) {
            phases.add(new ProbeSnapshot.Phase(name, (System.nanoTime() - origin) / 1_000_000.0, 0, true, ""));
        }
    }

    public void begin(String name) {
        if (isRunning()) {
            activePhases.put(name, System.nanoTime());
        }
    }

    public void end(String name) {
        end(name, null);
    }

    public void end(String name, Throwable error) {
        if (isRunning()) {
            Long start = activePhases.remove(name);
            if (start != null) {
                phases.add(new ProbeSnapshot.Phase(name, (start - origin) / 1_000_000.0,
                        (System.nanoTime() - start) / 1_000_000.0, true, error == null ? "" : error.toString()));
            }
        }
    }

    public String nextReload() {
        return "Resource reload #" + reloadCount.incrementAndGet();
    }

    public ListenerMeasurement listener(String name, String className) {
        ListenerMeasurement measurement = new ListenerMeasurement(name, className, reloadCount.get());
        listeners.add(measurement);
        return measurement;
    }

    public void finish(String outcome) {
        if (started.get() && finished.compareAndSet(false, true)) {
            long end = System.nanoTime();
            long uptimeAtEnd = ManagementFactory.getRuntimeMXBean().getUptime();
            timeout.shutdown();
            List<ProbeSnapshot.Phase> capturedPhases = new ArrayList<>(phases);
            activePhases.forEach((name, start) -> capturedPhases.add(new ProbeSnapshot.Phase(name,
                    (start - origin) / 1_000_000.0, (end - start) / 1_000_000.0, false, "")));
            Map<String, String> environment = new LinkedHashMap<>();
            environment.put("minecraft", "1.20.1");
            environment.put("fastengine", "0.1.0");
            environment.put("forge", FMLLoader.versionInfo().forgeVersion());
            environment.put("java", System.getProperty("java.version"));
            environment.put("vm", System.getProperty("java.vm.name"));
            environment.put("os", System.getProperty("os.name") + " " + System.getProperty("os.version") + " " + System.getProperty("os.arch"));
            environment.put("processors", Integer.toString(Runtime.getRuntime().availableProcessors()));
            environment.put("maxHeapMiB", Long.toString(Runtime.getRuntime().maxMemory() / 1024 / 1024));
            environment.put("usedHeapMiBAtEnd", Long.toString((Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / 1024 / 1024));
            List<ProbeSnapshot.Mod> mods = ModList.get() == null ? List.of() : ModList.get().getMods().stream()
                    .map(mod -> new ProbeSnapshot.Mod(mod.getModId(), mod.getVersion().toString())).toList();
            ProbeSnapshot snapshot = new ProbeSnapshot(1, startedAt, outcome, uptimeAtStart, uptimeAtEnd,
                    (end - origin) / 1_000_000.0, recorderSetupMs, environment, mods, List.copyOf(capturedPhases),
                    listeners.stream().map(listener -> listener.snapshot(origin, end)).toList(), List.copyOf(warnings));
            Runnable report = () -> {
                try {
                    Path path = new StartupReport().write(directory, snapshot, recording);
                    logger.info("Startup report saved: {}", path.toAbsolutePath());
                } catch (IOException error) {
                    logger.error("Could not write startup report to {}", directory, error);
                } finally {
                    if (recording != null) {
                        recording.close();
                    }
                }
            };
            if (outcome.equals("process_exit_before_title")) {
                report.run();
            } else {
                new Thread(report, "FastEngine report writer").start();
            }
        }
    }
}
