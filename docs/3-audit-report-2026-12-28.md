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

| # | 问题 | 根因证据 | 当前状态 / 修复建议 |
| :--- | :--- | :--- | :--- |
| P0-1 | **`GPS_PROVIDER` 与 `NETWORK_PROVIDER` 乒乓往返**，虚增距离并制造锯齿飞线 | `20261228_1649_徒步.gpx` pts 44/47/49/51（`.220Z`）反复跳回同一 Wi-Fi/基站坐标 `39.9593200, 116.2984510`，与 GPS 坐标（`Z`）交替出现；`0725` 同样出现 `167.2 m` 往返跳变 | **根因已于 `a45297c` 修复**（15s 内强制 GPS 优先 + 精度门槛 `28m` + 误差圈防抖），待下次外出实测复验（注：今日 3 条轨迹录制于该修复之前） |
| P0-2 | **长间隔中断后续写同一 `<trkseg>`，产生公里级直线飞线** | `20261228_徒步.gpx` pts 217（`13:18`）→ 218（`16:49`）跨度 `12,630s`，因复用当天同名文件且 `GpsLogRepository.appendByAtomicRewrite` 始终追加到末尾 `</trkseg>`，导致直连 `2.09 km`（计算速度 `93 m/s`） | **待修复**：① 当相邻点 `dt > 5 min` 时新建 `<trkseg>` 并在统计/绘图时分段不跨段连线；② 或创建新会话时若同名文件距上次写入已超过 `30 min`，默认提示/自动追加 `_HHmm` 后缀 |

### P1（重要 · 数据完整性与可靠性）

| # | 问题 | 根因证据 | 修复建议 |
| :--- | :--- | :--- | :--- |
| P1-1 | **`appendByAtomicRewrite` 存在 `O(N²)` 写入放大风险** | [GpsLogRepository.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/data/GpsLogRepository.kt) 每记录 1 个点就整文件读出并重写全部 XML；10 小时 36,000 点场景下累计写入量极大且易耗时抖动 | 对超过阈值或高频自动记录改用「追加写 + `RandomAccessFile` 原地覆写尾部 `</trkseg></trk></gpx>`」，或内存缓冲批量落盘 |
| P1-2 | **新模块配置未纳入全量 `.zip` 备份** | 审计 `AppBackupManager.kt` 未包含 `appgo_baro_cal`（手动 QNH）、`appgo_nav_target`（目标点）、`appgo_gear_checklist`（装备清单）、`appgo_safety_checkin`（平安返程备注） | 将前三项偏好纳入 `AppBackupManager` 导出/恢复清单（排除活动中的闹钟触发时间戳） |
| P1-3 | **后台服务冷恢复时缺少气象 MSL 气压兜底** | `GpsRecordingService` 读取 `GpsRecordingSession.state.value.seaLevelPressureHpa`（内存态），若被系统重启后尚未打开 UI 刷新天气，该值为 `null` | 在 `GpsRecordingService` 中增加读取 `appgo_settings` 的 `last_sea_level_pressure_hpa` 兜底 |
| P1-4 | **业务流程与版本文档滞后** | 原 `README.md` 仍停留在 `v0.4.0`（28 suites / 61 tests），且 `docs/1-requirements document.md` 缺少 Mermaid 业务流程图 | **本次已补齐** [2-business-flows.md](file:///Users/guocq317/Downloads/AppAndroidDev/docs/2-business-flows.md) 并同步更新 `README.md` |

### P2（体验与可维护性优化）

| # | 问题 | 根因证据 | 修复建议 |
| :--- | :--- | :--- | :--- |
| P2-1 | **`AppLogger` 仅驻留内存** | 应用进程重启后无法回看上一次户外告警记录 | 增加 `files/app_logger.txt` 滚动环形持久化（如上限 200 条） |
| P2-2 | **历史旧测试文件显示 `1970-01-21` 时间戳** | S23 文件 `中测.gpx` / `中金.gpx` / `晨跑.gpx` 的 mtime 为 `1970-01-21`（早期模拟时间戳） | 在 `GpsLogRepository.toFileItem` 中对 `< 2000-01-01` 的异常时间戳兜底或标注 |
| P2-3 | **大文件可继续瘦身** | `AppViewModel.kt`（`1,384` 行）、`WeatherScreen.kt`（`1,295` 行）、`HistoryTrackDetailScreen.kt`（`1,147` 行）已较本轮前显著下降，但仍有进一步拆分空间 | 下一阶段可继续拆解 `HistoryTrackDetailScreen.kt` 的航点与编辑弹窗 |

---

## 3. 建议修复顺序

1. **优先修 `P0-2`**：GPX 长间隔自动分 `<trkseg>`（+ `GpxParser`/统计/地图按段断开，避免直连飞线），并用今日真实文件 `20261228_徒步.gpx` 做回归验证。
2. **修 `P1-1` & `P1-3`**：优化 GPX 尾部原子写入性能 + 后台服务冷启动 MSL 气压兜底。
3. **修 `P1-2` & `P2-1`**：备份补齐 3 个新偏好 + `AppLogger` 本地环形落盘。
4. **发版 `v0.6.0`**：外出实测一次验证 `P0-1`（防乒乓）+ `P0-2`（防跨段飞线）双双闭环后正式发布。
