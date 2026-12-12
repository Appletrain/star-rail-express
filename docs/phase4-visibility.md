# 第四阶段：按接收者同步职业与按局创建模式

2026-12-12，SRE 5.0.0，`main` 基线 `00eb4ea` 的本地工作树。第三阶段的原生 CCA 发送路径不变。这里的 v2 指职业视图协议，不是 CCA 版本或 JAR 版本。

## 运行实例和存档

[注册表](../src/main/java/io/wifi/starrailexpress/api/SREGameModes.java)继续保存稳定对象，`getGameMode()`、按 ID 查找、同 ID 覆盖及 Core 的常量比较保留原语义。`GameModeDefinition` 从注册对象提供元数据和工厂。`GameSession` 持有 `GameModeSession`；初始化、Tick、技能相关模式回调、选角、统计、结算调用的是 `getModeRuntime()`。自选和轮抽的旧注册入口可转发到当前实例，已失效实例不能完成新局的选角。客户端单独创建实例，不借用集成服的名单。

| 模式 | 每局重新创建的状态 | 中途保存后重开 |
| --- | --- | --- |
| `sre:murder` | 安全时间、分配上下文 | 保留模式，重新准备和分配 |
| `sre:role_pick` | 名单、可选职业、已选表、选择倒计时 | 不恢复占位职业，不补记参赛 |
| `sre:role_rotation` | 顺序、剩余候选、已选表、当前轮次和倒计时 | 不接续旧轮次，不补记参赛 |
| `sre:gambler` | 限时截止刻、是否已执行 | 重新开局再计算截止刻 |
| `sre:evil_war` | 开始刻、逐人持有时间与伤害标记 | 不恢复旧计时和标记 |
| `sre:super_loose_end` | 安全时间和本局赢家 | 不复用赢家 |
| `sre:tnt_tag` | 传递时间、轮次开关、轮次及间歇计时 | 重新初始化首轮 |

服务端读取旧档时只恢复模式选择和持久配置。缺失、非法或未注册的 ID 通过 `getGameMode()` 回退到 `MURDER`。运行状态统一回到 `INACTIVE`，不触发结算；世界组件全部加载后，若有中断标记或残留角色，清空角色、结果和本局计时。存档中的完整角色表可供服务端反序列化，不是恢复完整对局的凭据。`GameModeData` 的存档写入和面向玩家的 `writeClientData` 已分开，客户端不会自动收到 `writeToNbt` 的内容。

附属用 `registerGameMode(id, MyMode::new)` 才享有实例隔离；旧 `registerGameMode(instance)` 不尝试反射复制，必须自行清理可变字段。不要在工厂构造器中重复安装全局监听器。详见 [API](api.md#sregamemodes--游戏模式注册表)。

## 职业视图 v2

[RoleVisibilityService](../src/main/java/io/wifi/starrailexpress/api/RoleVisibilityService.java)归属于服务端世界。[SRERoleWorldComponent](../src/main/java/io/wifi/starrailexpress/cca/SRERoleWorldComponent.java) 分开实现持久化及 `writeSyncPacket`，只对同世界接收者计算快照。保持原 `sre:roles` 组件通道，NBT 字段如下。

| 字段 | 含义 |
| --- | --- |
| `roleViewVersion` | 整数 `2`。缺失或不匹配时清空视图，客户端提示升级并断开 |
| `roles` | UUID 字符串到完整命名空间职业 ID 的映射，只含允许显示的身份。缺失或未注册时读作未知 `null`，网络端不按短路径猜职业 |
| `teammates` | UUID 数组列表，只表示队友，允许没有 `roles` 对应项 |
| `inspected` | 当前临时授权的 UUID 数组列表，只保留同时存在于 `roles` 的项 |
| `active` / `finalRoles` | 局中快照清掉旧结果；公开结算快照交给 `RoundTextRenderer.lastRole`；大厅空快照清理局中表但保留刚结束的结果，断线或新局清掉结果 |

首次同步、重连和后续变化都发送**完整替换的授权子集**，省略的集合为空，没有跨包合并。角色增删、伪装变化和阶段变化走组件同步；侦查授权与撤销用 `syncWith`。每刻只检查接收者权限及有效授权，状态不变不广播角色表。单次快照扫描本局角色，最坏整局广播开销为接收人数乘角色数；尸体读取权限变化时额外刷新该接收者追踪的尸体。`viewRevision()` 是客户端本地失效计数，不是跨连接序号。

普通玩家只收到自己的职业。符合规则的队友收到标识，能看职业时才附带显示身份；迷失杀手隐藏，魔术师等按注册的显示规则处理。`grant` 限正式局、非选角、同世界有效玩家和正时长，绑定双方实体、UUID 与职业，按世界刻过期；换职、失去参赛资格、重连、结算等会失效。观战受模式、死亡惩罚、人格状态等规则约束。未完成选角或模式拒绝公开时不发布全员结算视图。

`RoleData` 的 `__role__` 需同时通过原同步条件和真实身份授权（本人除外），失权清空；尸体职业受查看规则约束，缺失则恢复未知占位。稀疏槽仍按各自 `shouldSyncWith` 控制公开效果，不能把秘密身份另存入公共槽。局中回放消息检查世界和观战权限。公共回放看板仅使用允许公开的已结算回放，排除隐藏事件；退回大厅不改变该回放的公开决定。私有战绩、存档和管理命令不等于公共 HUD 数据。

## 客户端清点与下游迁移

本次只改 SRE。下表是按调用点整理的迁移清单，不能替代整包联机验收。客户端收到 `null` 时应撤掉旧标签、高亮和目标详情，不得拿上局结果补局中身份；有意公开的匿名线索不应变成 UUID 到职业的授权。

| 使用方 | 所需信息与处理 |
| --- | --- |
| SRE 姓名、队友和技能 | `RoleNameRenderer`、`InstinctManager` 处理未知目标；七个选人控件读队友标记。姓名用显示职业，显式侦查才读授权真职。占卜等匿名线索不额外授权 |
| SRE 观战、尸体、伪装和结算 | `StreamingSpectatorClient`、`PlayerBodyHud`、`ClientDisguiseSkinSync` 不应假定远端有真职；`RoundTextRenderer` 只在解码公开结果时更新 `lastRole`。视图替换、断开连接时清理相应缓存 |
| Core | `SpectatorRoleFactionHud`、`RoleArchiveSpectatorTarget` 只读当前观战视图；`ApplePassengerManifestView`、`PassengerManifestController` 的 `lastRole` 回退限结算。`SREModeStartAdapter` 和 `MatchReplayRecorder` 仍可比较注册对象 |
| 小鱼、命途 | `TraitorDisplayRoleMixin`、`TraitorRosterClient`、`YaqiPlayerHeadWidget` 区分专属名单、显示身份和阵营。`HabiCoreClientGuardCompat`、`ShionButterflyHatLayer`、`KiraPlayerWidget`、`WantedPosterScreen` 对未知目标隐藏详情，队友判断改用标记 |
| 职业移植、七海 | `PortInstinctHighlightMixin`、`AndersonAllyRoleNameClient`、`ArFalconReconInstinctRegister` 按规则改用队友标识或服务端限定授权；`AndersonInstinctRegister` 的尸体信息遵守查看权限 |
| 其他 | 风凉 `PerformerInstinctColor` 主要读取本人；图帕相关权威读取留在服务端。未纳入构建的 `ActorClient`、`GangsterPsychoMusic` 仍需验证未知目标和撤销。其余模块本次清点未发现同类直接 HUD 依赖，不代表独立包、稀疏槽和第三方 Mixin 已逐个验收 |

## 兼容与回退

| 服务端 | 客户端 | 证据与部署策略 |
| --- | --- | --- |
| v2 | v2 | 当前正式测试组合。原生 CCA 6.1.1 和 6.1.3 均传递 v2 子集；两版 CCA 的测试不代表旧 SRE 联机 |
| v2 | 旧版 | 用旧格式读取路径解码实际 v2 包，`roles` 不多出任何条目；旧 HUD 不懂仅阵营、授权标志和结果转移，不能保证展示与清缓存，发布时要求同步升级 |
| 旧版 | v2 | 注入旧版无版本完整 NBT，解码拒绝并清空；客户端下一世界刻提示升级并断开。旧服务端已经发出的字节无法收回，不能把客户端拒绝当成服务端保护 |
| 旧版 | 旧版 | 旧实现发送完整表，不满足要求，禁止作为隐私回退方案 |

混合版本验证只到编解码层，没有启动旧版 JAR 对接新版进程。上线前按相同构建哈希配齐客户端和服务端，备份世界，先在测试档中验证。若附属缺少信息，先停用相关模式或 HUD，回到已验收的 v2 组合，再迁移授权读取点。不要恢复全量广播。若只回退模式工厂，必须保留身份过滤、私有回放限制、读档中止和旧单例清理，复跑旧档、自选、轮抽及重连；本次未反向构建回退分支。

## 本地实测记录

复跑入口见[交接文档](phase1-lifecycle-handoff.md#第四阶段)。SRE JUnit 134/134，奖池 686/686，Core 构建通过。CCA 6.1.1 和 6.1.3 独立服各 59/59；6.1.3 加 Core、再加奖池各 71/71。`RoleVisibilityGameTest` 使用同局五名测试玩家，截获实际 CCA 出站载荷后分别解码，另测到期只发一次替换、同 UUID 重连、私有模式、旧档和运行实例隔离。单客户端 A → B → A 为 `PASS`。

两份客户端 JVM 经本机回环连接，均写入 `PASS`。按普通、访客侦查、撤销、队友、访客观战、重新参赛的顺序，房主可见职业数为 `1,1,1,2,1,1`，访客为 `1,2,1,1,2,1`。第 4 步访客能看到队友标识，但拿不到对方职业。每步都核对 HUD 使用的身份、队友和侦查接口；五局结算均核对局中表已空、结果 HUD 有两人、个人胜负与服务端相同。测试档 11 条索引的 ID 各不相同且都有文件；重读对应五局，按房主、访客顺序为 `(胜,负)`、`(胜,胜)`、`(胜,胜)`、`(负,负)`、`(胜,胜)`。

`dist/star_rail_express-5.0.0.jar` 和本机 Maven 主包 SHA-256 为 `2678cb0f2d72755236fdb12ec7f9721f014b503405256376f6aee8778bf3652b`。开发包与本机 `:dev` 为 `d289bd9a269b1a02144ba0c2352387926b5dfc7d7585b11d841a45dbd4cdab60`。两包均未检出本次测试入口。哈希对应本次构建时的工作树，不代表已发布版本。

未重建全部 L4，未覆盖外部生产地图、跨机器延迟、混合旧版进程和逐帧人工画面。双端检查的是实际网络同步后的 HUD 数据，不是像素或音效验收。
