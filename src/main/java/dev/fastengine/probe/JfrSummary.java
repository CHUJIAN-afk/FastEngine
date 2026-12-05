package dev.fastengine.probe;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedStackTrace;
import jdk.jfr.consumer.RecordedThread;
import jdk.jfr.consumer.RecordingFile;

public final class JfrSummary {
    long executionSamples;
    long nativeSamples;
    long probeSamples;
    long gcCount;
    double gcPauseMs;
    double longestGcPauseMs;
    long slowReadCount;
    long slowReadBytes;
    double slowReadMs;
    long monitorCount;
    double monitorMs;
    long parkCount;
    double parkMs;
    double averageJvmCpu;
    double peakJvmCpu;
    long loadedClasses;
    Instant firstEvent;
    final Map<String, Long> methods = new HashMap<>();
    final Map<String, Long> stacks = new HashMap<>();
    final Map<String, Long> threads = new HashMap<>();
    final Map<String, Long> nativeMethods = new HashMap<>();
    final List<SlowEvent> slowEvents = new ArrayList<>();

    public static JfrSummary read(Path path, Instant end) throws IOException {
        JfrSummary summary = new JfrSummary();
        long cpuEvents = 0;
        try (RecordingFile file = new RecordingFile(path)) {
            while (file.hasMoreEvents()) {
                RecordedEvent event = file.readEvent();
                if (!event.getStartTime().isAfter(end) && !event.getEndTime().isAfter(end)) {
                    if (summary.firstEvent == null || event.getStartTime().isBefore(summary.firstEvent)) {
                        summary.firstEvent = event.getStartTime();
                    }
                    String type = event.getEventType().getName();
                    double durationMs = event.getDuration().toNanos() / 1_000_000.0;
                    if (type.equals("jdk.ExecutionSample") || type.equals("jdk.NativeMethodSample")) {
                        RecordedStackTrace trace = event.getStackTrace();
                        if (trace != null && !trace.getFrames().isEmpty()) {
                            List<RecordedFrame> frames = trace.getFrames();
                            String method = frames.get(0).getMethod().getType().getName() + "." + frames.get(0).getMethod().getName();
                            if (type.equals("jdk.ExecutionSample")) {
                                summary.executionSamples++;
                                summary.methods.merge(method, 1L, Long::sum);
                                StringBuilder stack = new StringBuilder();
                                boolean probe = false;
                                for (int i = 0; i < Math.min(16, frames.size()); i++) {
                                    RecordedFrame frame = frames.get(i);
                                    String name = frame.getMethod().getType().getName() + "." + frame.getMethod().getName();
                                    if (i > 0) {
                                        stack.append(" <- ");
                                    }
                                    stack.append(name);
                                    probe |= name.startsWith("dev.fastengine.");
                                }
                                if (probe) {
                                    summary.probeSamples++;
                                }
                                summary.stacks.merge(stack.toString(), 1L, Long::sum);
                                RecordedThread thread = event.getThread("sampledThread");
                                summary.threads.merge(thread == null ? "unknown" : thread.getJavaName(), 1L, Long::sum);
                            } else {
                                summary.nativeSamples++;
                                summary.nativeMethods.merge(method, 1L, Long::sum);
                            }
                        }
                    } else if (type.equals("jdk.GarbageCollection")) {
                        summary.gcCount++;
                    } else if (type.equals("jdk.GCPhasePause")) {
                        summary.gcPauseMs += durationMs;
                        summary.longestGcPauseMs = Math.max(summary.longestGcPauseMs, durationMs);
                    } else if (type.equals("jdk.CPULoad")) {
                        double cpu = event.getFloat("jvmUser") + event.getFloat("jvmSystem");
                        summary.averageJvmCpu += cpu;
                        summary.peakJvmCpu = Math.max(summary.peakJvmCpu, cpu);
                        cpuEvents++;
                    } else if (type.equals("jdk.ClassLoadingStatistics")) {
                        summary.loadedClasses = Math.max(summary.loadedClasses, event.getLong("loadedClassCount"));
                    } else if (type.equals("jdk.FileRead") || type.equals("jdk.JavaMonitorEnter") || type.equals("jdk.ThreadPark")) {
                        String detail;
                        if (type.equals("jdk.FileRead")) {
                            summary.slowReadCount++;
                            summary.slowReadBytes += Math.max(0, event.getLong("bytesRead"));
                            summary.slowReadMs += durationMs;
                            detail = event.getString("path");
                        } else if (type.equals("jdk.JavaMonitorEnter")) {
                            summary.monitorCount++;
                            summary.monitorMs += durationMs;
                            detail = event.getClass("monitorClass").getName();
                        } else {
                            summary.parkCount++;
                            summary.parkMs += durationMs;
                            detail = "park / await";
                        }
                        RecordedStackTrace trace = event.getStackTrace();
                        StringBuilder stack = new StringBuilder();
                        if (trace != null) {
                            for (int i = 0; i < Math.min(10, trace.getFrames().size()); i++) {
                                RecordedFrame frame = trace.getFrames().get(i);
                                if (i > 0) {
                                    stack.append(" <- ");
                                }
                                stack.append(frame.getMethod().getType().getName()).append('.').append(frame.getMethod().getName());
                            }
                        }
                        RecordedThread thread = event.getThread();
                        summary.slowEvents.add(new SlowEvent(type, durationMs,
                                thread == null ? "unknown" : thread.getJavaName(), detail, stack.toString()));
                        if (summary.slowEvents.size() > 60) {
                            summary.slowEvents.sort(Comparator.comparingDouble(SlowEvent::durationMs).reversed());
                            summary.slowEvents.subList(30, summary.slowEvents.size()).clear();
                        }
                    }
                }
            }
        }
        if (cpuEvents > 0) {
            summary.averageJvmCpu /= cpuEvents;
        }
        summary.slowEvents.sort(Comparator.comparingDouble(SlowEvent::durationMs).reversed());
        if (summary.slowEvents.size() > 30) {
            summary.slowEvents.subList(30, summary.slowEvents.size()).clear();
        }
        return summary;
    }

    List<Sample> top(Map<String, Long> counts) {
        return counts.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                .thenComparing(Map.Entry.comparingByKey())).limit(30).map(entry -> new Sample(entry.getKey(), entry.getValue())).toList();
    }

    public record Sample(String name, long samples) {
    }

    public record SlowEvent(String type, double durationMs, String thread, String detail, String stack) {
    }
}
