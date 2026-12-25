# AppGo 户外运动与 GPS 轨迹记录 App

Android 端户外定位、离线等高线地图、气象与 GPX 轨迹记录应用（Kotlin + Jetpack Compose，当前版本 `v0.4.0`）。  
所有核心组件均采用 **开源或国际标准方案**（零中国商业 SDK 依赖）。

## 核心功能（5 标签页 + 快捷磁贴 + 桌面小组件）

- **实时数据面板**（`DataPanelScreen.kt`）
  - **合并主视觉卡**：气压/GPS 双校准海拔高度（过滤室内 `NETWORK_PROVIDER` 虚假 `0m`）+ 经纬度 + MapLibre 实时缩略图（点击全屏预览）。
  - **坐标网格与离线风暴预警**：`DD` / `DMS` / `UTM` 转换与一键复制（含 OpenStreetMap 链接），内置 **本地气压计 3 小时走势折线与离线风暴预警**（跌落 `≥ 2/4 hPa` 自动提示）。
  - **户外指南针与坡度仪**：磁偏角真北补偿、方位角锁定与左右转向引导、坡度 `° / %` 与安全评级、水平仪一键归零（Tare）。
  - **应急求生 SOS**：支持复制坐标、系统分享、SMS 短信预填、加密 SMTP 邮件、**后置闪光灯摩尔斯 SOS 爆闪 (`... --- ...`)** 与 **3 kHz 脉冲急救哨声**。
- **独立天气页**（`WeatherScreen.kt`）
  - **开源数据源**：接入 [Open-Meteo](https://open-meteo.com/) 天气与地理编码 API（无需 Key）。
  - **统一地点切换**：管理「当前位置」「收藏地点」（搜索即预览，可选收藏）及自动同步的「离线地图区域」。
  - **户外气象与天文**：核心指标语义着色、安全建议、24 小时温度曲线与降水柱、**日出/日落与距日落倒计时**、**月相照明度 / 夜行建议 / 晨暮黄金时刻**、默认折叠的 7 天预报（展开自动滚动 + 详情弹窗）。
- **GPX 记录与循迹导航**（`HomeScreen.kt` / `RecordTileService.kt` / `AppGoWidgetProvider.kt`）
  - **命名预设与采样策略**：`日期 / 日期时间 / 地点 / 日期+地点` 模板 + 6 类活动标签；`精细 1s / 标准 5s / 省电 15s / 自定义`；后台前台服务 `GpsRecordingService` 保活。
  - **拍照航点与接近提醒**：支持 **拍照备注写入 GPX 1.1 `<link href="waypoint_photos/..."/>`**；接近参考/历史航点 `80m` 时震动、离线 TTS 播报并提示（离开 `160m` 滞回重置）。
  - **循迹增强与返航**：实时计算偏航距离、**进度条、剩余距离、剩余爬升（2.0m 滞回）与 Naismith 剩余耗时 ETA**，支持一键返航（TrackBack）、防误触锁屏栏与屏幕常亮。
  - **系统快捷入口**：下拉控制中心 **`RecordTileService` 快捷磁贴** + **`4×1` 桌面状态小组件**（实时显示点数，一键打开/停止）。
- **历史 GPX 管理与复盘**（`RecordingScreen.kt`）
  - **统计与趋势**：累计总览卡 + 可折叠 **周/月里程与爬升趋势柱状图**（`近 6 周 / 近 6 月`）。
  - **编辑与分享**：搜索排序、逆地理编码标签、统一 3×2 操作抽屉、GPX/KML/GeoJSON 导入（可选 **GCJ-02 → WGS-84**）、`TrackCleaner` 异常点清理、**轨迹裁剪（另存副本）**、**多轨迹按时间合并**、**本地 `1080×1440` 离线总结海报 PNG 分享**。
  - **详情复盘**：XXE 防护流式 `GpxParser`、MapLibre 多底图切换、航点照片大图预览、Naismith 预估徒步耗时、分公里配速表、海拔 + 心率双曲线（联动地图游标）、沿线 ±2km 离线走廊下载。
- **我的设置中心**（`ProfileScreen.kt`）
  - **4 分组统一设置中心** + 顶部可交互 4 格概览条。
  - **离线等高线地图**（`OfflineMapManager.kt`）：默认 `OpenTopoMap + Waymarked Trails`（等高线+徒步路线），支持选点/框选、估算、预览、重命名、删除。
  - **外设、语音、备份与安全**：原生 **BLE 心率带（`0x180D`）**、**离线 TTS 1km 播报**、**SAF 全量 `.zip` 备份与恢复（内置 Zip-Slip 防护，排除加密密码）**、权限与电池保活检查、拖放底部导航排序、OLED 深色模式 + 自适应语义色 `AppSemanticColors` + 系统栏实时同步、`AndroidKeyStore` AES-256-GCM 凭据加密。

## 构建与测试

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease
```

- 单元测试：**28 个测试类 / 61 项测试**（通过）
- `app-debug.apk`：约 `54 MB`
- `app-release-unsigned.apk`（已启用 `R8` 代码混淆与 `isShrinkResources = true`）：约 `22 MB`
- 正式签名打包：复制 `keystore.properties.example` 为 `keystore.properties`（已被 `.gitignore` 忽略）后执行 `:app:assembleRelease`。
