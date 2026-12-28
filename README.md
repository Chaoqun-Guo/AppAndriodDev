# AppGo 户外运动与 GPS 轨迹记录 App

Android 端户外定位、离线等高线地图、气象与 GPX 轨迹记录应用（Kotlin + Jetpack Compose，最新已发布 **`v0.5.2`**，`dev` 正在推进 `v0.6.0`）。  
所有核心组件均采用 **开源与 Android 系统原生方案**，零广告、零埋点追踪，数据完全保存在设备本地。

## 核心文档

- [需求规格说明书](docs/1-requirements%20document.md)
- [核心业务流程文档（Mermaid）](docs/2-business-flows.md)
- [实机与代码全面审计报告（2026-12-28）](docs/3-audit-report-2026-12-28.md)

## 核心功能（5 标签页 + 快捷磁贴 + 桌面小组件）

- **实时数据面板**（`DataPanelScreen.kt`）
  - **合并主视觉卡**：手动 QNH / 气压 / GPS 三级校准海拔（过滤 `NETWORK_PROVIDER` 与 `0.0 m` 异常值）+ 经纬度 + MapLibre 实时缩略图（点击全屏预览）。
  - **坐标网格、气压校准与风暴预警**：`DD` / `DMS` / `UTM` 一键复制、**本地气压计 3 小时走势与离线风暴预警**、**ICAO 气压高度计 QNH 校准**（全局联动主海拔与记录服务）。
  - **户外指南针与坡度仪**：磁偏角真北补偿、方位锁定引导、**离线 NOAA 太阳方位标记**、**目标点方位/距离/ETA 引导**（支持 `geo:` 链接直达）、坡度 `° / %` 与水平仪归零（Tare）。
  - **应急求生 SOS**：复制坐标、系统分享、SMS 短信预填、加密 SMTP 邮件、**闪光灯摩尔斯 SOS 爆闪** 与 **3 kHz 脉冲急救哨声**。
- **独立天气页**（`WeatherScreen.kt` + `WeatherOutdoorAdvisors.kt`）
  - **开源数据源**：接入 [Open-Meteo](https://open-meteo.com/) 天气与地理编码 API（无需 Key，支持离线缓存）。
  - **户外气象决策**：24 小时温度/降水曲线、日出/日落、月相夜行参考、**离线山顶气温与风寒指数估算**、**离线黄金/蓝调与入夜头灯线窗口**、**离线户外穿衣与三层穿搭建议**、7 天预报。
- **GPX 记录与循迹导航**（`HomeScreen.kt` / `GpsRecordingService.kt` / `RecordTileService.kt` / `AppGoWidgetProvider.kt`）
  - **记录精度与续航**：GPS 优先防乒乓滤波、精度圈防抖、双层海拔平滑、**按电量自适应省电采样**（`>30% / ≤30% / ≤15%`）、自动暂停、异常退出恢复提示。
  - **系统级集成**：支持从外部应用直接通过 `ACTION_VIEW` 打开 `.gpx / .kml / .geojson` 轨迹与 `geo:` 坐标链接；划线规划支持一键存为 GPX。
  - **航点与循迹**：拍照航点（`<link href="waypoint_photos/..."/>`）、80m/160m 滞回接近提醒（震动 + 离线 TTS）、偏航检测、原路返航、快捷磁贴与桌面小组件。
- **历史 GPX 管理与复盘**（`RecordingScreen.kt` + `HistoryTrackDetailScreen.kt`）
  - **统计与成就**：累计总览 + 统一折叠枢纽（`趋势 | 12 周热力日历 | 里程碑与 PB`）。
  - **质量修复与对比**：**双层 Hampel/MAD 海拔毛刺修复**（含双峰安全防护与修复前后预览）、**多选批量扫描修复**、**离线优先 Terrarium Z12 DEM 校正整条轨迹**、**2–6 条轨迹同屏投影与双轴海拔剖面对比**。
  - **导出与分享**：裁剪副本、**一键反转生成返程路线**、按时间合并、**`1080×1440` 离线海报 PNG**、**纯文本行程简报预览与分享**、GPX/KML 导出。
- **我的设置中心**（`ProfileScreen.kt`）
  - **户外准备**：离线等高线地图管理（并发下载 + 断点续传 + 可选 DEM 预缓存）、原生 BLE 心率带（`0x180D`）、应急通讯、**离线平安返程倒计时（`AlarmManager`）**、**离线出发前装备清单**。
  - **偏好与系统**：深色/浅色主题、公/英制、真北开关、中英文切换、底部导航拖拽排序、全量 `.zip` 备份/恢复、系统可用性/续航估算/权限/本地诊断。

## 构建与测试

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
```

- 单元测试：**61 个测试类 / 153 项测试**（全部通过）
- 多语言词条：`zh=896 / en=896`（100% 对齐）
- `app-release.apk`（已启用 `R8` 代码混淆与 `isShrinkResources = true`）：约 `23 MB`
- 正式签名打包：复制 `keystore.properties.example` 为 `keystore.properties`（已被 `.gitignore` 忽略）后执行 `:app:assembleRelease`。
