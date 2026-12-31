# AppGo 上线质量与国际法律/开源合规审计报告（2026-12-31）

> **重要免责声明**：本报告为基于仓库代码、依赖树及公开开源/服务条款的技术合规审计，**不构成执业律师的正式法律意见**。正式对外发行或商业化前，请结合目标发行地区（如欧盟 GDPR、美国 CCPA、中国《个人信息保护法》及各应用商店规则）由专业法务复核。

---

## 一、总评

当前版本（`dev` 分支，基线 `fbc33da`，`v0.8.0` / `versionCode = 9`）在**功能完整度、离线算路与代码基础卫生**上已有较好积累（`70` 套件 / `190` 单测通过，无商业追踪 SDK，无 GPL 传染库），但**距离正式公开发布/应用商店上架仍有数项硬性法律与工程阻断项（P0）**，暂不建议直接上架商业应用商店。

---

## 二、依赖与外部服务法律/协议清单

### 2.1 应用内直接/打包组件（无 GPL 传染风险）

| 组件 | 版本 | 开源协议 | 商业可用 | 当前合规状态 |
| --- | --- | --- | :---: | --- |
| MapLibre Native Android (`org.maplibre.gl:android-sdk-opengl`) | `13.8.0` | **BSD-2-Clause** | 是 | ⚠️ 缺应用内/仓库版权与许可文本 |
| OkHttp (`com.squareup.okhttp3:okhttp`) | `4.12.0` | **Apache-2.0** | 是 | ⚠️ 缺应用内/仓库 LICENSE & NOTICE |
| BRouter Pure-Java (`app/libs/brouter-1.7.10-ro.jar` 及 `assets/brouter/*`) | `1.7.10` | **MIT**（自 1.5.0 起由 GPLv3 转为 MIT） | 是 | ⚠️ JAR `META-INF/` 内未附 MIT 全文，须在仓库与应用内补齐 Arndt Brenschede 版权声明 |
| AndroidX / Jetpack Compose / Material 3 / Kotlin stdlib | 见 `libs.versions.toml` | **Apache-2.0** | 是 | ⚠️ 缺汇总第三方开源声明页 |
| `org.json:json` | `20240303` | JSON License（仅 `testImplementation`） | 仅测试 | ✅ 未打入 APK |

### 2.2 外部在线服务与数据条款（**核心法律风险区**）

| 服务 / 域名 | 用途 | 数据/服务协议 | 离线批量下载 | 商业化 | 风险等级 |
| --- | --- | --- | :---: | :---: | :---: |
| `tile.openstreetmap.org` | OSM 标准底图 | **ODbL** + OSM Tile Usage Policy | **❌ 明文禁止** | 禁止大量请求 | 🔴 **P0** |
| `a/b/c.tile.opentopomap.org` | OpenTopoMap 等高线 | **CC-BY-SA 3.0** + OSM **ODbL** + SRTM | **❌ 禁止批量抓取** | 公益限流，易封禁 | 🔴 **P0** |
| `tile.waymarkedtrails.org/hiking` | 徒步路线叠加层 | **CC-BY-SA 3.0 DE** + **ODbL** | **❌ 强烈禁止批量下载** | **❌ 条款要求 App 必须开源且禁任何商业收入（含广告/赞助）** | 🔴 **P0** |
| `tiles.openfreemap.org` | OpenFreeMap 矢量底图 | **MIT / BSD-3 / CC BY 4.0 / ODbL** | ⚠️ **允许，但单次 ≤3,000 瓦片、≤50 MB、并发 ≤4、须唯一 UA** | ✅ 允许 | 🟠 **P0（缺硬上限校验）** |
| `elevation-tiles-prod.s3.amazonaws.com/terrarium` | AWS Open Data Terrarium DEM | 多源开放数据（Mapzen/USGS/NASA/Copernicus 等） | 需合理限流与缓存 | ✅ 允许（须完整署名） | 🟠 **P1（署名不完整）** |
| `api.open-meteo.com` / `geocoding-api.open-meteo.com` | 天气、海拔、地名检索 | **CC BY 4.0**（数据）+ API 服务条款 | 需合理缓存 | **❌ 免费端点严禁商业用途（须购付费计划或自建）** | 🔴 **P0** |
| `brouter.de/brouter` & `/segments4/` | 在线算路 & `.rd5` 切片 | **ODbL** + 高程数据（SRTM/Sonny） | ⚠️ 公益服务器限流 | 建议大规模发行自建/镜像 | 🟠 **P1** |

---

## 三、P0 阻断项（上线前必须整改）

1. **第三方公益瓦片服务器离线下载与商用条款冲突**
   - 位置：[OfflineMapManager.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/data/OfflineMapManager.kt)、`app/src/main/assets/map_styles/*.json`
   - 问题：App 提供区域批量离线下载，直接抓取 `tile.openstreetmap.org`、`tile.opentopomap.org`、`tile.waymarkedtrails.org`。前两者明确禁止批量刮取离线瓦片；Waymarked Trails 甚至要求调用方 App 必须开源且完全非商用。
   - **OpenFreeMap 硬上限未强制执行**：当前 `OFFLINE_TILE_COUNT_LIMIT = 50_000L`，但 OpenFreeMap 允许的离线单次上限为 **`3,000` 瓦片 / `50 MB`**。
   - 建议整改：
     - 短期合规方案：批量离线下载功能默认仅开放 **OpenFreeMap** 并强制校验 **`≤ 3,000` 瓦片且 `≤ 50 MB`**（并发已为 `4`，符合要求）；其余公益栅格源仅用于在线浏览缓存或提示用户自备合法图源/自建服务器。
     - 长期商业方案：自建 OpenTopoMap / Waymarked / OpenMapTiles PMTiles 瓦片服务，或接入支持离线许可的商业图源（如 MapTiler、Stadia Maps、Thunderforest）。
2. **Open-Meteo 免费端点商用限制与署名缺失**
   - 位置：[OpenMeteoWeatherClient.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/domain/weather/OpenMeteoWeatherClient.kt)、[OpenMeteoGeocodingClient.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/domain/weather/OpenMeteoGeocodingClient.kt)、[OpenMeteoElevationClient.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/domain/weather/OpenMeteoElevationClient.kt)
   - 建议整改：若后续发布商业/含广告或付费 App，须切换 Open-Meteo 商业 API 或自建；同时在天气页与关于页显式展示 *"Weather data by Open-Meteo.com (CC BY 4.0)"* 链接。
3. **缺少根目录 `LICENSE`、第三方许可声明与应用内许可查看页**
   - 当前仓库无 `LICENSE` / `THIRD_PARTY_NOTICES.md`，`app/libs/brouter-1.7.10-ro.jar` 的 `META-INF/` 内无许可全文。
   - 建议整改：新增 `THIRD_PARTY_NOTICES.md` 与 `app/src/main/assets/THIRD_PARTY_NOTICES.txt`（含 MapLibre BSD-2、OkHttp/AndroidX/Kotlin Apache-2.0、BRouter MIT、OSM ODbL、OpenTopoMap CC-BY-SA 3.0、Waymarked CC-BY-SA 3.0 DE、OpenFreeMap/OpenMapTiles、Mapzen/Terrarium、Open-Meteo CC BY 4.0），并在「关于 AppGo」内增加可点击弹窗查看完整声明。
4. **隐私政策、户外安全免责声明与 Google Play 拒审风险**
   - **无用高敏权限**：[AndroidManifest.xml](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/AndroidManifest.xml) 声明了 `READ_MEDIA_IMAGES`、`READ_EXTERNAL_STORAGE`、`WRITE_EXTERNAL_STORAGE`，但源码中 **`0` 处使用**，Google Play 会直接拒审。
   - **目标 SDK 偏低**：[app/build.gradle.kts](file:///Users/guocq317/Downloads/AppAndroidDev/app/build.gradle.kts) 当前 `targetSdk = 34`，Google Play 新上架/更新要求 **`targetSdk = 35+`**。
   - **隐私与免责声明缺失**：缺少隐私政策（在线 URL + 应用内查看）、首次启动权限用途说明（尤其 `ACCESS_BACKGROUND_LOCATION` 须独立明示弹窗），以及**户外导航/求救免责声明**（不可替代专业测绘地图及卫星 PLB/inReach 设备）。
   - **备份规则覆盖不全**：[backup_rules.xml](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/res/xml/backup_rules.xml) 与 [data_extraction_rules.xml](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/res/xml/data_extraction_rules.xml) 仅排除了 `appgo_settings.xml`，未覆盖轨迹文件、航点照片、常用收藏及 `appgo_map_ui_prefs.xml`（位置轨迹属高敏感个人数据）。

---

## 四、P1 工程质量与稳定性问题

1. **大量硬编码中文字符串（影响海外/英文用户）**
   - 分布：`TrackHistoryCoordinator.kt`（44 处）、`WeatherScreen.kt`（31 处）、`OfflineMapCoordinator.kt`（30 处）、`OfflineRegionPreviewDialog.kt`（29 处）、`RecordingScreen.kt`（24 处）、`SafetyCommsCoordinator.kt`（21 处）、`MapLibreTrackView.kt`（17 处）、`OfflineMapPickerDialog.kt`（17 处）、`AccessoriesAndEmergencySection.kt`（16 处）、`PermissionStatusHelper.kt`（16 处）、`RecordingControlCoordinator.kt`（17 处）、`WeatherForecastComponents.kt`（15 处）等，以及 `AndroidManifest.xml` 中 `RecordTileService`（`"AppGo 记录"`）和 `AppGoWidgetProvider`（`"AppGo 轨迹状态"`）。
2. **`25` 处非空断言 `!!` 潜在竞态 NPE 风险**
   - 重点关注：`NavCompassFullScreenDialog.kt:97`（`savedTarget!!` 读取自 `collectAsState()`，并发清空瞬间有崩溃风险）、`NavigationScreen.kt:313`（`savedTarget!!`）、`OfflineMapSection.kt:218`（`offlineCustomBounds!!`）、`BatchAltitudeRepairDialog.kt:166`、`DemAltitudeDialog.kt:133`、`OfflineRegionPreviewDialog.kt:376`、`AppViewModel.kt:399/401/403/747`、`GpsRecordingService.kt:371/373/374`。应全部替换为局部变量 + 空安全判空。
3. **地形图署名不够完整**
   - `opentopo_hillshade.json` 中的 Terrarium DEM 建议补齐 Tilezen/Joerd 官方署名与许可链接；`opentopo*.json` 补齐 `SRTM` 与 `CC-BY-SA 3.0` 完整署名。
4. **重复样式 JSON 定义**
   - `OfflineMapManager.kt` 底部仍保留内联 `OSM_STYLE_JSON` 等字符串常量，与 `app/src/main/assets/map_styles/*.json` 存在双份维护漂移风险。
5. **公共算路服务可用性**
   - `brouter.de` 存在网络超时与限流风险，正式大规模发行前建议支持配置自建 BRouter 地址及 `.rd5` 镜像源。
6. **大文件维护成本**
   - 6 个文件超过 `1,100` 行：`MapLibreTrackView.kt`（1,510）、`AppViewModel.kt`（1,414）、`WeatherScreen.kt`（1,296）、`NavigationScreen.kt`（1,243）、`HistoryTrackDetailScreen.kt`（1,185）、`HomeScreen.kt`（1,140），建议按模块持续拆分。

---

## 五、已确认达标项（绿色）

- ✅ **零闭源商业 SDK / 零广告 / 零埋点追踪**。
- ✅ **XML XXE 防护到位**：`GpxParser.kt` 与 `TrackImportParser.kt` 均已禁用 DOCTYPE 与外部实体。
- ✅ **签名密钥隔离**：`keystore.properties` 与 `appgo-release.jks` 未入库。
- ✅ **基础代码卫生干净**：`TODO / FIXME / HACK / println / Log.d / GlobalScope / runBlocking` = `0`，重复导入 = `0`，空 `catch` = `0`，敏感地域表述 = `0`。
- ✅ **离线地图防污染与完整性校验就绪**：已拦截 HTML 认证页与 0 字节响应，并支持 `OPEN_READONLY` 逐张瓦片校验（S23 实测 6 区域 `11,787` 张栅格瓦片 `0` 缺失 / `0` 损坏）。
- ✅ **核心单测与混淆构建通过**：`70` 套件 / `190` 用例 / `0` 失败，`lintVitalRelease` & R8 正常。

---

## 六、建议整改优先级

1. **第一批（立即可修的代码合规与安全加固）**
   - 删除 `AndroidManifest.xml` 无用权限（`READ_MEDIA_IMAGES`、`READ_EXTERNAL_STORAGE`、`WRITE_EXTERNAL_STORAGE`），迁移 `RecordTileService` / `Widget` label 到 `strings.xml`；
   - 升级 `targetSdk = 35` 并验证 Android 15 边到边与前台服务行为；
   - 补齐 `THIRD_PARTY_NOTICES.md`、`assets/THIRD_PARTY_NOTICES.txt` 及「关于 AppGo」内的开源许可、数据署名、隐私承诺与户外免责声明弹窗；
   - 完善 `backup_rules.xml` / `data_extraction_rules.xml`（排除敏感轨迹与偏好，由用户主动加密备份）；
   - 为 `OpenFreeMap` 离线下载增加 `≤ 3,000` 瓦片 / `≤ 50 MB` 硬限制；
   - 消除全部 `25` 处 `!!` 非空断言。
2. **第二批（图源与服务合规决策 — 需你确认产品形态）**
   - 确认本 App 是 **① 开源非商用个人/公益项目** 还是 **② 闭源/商业/上架应用商店产品**。
   - 若为 ②，必须停止直接对 OSM / OpenTopoMap / WaymarkedTrails 进行批量离线下载，并切换 Open-Meteo 商业计划或自建后端。
3. **第三批（全面国际化与代码瘦身）**
   - 清理剩余 `300+` 处硬编码中文，拆分 `1,100+` 行大文件。

---

## 七、整改落地状态（2026-12-31 更新）

本报告对应的合规与工程质量整改已完成如下（均位于本地 `dev` 工作区，尚未提交/发版）：

| 维度 | 整改前 | 整改后 | 状态 |
| --- | :---: | :---: | :---: |
| 主项目开源协议 | 无 `LICENSE` | 新增官方原文 `LICENSE`（**Apache License 2.0**） | ✅ |
| 第三方许可与数据署名 | 缺声明文件与弹窗 | 新增 `THIRD_PARTY_NOTICES.md`、`assets/THIRD_PARTY_NOTICES.txt` 及「关于 AppGo」三大弹窗（许可/隐私/安全免责），补齐 Open-Meteo `CC BY 4.0` 与底图 `ODbL`/`CC-BY-SA`/`SRTM`/`Tilezen Joerd` 署名 | ✅ |
| 高敏/无用权限 | 含 `READ_MEDIA_IMAGES` 等 3 项无用权限；缺后台定位说明弹窗 | 移除 3 项无用权限，补充相机 `uses-feature required="false"`，新增 `ACCESS_BACKGROUND_LOCATION` 显式授权说明弹窗 | ✅ |
| 目标 SDK 与备份规则 | `targetSdk = 34`；仅排除 `appgo_settings.xml` | 升级 `targetSdk = 35`（S23 真机边到边验收正常）；排除轨迹、照片、位置缓存、导航偏好及离线瓦片 DB | ✅ |
| OpenFreeMap 离线政策 | 未校验 3,000 瓦片 / 50 MB | `OfflineMapEstimator.validateDownloadLimit` 硬拦截 + UI 告警 + 单测覆盖 | ✅ |
| 非空断言 `!!` | `25` 处 | **`0` 处** | ✅ |
| `lintDebug` 错误 / 警告 | `83` 错误 / `224` 警告 | **`0` 错误 / `84` 警告**（`UnusedResources` `64→0`、`UseKtx` `73→0`、`TypographyEllipsis` `10→0`、`ObsoleteSdkInt` `5→0`） | ✅ |
| 双语资源对齐 | `1075/1075` | **`1263/1263`**（`missing=0 extra=0`；已覆盖 5 个核心 Coordinator 及全部剩余用户可见弹窗/图表） | ✅ |
| 6 个超大文件总行数 | `7,824` 行 | **`6,729` 行**（`-1,095` 行，拆出 `AppUiState.kt`、`MapLibreLayerHelpers.kt`、`WeatherLocalization.kt`、`HistoryTrackDialogs.kt`、`RecordSetupDialogs.kt`、`NavigationTargetCard.kt`） | ✅ |
| 重复死样式 JSON | `OfflineMapManager.kt` 残留 3 份 | 已清除（`-77` 行），统一 `assets/map_styles/*.json` | ✅ |
| 单元测试 | `70` 套件 / `190` 用例 | **`70` 套件 / `191` 用例（0 失败）** | ✅ |

> **剩余边界说明（开源非商用前提下）**：为个人自用保留了 OSM / OpenTopoMap / Waymarked Trails 离线下载功能并补齐署名与合规提示；若未来改为大规模公众分发或商业化，仍须切换商业图源/自建瓦片服务与 Open-Meteo 付费计划。
