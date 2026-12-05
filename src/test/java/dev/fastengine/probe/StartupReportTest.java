package dev.fastengine.probe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.LockSupport;
import jdk.jfr.Recording;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StartupReportTest {
    @TempDir
    Path directory;

    @Test
    void exportsUtf8MetricsAndReportWithoutJfr() throws Exception {
        ProbeSnapshot snapshot = new ProbeSnapshot(1, Instant.parse("2026-11-02T00:00:00Z"),
                "title_screen_first_frame", 2500, 12500, 10000, 90,
                Map.of("java", "17"), List.of(new ProbeSnapshot.Mod("testmod", "1.2")),
                List.of(new ProbeSnapshot.Phase("模型 | 准备", 50, 150, true, "")),
                List.of(new ProbeSnapshot.Listener("模型", "test.ModelLoader", 1, 200, 500, 150, 250,
                        50, 40, 70, 1, 4, true, "", 300)), List.of("JFR disabled"));

        Path report = new StartupReport().write(directory, snapshot, null);
        String markdown = Files.readString(report);
        JsonObject metrics = JsonParser.parseString(Files.readString(report.resolveSibling("metrics.json"))).getAsJsonObject();

        assertTrue(markdown.contains("FastEngine 启动性能报告"));
        assertTrue(markdown.contains("模型 \\| 准备"));
        assertTrue(markdown.contains("test.ModelLoader"));
        assertTrue(markdown.contains("2500.00 ms"));
        assertFalse(markdown.contains("属于不完整报告"));
        assertEquals(1, metrics.get("schemaVersion").getAsInt());
        assertEquals(500, metrics.getAsJsonArray("listeners").get(0).getAsJsonObject().get("wallMs").getAsDouble());
        assertEquals("testmod", metrics.getAsJsonArray("mods").get(0).getAsJsonObject().get("id").getAsString());
        assertEquals(markdown, Files.readString(directory.resolve("latest.md")));
        assertEquals(metrics, JsonParser.parseString(Files.readString(directory.resolve("latest.json"))));
    }

    @Test
    void marksTimeoutAndUnfinishedPhasesAsPartial() throws Exception {
        ProbeSnapshot snapshot = new ProbeSnapshot(1, Instant.now(), "startup_timeout", 1000, 301000,
                300000, 0, Map.of(), List.of(),
                List.of(new ProbeSnapshot.Phase("pending", 10, 299990, false, "")), List.of(), List.of());

        Path report = new StartupReport().write(directory, snapshot, null);

        assertTrue(Files.readString(report).contains("属于不完整报告"));
        assertFalse(JsonParser.parseString(Files.readString(report.resolveSibling("metrics.json"))).getAsJsonObject()
                .getAsJsonArray("phases").get(0).getAsJsonObject().get("complete").getAsBoolean());
    }

    @Test
    void exportsAndParsesRealJfrAndExcludesEventsAfterMeasurementEnd() throws Exception {
        Path input = directory.resolve("input.bin");
        Files.write(input, new byte[16384]);
        Instant start = Instant.now();
        try (Recording recording = new Recording()) {
            recording.enable("jdk.FileRead").withThreshold(Duration.ZERO).withStackTrace();
            recording.enable("jdk.ThreadPark").withThreshold(Duration.ZERO).withStackTrace();
            recording.start();
            Files.readAllBytes(input);
            LockSupport.parkNanos(1_000_000);
            Instant end = Instant.now();
            ProbeSnapshot snapshot = new ProbeSnapshot(1, start, "title_screen_first_frame", 0, 100,
                    Duration.between(start, end).toNanos() / 1_000_000.0, 0,
                    Map.of(), List.of(), List.of(), List.of(), List.of());

            Path report = new StartupReport().write(directory, snapshot, recording);
            JsonObject metrics = JsonParser.parseString(Files.readString(report.resolveSibling("metrics.json"))).getAsJsonObject();

            assertTrue(Files.size(report.resolveSibling("startup.jfr")) > 0);
            assertTrue(metrics.getAsJsonObject("jfr").get("parkCount").getAsLong() > 0);
            assertTrue(metrics.getAsJsonObject("jfr").get("slowReadBytes").getAsLong() >= 16384);
            assertEquals(0, JfrSummary.read(report.resolveSibling("startup.jfr"), start).parkCount);
            assertTrue(metrics.get("jfrError").getAsString().isEmpty());
        }
    }
}
