# AppGo v0.9.1 深度审计报告（2026-12-31）

> **审计范围**：基线 `v0.9.1`（`40ed325`，`versionCode = 11`），重点覆盖本轮新增的 **WebDAV 云端备份与恢复 / Google 云盘 SAF / 统一备份抽屉**，以及全仓安全性、数据完整性、国际化与户外可靠性。

---

## 一、总体评价

`v0.9.1` 在**工程构建健康度、静态安全防护与开源合规**上处于较好水平：
- `71` 套件 / `196` 单测全绿，`lintDebug` **`0` 错误**，`lintVitalRelease` & R8 混淆通过。
- 全仓所有 `PendingIntent` 均已使用 `FLAG_IMMUTABLE`；`FileProvider` 仅暴露 `gps_logs/`、`gps_exports/`、`waypoint_photos/`；无自签/放宽 `TrustManager` 或 `HostnameVerifier`；无 `!!` 非空断言；无 `TODO/FIXME/HACK/Log.d/println/GlobalScope/runBlocking`。

但深度代码审视后，仍发现 **`3` 项高优先级（P1）真实隐患** 与 **`5` 项中优先级（P2）打磨项**，建议在下个补丁版本 `v0.9.2` 优先修复。

---

## 二、高优先级发现（P1 — 建议 `v0.9.2` 修复）

### 1. 备份内容不完整（与 UI 承诺及用户预期存在缺口）
- **位置**：[SafetyCommsCoordinator.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/ui/coordinator/SafetyCommsCoordinator.kt#L165-L214)
- **问题**：`buildBackupExtras()` 未包含以下真实用户持久化数据，且 `applyRestoredAppConfig()` 亦未恢复：
  - `saved_gpx_presets`（自定义 GPX 命名预置）
  - `appgo_map_ui_prefs`（全局等高线开关、底图选项、抽屉展开记忆、记录模块命名 token 等）
  - `visible_metrics`（数据面板自定义指标组合）
  - `compass_calibration_offset_deg`（罗盘校准偏移）
  - `appgo_language_prefs`（应用内语言偏好）
- **影响**：换机恢复后，用户会发现自定义命名预置、面板指标与地图记忆状态全部丢失。
- **修复建议**：将上述非敏感偏好统一纳入 `app_config.json` / `map_ui_prefs.json`（仍排除 `smtp_password` 与 `appgo_webdav_prefs`）。

### 2. ZIP 恢复缺少总量上限、单层路径校验与原子性保障
- **位置**：[AppBackupManager.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/data/AppBackupManager.kt#L72-L132)
- **问题**：
  - 虽有单文件 `50 MB` 上限，但**缺少总解压体积上限**（如恶意/损坏 ZIP 含 100 个 49 MB 条目可占满 `4.9 GB`）与**最大条目数上限**；
  - 解压时**直接覆写** `gps_logs/` 与 `waypoint_photos/`，若中途报错会留下半恢复/混合状态；
  - 未限制 `gps_logs/<file>` 与 `waypoint_photos/<file>` 为单层常规文件（可被恶意 ZIP 写入嵌套子目录）。
- **修复建议**：增加 `MAX_TOTAL_BYTES = 500 MB`、`MAX_ENTRIES = 5,000`，仅允许单层目录名，并先解压至临时目录验证通过后再原子替换/拷入。

### 3. `WebDavBackupClient` 协议降级与嵌套目录问题
- **位置**：[WebDavBackupClient.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/data/WebDavBackupClient.kt#L48-L250)
- **问题**：
  - `OkHttpClient` 默认 `followSslRedirects(true)`，若服务端误配或遭劫持返回 `https:// → http://` 重定向，存在降级风险；
  - `ensureRemoteDir()` 仅对末级目录发 `MKCOL`，用户填写多层目录（如 `AppGo/Backups` 且父目录不存在）时会返回 `HTTP 409` 失败；
  - `buildBackupFileName()` 使用 `ZoneId.systemDefault()` 而非 UTC，跨时区或夏令时回拨期间备份文件名排序可能错乱；
  - `normalizeFolderUrl()` 未拦截 URL 中夹带的 query/fragment/内嵌账号（如 `https://user:pass@host/`）。
- **修复建议**：显式设置 `.followSslRedirects(false)`、逐级 `MKCOL` 建目录、文件名改用 UTC 时间戳、拒绝含 `userInfo`/`query`/`fragment` 的服务器 URL。

---

## 三、中优先级发现（P2 — 体验与安全加固）

1. **`SecureSecretStore` Keystore 失败静默降级明文**
   - 位置：[SecureSecretStore.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/data/SecureSecretStore.kt#L65-L70)
   - 问题：`getOrCreateKey() ?: return plainText` 与 `.getOrDefault(plainText)` 在 Keystore 异常时会**静默以明文落盘** SMTP / WebDAV 密码。应返回错误状态或提示用户，避免悄悄写明文。
2. **WebDAV 密码逐字符触发 Keystore AES-GCM 加密写盘**
   - 位置：[CloudBackupSection.kt](file:///Users/guocq317/Downloads/AppAndroidDev/app/src/main/java/com/gogogo/appgo/ui/screens/profile/CloudBackupSection.kt#L350-L435)
   - 问题：`onValueChange` 每次按键都直接调用 `WebDavConfigStore.save()` 执行硬件 Keystore 加密与 `SharedPreferences` 写入，部分机型可能产生输入卡顿与多余 Binder 开销。建议改为本地草稿状态 + 防抖/显式「保存」或操作前落盘。
3. **Google 云盘 `EXTRA_INITIAL_URI` 兼容性备注**
   - `content://com.google.android.apps.docs.storage/document/root` 仅为提示 URI；在部分 One UI / Android 15–16 机型上 SAF 会忽略该 hint 并停在默认目录（不影响用户在左上角 `≡` 手动选择「云端硬盘」）。UI 已保留明确指引。
4. **剩余硬编码中文分布（主要在底层 domain/data/service）**
   - 按层统计：`domain` `124` 行、`data` `102` 行（含 `AppBackupManager.kt` 第 `95`/`115` 行报错文案）、`ui` `80` 行（主要为枚举/翻译映射/少量提示）、`service` `61` 行、`model` `47` 行、`widget` `7` 行。对纯英文海外用户仍有部分底层错误/通知/枚举会显示中文。
5. **代码持续瘦身与 Lint 尾项**
   - `AppViewModel.kt`（`1,298` 行）、`NavigationScreen.kt`（`1,183` 行）、`WeatherScreen.kt`（`1,147` 行）仍超过 `1,100` 行；`lintDebug` 剩余 `94` 条警告以中文不适用的 `PluralsCandidate`（`47`）及依赖版本提示为主，无阻断问题。

---

## 四、已确认绿色项

- ✅ `WebDavBackupHelper.parsePropFindXml` 已严格禁用 DOCTYPE / 外部实体，并通过 XXE 单测。
- ✅ `sanitizeBackupFileName` 已在 `substringAfterLast('/')` 之前拦截 `..` 路径遍历。
- ✅ `appgo_webdav_prefs.xml` 已同时排除出 `backup_rules.xml` 与 `data_extraction_rules.xml`，且未写入任何备份 ZIP。
- ✅ 所有 `PendingIntent` 均为 `FLAG_IMMUTABLE`；`FileProvider` 目录范围最小化。
- ✅ `targetSdk = 35`、`R8` 混淆压缩、`lintVitalRelease`、`lintDebug` 零错误、`71` 套件 / `196` 单测全部通过。

---

## 五、建议修复顺序（`v0.9.2` 补丁版）

1. 补齐 `buildBackupExtras()` / `applyRestoredAppConfig()` 缺失的 5 项用户偏好与命名预置（并增加往返单测）；
2. 加固 `AppBackupManager.restoreFromZip()`（总解压上限 `500 MB` + 条目数上限 `5,000` + 单层文件名校验 + 临时目录原子恢复）；
3. 加固 `WebDavBackupClient`（禁 SSL 降级重定向、逐级 `MKCOL`、UTC 文件名、拒接 URL userInfo/query/fragment）+ `CloudBackupSection` 输入防抖/草稿保存；
4. 收口 `SecureSecretStore` 静默明文回退风险。
