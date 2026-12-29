# AppGo 超高清离线等高线地图修复与户外导航技术方案

> 文档版本：对应基线 `v0.6.1`（`dev` 分支）  
> 设计约束：全部采用开源组件与 Android 原生能力，零商业 SDK、零广告追踪、离线优先（本地优先）。

---

## 一、超高清离线等高线地图无法下载：根因诊断与修复方案

### 1.1 现状与精确根因定位

结合源码审阅，当前选择「超清（`Z13–Z17`）」下载等高线地图失败由 **4 个叠加原因** 造成：

| # | 根因 | 精确位置 | 具体机制与量化影响 |
| :---: | :--- | :--- | :--- |
| 1 | **MapLibre 默认离线瓦片硬上限为 `6,000` 片** | [OfflineMapManager.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/data/OfflineMapManager.kt)（未调用 `setOfflineMapboxTileCountLimit`） | 在 `40°N` 下载 `radius=5 km`（`10×10 km`）、`Z13–Z17` 的 **`OPENTOPO_HIKING`（2 个栅格源）**，仅 `Z17` 单层即约 `44×44×2 ≈ 3,872` 片，叠加 `Z13–Z16` 后总量轻松突破 `5,500–6,500` 片；`radius=10 km` 时约 **`22,000+` 片**，立即触发 `mapboxTileCountLimitExceeded(6000)` 中止下载。 |
| 2 | **估算器少算了多图层叠加倍率** | [OfflineMapManager.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/data/OfflineMapManager.kt#L209-L237) `OfflineMapEstimator.estimateBounds` | 当前公式只按 **1 个 source** 估算瓦片数与体积；实际 `opentopo_hiking.json` 含 **2 个源**（`opentopo-raster` + `hiking-trails`），`opentopo_hillshade.json` 含 **3 个源**（额外叠加 `terrarium-dem`），导致 UI 显示的片数和 MB 仅为真实的 `1/2 ~ 1/3`，用户无法预判超限。 |
| 3 | **MapLibre OkHttp 客户端缺少 `User-Agent` 与限流退避** | [MapLibreStyleRegistry.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/data/MapLibreStyleRegistry.kt#L62-L65) | `OkHttpClient.Builder()` 使用默认 `okhttp/4.x` UA，且无 `429 / 503` 重试退避与主机并发限制。`tile.opentopomap.org` 与 `tile.waymarkedtrails.org` 对默认 UA 或高并发批量抓取极易返回 `HTTP 403 / 429` 或中断。 |
| 4 | **公共栅格源缩放上限与缺瓦片问题** | [opentopo_hillshade.json](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/assets/map_styles/opentopo_hillshade.json)、[OfflineMapSection.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/ui/screens/profile/OfflineMapSection.kt#L399) | ① `OPENTOPO_HILLSHADE` 的 `maxSupportedZoom = 15`，点「超清」会被静默截断为 `Z13–Z15`；② `opentopomap.org` 在中国及部分偏远山区 `Z16–Z17` 瓦片缺失率较高或渲染极慢；③ 栅格底图天生放大即糊，单靠提高 raster `maxZoom` 边际收益低、体积暴涨。 |

### 1.2 总体修复架构（短期立刻可用 + 中期真·超清矢量等高线）

```mermaid
flowchart TB
    A["用户选择区域 + 画质档位 (含超清)"] --> B["精确多源估算器\nOfflineMapEstimator.estimateBounds"]
    B --> C{"是否超出单任务建议上限\n或瓦片源 maxZoom?"}
    C -- "单任务超 6,000 片" --> D["自动提示：\n1) 缩小半径/沿轨迹走廊下载\n2) 自动按瓦片网格分块队列\n3) 切换「本地 DEM 矢量超清等高线」"]
    C -- "在合理范围" --> E["OkHttp 增强拦截器\nMapLibreStyleRegistry"]
    E --> E1["注入合规 User-Agent\nAppGo/<ver>"]
    E --> E2["Dispatcher 限制单 Host 并发=4\n+ 指数退避重试 429/502/503"]
    E --> E3["调高 OfflineManager\nsetOfflineMapboxTileCountLimit(50000)"]
    E1 & E2 & E3 --> F["MapLibre SQLite 离线库\nmbgl-offline.db"]
    F --> G["本地 Terrarium Z12 DEM 叠加渲染\n实时 Marching Squares 矢量等高线\n(任意放大 Z16~Z19 锐利无锯齿)"]
```

### 1.3 分阶段实现细则

#### 阶段 A：修复现有超清等高线下载链路（P0，改动小、见效快）

1. **增强 `MapLibreStyleRegistry.kt` 的 OkHttp 客户端**
   - 增加 `User-Agent` 请求头拦截器：`AppGo/<versionName> (Android; outdoor-gps)`。
   - 增加轻度退避重试拦截器：遇到 `HTTP 429 / 502 / 503 / 504` 时按 `Retry-After` 或 `500ms → 1500ms → 3500ms` 退避重试（最多 3 次，非阻塞失败时透传原因）。
   - `Dispatcher().apply { maxRequests = 12; maxRequestsPerHost = 4 }`，避免瞬时并发打爆 `opentopomap.org` 触发封禁。
   - **可选双源容错**：在 `opentopo_hiking.json` 外层，保留 `tile.opentopomap.org` 作为主源，并在失败诊断中明确区分 `opentopo-raster` 与 `hiking-trails` 的错误码。

2. **显式配置 MapLibre 离线瓦片上限**
   - 在 `OfflineMapManager.manager()` 初始化时调用：
     ```kotlin
     OfflineManager.getInstance(context.applicationContext)
         .setOfflineMapboxTileCountLimit(50_000L)
     ```
   - 同时保留客户端软告警门槛（如 `> 6,000` 片弹出二次确认，提示预计耗时、流量与存储空间；`> 30,000` 片建议沿轨迹走廊下载或分块）。

3. **修正 `OfflineMapEstimator` 多源乘数估算**
   - 在 `OfflineBasemapOption` 增加 `val sourceCount: Int` 和 `val perSourceMaxZoom: Map<String, Int>`（例如 `OPENTOPO_HIKING`：`opentopo-raster` Z17 + `hiking-trails` Z17；`OPENTOPO_HILLSHADE`：`opentopo-raster` Z17 + `terrarium-dem` Z15 + `hiking-trails` Z17）。
   - `estimateBounds()` 按**每个 source 自身的 `min(maxZoom, sourceMaxZoom)` 单独求和**，再累加得到真实瓦片数与真实预计 MB，彻底消除「预估 1,800 片实际 5,400 片」的偏差。

4. **沿轨迹走廊超清下载（推荐默认替代大圆框）**
   - 在现有 `OfflineMapEstimator.boundsForTrack()` 基础上增加 **`tileCorridorBounds`**（按轨迹折线每段缓冲 `1.5 km`，跳过空白对角区域）：同一条 15 km 山野轨迹，走廊式超清 `Z13–Z17` 瓦片数仅为外接矩形的 **15%~30%**。

5. **明确 UI 提示与降级反馈**
   - `OfflineMapSection.kt` 中：
     - 选择 `OPENTOPO_HILLSHADE` 时若 `maxZoom > 15`，直接提示「山体阴影瓦片源最高 Z15，已自动按 Z15 下载」而非静默修改；
     - 下载进度条旁显示 `已完成 / 总片数 · 预计剩余 · 当前并发源`；
     - 新增 `OfflineMapErrorClassifier` 识别 `tile count limit` / `404` / `429` / `403` 的中文引导。

#### 阶段 B：真正的「超高清矢量等高线」方案（P1，从根源突破 Z17 限制）

栅格 PNG 等高线（`256×256`）在 `Z17` 以上放大必然发虚，且体积呈 `4^z` 爆炸。更优解是 **「低倍栅格底图（Z12–Z15）+ 本地 Terrarium Z12 DEM 实时生成矢量等高线（任意放大 Z16–Z20 依然锐利）」**：

- **数据层**：复用现有 [TerrariumElevationTileCache.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/data/TerrariumElevationTileCache.kt)（Z12 每片仅 `~80 KB`，覆盖 `7.7×7.7 km`，`~24 m/px` 地形分辨率）—— **体积比下载 Z17 栅格等高线小 50~100 倍！**
- **计算层**：在 `OfflineDemGrid` / 新增 `TerrariumContourGenerator` 中对当前视口周边 DEM 瓦片做 **双线性重采样** + **Marching Squares** 抽线 + **Douglas-Peucker 轻度简化**，输出主等高线（如 50 m / 100 m，带高程标注）与计曲线（10 m / 20 m）。
- **渲染层**：通过 MapLibre GeoJSON `LineLayer` + `SymbolLayer`（`text-field: ele`）直接叠加到任意底图（`OSM` / `OpenFreeMap` 矢量 / `OpenTopoMap`），在 `Z16–Z20` 无限放大始终保持矢量级锐利清晰。
- **性能保护**：视口变化防抖 `250 ms`；按 `(zoomBucket, tileSet)` 做 LRU 缓存（上限 16 组）；单次生成耗时控制在 `30–80 ms`（后台协程 `Dispatchers.Default`）。

### 1.4 验收标准（离线超清）
- `radius=5 km`、`Z13–Z17`、`OPENTOPO_HIKING` 可正常发起并完整下载（不触发 `6,000` 上限错误）。
- 预估瓦片数与 MapLibre 实际 `requiredResourceCount` 误差 `<= ±15%`。
- 在无网络飞行模式下打开 `Z16–Z19` 视图，底图可正常显示且叠加的本地 DEM 矢量等高线清晰锐利无锯齿。
- 新增 `OfflineMapEstimatorTest` 多源求和用例 + `MapLibreStyleRegistry` 请求头/重试单元测试。

---

## 二、户外导航功能技术方案（设计 + 实现）

### 2.1 现有可复用资产盘点

AppGo 已具备完整的循迹导航底座，无需从零重造：

| 已有模块 | 当前能力 | 导航中的角色 |
| :--- | :--- | :--- |
| [TrackNavigationCoordinator.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/ui/coordinator/TrackNavigationCoordinator.kt) | 加载参考 GPX、原路返航、偏航震动、航点 80m 接近播报 | 扩展为统一导航会话协调器 |
| [OffRouteDetector.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/domain/navigation/OffRouteDetector.kt) | 点到折线段垂直距离 + 最近段索引 | 增加防抖滞回 + 回归引导向量 |
| [RouteProgressCalculator.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/domain/navigation/RouteProgressCalculator.kt) | 剩余里程、剩余爬升、Naismith ETA | 升级为前向窗口防回跳 + Tobler/个人配速 ETA |
| [TargetGuidanceCalculator.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/domain/navigation/TargetGuidanceCalculator.kt) | 单目标方位角 / 距离 / ETA / `geo:` 解析 | 复用于「临时点导航」与「回归航线引导」 |
| [HikePlanner.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/domain/navigation/HikePlanner.kt) | Tobler/Naismith 双模型 + 日落安全余量 | 导航实时 ETA 与入夜预警 |
| `VoiceMilestoneAnnouncer.kt` | 离线 Android TTS 播报 | 转向 / 偏航 / 回归 / 航点 / 到达语音播报 |

### 2.2 架构设计与核心数据流

遵循「**100% 离线可用 GPX 循迹与转向提示为主 + 可选开源在线步道算路（BRouter / OSRM）为辅**」原则：

```mermaid
flowchart LR
    subgraph Input["导航输入源"]
        I1["历史 / 导入 GPX 轨迹"]
        I2["地图划线规划路线"]
        I3["原路返航（当前轨迹反转）"]
        I4["单目标点 / geo: 链接"]
        I5["可选在线算路\nBRouter 公开实例"]
    end

    subgraph Engine["纯 Kotlin 导航引擎（可 JVM 单测）"]
        M1["RouteManeuverExtractor\n拐点与转向指令提取"]
        M2["NavigationStateEngine\n状态机 + 偏航滞回 + 回归引导"]
        M3["ProgressAndEtaEstimator\n前向匹配 + Tobler/Naismith ETA"]
        M4["TurnVoicePromptScheduler\n距弯道 80m/25m 播报节流"]
    end

    subgraph UI["表现与提醒层"]
        U1["全屏 / 半屏导航 HUD\n转向箭头 · 距下个拐点 · 剩余里程/爬升/ETA"]
        U2["MapLibre 导航图层\n已走灰线 · 待走高亮 · 回归虚线 · 航点"]
        U3["罗盘模式（省电 / 强光）\n大箭头指引下个拐点或回归点"]
        U4["离线 TTS + 震动 + 前台通知"]
    end

    Input --> M1
    M1 --> M2
    M2 --> M3
    M2 --> M4
    M2 & M3 & M4 --> UI
```

### 2.3 导航状态机

```mermaid
stateDiagram-v2
    [*] --> IDLE
    IDLE --> FOLLOWING: 开始导航 (GPX / 划线 / 返航 / 目标点)
    FOLLOWING --> OFF_ROUTE: 连续 2 点垂直偏离 > thresholdMeters
    OFF_ROUTE --> REJOINING: 显示「回归指引」箭头与最近点距离
    REJOINING --> FOLLOWING: 连续 2 点回到 thresholdMeters * 0.7 以内 (滞回)
    FOLLOWING --> ARRIVED: 距终点 < 25m
    REJOINING --> ARRIVED: 距终点 < 25m
    FOLLOWING --> IDLE: 结束导航
    OFF_ROUTE --> IDLE: 结束导航
    REJOINING --> IDLE: 结束导航
    ARRIVED --> IDLE: 完成确认
```

### 2.4 核心算法与数据模型设计

#### 1) 转向指令模型与提取（`domain/navigation/RouteManeuverExtractor.kt`）
针对没有现成路书的普通 GPX 轨迹，基于滑动窗口方向角变化自动提取真实路口/急弯转向指令（**零联网、纯 Kotlin**）：

```kotlin
enum class TurnType {
    DEPART,
    CONTINUE,
    SLIGHT_LEFT,
    TURN_LEFT,
    SHARP_LEFT,
    SLIGHT_RIGHT,
    TURN_RIGHT,
    SHARP_RIGHT,
    U_TURN,
    WAYPOINT,
    ARRIVE,
}

data class NavManeuver(
    val pointIndex: Int,
    val distanceFromStartMeters: Double,
    val type: TurnType,
    val turnAngleDeg: Float,     // 负=左转，正=右转
    val latitude: Double,
    val longitude: Double,
    val elevationMeters: Double?,
    val instruction: String,     // 如 "右转" / "前方左急转" / "到达水源"
)
```

**防噪声规则（关键）**：
- 使用 **20 m 前向矢量 + 20 m 后向矢量** 计算夹角（杜绝 3–5 m GPS 抖动误报转向）。
- 角度阈值：`< 25°` 忽略（直行）；`25°–55°` 略左/右；`55°–125°` 左/右转；`125°–160°` 急左/右转；`> 160°` 掉头。
- 最小间距去重：相邻两个同方向转向点 `< 35 m` 时合并为角度更大者。
- 融合航点：将距离轨迹 `< 50 m` 的 GPX `<wpt>` 插入为 `TurnType.WAYPOINT`，导航经过时同时提示补给/垭口/岔口备注。
- **注意分段断点**：遇到 `segmentBreakIndices` 时自动断开矢量计算，不跨段生成假转向。

#### 2) 导航实时状态机（`domain/navigation/NavigationStateEngine.kt`）

```kotlin
enum class NavSessionStatus { IDLE, FOLLOWING, OFF_ROUTE, ARRIVED }

data class NavigationSnapshot(
    val status: NavSessionStatus = NavSessionStatus.IDLE,
    val routeName: String = "",
    val routeTotalMeters: Double = 0.0,
    val completedMeters: Double = 0.0,
    val remainingMeters: Double = 0.0,
    val remainingGainMeters: Double = 0.0,
    val etaSeconds: Long? = null,
    val etaLocalTimeText: String? = null,
    val sunsetMarginMinutes: Int? = null,
    val nextManeuver: NavManeuver? = null,
    val distanceToNextManeuverMeters: Double? = null,
    val bearingToTargetDeg: Float? = null,
    val offRouteDistanceMeters: Double? = null,
    val rejoinPoint: Pair<Double, Double>? = null,
    val progressFraction: Float = 0f,
    val voicePromptToSpeak: String? = null,
    val shouldVibrate: Boolean = false,
)
```

**关键防抖与精准匹配策略**：
- **前向窗口防回跳**：针对「原路往返 / 8 字环线」轨迹，`RouteProgressCalculator` 若全局找最近点会在交叉口跳回起点。升级为优先在 `[lastMatchedIndex - 3 .. lastMatchedIndex + 25]` 窗口内匹配；仅当窗口内最小距离 `> 80 m`（用户可能抄近道或中途接入）时才退回全局搜索。
- **偏航滞回（Hysteresis）**：
  - 进入 `OFF_ROUTE`：连续 `2` 个定位点 `offRouteDist > threshold`（默认 `30 m`，山地林下可调 `20–100 m`）。
  - 恢复 `FOLLOWING`：连续 `2` 个定位点 `offRouteDist < threshold * 0.7`。
  - **回归指引**：偏航时自动计算指向最近轨迹点 `rejoinPoint` 的方位角与直线距离，并在地图上绘制红色虚线「回归引导线」。
- **语音播报节流器（`TurnVoicePromptScheduler`）**：
  - 每个 `NavManeuver` 仅播报两次：提前预告 **`80 m`**（「前方约 80 米右转」）与临近确认 **`25 m`**（「前方右转」）。
  - 偏航提醒冷却 `30 s`；回归航线播报一次（「已回到航线」）；到达终点播报一次（「已到达目的地」）。
  - 自动遵循「我的」中的语音开关与中英文语言设置。

#### 3) 可选开源在线步道算路（`data/BRouterClient.kt`）
针对「只选了起点/终点，手里没有现成 GPX」的场景，后续阶段可接入零 Key 开源 **BRouter**（基于 OpenStreetMap 徒步权重）：
- 请求格式：`https://brouter.de/brouter?lonlats=lon1,lat1|lon2,lat2&profile=hiking-mountain&alternativeidx=0&format=geojson`
- 输出 GeoJSON `LineString` 直接复用 `TrackImportParser` 转为本地 `GpxTrackPoint` 列表，**算完即存本地 GPX，全程离线继续导航**。
- 严格设置 `User-Agent: AppGo/<ver>`、`connectTimeout = 7s`、`readTimeout = 10s`，离线或限流时无缝提示使用地图手动划线规划。

#### 4) UI 交互设计（遵循 AppGo 现有组件规范）
- **入口（零新增底栏 Tab，保持 5 Tab 简洁）**：
  1. 历史轨迹详情页 → 新增主按钮 **「开始导航」**（加载参考路线并跳转记录/导航视图）。
  2. 记录页顶部 → 支持「选择参考路线」或「一键原路返航」进入导航模式。
  3. 地图划线规划弹窗 → 保存 GPX 后支持 **「直接导航」**。
  4. 数据面板目标点卡片 → 一键切换「罗盘直达引导」。
- **导航 HUD 布局（竖屏单手 / 戴手套友好）**：
  - **顶部转向横幅**（高对比度语义色）：左侧大号转向图标 + 「`80 m` 后右转」；偏航时切换琥珀/红底「已偏航 `45 m` · 左转 `60°` 回归」。
  - **中间主区域**（支持一键切换 **地图视角 / 罗盘大箭头视角**）：
    - 地图模式：车头朝上（Heading-Up）与正北朝上切换；**已走轨迹（灰）**、**待走轨迹（高亮绿/橙）**、**回归虚线（红）**、**前方拐点圆形序号**、**航点图标**；右上角一键回中。
    - 罗盘模式（强光 / 省电）：超大指针始终指向下一拐点或 `rejoinPoint`。
  - **底部紧凑仪表卡**：剩余里程 / 剩余爬升 / ETA（含日落余量警示）+ 快捷按钮（语音静音、标记航点、结束导航）。
- **后台持续导航**：复用 `GpsRecordingService` 前台通知，在通知栏实时更新「`80m 后右转 · 剩 3.2km · ETA 16:40`」，息屏放口袋同样可用。

### 2.5 分期实施计划与文件清单

| 阶段 | 目标 | 新增 / 修改文件 | 预估工作量 |
| :---: | :--- | :--- | :---: |
| **Phase 1** | **修复超高清离线等高线下载**（OkHttp UA/限流重试、调高 tile limit、多源精确估算、UI 清晰提示） | `MapLibreStyleRegistry.kt`、`OfflineMapManager.kt`、`OfflineMapSection.kt`、`OfflineMapEstimatorTest.kt` | 小（~0.5 天） |
| **Phase 2** | **本地 DEM 实时矢量等高线叠加**（任意放大 Z16–Z20 锐利无锯齿） | `TerrariumContourGenerator.kt`、`MapLibreTrackView.kt`、`OfflineRegionPreviewDialog.kt` | 中（~1 天） |
| **Phase 3** | **纯 Kotlin 导航引擎核心**（转向提取 + 状态机 + 前向进度防回跳 + 语音节流 + 完整单测） | `RouteManeuverExtractor.kt`、`NavigationStateEngine.kt`、`RouteProgressCalculator.kt`、`NavManeuverTest.kt`、`NavigationStateEngineTest.kt` | 中（~1 天） |
| **Phase 4** | **导航 HUD UI 与后台通知集成**（转向横幅、地图/罗盘切换、回归虚线、已走/待走分段配色、TTS 联动） | `NavigationHudScreen.kt`（或 `HomeScreen.kt` 内嵌面板）、`TrackNavigationCoordinator.kt`、`MapLibreTrackView.kt`、`GpsRecordingService.kt`、中英文 `strings.xml` | 中（~1.5 天） |
| **Phase 5** | **可选开源 BRouter 在线算路**（起终点一键生成登山步道 GPX 并离线导航） | `BRouterClient.kt`、`OfflineMapPickerDialog.kt` / 路线规划弹窗 | 小（~0.5 天） |

### 2.6 测试与真机验收策略
- **纯 JVM 单元测试**：
  - `OfflineMapEstimatorTest`：验证单源/双源/三源乘数与 `perSourceMaxZoom` 截断计算。
  - `RouteManeuverExtractorTest`：验证 90° 右转、急转、掉头、GPS 抖动忽略、航点融合、`segmentBreakIndices` 不跨段生成假转向。
  - `NavigationStateEngineTest`：验证 `FOLLOWING → OFF_ROUTE → REJOINING → FOLLOWING` 滞回、往返环线前向窗口防回跳、`80m / 25m` 语音不重复播报、到达终点判定。
- **真机验收（S23）**：
  - 离线超清：下载 `radius=5km`、`Z13–Z17`、`OPENTOPO_HIKING` 成功且无 `tile count limit` 报错；飞行模式放大至 `Z18` 核验本地矢量等高线锐利度。
  - 户外实走导航：加载今日 `20261229_1327_徒步.gpx` 实走/模拟路线验证转向预告、刻意偏航 > 30m 验证回归箭头与震动、息屏验证通知栏提示与 TTS 播报。

---

## 三、风险与边界说明

1. **公共瓦片源政策风险**：`tile.opentopomap.org` 与 `tile.waymarkedtrails.org` 为社区免费公益服务，务必遵守合规 `User-Agent`、低并发（`≤ 4/host`）与合理缓存规模；中长期超清地形应优先依赖本地 Terrarium DEM 生成矢量等高线。
2. **往返/自交路线歧义**：前向窗口匹配可解决 95% 的交叉跳点问题，但用户若中途大幅折返需允许偏航超过阈值或手动点击「重新匹配最近段」。
3. **无路书 GPX 的弯道误报**：山路连续之字拐（Switchbacks）较密时，通过最小角度（`55°`）与最小间距（`35 m`）过滤避免频繁播报干扰。
4. **续航控制**：导航与后台记录共享同一 `LocationListener` 与 `GpsRecordingService`，避免重复开启第二套定位流；同时提供省电「罗盘大箭头模式」减少地图 GPU 重绘。
