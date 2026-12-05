package dev.fastengine.probe;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import jdk.jfr.Recording;
import jdk.jfr.RecordingState;

public final class StartupReport {
    public Path write(Path directory, ProbeSnapshot snapshot, Recording recording) throws IOException {
        String name = "startup-" + DateTimeFormatter.ofPattern("uuuuMMdd-HHmmss-SSS").withZone(ZoneOffset.UTC).format(snapshot.startedAt());
        Path run = Files.createDirectories(directory.resolve(name));
        JfrSummary jfr = null;
        String jfrError = "";
        if (recording != null) {
            if (recording.getState() == RecordingState.RUNNING) {
                recording.stop();
            }
            Path flightRecording = run.resolve("startup.jfr");
            try {
                recording.dump(flightRecording);
                jfr = JfrSummary.read(flightRecording, snapshot.startedAt().plusNanos((long) (snapshot.observedStartupMs() * 1_000_000)));
            } catch (IOException error) {
                jfrError = error.toString();
            }
        }

        Gson gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("schemaVersion", snapshot.schemaVersion());
        metrics.put("startedAtUtc", snapshot.startedAt().toString());
        metrics.put("outcome", snapshot.outcome());
        metrics.put("jvmUptimeAtProbeMs", snapshot.jvmUptimeAtProbeMs());
        metrics.put("jvmUptimeAtEndMs", snapshot.jvmUptimeAtEndMs());
        metrics.put("observedStartupMs", snapshot.observedStartupMs());
        metrics.put("recorderSetupMs", snapshot.recorderSetupMs());
        metrics.put("environment", snapshot.environment());
        metrics.put("mods", snapshot.mods());
        metrics.put("phases", snapshot.phases());
        metrics.put("listeners", snapshot.listeners());
        metrics.put("warnings", snapshot.warnings());
        if (jfr != null) {
            Map<String, Object> flightMetrics = new LinkedHashMap<>();
            flightMetrics.put("executionSamples", jfr.executionSamples);
            flightMetrics.put("nativeSamples", jfr.nativeSamples);
            flightMetrics.put("samplesWithProbeFrames", jfr.probeSamples);
            flightMetrics.put("gcCount", jfr.gcCount);
            flightMetrics.put("gcPauseMs", jfr.gcPauseMs);
            flightMetrics.put("longestGcPauseMs", jfr.longestGcPauseMs);
            flightMetrics.put("slowReadCount", jfr.slowReadCount);
            flightMetrics.put("slowReadBytes", jfr.slowReadBytes);
            flightMetrics.put("slowReadMs", jfr.slowReadMs);
            flightMetrics.put("monitorCount", jfr.monitorCount);
            flightMetrics.put("monitorMs", jfr.monitorMs);
            flightMetrics.put("parkCount", jfr.parkCount);
            flightMetrics.put("parkMs", jfr.parkMs);
            flightMetrics.put("averageJvmCpu", jfr.averageJvmCpu);
            flightMetrics.put("peakJvmCpu", jfr.peakJvmCpu);
            flightMetrics.put("loadedClasses", jfr.loadedClasses);
            flightMetrics.put("firstEventUtc", jfr.firstEvent == null ? "" : jfr.firstEvent.toString());
            flightMetrics.put("topMethods", jfr.top(jfr.methods));
            flightMetrics.put("topStacks", jfr.top(jfr.stacks));
            flightMetrics.put("topThreads", jfr.top(jfr.threads));
            flightMetrics.put("topNativeMethods", jfr.top(jfr.nativeMethods));
            flightMetrics.put("slowEvents", jfr.slowEvents);
            metrics.put("jfr", flightMetrics);
        }
        metrics.put("jfrError", jfrError);
        Files.writeString(run.resolve("metrics.json"), gson.toJson(metrics), StandardCharsets.UTF_8);

        StringBuilder report = new StringBuilder();
        report.append("# FastEngine 启动性能报告\n\n");
        report.append("- 采集时间（UTC）：").append(snapshot.startedAt()).append('\n');
        report.append("- 结束原因：`").append(snapshot.outcome()).append("`\n");
        report.append("- JVM 启动至采集结束：").append(number(snapshot.jvmUptimeAtEndMs())).append(" ms\n");
        report.append("- 探针启动前未细分的时间：").append(number(snapshot.jvmUptimeAtProbeMs())).append(" ms\n");
        report.append("- 实际观测区间：").append(number(snapshot.observedStartupMs())).append(" ms\n");
        report.append("- JFR 初始化开销（包含在观测区间内）：").append(number(snapshot.recorderSetupMs())).append(" ms\n\n");
        if (!snapshot.outcome().equals("title_screen_first_frame") && !snapshot.outcome().equals("accessibility_onboarding_first_frame")) {
            report.append("> 本次采集未确认主菜单首帧，属于不完整报告。超时或退出时间不能当作成功启动时间。\n\n");
        }
        report.append("## 测量口径\n\n");
        report.append("终点是 TitleScreen 显示、加载覆盖层消失且完成一次渲染帧；首次启动也允许无障碍引导页作为终点，避免把等待用户点击的时间计入启动。包含加载覆盖层退场时间，不等待菜单淡入动画结束。JVM 启动前的启动器操作不在范围内。模组发现、依赖校验等发生在探针加载前的工作只有 JVM 累计时间，没有逐项归因。\n\n");
        report.append("阶段允许嵌套和并行，不能直接相加。监听器总耗时包含排队、准备屏障及前序监听器依赖；准备任务、应用任务和排队时间按任务累加，是墙钟时间而非线程 CPU 时间，多线程下可能超过启动总时间。同步调用可能包含内联执行任务，不能再次相加。未到达屏障的字段以 -1 表示。\n\n");
        report.append("JFR 方法占比是 Java 执行样本中的比例，不是精确耗时，也不能代表可节省时间。原生方法样本单列；park 经常是空闲线程正常等待，必须结合线程和栈判断。文件读取只统计达到 10 ms 的事件，锁等待和 park 只统计达到 20 ms 的事件；均非完整 I/O 或等待总量。采集上限 128 MiB，超长启动可能丢弃较早事件。探针自身和 JFR 会增加开销。\n\n");
        report.append("## 环境\n\n");
        snapshot.environment().forEach((key, value) -> report.append("- ").append(key).append(": ").append(value).append('\n'));
        report.append("- 模组数量：").append(snapshot.mods().size()).append("（完整清单见 metrics.json）\n");
        for (String warning : snapshot.warnings()) {
            report.append("- 提示：").append(warning).append('\n');
        }
        if (!jfrError.isEmpty()) {
            report.append("- JFR 导出或解析失败：").append(jfrError).append('\n');
        }
        report.append("\n## 启动阶段\n\n| 阶段 | 开始 ms | 耗时 ms | 完成 | 错误 |\n|---|---:|---:|---|---|\n");
        snapshot.phases().stream().sorted(Comparator.comparingDouble(ProbeSnapshot.Phase::startMs)).forEach(phase -> report
                .append('|').append(cell(phase.name())).append('|').append(number(phase.startMs())).append('|')
                .append(number(phase.durationMs())).append('|').append(phase.complete()).append('|').append(cell(phase.error())).append("|\n"));
        report.append("\n## 资源监听器（按执行任务累计耗时排序）\n\n");
        report.append("| 轮次 / 名称 | 总耗时 ms | 准备至屏障 ms | 屏障等待 ms | 准备任务 ms | 应用任务 ms | 排队累计 ms | 同步调用 ms | 任务数 | 完成 |\n");
        report.append("|---|---:|---:|---:|---:|---:|---:|---:|---:|---|\n");
        List<ProbeSnapshot.Listener> listeners = snapshot.listeners().stream().sorted(Comparator
                .comparingDouble((ProbeSnapshot.Listener listener) -> listener.preparationTaskMs() + listener.applicationTaskMs()).reversed()).toList();
        for (ProbeSnapshot.Listener listener : listeners) {
            report.append('|').append(listener.reload()).append(" / ").append(cell(listener.name())).append('|')
                    .append(number(listener.wallMs())).append('|').append(number(listener.preparationElapsedMs())).append('|')
                    .append(number(listener.barrierWaitMs())).append('|').append(number(listener.preparationTaskMs())).append('|')
                    .append(number(listener.applicationTaskMs())).append('|').append(number(listener.queuedTaskMs())).append('|')
                    .append(number(listener.synchronousCallMs())).append('|').append(listener.taskCount()).append('|').append(listener.complete()).append("|\n");
        }
        report.append("\n监听器完整类名、起始时间和异常见 metrics.json。列表未截断。\n");
        if (jfr != null) {
            report.append("\n## JVM 采样\n\n");
            report.append("- Java 执行样本：").append(jfr.executionSamples).append("；包含探针栈帧：").append(jfr.probeSamples).append('\n');
            report.append("- 原生方法样本：").append(jfr.nativeSamples).append('\n');
            report.append("- GC 次数：").append(jfr.gcCount).append("；暂停累计：").append(number(jfr.gcPauseMs))
                    .append(" ms；最长暂停：").append(number(jfr.longestGcPauseMs)).append(" ms\n");
            report.append("- 慢文件读取：").append(jfr.slowReadCount).append(" 次 / ").append(number(jfr.slowReadMs)).append(" ms / ")
                    .append(jfr.slowReadBytes).append(" bytes\n");
            report.append("- 锁等待：").append(jfr.monitorCount).append(" 次 / ").append(number(jfr.monitorMs)).append(" ms\n");
            report.append("- park 等待：").append(jfr.parkCount).append(" 次 / ").append(number(jfr.parkMs)).append(" ms（跨线程累计）\n");
            report.append("- JVM CPU（全机容量归一）：平均 ").append(number(jfr.averageJvmCpu * 100)).append("%，峰值 ")
                    .append(number(jfr.peakJvmCpu * 100)).append("%\n");
            report.append("- 已加载类数量峰值（周期采样）：").append(jfr.loadedClasses).append('\n');
            appendCounts(report, "Java 热点方法", jfr.top(jfr.methods), jfr.executionSamples);
            appendCounts(report, "Java 热点调用栈（栈顶在左，最多 16 层）", jfr.top(jfr.stacks), jfr.executionSamples);
            appendCounts(report, "线程执行样本", jfr.top(jfr.threads), jfr.executionSamples);
            appendCounts(report, "原生方法样本", jfr.top(jfr.nativeMethods), jfr.nativeSamples);
            report.append("\n### 最慢 I/O 与等待事件\n\n| 类型 | 耗时 ms | 线程 | 对象 | 调用栈 |\n|---|---:|---|---|---|\n");
            for (JfrSummary.SlowEvent event : jfr.slowEvents) {
                report.append('|').append(event.type()).append('|').append(number(event.durationMs())).append('|')
                        .append(cell(event.thread())).append('|').append(cell(event.detail())).append('|').append(cell(event.stack())).append("|\n");
            }
        }
        report.append("\n## 后续排查优先级\n\n");
        if (!listeners.isEmpty()) {
            ProbeSnapshot.Listener first = listeners.get(0);
            report.append("- 优先核对 `").append(first.className()).append("`：经传入执行器执行的任务累计 ")
                    .append(number(first.preparationTaskMs() + first.applicationTaskMs())).append(" ms；结合 JFR 栈判断实际工作。此排序可能遗漏在其他执行器或同步调用中执行的工作。\n");
        }
        if (jfr != null && jfr.gcPauseMs > snapshot.observedStartupMs() * 0.05) {
            report.append("- GC 暂停超过观测区间的 5%，建议继续检查热点分配和堆配置；本版未开启分配栈采样。\n");
        }
        report.append("- 将阶段最长项、执行热点、主线程等待栈相互印证，再确定可优化路径；这份报告没有把等待时间或采样占比直接换算成优化收益。\n");
        report.append("- 本版只采集证据。使用相同整合包、Java、参数与资源包重复启动 3 次，分别保留首次启动和缓存后的结果，避免混比。\n");
        Path reportPath = run.resolve("report.md");
        Files.writeString(reportPath, report, StandardCharsets.UTF_8);
        Files.copy(run.resolve("metrics.json"), directory.resolve("latest.json"), StandardCopyOption.REPLACE_EXISTING);
        Files.copy(reportPath, directory.resolve("latest.md"), StandardCopyOption.REPLACE_EXISTING);
        return reportPath;
    }

    private void appendCounts(StringBuilder report, String title, List<JfrSummary.Sample> counts, long total) {
        report.append("\n### ").append(title).append("\n\n| 方法 / 栈 / 线程 | 样本数 | 占比 |\n|---|---:|---:|\n");
        for (JfrSummary.Sample sample : counts) {
            report.append('|').append(cell(sample.name())).append('|').append(sample.samples()).append('|')
                    .append(number(total == 0 ? 0 : sample.samples() * 100.0 / total)).append("%|\n");
        }
    }

    private String number(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private String cell(String value) {
        return value == null ? "" : value.replace("|", "\\|").replace("\n", " ").replace("\r", " ");
    }
}
