# FastEngine

Minecraft **1.20.1 / Forge / Java 17** 客户端启动性能模组。当前版本 **0.4.0** 已针对 **TFC-Wild-Fire 0.3.9** 完成专项实测与优化，同时保留启动探针与报告能力。

## 已验证优化

- **KubeJS 生成资源包索引**：按命名空间和目录缓存 `GeneratedResourcePack` 的资源列表，避免 Punchy 扫描资源时反复遍历全部生成资源。
- **Punchy 资源扫描缓存**：启动期按 `ResourceManager` 与目录缓存重复的资源栈查询。
- **Punchy 模型骨骼按需加载**：只解析 `rp_geo_map.json` 实际引用的模型骨骼，不再解析全部模型 JSON；映射解析失败时自动回退到原逻辑。
- **ModernFix 动态资源缓存**：将模型 JSON 与 blockstate 的两个 100 项懒加载缓存提升至 8192 项，减少模型解析结果被过早淘汰。干净运行中 `ModelManager` 中位数 `-1.24 s`、资源重载 `-2.30 s`、启动到主菜单 `-2.66 s`，但相邻运行波动较大。
- **资源重载任务批处理**：将纹理图集的逐精灵任务合并为批次，任务数从约 4.8 万降至约 3 千，减少线程池排队与探针包装开销。三组 A/B 中资源重载中位数约 `-1.7 s`、`ModelManager` `-0.8 s`；可用 `-Dfastengine.reload.chunkedSprites=false` 关闭。
- **ModernFix 模型位置复用**：同一次资源重载的第二次模型事件构造只复用已经生成的 block/item 模型位置，避免重复创建约 4.8 万个 `ModelResourceLocation`。

上述优化默认开启，均保留原始行为回退，不修改世界、配方或资源内容。

## 并行优化（0.3.0，风险可关闭）

- **AlekiShips PaintedTexture 并行预合成**：把 32 个纹理生成器的 `NativeImage` 解码、缩放和像素合成放到后台线程并行执行；纹理注册与 OpenGL 上传仍在主线程完成。
- 该功能默认开启，但属于风险优化。若出现船体纹理异常、驱动崩溃或线程冲突，使用 `-Dfastengine.parallel.paintedTextures=false` 单独关闭；使用 `-Dfastengine.parallel.disabled=true` 可关闭全部并行优化。
- 干净环境 3 次交错测试中，PaintedTexture 应用中位数从 `6.87 s` 降至 `2.74 s`；总启动中位数从 `75.91 s` 降至 `69.84 s`。

## 安装

1. 使用 Java 17 与 Forge 1.20.1（本次实测为 `47.4.23`）。
2. 将 `build/libs/fastengine-1.20.1-0.4.0.jar` 放入游戏实例的 `mods`。
3. 启动并等待进入主菜单。探针会在首个完整客户端界面帧后写出报告。

客户端模组，仅需安装在客户端；服务端无需安装。

## 实测结果

测试环境：Windows 11、i7-12800HX / 24 线程、16 GB 内存、RTX 4070 Laptop、Java 17.0.14、`-Xms4G -Xmx8G`。所有运行使用同一实例、同一启动器和同一 JVM 参数；比较采用暖缓存运行。以下为 **0.2.0 低噪声时段的保守对照**：

| 指标 | 基线 | 优化后 | 变化 |
|---|---:|---:|---:|
| 启动到主菜单（外部墙钟） | 83.45 s | 73.45 s | **-10.00 s（-12.0%）** |
| JVM 启动到采集结束 | 78.02 s | 68.50 s | -9.52 s |
| 首次资源重载 | 35.92 s | 26.07 s | **-9.86 s（-27.4%）** |
| Punchy 应用阶段 | 10.43 s | 1.58 s | **-8.85 s（-84.9%）** |

优化后连续复测为 `73.49 s`、`73.45 s`，结果稳定。关闭优化开关的对照运行仍为 `83.45 s`。

最终 `0.2.0` 复测进入主菜单用时 `72.4 s`，该运行用于稳定性验证。测试条件和各轮测量结果见 [详细基准说明](docs/benchmarks/tfc-wild-fire-0.3.9.md)。

后续测试期间检测到其他 Java 性能测试进程同时运行，绝对墙钟出现明显波动。`tools/mcbench/run-client.ps1` 现在会为每次运行写出 `host.json`，记录 CPU 负载、可用内存和其他 Java 进程；判断收益时优先使用同一进程内的阶段耗时与成对 A/B。

### 0.3.0 干净环境 A/B（3 次中位数）

其他 Java 进程在每次运行中的 CPU 增量仅 `0.12–0.45 s`，视为低噪声。

| 配置 | 启动到主菜单 | 首次资源重载 | PaintedTexture |
|---|---:|---:|---:|
| 0.2.0 基线 | 73.86 s | 26.77 s | 6.98 s |
| 0.3.0 并行关闭 | 75.91 s | 27.33 s | 6.87 s |
| 0.3.0 并行开启 | 69.84 s | 23.38 s | 2.74 s |

并行开启相对 0.2.0 基线快 **4.02 s（5.4%）**；相对同 JAR 关闭并行快 **6.07 s（8.0%）**。

### 0.4.0 ModernFix 缓存上限

`fastengine.modernfix.cacheSize` 默认 `8192`，可设为 `100` 恢复 ModernFix 原值。4 次 100 项与 3 次 8192 项低噪声运行的中位数为：

| 配置 | 启动到主菜单 | 首次资源重载 | ModelManager | ModelManager 准备 |
|---|---:|---:|---:|---:|
| 100 项 | 66.92 s | 29.81 s | 16.32 s | 12.22 s |
| 8192 项 | 64.26 s | 27.51 s | 15.08 s | 11.15 s |

跨启动 `BakedModel` 几何缓存也已实测：105 MB 缓存读取 1.69 s，若命中 49,463 次、回退 69,378 次，`ModelManager` 反而变慢约 0.58 s，因此不采用并已移除。

### 0.4.0 模型任务调度

同一实例、6 GB 堆、低噪声三组交错 A/B：

| 配置 | 首次资源重载 | ModelManager | 准备阶段 | 准备任务 CPU |
|---|---:|---:|---:|---:|
| 精灵逐任务调度（关闭批处理） | 23.91 s | 13.60 s | 10.05 s | 36.46 s |
| 精灵批次调度（默认开启） | 22.23 s | 12.84 s | 9.61 s | 33.50 s |

任务数中位数从 48,361 降至约 3,049，累计排队时间从约 16,000,000 ms 降至约 1,000 ms。实际墙钟会受 OS 缓存和其他游戏进程影响；单组最佳为资源重载 `-3.37 s`，也有一组基本持平。

## 开关

| JVM 参数 | 默认 | 作用 |
|---|---|---|
| `-Dfastengine.optimization.disabled=true` | false | 只关闭启动优化，保留探针和报告 |
| `-Dfastengine.disabled=true` | false | 关闭全部探针和 Mixin 注入 |
| `-Dfastengine.parallel.disabled=true` | false | 关闭所有并行优化 |
| `-Dfastengine.parallel.paintedTextures=false` | true | 关闭 AlekiShips 纹理并行预合成 |
| `-Dfastengine.modernfix.cacheSize=8192` | 8192 | ModernFix 模型/blockstate 懒加载缓存上限；设为 100 恢复原值 |
| `-Dfastengine.reload.chunkedSprites=false` | true | 关闭纹理精灵批量任务调度 |
| `-Dfastengine.reload.spriteBatchSize=16` | 16 | 每个精灵批次的元素数，需配合批量调度使用 |
| `-Dfastengine.jfr=false` | 默认启用 JFR | 关闭 JFR，降低采样开销 |
| `-Dfastengine.timeoutSeconds=600` | 300 | 采样超时秒数 |
| `-Dfastengine.reportDir=D:/reports/fastengine` | 实例 `logs/fastengine` | 自定义报告目录 |

## 报告

默认输出到实例的 `logs/fastengine/latest.md` 与 `latest.json`，每次启动另存带时间戳的 `report.md`、`metrics.json` 和 `startup.jfr`。

报告包含启动阶段、资源重载监听器、准备/屏障/应用任务耗时、JFR 热点方法、调用栈、线程样本、慢 I/O、锁等待和 GC。采样口径说明见报告开头。

## 手动测试建议

1. 进入主菜单，确认背景、标题布局、加载动画正常。
2. 进入存档，检查手持物品、Punchy 动画、KubeJS 配方/任务和 JEI。
3. 按 `F3+T` 重载资源包，确认无崩溃或资源缺失。
4. 检查日志中是否有新的 `fastengine` Mixin 错误；其他模组的既有警告不作为本模组回归。

## 构建

将 `JAVA_HOME` 指向 JDK 17，然后在仓库根目录运行。

```powershell
.\gradlew.bat build
```

构建会运行自动测试并生成最终 JAR。测试覆盖报告/JSON 输出、真实 JFR 读取、异步屏障语义和探针目标注入。

## 本地基准工具

- 实例：`D:\MinecraftInstances\TFC-Wild-Fire-0.3.9`
- 启动脚本：`tools/mcbench/run-client.ps1`
- JFR 线程/等待分析：`tools/mcbench/JfrThreadStacks.java`、`tools/mcbench/JfrWaits.java`
- 宿主噪声快照：每次运行写到报告目录的 `host.json`

脚本使用独立实例，不改动 `E:\Minecraft\.minecraft\versions\TFC_Wild_Fire` 中原有实例。

手动试玩时使用 `-KeepRunning`，游戏不会在报告写出后自动结束：

```powershell
powershell -ExecutionPolicy Bypass -File .\tools\mcbench\run-client.ps1 -KeepRunning
```
