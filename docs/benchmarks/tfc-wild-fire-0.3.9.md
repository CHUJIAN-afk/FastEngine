# TFC-Wild-Fire 0.3.9 启动基准

## 范围

- 整合包：`TFC-Wild-Fire-Client-0.3.9.mrpack`
- Minecraft：1.20.1
- Forge：47.4.23
- Java：JetBrains Runtime 17.0.14
- 内存：`-Xms4G -Xmx8G`
- 实例：`D:\MinecraftInstances\TFC-Wild-Fire-0.3.9`

整合包按 `modrinth.index.json` 重新下载，210 个清单文件逐个校验 SHA-1（Windows 不允许文件名中的 `?`，实际保存为 `_`），overrides 原样复制。

## 结果

| 运行 | 外部墙钟 | JVM 结束 | 首次资源重载 | Punchy 应用 |
|---|---:|---:|---:|---:|
| 暖缓存基线 | 85.48 s | 80.99 s | 37.88 s | 10.38 s |
| 同 JAR 关闭优化 | 83.45 s | 78.02 s | 35.92 s | 10.43 s |
| 优化第 1 轮（KubeJS + 扫描缓存） | 77.48 s | 72.15 s | 29.99 s | 4.32 s |
| 优化第 2 轮（加入模型按需加载） | 73.49 s | 69.78 s | 27.10 s | 1.61 s |
| 优化复测 | 73.45 s | 68.50 s | 26.07 s | 1.58 s |
| 0.2.0 复测（5 秒驻留） | 72.41 s | 70.06 s | 26.12 s | 1.53 s |

最终同 JAR 对照收益：外部墙钟 **-10.00 s（-12.0%）**，资源重载 **-9.86 s（-27.4%）**，Punchy 应用阶段 **-8.85 s（-84.9%）**。

## 证据与对应改动

### KubeJS 资源索引

基线的 JFR 热点中，`GeneratedResourcePack.m_8031_` 内的 `String.startsWith` 采样为 152 次，调用链经过 Punchy 的 `tryListResourceStacks`。原因是每次目录查询都遍历完整生成资源表。改为按命名空间/目录索引后，该热点降至 18 次以内。

### Punchy 资源扫描缓存

`tryListResourceStacks` 在启动期对同一 `ResourceManager` 和目录重复枚举资源栈。缓存仅在探针运行期间生效，资源管理器变化时清空，不改变游戏运行期行为。

### Punchy 模型骨骼按需加载

原实现 `ResourcePackGeoRegistry.loadModelBones` 会遍历并解析全部模型 JSON，即使 `rp_geo_map.json` 只引用少量模型。新实现先加载映射，再只为被引用的模型读取骨骼数据；映射条件模型通过反射读取，反射失败时回退到原全量加载。

## 0.3.0 并行 PaintedTexture

AlekiShips 的 `PaintedTextureGenerator` 在应用阶段逐个解码、缩放和合成船体纹理。0.3.0 将 16 个染料的 `NativeImage` 合成放入后台线程，主线程只执行纹理注册和 OpenGL 上传。

干净环境交错 A/B，每组 3 次取中位数，其他 Java 进程每次运行 CPU 增量仅 `0.12–0.45 s`：

| 配置 | 启动到主菜单 | 首次资源重载 | PaintedTexture |
|---|---:|---:|---:|
| 0.2.0 基线 | 73.86 s | 26.77 s | 6.98 s |
| 0.3.0 并行关闭 | 75.91 s | 27.33 s | 6.87 s |
| 0.3.0 并行开启 | 69.84 s | 23.38 s | 2.74 s |

并行开启相对 0.2.0 基线快 **4.02 s（5.4%）**，相对同 JAR 关闭并行快 **6.07 s（8.0%）**。此前受其他 Java 测试进程干扰的 `84.4–88.5 s` 数据不纳入结论。

该功能默认开启，可用 `-Dfastengine.parallel.paintedTextures=false` 单独关闭。由于涉及后台线程与主线程纹理上传交接，建议在船体、染料和资源包重载后人工确认视觉正确性。

`tools/mcbench/run-client.ps1` 会为每次运行生成 `host.json`，其中包含运行前后的 CPU 负载、空闲内存和其他 Java 进程列表；低于扰复测应优先选择其他 Java 进程空闲的时段。

## 剩余瓶颈

最终报告的剩余热点主要是：

- `ModelManager` 模型烘焙与 4.8 万级准备任务。
- YACL / FancyMenu 的 GIF 预解码和 PNG 帧处理。
- AlekiShips `PaintedTextureGenerator` 的纹理合成。
- Forge/Mixin 类转换与 ModLauncher 启动前阶段。

这些项目继续优化的风险高于本轮资源枚举优化，当前版本保留现状。

## 0.4.0 ModernFix 缓存上限

ModernFix 5.27.83 的 `ModelManagerMixin` 对 `models/**/*.json` 和 `blockstates/**/*.json` 使用两个上限为 100 的懒加载缓存。FastEngine 通过 `ModernFixCacheMixin` 将上限提升至 8192，并保留 `-Dfastengine.modernfix.cacheSize=100` 回退开关。

只采用同时满足以下条件的运行：`host.json` 中其他 Java 进程 CPU 增量低于 `0.5 s`、没有新出现的 Java 进程、进程正常写出首屏报告。`cache-100-2`、`cache-8192-2` 有并行 Java 负载，排除；`cache-8192-3/3b` 在模型阶段前因宿主页文件耗尽发生 native OOM，也排除。

| 运行 | 外部墙钟（扣除 5 s 驻留） | 首屏 JVM 时间 | 资源重载 | ModelManager | 准备阶段 | 准备任务 CPU |
|---|---:|---:|---:|---:|---:|---:|
| 100-1 | 88.06 | 70.18 | 31.52 | 17.95 | 13.51 | 47.41 |
| 100-3 | 86.14 | 66.54 | 29.22 | 16.65 | 12.71 | 41.11 |
| 100-4 | 83.84 | 67.30 | 30.40 | 15.99 | 11.73 | 35.28 |
| 100-5 | 69.88 | 54.31 | 22.67 | 12.78 | 9.56 | 33.32 |
| 8192-1 | 82.03 | 64.70 | 27.51 | 15.08 | 11.15 | 37.68 |
| 8192-4 | 79.78 | 64.26 | 27.51 | 15.36 | 11.22 | 37.03 |
| 8192-5 | 69.75 | 54.01 | 22.53 | 12.67 | 9.32 | 32.55 |
| **100 中位数** | **84.99** | **66.92** | **29.81** | **16.32** | **12.22** | **38.20** |
| **8192 中位数** | **79.78** | **64.26** | **27.51** | **15.08** | **11.15** | **37.03** |

中位数变化：首屏 `-2.66 s`、资源重载 `-2.30 s`、ModelManager `-1.24 s`、准备阶段 `-1.07 s`。相邻同环境的 `8192-5` / `100-5` 差异只有 `0.30 s`，说明收益受 OS 缓存和运行环境影响较大；结论是“不允许模型缓存过早淘汰有小幅帮助”，不是稳定的大幅加速。

两次失败运行的宿主现场分别是：

- 物理内存 16 GB，开始前仅约 5.5 GB 可用，页文件几乎耗尽；JVM 在 C2 编译线程分配 native arena 时失败。
- 随后同一宿主在 `-Xmx4.5G`、`cacheSize=100` 时仍因页文件仅剩数 MB 失败，证明不是 8192 配置单独导致，排除出 A/B。

## 0.4.0 模型任务调度

`SpriteLoader.runSpriteSuppliers` 原本为每个精灵创建一个独立 `CompletableFuture`。在 10 个图集准备阶段，这会产生约 48,000 个短任务，并让任务排队与探针包装开销进入主线程屏障等待。

FastEngine 将同一图集的精灵按 16 个一批提交，线程池任务数从约 48,000 降至约 3,000。6 GB 堆、低噪声三组交错 A/B 的中位数：

| 配置 | 首次资源重载 | ModelManager | 准备阶段 | 准备任务 CPU | 任务数 |
|---|---:|---:|---:|---:|---:|
| 逐精灵任务（关闭批处理） | 23.91 s | 13.60 s | 10.05 s | 36.46 s | 48,361 |
| 16 个精灵一批（默认） | 22.23 s | 12.84 s | 9.61 s | 33.50 s | 3,049 |

单组最佳运行中，批处理把资源重载从 `25.60 s` 降至 `22.23 s`、ModelManager 从 `14.72 s` 降至 `12.84 s`；也有一组基本持平，因此收益主要来自消除任务洪峰，实际墙钟仍受 OS 缓存和宿主负载影响。

最终默认 8 GB 堆验证运行：首次资源重载 `20.63 s`、ModelManager `11.65 s`、任务数 3,049，未出现 FastEngine Mixin 错误。

另外，ModernFix 在一次模型重载中会构造两次 `ModelBakeEventHelper`。FastEngine 缓存第一次已生成的 block/item 模型位置集合，在第二次 `onModelBake` 中跳过重复的 `ModelResourceLocation` 创建。JFR 中 `onModelBake` 的 `ModelLocationBuilder.generateForBlock` 采样降为 0；该缓存只在内存中保留，不写入磁盘。

可用 `-Dfastengine.reload.chunkedSprites=false` 关闭批量精灵调度，或用 `-Dfastengine.optimization.disabled=true` 关闭本模组所有启动优化。

## 全资源哈希基准

一次性基准工具已随跨启动缓存试验清理；以下保留当时的测量结果。输入覆盖 `mods`、`resourcepacks`、`kubejs`、`config`、`defaultconfigs`、`ldlib`、`fancymenu_data` 及 `options.txt` 等启动相关文件，共 21,791 个文件、1,008,055,882 字节。

| 方案 | 8 线程首次 | 8 线程热缓存中位数 | 1 线程热缓存 | 读取量 |
|---|---:|---:|---:|---:|
| 外层文件 SHA-256 | 1.53 s | 0.99–1.00 s | 2.94 s | 1.01 GB |
| 逐 JAR 解压模型资源 | 3.27–3.30 s | 3.32 s | 8.26 s | 406 MB 解压后 |

结论：全量资源哈希完全可行，约 1 秒；直接校验完整 JAR/资源包文件比逐条目解压模型资源便宜。正式缓存键应至少包含 Minecraft/Forge/Java 版本、全部 mod JAR 摘要、启用的资源包摘要与顺序、KubeJS 生成资源与脚本、`config`/`defaultconfigs` 和资源包配置。

## 跨启动 BakedModel 复用试验结论

### 对象探针

一次性对象探针在 `ModelManager.apply` 末尾采样 ModernFix 当时可见的模型：

- 10,000 个 baked cache 条目，3,136 个唯一对象。
- 3,115 个精确 `SimpleBakedModel`，20 个 `MultiPartBakedModel`，1 个 Forge `CompositeModel$Baked`。
- 3,115 个模型都使用 `ItemOverrides.EMPTY` 和标准 `BakedQuad`，合计 103,961 个面、3,326,752 个顶点 int、约 13.3 MB 顶点数据、1,376 个精灵。
- 采样中 `bakeModels` 用时 9,906 ms。

### 一次性原型结果（已删除）

原型只缓存满足以下条件的模型：精确 `SimpleBakedModel`、空 override、结构上无 item transform、无自定义 render type、全部 quad 精确为 `BakedQuad`、粒子和纹理精灵可解析。纹理按 atlas + sprite 名称记录，读取时重新查询并重映射 UV。其他模型、动态模型和 Forge 烘焙事件全部回退到原路径。

第一次运行正常烘焙并写出：

- 22,106 个模型键，40,720 条记录。
- 文件 105,339,142 字节。
- 写入 332 ms。

第二次相同指纹启动：

- 读取 105 MB 耗时 1,688 ms。
- 49,463 次命中，69,378 次回退；仍有 56,912 次因非默认 transform、5,394 次因自定义 render type 回退。
- `ModelManager`：写缓存运行 14.50 s，读缓存运行 15.08 s，反而慢 0.58 s。
- 首次资源重载：24.77 s → 25.41 s；首屏 JVM 时间：55.79 s → 56.46 s。

### 可行性结论

- 资源哈希校验：**可行**，全量约 1 秒；直接哈希外层文件最优。
- 几何层面的跨启动缓存：**技术可行，但本整合包不划算**。105 MB I/O、1.7 s 读取、对象重建和精灵重映射抵消了跳过的烘焙；且大量模组模型带有 transform/render type，覆盖率不足。
- 直接 Java 序列化整个 `BakedModel` 不可行：对象图含 Mod 子类、lambda override、`TextureAtlasSprite` 与运行期渲染状态，且资源包变化、Forge `ModifyBakingResult` 事件、KubeJS 生成资源都会使对象失效。
- 因此该原型和对应运行时开关已清理。若后续继续研究，应改为去重的几何 DTO，扩大到 transform 模型，并先证明能跳过 JSON 解析与 `loadModel` 的主要成本，而不是只跳过 quad 构建。
