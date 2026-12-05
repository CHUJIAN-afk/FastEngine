import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedStackTrace;
import jdk.jfr.consumer.RecordedThread;
import jdk.jfr.consumer.RecordingFile;

public final class JfrThreadStacks {
    public static void main(String[] args) throws Exception {
        int depth = args[0].startsWith("--depth=") ? Integer.parseInt(args[0].substring(8)) : 24;
        int fileArg = args[0].startsWith("--depth=") ? 1 : 0;
        Instant from = null;
        Instant to = null;
        if (args[fileArg].startsWith("--from=")) {
            from = OffsetDateTime.parse(args[fileArg++].substring(7)).toInstant();
        }
        if (args[fileArg].startsWith("--to=")) {
            to = OffsetDateTime.parse(args[fileArg++].substring(5)).toInstant();
        }
        Map<String, Map<String, Long>> byThread = new HashMap<>();
        try (RecordingFile file = new RecordingFile(Path.of(args[fileArg]))) {
            while (file.hasMoreEvents()) {
                RecordedEvent event = file.readEvent();
                if (!event.getEventType().getName().equals("jdk.ExecutionSample")) {
                    continue;
                }
                if (from != null && event.getStartTime().isBefore(from) || to != null && event.getStartTime().isAfter(to)) {
                    continue;
                }
                RecordedThread thread = event.getThread("sampledThread");
                RecordedStackTrace trace = event.getStackTrace();
                if (thread == null || trace == null) {
                    continue;
                }
                List<RecordedFrame> frames = trace.getFrames();
                StringBuilder stack = new StringBuilder();
                for (int i = 0; i < Math.min(depth, frames.size()); i++) {
                    if (i > 0) {
                        stack.append(" <- ");
                    }
                    RecordedFrame frame = frames.get(i);
                    stack.append(frame.getMethod().getType().getName()).append('.').append(frame.getMethod().getName());
                }
                byThread.computeIfAbsent(thread.getJavaName(), key -> new HashMap<>()).merge(stack.toString(), 1L, Long::sum);
            }
        }
        for (int i = fileArg + 1; i < args.length; i++) {
            if (args[i].equals("all")) {
                byThread.forEach((thread, stacks) -> {
                    System.out.println("=== " + thread);
                    stacks.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(15)
                            .forEach(entry -> System.out.println(entry.getValue() + " | " + entry.getKey()));
                });
            } else {
                Map<String, Long> stacks = byThread.get(args[i]);
                System.out.println("=== " + args[i]);
                if (stacks != null) {
                    stacks.entrySet().stream().sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(30)
                            .forEach(entry -> System.out.println(entry.getValue() + " | " + entry.getKey()));
                }
            }
        }
    }
}
