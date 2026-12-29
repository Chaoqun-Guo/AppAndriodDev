# 离线 BRouter `.rd5` 动态算路技术方案

> 状态：Phase 1 基础工具已落地（`BRouterSegmentTileHelper.kt`）；本文档定义将当前「在线 BRouter + 本地 `OfflineRouteCache`」演进为「完全断网动态算路与偏航重算」的实施方案。

## 1. 架构目标
- **零商业 SDK / 完全本地**：复用开源 BRouter（`brouter-core`）及其开放的 OSM 5°×5° 路网切片（`.rd5`）。
- **APK 体积可控**：不在安装包内内置路网数据；用户按需下载目标区域 `.rd5` 文件到 `files/brouter_segments/`。
- **统一算路接口**：在线优先使用 `BRouterClient`（实时最新路网 + 备选方案），离线或超时时优先查 `OfflineRouteCache`，未命中再调用本地 `brouter-core` 动态计算。

```mermaid
flowchart TD
    A["用户发起算路/偏航重算"] --> B{"网络可用?"}
    B -- "是" --> C["BRouterClient 在线多备选算路"]
    C -- "成功" --> D["写入 OfflineRouteCache 并展示备选"]
    C -- "失败/超时" --> E{"OfflineRouteCache 命中?"}
    B -- "否" --> E
    E -- "是" --> F["秒开本地缓存路线"]
    E -- "否" --> G{"本地 .rd5 覆盖起终点?"}
    G -- "是" --> H["本地 brouter-core 动态算路"]
    H --> D
    G -- "否" --> I["降级直线罗盘 + 红色回归线指引"]
```

## 2. 路网切片（`.rd5`）规范
- **网格划分**：全球按经纬度 `5° × 5°` 切片，命名规则 `<E|W><west>_<N|S><south>.rd5`。
  - 例：北京 `(39.95, 116.30)` → `E115_N35.rd5`。
- **官方开源镜像**：`https://brouter.de/brouter/segments4/<fileName>`。
- **存储估算**：单块 `.rd5` 在人口密集区约 `60–180 MB`，偏远山区约 `15–50 MB`；下载时使用 OkHttp 流式写入临时文件 `.part`，校验完整后原子重命名。

## 3. 分阶段实施计划
1. **Phase 1（已完成）**：`BRouterSegmentTileHelper` 提供坐标→切片映射、包围盒切片列表及下载 URL 生成，并附带单元测试。
2. **Phase 2**：在「离线地图」管理页增加「离线算路包（.rd5）」卡片：显示当前定位所在切片、一键下载/删除、磁盘占用统计与断点续传。
3. **Phase 3**：引入 `brouter-core`（Maven Central 或 JitPack 本地校验 jar）与对应 `.brf` 配置文件（`hiking-mountain.brf` / `fastbike.brf` / `car-fast.brf`），封装 `LocalBRouterEngine` 并在 `OfflineRouteCache.fetchCandidatesWithCache` 中挂载为离线 fallback。
4. **Phase 4**：偏航自动重算（`TrackNavigationCoordinator`）在离线模式下直接调用 `LocalBRouterEngine` 实现真·断网动态纠偏。

## 4. 风险与约束
- **内存占用**：`brouter-core` 单次算路峰值约 `40–90 MB` Heap，需在 `Dispatchers.Default` 串行队列执行，并设置 `timeoutMs = 15_000`。
- **跨切片路线**：长距离路线需确保起终点与途经点包围盒内全部 `.rd5` 均已落盘；缺失时明确提示缺失的切片名。
