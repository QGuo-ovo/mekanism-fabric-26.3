# Changelog

## v1.1.1 — 2027-01-01

> 在 `v1.1.0` 基础上发布包含完整兼容层重写、JEI 配方同步修复、音效线程安全修复与模组显示名兼容调整的正式版本（原 `v1.1.0` 远端 tag 与 Release 保持不变）。

### 兼容层重写

- 将 `compat/` 下 370 个 NeoForge 兼容层源码全部重写为强类型 Fabric 原生实现，完整保留全部公开/保护/包可见类与成员签名（整包 519 个类经 `javap` 严格比对 0 差异）。

### 修复

- 将模组显示名由 `Mekanism (Fabric Port)` / `Mekanism Generators (Fabric Port)` / `Mekanism Tools (Fabric Port)` 调整为与官方一致的 `Mekanism` / `Mekanism Generators` / `Mekanism Tools`（模组 id 与依赖约束不变，提升外部模组与提示显示兼容性）。
- 改用 Fabric 原生配方同步（`RecipeSynchronization`）替代旧自定义 gzip JSON `RecipeSync` 包：服务端同步所有具备网络 `StreamCodec` 的配方序列化器（避免专用服未装 JEI 时仅同步 Mekanism 配方导致原版配方在客户端 JEI 中丢失），兼容登录、`/reload` 与重连。
- 新增 `ClientRecipeSyncBridge`：监听 `ClientRecipeSynchronizedEvent` 在客户端主线程构建 `RecipeMap` 并派发 `RecipesReceivedEvent` 填充 `MekanismClient.clientRecipes()`；JEI 直接读取同一 Fabric 同步流。删除旧 `ClientRecipesReceivedMixin` 与未注册载荷导致的客户端启动崩溃隐患。
- 修复喷气背包/鞘翅等玩家音效触发 `SubtitleOverlay` `ConcurrentModificationException` 崩溃：`SoundHandler`、`PlayerSound` 全面收敛到客户端主线程，`SoundManagerMainThreadMixin` 拦截非主线程 `play`/`playDelayed`/`queueTickingSound`/`stop`，`SoundEngineSubtitleGuardMixin` 兜底禁止非主线程刷新字幕。
- 事件总线按 `IModBusEvent` 与 `MOD_BUS` 实例身份归属过滤，修复双总线错挂与重复派发；`SimpleEventBus` 支持继承的 `@SubscribeEvent` 方法并同类去重，监听器非致命异常记录后继续派发。
- 修复网络载荷重复注册与跨端加载 `ClientPayloads` 崩溃、配置任务握手完成回调、配置同步包线程切换、菜单数据包边界与异常隔离、数据地图缓存替换/清理、断线/重进存档化学与标签绑定。
- 修复物品/流体事务嵌套上下文无限递归与回滚回调、DeferredRegister 注册原子性、自定义方块/物品能力查询与缓存失效。
- 补齐扩展生命周期触发点：方块实体 `onLoad`/`onChunkUnloaded`（`BlockEntityLifecycleMixin`）、实体 `onAddedToLevel`/`onRemovedFromLevel`（`PersistentEntitySectionManagerMixin` 与 `EntitySectionUnloadExtensionsMixin`），并去除非玩家无敌事件重复触发。
- 适配 Trinkets 实际 mod id `trinkets_updated`（兼容 `trinkets`）并将 `eu.pb4.trinkets.*` 隔离在独立内部实现类中，CC: Tweaked 调用做模组存在性防护。

### 验证

- 核心、Generators、Tools 三模块干净离线构建通过；`tools/validate_project.py --jars` 与 `tools/fetch-libs.py --check` 通过。
- 隔离专用服 + 隔离客户端（含 JEI 31.25、Trinkets Updated 与鞘翅支持）实测：服务端 0 配方/重载错误；粉碎机、基础粉碎工厂、基础能量立方方块实体创建及 NBT 读写正常；客户端同步 4152 条配方（原版 2042、Mekanism 系 2110），JEI 合成查找 1675 条含 `factory/basic/crushing`、`energy_cube/basic` 与 255 条粉碎配方；联机中执行 `/reload` 后配方检查再次全部通过；10 秒 8 线程跨线程音效压测无崩溃、无 `ConcurrentModificationException`、无 Mixin 应用失败。

## v1.1.0 — 2026-12-27

### 修复

- 修复 JEI 无法显示部分机器合成配方的问题：登录与 `/reload` 时同步 Mekanism 自定义配方序列化器。
- 修复 `DeferredHolder` 被传入 `ItemStack` / `ItemStackTemplate` 后导致物品编码失败的问题。
- 恢复桶与流体容器右键储罐/机器、炼药锅交互、激光束与闪电渲染、MekaSuit 第一人称手臂。
- 修复主世界锇、锡、铅、铀、氟石与盐矿脉不生成的问题。
- 修复 CC: Tweaked 方法注册、Trinkets 槽位与事务标记、JEI/EMI 流体标识及换算等兼容问题。
- 修复 JEI/EMI 配方页与 Mekanism GUI 切换时的生命周期时序问题。
- 加强客户端网络包校验：GUI 操作必须位于交互距离内且当前容器拥有目标机器，装备状态包只能修改发送者自身。
- 修复 QIO 合成传输包可触发巨量分配的问题，并增加槽位、来源、数量与尾部数据边界检查。
- 修复非法 TOML Unicode 转义导致配置加载失败，以及整数配置先窄化后校验的问题。
- 修复 `/reload` 后世界生成缓存不失效、热力发电机小数能量累积、涡轮转子同步和风力最小配置边界问题。

### 优化与工程化

- 核心、Generators、Tools 版本统一为 `1.1.0`，子模组要求核心 `>=1.1.0`。
- 三个发布 jar 均包含 `LICENSE`、上游 `LICENSE.upstream` 与 `NOTICE.md`。
- 文本资源统一 LF，保证 Windows/Linux 干净检出的 jar 字节一致。
- 集成依赖预取脚本升级为 SHA-256 校验，并保留并发安全、原子替换和损坏文件清理。
- 新增仓库、资源、语言、工作流、jar 内容与 SHA-256 清单自动校验。
- CI 增加 Gradle 缓存、超时、并发取消、Action 提交 SHA 固定和版本自动读取。
- 新增 tag 发布工作流：从 tag 干净构建三个模块并自动上传 GitHub Release 资产。
- 物品资源改用不可变 `ItemStackTemplate`，减少整栈组件复制；Trinkets 复用缓存槽位索引，降低 HUD、辐射与充能查询分配。
- 诊断日志增加启用状态守卫，正常游玩时不再重复查询能力或构造日志参数。

### 验证

- 核心、Generators、Tools 三模块离线构建通过。
- 本地构建与全新干净工作树构建的三个 jar SHA-256 完全一致，可复现构建验证通过。
- 11,000+ JSON/资源文件解析、语言键、工作流固定版本、jar 法律文件与制品校验通过。
- 发布资产包含三个 plain jar 与 `SHA256SUMS.txt`。
- 本轮修改的移植源码已同步回 `tools/rewrites.json` 与 Generators 补丁规则，并通过严格再生成对照。

### 已知限制

- 本项目为 AI 辅助的非官方移植，主要供作者与朋友游玩，未做完整生存流程的长时间人工测试。
- Trinket 饰品功能可用，但身上 3D 穿戴模型尚未渲染。
- 精炼荧石盔甲发光效果有所降级。
- 节日变体、QIO 每槽位/点亮模型、物品实体流体运动、CraftTweaker 与 Additions 模块未实现。
