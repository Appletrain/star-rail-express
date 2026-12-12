# 第三阶段内容扩展与 CCA 兼容性验收

2026-12-12，SRE `5.0.0`（`00eb4ea`）、Core `2.1.2`（`89f0088`）本地工作树。分两批验证：A 为内容扩展，B 为组件同步统计。对外仍是同一主包和 `:dev`，未改协议、存档、身份可见性或模式实例。入口见[第三阶段交接](phase1-lifecycle-handoff.md#第三阶段)。

## 依赖盘点

在 `mods/star-rail-express` 下用 `ast-grep run -l java -k import_declaration --json=stream src/main/java/io/wifi/starrailexpress src/main/java/org/agmas/noellesroles` 采集导入。按源文件路径去重，分别筛选对侧包名，包含静态导入和子包。显式导入计数只描述文件范围。方法体内的全限定名需要另查，例如 `GameUtils` 的歌手清理。

| 来源 → 目标 | 迁移前 → 迁移后 | 迁移边界 |
| --- | ---: | --- |
| `io.wifi.starrailexpress` → `org.agmas.noellesroles` | 142 → 140 | 包括 API、引擎、界面、内容及 Mixin |
| 其中 `api/` | 13 → 11 | 已移除 `RoleSkill`、`SkillExecutionService` 的 `ModEffects`、`TimeStopEffect`、`SpellbreakerPlayerComponent`、`ModRoles`、`AbilityHandler` 依赖。保留 `CustomWinnerRole`、`EggRole`、`GameMode`、`PlushApi`、`RoleMethodDispatcher`、`SREAbstractInfoClass`、`SRERole`、`TouhouRole`、`impl/KnifeChargeableItem` 和两个回放辅助类，以保持类型、物品、显示与注册契约 |
| 其中 `game/` | 14 → 14 | `GameUtils` 和 `cca/SREGameWorldComponent` 的歌手引用是全限定名，移除不改变导入数。保留其他判胜、复活、物品、任务、模式及职业规则；Harpy 词条收尾已移出，但存活判定公开签名仍使用 `WorldModifierComponent` |
| `org.agmas.noellesroles` → `io.wifi.starrailexpress` | 683 → 683 | 内置内容调用框架，作为兼容范围单列 |

## A：歌手与词条收尾

[LifecycleGameTest.singerCleanupBaseline](../src/gametest/java/io/wifi/starrailexpress/game/LifecycleGameTest.java) 在歌手和普通听众的内存连接上分别统计 `ACTION_STOP_ALL`。两人在线、均参与清场时，停止再结算每人收到 6 个包，直接结算每人收到 4 个包。重复调用停止和结算不会额外发包。淡入期回滚时另测听众收到 1 个包。用例还核对歌手状态清空，听众未分配歌手组件。这些次数记录迁移前的重复通知，是否合并应另行评估。

| 时机 | 触发点 | 每人新增停止包 |
| --- | --- | ---: |
| 正常停止 | [GameUtils.stopGame](../src/main/java/io/wifi/starrailexpress/game/GameUtils.java) 写入状态前广播，[SREGameWorldComponent.setGameStatus](../src/main/java/io/wifi/starrailexpress/cca/SREGameWorldComponent.java) 切到 `STOPPING` 时再广播 | 2 |
| 进入结算 | `finalizeGame` 在 `OnGameEnd` 前广播，[歌手组件](../src/main/java/org/agmas/noellesroles/game/roles/innocence/singer/SingerPlayerComponent.java) 在该事件内再广播 | 2 |
| 清场 | `resetPlayerAfterGame` 经 `resetPlayer` 向未被排除的玩家单独发送 | 1 |
| 回到大厅 | 状态切到 `INACTIVE` 时广播。淡入期中止只走此项 | 1 |

`Noellesroles.onInitialize` 注册 `noellesroles:singer`，通过 [RoundCleanup](../src/main/java/io/wifi/starrailexpress/api/RoundCleanup.java) 接收 `BEFORE_STOP`、`STOPPING`、`BEFORE_SETTLEMENT`、`INACTIVE`，使用当前世界所属服务器广播。`onPlayerReset` 仅通知指定玩家。保留歌手自己的 `OnGameEnd`、死亡、离线、换世界监听。`Harpymodloader.onInitialize` 注册 `harpymodloader:modifiers`，只在 `FINISH_WORLD` 清空并同步世界词条。回调同步执行，异常仍交原调用方处理。

加上 `musicResetDistinguishesExcludedListeners` 和技能限制探针后，迁移前、仅迁移收尾后、再迁移技能后均为独立服 51/51。被排除玩家在单人重置时收到 0 个通知，直接结算只收到 3 个广播，未创建歌手槽位。无人在线时切换 `STOPPING`、`INACTIVE` 也通过。停止包数是协议观测，不是对扬声器听感的判定。

## 技能接口与调用方

| 当前责任 | 必须保留的行为 | 验证 |
| --- | --- | --- |
| [RoleSkill.blockForSpectator](../src/main/java/io/wifi/starrailexpress/api/RoleSkill.java) | 先检查冻结、禁用和时停豁免，再核对运行状态与观战权限。附身只豁免既有条件，松键仍能结束持续施放 | `skillEvents`、`failedCastsNeverSpendOrAnnounce` |
| [SkillExecutionService](../src/main/java/io/wifi/starrailexpress/api/SkillExecutionService.java) | 将纯限制判断与有副作用的破法者失败消耗分开。保留 `BEFORE` 前后的世界、职业、目标与资源复核，重复校验不能重复消耗。成功才发 `AFTER` | `staleSkillTargetCannotSpendCharge`、`targetedSkillChargesOnce`、`BuiltinSkillGameTest` |
| 旧技能与目标处理 | 已注册处理器 → 小镇做题家和模仿者的目标分支 → 职业钩子 → `AbilityHandler.executeFallback`。只有 `UNHANDLED` 可继续，`REJECTED` 与 `UNCONFIRMED` 到此结束。保留 4.x 兼容桥 | `onlyUnhandledMayDelegate`、`OnRoleSkillUseCompatTest`、双客户端图帕绑定 |
| Core 注入点 | `SkillTargetGuardServerMixin` 要求 `beginUse(ServerPlayer, UUID, int, Phase, boolean, boolean)` 和 `handlerWithTarget(ServerPlayer, UUID, boolean)`。`RoleBodyLockSkillMixin`、`SlothSkillLockMixin` 同样依赖 `beginUse`。`ReplayRoleSkillMixin` 包裹 `RoleSkill.useUnified` 内的 `Handler.use`，只记录成功按下 | 带 Core 的联合服与开发客户端都要实际加载 Mixin |

`AbilityHandler.registerExtensions` 在 `ModRoles.init()` 后注册 [SkillExtensions](../src/main/java/io/wifi/starrailexpress/api/SkillExtensions.java)。`blocksInput` 管冻结、禁用、时停，`blocksCast` 管安全时间，`consumeFailure` 只处理一次性失败。小镇做题家和模仿者按职业 ID 注册目标处理器；当前模仿者的专用处理返回 `UNHANDLED` 时照旧交给职业钩子。后备只调用 `executeFallback`，不会再进入旧入口的前置检查。松键仍优先于限制。

注册表按公共初始化顺序分发。同表重复 ID 抛 `IllegalArgumentException`；缺可选目标或后备则继续，缺必需内置注册由最后执行的 `SRE.onInitialize` 抛 `IllegalStateException`。保留 `RoleSkill.tryRegister` 返回 `false` 和 `registerLegacy` 抛错的差别。[SREGameModes](../src/main/java/io/wifi/starrailexpress/api/SREGameModes.java) 仍通过 `put` 覆盖同 ID，Core 的 `SREModeStartAdapter` 依赖注册表查询。规则和对象身份留到第四阶段。见 [API 使用约定](api.md#内容扩展--content-extensions)。

## B：CCA 同步对照

旧 `CCASyncSatMixin` 在 `ComponentKey.syncWith` 入口复制并取消整个方法。用 CCA 6.1.3 跑新增对照，旧实现通过 52/54：一次 4 字节发送被统计为 2 包、4 字节，缺必选通道立即断连。移除该类和清单项后，同步完全交还原生 CCA。增加统计故障测试后，6.1.1、6.1.3 独立服均为 55/55。

| 条件 | 原生行为 | [ComponentSyncGameTest](../src/gametest/java/io/wifi/starrailexpress/game/ComponentSyncGameTest.java) 实测 |
| --- | --- | --- |
| `shouldSyncWith` 拒绝 | 不分配、不编码、不发送 | 检查 1 次、写入 0 次，被拒连接 0 包 |
| `toComponentPacket` 返回 `null` | 已编码，不发送 | 写入 1 次、发送 0 次、释放 1 次，不断连 |
| 可发送 | 原生发送回调释放 | 指定接收者 1 包，组件 ID、必选位及 `1234abcd` 原样保留。统计开时总计、明细、接收者各 1 包 4 字节，关时均为 0。零字节有效包开时 1 包 0 字节。均释放 1 次 |
| 缺可选通道 | 不发送，不断连 | 组件 0 包、统计 0 包、释放 1 次，连接保持 |
| 缺必选通道 | `6.1.1` 直接断连，`6.1.3` 经 `MinecraftServer.tell` 排队 | 两版均在服务端线程断连 1 次，组件 0 包，释放 1 次。独立批次在调用返回时区分是否已断连，两刻后复查 |
| 明细统计抛错 | 不介入同步 | 故障计数器调用 1 次，原载荷仍发送 1 次、释放 1 次 |

探针使用真实 `ComponentKey.syncWith` 和世界 provider、固定字节 writer、内存连接及出站抓包，覆盖 SRE、Harpy 和联合服的 `habitrain_core:role_state_world`。测试为原缓冲区额外持有一个引用，验证 CCA 处理后从 2 回到 1，再释放测试引用。未替代实际组件 NBT 编码测试，也不把组件正文长度当作压缩后的线缆字节数。

[NetworkStatisticsMixin](../src/main/java/io/wifi/starrailexpress/mixin/network/NetworkStatisticsMixin.java) 仅在 `Connection.sendPacket(Packet, PacketSendListener, boolean)` 入口观察即将发送的组件，二参 `send` 跳过同一载荷。`require=0` 只用于此可选采集点，配置默认仍为 1。[NetworkStatistics](../src/main/java/io/wifi/starrailexpress/network/NetworkStatistics.java) 按原 `CCA_` 键读取 `ComponentUpdatePayload.buf().readableBytes()`，不编码、不修改游标、不持有缓冲区。异常和链接错误在统计边界隔离。对开发包及发行包执行 `javap -p -v`，发行包目标为 `class_2535.method_10764(Lnet/minecraft/class_2596;Lnet/minecraft/class_7648;Z)V`，与 1.21.1 intermediary 字节码一致。两包均无旧注入及测试入口。

## 剩余注入与回退

| 范围与目标版本 | 注入点与取舍 | 回归边界 |
| --- | --- | --- |
| CCA 6.1.1 / 6.1.3 初始化 | `CCAWatheBlockMixin` 在 `StaticComponentPluginBase.processInitializers` 的 `HEAD` 遇 Wathe 入口时会取消整批；保留原有 Wathe 屏蔽，混合入口应另测逐项过滤 | 本轮独立、联合服启动并取得对应组件；未构造 Wathe 混合入口 |
| CCA 6.1.1 / 6.1.3 实体 tick | `MixinServerWorldMixin`、`MixinClientWorldMixin` 用 MixinSquared 在实体和乘客回调 `HEAD` 按冻结状态取消；不接管 `syncWith` | 服务端技能限制与客户端启动；冻结时其他模组的 tick 仍需独立测试 |
| DataSync 0.10.2 | `CCAHttpBlocker` 在 `HttpUtil.postJsonRequest`、`postJson`、`makeJsonRequest` 的 `HEAD` 拦截 HTTP，非 CCA 发包链 | 保留原策略，不以组件同步测试推断 HTTP 行为 |
| Minecraft 1.21.1 | `EntitySectionStorageFastMixin.forEachAccessibleNonEmptySection` 替代部分空间查询，Lithium 环境跳过；实体碰撞、交互、输入、镜头与显示取消点未改 | `CollisionPerformanceOptimizationTest`、联合客户端启动；不代表所有条件分支和画面已人工验证 |

**A 独立回退**：按差异块一并撤回 `SRE` 对应必需检查、内容注册与 API 转发，恢复原调用位置。不要同时保留直接调用和监听器，也不要移除第二阶段技能结果与 `BEFORE` 后的复核。**B 独立回退**：若载荷类型或注入点改变，先停用组件统计和通用去重分支，保留 CCA 原生同步；不要恢复旧 `HEAD` 取消逻辑。未在当前脏工作树执行破坏性回退。
