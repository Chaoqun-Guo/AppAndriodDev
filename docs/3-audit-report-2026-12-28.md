# AppGo 实机与代码全面审计报告（2026-12-28）

> 审计对象：Samsung Galaxy S23（`RFCWC0455XE`）当日实测数据 + 当前 `dev` 分支代码（`46820a3`）  
> 审计方式：只读取证分析（未修改或删除任何用户轨迹、离线地图与收藏数据）

---

## 1. 今日 S23 真机轨迹取证数据

| 轨迹文件 | 点数 | 距离 | 爬升 / 下降 | 海拔区间 | 异常海拔 (>15m / 0m / <-10m) | 最大单跳 / 最大瞬时速度 | 关键发现 |
| :--- | ---: | ---: | ---: | ---: | ---: | ---: | :--- |
| `20261228_0725_徒步.gpx` | 112 | 8.36 km | +72 / -71 m | 50.0 ~ 62.0 m | `0 / 0 / 0` | `482.6 m` / `22.8 m/s (82 km/h)` | 14 处 `>10 m/s` 跳变；含典型 `167.2 m` 往返乒乓点（pts 69–73） |
| `20261228_徒步.gpx` | 219 | 6.59 km | +58 / -59 m | 36.5 ~ 64.2 m | `0 / 0 / 0` | `2094.6 m` / `93.0 m/s (335 km/h)` | pts 135–138 `62.0 m` 乒乓；**pts 217→218 间隔 3.5 小时（12,630s）直连 2.09 km** |
| `20261228_1649_徒步.gpx` | 123 | 5.76 km | +54 / -38 m | 33.6 ~ 69.1 m | `0 / 0 / 0` | `262.6 m` / `33.3 m/s (120 km/h)` | 22 处 `>10 m/s` 跳变；pts 44–51 反复锁回同一基站 `39.9593200, 116.2984510` |

**积极结论**：
- `files/crash_log.txt` 不存在，当日无崩溃闪退。
- 今日 3 条户外轨迹**海拔稳定性已明显改善**（`zero=0`、`neg=0`、无 `>15 m` 突跳），说明气压融合与平滑逻辑在户外有效。
- `mbgl-offline.db`（`91.4 MB`）、`offline_dem` 与 `terrarium_dem` 目录状态完好。

---

## 2. 问题清单与优先级

### P0（严重 · 直接影响轨迹数据正确性）

| # | 问题 | 根因证据 | 当前状态 / 修复说明 |
| :--- | :--- | :--- | :--- |
| P0-1 | **`GPS_PROVIDER` 与 `NETWORK_PROVIDER` 乒乓往返**，虚增距离并制造锯齿飞线 | `20261228_1649_徒步.gpx` pts 44/47/49/51（`.220Z`）反复跳回同一 Wi-Fi/基站坐标 `39.9593200, 116.2984510`，与 GPS 坐标（`Z`）交替出现；`0725` 同样出现 `167.2 m` 往返跳变 | **已于 `a45297c` 修复**（15s 内强制 GPS 优先 + 精度门槛 `28m` + 误差圈防抖），待下次外出实测复验（注：今日 3 条轨迹录制于该修复之前） |
| P0-2 | **长间隔中断后续写同一 `<trkseg>`，产生公里级直线飞线** | `20261228_徒步.gpx` pts 217（`13:18`）→ 218（`16:49`）跨度 `12,630s`，因复用当天同名文件且始终追加到末尾 `</trkseg>`，导致直连 `2.09 km`（计算速度 `93 m/s`） | **已完整闭环**：① `GpsLogRepository.kt` 追加前通过 `RandomAccessFile` 读取尾部时间戳，`dt > 5 min` 自动新建 `<trkseg>`；② `GpxParser.kt` 暴露 `segmentBreakIndices`（涵盖显式 `<trkseg>` 与既有单段文件 `dt > 5 min && dist > 100 m` 跳变），按段断开距离/速度/爬升（实测 `20261228_徒步.gpx` 里程由 `6.589 km` 修正为 `4.494 km`）；③ `MapLibreTrackView.kt`（`MultiLineString`）与 `TrackPosterRenderer.kt`（`moveTo`）均在断点处断开绘制，不再画跨段直线 |

### P1（重要 · 数据完整性与可靠性）

| # | 问题 | 根因证据 | 当前状态 / 修复说明 |
| :--- | :--- | :--- | :--- |
| P1-1 | **`appendByAtomicRewrite` 写入放大疑虑（勘误）** | 初审误判为每点整文件重写；复核 [GpsLogRepository.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/data/GpsLogRepository.kt) 后确认 **已实现 `tryAppendAtStandardFooter`**（`RandomAccessFile` O(1) 尾部定位 + `raf.fd.sync()`），仅在外部非标准 GPX 尾部不匹配时回退至 `appendByAtomicRewrite` | **已核实无需改动**（原有 O(1) 尾部快路径保持生效，且本次分段写入 `<trkseg>` 后仍保留 `STANDARD_FOOTER` 兼容快路径） |
| P1-2 | **新模块配置未纳入全量 `.zip` 备份** | `SafetyCommsCoordinator.kt` / `AppBackupManager.kt` 原先未包含 `appgo_baro_cal`（手动 QNH）、`appgo_nav_target`（目标点）、`appgo_gear_checklist`（装备清单） | **本次已修复**：`SafetyCommsCoordinator.kt` 导出/恢复增加 `baro_cal.json`、`nav_target.json`、`gear_checklist.json`（不包含活动中的平安返程闹钟），恢复时同步刷新 `BarometricCalibrationStore` 与 `TargetGuidanceStore` |
| P1-3 | **后台服务冷恢复时缺少气象 MSL 气压兜底** | `GpsRecordingService` 仅读取内存态 `GpsRecordingSession.state.value.seaLevelPressureHpa`，若系统重启后尚未打开 UI 刷新天气则为空 | **本次已修复**：`GpsRecordingService.kt` 增加读取 `appgo_settings` → `last_sea_level_pressure_hpa`（校验 `900..1100 hPa`）兜底 |
| P1-4 | **业务流程与版本文档滞后** | 原 `README.md` 仍停留在 `v0.4.0`（28 suites / 61 tests），且 `docs/1-requirements document.md` 缺少 Mermaid 业务流程图 | **已补齐** [2-business-flows.md](file:///Users/guocq317/Downloads/AppAndroidDev/docs/2-business-flows.md) 并同步更新 `README.md` |

### P2（体验与可维护性优化）

| # | 问题 | 根因证据 | 当前状态 / 修复说明 |
| :--- | :--- | :--- | :--- |
| P2-1 | **`AppLogger` 仅驻留内存** | 应用进程重启后无法回看上一次户外告警记录 | **本次已修复**：`AppLogger.kt` 增加 `filesDir/app_logger.txt` 滚动环形持久化（上限 `150` 条，含 `MM-dd HH:mm:ss.SSS`），`MainActivity.onCreate` 调用 `AppLogger.install(filesDir)` |
| P2-2 | **历史旧测试文件显示 `1970-01-21` 时间戳（复核）** | S23 旧文件 `中测.gpx` / `中金.gpx` / `晨跑.gpx` 的 mtime 为早期模拟时间戳 | **已核实**：`GpsLogRepository.toFileItem` 已有 `< 2000-01-01`（`946_684_800_000L`）防护逻辑 |
| P2-3 | **大文件可继续瘦身** | `AppViewModel.kt`（`1,384` 行）、`WeatherScreen.kt`（`1,295` 行）、`HistoryTrackDetailScreen.kt`（`1,147` 行）已较本轮前显著下降，但仍有进一步拆分空间 | 下一阶段可继续拆解 `HistoryTrackDetailScreen.kt` 的航点与编辑弹窗 |

---

## 3. 低频/未实测模块深度审计发现

| 模块 | 审计结论 | 处置 |
| :--- | :--- | :--- |
| `BleHeartRateManager.kt` | 蓝牙设备名称回退表达式 `?: "BLE 心率带"` 在空字符串 `""` 下不可达 | **本次已修复**：改为 `.ifBlank { "BLE 心率带" }` |
| `OfflineMapManager.kt` | ① `deleteRegion` 删除正在下载的区域时未从 `activeRegions` 移除且未清理 observer，会导致并发下载槽位（上限 3）泄漏；② `listRegions` 回调聚合未使用线程同步 | **本次已修复**：删除前清理 `activeRegions` + `setObserver(null)`，`listRegions` 改为 `AtomicInteger` + `synchronized` |
| `RecordTileService.kt` | `FLAG_IMMUTABLE` 与 Android 14+ `startActivityAndCollapse(PendingIntent)` 分支完整；停止后 `GpsRecordingService` 会回调 `requestRefresh` | 正常 |
| `AppGoWidgetProvider.kt` | `PendingIntent` 均使用 `FLAG_IMMUTABLE` 且按 `widgetId` 区分 `requestCode`；`GpsRecordingService` 启停及采点会触发 `refreshAll` | 正常 |
| `KmlExporter.kt` | 标准 KML 2.2 输出与 XML 转义完整 | 正常 |
| `SmtpEmailSender.kt` / `AppBackupManager.kt` | 邮件头 CRLF 校验、STARTTLS 与 ZIP Zip-Slip / 50MB 上限保护完整 | 正常 |

---

## 4. 后续建议

1. 外出实测一次，验证 `P0-1`（防乒乓）+ `P0-2`（防跨段飞线）双双闭环。
2. 已发布 **`v0.6.0`**（`P0-1` 户外实测曲线待后续持续跟踪）。
