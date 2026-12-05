import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedStackTrace;
import jdk.jfr.consumer.RecordedThread;
import jdk.jfr.consumer.RecordingFile;

public final class JfrWaits {
    public static void main(String[] args) throws Exception {
        var from = OffsetDateTime.parse(args[1]).toInstant();
        var to = OffsetDateTime.parse(args[2]).toInstant();
        List<Wait> waits = new ArrayList<>();
        try (RecordingFile file = new RecordingFile(Path.of(args[0]))) {
            while (file.hasMoreEvents()) {
                RecordedEvent event = file.readEvent();
                String type = event.getEventType().getName();
                if (!type.equals("jdk.ThreadPark") && !type.equals("jdk.JavaMonitorEnter") && !type.equals("jdk.FileRead")) {
                    continue;
                }
                if (event.getStartTime().isBefore(from) || event.getStartTime().isAfter(to)) {
                    continue;
                }
                RecordedThread thread = event.getThread();
                RecordedStackTrace trace = event.getStackTrace();
                StringBuilder stack = new StringBuilder();
                if (trace != null) {
                    for (int i = 0; i < Math.min(24, trace.getFrames().size()); i++) {
                        RecordedFrame frame = trace.getFrames().get(i);
                        if (i > 0) {
                            stack.append(" <- ");
                        }
                        stack.append(frame.getMethod().getType().getName()).append('.').append(frame.getMethod().getName());
                    }
                }
                waits.add(new Wait(type, event.getDuration().toMillis(), thread == null ? "unknown" : thread.getJavaName(), stack.toString()));
            }
        }
        waits.stream().sorted(Comparator.comparingLong(Wait::durationMs).reversed()).limit(80)
                .forEach(wait -> System.out.println(wait.durationMs() + " | " + wait.thread() + " | " + wait.type() + " | " + wait.stack()));
    }

    private record Wait(String type, long durationMs, String thread, String stack) {
    }
}
