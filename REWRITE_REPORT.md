# Mekanism Fabric 兼容层重写报告（2026-12-31）

## 1. 目标与结果

按交接文档 `.work/rewrite-contracts/RESUME_STATE.md` 完成全部 370 个 `compat/` 源码的全新重写与审计收口，解决：

1. 游戏内 / JEI 中 Mekanism 机器与机器方块配方缺失（尤其是专用服务端或重载后）。
2. 喷气背包与鞘翅同时飞行时音效与字幕并发导致的客户端崩溃（`SubtitleOverlay` `ConcurrentModificationException`）。

结果：

- 三模块（`mekanism`、`mekanism_generators`、`mekanism_tools`）干净离线构建全部通过，版本号 `1.1.0`。
- 整包严格签名核验通过：旧兼容层 519 个 `.class`（含嵌套非匿名类）在新核心 jar 中全部存在，父类、接口 `implements`、非 private 成员描述符、static/final、可见性等级与枚举常量顺序全部一致，**0 错误**，且脚本禁止回退读取旧 `build/classes`。
- 隔离专用服 + 隔离客户端运行时实测通过（未污染用户游戏目录测试）。
- 新 1.1.0 三 jar 已部署到 `D:/zm/mc/.minecraft/versions/26.3-Fabric/mods/`，旧 1.0.0 三 jar 已先备份后移出，无新旧共存。

## 2. 构建产物与 SHA-256

| 文件 | 大小 (bytes) | SHA-256 |
|---|---:|---|
| `mekanism-1.1.0.jar` | 16,764,747 | `cb182fa930bc24637593e51901c50de9413632879b3bbdd9868c5a41861b4859` |
| `mekanismgenerators-1.1.0.jar` | 1,831,888 | `0174eb3438ae52a0ccbf00a3a6b06664d13f49324fa15a3b9a59ce65cf208b0a` |
| `mekanismtools-1.1.0.jar` | 569,454 | `0914ef1ba6dcf22d1811672d5a2a9fb3f0388e628d516e73f6e370aff28085a6` |

备份位置：

- 用户游戏旧 1.0.0 三 jar：`.work/backup/mods-jars-backup/`
- 重写前预构建的 1.1.0 三 jar：`.work/backup/pre-rewrite-jars/`
- 原始 370 个 compat 源码备份：`.work/backup/compat-original/`（保留未删）

## 3. 根因与关键修复

### 3.1 JEI 机器配方缺失

- **26.3 机制变化**：原版 `ClientboundUpdateRecipesPacket` 在 26.3 仅下发 `itemSets`（`RecipePropertySet`）与切石机配方属性，不再下发完整 `RecipeHolder` 列表；JEI 31.25 的配方来源完全依赖 Fabric `fabric-recipe-api-v1` 的 `ClientRecipeSynchronizedEvent`（`Internal.setClientSyncedRecipes`）。
- **旧同步链路失效**：旧自定义 gzip JSON `RecipeSync` 与 `MekanismClient` 配方表更新链路在新网络/版本下不可靠，且删除 `RecipeSync.init()` 后 `RecipeSyncPayload.TYPE` 未注册，旧 `ClientPayloads` 无条件注册 receiver 会触发 Fabric `assertPayloadType` 启动崩溃（A2 已修复并做 `canSend` 过滤、切主线程）。
- **Fabric 同步集合默认空且需双端 opt-in**：Fabric `RecipeSyncImpl.SYNCED_SERIALIZERS` 默认为空，且服务端发送时会与客户端在配置阶段上报的支持序列化器集合求交。JEI 自身服务端只注册 `minecraft:*` 序列化器——若服务器不装 JEI，仅同步 `mekanism*` 会导致原版配方完全进不了客户端 JEI（第一轮隔离实测原版合成查找仅 98 条的原因）。
- **修复方案**：
  - `CompatBootstrap.syncRecipeSerializers()` 同步注册表中所有 `streamCodec() != null` 的配方序列化器（集合按引用去重，与 JEI 重复注册不冲突，逐项捕获 `RuntimeException`）。并在 `ServerLifecycleEvents.SYNC_DATA_PACK_CONTENTS` 默认阶段（早于 Fabric 的 `fabric:recipe_sync` 阶段）再次补扫，覆盖初始化较晚的模组。
  - 客户端在 `ClientConfigurationConnectionEvents.START` 再补扫一次，保证配置阶段 `SelectKnownPacks` 协商前客户端也已声明支持全部序列化器。
  - 新建 `ClientRecipeSyncBridge`：监听 `ClientRecipeSynchronizedEvent`，切到客户端主线程后用 `RegistrySetBuilder` + `RecipeMap.create` 构建 `RecipeMap` 并 post `RecipesReceivedEvent` 给 `MekanismClient`；JEI 直接消费同一同步流。`RecipeSyncNotifier` 保留为无操作兼容壳，删除旧 `RecipeSync.init()` 和 `ClientRecipesReceivedMixin`。

### 3.2 喷气背包 + 鞘翅音效并发崩溃

- **根因**：`PacketPlayerData` → `PlayerState.setJetpackState` 等路径可能在非主线程调用 `SoundHandler.startSound`（内部使用非线程安全 `Object2ObjectOpenHashMap`）并触发 `SoundManager.play` / `notifyListeners`，使 `SubtitleOverlay$Subtitle.playedAt` 在非渲染线程被修改，渲染线程迭代时抛出 `ConcurrentModificationException`（与用户日志栈吻合）。
- **三层防御**：
  1. `PlayerSound`（`tools/overrides` 与 `ported` 同步）字幕刷新强制 `mc.isSameThread()` 检查，`subtitleFrequency` 下限 20 tick，经 `SoundEngineInvoker` 调原版 `notifyListeners`。
  2. `SoundHandler` 所有声音 map 与播放/停止/清除入口统一经 `runOnMainThread` 收敛到客户端主线程（已在主线程则内联执行）。
  3. `SoundManagerMainThreadMixin` 拦截非主线程 `play`、`playDelayed`、`queueTickingSound`、`stop` 投递 `mc.execute`；`SoundEngineSubtitleGuardMixin` 兜底取消非主线程 `notifyListeners`。

### 3.3 兼容层分组重写要点

- **A1（capabilities/transfer/access/fluid/item 等，74/74）**：能力注册冻结与查询、方块/物品/实体能力缓存与失效、物品/流体/化学/能量事务与嵌套上下文（修复 `openNested` 无限递归与回滚回调）、`DeferredRegister` 原子注册与 `RegistryBuilder` 非 datapack `onBake`、流体物理 `LinkageError` 防护。
- **A2（network/datamaps/attachment，30/30）**：载荷类型幂等注册与 `canSend` 检查、配置任务 `completeTask` 正常结束握手、`ServerLifecycleHooks` 在 `SERVER_STARTING` 提前绑定 server 引用、菜单工厂 buffer 释放与 256KB 上限、数据地图客户端完整替换与断开清理、`AttachmentType` 脏标记、所有网络 receiver 显式切主线程。
- **A3（bus/events/fml 等，70/70）**：`SimpleEventBus` 双总线归属过滤（`IModBusEvent` + `MOD_BUS` identity）与继承注解方法支持、监听器异常隔离与限流日志、7 个事件补 `IModBusEvent`、`ServerEventBridge` 在 `TAGS_LOADED(!client)` 重绑 `ChemicalResource.EMPTY` 防止重进存档 NPE。
- **A4（config/hooks/inject/crafting/world 等，101/101）**：TOML 配置读写与同步、`CommonHooks`、`FakePlayer` 主线程校验、`BlockSnapshot`、`TicketController`（自定义 TicketType + 引用计数 + SavedData）、`RecipeMatcher`、`BiomeModifier`/`StructureModifier` codec（矿生沿用 Fabric 原生 `fabric/biome_modifier`）。
- **A5（client 模型/渲染/integration，94/94）**：护甲模型 `AddLayers` 仅注册一次、`ClientBootstrap` 总线分离与单次 `FMLClientSetupEvent`、OBJ/流体模型与 `ModelTypeRegistry` 直访注册表、`RecipeDisplayResultIdExtractor` 使用 `registry.identifier()`、Trinkets 真实 mod id `trinkets_updated || trinkets` 且 `eu.pb4.trinkets.*` 隔离于 `TrinketsCuriosImpl`（兼容已加载的 `trinkets-elytra-support`）。
- **主代理跨组集成**：
  - 修复 `EntityInvulnerabilityCheckEvent` 被 `LivingEntityEventsMixin` 与 `EntityInvulnerabilityMixin` 重复 post（删除前者对 `isInvulnerableTo` 的重复注入，保留后者 `Entity.isInvulnerableToBase` 覆盖玩家与生物）。
  - 补齐扩展生命周期触发：`BlockEntityLifecycleMixin`（`LevelChunk.addAndRegisterBlockEntity` TAIL、`registerAllBlockEntitiesAfterLevelLoad` TAIL 按实例去重调 `onLoad()`；`clearAllBlockEntities` HEAD 调 `onChunkUnloaded()`，覆盖服务端与客户端卸载路径）、`PersistentEntitySectionManagerMixin` `addEntity` RETURN 调 `onAddedToLevel()`、`EntitySectionUnloadExtensionsMixin`（`PersistentEntitySectionManager$Callback.onRemove` HEAD 按实例去重调 `onRemovedFromLevel()`），均已注册进 `mekanism.mixins.json` 并在客户端实测中应用无报错。

## 4. 验证详情

### 4.1 静态与构建验证

- 分组自检：`check-A1..A5` javac 均 0 error，`verify-strict.py` 均 0 error。
- 干净构建：三模块分别 `clean` 后串行 `build` 全部 `BUILD SUCCESSFUL`（核心编译仅有上游既有 JEI 弃用警告）。
- `python tools/validate_project.py --jars ...`（3 个 jar）通过：`version=1.1.0, modules=3, json_resources=11693, jars=3`。
- `python tools/fetch-libs.py --check`：9/9 compileOnly 依赖 SHA-256 校验通过。
- 整包签名校验：`.work/verify/verify_jar_signatures.py` 对最终 `mekanism-1.1.0.jar` 解压类检查 `519 old classes, 519 present, 0 errors`。

### 4.2 隔离运行时实测

脚本：`.work/verify/run_verification.py`；汇总 JSON：`.work/verify/verification-summary.json`（`PASS = True`）。

环境：

- 服务端：`.work/testserver`（端口 25565、RCON 25575），Java 25，Fabric API `0.170.0+26.3`（与客户端对齐），模组为 3 个新 1.1.0 jar + Trinkets `4.2.1+26.3`（JiJ 提供 `yumi_mc_core`）+ `trinkets-elytra-support`。
- 客户端：`.work/testclient/versions/26.3-Fabric`，JEI `31.25.0.136`、Trinkets Updated、`trinkets-elytra-support`、3 个新 1.1.0 jar，以及临时验证探针 `mek_verify_probe`（测试结束后已自动移出活动 `mods` 目录）。测试期间将客户端原有多余的 `create-fly` 移至 `.work/backup/verify-mods-backup/testclient-extras/`（服务端无此模组导致其 JEI Deploying 类别报空 `Ingredient`，属测试环境模组不一致干扰）。
- 测试结束后测试服与客户端均已停止（25565/25575 无监听）。

实测结果：

- 服务端启动 `Done (` 正常，配方/数据包/Mekanism 相关 `ERROR` 为 **0**；执行 `/reload` 正常（`Reloading!`），重载后服务端同样 0 相关错误。
- 通过 RCON `forceload` 后放置并 `data get block`：
  - `mekanism:crusher`（id `"mekanism:crusher"`）
  - `mekanism:basic_crushing_factory`（含工厂 3 槽进度缓存 NBT）
  - `mekanism:basic_energy_cube`
  三者方块实体均创建成功、NBT 序列化正常。
- 客户端成功进服（`Joined the game`），`ClientRecipeSyncBridge` 日志 `Applied 4152 synced recipes to Mekanism client recipe cache`。
- 探针检查（初始与 `/reload` 后两次结果完全一致，全部通过）：
  - Mekanism 客户端 `clientRecipes()` 总条数 `4152`，含 `factory/basic/crushing` 与 `energy_cube/basic`。
  - JEI 同步表总条数 `4152`（`minecraft` 原版 `2042` 条，`mekanism*` 命名空间 `2110` 条）；`mekanism:mek_data` 配方 `86` 条；`mekanism:crushing` 类型配方 `255` 条。
  - JEI `RecipeTypes.CRAFTING` 实际查找（对应按 R 查询）共 `1675` 条，`factory/basic/crushing` 命中 `1` 条、`energy_cube/basic` 命中 `1` 条。
- 音效并发压测：主线程播放喷气背包 `PlayerSound`（字幕周期 20 tick 刷新），同时 8 个守护线程在 10 秒内每 4ms 故意跨线程调用 `SoundManager.play`/`stop(ELYTRA_FLYING)` 和 `SoundHandler.startSound`/`clearPlayerSounds`：
  - 压测完整结束（`SOUND_STRESS_DONE`），工作线程捕获异常数 **0**。
  - 客户端全程无 `ConcurrentModificationException`、无 `MixinApplyError`/`InjectionError`、无 `NoSuchMethodError`/`NoSuchFieldError`/`AbstractMethodError`、无断开连接或崩溃。
- Trinkets（`trinkets_updated`）双端均确认加载，未出现 Trinkets 链接错误。

## 5. 已知非阻塞限制与未执行事项

- 保留少量兼容占位壳（`RecipeSync` 公开方法无副作用保留签名；`RecipeSyncNotifier` no-op），上游无订阅者的个别 NeoForge 死事件未额外强接；`RecipeDisplayResult` 的 `indexers()` 在 26.3 无公开搜索索引消费者，不影响常规配方与 JEI。
- Fabric `AttachmentType` 不支持自定义 `copyHandler` 回调，默认死亡复制行为对 Mekanism 辐射数据（预期死亡重置）符合现状。
- 未重发 GitHub Release，未修改远端 `v1.1.0` tag（`v1.1.0` 正式版仍指向原提交 `87aaf56`）。本次改动在本地仓库形成 checkpoint 提交，未执行 `git push`。
---

## 追加：`v1.1.1` 正式发布（2027-01-01）

- 应用户要求，三个模块显示名由 `Mekanism (Fabric Port)` / `Mekanism Generators (Fabric Port)` / `Mekanism Tools (Fabric Port)` 改为与官方一致的 `Mekanism` / `Mekanism Generators` / `Mekanism Tools`（模组 id `mekanism` / `mekanismgenerators` / `mekanismtools` 不变）。
- 版本统一升至 `1.1.1`，发布提交 `102642a67559165337bfc3e7df74e784dc4350b7`（tag `v1.1.1` 指向该提交）。
- GitHub Actions `release`（run `53079251029`）与 `build`（run `53079245448`）均 `success`。
- Release：https://github.com/QGuo-ovo/mekanism-fabric-26.3/releases/tag/v1.1.1 （非 draft、非 prerelease、Latest 已指向 v1.1.1）。4 个资产（3 jar + `SHA256SUMS.txt`）`state=uploaded`，下载后逐字节哈希与本地构建及 GitHub `digest` 完全一致，`sha256sum -c` 通过；jar 内 `fabric.mod.json` 版本为 `1.1.1`、显示名为新名称。
- 用户本地游戏 `mods/` 与工作区 `jar/` 已同步替换为 `1.1.1` 三 jar（旧 `1.1.0` 移入 `.work/backup/mods-jars-backup/1.1.0-local/`）。
