# Star Rail Express 框架与架构四阶段交接

2026-12-12 · `star-rail-express` 5.0.0 · `main` 基线 `00eb4ea`

**第三阶段已复验，第四阶段已完成本地实现。** 七个内置模式按局创建实例，服务端按接收者发送职业视图 v2。SRE JUnit 134/134，CCA 6.1.1、6.1.3 独立服各 59/59，Core 联合服和再加奖池各 71/71。最新范围见[第四阶段](#第四阶段)，前三阶段保留历史记录。工作树尚未提交、推送或对外发布。

| 阶段与入口 | 主要工作 | 下游兼容风险 | 交接状态 |
| --- | --- | --- | --- |
| [第一阶段](#第一阶段) | 修复结算顺序、选角统计、启动回滚、跨存档残留 | 低至中 | [客户端连续换档](#客户端连续换档)、SRE 和 [Core 联调](#core-投票开局联调)服务端验证通过 |
| [第二阶段](#第二阶段) | 引入对局上下文，统一职业初始化和技能执行结果 | 中 | 四项收尾回归及[本机双客户端验收](#本机双客户端验收)通过，生产地图和跨机器实测留待发布前 |
| [第三阶段](#第三阶段) | 减少核心 API 对内置职业的反向依赖，缩小 Mixin 影响范围 | 中至高 | [内容扩展、原生同步、两版实测与回退](phase3-compatibility.md)已完成本地验收 |
| [第四阶段](#第四阶段) | 按接收者控制职业可见性，分离模式定义与实例，迁移同步协议 | 高 | [协议、恢复规则与迁移清单](phase4-visibility.md)已交付，发布前须统一端服版本 |

**下一步**　按[拆分提交与回退检查](#拆分提交与回退检查)、[第三阶段回退边界](phase3-compatibility.md#剩余注入与回退)和[第四阶段部署要求](phase4-visibility.md#兼容与回退)核对本地变更。发布前用同一 v2 组合复核生产地图、外部专服和附属 HUD，见[实测清单](#接手后的游戏内实测)。

## 第一阶段

**对局生命周期修复已落在本地工作树。** `00eb4ea` 仅标识修改前的提交。本阶段未提交、未推送，也未对外发布。工作树里另有客户端、音频、角色、资源和测试等改动，当前 JAR 包含构建时的整棵工作树。整理提交时按差异块核对，注意未跟踪的 `RoleAssignmentService.java`、测试文件、`src/gametest/`、`src/clienttest/` 和本文档，避免整仓暂存。

实施时先用契约测试复现结算和选角时序问题，再调整统计与清理顺序。随后把取消、异常、停服纳入启动任务和运行状态的清理路径，最后用本机 Maven 开发包验证下游调用点并执行工作区构建。以下记录为实际实现。

### 1. 结算先判胜负，再清角色状态

入口为 [GameUtils.finalizeGame / recordWinStats](../src/main/java/io/wifi/starrailexpress/game/GameUtils.java) 和 [SREGameRoundEndComponent](../src/main/java/io/wifi/starrailexpress/cca/SREGameRoundEndComponent.java)。

过去角色清理和人数归零会让部分胜负判定丢失依据。正常结算现在按以下顺序执行。

1. `OnGameEnd` 允许附属模组补充赢家。监听器需保留角色槽位、契约进度和人数，直到个人胜负计算结束。
2. `GameMode.recordWinStats` 判定个人结果。雇佣兵通过 `getNullable` 只读合约状态，人数和角色表仍可用。[黑白熊](../src/main/java/org/agmas/noellesroles/game/roles/neutral/monokuma/MonokumaRole.java)进入第三形态且存活时跟随最近的存活玩家所属阵营判胜。`WinStatus.NONE` 跳过默认胜负统计。
3. `RoleMethodDispatcher.onEndGame` 执行角色收尾，随后玩家数归零并调用 `GameMode.finalizeGame`。
4. `finalizeReplay` 完成回放，`MatchRecordService.recordFinishedMatch` 写入战绩，随后展示回放并清场。

统计完成后可用 `roundEnd.didWin(uuid)` 读取结果。下一局初始化或淡入回滚时，清空 `looseEndWinner` 并调用 `resetForNewGame()` 清除个人胜负和自定义赢家。服务端测试曾复现淡入期间最后一名玩家离开后仍保留上一局赢家，修复后再跑通过。

### 2. 自选和轮抽只统计最终角色

[GameMode](../src/main/java/io/wifi/starrailexpress/api/GameMode.java) 新增具体方法 `isRoleSelectionPending()`，默认返回 `false`。普通模式保持原统计策略。选角期间跳过默认参赛和胜负统计，回放仍按原时机初始化并记录 `GAME_START`，初始角色表留空。`OnGameStarted` 的触发时机不变，收到事件时选角可能仍在进行。

[自选](../src/main/java/io/wifi/starrailexpress/game/modes/SRERolePickGameMode.java) 和 [轮抽](../src/main/java/io/wifi/starrailexpress/game/modes/SRERoleRotationGameMode.java) 仅在本模式仍处于选角阶段且对局为 `ACTIVE` 时完成一次选择。过滤离线、跨世界及被排除的玩家，清除 `CUSTOM_PENDING`，分配修饰符后调用 [SREMurderGameMode.recordSelectedRoles](../src/main/java/io/wifi/starrailexpress/game/modes/SREMurderGameMode.java)。该方法先用 `updateReplayInitialRoles` 回填角色，再调用 `recordPlayerStats`。此处重新调用 `initializeReplay` 会丢失前面的事件。

### 3. 开局失败后可以重试

入口为 [GameUtils](../src/main/java/io/wifi/starrailexpress/game/GameUtils.java) 的 `startGame`、`tickResetQueue`、`trueStartGame`、`initializeGame` 和 `rollbackInitialization`。`startGame` 的时间参数单位为游戏刻。

| 失败位置 | 处理和观察点 |
| --- | --- |
| 地图加载 | [MapManager](../src/main/java/io/wifi/starrailexpress/game/MapManager.java) 先在临时 [AreasWorldComponent](../src/main/java/io/wifi/starrailexpress/cca/AreasWorldComponent.java) 中解析，成功后才更新原组件。加载返回失败时走取消路径。 |
| 地图重置 | `PendingStart`（第二阶段已并入 `GameSession`）跟踪[重置任务](../src/main/java/io/wifi/starrailexpress/game/ServerTaskInfoClasses.java)在完整复制、局部重置和延时确认之间的交接。启动任务被移除、取消或抛错时释放启动标记和强制名单，保留无关任务。异常继续向上传递。 |
| 启动确认 | 地图加载失败和重置取消仍带取消标记经过 `trueStartGame`，让 Core 的 `RETURN` 注入释放等待。确认成功进入 `STARTING`。淡入结束后复查最低人数，人数不足则退回 `INACTIVE`，跳过正常结算和 `OnGameEnd`。 |
| 初始化异常 | 恢复之前的对局模式和重置时间，清理淡入、人数、角色表与启动标记，尝试恢复已切换玩家的游戏模式。 |

[StartCommand](../src/main/java/io/wifi/starrailexpress/content/command/StartCommand.java) 在条件通过后才写入强制名单，[AutoStartComponent](../src/main/java/io/wifi/starrailexpress/cca/AutoStartComponent.java) 在失败后重置倒计时。三份 `starrailexpress/lang` 语言文件中，本阶段只涉及 `commands.sre.start`、`commands.sre.start.error.rejected` 和 `game.start_error.not_enough_players`。

**回滚范围限于开局控制状态。** 已复制的地形不会还原。外部回调产生的副作用、已发物品和已写入的统计也没有统一撤销机制。复现初始化后段异常时，额外核对背包和计数。

### 4. 同一 JVM 换档时释放旧服状态

- [SREEventRegister](../src/main/java/io/wifi/starrailexpress/register/SREEventRegister.java) 在 `SERVER_STOPPED` 清除当前服务器和对局引用、大厅标记、回放和看板、对话、黑暗时间及任务等运行状态。保留模式注册表、事件与附属模组注册的谓词。
- [ServerMapConfig](../src/main/java/io/wifi/starrailexpress/game/data/ServerMapConfig.java) 按存档根目录下 `train_vote_maps.json` 的规范化路径区分配置。换档时重载并清空候选地图，旧实例拒绝写入其他存档。
- [VoteManager](../src/main/java/io/wifi/starrailexpress/content/vote/VoteManager.java) 停服时丢弃投票和回调，不发包。[PlayerJoinUtils](../src/main/java/io/wifi/starrailexpress/PlayerJoinUtils.java) 清空待加入记录。[Scheduler](../src/main/java/io/wifi/starrailexpress/util/Scheduler.java) 取消 SRE 队列中的任务，保留 Wathe 继承关系和 `ScheduledTask` 接口。直接提交给 Wathe 的任务仍由其管理。
- `GameMode.resetServerState()` 在停服或初始化回滚时清理模式缓存。自选、轮抽、TNT、EvilWar 和 Gambler 已覆盖。附属模式覆写时应调用 `super.resetServerState()`，支持重复执行和无人在线的情况。

### 下游兼容检查点

本阶段只修改 SRE，保留原有公开方法签名、`GameStatus` 枚举、网络协议和版本号。两个新增的 `GameMode` 方法都有默认实现。扩展约定见 [开发者 API 文档](api.md) 中的 `OnGameEnd`、`GameMode` 和游戏流程章节。

| 下游 | 再次调整流程时需保留的行为 |
| --- | --- |
| `habitrain-core` 结算 | `MatchEventBridge` 在 `OnGameEnd` 补赢家，`SreMatchFinalizationMixin` 在 `GameMode.recordWinStats` 调用后读取结果。`LustFollowVictoryMixin` 依赖 `GameUtils.recordWinStats` 内的 `ServerLevel.players()` 调用。 |
| `habitrain-core` 启动 | `SRETrueStartGameMixin` 依赖 `startGame` 和 `trueStartGame` 的返回路径判断确认或释放开局锁。`SRERepairModeProtectMixin` 依赖 `initializeGame` 中第一次 `ServerPlayer.setGameMode` 调用。 |
| `habitrain-lottery` | `MatchDetailRecordMixinsTargetTest` 要求 `RoleMethodDispatcher.onEndGame` 早于 `recordFinishedMatch`。 |
| `xiaoyu`、`tulpa-addon` | 保留 `TraitorWinStatsMixin`、`TraitorWinCrownMixin` 使用的统计调用点。实测时一起核对 `DevilRole` 的胜负快照。 |

### 自动化验收与复跑

第一阶段的基线为 119 项 JUnit，第二阶段职业恢复验证时为 125 项。此前接入生命周期管理器时为 129 项，失败、错误、跳过均为 0。下表列出当时的 19 项定向测试。调用顺序和部分条件使用 ASM 检查字节码。

| 回归测试 | 项数 | 覆盖内容 |
| --- | ---: | --- |
| [RoundLifecycleContractTest](../src/test/java/io/wifi/starrailexpress/game/RoundLifecycleContractTest.java) | 5 | 结算顺序、两种选角模式、统计策略、取消确认入口、淡入后人数复查 |
| [GameStartRollbackTest](../src/test/java/io/wifi/starrailexpress/game/GameStartRollbackTest.java) | 6 | 非队首任务取消、阶段交接、异常释放、停服清理、旧任务及旧确认回调与同参数新局隔离 |
| [RoleAssignmentContractTest](../src/test/java/io/wifi/starrailexpress/api/RoleAssignmentContractTest.java) | 4 | 初始物品、能力、余额、职业和监听器调用顺序，雇佣兵槽位单次初始化，转职顺序与恢复不重放分配 |
| [ServerMapConfigTest](../src/test/java/io/wifi/starrailexpress/game/data/ServerMapConfigTest.java) | 1 | 临时目录切档、重开存档、候选地图清空 |
| [VoteManagerResetTest](../src/test/java/io/wifi/starrailexpress/content/vote/VoteManagerResetTest.java) | 1 | 停服丢弃投票，不回调、不发包 |
| [ClientVoteCacheTest](../src/test/java/io/wifi/starrailexpress/content/vote/client/ClientVoteCacheTest.java) | 1 | 未收到结束包时反复清理，已提交标记和选项下标一起释放 |
| [SchedulerTest](../src/test/java/io/wifi/starrailexpress/util/SchedulerTest.java) | 1 | 取消旧服任务，新任务保留延迟和取消行为 |

使用 JDK 21。在 `mods/star-rail-express/` 目录运行以下命令。离线构建要求依赖已缓存。依次运行定向 JUnit、完整构建及本机 Maven 发布、独立服务端 GameTest。JUnit 报告位于 `build/reports/tests/test/index.html`。

```bash
./gradlew test --tests '*RoundLifecycleContractTest' --tests '*GameStartRollbackTest' --tests '*RoleAssignmentContractTest' --tests '*ServerMapConfigTest' --tests '*VoteManagerResetTest' --tests '*ClientVoteCacheTest' --tests '*SchedulerTest' --no-daemon --offline --console=plain
./gradlew build publishToMavenLocal --no-daemon --offline --max-workers=1
./gradlew runServer -PlifecycleGameTest --no-daemon --offline --console=plain --max-workers=1
```

`-PlifecycleGameTest` 启用 [测试清单](../src/gametest/resources/fabric.mod.json) 中的五组 GameTest，测试服工作目录为 `build/lifecycle-world/`，报告在 `build/lifecycle-world/reports/lifecycle.xml`。测试依赖共享库的 Architectury 和 Forge Config API Port。测试入口为模拟连接声明 CCA 通道，设置测试服 MOTD，普通构建和发行包不包含该入口。损坏地图用例有意写入无效 JSON，日志中会出现 `Failed to load map: bad_probe`。离线环境也可能提示在线功能不可用。以 GameTest 汇总与 XML 为准。

此前 **24 项 SRE 独立 GameTest 全部通过**。涉及玩家在线状态和存活判定的用例使用带内存连接的 `ServerPlayer`。1.21.1 的 `makeMockServerPlayerInLevel()` 固定返回 `isCreative() == true` 和 `isSpectator() == false`，无法验证这两种状态的变化。

| 场景 | 项数 | 服务端已验证 |
| --- | ---: | --- |
| 开局和回滚 | 4 | 地图缺失与损坏、人数不足、完整复制与局部重置及延时确认任务取消、旧回调、淡入退服、初始化异常恢复玩家模式和计时器、重试 |
| 对局上下文 | 3 | 同参数重试时两条队列只撤销失败局新增任务、模式回调主动中止后恢复玩家、异世界误调用与重复初始化 |
| 生命周期管理器 | 5 | 重复停止与结束回调重入、回放异常不重复统计、结束和清场连续抛错、职业分配抛错后重开、双人自选及轮抽在分配期间重开同模式 |
| 结算和选角 | 3 | 雇佣兵合约达标与未达标、黑白熊跟随最近存活者并排除观战者、自选提交和轮抽超时后的重复提交、回放只记录一次开始、两种选角中止及普通模式对照 |
| 职业分配 | 2 | 初始物品、能力、余额、职业回调、`RoleData` 和监听器顺序，真实转职、静默换职、自动/手动槽位、统计与回放、下一局重分配 |
| 职业恢复 | 4 | 同职业复活、转职复活、同 UUID 断线再入服、世界职业 NBT 与显式槽位快照恢复 |
| 技能 | 3 | 旧回调、4.x 桥、前置否决、按下与持续及松开、切换模式、无效目标与余额不足、跨维度召回失败不扣款、有效目标只扣一次且冷却重试不重复发事件 |

独立测试直接构造重置任务和部分对局状态，未复制完整生产地图，未加载生产数据包和工作区下游模组。Core 注入行为见[联合测试](#core-投票开局联调)，SRE 客户端投票和地图同步另见[连续换档](#客户端连续换档)。

在 Appletrain 工作区根目录复跑跨模组验证。Windows 使用 `.\gradlew.bat` 和 `.\build-all.ps1`。

```bash
./build-all.sh --offline --console=plain --max-workers=1
python3 scripts/check-upgrade-hotspots.py
python3 scripts/verify-dist.py
jps -l
```

- 此前按顺序构建并发布 SRE、Core 到本机 Maven，再构建 `habitrain-lottery`，奖池 686 项测试全部通过，含 `MatchDetailRecordMixinsTargetTest` 6 项。`dist/` 对账 12 个匹配、3 个禁建跳过，不代表重新构建了全部下游。保留 `train-double-kghua` 的禁建依赖提示和原有的 `Bing-1.0.2.jar` 提示。
- 升级检查通过，保留 3 条已有提示。`train-double-kghua` 已声明依赖 SRE 5.x 但仍禁建，`fengliang` 和 `pifu-mod` 各有一份 Mixin 配置使用 `defaultRequire=0`。
- 上一次交接时碰撞性能测试曾测得 1.48 倍，低于 1.5 倍门槛。单 worker 重跑为 2.04 倍，未改阈值。
- 上次 WSL 全量构建用过仓库外的临时 `powershell` 包装脚本，已移除。复跑前确认 Windows 路径转换、Windows JDK 21 的 `JAVA_HOME` 和 Gradle 缓存可用，尤其是奖池测试通过 `USERPROFILE` 查找的 Gson 缓存。
- 已在本机 Maven 发布 `org.agmas:star_rail_express:5.0.0` 主包和 `:dev` 包。生命周期管理器接入后 `dist/star_rail_express-5.0.0.jar` 与本机 Maven 主包的 SHA-256 同为 `ef85e816158317230519499a36798892ddd45cbd588c637efff4585fc4566f45`。该值仅用于辨认本次工作树构建。

### 客户端连续换档

2026-12-12，SRE `00eb4ea` 工作树，Java 21、Minecraft 1.21.1。在 `mods/star-rail-express/` 使用有图形显示的环境运行：

```bash
./gradlew runClient -PlifecycleClientTest --no-daemon --offline --max-workers=1 --console=plain
```

仅显式传入该属性才加载 [WorldCycleTest](../src/clienttest/java/io/wifi/starrailexpress/client/WorldCycleTest.java)。测试在 `build/lifecycle-client/` 创建两个随机命名的独立超平坦存档，第三次重开第一个存档，不使用 `run/saves/`。开始时重置 `world-cycle.txt`；只有三轮退出后的断言全部通过，才在该目录写入 `PASS` 并退出。提前关窗不算通过。常规主包与 `:dev` 包不含测试入口。

**修复前**　A 档已投票但投票尚未结束时退出，B 档的 `VoteScreen` 读到 `hasVoted=true`，禁止改票时无法提交。`ClientVoteCache.clear()` 原来只清理活动标记、类型和选中下标。另一次测试在退回标题页后仍能查到 A 的地图；仅把重置排进 `DISCONNECT` 的 `client.execute` 也未通过。断线事件可能来自 Netty 线程，Minecraft 退出时会清空任务队列。

**修复与复验**　客户端在 `JOIN` 和失去连接后的首次 `START_CLIENT_TICK` 清理投票与客户端 `MapConfig`，不操作 `ServerMapConfig`。结束包和超时复用完整清理，暂停及计票增量保留选择。实机 A → B → A 每次都从投票界面点击并收到 1 票；前两次带未结束投票退出，没有旧回调，第三次暂停、恢复并正常结束，只回调一次。延时任务已取消，地图候选、回放名字和运行中看板动画均清空；B 无 A 的看板，重开 A 保留其已保存的看板。测试注册的扩展模式对象仍可按 ID 查到。

**覆盖边界**　这是 SRE 单客户端和本地集成服的自动化测试，不包含真实附属模组、Core 投票遮罩、外部多人连接或逐帧画面比对。回退时可单独撤回客户端缓存与连接监听改动，不涉及存档格式、网络协议或服务端回滚逻辑。

### Core 投票开局联调

2026-12-12，SRE `00eb4ea` 工作树与 `habitrain-core` `89f0088` 工作树的 `2.1.2` 开发包，JDK 21、Fabric Loader `0.19.3`、CCA `6.1.3`。在独立的 `build/lifecycle-core-world/` 中加载 Core 实际 Mixin，使用 `MapVoteLoadCoordinator.beginLoad` 进入投票选图后的加载流程，通过模拟玩家内存连接统计服务端发出的包。未走投票 UI、完整生产地图复制或客户端网络解码。

**修复前基线：19 项中 14 项通过、5 项失败**，GameTest 进程退出码 5，Gradle 退出码 1。原 SRE 11 项全部通过。下表是另外 8 项投票探针的原始结果。增加初始化后段异常和正常速结后，旧包为 14/21 通过。

| 场景 | 结果 | 观测 |
| --- | --- | --- |
| 地图缺失及损坏、确认前人数不足、三种重置任务取消（3 项） | 通过 | 每次中止包 1 个、确认包 0 个，加载状态与名单清空，锁回到 `LOBBY`。三种任务分别构造并取消，旧任务回调未接管新请求。 |
| 淡入中退服、手动停止、`beforeInitializeGame` 抛错（3 项） | 失败 | 每次均为 SRE `INACTIVE`、Core `LOBBY`，但 `isLoading=true`，`ForcedReadyJoinGate` 仍有 2 人，留在场内的玩家收到确认包 1 个、中止包 0 个。 |
| 回滚后新玩家加入（1 项） | 失败 | 淡入期间加入的对照连接收到进度包和确认包各 1 个；回滚后执行 `tickSecond` 再加入，仍收到各 1 个，`selectedMapId` 仍指向旧图。未据此判定真实客户端一定黑屏。 |
| 同一维度连续取消两次，第三次启动（1 项） | 失败 | 两次取消都能重试，但合计中止包 0 个，观测到的 `CLEANUP(false)` 也为 0。第三次进入 `ACTIVE/RUNNING`，推进测试时钟后收到 1 个正式转场包，正常结算释放锁。 |

**定位与验收条件**　`SRETrueStartGameMixin` 的 `trueStartGame` 返回点只确认已进入 `STARTING`。之后的回滚走 `GameUtils.finalizeGame`，不触发 `OnGameEnd`。Core 的 `MatchEventBridge.finalizeNativeRound` 释放了预约，但 `DELIVERED_ROUND_END` 按维度去重，直到 `OnGameStarted` 才清除；前一轮的标记可能跳过本轮未启动时的清理。`MapVoteLoadCoordinator.isSreLoading` 对 `startConfirmed` 直接返回真，未收到环境就绪时也不会自动释放。不能只在客户端添加超时，或只检查开局锁。

**修复**　Core 按服务器、局号和维度核对原生预约。收尾入口记录初始化是否真正完成，保留 `OnGameEnd` 信号至收尾结束。启动回滚逐局清除名单、加载、预加载与待扫描任务，各等待连接只收一次中止；回滚后加入不再收到旧图预取、进度或确认。正常速结只撤销未发送的转场，结算异常也不能当作启动中止。`OnGameStarted` 之后的回调仍可能抛错，不能只看曾到达 `ACTIVE` 或是否经过 Core tick。

**复跑**　在 `mods/star-rail-express` 按 [Core 联调说明](../../habitrain-core/verification/lifecycle/README.md) 刷新开发包，再运行：

```bash
./gradlew runServer -PlifecycleGameTest -Pcca_version=6.1.3 -I ../habitrain-core/verification/lifecycle/core.init.gradle --no-daemon --offline --max-workers=1 --console=plain
```

**前次验收**　Core 修复后先通过 22/22，再进入第二阶段。原 19 项全部保留，Core 新增初始化后段失败、首个 tick 前正常结束、结束事件前异常 3 项。第二阶段先补 5 项职业测试、3 项对局上下文测试，再补 5 项生命周期回归，当时联合 **35/35 通过，无跳过**。在 `build/lifecycle-core-world/reports/core-lifecycle.xml` 核对 `lifecyclegametest.*` 20 项、`rolerecoverygametest.*` 4 项、`corevoteprobe.*` 11 项。仅跑 SRE 默认套件不会加载 Core。

Core 四组 JVM 报告共 2,048 项，2,043 通过，场景基准与视频测试 5 项跳过，无失败或错误。联调读取 `habitrain_core-2.1.2-dev.jar`，SHA-256 从 `28b70e35c726434556eee6cc49aff492d1c09f2474456b073f63b9b137da0c4d` 更新为 `9e8373e88965dd5f9951a88ae721348898b38336537d1cde246a1a6b01285eb0`。测试源码和初始化脚本在 Core 的 `verification/lifecycle/`，不随成品发布。

### 接手后的游戏内实测

以下清单用于真实客户端和下游联调，模拟玩家覆盖的子场景仍保留供对照。建议用测试存档，记录每轮的模式、参赛名单、统计前后值、回放和服务端日志。

- [x] **单客户端开局取消**。Core 九轮测试覆盖地图缺失和损坏、完整复制、局部重置、延时确认取消、名单人数不足、淡入停止、初始化异常及正常开局结算。前八轮能再次投票，最后一轮正常转场。见 [Core 客户端复跑说明](../../habitrain-core/verification/lifecycle/README.md#客户端投票和重试)。外部多人和生产地图另验。
- [x] **人数不足和异常**。双客户端按最低两人开局，访客在淡入期实际断开，退回 `INACTIVE`，无结算与旧赢家。初始化抛错后的模式、计时器、角色表与重试另由独立服和 Core 用例覆盖。
- [x] **SRE 单客户端连续换档**。[A → B → A](#客户端连续换档) 已验证地图、投票、延时任务、回放看板与测试扩展模式。实际附属模式仍需随对应模组联调。
- [x] **个人结算**。双端核对雇佣兵、黑白熊、倒戈者和小恶魔，逐局比较服务端结果、统计、回放和两端解码的胜负。补赢家、普通模式和最近存活者的多目标对照另由 GameTest 覆盖。
- [x] **选角**。自选与轮抽分别在访客断开后中止，重连后核对参赛和胜负。自选提交、轮抽超时后再重复提交，核对最终角色、参赛次数和回放开始事件。
- [ ] **发布前实测**。在完整生产地图和数据包上用外部专服与多台客户端补跑，检查地图复制、自动开局、双方实际选角界面、结算画面与音频。保留参赛名单和各视角截图。当前环境没有提供生产存档，音频设备不可用。

## 第二阶段

**目标是明确一局数据归谁管理、一次分配初始化几次、一次技能何时算成功。** 第一阶段为具体失败路径补了清理逻辑，对局状态仍分散在静态字段、世界组件和模式单例中。本阶段先在内部统一这些行为，保留现有公开入口。

### 1. 先记录现有行为，再引入对局上下文

[GameUtils](../src/main/java/io/wifi/starrailexpress/game/GameUtils.java) 保留公开入口、事件和下游注入点。[GameLifecycleManager](../src/main/java/io/wifi/starrailexpress/game/GameLifecycleManager.java) 管理当前唯一的 [GameSession](../src/main/java/io/wifi/starrailexpress/game/GameSession.java)，从准备、确认、初始化、选角直至结算清场结束或取消。每局使用新对象及所属 `ServerLevel`，不按维度 ID、模式和时长判断是否为同一局。保留 Core 的单局约束、公开字段和 `GameStatus`。

**开局回滚**　测试模式在初始化中分别向 `serverTaskQueue` 队首和 `serverAsynTaskLists` 添加任务，随后抛错并立即用同样参数重开。独立服原本 16/17 通过，唯一失败项记录到 `async:1` 和 `queue:1` 在第二局执行。带 Core 的独立探针也在第二局 `ACTIVE` 时观测到两条旧回调。原来的取消路径只跟踪地图重置任务。

进入同步初始化时按对象身份记录两队列原有任务。失败或模式主动中止时取消并移除新增任务，保留预存的手工任务，恢复原玩家模式；成功后释放任务与玩家快照。跨世界、递归和重复初始化不能再消费同一请求。`LifecycleGameTest` 固化了这三组场景，另用临时探针验证了真实服务端 tick。临时探针不计入常规套件。

**结算重入**　新增两条独立服回归时，原实现 19/21 通过。重复停止并在 `OnGameEnd` 中调用停止和结算，观测到模式停止、结束事件、统计、模式收尾分别执行 3、2、2、2 次。另一个用例中，`showReplay` 抛错后世界未清理，再次结算导致统计执行两次。Core 自身有同维度保护，不能用联合测试代替独立服复现。

| 内部阶段 | 进入和成功出口 | 取消或异常出口 |
| --- | --- | --- |
| `PREPARING` | 接受启动，按对象身份交接整图、局部重置与确认任务，确认后进入 `STARTING` | 地图或任务失败走原取消确认钩子，取消任务并释放名单 |
| `STARTING` → `INITIALIZING` | 所属世界淡入结束，复查人数；所有启动回调返回后进入 `SELECTING` 或 `ACTIVE` | 中止或异常回滚，不发 `OnGameEnd`；外部已写 `ACTIVE` 不代表初始化已提交 |
| `SELECTING` | 对外仍为 `ACTIVE`。自选和轮抽独占一次提交；职业与词条分配完成后转 `ACTIVE`，再回填原回放并记参赛 | 中止不计默认参赛和胜负。分配监听器结束并重开同模式时，旧提交返回后不再继续。分配抛错时只结束仍归自己所有的局 |
| `ACTIVE` → `STOPPING` | `stopGame` 只发起一次淡出。正式局和选角局也可以直接 `finalizeGame` | 其他世界、重复停止与结算中重入均跳过。没有内存上下文的外部活动局进入停止或结算时补建会话 |
| `SETTLING` → `CLEANING` | 仍按第一阶段顺序执行结算，清场结束才释放会话 | 结算异常不补发后续统计、回放或战绩。继续尝试清场并传回首个异常，后续错误保留为 suppressed；不回滚已经写入的结果 |

| 状态 | 写入和读取 | 清理时机 |
| --- | --- | --- |
| 强制名单 | `setForcedReadyPlayers` 复制到 `nextForcedReadyPlayers`，`beginStart` 将其交给 `GameSession`。`getStartingPlayers` 在确认和淡入结束时重新过滤在线玩家、排除谓词和参与开关 | 初始化取得名单后清空，取消、回滚和停服也释放 |
| 开局标记与任务 | `isStartingGame`、`isGameStarted` 为兼容标记。`GameSession` 保存世界、模式、时长、重置任务、内部阶段与回滚快照。`tickServerTasks` 先运行重置队列再处理并行队列 | 启动回调全部返回后才进入选角或正式局。取消、回滚、结算清场结束或停服释放上下文 |
| 参赛者、人数和职业 | `GameSession` 保存所属世界实际参赛 UUID 的不可变集合，选角提交后用最终名单替换。[SREGameWorldComponent](../src/main/java/io/wifi/starrailexpress/cca/SREGameWorldComponent.java) 保存公开状态、模式、人数并委托职业组件维护映射。外部活动局没有启动快照时以职业映射为准 | 正常结算在判胜后清场，初始化失败时恢复旧模式和计时器并清空本局人数与职业 |
| 自选和轮抽 | 模式实例保存候选、倒计时和选择。`isRoleSelectionPending()` 控制默认统计 | 模式完成或中止后释放选择状态。`resetServerState()` 负责模式收尾、回滚和停服时清缓存 |
| 个人结果 | `SREGameRoundEndComponent` 保存胜负与自定义赢家，世界组件另存 `looseEndWinner`。模式和附属补判完成后，`RoundSettlementService` 从最终行生成不可变个人结果。统计、成长、回放与战绩读取同一结果 | 个人结果保留至下一次初始化。淡入中止和初始化异常也清除旧赢家 |
| 回放和统计 | `afterInitializeGame` 建立回放。选角完成后 `recordSelectedRoles` 回填角色并计参赛。结算时完成回放并写战绩 | 停服丢弃运行时回放，已写统计和战绩不会自动回滚 |

**延时任务**　`ServerTaskInfo` 构造时捕获本局任务归属，SRE `Scheduler.schedule` 跟踪返回的任务句柄。取消和回滚会撤销本局工作，正常结算在 `OnGameEnd` 前关闭活动任务。结算和清场期间创建的赛后任务仍可在大厅执行，下一次准备或停服会取消剩余任务。保留开局前已有的手工任务。回调内排入并行列表的新任务从下一次遍历开始执行。直接提交给 Wathe、第三方线程池的任务以及已经发出的物品和写入的统计不在回滚范围内。

**个人结算**　[RoundSettlementService](../src/main/java/io/wifi/starrailexpress/game/RoundSettlementService.java) 在 `OnGameEnd` 后建立。`GameMode.recordWinStats` 可调用一次默认判定，保留 `GameUtils.recordWinStats` 的下游注入点。等待模式及补赢家逻辑返回，再 `commit` 并清理职业。单独调用原统计 API 仍即时记账。未统计模式保留有结算行的参赛者胜负，普通旁观者无值，选角中止及 `WinStatus.NONE` 的结果为空。回放 `GameReplayData.playerResults` 使用 UUID → 布尔值，旧回放缺字段按空表读取。战绩 `MatchPlayer.won` 缺失时为 `null`，不能推断为失败。

**边界**　保留单局约束。地图配置与投票属于服务器，模式定义和事件注册属于模组。选角校验约束服务端回调，旧网络协议未增加局号。没有引入多世界并行开局或新的跨连接存储。

### 2. 统一职业初始化

[ModdedRoleAssigned](../src/main/java/org/agmas/harpymodloader/events/ModdedRoleAssigned.java) 已通过 [RoleAssignmentService](../src/main/java/org/agmas/noellesroles/init/RoleAssignmentService.java) 统一分配。调用方先写入新职业映射，再触发一次分配事件。

1. 发初始物品，初始化一次通用能力，写入初始冷却与余额。
2. [RoleMethodDispatcher.onInit](../src/main/java/io/wifi/starrailexpress/api/RoleMethodDispatcher.java) 依次调用职业 `onInit`、`RoleData` 和启用自动重置的职业槽位或组件。通用能力即使也被登记为职业组件，仍只初始化一次。
3. 调用事件监听器。[ModRolesInitialEventRegister](../src/main/java/org/agmas/noellesroles/init/ModRolesInitialEventRegister.java) 保留特殊阈值、同步和手动管理的组件。移除了雇佣兵等已由分发器初始化的重复调用，通用默认值不会再覆盖职业刚写入的充能和冷却。

**本轮验证**　按入口区分有效分配和状态恢复，不在事件层按 UUID 或相同职业去重。主动重复触发事件仍会重新发物品，调试重放命令未改动。

| 入口 | 已验证的服务端行为 |
| --- | --- |
| 模式首次分配、转职与下一局 | 普通模式连续两局可给同一玩家分配同一职业。`RoleUtils.changeRole` 先移除旧职业再写新映射、触发分配，旧自动槽位被清理，`setAutoReset(false)` 槽位在转职期间保留。覆盖可选清物品、回放、参赛统计及 `noEventCall`。 |
| 同职业与转职复活 | `GameUtils.revivePlayer` 恢复冒险模式，保留原 `RoleData`、物品、余额、冷却和充能。另经 `UseEntityCallback` 驱动 `RevivalSelectionHandler`，验证转职后只分配一次、只消耗一次复活、保留该机制的余额规则。 |
| 同 UUID 换实体 | 调用断开连接处理后用另一实体入服。仍能查询到世界职业映射，非大厅 `ACTIVE` 局按现有规则旁观并清包；检查物品生成和分配事件次数均未增加。新实体的通用余额、能力和运行时职业数据不从磁盘恢复，没有新增跨连接持久化。 |
| 职业映射与快照 | 清空再读回 `SRERoleWorldComponent` 的 NBT 仅恢复职业映射，不分配槽位。另显式调用 `restoreServerSnapshot` 恢复雇佣兵非默认合约进度和冷却，未改写已有余额和通用能力。这不是整服重启或连续换档验证。 |
| 职业默认值与临时职业 | 移除注册器、`RicesRoleRhapsody` 和亡灵领主监听器对自动槽位的重复初始化。验证雇佣兵和拳击手的初始化次数、巫毒初始冷却、余额和充能。傀儡师调用 `returnToBody(false)` 后保留本体进度，临时拳击手只清理一次。 |

### 3. 统一技能执行结果

[RoleSkill.beginUse](../src/main/java/io/wifi/starrailexpress/api/RoleSkill.java) 的旧分支已根据执行结果决定是否发送 `AFTER`。服务端曾复现冷却期间返回成功，现已补入回归。新技能沿用 `Definition`。内置保安、幻音师和愚者已改用 `registerLegacy(role, Handler)` 返回实际结果。[AbilityHandler](../src/main/java/org/agmas/noellesroles/AbilityHandler.java) 保留原有 `void` 入口，新增 `tryHandle` 和 `tryHandleWithTarget`。召回者传送仅在实际成功后扣款并进入冷却。

**兼容变化**　旧 `register` / `tryRegister` 的 `Consumer` 回调仍执行一次。因为无法确认结果，`beginUse` 返回 `false`，不发 `AFTER`，也不继续回退。调用方不得据此重试。依赖成功通知的附属模组应改用 `registerLegacy` 并显式返回结果。工作区内仍有禁建的 `train-double-kghua` 中的 `VengeanceAgent` 需要单独迁移。见 [API 文档](api.md)。

**结果与路由**　[SkillExecutionService](../src/main/java/io/wifi/starrailexpress/api/SkillExecutionService.java) 只将 `SUCCESS` 映射为 `true`，只让 `UNHANDLED` 继续路由。冷却、无效目标、限制、资源不足分别返回 `COOLDOWN`、`INVALID_TARGET`、`BLOCKED`、`INSUFFICIENT_RESOURCES`。已注册布尔处理器返回 `false` 为 `REJECTED`，旧 `Consumer` 为 `UNCONFIRMED`。`RELEASED` 只停止持续施放，即使此时被冻结也能松键。`BEFORE` 通过后复核世界、角色、技能状态和显式目标。按下和持续按定义处理冷却、充能与播报，切换模式保留原豁免。

**未迁移和兼容边界**　旧 `SRERole.onAbilityUse` 的 `false` 仍表示未处理。需要明确拒绝时覆盖 `onAbilityUseResult`。保留 [4.x 事件桥](../src/main/java/org/agmas/noellesroles/events/OnRoleSkillUse.java) 和 Core 的 `beginUse`、`useUnified`、`handlerWithTarget` 注入点。检查了 73 个内置技能定义，调整 19 个处理器的成功判定，包括延迟者和占卜师先验证再扣款。`super_loose_end_ability` 按所选子技能启动冷却确认，外部无冷却子技能仍无法确认。`trapper_ability` 以开始蓄力为成功，`pelican_release` 保留离线分支。`attendant_light`、`sea_king_aoe`、`cleaner_cleanup`、`marisa_magic` 和 `spellbreaker_silence` 按完成范围施放判定，允许零命中。上述审查数量不表示所有技能都已逐一联机实测。

**验收与回退**

- [x] 服务端回归：旧重置与延时确认回调不能接管同参数新局；初始化异常后立即重试，两条队列的旧任务均不执行，新任务和预存任务各执行一次。Core 联调和奖池结算注入测试通过。
- [x] 服务端回归：双人自选、轮抽提交时重开同一模式，旧回调不污染新局。重复停止和结束事件重入后停止、通知、统计、模式收尾各一次；展示回放抛错不重复统计，结束事件与清场连续抛错保留原异常并回到 `INACTIVE`。
- [x] 已覆盖的服务端回归中，雇佣兵、拳击手和赌徒每次有效分配只初始化一次。赌徒模式首抽保留监听器设置的计时。转职按槽位所有权移除旧状态，重连和恢复不重复发放奖励，冷却与充能遵循已有持久化规则。
- [x] 服务端回归：`skillEvents` 及 `targetedSkillChargesOnce` 覆盖 `BEFORE` 拒绝、冷却、目标失效和余额不足。有效目标下余额 99 被拒绝，余额 200 时成功扣 100，冷却重试不重复扣款，5.0 与 4.x 各收到一次成功通知。[OnRoleSkillUseCompatTest](../src/test/java/org/agmas/noellesroles/events/OnRoleSkillUseCompatTest.java) 通过。未覆盖所有附属处理器。
- [x] 三批按文件、验证入口和回退范围分别交接。上文列出状态归属、初始化顺序和未迁移处理器。工作树尚未拆分为 Git 提交，未执行整批回滚。

### 本轮验证和交接

2026-12-12，SRE `main` 基线 `00eb4ea`，Core 基线 `89f0088`。以下记录对应含第一、二阶段实现和第三阶段准备工作的未提交工作树。复跑命令均在 `mods/star-rail-express` 执行。

| 本轮验证 | 结果 | 证据 |
| --- | --- | --- |
| SRE JUnit | 131/131，失败、错误、跳过均为 0 | `build/test-results/test/TEST-*.xml`，包括 `RoleAssignmentContractTest` 6 项、`RoundLifecycleContractTest` 5 项和旧桥 `OnRoleSkillUseCompatTest` 2 项 |
| SRE 独立服 | 49/49 | `build/lifecycle-world/reports/lifecycle.xml`，生命周期 25 项、初始化 6 项、职业恢复 6 项、内置技能 10 项、结果路由 2 项 |
| SRE + Core 联合服 | 61/61 | `build/lifecycle-core-world/reports/core-lifecycle.xml`，相同的 49 项加 `CoreVoteProbe` 12 项，Core 开发包版本 `2.1.2` |
| SRE + Core + 奖池联合服 | 61/61 | `build/lifecycle-lottery-world/reports/lottery-lifecycle.xml`，同一套用例，`patchedWinnersDriveStats` 额外检查奖池 `1.2.1` 实际写入与读取 |
| SRE 客户端换档 | `PASS` | `build/lifecycle-client/world-cycle.txt`，三次访问依次为 A、B、A。测试环境未连接在线服务，音频设备不可用 |
| SRE + Core 客户端 | `PASS` | `build/lifecycle-core-client/vote-cycle.txt` 和同目录 `logs/latest.log`，八次 `ABORTED` 后一次 `SUCCESS DONE`，使用单客户端和集成服 |
| [本机双客户端](#本机双客户端验收) | 房主和访客均 `PASS` | `build/lifecycle-pair/pair.txt` 和本次 `guest_*/pair.txt`。四次断开重连，五局双方胜负与统计、回放、奖池记录一致 |

12 月 12 日 19:35 复核时，两份联合服报告由 59 项增至 60 项。新增的 `voteResolvedMapAbortsOnce` 从实际选图入口验证未决票取消、读图失败、移交和取消重置的中止包次数。Core 四组 JVM 报告更新为 2049 项，其中 5 项跳过，0 失败和错误。此时 Core `:dev` 的 SHA-256 为 `8e62d5f5dfc6f02549c60c3f8714005855d72778a12606f1d40748a1f87b4f81`。下文工作区构建数字对应此前的批次。

第二阶段收尾时独立服 48 项、两组联合服各 60 项。20:21 完成第三阶段 `singerCleanupBaseline` 的三组复跑，各增加 1 项，均无失败、错误或跳过。JUnit 使用本地 Gradle 构建缓存。

已刷新本机 Maven。`dist/` 主包与 Maven 主包的 SHA-256 同为 `54e3d30c6f158dead25551bd9b96a4002a768ec9244227f52a812d4abb69d7ee`。开发包与 Maven `:dev` 同为 `b46902591e74acfed6e2393c0442cc1cabcd10e47f8a83df6e69781a25bee35d`。两包均不含客户端或服务端测试入口。哈希对应整棵未提交工作树，包含其他已有改动。

**跨模组验证**　工作区 `build-all.sh` 按 L1 到 L4 完成 12 个启用模组的离线构建。Core 的四组 JVM 报告合计 2048 项，跳过 5 项。奖池 686 项全部通过，小鱼 83 项跳过 1 项。`train-double-kghua`、`cheese-role-pack`、`bing` 依清单禁建。`verify-dist.py` 匹配 12 项，保留禁建依赖提示和原有的 `Bing-1.0.2.jar` 提示。升级热点检查通过，仍有前述 3 条提示。

本次 WSL 验证用仓库外的临时 Gradle 初始化脚本，将 `xiaoyu` 的 SRE 与 Core 依赖、`pifu-mod` 的奖池依赖指向本次 `dist/`，并把两项产物收集到 `dist/`。通过临时 PowerShell 路径转换运行 `pifu-mod` 的六个原有校验，使用 Windows JDK 21 和本机 Gradle 缓存。临时脚本已移除，下游仓库的依赖声明保持原样。复跑时需确认两个模组 `libs/` 中的包与当前构建匹配，或另行指定本轮产物。

**性能用例波动**　工作区构建通过后，另一次 SRE 复跑与下游构建重叠，40 人区域碰撞基准测得 1.14 倍，低于 1.5 倍门槛。待其他构建退出再串行运行，测得 1.55 倍，完整单测与独立服通过。未修改基准或阈值。

| 交付批次 | 代码与回归入口 | 独立回退范围 |
| --- | --- | --- |
| 1. 对局与结算 | `GameSession`、`GameLifecycleManager`、`GameUtils`、`ServerTaskInfoClasses`、`Scheduler`、两种选角模式、`RoundSettlementService`、回放与战绩模型。运行 `GameStartRollbackTest`、`RoundLifecycleContractTest`、`LifecycleGameTest` | 调度异常先核对任务归属与赛后任务清理。结算需一起恢复判定、记账、回放与战绩读写，保留第一阶段先判胜再清理、选角中止不统计及开局回滚。不得同时启用即时和延后记账。 |
| 2. 职业分配 | `ModdedRoleAssigned`、`RoleAssignmentService`、`RoleMethodDispatcher`、职业监听器和傀儡师。运行 `RoleAssignmentContractTest`、`RoleRecoveryGameTest` | 仅恢复受影响职业的手动处理，核对其自动重置设置。物品、能力和槽位各保留一个初始化入口。不要重放整次分配以修补重连。 |
| 3. 技能执行 | `RoleSkill`、`SkillExecutionService`、`SRERole`、`AbilityHandler` 及内置注册与组件。运行 `OnRoleSkillUseCompatTest`、`SkillExecutionGameTest`、`BuiltinSkillGameTest` | 只替换受影响的注册和组件方法。自管资源的旧实现接 `registerLegacy`，只有 `void` 时保留 `UNCONFIRMED`。测试职业已验证移除、改注册、恢复职业钩子后成功事件一次。不要恢复无条件发 `AFTER` 的旧行为。 |

### 拆分提交与回退检查

以下是两个仓库的审阅顺序，不是已提交的历史。先分别运行 `git status --short -uall`、`git diff --stat` 和 `git diff --cached --stat`。已跟踪文件按差异块挑选，未跟踪文件逐个核对；不要使用整仓暂存。各批都要包含所依赖的新类、资源与测试。没有在隔离副本上跑过的逆向变更不能记作已验证回退。

| 仓库与顺序 | 一起审阅 | 需要拆开的内容与验证 |
| --- | --- | --- |
| SRE 1：开局、结算和换档 | 上表第 1 批，另含 `GameMode`、`StartCommand`、`AutoStartComponent`、地图与投票、`SREEventRegister`、`PlayerJoinUtils` 和客户端清理 | 只选开局相关翻译和投票清理。`SREClientEvents` 的 Jeb 显示、皮肤与音频不是本批。跑回滚、结算、换档与队列用例。 |
| SRE 2：分配和恢复 | 上表第 2 批，另含 `OnGamePlayerRolesConfirm`、`ModifierAssigned`、普通和特殊模式的会话守卫、赌徒首抽 | `RoleMethodDispatcher` 只取初始化与清理部分。`SREMurderGameMode` 的选角记账属于第 1 批。跑分配、重开和恢复用例。 |
| SRE 3：技能结果 | 上表第 3 批，含 `RoleMethodDispatcher` 的结果路由、`ModPacketsReciever` 的疯杀入口和 `ModRoles` 中布尔处理器注册 | 不并入无关按键、扫描任务、声音或显示改动。跑旧桥与内置技能用例，核对 Core 注入点。 |
| SRE 4：联合验证与文档 | `build.gradle` 的测试开关、`src/gametest/`、`src/clienttest/`、`src/multiplayer/` 及两份文档 | 跨前三批的测试入口在依赖齐备后一起启用。确认发行包、开发包均不含测试入口。 |
| Core 1：服务端预约和中止 | `SingleMatchGate`、`MatchEventBridge`、`MapVoteLoadCoordinator`、`ModeMapVoteOrchestrator` 和对应 `ApiRuntimeRegressionTest` | 保留正常结算与失败中止的区别；联合服 12 个投票探针全部通过。 |
| Core 2：客户端和联调工具 | `ClientLifecycleHandler`、`NetworkReceiverRegistrar`、`VoteLaunchOverlayState`、`VoteLaunchTransitionScreen` 的中止清理，`SceneAmbientLifecycleTest`、`verification/lifecycle/` | 不混入票面美术、开局 HUD、结算音频或生成缓存。逐块核对界面代码依赖，复跑九轮投票。 |

按 SRE → Core → 奖池刷新开发包，确认每批独立可编译后再提交。回退时先撤依赖方，再撤提供方；第 4 批测试若依赖待撤接口，先退对应测试入口。保留旧的公开方法、下游注入点和第一阶段的时序断言。不得用清空工作树验证回退。

**复现与修复记录**

- 初次编译发现 `RoundEndData` 属于非静态内部类，修正为由当前 `roundEnd` 实例创建。随后独立服 26/26 通过，包括补赢家和失效目标。
- 扩充到 27 项时复现任务跨局及遍历期间修改队列异常。扩充到 30 项时复现重复默认统计、未统计模式和旁观者结果边界问题。修复后 30/30 通过。
- 扩充到 32 项时复现傀儡师回归重复清理、冻结后不能正常松键。继续加入 9 项内置技能回归，覆盖材料、扣款、模式切换、感染、红包与范围施放。
- 首次带 Core 启动时 `WrathNoisemakerKnockbackMixin` 注入失败。把噪音师方法体移到布尔适配器会使旧 `useAbility()V` 内的 `Player.push` 与 `markShockwavePushed` 消失。现已将这两个调用留在原方法，布尔适配器复用校验并调用原方法，增加 ASM 回归。未关闭 Core 注入或修改其校验要求。

```bash
./gradlew test runServer -PlifecycleGameTest --no-daemon --offline --max-workers=1 --console=plain
./gradlew runServer -PlifecycleGameTest -Pcca_version=6.1.3 -I ../habitrain-core/verification/lifecycle/core.init.gradle --no-daemon --offline --max-workers=1 --console=plain
./gradlew runServer -PlifecycleGameTest -Pcca_version=6.1.3 -I ../habitrain-core/verification/lifecycle/core.init.gradle -I src/gametest/lottery.init.gradle --no-daemon --offline --max-workers=1 --console=plain
```

**战绩复验**　先按拓扑构建 SRE、Core、奖池，保证 `build/devlibs/` 中有匹配的开发包。第三条命令通过[奖池测试脚本](../src/gametest/lottery.init.gradle)加载本机奖池包，单独使用 `build/lifecycle-lottery-world/`。普通 SRE 存储默认关闭。联合服在 `finalizeGame` 后通过 `MatchRecordStore` 查询索引和文件，按本轮随机 UUID 核对唯一记录。停服后又检查 `world/habitrain_lottery/records/`，首次运行 28 个索引 ID 均唯一且有对应文件。阵营结果为 `PASSENGERS` 时，补判后的 `patched_out` 和 `patched_in` 分别保存 `won=false` 和 `won=true`，与统计及重读的回放一致。

**回退证据**　将 `00eb4ea` 的源码和 Gradle wrapper 用 `git archive` 导出到隔离构建目录，单独执行离线 `build`，保留 `dist/` 和 Maven 原有产物。基线构建成功，JUnit 98 项来自 Gradle 缓存。`build.gradle`、`src/main` 和 `src/test` 的已跟踪差异通过基线正向和当前工作树反向的 `git apply --check`。未在原工作树撤销修改，未逐批反向构建或还原外部数据。未跟踪文件需单独纳入提交和回退范围。

### 本机双客户端验收

使用有图形显示的 JDK 21 环境。先准备与本轮匹配的 Core、奖池、小鱼和 Tulpa 开发包，以及 Core 的 Player Animator 缓存和小鱼的 GeckoLib 依赖。在 `mods/star-rail-express` 单独运行以下命令，勿与其他客户端初始化脚本叠加。

```bash
./gradlew runClient -PlifecycleClientTest -Pcca_version=6.1.3 -I src/multiplayer/pair.init.gradle --no-daemon --offline --max-workers=1 --console=plain
```

[初始化脚本](../src/multiplayer/pair.init.gradle)仅替换本次 `clienttest` 输入。[房主](../src/multiplayer/java/io/wifi/starrailexpress/game/LifecyclePairTest.java)新建随机命名的超平坦测试档，在 `127.0.0.1` 临时端口接入独立 JVM 中的开发访客。访客使用独立目录和相同开发身份重连。普通 `runClient`、换档和 Core 投票测试保留各自入口。核对 Gradle 成功、`build/lifecycle-pair/pair.txt` 和本次 `guest_*/pair.txt` 均为 `PASS`，同时检查房主 `logs/latest.log` 与访客 `client.log` 中各五条 `Pair client pair-result`。以房主日志的 `Pair guest started` 定位本次访客目录。

| [服务端场景](../src/multiplayer/java/io/wifi/starrailexpress/game/PairRounds.java) | 核对结果 |
| --- | --- |
| 淡入和正式局各断开一次 | 淡入人数不足退回大厅并可重开。正式局同 UUID 换实体后保留职业映射，旁观、清包且未重复分配 |
| 自选、轮抽分别断开并中止 | 收到退服后才中止，下一次加入并加载统计后核对，无新增参赛或胜负。自选通过服务端处理器提交，轮抽推进计时到超时。迟到提交不重复计数，回放只有一次 `GAME_START` |
| 图帕 | 通过 `RoleSkill.beginUseWithTarget` 调用附属实际处理器，自选自己失败、近距离绑定成功、立即重试失败，成功事件一次 |
| 五局结算 | 访客雇佣兵未达标负、达标胜，第三阶段黑白熊跟随唯一存活乘客获胜。后两局房主为倒戈者、访客为小恶魔，乘客胜且契约未达标时两人均负，杀手胜且契约达标时两人均胜，倒戈者只增加一次中立胜场 |
| 统计、回放和奖池 | 逐局核对两人的胜负增量、重读的回放和 `MatchRecordStore`。每局索引只新增一条，按对应 ID 读出的两位玩家结果与双端一致 |

停服后复查本次 `build/lifecycle-pair/saves/pair_*/habitrain_lottery/records/index.jsonl`。含其他测试局在内共 11 个唯一 ID。按房主日志 `match=` 定位五局，各有一份记录文件。按房主、访客顺序，五局 `won` 依次为 `(true,false)`、`(true,true)`、`(true,true)`、`(false,false)`、`(true,true)`。

测试直接设置职业场景与契约进度，在服务端调用选角和技能入口。两端从实际连接接收组件，在每局结算后的消息到达时核对 UUID 与胜负。覆盖范围不包括逐帧画面、完整生产地图、跨机器延迟或每个附属技能。首次用小鱼发行包直接加入开发环境时，映射名不一致导致客户端注入失败，改用同版本开发包后正常加载。退服时 `PlayerStatsManager` 会移除缓存，离线调用 `get` 会生成空统计，应在重连加载后核对。

### 收尾审查与回归

2026-12-12，原独立服 41 项通过。先加 6 项测试，修复前 41/47 通过。第一次修复后 47/47 通过。给三个重开场景各追加一个监听器后，三个场景都收到了 1 次迟到通知。修复事件内部的分发后，再补特殊模式中止用例，独立服 48/48 通过。

| 路径 | 复现和修复 | 回归入口 |
| --- | --- | --- |
| [疯杀专用技能包](../src/main/java/org/agmas/noellesroles/init/ModPacketsReciever.java) | 濒死时未切换却发出成功事件。`BEFORE` 后复核世界、职业和技能限制，按 `tryToggleAbility()` 的返回值发送 `AFTER`，保留原 `toggleAbility()`。开启与关闭各同步和通知一次，冷却、濒死或换职均不通知成功。 | [BuiltinSkillGameTest](../src/gametest/java/io/wifi/starrailexpress/game/BuiltinSkillGameTest.java) 的 `insaneToggleOnlyReportsStateChanges` 通过 Fabric 服务端收包入口核对 5.0 与 4.x 事件 |
| [赌徒模式](../src/main/java/io/wifi/starrailexpress/game/modes/SREGamblerGameMode.java) | 原监听器读到 2400 刻，写入的进度 17 被重置为 0。现在组件初始化一次，赌徒模式默认 300 刻，普通模式仍为 2400 刻。进入 `gameStarted` 后为仍符合条件且没有候选的赌徒首抽一次。 | [InitializationGameTest](../src/gametest/java/io/wifi/starrailexpress/game/InitializationGameTest.java) 的 `gamblerKeepsAssignmentAndDrawsOnStart` |
| [普通模式分配](../src/main/java/io/wifi/starrailexpress/game/modes/SREMurderGameMode.java) | 原来在确认、职业或词条回调重开后，旧循环仍分配两人。现在捕获原会话和阶段，回调返回后停止旧循环和同一事件中的剩余监听器，保留新局职业、词条和强制设置。烫手的山芋、超级亡命徒、邪恶战争及赌徒模式也检查分配归属。 | `restartDuringConfirmation`、`restartDuringRoleAssignment`、`restartDuringModifierAssignment`、`specialModesStopAfterFirstAssignment` |
| [初始化回滚](../src/main/java/io/wifi/starrailexpress/game/GameUtils.java) | 原来模式重置再次抛错会中断恢复。现在先取消任务，保留会话直到清理结束。恢复原模式、时间和玩家模式，清空职业与胜负，保留首个异常和被抑制的重置异常。下一次启动可以进入 `STARTING`。 | `rollbackSurvivesModeCleanupFailure`、`RoundLifecycleContractTest` |

## 第三阶段

**本地实现分为两批。** [兼容性对照](phase3-compatibility.md)记录迁移前后的依赖、调用时序、同步行为、剩余注入与独立回退步骤。基线仍为 SRE `00eb4ea` 的未提交工作树。未改动公开方法描述符、4.x 事件桥、模式覆盖策略、存档及线缆协议。

### 1. 逐项移出核心层的职业特例

1. [RoundCleanup](../src/main/java/io/wifi/starrailexpress/api/RoundCleanup.java) 区分世界阶段与单人重置。歌手在原位置停歌，Harpy 在世界清场末尾清空并同步词条。普通停止再结算、直接结算、淡入回滚仍为每人 6、4、1 个停止包；直接结算时被排除玩家只收到 3 个广播。未做通知去重。
2. [SkillExtensions](../src/main/java/io/wifi/starrailexpress/api/SkillExtensions.java) 分离纯限制、一次性失败、按职业 ID 的目标处理和有序后备。只有 `UNHANDLED` 继续分发，只有 `SUCCESS` 通知成功。SRE 显式导入 NoellesRoles 的文件 142 → 140，其中 API 13 → 11；游戏引擎仍为 14，移除的歌手调用原为全限定名。
3. 同一表重复 ID 抛错且不替换，内置缺失在 SRE 初始化时报错，可选处理器缺失继续分发。详见[注册契约](api.md#内容扩展--content-extensions)。

### 2. 收缩 CCA 同步注入

旧注入在 6.1.3 下复现一次发送统计两包、缺必选通道立即断连。已删除 `CCASyncSatMixin` 和清单项，原生 `ComponentKey.syncWith` 负责同步与资源管理。[NetworkStatisticsMixin](../src/main/java/io/wifi/starrailexpress/mixin/network/NetworkStatisticsMixin.java) 仅在 `Connection.sendPacket` 读取组件正文长度，通用计数排除该载荷。采集点可失配，统计失败不阻断发送。

[ComponentSyncGameTest](../src/gametest/java/io/wifi/starrailexpress/game/ComponentSyncGameTest.java) 使用内存连接验证 SRE、Harpy 和 Core 组件，覆盖拒绝、空载荷、有效零字节、正常发送、缺可选及必选通道、统计关闭与故障。原生 6.1.1 立即断连，6.1.3 排队后断连，均在服务器线程只执行一次。开发包与发行包的采集目标已对照 `javap`，发行包未在外部生产服加载。

**验收与回退**

- [x] 内容接口：迁移前、迁移歌手与词条后、再迁移技能后各 51/51。`ContentExtensionTest` 校验缺失、重复、短路和核心类依赖；原有技能及 4.x 桥回归保留。
- [x] 组件同步：两版独立服各 55/55，Core 联合服与加奖池各 67/67。正常发送正文、接收者与释放次数符合原生路径。统计故障不阻断发包。
- [x] 两批改动按[回退边界](phase3-compatibility.md#剩余注入与回退)分别审阅。B 批失配先停用统计，保留原生 CCA。尚未拆分提交或逐批反向构建。

**构建与实测**　按 SRE → Core → 奖池依次 `build publishToMavenLocal`。SRE JUnit 134 项、奖池 686 项全部通过，Core 构建通过。`dist/star_rail_express-5.0.0.jar` 与 Maven 主包 SHA-256 同为 `8fd066d8398650a3a1a8004432bb253f0e2637c283ce77e0aaf83baad725395e`，开发包与本机 Maven `:dev` 一致，均无测试入口。`check-upgrade-hotspots.py` 和 `verify-dist.py` 通过，保留原有 3 条和 2 条提示。未重建全部 L4。单客户端换档 A → B → A 和 Core 九轮投票、重试分别写入 `PASS`。

**双客户端复验**　房主、访客各写入 `PASS`，各收到 5 条 `Pair client pair-result`。淡入断线回滚、正式局同 UUID 重连、自选和轮抽中止及重复提交、图帕绑定均通过。退出后复查本次测试档，11 条索引 ID 唯一且各有记录文件。按日志中 5 个 `match` ID 重读，房主和访客胜负依次为 `(胜,负)`、`(胜,胜)`、`(胜,胜)`、`(负,负)`、`(胜,胜)`，与两端一致。访客音频设备未能启动，停歌只验证服务端状态和通知次数，未验证实际听感。未覆盖生产地图、跨机器延迟或外部专服。

复用[独立服](#自动化验收与复跑)、[换档](#客户端连续换档)、[Core 和奖池联合服](#拆分提交与回退检查)、[双客户端](#本机双客户端验收)的命令。第二个独立服版本单独执行：

```bash
./gradlew runServer -PlifecycleGameTest -Pcca_version=6.1.3 --no-daemon --offline --max-workers=1 --console=plain
```

## 第四阶段

**服务端决定每位玩家可以收到的职业信息，七个内置模式均已按局创建运行实例。** 先复跑第三阶段内容扩展、生命周期契约和启动回滚，再单独验证模式隔离（原 55 项），最后切换职业同步。详见[协议说明和附属迁移清单](phase4-visibility.md)。

### 1. 清点身份数据的使用者与可见范围

[SRERoleWorldComponent](../src/main/java/io/wifi/starrailexpress/cca/SRERoleWorldComponent.java) 原本把整张 UUID 与真实职业 ID 表发给所有玩家。现由每个服务端世界的 [RoleVisibilityService](../src/main/java/io/wifi/starrailexpress/api/RoleVisibilityService.java) 按接收者、目标、模式、阶段和授权期限产生视图。SRE 已迁移姓名、高亮、选人和结算缓存；下游只清点及联调，未修改附属仓库。

| 接收者或时机 | 可见内容 | 关键检查 |
| --- | --- | --- |
| 普通存活玩家 | 自己的完整职业和规则公开的信息 | 不发送未授权玩家的真实职业 ID |
| 可识别队友的玩家 | 规则允许的队友标识或阵营 | 仅需阵营时不附带真实职业 |
| 侦查技能使用者 | 技能授权的目标信息 | 到期或失效后撤销并清缓存 |
| 观战玩家 | 当前观战规则允许的身份信息 | 切回参赛状态时移除额外权限 |
| 结算与回放 | 按模式及回放权限公开的最终角色 | 下一局不沿用上局公开结果 |

### 2. 分离模式定义与本局实例

[SREGameModes](../src/main/java/io/wifi/starrailexpress/api/SREGameModes.java) 保留注册对象，`GameModeDefinition` 提供元数据和工厂。`GameSession` 持有 `GameModeSession`，每局实例独享名单、候选、轮次和计时。`getGameMode()` 供下游识别注册常量，`getModeRuntime()` 用于实际回调与归属检查。旧单例附属维持原语义。旧档保留有效模式 ID，但未完局回到 `INACTIVE`，不补结算。见[逐模式恢复表](phase4-visibility.md#运行实例和存档)。

### 3. 分步迁移网络同步

存档保留权威表，网络只发送授权子集，每次整份替换；未知职业为 `null`。队友标识与真实身份分开，侦查按目标授权及撤销。模式私有数据、`RoleData`、尸体、回放消息和公共看板分别检查。客户端拒绝未版本化的整表。旧客户端读取 v2 时只看得到过滤后的 `roles`，无法保证新 HUD 语义，要求同步升级。

**验收与回退**

- [x] [RoleVisibilityGameTest](../src/gametest/java/io/wifi/starrailexpress/game/RoleVisibilityGameTest.java) 在同局捕获并解码普通、队友、侦查、观战接收者的实际 CCA 载荷，覆盖伪装、转职、权限到期、死亡与复活状态切换、重连、结算和清空。另验证私有模式与旧档。
- [x] 七模式实例隔离、选角完成一次、旧附属 ID 查找和 A → B → A 均通过。换档用例在 A 写入中断的轮抽、职业和计时，重开保留注册对象但没有旧局数据；未公开回放不能启动看板。
- [x] 交付[新旧端组合、部署与回退](phase4-visibility.md#兼容与回退)。混合版本只验证编解码，未用旧版 JAR 联机。回退时保留服务端身份过滤，不回退至全量广播。

**构建与验证**　SRE → Core → 奖池依次 `build publishToMavenLocal` 通过，SRE 134 项、奖池 686 项 JUnit 全过。两版独立服各 59/59，Core 及 Core 加奖池各 71/71。换档 `world-cycle.txt` 为 `PASS`。`check-upgrade-hotspots.py`、`verify-dist.py` 均通过，分别保留 3 条、2 条原有提示。复跑命令沿用[第三阶段](#第三阶段)。

**双端复验**　房主和访客各收到 6 次局中检查、5 次结算检查，均写入 `PASS`。首次复验发现按结束公告复制角色表会受清场时序影响，现改为解码 `finalRoles` 时更新结果 HUD。访客在第 6 次检查完成前不能断开，避免跳过局中断言。五局的双端胜负、结果 HUD 数据和本地战绩核对通过，详见[第四阶段实测记录](phase4-visibility.md#本地实测记录)。

## 后续阶段的验证记录

每阶段沿用[第一阶段的复跑命令](#自动化验收与复跑)，额外运行本阶段新增用例。第一条定向测试命令覆盖两阶段的 7 个测试类。涉及公开 API、Mixin 或网络时，重新发布本机 Maven 主包和 `:dev` 包，按依赖顺序构建下游，再用对应版本的客户端和服务端实测。

更新交接时分别记录基线提交、实际修改、自动化结果、游戏内实测、未覆盖的附属模组、回退验证和遗留问题。测试数与构建哈希仅对应当时的工作树。
