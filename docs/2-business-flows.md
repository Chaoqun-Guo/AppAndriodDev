# AppGo 核心业务流程文档（Mermaid）

> 文档版本：对应分支 `dev`（基线 `v0.5.2` + `18d2d3a` ~ `46820a3`）  
> 更新日期：2026-12-28

---

## 1. 整体分层架构与模块协作

```mermaid
flowchart TB
    subgraph UI["UI 层（Jetpack Compose · 5 标签页）"]
        P["DataPanelScreen\n数据面板 / 指南针 / 气压校准"]
        W["WeatherScreen +\nWeatherOutdoorAdvisors\n天气 / 山顶 / 光线 / 穿搭"]
        H["HomeScreen\n记录与循迹导航"]
        R["RecordingScreen +\nHistoryTrackDetailScreen\n历史 / 对比 / 修复 / 简报"]
        PR["ProfileScreen\n户外准备 / 偏好 / 诊断"]
    end

    subgraph COORD["协调层（ViewModel + 8 Coordinators）"]
        VM["AppViewModel (1,384 行)"]
        C1["RecordingControlCoordinator"]
        C2["TrackNavigationCoordinator"]
        C3["TrackHistoryCoordinator"]
        C4["OfflineMapCoordinator"]
        C5["WeatherCoordinator"]
        C6["SafetyCommsCoordinator"]
        C7["SettingsCoordinator"]
    end

    subgraph DOMAIN["纯 Kotlin 领域层（零 Android 依赖 · JVM 单测）"]
        D1["GpsQualityFilter / AltitudeSmoother\nAutoPauseDetector / AdaptiveSamplingAdvisor"]
        D2["TrackCleaner / TrackDemCalibrator\nTrackGradeAnalyzer / TrackCompareAnalyzer"]
        D3["BarometricAltimeterCalibrator\nBarometricTrendAnalyzer"]
        D4["SolarBearingCalculator / DaylightWindowCalculator\nMountainLapseEstimator / HikingLayerAdvisor"]
        D5["TargetGuidanceCalculator / SafetyCheckInTimer\nGearChecklist / TrackReportFormatter"]
    end

    subgraph DATA["数据与服务层"]
        S1["GpsRecordingService\n前台保活定位服务"]
        S2["SafetyCheckInReceiver\nAlarmManager 离线提醒"]
        S3["GpsLogRepository\nGPX 原子读写"]
        S4["OfflineMapManager +\nTerrariumElevationTileCache"]
        S5["BarometricCalibrationStore /\nTargetGuidanceStore"]
        S6["AppBackupManager /\nSecureSecretStore (Keystore)"]
    end

    UI --> VM
    VM --> C1 & C2 & C3 & C4 & C5 & C6 & C7
    C1 & C2 & C3 & C4 & C5 & C6 & C7 --> DOMAIN
    C1 --> S1 & S3
    C3 --> S3
    C4 --> S4
    C6 --> S6
    P & S1 & VM --> S5
    PR --> S2
```

---

## 2. 轨迹记录与海拔融合流水线

> 涵盖 `a45297c`（GPS 优先防乒乓、精度收紧、手动 QNH 联动）、`c600a45`（电量自适应采样）与 `46820a3`（手动打点海拔校准）。

```mermaid
flowchart TD
    A(["收到位置更新\nGPS_PROVIDER / NETWORK_PROVIDER"]) --> B{"GpsQualityFilter\nshouldAcceptLocationUpdate"}
    B -- "15s 内已有新鲜 GPS\n且新定位为 NETWORK" --> Z1["丢弃粗定位\n（防 GPS/基站乒乓跳变）"]
    B -- "采纳" --> C["更新 latestLocation\n与 timestamp"]

    C --> D["自适应采样周期\nAdaptiveSamplingAdvisor"]
    D --> D1["电量 > 30%：原周期\n（静止 ≥ 4s）"]
    D --> D2["电量 15%–30%：≥ 5s\n（静止 ≥ 10s）"]
    D --> D3["电量 ≤ 15%：≥ 10s\n（静止 ≥ 20s）"]

    C --> E{"海拔融合优先级"}
    E -- "1. 气压新鲜 + 手动 QNH" --> E1["BarometricAltimeterCalibrator\n（气压·手动校准）"]
    E -- "2. 气压新鲜 + GPS 垂直偏移" --> E2["baroRaw + offset\n（气压·GPS校准）"]
    E -- "3. 气压新鲜 + 气象 MSL" --> E3["getAltitude(MSL, P)\n（气压·气象校准）"]
    E -- "4. 可信 GPS 海拔\n（非 0.0 / 垂直精度 ≤ 15m）" --> E4["loc.altitude\n（GPS 海拔）"]
    E -- "5. 兜底" --> E5["原始气压计读数"]

    E1 & E2 & E3 & E4 & E5 --> F["AltitudeSmoother\n（中位数-5 + EMA · 跳变 > 25m 才重置）"]
    F --> G{"AutoPauseDetector\n滞回静止检测"}
    G -- "已暂停" --> Z2["挂起记录并刷新通知"]
    G -- "运行中" --> H{"GpsQualityFilter.evaluate\n精度 ≤ 28m · 速度 ≤ 35m/s\n位移 ≥ 1.8m · 误差圈防抖"}
    H -- "拒绝" --> Z3["累加 filteredCount\n更新状态提示"]
    H -- "通过" --> I["GpsLogRepository.appendTrackPoint\n原子写入 GPX 文件"]
    I --> J["更新距离 / 爬升（≥ 3m 滞回）\n每公里离线 TTS 播报\n刷新 Widget 与快捷磁贴"]
```

---

## 3. 离线地图与 DEM / 等高线缓存（支持并发与断点续传）

```mermaid
sequenceDiagram
    actor User as 用户
    participant UI as ProfileScreen / OfflineMapSection
    participant Coord as OfflineMapCoordinator
    participant Mgr as OfflineMapManager
    participant DEM as TerrariumElevationTileCache
    participant DB as mbgl-offline.db

    User->>UI: 搜索地点 / 框选区域 + 勾选预缓存 DEM
    UI->>Coord: downloadRegion(request)
    Coord->>Mgr: 启动独立 OfflineRegion 任务（按 regionId 隔离）
    Mgr->>DB: 创建离线区域元数据并开始瓦片下载
    loop 每个任务独立回调（支持多任务并行）
        Mgr-->>Coord: 进度回调 (completed / required)
        Coord-->>UI: 更新 offlineActiveDownloads[regionId]
    end
    opt 用户点击暂停 / 续传
        User->>UI: pauseRegion(id) / resumeRegion(id)
        UI->>Coord: 仅控制目标 regionId 状态
        Coord->>Mgr: 暂停/恢复对应区域（不阻塞其他任务）
    end
    par 可选预缓存 Terrarium Z12 DEM
        Coord->>DEM: prefetchBounds(bounds, zoom=12)
        DEM-->>Coord: 本地 PNG 瓦片持久化至 files/terrarium_dem/
    end
    Mgr-->>Coord: 下载完成 -> 刷新区域列表与摘要
    Coord-->>UI: 更新区域卡片与等高线叠加
```

---

## 4. 历史轨迹清洗、DEM 校正与多轨迹对比

```mermaid
flowchart TD
    A["历史模块（RecordingScreen）"] --> B{"操作入口"}

    B -- "单条详情页" --> C["TrackCleaner.clean（双层 Hampel/MAD）"]
    C --> C1["Pass 1：移除 >35m/s 飞点\n与 <0.5m 静止重复点"]
    C1 --> C2{"Pass 2A：全局 MAD\n是否双峰异常\n（mid < -50m 且正值 ≥ 25%）"}
    C2 -- "是（如严重室内损坏）" --> C3["安全保留原值\n避免误删正海拔"]
    C2 -- "否" --> C4["标出长串冷启动异常与 0.0m 丢值"]
    C4 --> C5["Pass 2B：局部滑动窗口（r=4）\n捕获爬升途中孤立尖峰"]
    C5 --> C6["仅线性插值修复海拔\n预览：修复前区间 → 修复后区间"]

    C3 -. "推荐改用" .-> D["DemAltitudeDialog\n离线优先 DEM 校正"]
    D --> D1["1. 查本地 Terrarium Z12 瓦片"]
    D1 --> D2["2. 查离线区域 DEM 网格"]
    D2 --> D3{"是否全部命中?"}
    D3 -- "否且用户点击拉取" --> D4["按需拉取开源 Terrarium Z12\n（永久离线复用）"]
    D3 -- "是" --> D5["预览覆盖点数与海拔变化\n原子写回 GPX"]
    D4 --> D5

    B -- "多选模式" --> E["BatchAltitudeRepairDialog\n批量扫描 -> 仅默认勾选问题轨迹 -> 原子修复"]
    B -- "多选 2..6 条" --> F["TrackCompareDialog\n等比例投影叠加 + 实际距离/进度%双轴海拔剖面 + 横向指标表"]
    B -- "单条详情页 · 底部四栏" --> G["裁剪副本 / 一键反转返程 / 海报 PNG / 纯文本行程简报"]
```

---

## 5. 循迹导航、偏航提醒、目标引导与外部链接

```mermaid
flowchart TD
    EXT1["外部文件管理器 / 聊天应用\n点击 .gpx / .kml / .geojson"] -->|"ACTION_VIEW\ncontent/file"| MA["MainActivity (singleTop)"]
    EXT2["外部应用点击\ngeo:lat,lon?q=名称"] -->|"ACTION_VIEW\ngeo:"| MA

    MA -->|"Track 文件"| IMP["importGpsLogFileFromUri\n（自动转为标准 WGS-84 GPX）"]
    IMP --> TAB_H["跳转「历史」标签页"]

    MA -->|"geo: 坐标"| TGT["TargetGuidanceStore.save"]
    TGT --> TAB_P["跳转「数据面板」\n指南针边缘显示蓝色菱形目标信标\n实时方位 / 直线距离 / ETA"]

    REF["从历史选择参考轨迹\n或点击「原路返航」"] --> NAV["TrackNavigationCoordinator"]
    NAV --> OFF{"OffRouteDetector\n距参考线 > 阈值（10–200m）?"}
    OFF -- "是（30s 冷却）" --> VIB["震动提醒 + 界面警示\n+ 同步前台服务通知"]
    NAV --> WPT{"WaypointProximityDetector\n距航点 ≤ 80m（160m 滞回）?"}
    WPT -- "首次进入" --> TTS["震动 + 离线 TTS 播报 + 提示条"]
```

---

## 6. 平安返程倒计时与应急 SOS 闭环

```mermaid
sequenceDiagram
    actor User as 户外用户
    participant UI as ProfileScreen / SafetyCheckInSection
    participant Sched as SafetyCheckInScheduler
    participant AM as Android AlarmManager
    participant Rcv as SafetyCheckInReceiver
    participant NM as 系统通知栏

    User->>UI: 选择返程时长（15m–24h）+ 备注 -> 开启提醒
    UI->>Sched: start(durationMinutes, note)
    Sched->>Sched: 写入 SharedPreferences (appgo_safety_checkin)
    Sched->>AM: setAndAllowWhileIdle(RTC_WAKEUP, targetMillis)
    Note over AM,Rcv: Doze 息屏休眠下仍可触发，无需受限精确闹钟权限

    alt 用户按时安全返回
        User->>UI: 点击「我已安全」
        UI->>Sched: cancel()（清除状态 + 取消闹钟）
        UI->>UI: 生成中英文报备文本并拉起系统分享
    else 超时未取消
        AM->>Rcv: ACTION_ALARM
        Rcv->>NM: 发送高优先级本地通知（振动 + 常驻）
        alt 通知栏点「+30 分钟」
            NM->>Rcv: ACTION_EXTEND_30M
            Rcv->>Sched: extend(30) 并重排闹钟
        else 通知栏点「我已安全」
            NM->>Rcv: ACTION_MARK_SAFE
            Rcv->>Sched: cancel()
        end
    end
```

---

## 7. 天气与纯离线户外决策流

```mermaid
flowchart LR
    LOC["位置来源优先级\n1. 搜索预览\n2. 收藏地点\n3. 离线地图区域\n4. 当前 GPS"] --> OM["Open-Meteo API\n（无 Key · 本地缓存兜底）"]
    OM --> WX["WeatherSnapshot\n24h 小时曲线 + 7 天预报"]
    WX --> S1["MountainLapseEstimator\nISA -6.5°C/1000m + 山脊风速\n+ NOAA/EC 风寒指数"]
    WX --> S2["HikingLayerAdvisor\n结合风/雨/UV/三档强度\n输出内/中/外/配件建议"]
    LOC --> S3["SolarBearingCalculator\n（NOAA 离线天文计算）"]
    S3 --> S4["DaylightWindowCalculator\n蓝调 -6° / 黄金 0°–6°\n正午高度 / 入夜头灯线"]
    S3 --> S5["数据面板指南针\n太阳方位角标记"]
```

---

## 8. 后台记录异常恢复状态机

```mermaid
stateDiagram-v2
    [*] --> Idle: 无活动标记
    Idle --> Recording: 启动自动记录\nsaveActiveMarker(file, period, freq)
    Recording --> Recording: 正常采点 / 自动暂停 / 自适应降频
    Recording --> Idle: 用户点击结束/停止\nclearActiveMarker()
    Recording --> KilledByOS: 系统低内存强杀 / 意外退出\n（保留 ActiveMarker）
    KilledByOS --> RecoveryPrompt: 下次打开 App\ncheckPendingRecordingRecovery()
    RecoveryPrompt --> Recording: 用户选择「继续记录」
    RecoveryPrompt --> Idle: 用户选择「结束并保存」\nclearActiveMarker()
```
