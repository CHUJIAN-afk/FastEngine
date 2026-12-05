import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedStackTrace;
import jdk.jfr.consumer.RecordingFile;

public final class JfrBuckets {
    public static void main(String[] args) throws Exception {
        var from = OffsetDateTime.parse(args[1]).toInstant();
        var to = OffsetDateTime.parse(args[2]).toInstant();
        Map<String, Integer> buckets = new HashMap<>();
        Map<String, Integer> top = new HashMap<>();
        try (RecordingFile file = new RecordingFile(Path.of(args[0]))) {
            while (file.hasMoreEvents()) {
                RecordedEvent event = file.readEvent();
                if (!event.getEventType().getName().equals("jdk.ExecutionSample")
                        || event.getStartTime().isBefore(from) || event.getStartTime().isAfter(to)) {
                    continue;
                }
                RecordedStackTrace trace = event.getStackTrace();
                if (trace == null) {
                    continue;
                }
                StringBuilder stack = new StringBuilder();
                for (int i = 0; i < Math.min(12, trace.getFrames().size()); i++) {
                    RecordedFrame frame = trace.getFrames().get(i);
                    if (i > 0) {
                        stack.append(" <- ");
                    }
                    stack.append(frame.getMethod().getType().getName()).append('.').append(frame.getMethod().getName());
                }
                String value = stack.toString();
                String bucket = value.contains("ModelBakery") || value.contains("BlockModel") || value.contains("ModelLocation")
                        || value.contains("ModelBakeEvent") || value.contains("ModelManager.m_246") ? "model"
                        : value.contains("Sprite") || value.contains("TextureAtlas") || value.contains("Mipmap") || value.contains("AtlasSet") ? "texture"
                        : value.contains("FontManager") || value.contains("Unihex") ? "font"
                        : value.contains("GeckoLib") ? "geckolib" : "other";
                buckets.merge(bucket, 1, Integer::sum);
                top.merge(value, 1, Integer::sum);
            }
        }
        buckets.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .forEach(entry -> System.out.println(entry.getKey() + "=" + entry.getValue()));
        top.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(30)
                .forEach(entry -> System.out.println(entry.getValue() + " | " + entry.getKey()));
    }
}
