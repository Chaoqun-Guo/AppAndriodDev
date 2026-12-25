# AppGo 户外运动与 GPS 轨迹记录 App

Android 端户外定位、离线等高线地图、气象与 GPX 轨迹记录应用（Kotlin + Jetpack Compose，当前版本 `v0.4.0`）。  
所有核心组件均采用 **开源或国际标准方案**（零中国商业 SDK 依赖）。

## 核心功能（5 标签页架构）

- **实时数据面板**（`DataPanelScreen.kt`）
  - **合并主视觉卡**：气压/GPS 双校准海拔高度（过滤室内 `NETWORK_PROVIDER` 虚假 `0m`）+ 经纬度 + MapLibre 实时缩略图（支持点击全屏预览、一键回中）。
  - **可展开坐标网格与一键复制**：`DD` / `DMS` / `UTM` 坐标转换、地面速度、定位精度、气压参考、救援信息复制（含 OpenStreetMap 链接）。
  - **户外指南针与坡度仪**：磁偏角真北补偿、目标方位角锁定与左右转向引导、坡度 `° / %` 与安全评级、水平仪一键归零（Tare）。
  - **应急 SOS**：顶部一键打开 SOS 弹窗，支持复制坐标、系统分享、SMS 短信预填与加密 SMTP 邮件求助。
- **独立天气页**（`WeatherScreen.kt`）
  - **开源数据源**：接入 [Open-Meteo](https://open-meteo.com/) 天气与地理编码 API（无需 Key）。
  - **统一地点切换**：顶部下拉面板集中管理「当前位置」「收藏地点」（同级，支持搜索后直接预览再决定是否收藏）以及分割线下自动同步缓存的「离线地图区域」。
  - **户外气象视图**：4 项核心指标直观语义着色、户外安全建议条、**24 小时温度曲线 + 降水概率柱**、**日出/日落与距日落倒计时**（≤60 分钟自动琥珀色警示）、详细气象抽屉、默认折叠的 **未来 7 天预报**（展开自动滚动 + 点击查看详情弹窗）。
- **GPX 记录页**（`HomeScreen.kt`）
  - **文件名预设与活动标签**：支持 `日期` / `日期时间` / `地点` / `日期+地点` 模板与 6 类活动标签实时预览 `.gpx` 文件名。
  - **户外采样预设与后台保活**：`精细 1s` / `标准 5s`（默认）/ `省电 15s` / 自定义；前台定位服务 `GpsRecordingService`（`foregroundServiceType="location"`）支持息屏记录、通知栏一键停止、偏航震动/通知提醒、低电量（≤15%）省电提示。
  - **质量与防误触**：`GpsQualityFilter` 漂移过滤、分类航点 `<wpt>`、屏幕常亮开关、防误触锁屏栏（长按解锁）、循迹导航与一键返航（TrackBack）。
- **历史 GPX 管理与数据复盘**（`RecordingScreen.kt`）
  - **搜索、排序与地理标签**：关键词搜索、按时间/里程/爬升排序、里程分级色条、自动逆地理编码位置去重显示。
  - **统一 3×2 操作抽屉**：续记 / 设参考 / 改名（弹窗） / 分享（`FileProvider`） / 导出（GPX / KML） / 删除确认。
  - **多格式导入与清洗**：支持 **GPX / KML（含 `gx:Track`） / GeoJSON**（可选 **GCJ-02 → WGS-84** 纯数学纠偏），内置 `TrackCleaner` 飞点与重复点一键清理。
  - **轨迹详情复盘**：XXE 防护流式 `GpxParser`、MapLibre 多底图切换、**Naismith 规则预估徒步耗时**、**分公里配速表**、**海拔 + 心率双曲线与区间分布**、滑块联动地图黄色游标、一键下载沿线 ±2km 走廊离线地图。
- **我的与系统设置**（`ProfileScreen.kt`）
  - **离线等高线地图**（`OfflineMapManager.kt`）：默认支持 `OpenTopoMap + Waymarked Trails`（等高线 + 徒步路线叠加），以及 `OpenTopoMap` / `OpenFreeMap 矢量` / `OSM 标准`；支持选点+半径 / 矩形框选、体积估算、**预览 / 在线重命名（同步天气名称）/ 删除**。
  - **原生 BLE 心率带（GATT `0x180D`）**：纯原生 `BluetoothGatt` 扫描连接，实时心率徽标并自动写入 GPX `<hr>`。
  - **离线 TTS 语音里程播报**：基于 Android 原生 `TextToSpeech`，每满 1 km 播报用时与爬升，支持试听。
  - **权限与个性化**：权限与电池优化状态集中管理、拖放底部导航排序、**OLED 深色模式 + 自适应语义色 `AppSemanticColors` + 系统栏明暗实时同步**、跨标签页状态记忆（`SaveableStateProvider`）、`AndroidKeyStore` AES-256-GCM 凭据加密、SMTP 配置与中/英文 `strings.xml`。

## 技术选型（无中国组件依赖）

| 模块 | 实现 |
| :--- | :--- |
| UI / 架构 | Kotlin + Jetpack Compose + Material 3 |
| 定位 / 传感器 / BLE | Android 原生 `LocationManager` + `SensorManager` + `BluetoothGatt (0x180D)` |
| 离线语音 | Android 原生 `TextToSpeech` |
| 地图渲染与离线 | MapLibre Native Android (`android-sdk-opengl:13.8.0`) |
| 地图底图 | OpenTopoMap / Waymarked Trails / OpenStreetMap / OpenFreeMap (WGS-84) |
| 实时天气与搜索 | Open-Meteo Forecast & Geocoding API（`HttpsURLConnection` + `org.json`） |
| 轨迹存储 / 解析 / 导出 | GPX 1.1 / KML / GeoJSON + `GpxParser`（SAX + XXE 防护）+ `KmlExporter` + `FileProvider` |
| 凭据安全 | Android Keystore `AES/GCM/NoPadding` |
| 邮件分享 | 标准 SMTP（`STARTTLS` / 隐式 SSL） |

## 构建与测试

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
```

- 单元测试：**21 个测试类 / 47 项测试**
- `app-debug.apk`：约 `53 MB`
- `app-release-unsigned.apk`（已启用 `R8` 代码混淆与 `isShrinkResources = true`）：约 `22 MB`
