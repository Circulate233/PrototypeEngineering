# 实施进度

## 2026-12-14 世界高度适配

世界结构读取、仓室及组件发现、施工锚点和投影观察使用世界高度判断与区块加载检查。区域读取仍按区块列扣减预算。施工光照和通知按需分配扩展高度索引。施工分组可平移相对坐标以复用布局，阻止编码边界两端产生错误连接。特效分区改为有符号字节，服务端区块索引和客户端切片索引均保留高度。模板读取、旋转、导出拒绝会被打包为其他高度的坐标。见[世界高度与结构坐标](structure-tools.md#世界高度与结构坐标)。

Java 25 离线 `spotlessApply build spotlessCheck` 通过。354 个测试套件共 2,193 项，失败、错误和跳过均为 0。覆盖模拟世界在 `-64～319` 内的单点及区域读取、上下边界外拒绝、缺失区块与分批检查、同列跨高度光照及通知回滚、模板解析与导出、最大跨度分组、施工包往返和客户端跨层删除。日志位于本机 `build/height/full.log`。常规高度对照见[施工测量](defensive-programming-audit.md#2026-12-14-扩展世界高度的常规施工对照)。未启动游戏，实际扩高模组的区块存储、光照和同步仍需在整合包中验证。

本机 IDEA MCP 构建通过，对本轮 23 个 Java 文件逐个执行 `get_file_problems(errorsOnly=false)`，最终错误、警告、弱警告均为 0。另补查上次星辉修复的两个文件，构建通过，0 错误。AstralSources 的 `getStateFromMeta` 有 1 条弃用警告，AstralDetailedImportsTest 的回调参数有 13 条未使用弱警告。

## 2026-12-14 v0.2.4 版本核验

核对当前修复提交 `9c11038b`，祭坛和注魔器详情回调分别在 AstralSources 第 91、112 行调用 `getOutputForMatching()`，没有调用 `getOutputForRender()`。版本从远端最新正式标签 `v0.2.3` 递增为 `v0.2.4`，继续使用仓库现有的标签派生版本规则。

检查编译后的配方导入实现和 ZS 导入包装，共 261 个类、7,321 处方法及字段引用，包含 Lambda 方法引用。按实际依赖字节码解析目标、继承关系及 `@SideOnly(CLIENT)`，同时检查 Minecraft 客户端类引用。检测器能识别原生注魔器渲染方法的客户端限制，本轮没有发现其他客户端专用直接引用，依赖类均可解析。该检查覆盖直接引用，不替代外部模组反射或运行时回调的行为验证。记录见 `build/astral-server-check/side-audit.log`。

Java 25 离线 `-Pmod_version=0.2.4 build spotlessCheck` 通过，353 个测试套件共 2,185 个测试，失败、错误和跳过均为 0。核对正式 Jar 中的 `mcmod.info`，版本为 `0.2.4`，包含本次修复后的 AstralSources。日志见 `build/astral-server-check/release-0.2.4.log`。本机 IDEA MCP 仍拒绝连接，逐文件检查与 IDE 构建未完成。未自行启动客户端或专用服务端。

## 2026-12-14 星辉详情回调服务端修复

星辉注魔器的详情回调在服务端读取配方时调用了原生 `AbstractInfusionRecipe.getOutputForRender()`。实际依赖中该方法标注 `@SideOnly(CLIENT)`，在专用服务端被移除，导致导入时发生链接错误。注魔器与祭坛详情回调统一改用两端可用的 `getOutputForMatching()`，传给开发者的是该模板的独立副本。真实产物计算和 `requiresAdapter` 规则不变。祭坛基类的渲染方法在当前依赖中可用于两端，本次也移除详情回调对该展示接口的依赖。核对研磨台、星光转化及光井的详情读取，当前未发现同类客户端专用调用。

回归测试通过公开配方池导入入口读取祭坛和注魔器注册表，让原生渲染方法抛出 `NoSuchMethodError`，检查详情回调仍被执行、收到正确模板，且修改展示副本不影响原生配方。测试结束恢复 Loader 状态、模组列表、配方注册表及流体引用。

Java 25 离线 `spotlessApply build spotlessCheck` 通过，353 个测试套件共 2,185 个测试，失败、错误、跳过均为 0。日志见 `build/astral-server-check/full.log`。本机 IDEA MCP 的 64343 端口未监听，连接被拒绝，本轮 IDEA 逐文件检查与 IDE 构建尚未完成，证据见 `build/astral-server-check/idea-connection.log`。未启动 Minecraft 客户端或专用服务端。

## 2026-12-13 控制器名称与本地化检查

Java 的 `MachineType.Builder.controllerName(String/LocalizationEnum)` 和 ZS 的 `MachineType.controllerName(String)` 在机器声明时覆盖生成控制器的名称。默认沿用机器的 `displayName`，物品和方块的完整翻译 key 一致，GUI 标题与注册 ID 保持独立。物品的无参数和 ItemStack 参数版本均返回同一个 key。并行控制器的 Java 五参数构造与 ZS 声明也可覆盖名称，原四参数构造使用默认名称。

研究总览原先在服务端调用机器名称组件的 `getUnformattedText()`，将数据中心名称固定为服务端解释后的文本。现在发送原名称 key，在客户端的数据中心标题、选择页和下载提示中本地化。玩家、队伍及用户自定义文本保留原内容。网络资源名称、研究内容、JEI 配方池标题、GUI 信息组件和结构标题已有客户端翻译处理。

运行时失败消息原本已由 `ProcessResult.message()` 转为文本组件，并经 AE 文本组件编解码。先前只检查 GUI 的旧原因字符串分支，误判为外部 key 无法翻译，现已核对调用链并纠正。按用户指示移除 `MachineGuiSnapshot.Entry` 中的 `reason/arguments` 字段、重复发包内容、GUI 的旧显示分支、TOP 的内置原因映射及无用翻译项。运行逻辑用于判定结果的原因标识继续保留。客户端与服务端必须使用相同的包格式。

按用户追加要求，线程名称直接显示，不再添加线程前缀，并移除对应枚举和中英文翻译。空布局的默认工位名改为 `#0`，跨配方动态工位的显示编号从 `#0` 连续生成，完全独立于显式声明的常驻工位。内部标识仍为 `pe_cross/<counter>`，由 `WorkSlot.displayName()` 提供显示名称，生成时保存到工位实例，GUI 快照直接读取。恢复后沿用保存的计数器。默认固定工位从 `main` 改为 `#0`，不做旧名称存档迁移。

验证使用真实控制器方块和物品检查默认名称、覆盖名称、两种语言切换及缺少翻译的显示。失败消息经实际 GUI 快照发包往返，校验嵌套翻译参数、文本样式、点击事件和附加组件。跨配方测试验证显式常驻工位名为 `#0` 时自动工位仍显示 `#0`，内部索引保持独立，存档恢复后下一显示编号为 `#1`。Java 25 离线 `spotlessApply build spotlessCheck` 通过，352 个套件共 2,184 个测试，失败、错误及跳过均为 0。最终日志见 `build/controller-names-complete.log`。本机 IDEA MCP 仍仅打开 NovaEngineering-Core，沿用用户本轮跳过 IDEA 检查的选择。未启动游戏。



## 2026-12-13 线程名称客户端本地化

控制器 GUI 之前仅本地化线程行前缀，将工位名称原样作为参数。现在先用客户端 `I18n.format` 解析工位名称，再渲染线程行。Java 的 `WorkSlotDefinition.name` 与 ZS 的 `workSlot(name, ...)` 可直接填写翻译 key，没有对应翻译时显示原名称。名称在服务端、同步及存档中仍保留原 key，GUI 每次绘制读取当前客户端翻译，支持语言切换与资源重载。TOP 原有名称和失败信息来源已按 key 在客户端解析，保持原实现。

Java 25 离线 `spotlessApply build spotlessCheck` 通过，2,182 个测试无失败、错误及跳过。日志见 `build/thread-name-localization.log`。本机 IDEA MCP 仅打开 NovaEngineering-Core，无法检查 PE，用户明确选择本轮跳过 IDEA 检查。未启动游戏。

## 2026-12-12 批量供料与拆卸回收

结构展开、排序和连通分组移到工作线程。服务端主线程按预算预检，在开场动画期间填充施工队列，逐格校验权限、目标状态和控制器。原版主背包的普通方块减少分栈复制，ME 连续供料时最多预取一栈，失败或调度份额结束时归还余量。生存拆卸用 Forge 捕获普通静态方块的掉落，按 AEItemKey 合并后交给回收流程。整机拆卸取消逐格破坏特效包。物品实体事件的影响和 `directHarvest` 开关见[施工规则](structure-tools.md)。

标准服务端世界的区块内部保留 Forge 邻居事件，仅在事件返回后六面仍全部为已知惰性方块或空气时省略空回调。Forge 掉落捕获字段通过访问配置开放。

新增测试覆盖不同目录、朝向及段数的布局复用，观察者通知顺序，ME 部分提取、断网与退料，掉落合并、异常后恢复捕获及原槽物品被改名后的退款。Java 25 离线 `spotlessApply build spotlessCheck` 通过，351 个测试套件共 2,182 个测试，失败、错误、跳过均为 0。本机 IDEA MCP 对 16 个 Java 文件执行 `get_file_problems(errorsOnly:false)`，错误、警告、弱警告均为 0，`build_project` 成功且 problems 为空。日志见 `build/perf10-full.log` 和 `build/perf10-idea-*.log`。[分项对照](defensive-programming-audit.md#2026-12-12-批量供料与拆卸回收)未启动游戏，未验证整合包中其他模组对掉落实体事件的改动。

## 2026-12-12 同区块放置与拆卸

单个施工任务复用同一截止时间并逐格检查预算。连续目标不分配额外队列，有间隔或重试时按需创建。连续同种材料优先检查上次完成扣料的槽位，仍校验当前物品和来源。拆卸时仅在工具有精准采集附魔时查询方块的精准采集能力。光照和通知分别缓存最近区块，用同一计数维护各自的坐标和状态数组。结算前解除对应缓存，避免原生回调把新写入追加到正在结算的记录。

[8 个独立 JVM 的对照](defensive-programming-audit.md#2026-12-12-同区块放置与拆卸)中，10 ms 完整批次的背包扣料放置中位数提高 7.8%，创造拆卸提高 9.0%。新增同区块回调重入测试，验证光照和通知按顺序各执行一次。构建、测试和 IDEA 结果见[本轮验证记录](#2026-12-12-回调线程参数与需求声明)。未启动游戏。

## 2026-12-12 回调线程参数与需求声明

移除 42 个省略线程参数的 ZS 重载。机器 tick、配方和配方池事件、结果、附加事务、条件、动态库存和选择器修改器必须在回调前传入布尔值。同步更新测试、运行脚本和[用法示例](recipe-execution-policy.md#zs-回调线程)。Java 自定义需求用 `threading(payload, stage)` 声明步骤，默认允许异步。删除需求的旧线程开关、配方进程的整体线程查询及其缓存。计算机输入事件只在获取、提交和回滚时要求主线程。

与本轮施工优化一起验证。Java 25 离线 `spotlessApply build spotlessCheck` 成功，351 组共 2,177 项测试，失败、错误和跳过均为 0，含真实 ZenScript 编译与执行及控制器线程调度。IDEA 本机 MCP 对 20 个改动 Java 文件执行 `get_file_problems(errorsOnly:false)`，错误、警告及弱警告均为 0，`build_project` 成功。记录见本机 `build/perf9-final.log`、`build/perf9-idea-checks.log` 和 `build/perf9-idea-build.log`。

## 2026-12-12 ZS 回调线程与主线程任务

ZS 的机器 tick、配方和配方池事件、结果回调、附加事务、自定义条件、动态库存和选择器修改器都可以在回调前传入 `async`。动态库存检查和消耗选择共用一个布尔值。见[回调参数](recipe-execution-policy.md#zs-回调线程)。

Java 与 ZS 的 `Sync.addSyncTask` 复用调度器已有的主线程队列。调度器将当前实例绑定到 tick、关闭流程及自有工作线程，外部线程向当前服务端会话提交。已有批次退出后顺序执行，嵌套提交排到队尾。任务独立于事务。机器和配方的异步回调可使用 `Sync.runSync`、`Sync.callSync` 等待局部主线程操作完成，返回原工作线程后继续同一事务。见[执行时机和示例](recipe-execution-policy.md#向主线程提交任务)。

Java 25 离线 `spotlessApply build spotlessCheck` 通过，351 组共 2,176 项测试，失败、错误和跳过均为 0。真实 ZenScript 编译并执行了混合线程的机器 tick、条件、库存、配方与池回调、事务、排队任务和同步取值。Java 在平台线程池和虚拟线程两种配置下验证任务顺序、嵌套提交和普通工作线程禁止阻塞等待。本机 IDEA MCP 对 16 个改动 Java 文件执行 `get_file_problems(errorsOnly:false)`，错误、警告和弱警告均为 0，`build_project` 成功。记录见本机 `build/zs-sync-final.log`、`build/zs-idea-checks.log` 和 `build/zs-idea-build.log`。未启动游戏。

## 2026-12-12 配方分阶段线程控制

机器按事件类型识别监听器，GUI、生命周期、结构更新和执行通知分别处理。机器 tick、配方事件、结果事件和事件附加事务逐个指定线程。动态库存的可用性检查与消耗选择分开声明。催化剂匹配和内置速度修改器可以异步，自定义修改器单独指定线程。只有能在检查阶段改变输入的事件会影响固定输入索引。异步配方在原工作线程推进，主线程在等待当前批次时执行指定回调。发起请求的线程必须等回调结束才能继续，取消后仍处理补偿并等待实际退出。主线程收到中断且工作线程同时退出时，结束等待前再次检查中断状态。只允许移交当前事务的逻辑访问权限，物理锁由取得锁的线程释放。

需求按 START、TICK、END 分别声明准备、计算、预留、业务提交、确认、回滚、取消和存储域枚举的线程要求。自定义后续步骤沿用所属阶段的声明，分批计算期间保留同一个计算对象。生命源质和恶魔意志仅在实际转移时由主线程读取并预留，物理来源在主线程检查、写入、完成或回滚。其他需求及工位保留原调度策略。控制器环境在主线程按需采样，扫描试运行和正式执行分别缓存不可变快照。见[使用方式](recipe-execution-policy.md#需求与事件的线程选择)。

Java 25 离线 `spotlessApply build spotlessCheck` 通过，351 组共 2,173 项，失败、错误和跳过均为 0。47 项调度和环境测试在三个独立 JVM 中重复通过，包括混合监听器的顺序、失败中止与反向回滚、混合需求及后续计算的线程分配、拒绝提交后的回滚、取消时的补偿和存储锁释放、网络预算与同配方普通需求并行、GUI 和结构事件分离、跨线程环境快照。IDEA 本机 MCP 对 47 个 Java 文件逐个执行 `get_file_problems(errorsOnly:false)`，错误、警告和弱警告均为 0，`build_project` 通过。记录见本机 `build/async-verified.log`、`build/async-repeat-1.log` 至 `build/async-repeat-3.log`、`build/async-idea-checks.log` 和 `build/async-idea-build.log`。未启动游戏，未测真实宝珠网络并发负载。

## 2026-12-12 结构取物与回收分配

构建器逐格执行原生中键取物，按实际返回物品复用最近一次相同的材料及 AEKey，预检完成后释放取物世界。ME 回收按当前物品数量逐次插入，连续同种物品复用同一会话内的键。玩家库存使用已完成的本地单件扣料记录前重新校验来源，执行中的扣料各自持有退款物品。详见[逐格取物与拆卸回收](defensive-programming-audit.md#2026-12-12-逐格取物与拆卸回收)。

Java 25 离线 `spotlessApply build spotlessCheck` 通过，351 组共 2,168 项，失败、错误、跳过均为 0。施工专项 12 组 62 项在三个独立 JVM 中均通过，新增测试覆盖相同方块在不同高度返回不同 NBT 和两笔扣料交错完成与退款。独立模拟 500 组 ME 部分接收，核对不同物品元数据、空标签、自定义名称和背包余量。未启动游戏客户端或服务端。

本机 IDEA MCP 对 7 个改动 Java 文件逐个执行 `get_file_problems(errorsOnly:false)`，错误、警告、弱警告均为 0，`build_project` 成功。记录见本机 `build/perf8-build.log`、`build/perf8-repeat-1.log` 至 `build/perf8-repeat-3.log`、`build/perf8-idea-inspections.log`、`build/perf8-idea-build.log` 和 `build/perf8/after/partial.log`。

## 2026-12-12 生存施工与材料预检

纯物品预检按需求扫描一次库存，嵌套容器仍模拟提取，ME 只补本地缺额。含流体的任务按顺序模拟容器变化。背包扣料使用 AE 的只读样本核对单件结果，空标签仍由 AE 归一化。施工任务按方块选项复用旋转后的状态，逐格选择按坐标和朝向判定。展开表、排序队列、模拟库存和候选列表在对应阶段结束后解除引用。拆卸复用任务内的掉落收集器，每次回收后清空实体引用并恢复外层收集器。见[生存施工与预检对照](defensive-programming-audit.md#2026-12-12-生存施工与预检对照)。

Java 25 离线 `spotlessApply build spotlessCheck` 通过，351 组共 2,166 项，失败、错误和跳过均为 0。施工专项 12 组 60 项在三个独立 JVM 中均通过，新增用例覆盖同物品改名后的退款、空标签、受限提取及逐格选择。独立模拟验证单桶与堆叠水桶的扣除和退款，并用离线玩家及可取消的实体事件验证 100 轮嵌套掉落回收。未启动游戏客户端或服务端。

本机 IDEA MCP 对 11 个改动 Java 文件逐个执行 `get_file_problems(errorsOnly:false)`，最终错误、警告、弱警告均为 0，`build_project` 成功。记录见本机 `build/perf7-build.log`、`build/perf7-repeat-1.log` 至 `build/perf7-repeat-3.log`、`build/perf7-idea-inspections.log`、`build/perf7-idea-build.log`、`build/perf7/fluids.log` 和 `build/perf7/drops.log`。

## 2026-12-12 施工队列与材料访问

施工队列按编号区间处理连续目标，间断与重试位置继续按顺序排队。保留逐格截止检查、材料等待及流体阶段间隔。静态写入按首次与最终属性结算光照，按页索引同一来源的通知。取料先检查玩家主背包和其他随身槽，再枚举嵌套容器。流体拆卸复用玩家物品处理器。单件物品先查流体能力，堆叠物品仍用单件副本检查。见[各样本测量与限制](defensive-programming-audit.md#2026-12-12-连续施工与材料查找)。

Java 25 离线 `spotlessApply build spotlessCheck` 通过，351 组共 2,163 项，失败、错误和跳过均为 0。施工专项 12 组 57 项在三个独立 JVM 中均通过，覆盖队列中断与重试、跨区域通知索引复用、主背包耗尽后副手扣料与退款。本机 IDEA MCP 对 9 个改动 Java 文件使用 `get_file_problems(errorsOnly:false)`，错误、警告、弱警告均为 0，`build_project` 成功。记录见本机 `build/perf6-build.log`、`build/perf6-repeat-1.log` 至 `build/perf6-repeat-3.log`、`build/perf6-idea-inspections.log` 和 `build/perf6-idea-build.log`。未启动游戏客户端或服务端。

## 2026-12-12 结构建造与拆卸

全服仍按原配置分配施工时间，逐格检查截止时间。静态方块共用写入与通知方式，光照按区块内位置去重，邻居通知复用数组且按来源保序。预检后的拆卸直接按组逆序取出，搭建只对组内静态列再次排序。已提交的格子直接按物理组更新特效进度。玩家背包取料省去重复的模拟复制，嵌套物品处理器仍执行模拟提取。单个掉落实体直接回收，出现多份掉落才创建额外列表。

[结构施工吞吐对照](defensive-programming-audit.md#2026-12-12-结构施工吞吐对照)记录相同 10 ms 预算下的静态石头样本。未启动客户端或服务端，未测实际整合包 TPS 和生存模式吞吐。

Java 25 离线执行 `spotlessApply build spotlessCheck` 成功。351 组共 2,160 项测试，失败、错误、跳过均为 0。施工相关 12 组 54 项在三个独立 JVM 中均通过，覆盖高低边界、回滚后重新通知、组内支撑和拆卸逆序、玩家材料换槽与退款。本机 IDEA MCP 对全部 10 个改动 Java 文件逐一执行 `get_file_problems(errorsOnly:false)`，错误、警告和弱警告均为 0，`build_project` 成功。记录见本机 `build/perf5-final.log`、`build/perf5-repeat-1.log` 至 `build/perf5-repeat-3.log`、`build/perf5-idea-inspections.log` 和 `build/perf5-idea-build.log`。

## 2026-12-12 配方调度与大包传输

修正单步预算下已选工位无法继续准备的问题，覆盖检查点子阶段顺序、同键固定与加权产出、共享能源及溢出丢弃结算。固定资源按键采集，数量表和能源去重表按需创建。调度按共享资源分组，取消后释放排队作业的引用，已开始的作业仍等待真实退出。JEI 只为用到的转换器创建索引，复用同尺寸布局，九宫格合并提交。

研究总览区分行内容更新和数值增量。研究布局、状态、详情、编辑消息、仓室配置、控制器渲染、机器数据与 GUI 信息行按大小和实际收益选择 GZIP。资源仓和计算仓通过 AE 更新流同步设置与等级，存档仍保存完整库存。客户端和服务端必须同时升级。[审查与测量](defensive-programming-audit.md#分配量与传输量对照)记录了分配量、压缩收益与 CPU 开销。

Java 25 离线执行 `spotlessApply build spotlessCheck` 通过，351 组共 2,157 项测试，失败、错误和跳过均为 0。另用三个独立 JVM 各运行 62 组 430 项测试，全部通过。覆盖异步取消、结构重载、回滚、GZIP 与 JDK 互读、损坏数据、超 8 MiB 布局、乱序仓室配置和换级后旧库存失效。本机 IDEA MCP 对全部 37 个改动 Java 文件执行 `get_file_problems(errorsOnly:false)`，错误、警告和弱警告均为 0，`build_project` 成功。证据见本机 `build/perf4-verified.log`、`build/perf4-repeat-1.log` 至 `build/perf4-repeat-3.log`、`build/perf4-idea-inspections.log` 和 `build/perf4-idea-build.log`。未启动游戏，尚未测量实际联机带宽与帧耗时。

## 2026-12-12 配方事务与结构监听

结构协调器按生命周期查找注册项，方块变化按结构读取范围通知。配方分步检查按需分配事务集合，回滚确认绑定原批次。星能仓的存档更新移到服务端线程，魔力和源质仓减少重复访问。机器界面复用可见行，研究总览按索引更新，布局和遗忘预览支持长链。模型合批以四边形为单位，复用动画暂存空间。测量条件和结果见[配方与界面分配量对照](defensive-programming-audit.md#配方与界面分配量对照)和[结构注册核对耗时](defensive-programming-audit.md#结构注册核对耗时)。

新增 11 项测试，覆盖重复预留回滚和跨批次确认、监听范围和注册变更、星能线程归属、同槽配方切换、研究增量与 12,000 节点前置链、动画中断恢复和混合顶点批次。独立复测曾复现结构重载后未绑定新仓室的断言失败。单个检查分片耗尽 5 毫秒预算时状态仍为 `YIELD`。测试只在该状态下继续推进，并核对控制器身份、最终匹配状态和绑定结果。生产检查预算未调整。

Java 25 离线 `spotlessApply build spotlessCheck` 通过，351 个测试组共 2,143 项，失败、错误和跳过均为零。另用四个可用处理器和默认 JIT 在三个独立 JVM 中复测调度、事务、结构、仓室和客户端等 19 组，每轮 171 项全部通过。本机 IDEA MCP 对 37 个改动 Java 文件逐一执行 `get_file_problems(errorsOnly:false)`，最终错误、警告和弱警告均为零。`build_project` 构建成功，问题列表为空。

日志见 `build/perf3-final.log`、`build/perf3-repeat-1.log` 至 `build/perf3-repeat-3.log`、`build/perf3-idea-inspections.log` 和 `build/perf3-idea-build.log`。未启动游戏，整合包中的服务器耗时、内存峰值和实际渲染效果待实测。

## 2026-12-12 控制器与存储性能复查

控制器单独更新普通数据时跳过模型采集，按占用工位更新组件快照。存储批次减少身份表和排序缓冲区，ME 仓室按存储版本跳过空闲检查。计算机网络在供电、供给或服务准入使原计划失效时重新计算。研究总览复用前置顺序和成员进度，合并数据库查询，并修正无团队研究查看权限时仍发送其他成员等级的问题。结构匹配复用坐标，客户端按连续范围提交可见面并合并线框绘制。测量条件和结果见[控制器与存储分配量对照](defensive-programming-audit.md#控制器与存储分配量对照)。

新增 10 项行为测试，覆盖多宿主数据隔离、分批锁排序、ME 补货与回滚、计算机租用和供给、重叠切片、预览选面与线框颜色、4,096 层研究前置链、数据库选择和团队查看权限。扩展进程转移用例，验证注册新宿主后旧快照保持原有宿主数。

本机首次完整验证期间 Gradle 进程因原生内存不足退出。改用 Java 25、单个 Gradle 工作进程、1,200 MiB 构建堆上限与 Serial GC 后，离线 `spotlessApply build spotlessCheck` 通过。350 个测试组共 2,132 项，失败、错误、跳过均为零。以四个可用处理器和默认 JIT 在三个独立 JVM 中重复执行调度、存储、结构重载等 12 组测试，每轮 135 项全部通过。

本机 IDEA MCP 对 48 个改动 Java 文件逐文件执行 `get_file_problems(errorsOnly:false)`，最后一轮错误、警告和弱警告均为零，指定文件构建通过。日志见 `build/second-perf-complete.log`、`build/second-perf-repeat-1.log` 至 `build/second-perf-repeat-3.log`、`build/second-perf-idea-inspections.log` 和 `build/second-perf-idea-build.log`。未启动游戏，整合包运行时的 GC 停顿、每 tick 耗时和实际渲染效果待实测。

## 2026-12-12 并行调度与配方扫描

资源观察者在工位绑定和解除时可以查询本次变化后的共享用量。绑定失败释放线程计数并恢复工位。调度器按批次复用临时列表，分开处理任务结果发布和工作线程退出。配方目录跳过无外部筛选意见的二次遍历，固定输入输出检查按需收集共享存储，属性与组件查询跳过空内容。结构读取计划复用单格坐标索引，研究界面单片消息直接解码，JEI 跳过空说明和资源图标的中间列表。基线、测量方法和数据见[分配量对照](defensive-programming-audit.md#分配量对照)。

Java 25 离线构建和 Spotless 通过，350 个测试组共 2,122 项，失败、错误和跳过均为零。新增用例覆盖跨令牌取消、资源回调读取共享占用、拒绝绑定后重新准入。既有测试复验配方重载时的授权、超时后任务退出、资源回滚和结构重载。27 个改动 Java 文件经本机 IDEA MCP 逐文件全级检查，最终错误、警告和弱警告均为零，指定文件构建通过。日志为 `build/optimization-verified.log`、`build/optimization-idea-inspections.log` 和 `build/optimization-idea-build.log`。未启动游戏。

## 2026-12-11 JEI 环境条件单行与查询

默认配方页在底部为环境条件保留完整一行，同类条件共用一个槽位，提示框逐条显示配方声明和嵌套条件信息。各条件类型进入 JEI 物品列表，R 与 U 都查询该条件的原生配方输入索引。环境条件不参与样板录入。

Java 25 离线构建和 Spotless 通过，350 个测试组共 2,120 项全部通过。测试覆盖八种图标同排、同类条件提示以及 HEI 原生输入索引与 R 查询转发。六个 Java 文件经本机 IDEA MCP 全级检查，错误、警告和弱警告均为零，指定文件构建通过。日志为 `build/jei-environment-row-final.log`，游戏内显示和键鼠交互待实测。

## 2026-12-11 JEI 环境条件图标

Java 和 ZenScript 的群系、高度、时间、维度、月相和天气工厂向默认 JEI 配方页提供声明数据。图标排列在能量说明下方，悬停显示与开工检查一致的本地化条件。时间使用原版时钟，维度直接读取 `minecraft:textures/blocks/portal.png`，按客户端世界总刻循环绘制 32 帧。月相按配方允许值轮换。环境图标使用独立 JEI 类型，嵌套条件保留检查点或备选项的提示。

Java 25 离线 `build spotlessCheck` 通过，350 个测试组共 2,119 项全部通过。测试覆盖环境图标的位置、独立索引、月相名称和备选提示。10 个 Java 文件经本机 IDEA MCP 全级检查，错误、警告和弱警告均为零，指定文件构建通过。已核对发布 JAR 中的图集与双语资源。日志为 `build/jei-environment-verified.log`，游戏内渲染待实测。

替换维度图标后，已核对原版纹理为 16×512 像素。离线构建、Spotless 和 2,119 项测试通过。渲染文件经本机 IDEA MCP 全级检查，错误、警告和弱警告均为零，指定文件构建通过。日志为 `build/jei-dimension-portal.log`，游戏内动画待实测。

## 2026-12-11 魔力仓体积渲染

三类四级魔力仓继续使用 D 版方块和物品模型。仓内魔力使用 `H_window_rock` 的顶面和侧壁纹理，按已有的同步数据绘制一个顶面和四个侧面。液位在现有晶核底座之间升降，液体宽度沿用同级底座尺寸。侧壁从底部固定取样，液位变化时裁切上沿。液体统一提交给 Forge 的方块实体批次。

离线 `build spotlessCheck` 通过。349 个测试组共 2,118 项全部通过，覆盖实际顶点缓冲区中的液面升降、侧壁裁切和底部 UV 固定。发布 JAR 中的 96 个原有魔力仓资源逐字节匹配工作树，两张新增液体纹理与 H 版来源一致。四个 Java 文件经本机 IDEA MCP 全级检查，错误、警告和弱警告均为零，指定文件构建通过。离线预览为 `build/mana-volume-preview.png`，日志为 `build/mana-volume-final.log`。游戏内表现待实测。

## 2026-12-11 Ender IO 配方池

接入 Ender IO 5.3.72 和 EnderCore 0.5.78 的可选编译依赖，新增 16 个 Java 与 ZenScript 设备池。附魔器创建回调给出 `xpLevelCost`，灵魂绑定器创建回调给出 `xpPointCost`。设备映射和默认经验扣除方式见 [Ender IO 配方池](ender-io-recipe-pools.md)。

Java 25 离线 `build spotlessCheck` 通过。348 个测试组共 2,117 项全部通过，覆盖 SAG 独立概率、附魔等级成本和液态经验换算，以及可选模组缺失时的工厂加载与 ZenScript 回调编译。49 个 Java 文件和依赖脚本经本机 IDEA MCP 全级检查，错误、警告和弱警告均为零，指定文件构建通过。已核对发布 JAR 有 16 个 Ender IO 池类。构建日志为 `build/enderio-final.log`，游戏内运行待实测。

## 2026-12-11 本地定义与研究按需同步

PE 在常规注册结束后生成客户端本地结构预览和 HEI 配方快照。服务端仅加载和替换本端定义。机器成型及世界中的当前控制器状态仍由服务端提供。研究总览在窗口内同步可见布局、状态差量和所选研究详情，布局流按结束片完成。界面响应和编辑请求均取消固定 8 MiB 上限。仓室配置继续同步，同一修订复用编码结果。

Java 25 的离线 `build spotlessCheck` 与客户端、服务端运行测试模组打包通过。347 个测试组共 2,115 项通过，覆盖超过旧上限的布局和研究界面数据、连接切换后清理旧投影及控制器快照使用本地定义。39 个现存 Java 文件经 IDEA MCP 全级检查，保留脚本测试的两条既有警告，错误和弱警告均为零，指定文件构建通过。日志为 `build/local-catalog-verified.log`。游戏内联机与界面表现待实测。

## 2026-12-11 结构重载测试修复

发布测试中的 `queuedReloadCannotPublishUntilTheRealMatchingWorkerHasExited` 使用默认的 5 毫秒结构检查时间片和独立观察线程。调度延迟可能使检查在进入谓词前让出执行，观察线程随后等待超时。用例现在单独设置检查预算，并由实际匹配线程提交重载。匹配期间验证旧目录仍有效且发布回调未执行，随后验证回调在所有者线程运行、新目录安装且新结构重新配对到正确仓室。

结构重载专项测试通过。Java 25 限制为 2 个处理器，Gradle 使用 `--max-workers=1`，超时用例连续通过 5 次。相同条件下完整 `build spotlessCheck` 及客户端、服务端运行测试模组打包通过，346 个测试组共 2,135 项全部通过。修改文件经 IDEA MCP 全级检查，错误、警告和弱警告均为零，指定文件构建通过。日志为 `build/structure-reload-ci-focused.log`、`build/structure-reload-ci-repeated.log` 和 `build/structure-reload-ci-full.log`。发布运行测试待 CI 复验。

## 2026-12-11 专用服务端启动修复

发布运行测试把 Revo Font 和 Revo UI 从共用目录复制到专用服务端。Revo UI 的 Mixin 插件在转换 `CommandHandler` 时调用 Revo Font 的 `NfrMixinConfig`，缺少 ModularUI UF 3.3.0 提供的 `cc.sirrus.modernconfig.api.MixinConfig`，最终导致 `ServerCommandManager` 无法加载。三个模组改由同一个客户端依赖配置管理，开发客户端和 CI 客户端均一次装载三者。共用运行测试目录继续存放服务端和客户端都需要的模组。

Java 25 下 `build spotlessCheck` 通过，346 个测试组的 2,135 项测试全通过。已核对运行测试目录和生成的开发启动脚本，三个 JAR 只出现在客户端列表，共用目录有 24 个 JAR。客户端版 ModularUI UF JAR 包含所需类。两份 Gradle 脚本经 IDEA MCP 全级检查，无错误和弱警告，`extra.gradle` 保留两条已有的返回值检查警告。IDEA 指定文件构建通过。日志为 `build/ci-client-mod-staging.log` 和 `build/ci-client-mod-staging-final.log`。专用服务端启动仍待 CI 复验。

## 2026-12-11 机器主页面信息行

默认机器界面提供 `MachineGuiInfoEvent`。声明机器时可按事件类注册，也可按已声明机器 ID 注册追加行。服务端在容器读取点收集当前查看者的内容，通过 AE 文本包同步。客户端按字体换行，正文超过可见行数时启用独立 AE 滑块。见[主页面信息行](machine-gui.md#主页面信息行)。

Java 25 与 AE2S 1.1.5 的离线 `build spotlessCheck` 通过。346 个测试组的 2,135 项测试全部通过，覆盖事件派发顺序、AE 文本编解码、ZenScript 注册和滑块交互。12 个 Java 文件经 IDEA MCP 全级检查，错误、警告和弱警告均为零，指定文件构建通过。构建日志为 `build/machine-gui-info-verified.log`。游戏内显示待实测。

## 2026-12-11 AE2 Supergiant 配方池

接入 12 个 Java 和 ZenScript 配方池，读取 AE2S 或 Forge 注册内容。压印区分可复用模板和压制材料，水晶装配保留原生长整数量，水晶修复失败时只保留燃料消耗。液体转化检查原生流体，爆炸转化为每组量子奇点生成独立频率，无法转换为库存材料的熵变世界状态可交给创建回调。

物质聚合使用 AE2S 配置的产出阈值与容量元件，分别提供物品和流体输入。石英切割按实际投入结算刀具磨损和容器返还，存储元件升级保留 NBT，拆解要求元件为空并返还升级卡。回调签名、能耗和设备执行规则见 [AE2 配方池](ae2-recipe-pools.md)。

Java 25 下 AE2S 1.1.3 和 1.1.5 的离线 `build spotlessCheck` 均通过，两版各有 344 个测试组与 2,132 项通过的测试。回归覆盖 AE 注册表延迟读取和筛选、压印模板保留、水晶修复失败、石英切割材料组重叠、实际元件 NBT、量子奇点并行及 ZenScript 工厂。44 个 Java 文件经 IDEA MCP 全级检查，两个脚本测试的已有警告保留，指定文件构建通过。日志为 `build/ae-pools-v1.1.3.log` 和 `build/ae-pools-v1.1.5.log`。游戏内运行待实测。

## 2026-12-11 生命源质仓模型分离

M2 仓体和宝珠使用独立模型。方块状态始终选用仓体，按槽位同步的等级叠加一种宝珠外观。仓体 36 面，宝珠 108 面，方块物品只显示仓体。原生和第三方气血宝珠都从 `IBloodOrb` 获取实际等级，外观限制在 1 至 6 级。见[生命源质仓](blood-magic.md#生命源质仓)。

用 Minecraft 1.12 的方块状态解析器和模型烘焙器对比修改前模型与发布 JAR，六阶世界模型、空仓和物品模型的顶点、UV、贴图及各侧剔除结果一致。离线 `build spotlessCheck` 通过，343 个测试组共 2,122 项测试全部通过，含第三方宝珠入仓、取出和客户端外观同步。8 个现存的修改或新增 JSON 经 IDEA MCP 全级检查，错误、警告和弱警告均为零。日志为 `build/life-essence-orb-model-build.log` 和 `build/life-essence-orb-model-bake.log`。游戏内待实测。

## 2026-12-11 星辉魔法配方池补充

祭坛、注魔器、研磨台和星光转化新增 Java `withDetails` 和 ZenScript `createWithDetails`，保留既有两参数回调。祭坛升级消耗原阶祭坛物品并产出目标阶祭坛。已知的水晶工具、透镜、聚能水晶和装备升级根据实际投入计算产物。注魔器调用原生水晶工具充能逻辑。额外模组依赖原生方块实体的配方由详细回调定义产物。

新增 Java 和 ZenScript 光井配方池，读取原生及脚本注册表。光井每批结算 20 tick 的等效仓室星能，按原生破碎概率计算催化剂存活时间、产液量和返还物品。五类池的回调参数及光井的批次规则见[星辉魔法配方池](astral-sorcery.md#导入设备配方)。

Java 25 与 AE2S 1.1.5 的离线 `build spotlessCheck` 通过，343 个测试组共 2,122 项测试全部通过。日志为 `build/astral-pools-final.log`。测试覆盖未知世界产物的显式适配、实际投入的水晶属性、光井破碎当 tick 的产液、五个 ZenScript 工厂和无星辉依赖的类加载。20 个 Java 文件经 IDEA MCP 全级检查，没有错误和弱警告。方块元数据转换和脚本测试共保留四条已有警告，IDEA 指定文件构建通过。游戏内运行待实测。

## 2026-12-11 植物魔法配方池

新增花药台、纯净雏菊、符文祭坛、普通魔力灌注、炼金、炼造、缩小花朵、精灵交易、植物酿造、泰拉凝聚板、凝矿兰、炎矿兰和异构花的 Java 与 ZenScript 导入池。来源注册表在首次读取时枚举。花药台保留种子名称、花材匹配和水的消耗。魔力池消耗 AE 魔力并保留催化方块。凝矿兰和炎矿兰保留矿物词典权重，异构花按控制器所在群系调整石材权重。入口为[植物魔法配方池](botania-mana.md#导入配方池)。

创建回调按设备提供水、魔力、方块状态、时长、药剂及权重数据。纯净雏菊的自定义世界行为交给导入回调。回归覆盖花药台的材料和种子、魔力灌注与催化方块、纯净雏菊的状态转换、凝矿兰的原生词典候选及真实 ZenScript 入口。

Java 25 与 AE2S 1.1.5 的 `build spotlessCheck` 通过，343 个测试组共 2,119 项测试全部通过。日志为 `build/botania-pool-final.log`。47 个 Java 文件经 IDEA MCP 全级检查，没有错误和弱警告。两处方块元数据转换各有一条 Minecraft 弃用警告，`ZenRecipeBridgeTest` 保留两条已有警告。IDEA 对修改文件的构建通过。游戏内运行待实测。

## 2026-12-11 血魔法配方池

新增血之祭坛、炼金桌、灵魂熔炉、炼金法阵、束缚法阵、献祭合成和活化盔甲降级的 Java 与 ZenScript 导入池。各池延迟读取血魔法原生注册表，回调分别提供阶位、LP、消耗速率、意志、法阵纹理、生命值和仪式参数。祭坛、炼金桌、灵魂熔炉和固定产物的法阵可直接转换。依赖原世界效果的条目由回调定义机器内的消耗或产物。献祭合成没有公开枚举方法，经原生注册表字段读取，访问失败时报告错误。

血之祭坛和炼金桌使用生命源质需求，灵魂熔炉使用默认恶魔意志，支持零消耗的存量要求。回归覆盖原生注册表的祭坛与献祭配方、创建回调筛选及修改、物品候选匹配、顺序变化后的稳定 ID、意志库存检查，以及无血魔法时加载导入池和实际 ZenScript 编译。

Java 25 与 AE2S 1.1.5 的离线 `build spotlessCheck` 通过，342 个测试组的 2,114 项测试均通过。日志为 `build/blood-recipe-final.log`。30 个 Java 文件通过 IDEA MCP 全级检查，`ZenRecipeBridgeTest` 保留两条已有警告。IDEA 对修改文件的构建通过。游戏内运行待实测。

## 2026-12-11 仓室与界面的 AE 基类复查

核对了本项目具体界面、容器、仓室方块、方块物品和方块实体的继承及注册入口。生命源质仓与星能仓界面均直接继承 `AEBaseGui`，容器均直接继承 `AEBaseContainer`。生命源质仓改用 `AppEngSlot` 和 AE 原生库存适配器处理宝珠槽，空槽提示交由 AE 槽位绘制。星能仓星图的悬停判断以界面位置为基准，绘制结束后恢复背景纹理与混合状态。控制器通过 AE 容器注册玩家背包槽位。

星能输入仓与输出仓改用 `HatchBlock`、`PrototypeBlockItem` 和 `AEBaseTile`。保留星辉魔法的节点注册、链接工具、方块实体 ID、节点类型 ID 及旧版星能和链接字段。新增回归覆盖 AE 更新包同步链接、星辉原生节点的加入、链接和拆除，以及区块卸载后继续使用原有节点。游戏内星图与光束显示待复验。

在独立检出中使用 Java 25 和 AE2S 1.1.3、1.1.5 分别执行 `build spotlessCheck`，每次均通过 341 个测试组的 2,112 项测试。1.1.5 同时完成 `stageRuntimeTestMods`。9 个修改的 Java 文件经 IDEA MCP 全级检查，错误、警告和弱警告均为零。主工作区的并行格式化改动在 `RecipeEvents.java` 引入非法前向引用，IDEA 项目构建因此失败。独立检出的验证日志为 `build/ae-bases-1.1.3.log` 和 `build/ae-bases-1.1.5.log`。

## 2026-12-11 星能仓物品注册修复

GitHub Actions 的专用服务端在星能仓物品注册阶段抛出 `ClassCastException`。星能仓是星辉魔法的原生网络方块，先前被传给需要 `AEBaseBlock` 的 `AEBaseBlockItem` 构造器。现在输入仓和输出仓均注册基于原版 `ItemBlock` 的 `StarlightHatchItem`，沿用方块注册 ID、翻译键和 JEI 原生绘制接口。AE 方块物品构造器的参数类型收紧为 `AEBaseBlock`。

回归测试调用实际的星能仓物品注册入口，核对两种物品对应的方块、注册 ID 和翻译键。Java 25、AE2S 1.1.5 的完整构建与 Spotless 检查通过，341 个测试组的 2,111 项测试均通过。CI 使用的 `stageRuntimeTestMods` 已生成包含新物品类的发布模组集。4 个 Java 文件经 IDEA MCP 全级检查零诊断，IDEA 项目构建通过。验证日志位于 `build/astral-item-registration-final.log` 和 `build/astral-item-runtime-stage.log`。远端专用服务端测试待复验。

## 2026-12-11 Circulation Flow Networks 能源仓

开发环境引入 Circulation Flow Networks 1.3.6 的 Forge 1.12.2 构件，CurseForge 项目 ID 为 1519385，文件 ID 为 10050424。检测到该模组时，PE 在预初始化阶段注册能源仓处理器。Circulation Flow Networks 在后初始化阶段冻结处理器注册表。PE 的注册优先级高于通用 FE 和 EU 处理器。

输入仓作为接收端，输出仓作为发送端，混合仓作为双向存储。读写委托给 PE 原生能源传输接口，沿用仓室容量、配置限速、配方预留和存储锁。每个服务端 tick 分别记账，两侧读取各自的仓内余额。处理器从方块实体上获取当前存储，仓室重新配置后随之使用新存储。见[能源兼容](mod-compatibility.md#能源仓)。

Gradle 解析到文件 10050424，发布 JAR 包含 PE 处理器。专项测试用真实 Circulation Flow Networks 注册表验证选择顺序，实际收发超过 `Integer.MAX_VALUE` 的能量，并覆盖混合仓两侧余额、每 tick 限额、配方预留及仓室失效。AE2S 1.1.3 和 1.1.5 的 Java 25 离线构建、Spotless、客户端启动准备与各 2,110 项测试均通过。5 个 Java 文件和 Gradle 依赖文件的 IDEA MCP 全级检查零诊断，IDEA 项目构建通过。日志见 `build/flow-networks-1.1.3.log`、`build/flow-networks-1.1.5.log` 及 `build/flow-networks-dependency.log`。游戏内无线节点连线待实测。

## 2026-12-11 生命源质仓 M2 模型

采用用户提供的 M2 封核式模型。外壳的 32 个共面片合并到六个方向，贴图透明区保留开窗。宝珠两层端面合并后保留侧壁几何。空仓由 62 面降至 36 面，装球由 182 面降至 144 面，六阶装球外观共用一套几何。方块物品显示空仓。宝珠进出槽位时通过 AE 更新包同步外观，读档从已有槽位恢复外观。见[生命源质仓](blood-magic.md#生命源质仓)。

从发布 JAR 解析七种状态、物品模型和贴图。原压缩包与发布 JAR 的每种状态各渲染 16 个角度，112 组离线对照逐像素一致。AE2S 1.1.3 和 1.1.5 的 Java 25 离线构建、Spotless 及各 2,108 项测试通过。专项回归覆盖槽位模拟和实际写入、AE 外观同步和取出后恢复空仓。IDEA MCP 对 4 个 Java 和 10 个 JSON 执行全级检查，保留一条 Minecraft 1.12 方块状态查询接口的弃用警告，项目构建通过。游戏内光照与相邻方块剔除待复验。另更新了[剩余兼容](mod-compatibility.md#mmce-与-gugu-剩余兼容)。

## 2026-12-11 防御性检查与临时分配复查

复查机器、配方与调度、资源与能源、结构、研究与网络、客户端和模组兼容。工作槽批次及扫描直接消费已捕获的数据，原生收发直接取得预留令牌，结构匹配按坐标复用已捕获的区块可用状态。世界模型和结构预览复用绘制集合，研究界面只在悬停页签时统计进度。模组兼容减少仓室查询、星能采集、配方导入和 ZenScript 转换中的临时对象。生产 Java 已清除普通 Stream 调用。见[审查记录](defensive-programming-audit.md#2026-12-11-运行路径复查)。

Java 25 下分别以 AE2S 1.1.3 和 1.1.5 运行离线 `build spotlessCheck`，每套依赖均通过 340 个测试组的 2,107 项测试，失败、错误和跳过均为零。IDEA MCP 全级检查覆盖 35 个修改过的 Java 文件，错误和弱警告均为零，保留 2 条 Minecraft 1.12 原生接口弃用警告。IDEA 项目构建通过。日志位于 `build/defensive-audit-1.1.3.log` 和 `build/defensive-audit-1.1.5.log`。游戏内的耗时与分配量尚无实测数据。

## 2026-12-11 星辉魔法星能仓与配方池

接入 Astral Sorcery 1.10.27。星能输入仓从可见天空或原生星光束补充余额，星能输出仓通过原生连接工具和传输网络供光。星能点数随仓室保存，通过独立需求结算，不注册 AEKey。多仓预留纳入同一配方阶段，星座出现检查使用控制器上方的位置，聚焦检查使用输入仓最近收到的光束。

输入、输出的方块和物品模型叠加原生普通水晶石和天体水晶石图标。共享外壳几何也用于恶魔意志仓。星能仓用 AE 容器同步余额、容量和当前星座，沿用 PE 仓室背景，以原生星图渲染器绘制窗口。普通星能变化仅标记仓室数据为已修改，打开的容器再同步变动字段。JEI 自动注册独立星能材料。

新增祭坛、注魔器、研磨台和星光转化导入池。Java 与 ZenScript 可分别创建各池，首次读池才枚举原注册表并执行创建回调。已转换祭坛材料和条件、注魔液池的概率消耗、光束成本与研磨的实际结果。需要原设备方块实体计算动态产物或原地升级的记录会打印跳过原因。见[星能仓与配方池](astral-sorcery.md)。

使用 Minecraft 模型烘焙验证两个星能仓的方块和物品模型，可从原生模组 JAR 解析水晶图标。发布 JAR 包含仓室模型与资源引用。AE2S 1.1.3 和 1.1.5 环境下 Java 25 离线 `build spotlessCheck prepareClientRun` 均通过，340 个测试组共 2,107 项测试全部通过。专项测试覆盖多仓扣料和失败补偿、原生仓室 NBT 加载、星光转化元数据和成本、研磨实际产物，以及 ZenScript 和 JEI 显示数据。构建记录在 `build/astral-final-baseline.log` 和 `build/astral-final-workspace.log`。按用户要求暂跳过 IDEA 检查，原生界面和世界光束待实机复验。

## 2026-12-11 恶魔意志仓图标叠层

恶魔意志输入仓和输出仓共用普通机械外壳及图标几何，四个侧面独立叠加血魔法的灵域测量仪贴图。输入和输出各引用 PE 已有的对应指示灯。图标面略高于外壳，受相邻实心方块剔除。方块和物品模型共用这一几何。已移除原合成 PNG，构建产物通过资源引用访问已安装血魔法的图标。见[恶魔意志仓](blood-magic.md#恶魔意志仓)。

通过 Minecraft 的 `ModelBlock` 和 `FaceBakery` 验证两个方块及其物品模型、侧面剔除方向和贴图继承。确认正式、开发和源码 JAR 均未收录旧合成 PNG 或血魔法图标。离线 `build spotlessCheck` 和 2,102 项测试通过。五个模型 JSON 经本机 IDEA MCP 全级检查，错误、警告和弱警告均为零，IDEA 项目构建通过。构建日志见 `build/demon-will-overlays.log`。

## 2026-12-11 魔力仓 D 版模型与液面

以 `mana_hatch_batches.zip` 的 `D_cage` 为基础，输入、输出和交互仓同级共用一份几何。外框和立柱内侧的分段面合并为镂空贴图上的连续面。移除晶核尖端与主体相接的面，二级和四级也移除尖端与底座相接的面。辉光面按可见区域裁剪，外边界的辉光随相邻实心方块剔除。一级与三级各保留 52 个面，二级与四级各保留 50 个面，原稿每款 70 个面。12 款模型合计从 840 个面减至 612 个，减少约 27%。

内部液面采用 Botania 魔力池的 `manaWater` 动态纹理，支持其 `manaPool` 着色器及配置开关。液面读取仓室已有的客户端同步数值，按存量与容量的比值在两块晶核底座之间升降。底座宽度随等级匹配，空仓跳过绘制，超容余额按满仓显示。渲染结束后恢复着色器、贴图绑定、颜色、混合、剔除和照明状态。见[魔力仓](botania-mana.md)。

以 D 版压缩包为基准，逐面核对 12 款模型的贴图取样、可见像素、晶核接合面和方块及物品模型引用。使用 Minecraft 的 `ModelBlock` 和 `FaceBakery` 解析模型继承、检查贴图并实际烘焙 612 个有效四边面，发布 JAR 包含 96 个魔力仓资源。Java 25 离线 `build spotlessCheck` 通过，338 个测试组共 2,102 项测试，失败、错误和跳过均为零。IDEA MCP 对 72 个 Java、模型和纹理元数据文件执行全级检查，错误、警告和弱警告均为零，项目构建通过。构建日志为 `build/mana-hatch-optimized.log`。游戏内液面、光照和辉光待复验。

## 2026-12-11 血魔法仓与配方

生命源质仓从绑定宝珠读取 UUID，按血魔法世界存档直接消耗或补充灵魂网络的 LP。相同 UUID 的仓室共用配方预留，网络主人离线时也可运行。仓室使用 `AEBaseGui`，中央槽接受已绑定宝珠并支持 Shift 转移。空槽以 50% 不透明度绘制贤者气血宝珠，界面同步显示当前 LP 和所插宝珠的容量。仓室方块沿用普通机械外壳。

恶魔意志输入仓和输出仓分别读写原生区块意志，同一区块内同一种意志共用配方预留。输入可指定抽取后的保留量，输出可指定释放后的上限。两种仓室分别采用合入 PE 外壳的单张面板纹理。气血和恶魔意志使用独立配方需求，无须 AEKey。Java 和 ZenScript 入口及 JEI 图标用法见[血魔法仓与配方](blood-magic.md)。

Java 25 离线 `spotlessApply build spotlessCheck prepareClientRun` 通过，338 个测试组共 2,102 项测试，失败、错误和跳过均为零。专项测试覆盖本地存档离线网络、配方预留和回滚、区块意志限制、宝珠槽操作及实际 ZenScript 编译和 JEI 材料生成。构建日志为 `build/blood-magic-final.log`。

Gradle 同步后，在本机 IDEA MCP 对 31 个改动文件执行全级检查，项目构建通过，构建问题列表为空。逐文件检查报告 16 项错误级别诊断、5 项警告和 0 项弱警告。既有脚本测试占其中 15 项多余限定符检查与 5 项警告。剩余 1 项来自 `AEBaseGui` 的 `isMouseOverSlot` 方法，现有能源仓界面报告同一诊断。游戏内界面和原生网络交互待复验。

## 2026-12-10 神秘时代源质仓

按神秘时代源质库的多种源质与总容量行为实现单级输入仓和输出仓。两类仓室各自保存一份按 AEKey 计数的库存，默认容量 256 点，配方和管道与 AE 外部存储共用余额和预留。施法器或 AE 扳手可调整唯一接口的六向朝向。标签过滤新写入和输出仓的对外供给，既存的其他种类仍保留。块状态引用已有的材料仓模型。

使用 CurseForge 项目 1776548 的 Thaumic Energistics Supergiant 2.3.0。安装时使用其源质 Key，仅安装 Thaumcraft 时注册同类型 ID、同 NBT 字段与同包体的内部 Key，以及 AE 的安瓿和源质罐处理方式。Java 和 ZenScript 通过通用资源工厂取得源质。见 [神秘时代源质仓](thaumcraft-essentia.md)。

Java 25 离线 `spotlessApply build spotlessCheck` 通过，336 个测试组共 2,098 项测试全部通过。专项测试覆盖真实 TC 管道混存、六面接口、AE 端口、类型与容量过滤、配方预留、旧库存补偿、存档及真实兼容 JAR 双向解码。21 个代码、配置和资源文件经本机 IDEA MCP 全级检查，错误、警告和弱警告均为零，IDEA 项目构建通过。构建日志为 `build/essentia-final.log`，游戏内交互待复验。

## 2026-12-10 魔力仓森林法杖绑定

魔力输出仓和交互仓通过 Botania 原生森林法杖接口选择和绑定目标。可绑定同一世界内 6 格以内的魔力收集器或支持火花接口的接收方块。潜行用功能模式解除绑定，绑定时检查仓室和目标的方块编辑权限。坐标随仓室保存并同步给客户端，目标区块卸载时跳过传输。绑定目标优先接收，剩余魔力供给相邻发射器。扣除量以实际接收量为准，已被配方预留的魔力不可用。见 [绑定供魔](botania-mana.md#绑定供魔)。

Java 25 离线 `spotlessApply build spotlessCheck` 通过，335 个测试组共 2,093 项测试全部通过。专项测试调用真实森林法杖，覆盖绑定、超距拒绝、接收方部分接收、配方预留、目标卸载和恢复、NBT、客户端同步及解除绑定。三个 Java 文件经本机 IDEA MCP 全级检查，错误、警告和弱警告均为零，项目构建通过。构建日志为 `build/mana-wand-final.log`，游戏内交互待复验。

## 2026-12-10 配方催化剂

增加 `RecipeRequirements.CATALYST` 及 Java、ZenScript 工厂。用通用输入仓预留第一种足量的 AEKey 候选，同一进程的并行共用一份数量。命中后在 START 普通用量捕获前应用修改器。扣料概率只决定是否提交预留。现有选择效果存档保存命中索引、属性和需求覆盖，读档按实际已安装的效果恢复。开工回滚、结束和取消沿用对应的效果清理。JEI 显示催化剂候选及提示，加工样板只写基础配方。见[催化剂](recipes.md#催化剂)。

资源覆盖可修改概率百分比，能量覆盖可修改四阶段数量。旧构造方法和旧存档仍使用原有字段，缺少新增字段时继承基础值。

Gradle 完整构建和 Spotless 检查通过，335 个测试组共 2,092 项测试全部通过。专项测试覆盖首次取足候选、开工材料和启动能量修改、探测与异常回滚、并行共用、恢复效果、JEI 样板和 ZenScript 声明。18 个改动代码与语言文件经本机 IDEA MCP 全级检查，新代码无诊断，IDEA 项目构建通过。既有脚本测试保留 15 条限定符检查和 5 条警告。构建记录见 `build/catalyst-final.log`。

## 2026-12-10 配方环境条件

Java `EnvironmentConditions` 和 ZenScript `Requirement` 提供群系、高度、时间、维度、月相、天气六类工厂。条件复用配方准入与开工检查，需要方块坐标时使用控制器所在位置。条件未满足时返回可重试的本地化提示。时间支持范围跨过第 0 刻，天气使用控制器所在世界的晴天、降雨和雷暴状态。见[环境条件](recipes.md#环境条件)。

完整 Gradle 构建和 Spotless 检查通过，334 个测试组共 2,087 项测试全部通过。新增测试覆盖控制器坐标、开工时重新检查天气变化、跨日时间范围、月相切换和真实 ZenScript SDK 调用。构建记录见 `build/environment-conditions.log`。七个改动文件经本机 IDEA MCP 全级检查，新代码无诊断，IDEA 项目构建通过。既有脚本测试保留 15 条限定符检查和 5 条警告。

## 2026-12-10 植魔魔力输出仓与交互仓

增加四级 `mana_output_hatch_N`，用普通资源输出接收配方魔力产物，和同级输入仓共用 `mana_hatches.cfg`。核对 Botania r1.10-364.4 的 `TileSpreader`，发射器从六面相邻的魔力池取魔力。输出仓按发射器剩余空间主动传输，先从同一资源缓冲区扣除可用量，再向相邻发射器充能。传输避开无效或未加载的邻居，以及尚处于配方预留中的魔力。保存、拆卸回收和森林法杖显示沿用现有仓室实现。旧输入仓存档缺少方向字段时仍按输入仓读取。

增加四级 `mana_mixed_hatch_N`。资源能力的输入与输出返回同一个存储对象，脉冲、火花和发射器同样访问这份余额。存档只保存一份仓室内容，读档后两侧仍共用一份存储。

降低容量后保留已存魔力，新增插入和配方输出预留使用配置的容量。现有余额降至配置容量以下后，补充的魔力仍受同一限制。四级外观顺序记录为活石、魔力钢、源质钢和泰拉钢，模型待制作。见 [魔力仓](botania-mana.md)。

Java 25 离线 `spotlessApply build spotlessCheck` 成功，333 个测试组共 2,084 项测试全部通过。专项测试调用真实 Botania 发射器的魔力接口和实际配方阶段，验证相邻充能、预留保护、降低容量后的余额保留，以及交互仓单槽读写和存档恢复。10 个改动文件经本机 IDEA MCP 逐一全级检查，错误、警告和弱警告均为零，IDEA 项目构建成功。构建日志为 `build/botania-hatches-final.log`。游戏内传输待复验。

## 2026-12-10 植魔魔力输入仓与资源 Key

开发构建引入 Applied Botanics Supergiant 1.1.0（CurseForge 项目 1773712，文件 9372889）和 Botania。AppBot 加载时使用其已注册的魔力 Key。仅加载 Botania 时，PE 注册包内 `appbot:mana` Key、AE 容器与传输处理器及客户端渲染。真实 AppBot Key 与内部 Key 的资源 ID、NBT 和包体双向读取已纳入测试。Java 和 ZS 可获取当前环境的魔力和 Mekanism 气体 Key，并用于普通配方资源。

四级魔力输入仓共用现有资源输入存储，接收魔力脉冲和火花传输。容量固定默认值写入 `config/prototype_eng/mana_hatches.cfg`，服务器负责保存与同步。森林法杖使用原生魔力条查看余额，右键额外发送聊天消息。按当前要求删除本轮 Blockbench 工程、预览、模型及贴图，仓室方块和物品的外观待重做。接口与配置见 [植魔魔力输入仓](botania-mana.md)。

Java 25 离线 `spotlessApply build spotlessCheck` 成功，332 个测试组共 2,081 项测试全部通过。新增测试覆盖真实 AppBot Key 双向编解码、两种 Key 下的仓室模拟和提交，以及四个 ZS 资源工厂的实际脚本编译。构建记录见 `build/botania-build-final.log`。本机 IDEA 对 21 个改动文件逐一全级检查，新增代码无诊断，项目构建成功。既有配方脚本测试保留 15 条限定符检查和 5 条警告。游戏内法杖交互、火花传输和 AE 导入待复验。

## 2026-12-10 能源模组、Mekanism 气体与配方失败进度

能源仓接入 Flux Networks 的原生 `long` Point/Plug 接口及主动送电、IC2 Experimental 的 EU 电网及原生注册事件、CoFH Redstone Flux 的被动接口和主动收发。各接口共用原方向余额、预留和外部限额。IC2 对输出报价保留余额，实际抽取后释放未取部分。用法见 [能源模组兼容](mod-compatibility.md)。

仅安装 Mekanism 时，PE 注册包内气体 Key、通用库存、容器、AE 传输和客户端展示处理，类型 ID 为 `mekeng:gas`。检测到 MEKEng 时跳过整套注册。使用实际 Mekanism CE Unofficial 和 MEKEng 1.2.1 原构件对照两个气体身份，资源 ID、计量元数据、原生 NBT、AE 通用 NBT 和包体字节一致，双向解码通过。记录在 `build/mek-compat-check/compare.log`。

Java 和 ZS 失败事件增加清零、倒退和设置重试进度。仅在运行阶段拒绝并完成回滚且保留进程时更新进度。成功 tick 数、已结算的进度检查点与跨配方归一化 FE 保留。实际回退和恢复、跨配方耗能与真实 ZS 调用已纳入测试。用法见 [类型化配方事件](recipes.md#类型化配方事件与原生消息)。

Java 25 离线 `spotlessApply build spotlessCheck` 成功，331 个测试组、2,078 项测试，失败、错误、跳过均为零，见 `build/compat-build-final.log`。本机 IDEA 对 32 个文件逐一全级检查，31 个无诊断。既有 ZS 测试文件的 15 条限定符检查和 5 条警告均位于本轮改动之外。IDEA 项目构建成功。实际游戏内的能源网络、气管和 JEI 显示待复验。

## 2026-12-10 Applied Flux FE Key 能源输入

按用户恢复的兼容需求接入 Applied Flux Supergiant，使用 CurseForge 项目 1779410、文件 9402938 的正式 1.0.0 Jar。依赖为可选编译与开发运行，生产包不内嵌，保留 after:appflux 加载关系。CommonProxy 在 postInit 确认附属已加载后初始化 integration.appflux，沿用附属注册的 FluxKeyType 和 FluxKey.of(EnergyType.FE)，数量 1 对应 1 FE。

HatchCapabilities.findEnergyInput 优先返回有效的原生能源输入，随后通过同侧 RESOURCE capability 的实际 input 缓存取得 FE 视图。结构 energy_input_hatch 查询和控制器仓室发现共用入口，支持外部 ResourceHatch。混合仓输出和普通输出不参与能源输入，直接使用原 ResourceStorage 的数量、锁、版本、模拟、提取及预留 token，不保存额外能量余额。

EnergyInput.resourceStorage 标识共享资源缓存，MachineHatches 形成时将独立能源输入排列在共享资源输入之前，同类来源保留原顺序。纯独立来源不复制列表，混合顺序需要调整时才生成新列表。该顺序避免能源需求先占用 FE 材料而使本可由独立能源仓支持的配方失败，配方需求的原类型排序和提交/补偿流程不变。视图使用弱键和弱值按仓室身份缓存，结构保有视图时重复发现返回同一实例；输入替换或来源失效后旧视图不再取能。单 key 快照复用原存储实现，预留不复制整份库存。

7 项专项行为测试通过，覆盖无独立能源仓的实际成型、扫描和配方完成，混合仓输入输出隔离、侧面限制和原生能力优先，FE 与普通材料共存、FE 材料与能源共用余额、重复来源去重、预留失败回滚与过期快照、超过 int 的模拟及实际部分提取、实际 FluxKey NBT 往返和来源替换。隔离类加载器排除全部附属类后，公共生命周期和原生 FE 操作仍可使用。测试使用正式 Jar 的开发映射结果；没有创建模拟 FE Key。

最终 Java 25 离线完整 build、Spotless 通过，331 个套件、2,074 项测试，失败、错误和跳过均为零。8 个 Java 与 dependencies.gradle 均经本机 IDEA MCP errorsOnly:false 检查，错误、警告和弱警告均为零；最终 IDEA build_project 成功且 problems 为空。证据为 build/appflux-tests.log、build/appflux-build.log。未启动游戏，实际 AE 网络导入、界面同步、拆装与存档重进仍需游戏内复验。用法见 [Applied Flux](applied-flux.md)。

## 2026-12-10 标准机器自动装配与恢复

MachineTypeRegistry 在运行定义整批校验时，为未注册专用装配的机器生成 MachineAssembly.defaults(type)。机器类型声明 processing(source, limits) 使用 MultithreadController，crossRecipeProcessing(source, limits) 使用 CrossRecipeController；自动声明工作槽和扫描器，工作槽通过 following 延后取得同一配方源的 codec，扫描器读档时重建。配置阶段不执行组件工厂。显式装配优先，类型声明的默认配置仅补充尚未指定的绑定。

类型支持 instanceFactory、component(type, codec) 和 recreated(type)，自定义控制器的新建与恢复使用同一工厂。未声明保存方式的自定义组件继续报错，禁止按无状态处理；内置机器 Data 组件自动绑定标准 codec。默认 saveRevision 为稳定的 "1"，不随模组版本变化；现有显式 revision、工作槽格式和注册入口保留。已有机器迁移至自动方案必须保留修订、组件 ID 和工位布局，不能直接改版本标记。

ZS processing 改用同一 Java 配置，删除重复工作槽保存绑定；新增 register()，默认使用 "1"，register(revision) 保留原行为。api.md、ZS 参考和完整 Java 示例同步更新，普通配方机器不再注册运行装配。

验证：Java 25 离线完整 build、Spotless 通过，329 个套件、2,067 项测试，失败、错误和跳过均为零。新增行为测试覆盖两种控制器的实际准入、进度保存、扫描器重建和恢复后完成，自定义组件保存与临时组件重建、显式 codec 覆盖，以及自定义控制器工厂的新建和恢复。既有注册测试改为验证自动方案与显式方案共同发布、非法定义失败后重新提交。

8 个改动 src Java 经本机 IDEA MCP errorsOnly:false 检查，错误、警告和弱警告均为零，最终 IDEA build_project 成功且 problems 为空。docs 中 Java 示例被 IDE 排除，使用实际开发类路径及 javac 25 编译通过。首次完整构建与 IDEA 构建同时写 class 目录导致测试编译缺文件，改为顺序执行并强制重新编译后通过。证据为 build/automatic-assembly-build.log 与 build/automatic-assembly-tests.log。补丁发布版本为 v0.1.3，版本继续从 Git 标签派生。下一步游戏内复验实际机器保存重进与配方继续执行。

## 2026-12-10 模组资源目录发现与资源包翻译

新增公共侧ModResourceRegistrationEvent，模组通过register(modId)一次声明资源来源；仅检查声明ID对应的Forge ModContainer.getResource()，不遍历所有模组。共用同一资源来源的声明合并为一个路径。ModResources只扫描这些Jar或开发资源目录，structures与research分别按需要读取，一次访问在同一ZipFile内枚举、排序并直接用Reader解析文件，读取完成后关闭。按用户最后指示自行扫描目录，没有接入或新增Mixin扫描。

约定目录为assets/<namespace>/prototype_eng/structures/**/*.json和prototype_eng/research/{data,<语言>,pages}/。结构ID继续取自JSON；研究ID取命名空间及文件相对路径，分页ID取pages中的文件名。删除逐文件的ResearchRegistrationEvent.contents()、MachineRuntimeRegistrationEvent.structureResource()与JsonResource接口。模组只声明来源，研究规则及机器类型、装配仍沿原Java/ZS注册。重复内容、分页或结构ID会报告来源，配置分别按字段或整结构覆盖。

ResearchContentResources保存一次完整解析结果，正常查询不扫描文件。ServerResearchCatalog的新会话及reload重新读取已声明来源并构造候选loader，全部基础内容和分页解析成功后才替换loader、目录及revision；失败保留原发布。结构重载同样重新枚举已声明来源，支持新增、修改及删除文件。

客户端ClientResearchTranslations按研究ID和语言从原生IResourceManager.getAllResources读取assets/<研究namespace>/prototype_eng/research/<语言>/<研究路径>.json，无需模组声明或逐语言Java注册。低到高资源包优先级合并对象，数组整体替换，config翻译编辑覆盖最后应用；图标、可见模式和研究规则仍由服务端提供。成功与缺失结果均缓存，资源重载清除缓存及节点/详情缓存，语言切换按当前语言读取。分页存在gui.prototype_eng.research_page.<pageId>翻译键时优先显示lang文本，JSON title提供未翻译时的名称。资源包读取错误记录包名和完整资源ID，所有已打开资源在成功或解析失败时均关闭。

行为验证使用真实Jar、FolderResourcePack、FileResourcePack和原生FallbackResourceManager，没有启动Minecraft或FML初始化。覆盖自动发现基础内容、语言、分页和共享结构子引用，config覆盖及删除恢复，开发目录新增分页与修改内容后的重载，解析失败时旧目录与revision不变，以及资源包优先级、部分字段和奖励文字合并、数组替换、服务端图标保留、本地编辑覆盖、语言新增、缓存失效和错误后资源关闭。测试中一次缺失缓存断言顺序错误已修正，最终完整测试全部通过。

Java 25离线spotlessApply build spotlessCheck成功，329套件共2,064项测试，失败、错误、跳过均0。16个改动Java逐文件通过本机IDEA MCP errorsOnly:false检查，错误、警告、弱警告均0；build_project成功且problems为空。最终构建日志为build/resource-discovery-final.log。7份改动文档全级检查无错误，资源说明零诊断；其余历史警告分别为api.md 1条弱警告、research-overview.md及structures.md各2条弱警告、INDEX.md 1条弱警告、development-spec.md 319条警告与17条弱警告、implementation-status.md 32条警告与1条弱警告。用户原有dependencies.gradle与controllers.cfg暂存blob保持不变。未启动游戏，实际mod加载、F3+T、语言切换、研究与结构命令重载仍需游戏内复验。

## 2026-12-10 资源与结构解析分配清理

本轮审查最近新增的模组资源与结构解析路径。JsonResource.readObject()直接从UTF-8 Reader解析，省去整份byte[]和String中转；openReader()供结构严格解析器使用，由调用方关闭。研究资源按研究ID和语言分层索引，查询不再创建Content组合键或重复执行注册格式校验，格式正则在类初始化时编译。注册验证取得的JSON保留在对应资源条目中，后续查询和服务器目录加载复用；分页ID列表按注册变动失效并缓存。Jar研究内容在当前注册表生命周期内固定，config覆盖仍每次读取。

研究对象合并仅为被覆盖的对象节点建立新对象，其他节点按只读约定借用，避免修改缓存及递归复制未变化的内容。沿现有Jar行为测试增加嵌套图标和奖励覆盖、保留原字段及删除配置恢复的断言。分页发现改用DirectoryStream，合并模组与配置ID后只排序去重一次，移除stream管线和中间集合。结构目录与Jar资源直接解析进ID索引，省去整批文本表、临时loader及二次合并表；按相对文件名排序时不再在比较器里反复创建路径字符串，文件遍历复用已取得的属性。必填pos在一次读取中完成校验和坐标解析。

结构参数数组和字符串表按已知长度分配；字段检查不再为每个对象创建Set，字段路径及资源ID复用已编译正则，LiteralCheckedReader直接检查原token字符，移除每个分隔符处的String和关键词List。基岩替换日志直接记录来源、路径、原ID及原异常，不再创建仅用于包装日志的StructureJsonException。未知字段、缺失必填值、错误JSON、重复ID、子结构引用、路径限制及配置写入恢复等实际边界检查继续执行。

Java 25离线定向研究/结构测试通过，随后完整spotlessApply build spotlessCheck成功，328套件共2,061项测试，失败、错误、跳过均0。7个改动Java逐文件通过本机IDEA MCP errorsOnly:false检查，错误、警告、弱警告均0；build_project成功且problems为空。构建日志为build/resource-allocation-targeted.log和build/resource-allocation-full.log。未启动Minecraft，未进行JVM分配或耗时测量，本记录只确认已删除的分配来源与行为验证结果。用户原有dependencies.gradle及controllers.cfg暂存内容保持原blob不变。

3份改动文档也经errorsOnly:false检查。mod-resources.md零诊断；INDEX.md保留1条历史表格弱警告；implementation-status.md保留32条历史链接警告与1条表格弱警告，本轮新增段落无诊断。

## 2026-12-10 结构解析失败替换基岩

结构JSON的单个方块或状态解析失败时，记录来源文件、JSON字段路径、原方块ID和完整异常，然后用minecraft:bedrock、meta=0、空properties和空NBT替换。覆盖普通单元及alternatives、显式display.blocks和内置tile_nbt检查；预览替换清除原tileNbt，NBT检查替换后只检查基岩，不继续要求原机器NBT。模组资源、config及在线结构重载共用该解析路径。结构整体格式、未知谓词和子结构依赖错误仍拒绝加载。

Java 25离线spotlessApply build spotlessCheck成功，328套件共2,061项测试，失败、错误、跳过均0。行为测试验证缺失方块继续完成结构解析、匹配拒绝空气并接受基岩、预览替换、原属性/NBT清除，以及缺失验证方块不再检查原机器数据。测试日志实际包含nested/unresolved.json和$.pattern[0].blockId等来源与基岩替换说明。本机IDEA MCP对4个Java逐文件errorsOnly:false检查，错误、警告、弱警告全零；build_project成功且problems为空。5份文档全级检查无错误；mod-resources.md零诊断，structures.md保留2条弱警告，INDEX.md保留1条；development-spec.md保留319条警告与17条弱警告，implementation-status.md保留32条警告与1条弱警告，均位于历史内容。未启动Minecraft，缺失方块的实际预览与成型仍待游戏内复验。

## 2026-12-10 模组研究与结构资源 API

新增公共侧 JsonResource，按 owner 类和 ResourceLocation 读取 UTF-8 assets 资源，开发目录与 Jar 路径一致，不调用客户端资源管理器、不复制资源。ResearchRegistrationEvent.contents() 提供 content(研究ID, data或语言, owner, 资源ID) 与 page(分页ID, owner, 资源ID)，基础展示、语言和分页直接参与服务端目录与客户端文本加载。研究规则继续由 ResearchDefinition 注册；资源注册结束后关闭，文件缺失或格式错误明确记录并失败。

MachineRuntimeRegistrationEvent.structureResource(owner, resourceID) 收集结构文件，启动与结构重载共用合并读取及完整依赖解析，Java、模组JSON和配置JSON共用子对象与引用检查。配置按结构ID整体覆盖模组JSON；不同模组的重复结构ID、Java冲突、未知引用与环继续拒绝。研究配置对象按字段合并、数组整体替换，编辑保存只写配置覆盖；批量分页保存失败恢复原始配置字节或删除新覆盖，禁止把模组分页复制进config。删除覆盖后重载恢复模组资源。

测试动态生成真实 addon Jar，使用隔离类加载器验证公共侧资源读取、中文、基础内容和语言合并、服务端图标不受语言覆盖、分页发现、关闭注册、缺失/坏JSON、配置覆盖删除恢复、发布目录重载失败原子性、分页写入失败恢复及结构共享子引用。Java 25离线 spotlessApply build spotlessCheck 成功，328套件共2,060项测试，失败、错误、跳过均0。12个Java文件本机IDEA MCP errorsOnly:false最终错误、警告、弱警告全零。IDEA build_project 成功，problems 为空。7份文档全级检查均无错误，新资源说明零诊断；既有弱警告分别为 api.md 1条、structures.md 2条、research-overview.md 2条、INDEX.md 1条、implementation-status.md 1条、development-spec.md 17条；后两份历史文档另有32条和319条链接等警告。尚未启动Minecraft，实际addon页面、语言切换、编辑及在线结构重载留待游戏内复验。用法见[模组资源 API](mod-resources.md)。

## 2026-12-10 控制器通用库存与存取回调

控制器库存改为 AE GenericStackInv，宿主、生命周期和机器实例统一返回通用库存；槽位使用 GenericStack、AEKey 与 long 数量。默认16格，保留动态开放规则、关闭格内容、完整资源键保存和旧物品存档显式转换。非物品拆卸通过 AEKey.addDrops 生成真实资源包。GUI 接入原生 ConfigGuiInventory/AppEngSlot，保留 AE 资源显示、装填和排空操作，并提交 Shift 合并的原地物品修改。

Java 提供 onControllerInsert/onControllerExtract，亦支持按 ControllerInventoryEvent.Insert/Extract 类注册。两者参数为机器、AEKey、实际正 long 数量和0基物理槽位。实际操作完成后触发，模拟、拒绝、零量、相同写入及读档不触发；替换键先取出后置入。默认控制器通过服务端 scheduler 边界分发，并检查机器生命周期与附着代数。ZS 提供同名方法及 ControllerInventoryCallback、ResourceKey，开放实际库存读取、模拟与真实存取；ResourceKey 保留完整 AEKey 和 NBT，可与配方 Resource 双向取得键和数量。

Java 25 离线执行 spotlessApply build spotlessCheck 成功，327个测试套件共2,055项，失败、错误、跳过均为0。库存行为覆盖 long 容量、部分存取、模拟、方向、关闭保留、回调重入返回值和原子读档；真实 ZS 编译执行验证两种回调参数、键编解码、库存访问和模拟不触发。19个 Java 文件通过本机 IDEA MCP 逐文件 errorsOnly:false 检查，错误、警告、弱警告全零；build_project 成功且 problems 为空。编译保留既有 incubator、sun.misc.Unsafe 和过时 API 警告。未启动游戏，原生槽位点击、Shift、装填/排空与资源包掉落仍需游戏内复验。

文档全级检查中，api.md保留1条表格弱警告，api-zs-reference.md保留2条，INDEX.md保留1条；implementation-status.md保留32条历史链接警告和1条表格弱警告。machine-gui.md保留19条本机参考链接警告，以及既有GUI注册语句片段被IDEA作为顶层Java解析产生的11条语法诊断；诊断位置均在本轮新增库存段落之外。

公开用法见 api.md 的机器库存与 ZS 段落、api-zs-reference.md 和 machine-gui.md。下一步完整启动后复验物品、流体及附加资源类型的槽位显示、存取回调、关闭再开放、保存重进和拆卸掉落。本轮仅本地提交。

## 2026-12-09 JitPack 安装入口与开发产物修复

用户的新日志对应 bd65ca72，JitPack 使用默认命令 `clean -Pgroup=com.github.Circulate233 -Pversion=v0.1.0 -xtest assemble publishToMavenLocal`。Gradle 编译成功，但两个发布开关默认关闭，未创建 MavenPublication，`publishToMavenLocal` 没有动作。构建脚本还会按 mod_version、root_package 设置项目版本与 group，最终日志识别为 `com.circulation:prototype_eng:0.0.0+bd65ca7`，随后报告 No build artifacts found。这次失败发生在产物安装与收集阶段，前次 Javadoc 解析修复继续有效。

对照本地 AE2S 和 PrototypeNetwork，两者均包含 jitpack.yml 与 scripts/install-jitpack-release.sh，通过下载 GitHub Release 的 jitpack-repository 压缩包安装到 Maven 本地仓库。PE 缺少这两个文件，虽然引用相同的共享 Release workflow，JitPack 并未使用相同的安装流程。本次补入与 AE2S 相同的配置和脚本，并通过 .gitattributes 固定脚本为 LF。必须由包含这些文件的标签触发 JitPack，安装前必须已有该标签对应的 Release 仓库资产。

另一个差异是 PE 仅使用 components.java，MDG 的组件发布结果缺少 dev Jar。共享 Release workflow 的远端运行 48313419908 已成功，build job 148339198324 的日志确认只上传主 Jar、sources、javadoc 和 POM；缺少 dev Jar 会导致安装脚本继续失败。publishing.gradle 现在显式发布生产重混淆任务与开发任务，并按开关附加 sources、javadoc；启用 Shadow 时使用对应的 reobfShadowJar、shadowJar。JitPack 的 POM 无依赖检查同时应用到该 publication 的仓库和 Maven 本地发布任务。

验证使用 `com.github.Circulate233:PrototypeEngineering:v0.1.0`、mod_version=0.1.0，显式启用 sources 与 javadoc，执行共享 workflow 的 publishMavenJavaPublicationToJitpackRepository 任务，17 项任务成功，日志为 build/ci-jitpack/publish.log。实际产出四类 Jar 和 POM，POM 坐标正确且无 dependencies，无 module 元数据。javap 核对 HatchBlock，主 Jar 使用 func_180664_k，dev Jar 使用 getRenderLayer，确认开发产物保留命名环境。源码与文档 Jar 均含 ProbeInfoRegistry API。

将实际生成的仓库打包为 ZIP，通过临时本机 HTTP 服务，逐条执行 jitpack.yml 的 install 命令。隔离目录安装成功，Maven 本地仓库、build/jitpack-repository 和 build/libs 的五类文件 SHA-256 与原产物一致。删除 ZIP 中的 dev Jar 后脚本退出 1，HTTP 404 时退出 22，均未报告成功。证据为 build/ci-jitpack/artifacts.json、install-success.log、install-missing-dev.log、install-http-404.log 和 javap 两份输出。原配置的默认入口任务图保存在 before.log。没有新增项目测试，验证直接使用真实发布和安装结果。

本机 IDEA MCP 对 publishing.gradle、jitpack.yml、install-jitpack-release.sh 和 .gitattributes 逐文件执行 errorsOnly:false，错误、警告、弱警告全零；build_project 成功且 problems 为空。两份文档新增段落无诊断，历史内容仍有表格格式弱警告和已清理 build 证据链接的解析警告。Javadoc 仍存在此前的说明缺失警告，达到默认 100 条显示上限。远端 Release 安装未执行；只读查询时 v0.1.0 Release API 返回 404，Actions 历史日志则记录该 Release 曾创建成功，不能将本机验证视为当前远端资产可用。下一步发布包含本次修复的新标签，待对应 Release 仓库资产上传完成后请求 JitPack。只在本地提交，不推送。

## 2026-12-09 发布 Javadoc 的依赖源码解析修复

用户提供的 CI 日志在 publishMavenJavaPublicationToJitpackRepository 的 javadoc 阶段失败，compileJava 已通过。GeckoLib 3.0.31 的 Jar 同时包含源码和重定位后的类；内嵌源码仍引用 com.fasterxml.jackson 与 com.eliotlash，编译类使用 software.bernie.shadowed 下的类型。Javadoc 未指定 sourcepath 时会搜索类路径中的源码，因而解析到不适用于该发行包的源码，报缺少 Jackson、Molang 和 IValue。本机先执行原配置的 javadoc，复现同类错误，日志为 build/ci-javadoc/before.log。

gradle/scripts/extra.gradle 为所有 Javadoc 任务显式设置 sourcepath，使用 sourceSets.main.java.sourceDirectories.asPath，包含项目源码与生成源码目录。依赖类型继续从编译类路径加载，禁止通过补入依赖包的原始库或忽略 Javadoc 错误解决该问题。保留原失败规则和文档产物生成。

本机显式开启 generate_javadocs_jar 与 publish_to_jitpack 后执行完整 publishMavenJavaPublicationToJitpackRepository，通过 javadoc、javadocJar、reobfJar、sourcesJar 及无依赖 POM 检查。任务只发布至 build/jitpack-repository。实际检查主 Jar、sources Jar、javadoc Jar 和 POM，确认文档含 ProbeInfoRegistry API 页面，POM 无 dependencies。日志、Javadoc 参数及产物检查分别为 build/ci-javadoc/after.log、build/tmp/javadoc/javadoc.options 与 build/ci-javadoc/artifacts.json。Javadoc 保留已有缺少说明或参数注释等警告，日志达到默认 100 条警告上限，没有错误。

本机 IDEA MCP 对 extra.gradle 执行 errorsOnly:false 检查，错误和弱警告为零，保留既有两条闭包并非所有路径返回值的警告，位于 223 和 557 行；新增 sourcepath 配置无诊断。MCP build_project 成功且无问题。本次只修改构建配置与记录，不新增逻辑测试。远端 Linux CI 仍需重新运行确认。

## 2026-12-09 AE 1.1.3 TOP 绘制与 ZS 扩展

PE 编译及运行最低 AE2S 版本更新为 1.1.3。工位进度和输入、输出两侧能源条直接使用 AE 的 TooltipBuilder.progress(long, long, ProgressStyle)，能源数值不转换为 int。工位进度按实际比例生成，百分比与潜行时间沿用现有配置；文本后端显示同一快照的完整标签。构建器无线网络访问同步改用 DimensionalBlockPos 的 level()/pos() record 访问器。

原生补充改由 AE 的 TopIntegration ServiceLoader 服务注册，负责关闭重复能源条和注册文本元素工厂。错误及自定义文本从同一次正文快照插入当前方块或实体节点，不再为消息执行第二次采集。AE TextComponents 网络编解码保留翻译参数、样式和自定义文本类型，客户端完成翻译。

ZS 新增 mods.prototype_eng.top.ProbeInformation 的 machine/blockEntity 注册入口，复用 Java 的追加、替换、独立 NBT 和注册冻结规则。采集返回 IData map 并复制为快照；正文收到自己的数据及 Builder，开放横纵布局、文本、原生文本组件、物品、实体、图标和 long 进度。五种样式包装支持 AE 公共样式的全部参数。根构建器和子布局共享有效期，正文退出后调用报错。接口、调用时机及 Java/ZS 示例见 [TOP 文档](top-integration.md)。

完整离线 build、Spotless 和 327 个套件共 2,051 项测试通过，失败、错误及跳过均为零。专项覆盖真实 AE TopTooltipBuilder 与 ServiceLoader、long 进度参数、错误行顺序及翻译参数、AE 自定义文本编解码、纯文本显示、无 TOP 类加载，以及真实 ZS 编译后注册和绘制、子布局有效期。日志为 build/top-113-build.log、top-113-tests3.log，详细测试结果为 build/test-results/test/。

本机 IDEA MCP 通过已启用的 64343 端口 tools/list 发现工具，23 份改动 Java 均经 reformat_file 及 errorsOnly:false 逐文件检查，错误、警告、弱警告全为零。工具与逐文件结果为 build/top-113/idea-tools.json、idea-format.json、idea-problems.json。本机 MCP 定向 build_project 同样成功且无问题，证据为 idea-build.json。TOP 文档、依赖配置和服务声明全级零诊断；其余文档既有段落合计 351 条警告、21 条弱警告，无错误，本轮新增段落无诊断。详细结果为 idea-doc-merged.json。

导出 AE 1.1.3 的实际开发类路径后，run 示例 addon 重编并安装成功；17 份实际 ZS 脚本编译与字节码检查、97 项核心行为检查通过。证据为 build/top-113/addon.log、scripts.log 及 scripts/script-verifier-result.json。未启动游戏，进度条外观、不同客户端语言和未安装 TOP 的完整启动仍须游戏内复验。run 测试资产及脚本未加入 Git。

## 2026-12-06 世界 geo 闪烁、结构检查和 JEI 注册修复

通过 Arthas 附加用户自行重新启动的客户端 16020，读取实际类来源、模型提交与隐藏资格、结构检查耗时及 JEI 拒绝原因。实际 TileEntityRendererDispatcher 字节码先执行 CMH 的 HEAD 回调并返回 null，PE 原 1100 优先级保护回调随后才执行。现使用 900 优先级，使保护代码在 CMH 注入后插入方法头并先执行。独立检查联合加载当前编译的 PE 与实际 CMH mixin，通过真实 CleanMix/Mixin 0.8.7 转换及控制流遍历，确认三个返回路径均先经过 PE 保护；原 1100 优先级对照明确失败。源码与日志在 build/geo-world/MixinReturnCheck.java、mixin-run.log、mixin-old-run.log，原客户端导出的类及反汇编在 dump/ 和 dispatcher-dump.txt。该检查覆盖实际联合注入顺序，没有启动 Minecraft 客户端或服务端。

周期复查原来每次创建相同内容的新渲染快照，导致客户端撤销模型和方块隐藏资格。ControllerRenderSnapshots.sameContents 比较实际成型、朝向、目录、结构位置、组件和动画事实，未变化时保留原渲染序号和分片；普通数据单独变化时沿原生 SPacketUpdateTileEntity 的 DataOnly 分片发送，不再重发模型几何。真实结构、朝向、动画或附件代变化仍发布新快照。

实际运行中，检查片通常耗时约 1～2 ms，却被 4,096 工作量上限反复拆到后续 tick；发布阶段还重新发现并丢弃已完成的仓室与组件结果，观测到该阶段约 61 ms。默认策略现由 5 ms 时间片限制，不再额外按 4,096 次操作截断；显式工作量额度、固定 5 秒总截止时间和严格模式继续生效。发布复用已完成的发现结果，先验证实际读取，再验证仓室及组件提供者身份；变化时重新匹配或发现，禁止安装旧绑定。BreakEvent、EntityPlaceEvent 和 NeighborNotifyEvent 按 StructureReadPlan 的点和区域索引请求下一 tick 复查，不等周期冷却，不反复重启执行中的检查。

独立对比使用测试脚本的全部 6,740 个实际坐标，执行原调度器、模板匹配与模拟事实源。修改前稳定需要 48 片，累计执行与等待耗时约 45～68 ms；修改后预热后的四轮需要 9、7、7、6 片，累计约 51、41、42、35 ms，操作计数由约 451,623 降至 263,240～263,705。按 50 ms tick 换算，检查跨 tick 时间由约 2.4 秒降至约 0.3～0.45 秒；首次较冷的一轮需要 12 片。这里没有真实 World/chunk 访问，不能将换算值当作修复后游戏内实测，也没有据此声称超过 MMCE。证据为 build/geo-world/StructureBenchmark.java、dream-cells.txt、old/bench.log 和 bench.log。

客户端 JEI 的实际拒绝原因为 A JEI page does not support definition updates。服务端初始声明到达时，曾要求所有页面支持替换，即使静态页面的池、配方对象、展示器及已量测内容都没有变化，也拒绝整批配方。现统一复用未变化的静态页面，真正变化的自定义页面仍须提供 prepareUpdate；拒绝时输出日志。研究下载、导入共用的箭头改为与 AE 充能器相同的 ae2:textures/guis/jei.png，截取 0,0 的 24×17 区域，使用其透明背景。

idle_cycle 是此前本地 geo 测试脚本额外添加的无输入配方，默认动画并不依赖它。现移除测试机的配方池、处理器和工位声明，版本更新为 run-geo-v2。经用户明确批准，已迁移 run 测试存档中 (-302,4,-1212) 的唯一梦之能量核心：仅删除 work_slots 和对应 recipe_scanner 的保存组件并更新声明版本，保留调度、归属及全部结构方块。原区域文件备份为 build/geo-world/save-migration/dream-core-before.mca，修改文件、SHA-256 和批准记录为同目录 after 文件及 applied.json。重新读取后组件仅为 scheduling、ownership。未修改生产恢复规则来忽略旧版本或未知组件，脚本、模型、区域文件与备份均未加入 Git。

最终完整离线 build、Spotless、325 个套件共 2,048 项测试通过，失败、错误与跳过为零。新增回归覆盖静态 JEI 页的服务端声明确认、发现结果复用与绑定替换、事实改变后的重匹配、方块变化后的及时检查和相同几何的快照复用。17 份实际 ZS 脚本、回调字节码与 97 项核心行为检查通过，addon 已重新构建安装。16 个修改 Java 的本机 IDEA MCP errorsOnly:false 全级检查均为零，IDEA 定向构建在首次超时后复查成功。四份 Markdown 无错误；原有历史区域仍有 30 个失效路径警告和 4 个表格格式弱警告，新增内容没有诊断。证据集中在 build/geo-world/final-build.log、idea-final-problems.json、addon.log、script-verification.log 和 scripts/script-verifier-result.json。下一步完整启动客户端，复验稳定成型模型、拆块与补块响应、全部 JEI 页面及研究箭头；本轮未启动游戏验证修改后的实际世界画面。

## 2026-12-06 geo 纹理成型状态与预览线框修复

模型通道曾直接使用 glActiveTexture，并由 glPopAttrib 恢复实际纹理绑定，Minecraft 的 GlStateManager 缓存却保留模型纹理，后续同纹理绘制可能跳过绑定并采样方块图集。现在通过 GlStateManager 切换单元，退出通道前恢复两个纹理单元的绑定及原活动单元，原生属性恢复后重置颜色缓存。删除结束时强制绑定方块图集的操作。VBO 和客户端数组绘制均暂时关闭继承的光照贴图坐标数组，结束后恢复原数组，防止世界数组覆盖模型的固定亮度。

世界模型锚点与绑定查询统一要求 formed 快照，机器和组件级绑定不再在控制器刚放下时绘制。结构复查原先把零进度或临时时间不足标为 NEEDS_MORE_BUDGET，并一直等待配置改变；现保留检查返回 YIELD，继续受原始截止时间限制。真实原子工作量不足及首次严格检查仍保留原预算处理。测试通过实际控制器和调度器注入一次过期读取片，随后验证补块成型、拆块失效和再次补块恢复，全程不更换检查策略。

成型预览的方块线框原先独立遍历边界，没有使用 View.visible。现线框、悬停、选中及材料高亮都遵守相同可见性，根结构隐藏时也隐藏控制器。普通预览默认保留方块，二维分层继续展示搭建材料。规则见[结构说明](structures.md#2026-12-06-geo-显示与结构复查)。

独立 Pbuffer 在本机 NVIDIA OpenGL 4.6 上调用实际 MachineModelPasses 和 ReusableModelVboUploader。旧代码在继承光照数组的场景产生黑色像素；修复后开启和关闭 VBO 各连续绘制五轮，像素、活动纹理单元、纹理绑定、Minecraft 绑定缓存及数组恢复检查全部通过，GL 无错误。梦之能量核心 geo 和 PNG 的 SHA-256 与原整合包一致；离屏使用真实 Gecko 加载及烘焙，发射 27,632 个顶点并显示正确贴图。实际 test 动画的整模型绘制与永久静态、临时静态、动画三部分合并绘制逐像素一致，普通上传和映射 VBO 的差异像素均为零。该检查直接上传 PNG 并替代 TextureManager 绑定入口，没有启动游戏或验证实际世界渲染。源码、类路径、旧版失败和新版日志位于 build/geo-gl/，[离屏结果](../build/geo-gl/dream-core.png)。

完整离线 build、Spotless、325 个套件共 2,043 项测试通过，失败、错误和跳过均为零。17 份实际 ZS 脚本编译、回调字节码检查及 97 项核心行为通过，示例 addon 已重新构建并安装。证据为 build/geo-build.log、geo-final-build.log、geo-addon.log、geo-script-verification.log 和 geo-scripts/script-verifier-result.json。IDEA MCP 沿用用户此前暂时跳过的指示。梦之能量核心脚本、模型和测试图片均未加入 Git。下一步由用户完整重启客户端复验放置、搭建、拆块、补块和预览切换。

## 2026-12-06 ZS 控制器装配与网络声明修复

本次放置崩溃发生在 RecipeScanner.follow 的 codec 身份校验。processing 曾捕获局部 Bindings 的 resolver，却跟随全局 RecipeRegistry；独立 Pool.register 又没有登记其过程 codec。新增 RecipeRegistry.registerProcessCodecs，在初始化期将多个域及独立池的准确绑定合并到同一源对象，冲突时保持旧快照并报错。MachineWorkSlotsNbt.following 延后取得实际源的 codec，ZS 扫描器在实际装配时取得同一对象。保留原有扫描器、保存与替换的身份校验，没有忽略异常或采用局部备用 codec。[作用域与装配规则](crafttweaker.md#配方作用域与控制器装配)。

网络声明异常来自 ZenNetworkConfiguration 再次添加 MachineAssembly 已自动提供的 ownership 保存绑定，现只声明组件，由装配提供 codec。ME 示例的 controllerModel 曾引用几何 ID，现增加独立 framed_controller blockstate 与物品模型，包含全部 48 个方向/成型状态及 inventory，并引用原有 frame 几何。示例 addon 已重新构建、安装，已核对两个资源都存在于实际 Jar 中。梦之能量核心的本地脚本与模型没有加入 Git。

新增四项测试覆盖多域及独立池的真实 ZS 注册、初始化绑定合并和冲突原子性、五种网络角色及内置设备声明。现有工厂回归改为使用不同的空 Bindings 域，实际执行机器新建、合作式扫描、保存和恢复，覆盖本次放置失败的装配调用路径。专项、完整离线 build、Spotless、325 个套件共 2,042 项测试通过，失败、错误和跳过均为零。17 份实际脚本编译与脚本/回调字节码校验、97 项核心行为检查通过。证据为 build/zs-machine-assembly-tests.log、zs-machine-assembly-build.log、zs-machine-assembly-addon.log 和 zs-machine-assembly-scripts/script-verifier-result.json。

本次没有启动客户端或服务端，IDEA MCP 沿用此前暂时跳过的指示。所附日志中的 Maven 目录推断、缺少开发环境二进制补丁和目录形式 Mixin 配置来源提示仍属于框架启动输出，本轮没有修改相关框架代码。下一步完整重启后复验已放置控制器的装配、网络机器注册及 geo 模型实际显示。

## 2026-12-06 ZS 启动类加载与示例脚本修复

用户启动日志包含执行期 PE/addon 类型缺失、preinit 原版材料括号解析失败，以及两份渲染脚本的 IAny/String 字节码校验失败。CT 开发依赖改为同版完整 718 发行包，将 API、编译器与 MC 桥接放入同一模组 Jar。原包带有三组重复元数据，prepareCraftTweakerDistribution 合并 AT 规则和 FML 注解/类版本缓存后交由 MDG 重映射；未知重复项或同键冲突必须报错。已核对 1,168 个类的原始字节完全保留，元数据条目和全部 AT 规则均保留，输出无重名条目。当前实际导出类路径只有一个 CT 包。入口见[开发依赖与字节码检查](crafttweaker.md#开发运行依赖与脚本字节码)。

run 中的 preinit 网络机器改用其示例助手查询已经注册的原版水、岩浆和红石；两份渲染脚本将 passes 声明为 string[]。示例 addon 已重新编译并安装到 run/mods。验证器加载生成的脚本和回调类检查字节码，并记录排除 SDK 原生 Any 空标记与共享 any 包适配器；缓存已经取得的入口 Runnable，避免 SDK getMain 再次定义同名入口。验证失败继续保存错误并返回非零。17 份当前实际脚本全部编译和校验通过，两份核心脚本执行及 97 项原有行为检查通过。仅本地 geo 示例仍未加入 Git。

完整离线 build、Spotless 与 323 个套件共 2,038 项测试通过，失败、错误和跳过均为零。证据为 build/ct-runtime-inspection/final-build.log、scripts-passed/script-verifier-result.json、scripts-passed/script-verifier.log 和 normalized-artifact-check.json。首次准备遇到完整包重复条目、配置期提前打开任务产物，以及验证器重复加载入口等问题，均已修正。未启动客户端或服务端，IDEA MCP 沿用此前暂时跳过的指示。下一步由用户完整重启开发客户端，复验实际类加载、preinit 材料查询和渲染机器注册。

## 2026-12-06 AE 自定义文本的 ZS 接口

Text.item 直接创建 AE TextComponentItemStack。Text 公开 customType、customJson 和脚本类型的只读 customData。CustomTexts.register 将脚本类型直接登记到 AE CustomTextComponents，返回 TextType，可按类型创建文本或查询已注册的脚本类型；decodeJson 可以调用 Java 注册类型的原生解码器。默认重载使用 compound IData、SNBT JSON 与 NBT 网络格式，完整重载开放 renderer、JSON 写入/读取与网络写入/读取五个回调。[方法与脚本示例](text-components.md)。

脚本组件实现 ICustomTextComponent，显示时调用 renderer，保留自身样式及兄弟组件，复制时保留类型及只读状态。网络回调借用现有 Buffer，回调退出后包装失效且不释放外层数据包。控制器、TOP 元素及脚本 readText/writeText 改用 AE TextComponents，自定义根组件调用其网络 codec，普通根组件内的自定义节点通过 AE 原生 JSON 扩展处理。结果保存继续使用 AE 扩展后的 Minecraft 组件 JSON。

新增六项行为验证覆盖物品堆栈名称及 NBT、状态快照、样式和兄弟组件、注册失败与回调异常、自定义 JSON/网络 codec、缓冲区生命周期、真实 ZS 的两种注册重载，以及 AE 实际 Serializer Mixin 方法对嵌套组件、翻译参数与悬停文本的处理。首次专项的字符串转义和可变 Map 夹具、JSON 检查的递归调用方式以及独立物品测试的原版注册初始化已修正。最终完整离线 build 和 Spotless 通过，323 个套件共 2,038 项测试，失败、错误和跳过均为零；记录位于 build/ae-custom-text-final-build.log，真实 ZS 专项记录位于 build/ae-custom-text-verified-tests.log。原版注册初始化只在单元测试中执行，未启动游戏。

IDEA MCP 检查沿用用户暂时跳过的指示。双端启动脚本注册、不同客户端语言下的物品文本、自定义消息保存重进和控制器/TOP 实际显示待游戏内复验。

## 2026-12-06 类型化事件、原生文本与自定义包

Java 的机器、配方构建器和池配置按事件类注册。ZS 提供 check、start、tick、finish、failure、outputs 的直接方法，以及明确的 pre/post check 和 tick 方法。机器生命周期、结构更新与 tick 也提供直接注册。普通开始与完成事件各触发一次，准入检查不触发真实开始事件。控制回调直接返回 ProcessResult 或 ZS Result；事务阶段的拒绝结果参与整体回滚，失败回调在回滚后返回保留或替换结果，决定原因和是否销毁。保留配方的失败状态显示 FAILED 并可继续重试，停顿显示 BLOCKED，终止配方进入终态。[事件 API](recipes.md#类型化配方事件与原生消息)。

结果使用原生 ITextComponent。旧 reason/arguments 构造方法继续可用，显式文本保留原生 JSON、参数和样式。GUI 经 PacketBuffer 文本组件格式同步，TOP 使用 AE 的同一采集快照及可选原生文本元素。ZS 的 Text、Style 和 Result 包装提供文本类型、格式化、交互和控制结果。GUI 支持原生文本的悬停及点击。实际输入快照随预计算产物保存，输出事件取得不可变输入和完整可改写产物。

api.sync 提供按载荷类、资源 ID、方向和 codec 注册的 PacketType，公共 PostInit 发布注册事件后冻结。ZS 可注册 clientbound/serverbound 包并使用原生缓冲区包装读写，返回后校验未消费字节。两端收包进入游戏主线程，排队回调复核连接身份。Java 和 ZS 均支持指定玩家、全体、维度、范围及实体跟踪目标，context 可直接回复。[注册与收发示例](script-packets.md)。

完整离线构建及 Spotless 通过，322 个测试套件共 2,032 项测试，失败、错误和跳过均为零。新增十项行为验证覆盖直接事件与付款/回滚、终止及保留执行、宿主保存后恢复、失败回调变更、原生消息保存及编解码、包方向与损坏数据、真实 ZS 编译和执行，以及回调异常后的已登记预留清理。另验证首个拒绝停止后续机器及配方处理器，失败回调返回成功仍保留已回滚阶段的拒绝。最终记录位于 build/returned-events-verified-build.log，真实 ZS 专项记录位于 build/returned-events-tests.log。返回式 API 首次完整构建被三处无用导入的 Spotless 检查阻止，清理后完整构建通过。

首次完整回归发现计算机测试使用的自定义 AEKey 类型没有提供解码器，实际输入快照新增保存后触发了该缺口。测试已通过 ComputerInputRecipe 现有 codec 声明接口绑定对应类型。其余编译期间发现的导入和签名问题已修正。IDEA MCP 前次检查只打开 AE 项目，本次沿用用户暂时跳过检查的指示。游戏内双端包传输、不同语言的文本和 GUI 交互待实机复验。

## 2026-12-06 结构首个不匹配位置

模板检查保留第一个失败单元的绝对坐标，嵌套结果按原有匹配顺序返回。可变长度结构仅在未达到最少段数时发布失败位置，正常的可选段结束试探不发布提示。匹配游标按原有工作预算恢复，首个单元失败后直接返回。结果经过已有配置与世界事实复核，通过 StructureAssembly 安装到生命周期。成型成功、显式失效和卸载清除位置。

控制器快照新增可空 BlockPos，保留原构造方法。GUI 和 TOP 读取同一已确认的生命周期结果，显示首个不匹配位置的世界 X、Y、Z。区块不可用或没有具体方块位置的整体条件失败保留空值。外部结构实现可用 StructureMatchResult.mismatch(position) 提供坐标。[使用规则](structures.md#首个不匹配位置)。

三组专项测试共 39 项通过。新增四项行为验证覆盖短路返回、逐个修复、嵌套旋转与预算恢复、最少段数和正常结束、过期发布拒绝以及 GUI 包往返。完整离线构建含 Spotless 通过，共 2,022 项测试、320 个套件，失败、错误和跳过均为零。记录位于 build/structure-mismatch-tests-jdk.log 和 build/structure-mismatch-build.log。最初两次编译的类型错误已修正，默认 JDK 的 Gradle 进程随后两次退出，切换本机 azul-25.0.5.0.3 后构建通过。IDEA MCP 返回 HTTP 502，64343 端口未监听，按用户指示暂时跳过。游戏内位置提示待复验。

## 2026-12-05 配方实际结果、机器事件与 TOP 信息

开始阶段预先确定选中分支和并行下的结束产物，依序调用结果处理器，保存修订后的列表及作废策略。输出受阻后重试或读档均使用同一次结果。每 tick 与检查点保留各自的结算时机。新增原生随机数量、配方条件、库存自选消耗、燃料与工具耐久预设。机器声明可以订阅生命周期、结构更新、三阶段 tick 和配方结算通知。[Java 与 ZS 使用说明](recipes.md#运行事件实际产物与库存输入)。

TOP 通过 AE 采集工作模式、每进程并行、最近工作刻实际 FE 转移和实测耗时，配置可控制并行控制器显示及长配方小数进度。当前版本使用文字，图形等待上游 AE 接口。已逐项核对原生 TOP 编译依赖并记录注册、上下文、图形、配置、标题和独立 HUD 的上游提案。[TOP 接口提案](top-integration.md#建议-ae-开放的-top-完整接口)。

完整离线构建包含 Spotless 和 320 个测试套件，2,018 项测试通过。新增验证覆盖库存预检、按并行选择消耗、结果事件与存档、检查点的产物时机、真实 FE 转移和机器事件顺序。首次预计算早于选择修饰器提交，回归测试发现了产量误差，已将回调移到 START 事务提交边界。跨配方恢复测试为其专用 AEKey 类型提供了对应解码器。本机 IDEA MCP 对 48 个 Java 文件及两份语言文件执行全级检查，错误、警告、弱警告均为零。 文档检查中，既有配方页示例和路径有 29 项错误、335 项警告、1 项弱警告，索引旧表格有 1 项弱警告，实施记录的旧路径和表格有 30 项警告、1 项弱警告。新增配方段落无诊断。构建与检查记录在 `build/recipe-delivery-final.log` 和 `build/recipe-final-idea.json`。游戏内 TOP、可选依赖启动及脚本包的实机表现待复验。

## 2026-12-04 基于 AE 探测 API 的 TOP 兼容

TOP 信息通过 AE2S 公开 `TooltipProvider` 及 ServiceLoader 注册，使用 AE 的 `ServerDataProvider`、`BodyProvider` 和 `TooltipBuilder`。默认显示所有者、成型和运行状态、运行线程或活进程、并行使用量、最多六条工位或活进程的状态、百分比和阻塞原因，潜行时追加成功运行时间与声明时长。AE 当前公开构建器只支持文本，进度使用百分比。并行控制器显示已选和最大值，资源仓只读取两侧槽数，ME 仓与样板总成读取现有节点。能源仓保留两侧独立 long 数量，原生 TOP 接口仅注册配置以关闭重复 int 能量条。

`ProbeInfoRegistrationEvent` 在公共 PostInit 末尾发布并冻结注册表。使用方按机器类型 ID 或方块实体类注册 APPEND/REPLACE，可直接传入自己的 AE 采集与正文方法；每项使用独立 NBT。类型注册按顺序执行，精确机器注册最后执行，REPLACE 只取消本项目默认信息。正文根据已采集的机器 ID 选择回调，禁止重新读取客户端机器运行时；两端机器注册不一致时明确失败。公开 API 不引用 TOP 类，可在未安装 TOP 时加载。

机器采集使用 `readGuiAtBoundary`，等待工作线程结束后生成快照。按玩家、机器实体和潜行状态保存最近完成的数据，延期回调重新检查玩家、世界、目标及请求身份，只更新自有快照；当前 AE 请求获得独立 NBT 副本，登出及卸载清除记录。资源和能源仓使用非等待锁，忙碌时明确显示状态；探测不创建 ME 节点、不扫描库存、不推算未经统计的 FE/t。采集与正文异常记录日志并抛出。

已核验本地 MMCE 实现和实际 AE2S v1.1.1 依赖：TOP 在服务端同步采集并构建，Waila/Jade Legacy 在服务端采集 NBT、客户端构建。13 项专项覆盖 NBT 真实序列化往返、独立数据、顺序和替换、冻结/重复/空参数、注册不一致、混合能源超过 int 的两侧快照、资源不扫描、锁竞争及无 TOP 的 ServiceLoader 加载。首轮定向测试与最后一项源码修改重叠，使用旧字节码时有一项失败；修改完成后重新编译，完整构建与全部 2,015 项测试通过，320 个套件的失败、错误和跳过均为零，Spotless 通过。

11 个 Java 文件、两份语言文件、依赖脚本和 ServiceLoader 文件已通过本机 IDEA MCP `get_file_problems(errorsOnly:false)`，错误、警告和弱警告均为零。五份文档无新增诊断，历史路径警告 349 项、表格弱警告 20 项均位于原有内容。MCP 定向构建成功，另报告 `mcp_stable:39-1.12` 与 `mcp_config:1.12.2-20260220.202731` 未出现在 artifact manifest 的两项工具链警告。日志、测试统计及 IDEA 原始结果位于 `build/staging/top-integration/`。游戏内状态、潜行时间、自定义追加/替换、混合能源与未安装 TOP 的实际启动待用户复验，未启动游戏。

## 2026-11-27 默认 JEI 正文与槽位提示

默认展示器删除动态材料的正文数量段落，材料的阶段、数量、概率、候选关系和检查点信息只写入槽位 tooltip。`Dynamic` 及中英文语言条目已删除，同时清理空候选提示、通用修饰器提示和属性修改器、未知需求类型的自动正文。默认正文保留加工时长与 FE 数值，作者通过显示提供器显式注册的说明继续显示。

一次性行为核对使用五组独立可选催化材料，确认正文只有时长，五个槽位仍给出存在数量、可选关系和不消耗提示，样板只导入消耗材料。另行核对四阶段 FE 数值、空候选与内部元数据，以及显式说明内容。临时校验类已删除；既有测试同步删除对已移除文案的断言，保留候选轮播、完整索引、long 数量、阶段、存在条件和样板导入的行为验证。

Java 25 离线完整构建与 Spotless 通过，317 个套件共 2,002 项测试，失败、错误及跳过均为零。六个 Java 文件和两份语言文件已通过本机 IDEA MCP `get_file_problems(errorsOnly:false)`，错误、警告和弱警告均为零。四份文档无新增诊断，历史路径和格式诊断已单独记录。MCP 首轮定向构建超时，编译结果由完整 Gradle 构建验证。日志、测试统计及 IDEA 原始结果位于 `build/staging/jei-text-cleanup/`。游戏内默认页高度、槽位悬停与语言资源重载待用户复验。

## 2026-11-27 GUI 槽位渲染状态恢复

材料仓、ME 材料仓和 ME 样板总成此前仅在槽位出口调用 AE 的恢复方法。该方法不指定默认活动纹理单元，不恢复 GUI 亮度和当前颜色；原生光源与 Minecraft 缓存不一致时，直接开启光源也不能恢复实际状态。新增 `GuiItemLighting.prepareSlot()`，在每个资源槽及玩家背包槽的入口和 `finally` 中恢复默认纹理单元、240/240 的 GUI 亮度、白色、透明度测试、颜色写入与深度参数，并关闭后重新开启原版 GUI 物品光源及颜色材质。设置白色前清除颜色缓存。裁剪继续只保存和恢复 scissor 状态。

独立 Pbuffer 离屏检查调用实际 AE 恢复方法作为对照，注入纹理单元及亮度变化、原生颜色与缓存不同步、原生光源与缓存不同步三类状态。实际三维模型的平均通道亮度基准为 53.29，原方法分别降至 4.97、18.05 和 31.43；新方法三项均恢复至 53.29，全部像素与基准一致，OpenGL 无错误。该检查使用本机 NVIDIA OpenGL 4.6，不创建 Minecraft 实例或初始化 FML、Bootstrap。源码、类路径和日志位于 `build/staging/gui-gl-state/`。

Java 25 离线完整构建与 Spotless 通过，317 个套件共 2,002 项测试，失败、错误和跳过均为零。四个 Java 文件已通过本机 IDEA MCP `get_file_problems(errorsOnly:false)`，错误、警告和弱警告均为零。MCP 定向构建报告成功，但提示构建消息采集受限；编译结果另由 Gradle 验证。三份文档无新增诊断，原有 30 项历史报告路径警告和 2 项表格弱警告均位于未修改的内容。完整记录位于 `build/staging/gui-gl-state/`。用户需完整重启后复验三个界面中的同种方块亮度、资源数量、滚动裁剪、悬停和光标拖动物品。

## 2026-11-25 拆卸等待采掘回调完成

此前构建器在 `removedByPlayer` 返回成功后立刻检查方块状态，导致仓室、雪花石膏和 RFTools 屏幕控制器等延迟到 `harvestBlock` 才移除的方块无法拆卸。生存模式现在保留原方块实体和采掘工具，执行采掘回调后再确认状态。回调结束后原状态仍在时，记录失败并跳过该格，防止任务重复采掘。经验只在确认状态变化后发放。

新增三项测试验证延迟移除时可以使用原方块实体和工具、移除遭拒时不执行采掘，以及执行完采掘仍未移除时不发放经验。68 项专项通过。Java 25 离线构建、Spotless 和全量 2,002 项测试通过。本机 IDEA 全级检查覆盖三个 Java 文件，错误、警告和弱警告均为零，文档无新增诊断。证据位于 `build/staging/construction-deferred-removal/`，第三方方块游戏内拆卸待复验。

## 2026-11-25 拆卸前取消控制器成型

构建器预检通过后，通过结构更新所属的调度器边界撤销控制器的成型状态。沿用原有结构失效流程清除绑定、触发未成型事件并同步渲染快照。等原版区块更新处理完后才开始拆卸白壳，避免成型替换模型继续覆盖待拆方块。任务暂停时保持未成型，任务结束、取消及卸载时恢复结构检查；同一控制器有多个拆卸任务时，最后一个任务结束后恢复。

新增测试覆盖未成型通知中的结构绑定清除、暂停期间停止重新匹配，以及多个拆卸任务的释放顺序。34 项结构更新、重载及线程归属专项通过。Java 25 离线完整构建和 Spotless 通过，316 个套件共 1,999 项测试，零失败、错误和跳过。4 个 Java 文件通过本机 IDEA 全级检查，错误、警告及弱警告均为零，文档无新增诊断。证据位于 `build/staging/construction-unform/`。游戏内替换模型与白壳显示待复验。

## 2026-11-24 按施工格数褪色

预检只统计实际进入队列的目标。5,000 格以内共用一次 12 tick 褪色，包括最后放置的流体。更大任务按现有施工组的累计格数选择视觉分界，客户端按视觉段合并几何，搭建与拆卸仍按原顺序逐组执行。

星穹观测站完整施工的 13,695 格分成 5 段，依次为 2,605、2,644、3,085、2,479、2,882 格。隔离验证使用实际服务端特效队列和消息编解码。分散补建 300 格、5,000 格均为一段，5,001 格分成 2,491 和 2,510 格。含流体样例在整体模式下只发送一次完成时间，多段时分别结算固体和流体，旁观者与发起者收到相同的段完成时间。客户端测试确认迟到的流体几何继续当前褪色进度。

Java 25 离线测试共 316 个套件、1,997 项，零失败、错误或跳过。7 个 Java 文件经本机 IDEA 全级检查，错误、警告及弱警告均为零。构建与隔离验证记录在 `build/staging/construction-adaptive-fade/`。游戏内观感待复验。

## 2026-11-24 拆卸计时与回收等待

拆卸沿用搭建计时，从服务端接受请求计到队列结束。发起者通过聊天框看到总用时，全部拆完与仍有未拆除的位置分别使用中英文提示。

拆卸回收优先使用原有 AE 与背包路径。余下的物品、已填充容器和资源包按玩家 UUID 保存到原版世界数据，取消、退出及正常保存后重启均可继续领取。首次装不下时停止继续拆除，提示回收空间不足，每隔 20 个服务端 tick 重试。暂存的物品全部交付后恢复拆卸，避免在世界中成批生成掉落实体。

Java 25 离线测试、打包及 Spotless 分步通过，315 个套件共 1,993 项测试，零失败。新增测试验证部分交付后重读 NBT 保留余量及物品标签，已交付物品不会再次发放。本机 IDEA 全级检查及定向构建通过。游戏内仍需复验背包和 AE 同时装满、暂存物品交付与聊天提示。

## 2026-11-24 拆卸整体变白

拆卸白壳共用开工时间。服务端只在开场等待一次 3 tick 过渡，取消按组启动变白、等待特效发包以及逐组检查能否拆除。流体优先和逆向拆组顺序保留；区段拆完后仍按原版方块更新与结算时间褪色。联机两端须使用同一版施工特效协议。

隔离验证确认一次过渡后可连续处理多组，流体到固体的切换不等待动画，且仍同步各组褪色与旁观者结束提示。证据位于 `build/staging/construction-dismantle-global/`。原版方块拆除吞吐待同存档实测。

Java 25 离线完整构建及 Spotless 通过，314 个测试套件共 1,992 项，零失败。6 个 Java 文件经本机 IDEA 全级检查无错误、警告或弱警告，定向构建通过。文档无新增诊断。

## 2026-11-24 拆卸顺序与组间等待

旧版拆卸从顶部重新分组，且每到一组才发送变白状态并等待 3 tick。新版从同一份完整坐标生成分组，按组号从大到小拆除。流体仍先拆；同阶段的下一组在当前组开始拆除时提前变白。生存模式按任务解析一次融合工具档案，每格仍使用独立物品快照，减少重复 NBT 解析。

隔离验证运行实际服务端特效队列和消息编解码，确认搭建与拆卸分组边界相同、后一组在仍有方块未拆的情况下提前变白、流体先于固体，以及旁观者收到拆卸结束消息。证据见 `build/staging/construction-dismantle/`。实际方块移除吞吐和帧时待同存档实测。

Java 25 离线完整构建、测试和 Spotless 通过。5 个 Java 文件通过本机 IDEA 全级检查，错误、警告和弱警告均为零，定向构建通过。

## 2026-11-24 搭建总用时

服务端接受搭建请求后开始计时，队列处理完全部目标后在发起者的聊天框显示实际经过的秒数。全部完成和留有未完成位置时使用不同的中英文提示。

Java 25 离线完整构建及 Spotless 通过，314 个测试套件共 1,992 项，零失败。两个 Java 文件和两份语言文件通过本机 IDEA 全级检查，错误、警告和弱警告均为零，定向构建通过。文档检查提示均位于原有表格和历史报告链接。游戏内聊天显示待复验。

## 2026-11-24 施工按相邻方块分组

服务端在预检阶段按面相邻关系划分施工目标，每组以 500 格为目标。上下相邻方块仍按支撑顺序分组，搭建从下方开始，拆卸从上方开始。组数最多 32。超过上限时增加容量，优先将未满的相邻部分合并，分组步骤计入现有的施工预算并可跨 tick。流体施工顺序及每组独立褪色保留。

星穹观测站的 13,695 格分成 27 个面相连的组，最小组 238 格，最大组 630 格。隔离程序使用实际特效队列和消息编解码与 `592605d` 对照。首次几何仍为 28 包，组号使总量从 19,698 字节增至 22,962 字节。跨区块组在最后一格完成、等原版更新发出后开始褪色，每位旁观者收到一次 44 字节的状态更新。几何未变时，返回范围所需的状态和恢复显示由 332 字节降至 58 字节。远处旁观者未收到特效。字节数包含 Forge 消息编号，未计入传输压缩。

离屏使用观测站同一视角复验，分组前后满白画面相同，开启及关闭 VBO 时均只提交一次。满白与多种透明度同时出现时，两种模式均提交两次。动画组边界将外表面划分为更多白壳网格，顶点由 24,128 增至 31,096。游戏内帧时及褪色观感仍需按[复验步骤](structure-tools.md#游戏内复验)检查。

Java 25 离线完整构建及 Spotless 通过，314 个测试套件共 1,992 项，零失败、错误及跳过。施工专项 50 项。11 个改动的 Java 文件通过本机 IDEA 全级检查，错误、警告及弱警告均为零，定向构建通过。四份文档无新增诊断。证据位于 `build/staging/construction-connected-groups/`。

## 2026-11-24 施工渲染合批、刻时与特效发包

白壳按任务共享顶点缓冲，先按完整结构距离及区段视锥筛选网格，再合并绘制。满白区段写入深度，褪色区段保留各自透明度。开场白线期间可以用剩余的构建预算提前准备固体白壳。以星穹观测站的 13,695 格遍历 2,048 种区块对齐，旧版满白需要 60 至 97 次提交。选取其中一种对齐做离屏对照，满白时由 76 次降到 1 次，满白与不同透明度的褪色区段同时存在时共 2 次，开关 VBO 的结果一致。近地视角开启深度写入后通过深度测试的片元数约少 65%。游戏内帧时仍待复验。

施工队列在 `ServerTickEvent.START` 执行。装载的 Forge 字节码在 `START` 前读取计时，在 `END` 前写入整刻耗时；因此施工计入 `/forge tps` 的 `Overall`。维度行只统计各自世界的更新，整刻低于 50 ms 时 TPS 仍显示 20。施工特效在当刻方块操作前同步，已经完成的区段在上一刻原版更新发出后开始褪色。

按原版区块观看关系和完整结构外 32 格发送特效。首次发送任务范围与开工参数，其余几何及提示不重复发送这些字段。收尾阶段每位接收者只收到一次结束消息。客户端监听原版区块卸载，服务端无需另发逐区段卸载消息。离开距离范围时停止同步几何，返回时凭区段版本补发变化或未接收的区段。提示数值变化才发送，完成显示由结束消息触发。

使用同一组观测站坐标和 28 个传输区段，对比 `148a866` 与当前实现。隔离程序运行实际服务端特效队列与 Netty 编解码，字节数包含 Forge 消息编号，未计入传输层开销和压缩。

- 近处旁观者首次接收仍为 28 包，总字节数从 20,672 降到 19,698。
- 远处旁观者即使仍观看原版区块，也不再接收原先的 28 包、20,672 字节。
- 含一个排除坐标的区段完成增量仍为 1 包，从 72 字节降到 46 字节。
- 拆卸收尾时旁观者加入，由 56 包、22,636 字节降到 29 包、21,014 字节。
- 原版卸载含两个区段的区块，由 2 包、48 字节减为 0 包。

玩家在不卸载原版区块的情况下走出范围，收到 14 字节的隐藏消息，范围外未收到区段更新。一个区段发生变化时，返回只收到一个区段快照和一个恢复显示消息，共 1,084 字节；没有变化时只收到 14 字节的恢复显示消息。隔离程序同时核对了取消、区块重新加载、状态去重、晚到者的结束消息顺序和快照的当前阶段。联机时双方须使用同一版模组。

Java 25 离线完整构建和 Spotless 通过，313 个测试套件共 1,982 项，失败、错误及跳过均为零。11 个改动 Java 文件经本机 IDEA MCP `errorsOnly:false` 检查，错误、警告及弱警告均为零，定向构建通过。证据位于 `build/staging/construction-shell-audit/`。下一步按[游戏内复验](structure-tools.md#游戏内复验)检查满白帧时、`Overall` 刻时及多人切换距离范围时的动画。

## 2026-11-23 施工线框与结束提示时长

开场白线仍按施工格数对数增长，时长翻倍至 6–28 tick。拆卸收尾白线从 10 tick 延长至 20 tick。发起者的结束提示独立保留 60 个客户端 tick，区段白壳仍在 8 tick 内淡出。旁观者按收尾动画时间清理，不延长服务端几何保留时间来显示提示。

Java 25 离线完整构建和 Spotless 通过。现有拆卸动画测试覆盖收尾白线淡出后发起者的提示仍可显示。本机 IDEA MCP 全级检查 4 个 Java 文件，错误、警告及弱警告均为零，定向构建通过。证据位于 `build/staging/construction-display-duration/`，显示时长待游戏内复验。

## 2026-11-23 施工预算热修改与观测站转向

删除固定预算的 `BuilderConfig`。首次加载 `config/prototype_eng/builder.cfg` 时移除旧批量格数和间隔，保留其他设置，新增默认值为 10 ms 的 `construction.tickBudgetMillis`。管理员可用 `/pe builder budget <毫秒>` 更新并保存，或在编辑文件后执行 `/pe builder reload`。所有维度的搭建与拆卸共用预算，正在执行的队列从下一 tick 读到新值。延后的光照、邻居通知和特效发送独立结算。

星穹观测站锚点已注册水平四向，金色面指示正面。构建器预览、实际施工和成型检查读取锚点当前朝向。旧锚点的 metadata `0` 仍表示朝北。`/pe_examples kit observatory` 同时发放转向工具；游戏内先拆卸原有建筑，再更改锚点朝向。

Java 25 离线完整构建和 Spotless 通过，312 个测试套件共 1,980 项，失败、错误及跳过均为零。使用隔离的 Forge 配置文件验证旧键迁移、其他配置保留、写回、重载和无效值拒绝。本机 IDEA MCP 全级检查 10 个 Java 和 6 个资源文件，错误、警告及弱警告均为零，定向构建通过。示例的两个改动文件位于 IDEA 排除目录，已随其余示例共 32 个 Java 文件独立编译。新版示例已安装到 `run/mods`，相关字节码与最终源码重新编译后相同。证据位于 `build/staging/builder-budget-config/`。游戏内按[观测站复验](../run/README.md#星穹观测站)检查九宫格、转向后搭拆和运行中修改预算。

## 2026-11-23 外部主方块旋转注册

外部主方块默认使用当前结构声明的原朝向，方向工具和预览快捷键都不能旋转。显式注册水平四向、正面六向或完整二十四向后，施工和拆卸读取实际姿态，构建器和 HEI 使用对应的预测状态绘制并点选原点主方块。对准已注册主方块打开独立投影时，先显示当前朝向；已注册旋转规则的投影可主动切换跟随或转向。固定姿态随服务端结构热重载更新。

方向工具查验原版编辑权限后调用服务端旋转回调，只有旋转成功才消耗耐久。读取得到当前状态及可空方块实体，可自定义预测和旋转。四向、六向提供方块状态预设；二十四向可使用自定义方块实体存储，或复用支持完整朝向的 AE 方块实体和原生预测。无方块实体时，从预设生成的模型状态反查姿态，保证 AE 中正面朝南、顶部朝东或朝西时的预览与实际更新一致。注册方法和脚本入口见[结构工具](structure-tools.md#外部主方块注册)。

验证：Java 25 离线完整构建和 Spotless 通过，312 个测试套件共 1979 项，失败、错误及跳过均为零。37 项专项涵盖固定朝向、投影限制、方向工具、ZenScript SDK、施工与预览的二十四向坐标一致性，以及 AE 二十四向的真实模型状态和方块实体保存重读。本机 IDEA MCP 以 `errorsOnly:false` 检查 25 个 Java 文件，错误、警告及弱警告均为零，定向构建通过；示例 Java 位于 IDEA 排除目录。开发示例 32 个 Java 文件独立编译通过，并已安装至 `run/mods`。验证记录见 `build/staging/anchor-rotation/`。未启动 Minecraft；游戏内可按[方位信标](../run/README.md#方位信标)验收固定和四向锚点，再用注册了二十四向的 AE 锚点复验转向后退出重进。

## 2026-11-23 施工区段与放置预算

构建器以白色整体棱线开场，按区块内 `16 × 16 × 8` 区段依次搭建。区段完成并发出原版方块更新后整片褪色，流体在所有固体和邻居通知完成后才放置。拆卸先清理流体，同一高度的区段可同时开始变白。客户端按完整包围盒做 32 格距离裁剪，再做视锥裁剪，使用标准深度偏移绘制白壳。已褪色的区段按服务端阶段回放。未增加 Mixin 或外部依赖。

全服共享的 20 ms 在施工队列间按实际耗时分配。放置过程中逐次核对截止时间，空闲份额可交给其他队列。当刻放置后的光照、邻居通知与特效发送独立处理，不从施工份额预扣。静态快路径覆盖星穹观测站所用的全部材质，在已加载区块内执行，保留原版柱高及天空光、Forge 可取消事件、退款和回滚。

外部主方块进入 HEI 与构建器的结构预览。服务端成型回调接收当前 `IBlockState` 与可空 `TileEntity`。施工队列和操作进度保存在服务端，移动构建器、重绑或打开界面不会中断该队列。使用原构建器可暂停或恢复。

验证：Java 25 离线完整构建与 Spotless 通过，311 个测试套件共 1969 项，失败、错误及跳过均为零，其中施工与预览相关测试 55 项。本机 IDEA MCP 以 `errorsOnly:false` 检查 38 个 Java 文件和 2 个语言文件，错误、警告及弱警告均为零。另有两个观测站示例源码在 IDEA 排除目录；示例模组已独立编译并安装到 `run/mods`。

构建和检查结果位于 `build/staging/construction-sections/`。已核对 Forge 的平均刻统计在施工回调之前记录。当前版本未启动游戏，放置吞吐、包含施工回调的整刻耗时及客户端帧时间待按[游戏内复验](structure-tools.md#游戏内复验)取得同存档的对照数据。

## 2026-11-23 星穹观测站施工示例

开发示例模组注册了独立的星穹观测站锚点及其 13,695 格的结构。建筑采用三色玻璃穹顶、石英塔楼与回廊，内有发光星轨仪，后院用海晶灯布置灯池。`/pe_examples kit observatory` 发放锚点与机械构建器，使用常规施工流程，可反复搭拆。操作与距离复验见[星穹观测站](../run/README.md#星穹观测站)。

离线导出当前开发类路径，31 个示例 Java 文件编译通过并安装到 `run/mods`。已读取实际布局，确认所有方块连通，正门和两侧回廊通道无占位，锚点不在拆卸范围内。检查了产物内的编译类、模型、语言文件和原版模型纹理引用。IDEA MCP 全级检查通过两个语言和三个模型配置文件；三个示例 Java 文件位于排除目录，IDEA 未给出诊断，编译由示例构建脚本验证。证据在 `build/staging/observatory/`，含由实际结构坐标生成的示意图。未启动游戏，施工动画和实际光照待实机复验。

## 2026-11-23 施工距离、线框与批量光照

自动搭建从白色线框开始，拆卸后白色线框淡出；独立的手动预览仍按原有规则显示。完整结构包围盒包含已匹配和预检排除的有效坐标。发起者与旁观者到包围盒最近点的三维距离超过 32 格时，客户端停止绘制和上传网格，发起者的施工 HUD 和缺料提示也隐藏。返回范围时继续当前阶段。结构快照和发起者状态包各增加两个打包角点，共 16 字节；增量包大小不变。

快速放置和回滚在原版区块内维护高度和天空光，额外的光照检查按世界与坐标去重，在各队列放置结束后调用原版检查。每个队列按近期检查耗时预留份额，剩余检查在下一 tick 的原版世界更新前优先执行，并计入该 tick 的全服 10 ms 预算。取消放置时按该格最终状态结算；方块实体、流体和其他常规放置继续使用原版路径。保留截止检查，删除超时统计和日志。

验证：Java 25 离线 Spotless、58 项施工专项（14 个套件）和完整 Gradle 构建通过；完整测试 1957 项（309 个套件），失败、错误及跳过均为零。14 个 Java 文件通过本机 IDEA 全级检查，错误、警告和弱警告均为零，定向构建通过。四份文档无新增诊断。验证文件见 `build/staging/construction-range/`。未启动 Minecraft，游戏内光照、多人显示及施工吞吐按[结构工具](structure-tools.md#2026-11-23-施工动画与全服预算)复验。

## 2026-11-23 施工动画与全服预算

机械构建器在预检准入后关闭界面，自动 AE 合成使用原生确认。搭建显示投影、白色线框、白色形体，再自下而上露出已放置的方块材质；拆卸自上而下变白，拆除后过渡为线框和投影。发起者的 HUD 显示还缺、错误和未加载的格数，成功文字先变绿，过渡结束后外框再变绿。进出视距按区块更新当前阶段，换世界和同维度重生清理旧特效。

所有维度的施工、拆卸和特效发送在机器调度后共用每 tick 10 ms。剩余预算按可执行队列数量均分，轮换首个队列；暂停、等待 AE 确认和等待片头动画的任务只做限时状态检查。结构展开、排序、库存预检及特效发布分段执行，单次方块、事件或模组库存回调超时后不再继续当次份额。安全的普通空气位使用已加载区块的公开放置方法，通过后再通知客户端和邻居；保留原有权限、保护事件、快照恢复和退款。已有施工设置及 AE 供料、回收按原规则处理。

服务端只发送用于生成网格的位置掩码和阶段状态。客户端通过原版粒子世界渲染入口绘制，按 32 格区段做视锥裁剪，复用 VBO 或显示列表，并按帧限制新网格构建和上传。两侧可通过原版性能分析查看 `peConstruction`，客户端在 F3 中显示提交与上传数。未增加 Mixin 或外部依赖。

验证：Java 25 离线 Spotless 和 Gradle 完整构建通过；50 项专项测试、11 个套件，完整测试 1951 项、308 个套件，失败、错误和跳过均为零。实际调用编码器后，6,000 格样例的初始快照合计 2,158 字节，全部施工后的回放快照合计 4,206 字节，均含 Forge 消息编号，不含外层网络开销。27 个 Java 和 2 个语言文件逐文件本机 IDEA 全级检查，错误、警告和弱警告均为零，Java 定向构建通过。4 个文档与修改前对照，无新增诊断。

证据目录为 `build/staging/construction-effects/`，包含专项及完整测试日志、XML 结果、本机 IDEA 报告、封包尺寸和参考 GIF 抽帧。游戏内动画、旁观者同步、实际施工吞吐和帧耗待实机复验，步骤见[结构工具](structure-tools.md#2026-11-23-施工动画与全服预算)。

## 2026-11-23 研究材料采用 AE 原生显示槽位

研究总览的当前材料、详情材料与物品奖励，以及研究站材料，统一采用客户端 AE InaccessibleSlot。AE GenericStackInv 与 ConfigGuiInventory 提供资源和原生包装，显示库存允许保存完整 long 数量及数量为零的资源身份；图标、数量标记、高亮与 tooltip 使用 AEBaseGui 原生方法。总览在恢复缩放矩阵后绘制原生 tooltip，研究站材料下方保留剩余可用/剩余需消耗，左侧可用量继续按剩余需求封顶。

ResearchDisplaySlots 只管理可见槽位、坐标换算、裁剪边界与帧间复用。滚出正文的部分不参与命中，切换、关闭详情或改变窗口时清除旧槽位；编辑弹窗和右键菜单阻止读取底层材料。显示槽位不加入服务端容器，GUI 拦截库存点击和快捷栏交换，并明确让 Mouse Tweaks 忽略这些槽位。

按实际 v1.1.1 AE 依赖的字节码核实，AE 自带 MixinGuiContainerWrapper 已调用 GenericIngredientHelper.unwrapWrappedIngredient，AEGuiHandler 也已通过 getStackUnderMouse 读取通用资源。此前新增的研究 GUI 专用 slot ingredient 注册已撤销，PrototypeJeiPlugin 与本轮开始时相同，总览原有 JEI 覆盖层设置保留。书签和配方查询直接使用 AE 自带处理，未新增转换器或外部依赖。

验证：27 项专项通过，包含缩放与滚动裁剪、绘制顺序、帧间复用、零需求资源身份及完整 long 数量。完整离线 Gradle spotlessApply/build 和 1938 tests / 305 suites 通过，失败、错误和跳过均为零。4 个 Java 文件逐文件本机 MCP get_file_problems(errorsOnly:false) 错误、警告、弱警告均为零，IDEA 四文件定向构建成功。文档诊断按修改前内容核对，新增诊断为零；既有表格格式与本地路径解析诊断单独保留。

证据目录为 build/research-material-slots-20261123/，包括 targeted-native.log、targeted-native-summary.json、targeted-native-results、build-native.log、full-native-summary.json、full-native-results、idea-files-final.json、idea-build-final.json、diagnostics-baseline.json 与 ae-display-native-bytecode.txt。同步维护需求规范、研究界面文档和索引，完成本地英文提交，不推送，保留 AGENTS.md 用户修改。未启动 Minecraft；原生图标、tooltip、游戏内 JEI 查询和书签仍需用户重启复验。

## 2026-11-23 有效研究站需求与网络进度限制

总览详情的设备开始条件合并为一行“有效研究站等级”，右侧显示服务端同步的实际等级，删除名称中的“≥ N”。有效等级取活动中心与最高授权研究站等级的较小值；按钮禁用、研究方块红框和设备不足提示使用同一规则。顶部中心与最高研究站的实际设备信息继续显示，手动研究仍显示原手动条件。中英文本同步调整。

原研究站只按已支付材料限制时间，网络资源可以单独落后，导致总时间满而某项资源仍为零。现在先计算本次实际资源累计量，再按每项网络资源支持的完整 tick 限制总时间，同时保留材料种类等权平均开放比例和每台工作站至多贡献 1 tick 的上限。快资源可以先累计，达到总量后不再扣取；缺项为零时总时间停止，补足后继续。整数边界附近按实际 double 数量精确计算，防止舍入提前开放未支付的时间。材料、FE、网络和进度仍共同提交，无实际贡献的站不扣 FE 并释放并发。

总览节点、详情、当前研究面板与研究站视图统一按资源支持量显示。已保存时间领先资源时保留原始时间和支付记录，视图只显示资源支持的部分；读取界面不修改进度或触发保存，资源补齐后正常完成。没有网络需求与手动研究不增加网络限制。

验证：45 项研究专项通过，包含缺项停时、快慢资源独立支付、NBT 恢复后不重复扣料、小数供给、多站加速、long 时间边界、无供给时释放并发与不扣 FE，以及领先时间读档后的显示与完成。完整离线 Gradle spotlessApply/build 和 1935 tests / 304 suites 通过，失败、错误和跳过均为零。10 个 Java 与 2 个语言文件逐文件本机 get_file_problems(errorsOnly:false) 最终错误、警告和弱警告均为零，IDEA 十文件定向构建成功。首轮可空分析警告已按实际对象条件修正。7 份文档无新增诊断，原有表格格式和旧路径诊断按修改前内容对照单独记录。

证据目录为 build/research-progress-gating-20261123/，包括 build-verified.log、targeted-summary.json、full-test-summary.json、targeted-results、full-results、all-source-idea-final.json、idea-build-final.json 和 document-diagnostics-baseline.json。首次 MCP 连接拒绝后，由用户打开 IDEA 恢复连接，未操作桌面或修改 IDE 设置。同步维护研究站、总览、Java/ZS API、需求规范和索引，完成本地英文提交，不推送，保留 AGENTS.md 用户修改。未启动 Minecraft，界面显示与实际网络供给仍需用户重启复验。

## 2026-11-22 配方池底层类型开放注册

RecipePoolType 改为按 ResourceLocation 注册的不可变工厂类型，公开 register(id, factory)、require(ResourceLocation/String)、id() 和 create 方法。Factory 直接接收池 ID、标题和完整配方列表，返回外部实现的 RecipePool。内置 SINGLE_INPUT 和 GENERAL 也通过同一注册表建立，完整 ID 分别为 prototype_eng:single_input 和 prototype_eng:general。短名统一使用 prototype_eng 命名空间，禁止未知类型改用默认池；重复注册不会覆盖旧工厂。注册和查询只操作类型信息，不执行工厂或枚举任何可选模组来源。

ZS ZenRecipePool.poolType 不再使用固定字符串分支，直接查询同一注册表，可选择 addon:custom。普通池仍明确拒绝切换，导入池及其公共配置、辅助材料和 JEI 包装继续修改同一惰性来源，首次访问后禁止改动。工厂仅在首次初始化时调用，必须保留池 ID、标题及配方的准确实例和顺序，null 或破坏定义的结果明确失败，由导入入口记录日志并保留失败状态，后续读取不重跑来源或工厂。冻结委托实际底层的 freeze，保留外部策略、类型、准确配方及机器绑定，并拒绝 null 冻结结果。

新增五项行为测试：外部策略实际改变匹配优先级，注册及选择不提前读取，冻结替换准确配方并保留机器，重复与未知 ID 不执行工厂，创建异常和 null 结果保持失败，不同池身份、标题、成员、顺序或配方对象被错误更改时拒绝，以及真实 ZS 经公共配置和辅助材料包装后选择外部类型。既有缺可选模组隔离测试改用 getter 返回类型反射，保留全部 70 个工厂及非空回调的惰性加载验证。

验证：完整离线 Gradle spotlessApply/build、1930 tests / 304 suites 通过，失败、错误、跳过均为零；24 项专项覆盖上述行为、原有单输入事务、全部 Java/ZS 工厂及可选来源隔离。6 个修改或新增 Java 文件逐文件本机 MCP get_file_problems(errorsOnly:false) 最终错误、警告、弱警告均为零，IDEA 六文件定向构建成功。首轮测试仅旧隔离夹具的 Enum 强转失败，已改为反射 getter 返回类型并完整复验；初次检查的一项不必要全限定类名已改为 import。文档新增诊断为零，既有诊断按修改前内容对照保存。

证据位于 build/extensible-pool-types-20261122/：build.log、full-test-summary.json、targeted-tests-final.log、targeted-summary.json、targeted-results、all-java-idea-final.json、idea-build-final.json 和 document-diagnostics-baseline.json；首轮失败日志及 initial-results 保留。同步更新 API、ZS 参考、配方规范、机器目录和索引，完成本地英文提交，不推送，保留 AGENTS.md 用户修改。未新增外部库，未启动 Minecraft 客户端或服务端。

## 2026-11-22 其他机器独立配方池扩展

新增 58 个独立 Java/ZS 池：IC2 12 个、NuclearCraft Overhauled 19 个、TConstruct 3 个、Thaumcraft 6 一个、Thermal Expansion 23 个。连同原有来源共 70 个，按 modid 分包，每种机器或工作模式有公开具体池类，允许同源创建不同实例。构造、类型设置和公共配置不枚举来源，首次实际读取才转换；各池保留直接 OnCreate 参数、省略或显式 null 跳过回调、false 拒绝配方、异常记录并传播。默认依据主输入数量和阶段设置为 44 个 SINGLE_INPUT、26 个 GENERAL，首次读取前可双向切换，最终定义仍按实际单输入规则验证。冻结保留具体类、准确配方与机器绑定，已初始化池复制不重新读取来源或执行回调。

IC2 补提取、离心、切块、金属成形三模式、洗矿、罐装两模式、电解、发酵和高炉。洗矿水量、逐 tick 高炉空气、电解时长及 EU 使用原来源数据，4 FE/EU；热量、硬度和发酵跨配方肥料累计通过直接参数交给宿主处理。NC 覆盖 20 个普通加工机与三种加工多方块，普通基准读取 SDK 容器中配置后的时长和功率，多方块读取其 Logic 配置，保留材料备选、概率产物和专有参数。ElectricFurnace 包含自定义及原版熔炉来源，自定义优先。

匠魂补晾晒、浇铸台和浇铸盆，保留 RecipeMatch、数量、冷却时间及模具消耗规则；标准偏好产物在首次读取时生成快照。TC6 补坩埚，保留原催化材料和产物，本质支付及研究资格由宿主添加。Thermal 补酿造、普通/生物离心、充能、压缩四模式、熔融、附魔两模式、挤压两模式、电炉/热解、凝结、打粉、精炼两模式、锯木、感应炉及灌注/抽取。保持各 manager 原生匹配、通配 metadata、NBT 及稳定排序；经验流体、杂酚油、实际流体消耗和不同副产物分布按来源执行，不按主料删除其他副料配方。Compactor ALL 为独立来源表，不合并 Plate/Coin/Gear。

新增公共 ResourcePresenceRequirement 与 ZS Requirement.presence。START 及其预检共用普通固定、fuzzy、dynamic 和来源分配，检查后释放临时预留，不扣料、不持有长期资源锁、不按并行放大。非消耗模具和 Extruder 冷热流体各 1000 mB 门槛使用该需求；相同资源的普通消耗量单独处理。JEI 显示存在数量与非消耗说明，样板转换递归检查 scoped 标记并排除这些输入，不产生空候选组，普通消耗及产物仍保留。

完整离线 Gradle spotlessApply/build 通过，1925 tests / 303 suites，失败、错误和跳过均为零，相对上一检查点新增 52 项行为测试。84 项来源转换与事务专项、全部 70 个 ZS 工厂的真实编译执行、Java/ZS 非空回调缺可选模组隔离、动态材料与 NBT、非消耗临时预留释放、并行共享以及 JEI 到样板的真实转换均已验证。178 个修改或新增 Java 文件与 2 个语言文件逐文件 get_file_problems(errorsOnly:false) 最终错误、警告、弱警告均为零。IDEA 全量定向及整项目构建均超时且未返回错误，最终 JEI 三文件定向构建成功，完整编译以 Gradle 成功结果为据。文档 Java 用例使用真实项目 SDK 编译；新目录及来源说明全级零诊断，既有文档诊断按修改前内容对照记录。

完整来源、默认底层、Java/ZS 直接参数、用例和无法静态导入的来源见 [机器配方池目录](machine-recipe-pools.md)。NC 核反应堆热量、通量、涡轮转速、世界辐射，IC2 动态回收/容器及专用 UU/HU，匠魂动态桶浇铸和 TC6 动态世界/玩家操作没有替换成不完整普通配方。证据位于 build/more-machine-pools-20261122/：verified-build.log、full-test-summary.json 与 full-results、targeted-summary-final.json、all-source-idea-final.json、idea-build-final.json、document-diagnostics-baseline.json、documentation-compile.log；各来源 manifest、excluded 和 javap 记录保留实际 SDK 审计。同步更新规范、API、ZS 参考及阅读索引，完成本地英文提交，不推送，保留 AGENTS.md 用户修改。未新增外部库，未启动 Minecraft 客户端或服务端。

## 2026-11-22 普通配方输入输出与能源编辑

导入遍历回调、普通 Java 创建及 ZS Builder.create/from 共用 RecipeBuilder 的完整编辑方法。新增 addInput/addOutput/addInputPerTick/addOutputPerTick，按需求 ID 追加普通 START/END/TICK 资源，缺少 ID 时新建正常资源需求，已有 ID 的类型不符时明确失败。新增四类 remove 方法，START 索引按固定、fuzzy、dynamic 组排列，后两者删除完整逻辑输入；END 索引按固定输出和随机候选排列，保留剩余权重、pickCount 及空候选池。clearInputs/clearOutputs 提供指定 ID 与全顶层版本，清除相应方向的完整阶段数据，保留另一侧、能量、事件和嵌套容器，不自动递归修改独立时序。

energy(id, input, inputPerTick, outputPerTick, output) 设置四阶段 FE，已有需求保留 voidExcessOutputs 与 InputAllocation，缺失时创建普通能量需求。requirement/resources/energy 查询正常定义，replaceRequirement 按同 ID 替换且保持列表位置，removeRequirement 删除整项需求。材料编辑复制变化列表，使用原类型和 ID 建立新需求 definition；替换普通定义保留准确实例，替换 effective view 时建立携带新 payload 的正常 definition。原来源、此前 build 和查询快照不受后续修改影响。缺失、类型错误、越界、负能量与无效材料必须在安装新定义前报错，需求集合整体设置也先验证再修改。

ZS 提供对等方法。需求快照新增 isResource/isEnergy、inputCount/outputCount、inputCandidates/output、inputsPerTick/outputsPerTick 与四阶段 FE 查询。dynamic 返回声明的展示候选，允许空列表，实际 matcher、pattern、数量和候选排序保留。追加到已有资源需求时继承其概率与来源分配；需要独立处理的附加材料使用新需求 ID。完整签名与脚本见 [recipe-imports.md](recipe-imports.md#编辑普通配方)。

验证：完整离线 Gradle spotlessApply/build、1873 tests / 294 suites 通过，失败、错误与跳过均为零。本轮新增 8 项行为测试，52 项专项通过：复杂 payload 字段保留、模糊/动态整槽删除、随机权重与空池、顶层清空不修改嵌套、四阶段 FE 修改、新 definition 与快照隔离、错误原子性，以及普通配方与真实 Furnace 导入共用同一 ZS 编辑函数。实际资源与 EnergyBuffer 事务验证缺 FE 时不扣材料，补足后只消费修改后的数量并生成修改后的产物；半程与完成后的 NBT 恢复不会重复支付或产出。5 个修改或新增 Java 文件本机 MCP get_file_problems(errorsOnly:false) 最终错误、警告与弱警告均为零，IDEA 定向构建成功。

新导入编辑文档 IDEA 全级零诊断；API、ZS 参考、配方与开发规范中的已有诊断已按 HEAD 比对，新增诊断为零。证据位于 build/recipe-editing-20261122/，完整日志 build.log，测试统计 full-test-summary.json，专项原始结果 targeted-results，Java 检查 all-java-idea-final.json，IDEA 构建 idea-build-final.json，文档基线 document-diagnostics-baseline.json。同步维护规范、索引及 Java/ZS 文档，完成本地英文提交，不推送，保留 AGENTS.md 用户修改。未启动 Minecraft 客户端或服务端。

## 2026-11-22 导入池独立回调与底层类型选择

十二类导入池各自公开嵌套 OnCreate 接口，参数直接按该来源定义，不再使用统一 ImportedRecipe 或来源 Context。熔炉为 recipe、float experience，IC2 为 recipe、NBT metadata，NC 为 recipe、时长、功率、辐射和 extras，匠魂熔炼为 recipe、两个温度，合金仅为 recipe，TC6 为 recipe、来源 ID、本质、不稳定度、研究键和具体主输入，Thermal 为 recipe、能量、水、副产物概率和肥料标记。ZS 对应转换为基础值、IData 和 IItemStack；熔炉保留原生小数经验。省略或显式传 null 都不创建默认返回 true 的函数，不复制仅供回调使用的元数据，不构造 ZS 桥接参数或执行回调。回调拒绝与来源转换失败分别处理，回调异常传播至初始化入口记录日志并保存失败，不重复执行。

新增 RecipePoolType.SINGLE_INPUT/GENERAL 和首次读取前的 poolType 方法，分别创建实际 SimpleRecipePool/DefaultRecipePool。默认单输入来源为熔炉、IC2 压缩机和打粉机、匠魂熔炼、NC 熔化机，其余七类默认通用池。NC SDK 已确认 MelterRecipes 的输入槽为一个物品、零流体。首次读取前可多次修改类型，初始化执行中、成功或失败后禁止修改。Java implementation 会触发首次初始化，poolType getter 不会。ZS 的公共材料、需求、时长及 JEI 包装保留原惰性来源引用，配置链之后仍可设置底层。

SimpleRecipePool.forRecipes 验证最终定义恰好有一个平铺的 START 主输入，允许固定、模糊和动态输入，保留来源原生匹配与 NBT 规则。固定输入满足稳定条件时使用原数量索引，无法证明下界时保留候选；额外能量、事件和输出按完整需求执行。多个主输入、TICK 资源输入及 SELECTIVE/CHECKPOINT 嵌套定义明确失败，禁止自动改用通用池。公共辅助材料独立参与普通事务，缺料、并行和回滚保持完整。冻结保留具体来源类、底层模式、准确配方与机器绑定。JEI 按实际底层识别单输入池，页面绑定外层 canonical 池；最终显示需要多个输入槽时使用普通网格，不省略动态候选或辅助材料。

TC6 的 ZS 创建桥接使用嵌套处理器，构造非空回调时不提前链接可选 AspectList 参数。隔离测试拒绝加载六类可选来源包，并为全部十二种工厂传入非空 Proxy，确认构造不调用回调、不加载来源且仍允许设置底层类型。NC extras 保留数值类型、嵌套列表及只读 IData；NBT 输入先复制，避免字节和整数数组共享原数据。未知类型及 null 字段明确抛出异常。该转换不承诺复制由 Java 调用方已经标记 immutable 的 IData 的内部数组。

验证：完整离线 Gradle build、全部 Spotless、1865 tests / 293 suites 通过，失败、错误和跳过均为零。本轮新增 17 项行为测试，覆盖实际底层、首次读取与冻结、回调参数/拒绝/异常、动态 NBT 匹配、辅助材料事务、JEI 更新和 extras 转换；66 项专项及后续非空回调隔离、4 项 extras 验证均通过。56 个修改或新增 Java 文件本机 MCP get_file_problems(errorsOnly:false) 最终错误、警告和弱警告均为零，IDEA 定向构建成功。文档 Java 用例使用项目真实 SDK 编译通过，ZS 行为通过原编译与执行测试验证。新导入文档全级零诊断；api.md 一项弱警告、api-zs-reference.md 两项弱警告、docs/recipes.md 29 项错误/335 项警告/1 项弱警告均对应修改前已有内容，基线比对没有新增诊断。

本轮证据位于 build/import-pool-strategies-20261122/，最终日志 verified-build.log，全量测试统计 full-test-summary.json，Java 检查 all-java-idea-final.json，IDEA 构建 idea-build-final.json，文档编译及隔离 documentation-optional-data-verified.log，文档诊断基线 document-diagnostics-baseline.json。来源默认形状证据为 nc-melter-sdk-shape-javap.txt，初始测试夹具及验证脚本依赖问题的失败日志已保留，最终结果均通过。同步维护规范、Java/ZS API 与使用文档，完成本地英文提交，不推送，保留 AGENTS.md 用户修改。未启动 Minecraft 客户端或服务端，实际安装来源模组的注册及 JEI 效果由用户复验。

## 2026-11-22 通用配方池配置与独立模组导入池

`RecipePool` 接口新增公共完整需求、辅助材料、START/TICK/END 事件、时长、分组、线程上限和最终并行选择配置，单个 `RecipeBuilder` 共用同一需求与事件接口。配置返回新声明，应用于初始及追加注册配方，保留准确 canonical、revision 和 codec。纯材料/能量配置沿原提供者候选策略，单输入辅助材料仍只用原主输入查候选；任意回调、属性、选择器或最终并行选择无法保证输入下界时保留全池组兼容候选。事件使用原可逆事务，线程由机器 executionPolicy 决定，probe 不执行事件，改变准入前提需显式 preparation。

按用户最后确认，每种来源各有独立公开 Java 池类与 ZS 类型，并按 minecraft、ic2、nuclearcraft、tconstruct、thaumcraft、thermalexpansion 分包，共十二类。Java 直接构造，ZS 使用各具体类 create；实例 ID 只标识本池，没有来源 ID 索引适配器的注册表。构造及元数据/公共配置不读取来源，首次实际访问才转换并逐配方调用该池专有创建回调；可编辑配方及具体上下文、boolean 拒绝、无额外上下文的单参数回调均已接入。多个实例独立筛选、配置和保存结果，失败记录日志且不重跑已发生回调。冻结后保留各具体类型、准确配方和机器绑定，复制目录不重读来源或重放回调。

来源保留真实材料与匹配：IC2 输入备选、数量、元数据和全部输出；NCO 物品/流体不同数量备选、时长/功率倍率、最小概率产量及流体步长；匠魂 amountNeeded/真实 matches 与全量合金流体；TC6 每个主输入只生成对应 NBT 产物；Thermal 两组保留肥料、水、全部来源与独立概率副产物，精确支付总 FE。IC2 和 Thermal 的无序来源集合先按明确 IO/数量/元数据稳定排序再编号，集合反序不改变 ID 对应内容。NC 概率输入无法按普通需求保留单槽选键及随机实际扣量，明确记录错误并拒绝；TC6 本质、研究资格及匠魂温度保留在上下文，机器通过回调添加实际规则。具体映射见 [recipe-imports.md](recipe-imports.md)。

可选 SDK 仅 compileOnly、非传递依赖，不打包或自动安装来源模组。声明可选 after 加载顺序，使正常配方事件位于来源 post-init 之后。新增依赖的访问变换器会公开 GuiContainer.drawSlot，四处 GUI 重写同步公开。ZS 普通池、组合池和导入池统一支持公共配置，并在实际注册事件中建立延迟导入的准确 codec。JEI 不展示阶段事件的内部类型 ID。

验证：最终完整离线 Gradle `build`、全部 Spotless 与 1848 tests / 291 suites 通过，失败、错误、跳过均为零。相较前一检查点新增 31 项行为用例，覆盖公共需求/材料事务、幂等追加、预算候选、事件 probe/回滚、惰性与多实例、并发首次读取、失败缓存、具体类型冻结、真实 SDK 转换和来源重排，以及真实 ZS 编译和拒绝全部六类可选模组包的隔离加载。82 Java 本机 MCP `get_file_problems(errorsOnly:false)` 最终错误、警告、弱警告均为零，IDEA 定向构建成功。首次 SDK 未同步的诊断与核心修复前失败保留为历史证据，最终全级复检已通过。新文档全级零诊断；既有功能文档诊断按修改前内容单独记录，不作为通过的源码检查。

证据位于 `build/recipe-imports-20261122/`，最终日志为 `verified-build.log`、全量 Java 检查为 `idea-verified-java.json`；源码读回、哈希及来源检查补充证据位于 `build/reports/recipe-imports/` 和 `build/pool-configuration-restored*`。同步更新开发规范、Java/ZS/API 和使用文档。阶段完成本地英文提交，不推送；保留 AGENTS.md 用户修改，未启动 Minecraft 客户端或服务端。

## 2026-11-22 单输入配方池公共辅助材料

新增 Java `SimpleRecipePool.withAuxiliaryInputs(List<GenericStack>)` 和 ZS `.auxiliaryInputs(Resource[])`，在池上独立设置所有配方共用的普通 START 输入。例如每份配方配置 1 mB 水时，N 并行消耗 N mB。辅助材料追加到完整资源需求，按既有资源事务执行倍率、来源分配、同键累计、缺料等待及失败回滚；主输入不足、辅助材料不足或数量溢出均不会部分扣料。公共列表的再次设置替换旧配置，空列表清除，原始池和 Entry 不变。

公开 `match`/`beginMatch` 使用仅含原主输入的 Footprint，实际稀疏扫描继续只按主键与数量访问 postings，辅助材料的可行性留给 START。`RecipePool.prepareRecipe` 默认返回原配方，单输入池实现用于追加注册前应用公共材料；`RecipeRegistry.registerRecipe` 自动调用它并要求保留配方 ID。已经准备的完整配方原样返回，冻结与运行时替换保留准确 canonical 对象并校验辅助配置。按配方对象绑定 revision、codec 或回调时，必须在设置辅助材料后使用返回池的完整配方；追加或替换时可先显式准备。ZS 自动重绑原 codec，保留属性编解码、自定义组件、overlay 和校验函数，需求行为变更仍须更新 revision。

无辅助材料时保持单输入 JEI 页；配置辅助材料后使用完整双侧分页，全部材料可查看、检索与导入样板。页面模式保存在每代 Data 中，定义更新可在两种布局间切换，旧 wrapper 保留原布局。

验证：完整离线 Gradle `build`、全部 Spotless 与 1817 tests / 282 suites 通过，失败、错误、跳过均为 0。新增 14 项行为用例覆盖全池不同主输入、缺料不扣及补料重试、并行缩放与实际准入、主辅同键、来源分配、溢出、后续追加自动应用、实际目录替换、真实 ZS 编译、自定义组件与校验器保存恢复，以及 JEI 全材料翻页、检索、样板和新旧布局。11 Java 逐文件本机 IDEA `get_file_problems(errorsOnly:false)` 最终错误、警告、弱警告均为 0，IDEA 定向构建成功。首次 MCP 只识别其他打开项目，通过指定本地 SSE 连接确认工具后仍被拒绝，后续重试已取得本项目完整有效结果，未操作桌面或修改 IDE 设置。

5 份功能文档也完成 IDEA 全级检查：API 为 1 弱警告，ZS 参考为 2 弱警告，开发规范为 319 警告/17 弱警告，JEI 文档为零诊断，配方文档为 29 错误/335 警告/1 弱警告。所有诊断对应源码行均存在于修改前，修改行无诊断；配方文档错误来自既有独立 Java 片段的注入解析，未记为通过的代码检查。最终构建日志、测试统计、IDEA 原始结果及文档诊断对照位于 `build/simple-pool-auxiliary-20261122/`。阶段完成本地英文提交，不推送；保留 AGENTS.md 用户修改，未启动客户端或服务端。

## 2026-11-18 总览布局、队伍调试与统一命令

研究总览右上角的布局状态改为按钮。切换到手动时保留当前坐标，仅手动布局允许长按研究拖动；切回自动时清除手动位置并立即重新排列。界面显示对应操作提示，服务端目录刷新时保留尚未导出的布局草稿。“全部导出”提交全部分页，服务端先校验完整分页集合与所有坐标，再写入各分页配置；保留标题、优先级、成员及暂未注册成员，自动分页清除手动坐标。配置保存失败沿原分页写入逻辑恢复原配置并记录异常。

新增“一键遗忘”和“全部完成”，作用于当前队伍全体成员（含离线成员）的全部普通研究，包含其他分页与隐藏研究。完成提高到各定义最高等级并生成奖励资格；遗忘清除个人等级和旧队伍直属等级。两者清除当前队列，保留奖励领取记录和已支付材料进度，特殊研究仍单独写入数据库。服务端检查本次管理员会话、当前队伍和所有相关研究源占用；普通批量操作统一保存一次，手动物品恢复保留必要检查点。

正式库只注册 `/pe` 根命令，研究编辑与重载分别为 `/pe research edit [玩家名]`、`/pe research reload`；结构重载为 `/pe structures reload`；调度为 `/pe scheduler status|report|reload|metrics|strategy`；结构预览为客户端 `/pe preview ...`。服务端命令和编辑会话统一检查 `canUseCommand(2, "pe")`。命令树使用 Forge 原生分派、补全及玩家选择器索引；客户端只注册本地预览分支，其他分支取消客户端命令事件，由 Forge 原样发送到服务端。客户端预览权限仍为 0，普通聊天不会触发无斜杠的命令。

验证：完整离线 Gradle `build`、全部 Spotless 及 1803 tests / 281 suites 通过，失败、错误、跳过均为 0。新增用例验证离线队员批量完成与遗忘、奖励资格不重复、权限或源占用失败前不修改研究、所有分页真实文件重载、部分或无效导出不修改目录，以及命令树参数、权限、玩家选择器位置和客户端事件转发。客户端事件测试在普通 JUnit 中模拟 Forge 的可取消事件标志，不启动游戏。21 Java 和 4 语言文件本机 IDEA `get_file_problems(errorsOnly:false)` 最终错误、警告、弱警告均为 0，IDEA 定向构建成功。HTML 脚本通过 Node 语法检查；IDEA 对 HTML 报告 1 错误、160 警告、5 弱警告，诊断对应源码行均已存在于本轮修改前，修改行无诊断，其中错误为运行时设置的 CSS 自定义属性 `--p` 无法静态解析。未将 HTML 检查记为全级零诊断。

29 Java 示例包已重新编译并安装，产物与安装包 SHA-256 一致。证据位于 `build/research-editor-layout-20261118/`，包含最终构建日志 `build-verified.log`、测试统计、IDEA 原始结果、HTML 诊断对照和示例包校验。同步更新中英文提示、HTML 与使用文档。本阶段本地英文提交，不推送；保留用户的 AGENTS.md 修改。未启动 Minecraft 客户端或服务端，实际按钮、拖动、导出和联机命令由用户完整重启后复验。

## 2026-11-18 研究设备条件与悬停提示修复

用户截图显示详情没有数据库需求行，但开始按钮仍提示数据库阶级不足。原实现只删了详情行，客户端设备提示、服务端准入与状态投影，以及实际研究站筛选仍保留该限制。现统一为：研究阶级大于 0 时，设备条件要求有效网络中心与等级不低于研究阶级的研究站；入队、材料汇总和推进均不检查数据库。手动研究仍无设备要求，数据库下载、导入和设备自身研究要求分别执行其规则。删除准入环境中不再使用的数据库等级字段及拒绝状态，所有项目内调用同步调整，公开签名记入 API 文档。

总览的 tooltip 原先在参考画布缩放内再次缩放，并传入参考画布坐标，导致字号偏小且扩展 tooltip 渲染事件可能使用不同定位。现先恢复矩阵，再用原生 GUI 鼠标位置、窗口尺寸和字号调用 Forge 的提示渲染，由其处理光标偏移与屏幕边缘避让。未改总览各面板的画布比例。

验证：1796 tests / 280 suites 通过，失败、错误、跳过均为 0。原有多站材料/FE/网络事务用例扩展为无数据库、一级数据库、二级数据库三种实际拓扑，完整事务推进均通过；准入用例覆盖低阶数据库下高阶站正常入队，缺中心和站等级不足仍拒绝。12 份修改 Java 逐文件本机 IDEA `get_file_problems(errorsOnly:false)` 最终无错误、警告或弱警告，IDEA 定向构建成功；首次部分检查遇 HTTP 502 或超时，重试后取得完整结果。

首轮 Gradle 进程因原生内存分配失败退出，降低本次命令的堆和编译线程开销后源码编译成功。常规完整 build 的 Spotless 被原有 `ModRegistryRecipePoolPagesMixin.java` 未使用的 `Pseudo` import 阻挡；该文件属于同期改动，保持原样。本次通过临时 init 脚本仅排除此文件的格式检查，完成 Gradle build、其余全部 Spotless 与全部测试。证据位于 `build/research-tooltip-20261118/`，含构建日志、1796 项测试统计、IDEA 原始结果与验证脚本。未启动游戏，由用户重启复验实际字号和光标避让，以及二级研究站配一级数据库/无数据库的开始与推进。本阶段本地英文提交，不推送，保留 AGENTS.md 与两份同期 Mixin 修改。

## 2026-11-18 服务端研究目录与奖励组展示

玩家登录后收到服务端筛选过的分页、布局、节点名称和图标。目录修改与研究可见范围变化时更新，未变时跳过发送。打开单项详情后才同步基础文本、完整材料、资源公式和奖励展示；客户端可用语言文件覆盖文字。服务端支持 `/pe_research_reload`（权限等级 2），也校验并保存总览编辑请求。编辑回执按请求和目录版本匹配；自动分页刚转为手动草稿时新增研究，会保存原自动坐标和新节点位置，之前的拖动仍需主动导出。

`ResearchVisibility` 支持始终可见、全部前置达到要求后可见、研究至少完成一级后可见。隐藏前置会隐藏依赖节点，普通模式不显示空页，编辑器仍可操作配置空页和隐藏成员。分页按 `priority` 升序，同值比较分页 ID。换队后旧投影失效，旧详情回包不能覆盖当前选项。过滤隐藏队列项和数据库条目时仍保留实际顺位和占用数量。网络使用 16 KiB 分片承载目录、单项详情和编辑数据。

`RewardPresentation` 声明测量和绘制；两端通过 `RewardPresentationRegistrationEvent` 注册匹配的编码器和解码器。物品、文字和组合类型可直接使用，组合按可用宽度分行。示例“野外物资”使用组合，“命名勘探工具”使用独立注册的双行展示。领取与发放仍由服务端执行。

“野外物资”只读核对显示领取记录的 12 个子项和 13 个片段全部确认。两份玩家背包数据的主背包槽 9 至 12 存有萤石粉、黏液球、末影珍珠和烈焰粉各 8。Cleanroom 的普通容器槽位消息在总览打开时不会更新主背包；现于已确认片段清除交付标签后，使用原生窗口 `-2` 同步该背包槽。存档的红石两栈为 48 和 64，较旧的可用快照也是同一数量；两份快照都晚于领取，无法定位 16 个红石的变化原因。存档未修改，未补发。

验证：离线完整 Gradle build、Spotless 和 1794 个测试（280 个测试套件）通过，无失败、错误或跳过。IDEA 本机 MCP 恢复后，44 份项目 Java 与 2 份语言文件逐文件 `get_file_problems(errorsOnly:false)` 均无错误、警告或弱警告，定向构建无问题。两份示例 Java 位于排除目录，整个示例 mod 的 29 份 Java 另用真实开发依赖编译并安装，产物与目标 SHA-256 一致。15 份 ZS 脚本编译、97 项核心检查、独立注册表的示例奖励编解码和绘制回调、HTML 脚本语法检查通过。HTML 仍有既有的 1 条 CSS 动态属性诊断、160 条警告和 5 条弱警告，本轮修改行无诊断。证据位于 `build/research-catalog-reward-20261118/` 和 `build/staging/research-overview-verification/`。未启动游戏；由用户重启后复验联机同步以及新领取在主背包中的实际显示。

## 2026-11-18 单人队伍身份与个人研究持久化

用户报告重进后新完成研究不可见、单一队伍出现大量队伍分片。核对本机 FTBLib 5.4.7.2 字节码：新建默认 `singleplayer` 队用 UID 2，`Universe.load()` 将读到的 UID 交 `generateTeamUID`，保留值 2 被换为随机短编号。旧备份的 19 个编号均来自分片实现之前，截图的文件名与固定 SHA-256 相符；其中旧 `0FC4` 储有 `pe_showcase:reward_gallery` 一级。现有实际世界 `run/saves/新的世界/data` 在排查期间从原路径消失，旧备份与当前截图不同时点，未以备份覆盖世界或宣称已找回本次丢失等级。

单人默认或未加入实际队伍的玩家按 UUID 独立成队，加入正式队伍后服务端仍以 FTB 当前队伍和成员为准。网络计划、研究权限、管理目标和队名查找使用一致身份。普通研究两种下载策略在手动、研究站和编辑完成时均更新冻结成员的个人级别，保留奖励领取证据；当前成员个人最高值构成队伍等级，换队携带已完成研究。ITEM_ONLY 新研究从成员个人源扣级；旧直属源与已冻结扣级计划仍可结算。队列、黑名单和未完成进度仍归队伍。

迁移使用主世界宿主 UUID 与 FTB 文件核实默认队伍短编号；仅对归属有依据的记录拆出旧直属等级，保留玩家领取记录和在途事务。无冲突且仅一个可归属队列时改绑队伍 ID；未知或仍有事务的旧队留存。未使用过的空旧编号分片可由现有事务式写盘清理。无外部依赖、未启动游戏或服务端。

完整 Gradle build/Spotless 通过，1780 tests / 276 suites，失败、错误、跳过均为零。新增四个回归覆盖短 UID 变化、真实分片保存关闭重载与换队、旧分片迁移隔离、ITEM_ONLY 冻结计划重新加载并对个人扣级。19 个修改 Java 本机 IDEA MCP `errorsOnly:false` 无错误、警告、弱警告，定向构建成功。证据 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261118/research-persistence-reentry/`。当前游戏内 FTB 事件与世界退出重进待用户复验。本地英文提交、未推送。


## 2026-11-18 公开 API 与最新实现核对

用户已自行处理前轮问题，本轮以当前 `1f57d525d4a4dd98ceffb75fafe0df409005622a` 源码为基线核对最新实现并更新 `api.md`；没有继续按旧截图修改 GUI。逐节检查本文已记录的机器/装配、配方/概率/扫描、结构/预览、存储/仓室、需求/事务、计算机/网络、研究/奖励/下载导入、客户端注册及 ZS 入口，保留用户原有机器设置表的对齐修改。生产源码和既有示例文件未改。

- 研究内容与分页：补全实际类型、三参数兼容构造、`move` 返回 void、自由坐标及完整 ID；默认成员解析前先 `pageIds()` 加载所有配置页。说明内存保留、显式导出、逐页移动归属和 revision 的实际变化范围。语言对象递归合并、其他值替换，基础文件缺失回退 ID；保存语言层须已有基础。将“失败不替换旧文件”限定为解析/有效字段检查失败不写盘，直接覆盖的 IO 失败不保证旧文件完整。
- 研究打开与保存：记录可空视角 State、缩放范围和一次恢复；完善玩家/数据库/返回及准确管理员容器授权入口。普通站时间/材料/网络进度与手动无付款未完成的时间推进延后，手动背包付款和交付事务继续同步；`saveChanged` 无新变化但存在检查点请求或失败快照时仍处理原保存责任。说明分片磁盘增量仍需完整快照捕获/编码，迁移不复活旧快照；同步 ZS 参考中的分页、授权与材料口径。
- 业务公式与扩展：手动研究仅接受 AEItemKey 材料；补全资源总量与 `resourceLimitsForLevel`，按研究时间归一后与站点 rates 共同限制实际推进。补充当前二项采样、计数/容量上界、数量捕获及实际分步预留量、结构子需求与有序续取、外部网络登记和工作句柄。
- 客户端调用：纠正 `StructurePreviews.client().current/project` 的接收者，明确渲染注册使用 `event.bindings()`；补充 ZS 动态控制器库存入口。原研究站装配片段为顶层 Java 语句，IDEA 报 19 个语法错误，现包装为含 imports 和方法的完整类；Forge cfg 围栏使用 text，避免按 Java properties 误解析。

本轮验证：2 份完整 Java 文档示例及 1 份精确提取的研究站 Java 片段均以 133 项当前真实类路径编译通过，javac 退出码 0、诊断为空；3 份文档 ZS 与附加 2 份核心脚本通过真实 CT 4.1.20.718 SDK 编译，后两份执行得到 97 条 PASS。文档示例仅编译，未执行其 Forge 注册或 bracket 查询。IDEA MCP 增量构建成功且无构建问题。48 个 API 本地链接与代码围栏检查通过，新增引用的标题入口已核对；`git diff --check` 通过。本轮仅文档变更，未重复全量 Gradle/Spotless/1776 测试，上一节结果仍属于原实现批次。

4 份文档逐文件使用本机 `get_file_problems(errorsOnly:false)`：`api.md` 为 0 errors / 0 warnings / 1 weak warning；`api-zs-reference.md` 为 0 / 0 / 2；`docs/INDEX.md` 为 0 / 0 / 1；`docs/implementation-status.md` 为 0 / 30 / 1。保留的表格弱警告和实施记录历史警告不在本轮新增内容中，不称全篇零诊断。2 份 docs Java 因 IDE content root/排除规则无法分析，错误/警告/弱警告未知，以真实 SDK 编译单独提供证据，未修改 IDE 设置。

源码核对报告、真实 SDK 命令/日志、示例与片段 SHA-256、IDEA 原始结果和链接检查位于 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261118/api-audit/`。本轮本地英文提交，不推送，不启动 Minecraft/FML/Bootstrap；已有原生 World 保存、权限、GUI/HEI 和渲染验收仍由用户执行。本轮无剩余文档任务，阅读入口已同步 INDEX。

## 2026-11-18 研究视角、材料口径与分片保存

接续 11 月 17 日的奖励崩溃、HTML 视觉差异及编辑入口反馈，并落实本轮追加的视角恢复、扣料停顿、谨慎增量保存与材料显示要求。保留原作者布局和实际研究规则；未启动 Minecraft 客户端或服务端。

总览关闭时将当前分页、平移与缩放保存到独立客户端 `config/prototype_eng/client/research_overview_view.json`，研究分页与尺寸就绪后只恢复一次；缺页、损坏或无效数据回退，resize 不反复覆盖当前视角。勾选框的旧斜线 helper 实际画包围矩形，现按 HTML 的旋转边线画勾；顶部 135° 斜纹方向、梯形裁切、三角和文字内边距已对齐，未改变整体面板布局。独立 IO 检查 11 项、横幅几何 80,389 点及 HTML 实际函数材料显示 6 项通过，不冒充 OpenGL 验收。

材料全部使用“剩余可用 / 剩余需消耗”，左侧不超过右侧。删除总览手动分支的“已消耗 / 总量”重算，HTML 与文档同步。普通站原来的同队所有可供料研究站汇总和封顶保持；研究站查看手动队首时原先误查机器，现由世界视图查询实际贡献者的在线背包，遵守下载保护槽位，与总览共用剩余进度及材料数据。无人或暂停时不查其他玩家/机器。真实差量包、72/5→5/5、1/3、0/0、文字缓存刷新和 BOB 供料/ALICE 只读查看均有行为回归。

存储改为 `ResearchStateStore`：玩家 UUID、队伍 ID 的 SHA-256、下载/回执/研究盘各 operation UUID 独立 GZIP 分片；meta 只存时间、提交身份和有序校验索引。比较编码记录后仅替换变化片，其他玩家和操作正文的字节及修改时间不变；无变化保存不调用磁盘 writer。普通研究站时间/网络累计和手动无付款未完成的时间推进只 dirty，在主世界 Save/关闭时处理；入队、管理与明确要求耐久的物品事务保留原同步检查点。`Checkpoint.progressed` 默认回退原 persist，兼容独立宿主。仍会捕获/编码完整业务快照来确定变化，未宣称 CPU 已全部增量。

每笔跨分片提交先耐久发布 changed postimage 和删除清单的 pending，再安装分片、最后提交 meta，完成删除后清理 pending。启动及失败重试核对 base/target 提交身份、全部索引校验和与内嵌 ID，未完成恢复前不发布世界；不把缺失/损坏玩家片当空数据。bootstrap 先在 staging 完整写 pending 再原子发布根；旧 `prototype_eng_research.dat` 只首次迁移且保留原字节，独立迁移证据防止新根丢失后复活旧快照。13 项真实文件用例覆盖所有五类、增量/no-op、部分安装和已提交清理失败恢复、同实例重试更新 baseline、删除、损坏和迁移。文件 sync/原子替换没有被宣称为已验证的任意掉电保证，规则见[增量存档](research-persistence.md)。

停顿的两个确定缺陷同时修复：`FilterOutputStream` 未覆盖 bulk write 使压缩块逐字节下写，现直接转发；材料等权比例换算整数 tick 的浮点舍入会卡住已付款进度或在 long 极值提前开放最后一 tick，现只在浮点整数边界用 JDK BigInteger 精确有理数校正，材料比例、网络累计与付款量算法不变。三个真实队列回归对旧类全部失败、新类全部通过。另去除三处新鲜背包图像的编码后重复解码，保留大小检查；单机房主屏障通过原生单玩家 writePlayerData 刷新 hostPlayerData，不再保存所有在线玩家，父类及覆盖方法通过现有 AT 公开，playerdata/level.dat 的证据核验保留。

局部流探针使用同 F: 卷的真实 12,092 字节 NBT，3 对预热、20 对交错样本，下游 Java 写调用 1,495 次单字节→4 次批量；原单文件路径（含 sync/原子替换/force）均值 13.60→4.88 ms，输出逐字节一致。该数据排除世界捕获/codec/NBT CPU，且不是新分片存储或游戏 tick 的端到端性能结果；未用该数字声称实际游戏已无停顿。

领取崩溃来自原生 ItemStack 借用 NBT：validate 清内部交付标签写穿冻结片段，再次 prepare 读到缺标记。背包奖励适配器五个构造边界已 copy；数据库输出的 template/fragment 三处也隔离，避免 release 清理写穿；下载 material 三个原生构造边界一并隔离。没有在 DTO/getter 或全部存储上盲目复制。实际坏存档为“新的世界”唯一 paper×8、PLANNED 奖励片段：确认游戏进程未运行、备份原压缩文件后，仅补回 247 字节内部身份标签，删除此段与原 NBT 逐字节完全一致；状态、数量、槽位和玩家存档未变，未增发或清领取状态。原 SHA-256 `A319E00E22F707576D9664673B6F88BD825713921DB39AE0F22CC8E169D248FB`，恢复后 `E713026C3F4AB0E20A39079EFB126E3F4BD0E204DAC7FBAAD8235E5381635D4D`；备份和完整报告在 11 月 17 日 `reward-crash/` 证据目录。

编辑入口现为 `/pe_research_edit [在线玩家名]`，执行者须权限 2；省略参数开自己，控制台须指定目标，提供在线名补全。目标不必 OP，管理员授权只属于本次准确容器；关闭/换容器、授权者离线/重连/失权撤销。服务端编辑完成与特殊写库在提交回调重验会话，普通研究投影和操作仍使用目标的真实权限。已有示例与右键功能保持：25 Java / 标准 CT 三页 30 研究、手动自由布局与注册研究归属、data/游戏语言展示编辑。

验证：最终完整 `gradlew.bat build --console=plain`、Spotless、1776 tests / 275 suites 全通过，失败/错误/跳过均为 0；新增 23 项真实行为与文件用例。22 个本轮 src Java（含 7 测试）逐文件本机 IDEA `get_file_problems(errorsOnly:false)` 错误/警告/弱警告全为 0，IDEA 定向构建成功。4 份正式/addon 语言最终复检全零，补齐上一轮 MCP 离线的证据缺口。HTML 修改行无诊断，既有 CSS 等 1 error / 161 warnings / 5 weak warnings 保留，不称全篇无警告。首个完整构建仅新 helper/store 的 LF 违反 Spotless，精确改为项目 CRLF 后完整通过。

`run/prepare-tests.ps1` 已正常编译 28 addon Java 并安装，15 ZS 与 97 核心 API 检查通过；未启动 FML/Bootstrap/World。完整构建、测试统计、最终 IDEA、SDK、13 文件场景和只读协议审查在 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261118/research-followup/`；视觉/视角独立证据在同日 `overview-visual-viewstate/`。奖励备份与恢复报告在 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261117/reward-crash/`。

下一步用户完整重启，优先复验手动及研究站材料口径、分页/拖动/缩放重开恢复、扣料流畅性、奖励继续领取，再看勾框/横幅和编辑指令的多人授权；自动迁移新目录后 Save/退出重进的数据一致性仍待真实游戏。不得以单元、SDK、IO 探针或 HTML 几何代替原生渲染、多人和端到端性能。本轮本地英文提交、不推送，存档与备份不纳入 Git。

## 2026-11-17 研究示例与总览右键编辑

承接用户的示例补全和编辑器需求。示例 mod 新增 `ResearchOverviewExamples`，将 HTML 的十四项 `pe_demo` 研究接入实际注册表，并新增六项 `pe_showcase`：32 材料/六资源/长文、流体、三组可选奖励与十二物品/NBT 工具、多等级手动研究、手动到一阶再到二阶的阶段变化、无材料/网络资源任务。原 Java 五项保留，无 CT 启动共 25 项；标准 `run/start-tests.ps1` 的 CT 脚本另提供五项，合计三页三十项。量子缠绕的跨页前置统一使用始终由 Java 注册的 `java_research_connection` Lv.1，避免用户报告中不含 CT 的启动配置出现缺失前置。没有通过条件跳过校验或复制 ZS 注册来掩盖依赖。

新增二阶研究站和二阶数据库，站点覆盖全部七种外部网络资源，数据库容量 64；`kit research`、两个 build 名称和命令补全已接入。演示计算机增加独立普通算力限额，第四组件使用现有 `computer_card`，修正只有网络算力却无法推进普通算力研究的供给缺口。新增二十项研究的基础/中文文件、两个分页文件共 42 份，与原 21 份合计 63 JSON；HTML 手动作者坐标、奖励 ID、中英字段、图标与静态引用已交叉核对。真实游戏不会自动完成、付款或发奖励。搭建、冷却/FE、各种状态及操作矩阵在 [研究示例](../run/scripts/README-research-overview.md)。

总览保持现有画布、容器与原生缩放规则，在编辑模式内嵌右键菜单和弹窗，不切换 GuiScreen 或关闭 AE 容器。空白画布右键可新增分页、搜索已注册研究加入当前页；研究节点右键可编辑展示 JSON。用户已明确“添加研究”仅选择 Java/ZS 已注册的定义，不在游戏中创建材料、时长和前置业务定义。手动布局的新增坐标取打开菜单时的画布位置；自动页保持自动并重新布局。长按拖动仍自动转手动，已删除重叠检查和相关拒绝提示；重叠节点按实际顶层绘制顺序命中。

分页支持独立 ID、可选直接标题、显式完整研究 ID 成员和空页；未显式配置时保留按 namespace 默认分组。添加研究形成唯一页面归属，已在其他页时移动；分页成员变化立即保存，拖动仍显式导出。显式页保存保留当前服务器暂未注册的成员，避免跨服务器配置丢失；隐藏研究的跨页文案和队列定位不再直接解引用不存在的页。手动坐标使用完整 ID 键，旧短键读取时按原页 namespace 补齐。HTML 删除旧重叠规则并同步导出 schema，明确其未模拟正式新增的右键编辑窗口。

多行编辑器支持选择、剪贴板、撤销、光标移动和滚动；下拉取 Minecraft 支持的语言，`data` 为基础层，语言层按字段覆盖。弹窗独占输入并恢复原键盘重复状态，CRLF/LF 归一化后判断未保存修改。保存仅写选中的客户端文件，先验证 JSON 和有效覆盖内容，失败保留旧文件；缺基础 data 时拒绝直接保存语言覆盖，明确要求先保存基础。成功清理对应研究的显示缓存。错误显示保留实际原因，超长可悬停查看；所有配置均仅属于本客户端。

验证：最终完整 Gradle build、Spotless、1753 tests / 274 suites 通过，失败、错误、跳过均为 0。已有内容 IO 测试补充显式跨命名空间/空页导出发现、分层保存及无效替换保留、语言缺基础拒绝后正确保存；删除不再适用的重叠拒绝测试。7 份 src Java（含测试）逐文件 `get_file_problems(errorsOnly:false)` 的错误、警告、弱警告全为 0，IDEA 定向构建成功。4 份正式/addon 语言此前全级零诊断；最后两份正式语言只追加了右键菜单提示语，末次复检遇 MCP HTTP 502，按指定 `http://127.0.0.1:64343/sse` 重连被拒，未修改 IDE 设置，其最终错误/警告/弱警告结果未知，不以编译替代。3 份修改 run Java 因 IDE 排除而不能分析，不能记为零诊断；全部 28 份 addon Java 通过真实 SDK 编译。15 份 ZS 编译和既有 97 项核心 API 检查通过。HTML 语法检查通过；IDEA 对该既有预览另报告动态 CSS 属性等 1 error / 161 warnings / 5 weak warnings，保留原有检查噪音，未称其全级通过。

正常执行 `run/prepare-tests.ps1`，新 addon 已成功替换 `run/mods/pe_visual_examples-1.0.0-dev.jar`，产物与安装 SHA-256 一致。统一证据在 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261117/research-showcase-editor/`；GUI、内容和示例静态检查分别在同父目录 `research-overview-editor/`、`research-examples/`、`research-overview-examples/`。首次 build 仅新编辑器文件换行不符 Spotless，局部改成项目 CRLF 后完整 build 通过；保存边界修复后再次完整 build 通过。

下一步用户完整重启，复验右键添加页/研究、跨页移动、自动重排、手动原位新增与重叠、data/语言保存及切换保护，再按示例矩阵观察普通推进、奖励、缺料和阶级变化；保留既有研究站空/三项/满队列边界回归。未启动 Minecraft 客户端或服务端，静态/SDK/单元检查不代替 World、多人、保存重进或 OpenGL 验收；本轮本地英文提交，未推送，原两份 JVM 崩溃日志不纳入提交。

## 2026-11-17 研究站队列下边界悬停崩溃

用户提供 `GuiResearchStation.tooltip → ResearchStationClientView.queueName(3)` 越界报告，队列实际长度为 3。报告缩放尺寸 640×351、鼠标 (438,201)，结合现有 384×288 界面得到 guiLeft=128、guiTop=31，队列局部坐标恰为 (98,66)。三项队列每行 22 像素，下边界是 66；原生 `GuiContainer.isPointInRegion` 会把四边各扩 1 像素，AEBaseGui 直接转调，原代码接受下边界后计算出索引 3。空队列的边界也可能被误算成索引 0。名称缓存的队列更新与失效逻辑正常，不是此次根因。

只修改 `GuiResearchStation` 的命中入口：队列先按本地坐标检查精确半开矩形，再按原有 20 像素卡片和 2 像素间隙计算索引；绘制悬停、点击和 tooltip 共用同一结果。材料/资源列表同时改为精确半开矩形，移除左侧与底部 1 像素提示越框。没有在 queueName 中捕获异常、钳制索引或添加默认名称，也没有改队列同步、大小、布局和操作规则。报告中的位置现在在除法前就被拒绝，0～5 项队列的下边界、外侧和卡片间隙由同一范围规则排除；这是源码和报告坐标核对，未额外增加静态公式镜像测试。

最终完整 Gradle build、Spotless、1751 tests / 274 suites 全部通过，失败、错误及跳过均为 0。修改 Java 已本机 IDEA MCP 格式化，逐文件 `get_file_problems(errorsOnly:false)` 的错误、警告和弱警告均为 0，IDEA 定向构建成功。用户关闭客户端后，正常执行 `run/prepare-tests.ps1`，27 份 addon Java 编译并成功安装到 `run/mods/pe_visual_examples-1.0.0-dev.jar`，安装文件与产物 SHA-256 一致；上一检查点的 addon 占用阻挡已解除。

证据在 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261117/research-station-hover-crash/`，含 `coordinate-review.md`、IDEA 检查、最终构建、测试统计及安装/哈希记录。下一步用户按现有流程完整启动，复验研究站空队列、三项及满队列底边/间隙悬停和点击，再继续研究总览画面与操作复验。本轮本地英文提交，未启动 Minecraft 或服务端、未推送，原有两份 JVM 崩溃日志保留。

## 2026-11-17 研究总览正式实现与截图返工

接续对话《读取上一个对话的内容》的未提交实现及最后十张截图反馈。研究总览、客户端研究内容、数据库选择返回、编辑命令和测试 mod 按键完成接入。正式库不注册按键或打开物品；`ResearchGuiAccess` 提供玩家、物理数据库及管理员入口，测试 mod 默认 R 打开玩家总览，权限等级 2 可执行 `/pe_research_edit`。研究名称、说明、奖励文字、图标和分页布局改由客户端 `research_content` JSON 提供，Java/ZS 展示注册入口移除；基础 data 文件与当前语言字段覆盖、图标 kind 注册、资源重载和分页导出已接入。21 份演示 JSON 已明确加入版本管理，避免被 run 忽略规则遗漏。

截图返工修正了四类实际根因：圆形队列与斜纹多边形绕序被背面剔除；文本精确宽度再除缩放后取整，使短数字被误判并替换成省略号；按 Minecraft GUI 缩放绘制导致面板约为网页的两倍；正文未给滚动条预留空间。现使用独立 1536×864 CSS 参考画布，按显示宽高的较小比例缩放，绘制比例直接消除原生 scaleFactor，鼠标从物理像素映射并逐帧拖动，释放事件保留准确落点。详情宽 340、滚动正文 306、底部操作区 318 CSS 像素，滚动轨道独占右侧空间，材料和奖励按可用宽度排布；当前材料名称按数量实际宽度缩短，避免大数量覆盖。现有 `S=1.7` 仅保留作者布局坐标换算。

窗口边框改为四角封闭的 AE 原生 `background.png`。右上角按阶汇总同队有效物理数据库的已存条目/总容量，再显示网络中心与最高有效研究站等级；服务端复用真实研究准入的设备环境。删除详情活动数据库需求行、研究资源的“单站上限”及重复正文提示，截断文本和不可用动作仍可查看完整内容或原因。队列始终绘制五个圆槽，空队列隐藏当前研究卡。设备或队列单独变化也会使详情派生缓存失效。JEI 通过公开 GUI handler 对本界面返回空 GUI properties，移除搜索、配置和书签叠层，没有复制 FTB Quests 的代码或改全局 GUI 设置。

图标效果在节点批次外仅捕获一次 GL 状态，屏幕外节点不提交图标绘制，逐图动态回调、灰度/亮度与状态恢复保留。空物品图标在 JSON 解析边界拒绝，沿已有带路径的错误记录隐藏，避免首次绘制崩溃。服务端操作继续重验队伍、权限、当前容器及物理数据库；编辑完成补齐前置并保留正常奖励资格，数据库选择只选择目标，实际下载仍走原转移事务。

验证：最终完整 `gradlew.bat build --console=plain`、Spotless、1751 tests / 274 suites 通过，失败、错误及跳过均为 0；编辑器补前置/奖励/保存重试、内容覆盖/路径/导出，以及当前研究增量/换队/库容量和设备独立变化有行为验证。43 份修改 Java 已逐文件请求本机 IDEA MCP `get_file_problems(errorsOnly:false)`，39 份 src Java 错误、警告、弱警告均为 0；4 份 run Java 被 IDE 排除，不能记为零诊断。2 份正式语言文件全级零诊断，IDEA MCP 全项目及最终定向构建成功。27 份 addon Java 实际 SDK 编译、15 份 ZS 编译及 97 项核心 API 检查通过。SDK 初次暴露旧 FE 夹具把内部余额 API 当外部限速 API，夹具已改用真实 ForgeEnergyPort 后通过，未改生产能源语义。HTML 六状态与 736/320 窄屏检查无 JS 错误和横向溢出，正文、队列和封闭边框已检查；这些不是 Minecraft 实际 GL 或帧率验收。

证据：`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261117/research-overview-resume/` 包含接手 patch、逐文件 IDEA JSON、完整构建日志、测试统计、SDK 初次失败与最终成功报告；`../overview-preview/` 包含预览六场景截图、布局与边框核对。入口：[总览设计](research-overview.md)、[预览](previews/research-overview.html)、[网络演示](../run/scripts/README-network-demo.md)、[Java API](../api.md)、[ZS API](../api-zs-reference.md)。

addon 首次安装因 `run/mods/pe_visual_examples-1.0.0-dev.jar` 被进程占用而失败；随后 `prepare-tests.ps1 -SkipInstall` 编译成功，最新产物路径见 `run/visual-examples/build-result.json`，当前运行中的 addon 没有替换。下一步由用户退出游戏后执行 `run/prepare-tests.ps1`，再完整启动，以 R 和数据库“选择研究”复验比例、五个圆槽、拖动、文字、滚动条、JEI 隐藏、奖励/遗忘及选择返回。没有启动 Minecraft、服务端或推送；本轮本地英文提交，保留原有两份 JVM 崩溃日志未纳入提交。

## 2026-11-17 自适应二项概率采样

用户要求百万并行的概率产出尽量符合真实逐次抽取的总次数，同时每个需求阶段仍只形成一次整批抽样结果；1 并行只调用一次随机数，按并行规模选择算法并减少循环中的数据分支。旧默认算法在小并行甚至 1 并行上使用泊松近似，在大均值上使用 2048 项高斯表，小样本概率和罕见尾部都会偏离二项分布。

BinomialSampler 改为有限 double 精度内的自适应二项采样。1 并行在策略选择前直接 nextDouble；2–4 并行及概率居中的 5–6 并行直接累加，50% 的 2–384 并行优先对随机字做 bitCount。其余情况先按概率对称，再由小于 10 的均值选择单均匀数反演，或选择 Hörmann BTRD 拒绝采样。策略和参数计算移出循环；随机位计数、copySign 以及 BTRD 中心快速接受减少热路径的工作。反演用 log1p 保留极低概率，下降尾部低于 double 精度后停止；BTRD 的 int 边界、n+1 和 Stirling 校正先宽化，候选先检查范围再转 int。没有逐并行的临时对象或逐拒绝的分配。Boost.Random 的参考算法署名与 Boost 1.0 许可证随源码和 JAR 保留。

同步与预算 Cursor 复用内核，参数初始化、随机字、直接试验、反演递推、BTRD 候选及短概率比的每一步都扣预算；暂停保存随机序列及当前递进。ResourceComputation 的 1 并行直接调用 ChanceMath，不创建并行抽样 Cursor。固定输出继续共享同阶段的一个成功次数，容量预检与事务规则沿原实现；加权随机输出池的逐轮抽签未改。ProbabilityTuning 的既有字段、存档及构造入口保留，true 的直接试验请求最多执行 64 次，巨大阈值仍走整批算法。跨版本的同 seed 数值不保证相同，本版本重试和同步/切片保持一致。

验证：在 HEAD `2971dcf` 上仅复制本轮 5 Java 和许可证的隔离候选执行完整 `gradlew.bat build --console=plain`，Spotless、1747 tests/272 suites 全部通过，失败、错误、跳过均为 0。随后补充四倍标准差尾部验证，最终 41 tests/5 suites 专项通过。专项覆盖小并行组合概率 CDF、百万及 Integer.MAX_VALUE 的均值/方差、百万并行四倍标准差尾部、单次 RNG、拒绝越界、逐单位预算后续 RNG 状态、64 位边界、巨大调参和真实百万并行双输出阻塞重试。5 Java 已 IDEA MCP 格式化，逐文件 get_file_problems(errorsOnly:false) 错误、警告及弱警告均为 0，主项目 IDEA 定向构建成功。主工作区两次 Gradle 尝试分别受进行中的研究包测试构造器和 ResearchGuiAccess 符号改动影响，未修改该工作的文件；完整构建证据仅对应上述隔离候选。

AMD Ryzen 7 7735H、Zulu Java 25+36 的独立 JVM 微基准，用五次计时的中位数比较共享/每次新建 Random。交叉点测量显示极小批量直接累加较快，50% 位计数在 384 并行仍优于 BTRD，512 已较慢，故上限取 384；均值从 10 起 BTRD 优于反演。手工浮点符号位转换未取得稳定收益，保留易被 JIT 优化的条件累加。最终每次新建 Random 的百万并行（1%、10%、50%、90%）约 50.9–54.0ns；25% 整批约 50.3ns，实际逐次抽取一百万次约 13.9ms。旧高斯表同条件约 12–13ns，新算法增加几十纳秒以取得完整分布和尾部；这些是采样器微基准，不代表整机 tick 耗时或固定最坏延迟。BTRD 拒绝次数由预算限制单片工作，保持抽样进度。

证据位于 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261117/binomial-sampler/`：`candidate-build.log`、`candidate-full-totals.json`/`candidate-full-test-results/`、`candidate-targeted-final.log`/`candidate-targeted-totals.json`、`idea-final.json`、`idea-build.json`、`benchmark-final.csv`、`benchmark-crossover.csv`、环境、参考源码与复现脚本。本轮实现本地提交为 `9b9996d`，保留主仓其它修改及暂存，不启动 Minecraft、不推送。应用将隔离验证目录标记为当前 chat 的主检出，archive_worktree 因主检出保护拒绝归档；attach_worktree 也不接受原项目的主检出。因此验证目录保留并同步到已提交状态，后续开发显式使用原项目 `F:/new/PrototypeEngineering`。下一步用户按既有启动流程观察 1 并行、百万并行和输出容量的真实配方运行。

## 2026-11-16 研究站按钮预览差异修正

用户截图显示研究站正式界面的箭头、按钮和文字明显大于确认预览，禁用文字为深色，按钮上下边缘也不齐。原实现同时使用 `SimpleIconButton` 工具栏背景和 18 像素高的 `AE2Button`，禁用状态采用 AE 的深色文字及额外纵向偏移。

研究站四个按钮统一使用 `AE2Button` 的原生背景、点击处理及原启用条件，尺寸高 13、宽 17/17/56/55、间隔 3，末端与队列卡片右侧对齐。AE 原生上下箭头按 8×8 绘制，标签以 6 像素内容高度居中，启用、悬停和禁用共用相同位置。禁用时以面板颜色按 50% 淡化整个按钮，浅色标签、边框与箭头共同变淡；不使用工具栏按钮的额外高度。箭头悬停继续显示动作名称，长翻译可查看完整文字。研究站及其内部按钮补齐客户端限定。

`compileJava`、`processResources`、Spotless、2 项现有 `ResearchStationDisplayTest` 与 IDEA MCP 定向构建通过。修改的 Java 已经 IDEA MCP 格式化，`get_file_problems(errorsOnly:false)` 错误、警告及弱警告均为 0。没有添加布局常量或像素测试。使用当前 v1.1.1 AE 依赖的实际纹理和当前 Minecraft 字体按 2 倍、3 倍比例核对启用、队首和无权限状态；静态核对图不代表游戏渲染验收。

证据位于 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261116/research-station-buttons/`：`gradle.log`、`test-totals.json`、`idea-final.json`、`idea-build.json`、原始反馈截图和六张核对图。下一步由用户复验实际按钮栏、禁用与悬停文字、鼠标点击。未启动 Minecraft，本轮本地英文提交，保留 AGENTS.md 用户修改。

## 2026-11-16 研究总览预览与客户端内容规则

新增 [研究总览预览](previews/research-overview.html) 和设计说明 [research-overview.md](research-overview.md)。预览为全屏界面，画布铺满屏幕，分页为贴住顶边、带顶部横条的定宽标签，左上角下方为圆形队列槽和当前研究面板，悬浮面板使用 AE 底色、窗口边框、按钮和方形图标按钮贴图，包含研究站研究、手动研究、无活动数据库、数据库选择下载研究和编辑模式五种状态。“运行测试”页的研究、材料、网络资源、互斥、开始条件说明和奖励取自 `run/scripts/30_pe_run_network.zs` 与 `ResearchStationExamples`，名称取自示例语言文件；“示例扩展”页为演示多前置、跨页前置、互斥、多级奖励选择和手动布局的虚构内容。图标为 Minecraft 1.12.2 原版物品贴图及 AE `back`、`clear` 图标。

按用户补充修订三处：编辑模式点击研究只打开详情，由详情的“开始研究”立即完成（特殊研究为“写入数据库”）；取消手动布局开关，长按研究 0.3 秒拖动，松开吸附网格并自动记录，自动布局分页首次拖动后改为手动布局；画布恢复为最初的全屏样式，只替换为 AE 配色；分页按参考图改为顶部横条加居中大字的定宽标签，不再显示图标和数量，分页文件随之删除 `icon` 字段。展开长框缩短并拉大列距。

脚本检查覆盖滚轮缩放到 115% 与下限 50%、拖动平移、互斥研究可打开详情、前置未完成研究在玩家模式点击无反馈；编辑模式点击研究不改变等级，研究按钮完成目标并补齐前置，前置未完成研究可打开详情，长按后拖动到空格记录坐标并改为手动布局，快速拖动按平移处理，拖到已有研究的格子时保持原位，导出包含拖动后的坐标。逐个展开玩家模式与数据库模式两页全部可点击研究，长框与其他研究的重叠数为 0。五种状态切换均无脚本异常，1440×860 截图逐一核对，420 宽度下页面没有横向溢出。

文档记录了 Java/ZS 只注册研究数据、客户端 JSON 提供名称文字图标分页与布局、`data` 基础文件加语言目录覆盖且缺失不报错、分页 ID 取命名空间并自动生成名称键、图标按 `kind` 注册解析等规则。按用户要求本轮不修改代码：`ResearchContentLoader`、`ResearchDefinition.displayName/icon`、ZS `display(...)` 和数据库“选择研究”按钮保持现状，`api.md` 与 `api-zs-reference.md` 已注明后续移除。没有运行构建或测试，未启动 Minecraft。

## 2026-11-16 数据库正式界面

按已确认的数据库 HTML 实现 `GuiDataCenter` 与 `ContainerDataCenter`，尺寸为 384×290，沿用灰紫底色、白色内框和 AE 原生按钮。左侧显示当前打开的物理库，五行研究列表超过范围后使用原生滑块，选中条目可二次确认移出。右侧切换下载到物品与导入数据库，复用持久输入、输出槽；底部是 27 格主背包和 9 格快捷栏。长名称、等级及状态按原字号截断，悬停显示完整内容。

按本轮要求，“选择研究”按钮点击不执行操作，并保留英文 TODO。研究总览与选择返回尚未实现，下载目标因此仍等待该入口；本轮没有新增研究选择页面。导入由输入物品匹配现有后台，候选输出与实际研究费用来自服务器。点击使用原候选进行交易，实际输出优先于半透明预览；无匹配配方时保持空输出，不显示无对应输出报错。移出、下载及导入均复用已有权限与持久交易接口。

默认 `DataCenter.DEVICE` 接入专用界面，显式自定义绑定仍优先。服务端新增当前物理库的只读展示方法，非活动库不会显示其他数据库的内容。普通槽位修改通知保存并更新库存修订值，容器据此刷新候选，切换模式和关闭界面保留操作物品。使用其他 `DataCenterStorage` 后端的控制器必须绑定对应 GUI。

验证：完整 `gradlew.bat build --console=plain`、Spotless 和 IDEA MCP `build_project` 通过；1740 tests / 272 suites，失败、错误与跳过均为 0。新增一项数据包往返测试验证研究身份及展示元数据，没有添加布局常量或源码文本测试。9 个修改 Java 已用 IDEA MCP 格式化，9 Java 与 2 语言文件的 `get_file_problems(errorsOnly:false)` 错误、警告及弱警告均为 0。复用服务端调用检查程序分析 1858 个项目 class，未发现未限定代码调用客户端成员，没有未解析的类。

静态布局核对使用现有纹理和 Minecraft 字体，覆盖下载空选择、导入预览、长名称及移出确认、无查看权限；它不代表游戏内渲染验收。未启动 Minecraft 客户端或服务端。后续由用户复验槽位交互、多人同时打开、重开物品保留和实际显示，研究选择页等待单独要求。

证据位于 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261116/data-center-ui/`：`build.log`、`test-totals.json`、`idea-final.json`、`idea-build.json`、`side-audit.txt` 及四种状态的静态核对图。本轮本地英文提交，保留用户 `AGENTS.md` 修改。

## 2026-11-15 服务端调用客户端方法修复

用户独立服务端日志显示，`StatList.reinit` 读取并行控制器物品名称时，调用了仅限客户端的 `LocalizationEnum.getLocal()`。AE 会在服务端移除该方法，导致 `NoSuchMethodError`。普通控制器、并行控制器、构建器、扫描器和方向工具的名称读取统一改用公共侧 `I18n.translateToLocal`，继续从本地化枚举取得完整翻译键；消息和容器标题保留可翻译文本组件。

全项目调用检查还发现 `ContainerMachine` 在 Shift 转移、拖拽和合并物品时调用客户端 `Slot.isEnabled()`，以及 `StructureQueries.BIOME_NAME` 调用客户端 `Biome.getBiomeName()`。机器槽位改为重写公共侧 `AppEngSlot.isSlotEnabled()`，由 AE 原生插入和取出流程读取开放状态；转移、拖拽及合并直接使用容器开放状态，删除重复的槽位覆写。群系名称直接读取原始字段，本模组的 AT 明确公开 `field_76791_y`，不依赖可选模组的字段转换；最终发布 jar 的 FMLAT 清单与该声明已核对。

方块名称与 tooltip、界面文本辅助方法、四个 TE 数据包接收方法，以及 JEI 和结构预览 API 补齐客户端限定。演示资源的展示方法和两个模型注册入口同步补齐限定。API、开发规范及 AT 说明已更新。

对 1848 个主项目 class 和 77 个演示包 class 检查方法调用、字段访问、继承、方法签名、类型常量及方法引用，沿父类和接口解析客户端成员，最终未发现未限定代码对已限定客户端成员的直接引用，没有无法解析的类。额外验证使用真实依赖 class，移除 `LocalizationEnum`、`Slot` 与 `Biome` 的客户端成员：原物品代码复现 `getLocal()` 缺失，原容器代码复现 `Slot.isEnabled()` 缺失；修正后五种名称和槽位开关的 15 项行为检查全部通过。验证程序和原始代码对照保存在仓库外，没有新增常驻测试或运行时检查。

最终 `gradlew.bat build --console=plain`、Spotless、1739 tests/271 suites 与 IDEA MCP `build_project` 通过，测试失败、错误和跳过均为 0。32 个修改 Java 已由 IDEA MCP 格式化；29 主 Java 的逐文件 `get_file_problems(errorsOnly:false)` 错误、警告、弱警告均为 0；3 run Java 被 IDE 排除，改以真实 SDK 编译，27 Java 演示包生成成功且未安装。未启动 Minecraft 客户端或服务端，完整独服启动及实际操作由用户复验。

证据位于 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261115/server-side-calls/`：`server-crash.log`、`side-audit-final.txt`、`addon-side-audit-final.txt`、`behavior-original-items.log`、`behavior-original-container.log`、`behavior-final.log`、`gradle-build-final.log`、`test-totals.json`、`idea-final.json`、`idea-build.json`、`addon-build-final.log`。本轮本地英文提交，保留用户 `AGENTS.md` 修改。

## 2026-11-15 结构控制器测试时间片修正

用户的完整构建在 `unstablePublicationPreservesAcceptedBindingsAndRetriesOnTheVeryNextTick` 中预期 `UNAVAILABLE`，实际得到 `YIELD`。该测试直接使用运行时默认的 5 毫秒时间片，线程调度或执行耗时超过时间片时，结构检查会在发布前让出，断言因此依赖机器负载。

`ControllerStructureUpdatesTest` 的夹具现在将时间片设为与整体超时相同的时长，整体超时仍为默认 5 秒；工作量预算控制让出，严格模式和不足预算测试继续使用各自额度。三个重复的默认策略设置已删除，原有库存保持、发布失效、下一 tick 重试和线程协作断言全部保留。生产代码与运行时预算没有修改，没有新增测试。

临时在读取回调加入 20 毫秒延迟进行对照，旧夹具因时间片耗尽返回 `NEEDS_MORE_BUDGET`，修改后同样延迟下 16 项控制器测试全部通过；临时延迟已移除。最终 `gradlew.bat build --console=plain` 通过，1739 tests/271 suites 的失败、错误、跳过均为 0，Spotless 通过。修改的 Java 已通过 IDEA MCP 格式化，逐文件 `get_file_problems(errorsOnly:false)` 的错误、警告、弱警告均为 0，MCP `build_project` 成功。

证据位于 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261115/structure-check-test/`，包括 `original-failure.xml`、`delayed-before.xml`、`delayed-after.xml`、对应日志、`gradle-build.log`、`test-totals.json`、`idea-file.json`、`idea-build.json` 与 `final-controller-tests.xml`。本轮本地英文提交，保留用户的 `AGENTS.md` 修改。

## 2026-11-15 内部 FE 与外部传输限速分离

用户截图中一级能源仓存有 128000 FE，计算机两个组件合计需求 64 FE，结算却只取得 32。原因是 ControllerEnergy、配方需求分配和 EnergyBuffer 的直接访问及预留都应用了外部提取限速。内部消耗现在通过 EnergyInput 读取未预留电量，内部产能通过 EnergyOutput 使用剩余空间；控制器费用、普通及并行配方、单来源及自定义分配都采用这一规则。降低外部限速或设为 0 不会取消内部预留。

ForgeEnergyPort 与 HatchAutoTransfer 对外部请求应用接收和提取限速，原生外部转移预留也保留限额。EnergyHatch 提供 externalReceiveLimit/externalExtractLimit，内置 EnergyBuffer 直接返回字段，避免外部转移为了读取限速创建临时快照。Java 与 ZS 文档、仓室和分配说明已同步。

网络中心删除每格并发说明、本地化键和 DecimalFormat。计算机需求区的 FE 行显示本 tick 已支付量与当前缓存可供量之和，上限为当前需求；可用 FE 单独显示仓内剩余量。需求来自当前组件集合及设备倍率，更换组件后不沿用旧费用。顶部实际消耗只在服务端确认为能源不足时标红。预览中的重复界面定义已同步更新，三个 HTML 脚本语法检查通过。

新增一个组件更换回归用例，验证组件费用超过外部限速时仍从缓存完整支付，同 tick 重复发布不重复扣费。现有限速测试改用实际外部端口，内部测试覆盖预留、回滚、失效、单来源分配、别名去重和未来阶段容量检查。最终完整 gradlew.bat build --max-workers=1 --console=plain、Spotless、1739 tests/271 suites 和 IDEA MCP build_project 通过，失败、错误、跳过均为 0。29 Java 已格式化，29 Java 和 2 语言文件逐文件 get_file_problems(errorsOnly:false) 的错误、警告、弱警告均为 0，无超时。

最终证据位于 C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261115/internal-energy/：idea-verified.json、idea-build.json、gradle-build-verified.log、verification-summary.json 和 regression-fixed.log；预览语法记录在同级 device-energy-display/preview-syntax.json。本地英文提交，保留用户 AGENTS.md 修改。未启动游戏，实际界面和连续外部供电由用户完整重启后复验。

## 2026-11-15 GUI 文档与源码核对

核对基线为 `f4c051b`，开始时工作区及暂存区干净。按开发索引阅读 GUI 需求、最新专题和实施记录，并检查正式类、容器、两侧注册入口及数据库操作后台。下表表示当前源码接入情况，游戏内画面和交互仍待用户复验。

| 范围 | 当前实现 | 入口或剩余工作 |
| --- | --- | --- |
| 普通机器 | `GuiMachine` / `ContainerMachine` 已接入默认入口，提供真实状态、线程或配方列表、控制器库存及玩家背包。 | [机器 GUI](machine-gui.md)；原生交互待复验。 |
| 研究站 | 专用 GUI 与容器已接入，384×288，无背包；五列材料、工作量和参与站数、网络累计进度、五项共享队列及排序/设为当前/移出按钮。 | [改版说明](device-gui-redesign.md#研究站)、[研究 GUI](research-gui.md#正式界面)。 |
| 网络中心 | 专用 GUI 与容器已接入，384×162～242，无背包；等级框、16 格并发条、资源利用率条，超过五行使用 AE 滑块。 | [改版说明](device-gui-redesign.md#网络中心)；“每格”说明反馈仍待处理。 |
| 计算机 | 专用 GUI 与容器已接入，384×242，无背包；异常提示、三张数据卡，以及概览/组件两个页签。供给配方列表已从 GUI 移除，交由 JEI 展示。 | [计算机](computers.md#计算机界面)；更换组件后的 FE 状态反馈仍待处理。 |
| 仓室、ME 与并行控制器 | `GuiResourceHatch`、`GuiEnergyHatch`、`GuiMEResourceHatch`、`GuiMEPatternAssembly`、`GuiParallelController` 均有正式入口；运算仓复用资源仓的紧凑布局。ME 样板镜像按设计没有 GUI。 | [方块与 GUI](block-registration.md)、[运算仓](computers.md#运算仓)。 |
| 结构工具 | 扫描器、构建器、构建器升级配置及独立结构预览均有正式类和入口，分别为 `GuiScannerInstrument`、`GuiBuilderInstrument`、`GuiBuilderUpgrades`、`GuiStructurePreview`。 | [结构工具](structure-tools.md)；世界交互、预览与投影待实机复验。 |
| 数据库 | 最新 HTML 预览、下载/导入与移出后台、持久输入/输出两槽、自定义下载/导入 JEI 已有实现。尚无专用 GUI/容器及研究总览选择入口；没有外部自定义绑定时走通用机器 GUI。 | [数据库要求](research-gui.md#数据库界面)、[预览](previews/data-center.html)；待审核后接入正式界面。 |
| 其余研究页面 | 研究目录/总览、独立队列、奖励、遗忘和管理员页面于 2026-11-13 删除后仍未恢复；研究站内的共享队列已另行实现。 | [研究 GUI](research-gui.md)；继续延缓。 |

正式 screen 类共 13 个，全部直接继承 `AEBaseGui`。机器默认分派由 `MachineGuiRegistry.create` 和 `MachineScreenRegistry.create` 接通网络中心、计算机、研究站与普通机器；其他仓室和工具由 `CommonProxy` / `ClientProxy` 接通。数据库移出在 `DataCenterResearchAccess` / `ResearchDataCenter`，操作槽在 `DataCenterTransferInventory`，随 `MachineDataCenterStorage` 保存；`ResearchDownloadJeiRegistration` 已分别生成自定义下载和导入页面。

本轮修正文档中的计算机“三页”描述、缺失的研究站默认入口及注册检查的旧说明；将 `GuiResearch`、数据库旧 GUI 分页测试和结构界面“待迁移”说明标清历史范围。索引中的四列材料预览、旧数据库“不提供导入”及其后台待实现条目由后续五列正式界面和下载/导入修订取代，不作为当前待办。此前 1742 项和最近 1738 项测试通过是各自阶段的历史构建记录。

本次本机 IDEA MCP 对以下 8 Java 逐文件调用 `get_file_problems(errorsOnly:false)`：三个设备 GUI、三个对应容器、`MachineGuiRegistry` 和 `MachineScreenRegistry`。全部返回 `File cannot be analyzed: File is outside project content roots or in an excluded directory`，因此每份文件的错误、警告和弱警告均为未知。MCP 能列出当前项目及 main/test 模块和源码目录，但没有完成这些文件的诊断；未修改 IDE 设置。原始结果保存在 `build/reports/gui-status-audit/idea-inspections.json`。

文档增量通过 `git diff --check`，新增或调整行中的 32 个相对链接目标均存在。检查五份文档的全部相对链接时发现 15 个历史 IDEA 报告在当前工作区缺失，这些引用均已存在于核对基线；保留历史引用并记录本机无法读取。核对结果保存在 `build/reports/gui-status-audit/document-verification.json`。核对期间出现的 `AGENTS.md` 外部修改已读取，本轮修改了五份 GUI 相关文档。

本轮只修正文档，未修改 Java、运行构建或测试，也未启动 Minecraft 客户端/服务端。后续按索引处理两项已登记反馈、数据库预览审核与正式接入，并由用户完成游戏内验收。尝试仅暂存五份文档时，`git add` 返回 `fatal: Unable to create 'F:/NovaEng/PrototypeEngineering/.git/index.lock': Permission denied`；当前 `.git` 写权限限制阻止本地提交，文档保留在工作区，未推送。

## 2026-11-15 存档与内部同步清理

删除研究世界、玩家和队伍研究、队列、手动会话、研究下载、来源计划、存盘及回执、数据库、机器装配、工位、配方进程、控制器和动画中的固定 Version/Schema 写入与读取检查。结构目录、渲染快照和配方声明的内部二进制同步也删除固定版本整数，直接按当前字段布局解码。已有 NBT 的版本字段不参与读取，本轮没有增加历史字段迁移。

普通属性、研究等级、材料及网络资源数量表、成员与黑名单直接使用 put/add，删除重复键预检。机器数据同步删除仅用于验证唯一性的临时集合，由生产方提供唯一 ID。渲染分片 Count 可从总字节数计算，删除重复传输和比对；Bytes 的重复类型检查也已删除。实际交易回执保留操作身份、付款状态和交付目标检查；配方和机器声明 revision 仍用于选择恢复定义，增量序号继续标识发布顺序，溢出与事务预检继续保留。

删除 4 个只验证旧格式或重复字段限制的测试，并清除其他测试中对应断言和无用辅助代码，没有新增测试。剩余三个失败已确认分别来自空 NBT 缺版本号断言、队伍重复等级断言及手动会话重复字段断言。保留存档往返、写入失败、完整交易和恢复行为测试。

30 个生产 Java 和 13 个测试 Java 经本机 IDEA MCP 格式化，逐文件 get_file_problems(errorsOnly:false) 最终错误、警告、弱警告均为 0，无超时；首轮一处冗余局部变量已删除并复查。完整 gradlew.bat build --max-workers=1 --console=plain、Spotless、1738 tests/271 suites 和 MCP build_project 通过，失败、错误、跳过均为 0。普通并行复跑曾因 Windows 内存提交不足导致测试 JVM 启动失败，改用本次命令的单 worker 参数后完成，未修改项目构建配置。

证据位于 C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261115/serialization-cleanup/：java-manifest.json、idea-files.json、idea-recheck.json、idea-comment-rechecks.json、idea-build.json、gradle-build-verified.log、verification-summary.json；失败 JVM 日志保存在 jvm-crashes/。API 和相关专题文档已同步，用户 AGENTS.md 修改保留。本轮本地英文提交，不推送；实际游戏行为由用户启动复验。

## 2026-11-15 设备界面收尾修复

审查提交 `334a6bd` 的研究站、网络中心与计算机正式界面并修复以下问题。

研究站容器原先在容器里把队伍 ID 按十六进制解析后调用 `Universe.getTeam`，队伍不存在时会读到 FTB 的空队伍。现改为 `ServerResearch.teamTitle` 在当前服务器会话中按准确队伍身份查找，查不到时抛出异常。界面方面：无访问权限时顶部只显示“暂无研究”、队列显示“队列为空”，现统一显示“无访问权限”；材料区和资源区的绘制与悬停使用不同的高度公式（空材料时悬停偏移 6 像素），现共用同一组区段计算；滑块背景未与 AE 滑块对齐，滚轮在没有滑块时也会改动滚动值，现在只在内容超出时显示并响应；四个队列按钮横向重叠（上移 16 像素按钮放在 21 像素间距、设为当前与移出按钮相互覆盖），现重新排布；百分比在时间超过总量后会超过 100%。

网络中心：最低高度原本被 `BASE_HEIGHT` 修改后与 `MIN_HEIGHT` 不一致，行数变化只改 `guiTop` 而不重新布局，导致 AE 控件和背景错位；手写的滚动条和拖动逻辑替换为 AE `Scrollbar.SMALL`；状态色映射改为完整枚举，不再用 default 分支把新状态归为异常。

计算机：页签由手写点击区改为随布局移动的 AE 按钮，提示条出现时页签、滚动条与点击区域一起移动；滚动条改为 `Scrollbar.SMALL` 并在出现时收窄对应列表；组件页点击选中后不再继续传给父类；对外供给标题右侧的“/t”改为本地化文案；备用中心与暂无可用中心改为等待配色；状态文案合并为一个完整的 switch。

共用 `DeviceGuiDraw` 的文字绘制原先在截断后仍按宽度缩小字号，与改版说明冲突，现统一按原字号截断并以省略号结尾，悬停时显示完整文字。删除不再使用的文案常量与语言条目（研究站 `Accumulated`、`Current`、`TargetLevel`、`WorkingStations`，计算机 `Installed`、`Concurrency`、`RequiredPerItem`、`ProvidedPerItem`），新增 `ComputerGuiText.PerTick`。

验证：10 个修改的 Java 与 2 个语言文件经本机 IDEA MCP 格式化，`get_file_problems(errorsOnly:false)` 全部零诊断，MCP `build_project` 成功。暂存其他会话未提交的 50 个文件后执行 `gradlew.bat build`，271 suites / 1742 tests 全部通过，Spotless 通过。其他会话的未提交改动下存在 3 个与本次界面无关的研究持久化测试失败（`ResearchWorldPersistenceTest`、`TeamResearchCompletionTest`、`ManualResearchSessionTest`），已原样恢复给该会话处理。游戏内画面由用户重启客户端复验。

## 2026-11-15 提交署名清理

检查全部 Git 引用可达的 226 个提交，发现 4 个本地提交附加了 `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`，作者与提交者均为 Circulate233。这些提交未进入 `origin/main`。按用户要求删除全部 4 条署名，并重写对应提交及 3 个后续提交，主分支从 `b33ceb8` 更新为 `a54e905`；预览提交从 `2fb121e` 更新为 `424e281`，下方正式界面记录已同步引用。

逐个读取原始 Git 提交对象，校验 7 个提交的文件树、作者、提交者、作者时间与提交时间完全一致；4 个目标提交只删除署名，其余 3 个提交信息原样保留。其他 Git 引用、暂存区及工作区内容逐字节一致，用户的 AGENTS.md 修改完整保留。重新检查全部引用历史，提交信息与作者、提交者字段中的 Claude/Anthropic 匹配为 0。原提交增量 bundle 已验证可恢复，映射和验证证据位于 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261115/commit-attribution-cleanup/` 的 `history-before.bundle`、`rewrite-report.json` 及原工作区、暂存区记录。清理记录本地提交。

## 2026-11-15 旧演示包导致启动链接失败

用户提供的 20:44:37 启动日志显示，`NativeRunCases.<clinit>` 调用 `ComponentType(ResourceLocation, Function, Collection)` 时发生 `NoSuchMethodError`。当前源码构造器参数已改为 `List`；`run/mods/pe_visual_examples-1.0.0-dev.jar` 仍是 11 月 14 日的旧版本。上一轮 `run/prepare-tests.ps1 -SkipInstall` 已编译当前 addon，但没有安装到运行目录。

通过 `javap` 对比确认，旧运行包引用 `Collection`，已编译的新包引用 `List`。本轮执行 `run/prepare-tests.ps1`，当前主源码及 27 份 addon Java 编译成功，`installed=true`。安装后的包与本次产物 SHA-256 完全一致，重新读取安装包字节码确认两处 `ComponentType` 构造调用均使用 `List`。未修改 Java、未添加兼容重载或测试，也未启动游戏。证据位于 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261115/addon-linkage/`，包括安装前后字节码、构建安装日志及哈希结果。下一步由用户完整启动客户端复验。

## 2026-11-15 数据库下载与导入修订

数据库预览右侧复用材料槽、箭头、输出槽，通过按钮切换研究下载与研究导入，底部保留完整背包。删除下载来源、下载等级及等级选择，返回按钮使用 AE `Icon.BACK`。费用按服务端本次付款导致的队伍可见等级下降显示，未下降显示“无”；无匹配配方或回调无输出不报错。云端写库继续通过独立 API 调用。

自定义下载与自定义导入提供单输入、单输出定义、服务端候选预览和 JEI 自动页面。默认存盘不注册、不生成 JEI，由实现 `ResearchDiskCarrier` 的物品直接提供编码和导入；每次下载支付来源 1 级并编码 1 级，每份导入在数据库累加 1 级并返回原物品的空盘。默认数据库输入槽 0、输出槽 1 及交易回执保存在同一机器组件；恢复锁定原物理数据库，关闭窗口、卸载或操作者离线不转移未完成操作。研究移出具有独立权限，释放容量且不扣队伍研究。

预览已检查 736px/320px、两种模式、单级编码、累加导入与空盘输出、费用有下降及无下降、无匹配输入、六种状态和移出确认，没有横向溢出、脚本异常或失效图片。证据位于 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261115/data-center-observations.json` 与 `data-center-*.png`。

付款前统一通过 `ItemDeliveryAdapter.canOutput(nativeTemplate, amount)` 检查实际产物，直接调用与预览均覆盖；超出物理槽容量时不增加研究、不扣输入、不生成操作。已付款交易恢复使用原交付计划。现有行为用例验证加级、扣料及交付各执行一次、原目标恢复、费用实际下降、移出不影响其他回执。恢复空操作槽直接使用 `ItemStack.EMPTY`，避免构造无用物品和触发未初始化的原版物品表。没有添加源码文本、常量相等性或删除验证测试。

59 Java 已经 IDEA MCP 格式化；逐文件 `errorsOnly:false` 检查了 57 项目 Java 和 2 语言文件，错误、警告、弱警告均为 0，无超时；2 run Java 被 IDE 排除，另以真实 SDK 编译。完整 `gradlew.bat build --console=plain`、Spotless、1742 tests/271 suites 和 MCP `build_project` 通过，失败、错误、跳过均为 0。统一构建包含已由其他对话提交的三设备 GUI 改版。`run/prepare-tests.ps1 -SkipInstall` 编译 27 Java addon，`run/verification/verify.ps1` 编译全部 15 ZS 并执行既有核心 API 行为检查，均通过，addon 未安装，没有启动游戏或服务端。证据为 `database-transfer-final/idea-verified.json`、`verification-summary.json`、`gradle-build-verified.log`、`test-totals.json`、`run-prepare.log` 与 `script-verification/script-verifier-result.json`，位于同一工作恢复目录。

世界保存版本为 V7，下载封装版本为 2，不读取旧 V6。交易行为测试使用原生 NBT 与数据库/交付适配，未将其作为游戏中原生两槽、FTB 生命周期或画面验收。正式数据库 GUI 等待用户审核；本轮设计、后端和 JEI 完成后本地英文提交，保留用户 AGENTS.md 修改。

## 2026-11-15 三设备正式界面改版

按本地提交 `424e281` 的三份预览和 [设备界面改版](device-gui-redesign.md) 完成研究站、网络中心与计算机正式界面。共用 `DeviceGuiDraw` 绘制 AE 配色的面板、状态标签、进度条和卡片，并统一名称截断与数值右对齐。

研究站材料改为五列图标格，数量在图标下方，缺料标红，悬停显示名称和完整数量。顶部合并工作量与参与站数，队列用卡片、队首绿色竖条和原生上下移图标按钮。队列图标列按改版说明允许的方案省略，`QueueEntry` 未增加字段。新增 AE `GuiSync(4)` 同步实际 FTB 队名；资源包及队列行为沿现有实现。可见列表直接计算滚动后的起止索引，材料简写、百分比、等级和状态文字按变化缓存。

网络中心显示深色等级数字框与16格并发条，允许部分格填充。资源名称与占用/产出分别对齐，利用率达到上限标红；高度162～242，超过五行滚动。计算机显示动态异常提示条、三张数据卡、面板相连的文字页签、需求满足度细条及带物品图标和状态标签的组件卡片，底部每件需求和提供固定显示。异常条出现时同步移动页签、列表、滑块和鼠标区域。固定文案只在初始化时生成，组件卡片与文字合并一次绘制。新增文案及中英文语言文件已同步。

9份Java经本机IDEA格式化和逐文件 `get_file_problems(errorsOnly:false)` 检查，错误、警告和弱警告均为0；本轮文件的 `build_project(filesToRebuild)` 与定向 Spotless 检查通过。全仓 `build -x test` 在其他会话正在修改的研究下载JEI中遇到构造器和方法签名不一致，未完成完整构建；全仓格式检查也包含其他会话文件的未完成修改。本轮没有新增或运行测试。原生画面、滚动、悬停及按钮由用户完整重启客户端后复验。

证据目录为 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261115/device-gui-redesign/`，包含 `idea-inspections.json`、`build.log`、`spotless.log`、`spotless-scope.gradle` 与 `spotless-scope.log`。本轮本地英文提交，其他会话的研究下载、导入、数据库预览与用户AGENTS.md修改继续保留。

## 2026-11-15 设备界面改版预览

按用户要求重新设计研究站、网络中心和计算机界面，新预览覆盖原有三份预览文件，改版说明写入 [设备界面改版](device-gui-redesign.md)。三个界面统一标题栏状态标签、进度条、卡片列表行和 AE 图标按钮：研究站顶部合并研究信息与参与站数，网络资源显示累计进度和完成状态，队列改为卡片并以绿色竖条标记当前研究；网络中心使用数字框等级、16 格并发分段条和带利用率条的资源行；计算机使用异常提示条、三张数据卡、贴面板页签、带满足度条的需求行和带图标的组件行。

使用本地 Chrome 无界面浏览器打开三份预览，逐个点击全部演示状态、页签、队列项和组件行，无脚本异常或横向溢出，并截图核对720px布局。没有修改 Java 或同步包，正式界面由后续对话按改版说明实现。

## 2026-11-15 数据库界面预览

根据用户要求删除旧数据库 HTML 预览并重新设计。新预览左侧显示数据库内已存研究，选中后可经二次确认移出数据库。右侧研究下载不再从已存研究中选择，“选择研究”按钮打开研究总览（预览用覆盖层示意），按 `DATABASE_AND_ITEM`、`ITEM_ONLY` 和 `specialOnly` 三类策略显示，`specialOnly` 不可选；下载等级分别受数据库已存等级或队伍直属等级限制。下载区为材料槽、箭头和输出槽：条件满足时输出槽显示半透明产物预览，点击预览消耗材料并产出，产物从输出槽取出。底部为完整玩家背包，支持左键拿放交换、右键拆半和逐个放入、Shift 转移。预览提供活动、非活动、存档待确认、无操作权限、无查看权限和数据库为空六种状态切换，配色、边框和按钮贴图沿用研究站预览，物品图标取自本机 AE2 源码贴图。

使用本地 Chrome 无界面浏览器检查736px主界面和总览截图、320px iframe 布局，并按步骤模拟：未选择研究时不出预览，总览中禁止下载的研究不可选，选择后返回并出现预览，下载、取出、阶级不足，仅物品研究按队伍等级下载，非活动数据库两类研究都禁止下载，移出确认、取消和执行后容量减一，已移出研究按数据库来源不能下载，无操作权限禁用移出，无查看权限禁用选择和移出。页面没有横向溢出或脚本异常。没有修改 Java 或新增测试；移出研究的存储写入与权限、槽位归属和研究总览入口尚未实现，正式界面等待用户核对预览后实现。

## 2026-11-15 研究站材料网格预览

根据用户要求，将研究站 HTML 预览的材料区改为固定四列图标网格，数量位于各格右下角，使用当前可用/剩余需求格式；名称和精确数值通过悬停查看。其余研究进度、网络资源、队列、按钮及参与站数使用原布局。已核对现有 Java 绘制与同步，正式接入时可复用原行数值包，只增加客户端简写缓存，并同步修改材料高度和悬停索引。

使用本地已安装 Edge 的无界面浏览器检查736px与320px布局、队首切换、13材料四行网格及滚动。当前可用继续限制为剩余需求，示例显示5/5、6/10；长数量显示1.2k/2.5k，无数字溢出、页面横向滚动或脚本异常。截图和结果位于 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261115/research-material-grid-*.png` 与 `research-material-grid-observations.json`。没有修改 Java 或新增测试，正式界面等待用户核对预览后完成。本轮预览本地英文提交，保留用户 AGENTS.md 修改。

## 2026-11-15 ME 样板镜像与内存卡

新增 `me_pattern_mirror`，中文名为 ME样板镜像，提供没有 GUI 的物理 ResourceHatch。AE 内存卡潜行右键样板总成保存维度、位置、模式、颜色、终端设置与样板，普通右键镜像绑定来源。镜像保存位置并通过来源和镜像的加载、卸载、拆除事件更新缓存，不在机器读取时查询目标 TE，也不强制加载源区块。同位置来源替换和存储对象替换都会撤销旧绑定；跨维度卸载与服务器停止清理订阅。

源总成和所有镜像共用实际库存、StorageContext、分区、催化剂和 observer 身份，避免重复计算及扣取。镜像稳定宿主在未绑定时仍可被结构发现，之后的绑定和来源加载通过分区变化生效。旧端口、数量证明与预留令牌失效，原事务的完成、回滚和来源通知仍交给原库存。绑定相同位置不会重复撤销正在使用的引用，镜像自身不存材料。

内存卡普通右键另一样板总成复制已有配置并按目标槽数录入样板，拒绝修改有输入材料、预留或执行中配方的总成。原生样板归还为空白样板，addon 样板归还原物品；优先从无线网络取已编码样板，缺少时逐个支付空白样板后录入。缺料保留已成功项并发送 AE 原生提示；异常记录日志，已经录入的项目已有付款。创意模式免费。页数、资源库存、节点和所有权不随卡复制，来源没有样板时只复制配置。

新增方块、物品、实体、本地化和模型注册，模型复用原样板总成几何及现有接口侧面。13份改动 Java 已通过本机 IDEA 格式化和逐文件 errorsOnly:false，错误、警告及弱警告均为0。完整 Gradle build、Spotless、IDEA MCP 构建及1736项测试/271 suites通过，失败、错误和跳过均为0。9项新增行为测试验证实际共享库存、隔离、锁定解除、预留撤销、回滚及加载目录；未启动 World/FML 或游戏。

最后移除镜像方块交互中的重复潜行判断，重新编译、打包和 IDEA MCP 构建通过，沿用完整行为测试结果。证据位于 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261115/`：`me-pattern-mirror-inspections-complete.json`、`me-pattern-mirror-final-build.log`、`me-pattern-mirror-dispatch-build.log`、`me-pattern-mirror-idea-build.json`、`me-pattern-mirror-test-counts.json` 和 `me-pattern-mirror-storage-test-results/`。内存卡原生交互、物品录入和模型画面仍由用户完整重启复验。入口：[方块与内存卡](block-registration.md#me-样板镜像与内存卡)、[API](../api.md)。本轮本地英文提交，保留用户 AGENTS.md 修改。

## 2026-11-15 API 复核与文档更新

按 `6862850` 后的当前源码重新核对 API 与调用点，修正残留的可空原始类型包装。预算接受判断统一为共享 `BudgetResult.YIELDED/ACCEPTED/REJECTED`；FE patch 数量使用 long 的 -1 继承，布尔覆盖与普通控制器联网覆盖使用 int 的 -1/0/1，属性基础值使用 double 的 NaN 表示未设置。命令开关也移除 Boolean 包装；依赖 Gecko 接口要求的 Integer 保留。

模型缓存命中不再选取资源、建立临时列表和 Map，基准比较逐字段执行；删除动画层空转 Snapshot，预览复用已有模式和层设置。ResourceBatch 删除逐次回调的 Step 对象，无令牌拒绝结果使用三个共享常量。属性读取合并父链查找，单层直接借用既有 modifier Map，仅真实父子覆盖时建立工作表；三种 operation 的固定执行顺序保留。研究注册首次验证时同步收集列表和前置图，奖励资格只在真实变化时建立新状态。世界保存删除前后整表比较及对应违约 writer 测试，writer 的只读要求写入 Javadoc，写入失败继续保留同一 pendingSave 并在后续修改前重试。

更新 [Java 与 ZS API](../api.md) 和 [ZS 参考](../api-zs-reference.md)：同步资源单例/R2D/PacketWritable、独立 long 并发、四种默认网络控制器、单位转换、纯输入配方和设备事件、研究时间与多站进度；修正 ReservationResult、组件 codec validate、结构查询线程窗口、运行目录替换结果和数据借用期限。Java 文档示例改用 BlockPos2ObjectMap，并删除已知初始化值的重复非空断言。ZS Gecko builder 登记后停止修改动画层，旧请求、快照和缓存仍保留时也必须只读。

最终完整 Gradle build、Spotless、1727 项行为测试/269 suites 和 IDEA MCP 构建通过，失败、错误及跳过均为 0。IDEA 格式化后首次 Spotless 检查发现22份文件换行符不一致，已按仓库规则统一；最终编译和打包通过。59份改动 Java 已逐文件 errorsOnly:false 检查，58份错误、警告和弱警告均为0，1份文档 Java 示例被 IDEA 排除，使用实际 Java 25/AE/Forge SDK 编译通过。最后只读 Javadoc 修订后重新编译与打包，沿用此前完整行为结果。

27份 run Java addon、15份 run ZS、2份文档 Java 示例和3份文档 ZS 示例均通过真实 SDK 编译，既有核心 API 检查通过；addon 生成但未安装。当前生产源码845份，新增代码注释没有中文。两份 API 文档的40个本地链接及17个代码块核对正常。实机注册、GUI和资源重载继续由用户完整重启复验。

本轮证据位于 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261115/`：`api-final-inspections-complete.json`、`api-final-build-normalized.log`、`api-final-doc-comment-build.log`、`api-final-test-counts.json`、`api-final-idea-build.json`、`api-final-source-manifest.json`、`api-final-run-prepare.log`、`api-final-run-verification/` 和 `api-examples-sdk/`。阶段本地英文提交，保留用户 AGENTS.md 修改。

## 2026-11-15 全项目复审与 Mixin 简化

从 `6300da1` 的工作树复审851份生产 Java，删除5个 Mixin 和2个失去消费者的辅助类，当前生产源码844份。清理构造参数、已知载荷和原生加载调用上的重复非空断言；集合、数组及 NBT 按 Javadoc 直接交付。ComponentData 按 revision 缓存顶层快照，机器数据按对象/版本复用；组件排序、生命周期参与者、定义索引和装配信息避免重复生成。研究、网络、仓室、渲染与脚本包装合并重复遍历，移除临时 codec、路径副本、逐元素 Word 和无用包装。

控制器保留6个方向×4个旋转的24种预烘焙模型，运行时直接读缓存。预览直接从原数组和 offset 写最终缓冲，每个结构的切片共用一次生成的路径。生产源码只有 `ControllerRotatedModel` 烘焙共享基础顶点时保留一处 clone。

现存10项 Mixin 删除5项：NBT 长数组直接读公开字段，Zen 动态成员用 construction 阶段类型注册，CTM 用公开 serializer 注册；两个资源管理器 accessor 改为现有 AT 字段声明。无消费者的 fileResourcepacks AT 同时删除。剩余5项负责实际渲染阶段、距离/包围盒、预览容器与 HEI 注册/输入顺序，逐项依据见 [mixins.md](mixins.md)。产物已核对，仅包含5个 Mixin 类，AT及 FMLAT manifest 正确，删除的 Mixin 类没有残留。

完整行为测试发现 VBO 清理在 fastutil entry 移除后继续读取值，已改为先保存对象再移除；检查其他删除循环没有同类错误。数据库来源捕获实际存储对象，替换后旧发布失效。删除残留的 DTO 防写、借用列表被修改及故意违反 freeze 返回要求的测试，保留实际解码、事务、恢复、注册和渲染验证。

1728项测试、269 suites全部通过，失败、错误和跳过均为0；完整 Gradle build、Spotless 和 IDEA MCP构建通过。最后删除无消费者的 AT 后，compileJava、compileTestJava及 build -x test再次通过，沿用此前完整行为结果。520份 Java 已通过本机 IDEA格式化及逐文件 errorsOnly:false：503份全级零诊断，HatchBloomMetadata因IDE未解析现有 CTM依赖保留5条ERROR及1条弱警告，16份run被IDE排除。CTM真实jar编译通过，没有将这些结果记录为全仓IDE零诊断。

27份Java addon及15份真实ZS编译、核心API检查通过，生成 addon未安装；游戏内注册时序、资源重载和画面仍由用户完整重启复验。本轮新增代码注释没有中文。最终证据位于 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261115/`：`review-summary.json`、`review-idea-current.json`、`review-at-build-complete.log`、`review-packaged-complete.log`、`review-mixins-complete.json`、`review-run-final-addon.log`和`review-run-final-verification/`。阶段本地英文提交，保留用户 AGENTS.md修改。

## 2026-11-15 计算机与研究站文字布局修正

根据用户截图修正计算机状态栏左右文字的纵向位置，资源名称与数值使用同一行高；组件数字与对应列标题右对齐。空组件提示改为表格内居中，删除空表的选中背景及多余分隔行。未成型时只显示一次原因。并发显示改为当前实际供给的单个数值，移除 GUI 配置上限字段和同步，后台上限计算继续生效。截图中的 0 来自组件停供或机器未取得网络许可，8 是控制器配置上限，原格式混用了两类数据。

研究站标题右侧的 0002 为队伍 ID，现已移除绘制与客户端同步，服务器继续使用该字段校验队列操作。空闲时顶部仅显示一次“暂无研究”，无权限时显示对应提示。当前研究的名称、等级与状态分别保留宽度，百分比及队首标记与其他文字统一行高。

5 个改动 Java 已通过本机 IDEA MCP 格式化及逐文件 errorsOnly:false 检查，ERROR、WARNING、WEAK WARNING 均为 0；IDEA MCP 构建成功且无问题。Gradle compileJava、processResources、spotlessCheck 通过，编译仅有既有 jdk.incubator.vector 模块警告。未为文字删除或坐标调整新增测试。证据为 C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261115/gui-layout-idea.json 和 gui-layout-gradle.log。游戏内画面待用户完整重启复验；阶段本地英文提交，保留用户 AGENTS.md 修改。

## 2026-11-14 防御检查、复制与循环清理

本轮复查 b72090aacf2896c25c82c1b15135dcf0f95df30e 之后新增及修改的 Java，并扩展检查当前生产源码的数组 clone 和 List 循环。删除 StrictNbt、DownloadValidation、字段白名单、重复 NBT 类型检查、构造器中的数据复验、保存回调前后装配图比较，以及对应的防写和违约输入测试。

默认 ResourceKeyNbt、AttributeModifierNbt 和 MachineAttributesNbt 复用单例。RecipeOverlayNbt 改为静态编解码，绑定表在构建时生成一次；固定需求图通过 RecipeProcess.definitionIndex() 按需建立并复用，删除重复遍历、临时编码器和重复路径解析。研究与网络数据、下载输出、输入锁和控制器待加载 NBT 按只读约定直接交付。库内 Optional 改为 nullable 对象或原始类型无效值，奖励时间用 long 的 -1 表示尚未发生；依赖库要求的类型保留。

生产源码中 969 个 List 增强 for 已改为索引访问。API 明确要求 List 参数及返回值，包括嵌套列表，支持常数时间索引访问；调用方提供 ArrayList、ObjectArrayList、List.of 或符合要求的自定义实现。计算组件在一次遍历中汇总供给、消耗、并发和 FE，删除单独的回调列表；研究站参与者判断按既有排序线性匹配，数据库并发拒绝只扫描一次设备列表。手动会话列表在实际变化后重建，ZS 事件包装对象和资源表包装对象按事件复用。

Snapshot、手动材料凭据、发布数据、网络分片及缓存 getter 中的数组 clone 已移除。生产源码仅保留 ControllerRotatedModel 和 PreviewBlockVertices 的两处 clone，用于生成会修改坐标、法线、颜色或光照的模型顶点。网络分片、重组、流体属性数组合并和统计排序仍保留实际数据转换需要的复制；分片构造器与 getter 不再二次复制。ResourceTransferRun.Snapshot 直接借用数组，恢复交接后原运行实例必须停止执行。

最终完整 Gradle build、Spotless 和 IDEA MCP 构建通过；1735 项测试、269 suites，零失败、错误和跳过。451 份改动 Java 已通过本机 IDEA 格式化及 errorsOnly:false 检查，449 份全级零诊断；HatchCasingModels 保留既有 CTM 依赖解析造成的 9 条 ERROR，1 份 run 文件被 IDE 排除。未将这些文件记录为全级零。27 份 Java addon 编译和 15 份真实 ZS 脚本编译、核心 API 行为检查通过。run addon 生成成功，本轮未安装。

最近两个中文提交信息已重写为英文，文件树未改变；新增代码注释已扫描，未发现中文注释。证据目录为 C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261114/，最终文件包括 audit-verified-build.log、audit-idea-verified-full.json、audit-idea-verified-summary.json、audit-run-verified.log、audit-zs-verified/、audit-verified-test-counts.json、audit-added-comments-verified.json 与 list-loop-final.log。阶段本地提交，保留用户 AGENTS.md 修改。

## 2026-11-14 研究站正式实现

获批的 384×288 无背包 GUI 已接入：顶部时间百分比、同队当前可用/剩余材料、当前研究的网络占用/上限与累计/总量、参与站数、五项队列与四个管理按钮。资源列表使用 AE 滑块，行内容可悬停查看全文。固定定义和行数值通过 AE PacketWritable 增量同步，稳定时不发包，队列操作在服务器校验权限。

研究时间为 long tick 单站基准工作量，多站加速。普通资源逐种付款，各资源已付比例等权累计开放进度；网络需求支持总量/tick 上限互换并独立累计。研究使用普通设备结算后的剩余预算，每台实际工作站占 1 并发并支付 FE。即使少量材料尚不足以开放一个完整 tick，付款也由一台工作站承担费用。切换和移出队列保留目标进度，材料、FE、网络预算、进度与完成资格共同提交。

保存格式为世界 V6、队列 V3、手动会话 V2，旧版本明确拒绝且未提供迁移，不删除用户数据。移除旧研究站材料配方进程、原站点恢复记录和对应测试；保留手动材料凭据恢复，新增时间与剩余需求保存。Java/ZS API、run 脚本和五项 Java 演示研究已更新。用户要求代码注释和提交信息使用英文，本轮新增代码注释已修正。

完整 Gradle build、Spotless 和 IDEA MCP 构建通过；1781 项测试、270 suites，零失败、错误和跳过。74 份修改 Java 已通过本机 IDEA 格式化和 errorsOnly:false 检查，其中 72 份项目源码零错误、警告和弱警告，2 份 run 文件被 IDE 排除。27 份 Java addon 编译通过，15 份真实 ZS 脚本通过 SDK 编译；run 目标 jar 被其他进程占用，安装未完成，生成产物仍保留。未启动游戏，正式界面和玩家真实库存交互待用户实机复验。

证据目录：`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261114/`。本轮记录包括 `research-final-build.log`、`research-order-tests.log`、`research-idea-initial.json`、`research-idea-final.json`、`research-verification-summary.json`、`research-run-prepare.log`、`research-run-install.log` 和 `research-zs/`。阶段本地提交，保留用户 AGENTS.md 修改；下一项按用户要求复查 b72090aacf2896c25c82c1b15135dcf0f95df30e 之后全部新增及修改源码。

## 2026-11-14 研究站时间规则与预览更新

用户已确认研究时间为 long tick 单站基准工作量，多站可加速；时间与资源总目标固定，参与站的每 tick 上限合计。普通资源按总量定义，按付款比例开放推进范围；网络资源按 tick 上限或总量定义并相互换算，各项独立累计。共享预算、研究最低优先级、每站工作一个并发、切换及出队保留进度继续使用。规则见[研究 GUI](research-gui.md)。

HTML 预览已更新并等待用户核对：顶部显示百分比进度条，左侧普通资源当前可用/剩余需求、当前研究网络占用/上限及累计/总量，底部参与站数，右侧五项队列。按用户追加反馈移除本站并发、研究时间标签和 tick 数值；普通资源汇总同队所有研究站的可用量，显示值不超过剩余需求。沿 AE 配色、原按钮和边框，统一字体与文字对齐；超过可显示范围时滚动，切换当前研究后从列表顶部显示。

使用本地浏览器观察桌面与 320px 窄屏、当前研究切换、队列上移/下移和移出、长列表滚动、无网络需求与空队列。图片均正常加载，未出现脚本异常或页面横向溢出；截图已检查文字和数值对齐。预览只操作固定示例数据，不作为服务器推进、扣料或持久化验证。未新增项目测试或运行 Java 构建。

随后将普通资源改为各研究站可用量求和，并限制显示不超过剩余需求；浏览器观察到 64+8 对剩余 5 显示 5/5、4+2 对剩余 10 显示 6/10，无脚本异常。当前截图及数值记录为同证据目录的 research-station-current-available.png 和 research-station-current-available.json。

证据目录：C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261114/，使用 research-station-model-preview.cjs、research-station-model-observations.json 和 research-station-model-*.png；旧 research-station-preview-check.* 对应旧版预览，不作为本轮证据。下一步核对更新后的布局。共享预算调度、持久进度、材料总量扣除、Java/ZS 定义与正式 GUI 均未实施。本阶段文档和预览本地提交，AGENTS.md 用户修改保留。

## 2026-11-14 移除构建器误加的供电功能

用户明确未要求工具供电，上一提交将独立绑定扩展为充电与能量卡属于擅自增加功能，现已撤销。BuilderInstrumentItem 改回普通 AEBaseItem，移除电量容量、充电速度和能量卡注册，原生升级页保留一个量子桥卡槽及条件显示的纠缠奇点槽。主界面尺寸与独立配置页沿用户确认的方案。

ConstructionMEAccess 删除 IEnergySource、待机扣费、距离耗电、量子桥补电和所有电量字段。资源提取、存入和退款直接调用已绑定网络的存储接口及原玩家来源。无线接入点、量子桥的 AE 网络供电与权限要求仍由实际网络节点处理；没有工具侧电量。有效无线接入点找到后直接使用，避免继续查询量子桥及计算距离费用。工具提示复用 AE 原生 GuiText.Linked/Unlinked 和 Tooltips.colored，绿色已链接、红色未链接表示工具保存的绑定状态。

5 份 Java 已经本机 IDEA MCP 格式化并逐文件执行 errorsOnly:false，错误、警告、弱警告均为零。只进行源码复核及构建验证，没有为删除供电功能新增或运行专项测试。Gradle build -x test、Spotless 及 IDEA MCP 构建均通过。绑定、卡片装卸与提示实际显示待用户实机复验。

证据目录：C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261114/，文件为 builder-no-power-idea.json、builder-no-power-build.log、builder-no-power-idea-build.json。本地提交，保留用户的 AGENTS.md 修改。

## 2026-11-14 构建器独立网络绑定与量子桥升级

本条保留 e69e335 的历史记录，其中误加的工具供电、能量卡和第二个升级槽已由上一条撤销。

构建器独立为 BuilderInstrumentItem，使用 AEBasePoweredItem 保存电量和提供充电能力；扫描器保留普通物品实现。构建器注册 GridLinkables/IGridLinkableHandler，在 AE 无线接入点绑定槽内保存网络位置，解绑只删除网络绑定。结构绑定、采掘工具融合、投影、任务设置和原注册名继续沿用。

ConstructionMEAccess 以原构建器的玩家槽位建立 ItemGuiHost，按 AE 无线范围、量子桥奇点配对、同网限制和网络供电选择节点。两个升级槽注册能量卡与一张量子桥卡，独立配置页复用 AE 原生背景、UpgradesPanel、RestrictedInputSlot 和背包槽；原工具槽由 AE 锁定。卡片移除后，已有奇点槽继续允许取出。基础容量读取 AE 配置，能量卡调整容量及充电速度，量子桥补电保留网络半容量储能。

建造预检、材料支付、退款、自动合成、即时物品/流体回收及延迟库存均接入任务持有的同一个连接会话。每 tick 复用连接选择，升级 NBT 列表发生变更时才重新读取量子桥卡；GUI 继续使用 AE 动态升级库存，支持客户端同步替换 ItemStack。原构建器离开任务槽位后不会改用别的终端。构建状态同步排除电量、卡片、奇点与网络绑定数据，避免电量变化触发完整状态字符串更新。

19 份 Java 已经本机 IDEA MCP 格式化并逐文件执行 errorsOnly:false，最终错误、警告、弱警告均为零。节点读取调整为直接使用连接方法返回的有效节点；AE 已验证奇点 NBT、非空物品键及本宿主背包 locator 的检查误报采用局部抑制，未增加重复空值分支。AE 的 IUpgradeableItem 标记为 NonExtendable，但其原生物品升级识别需要实现此接口，已在物品类标明使用理由并局部抑制该项诊断。

运行既有结构工具状态、预检、流体优先任务、投影、导出与 ZS 构建接口回归，共 18 项/6 suites 通过，无失败、错误或跳过。本轮没有新增测试。Gradle build -x test（复用上述测试）及 IDEA MCP build_project 均通过，Spotless 检查通过。构建日志保留现有 incubator 模块、旧 Gradle API 和既有测试的 deprecation 提示。无线绑定、升级装卸、跨维度量子连接、真实资源回收与 GUI 画面仍待用户实机复验。

证据目录：C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261114/。文件为 builder-wireless-tests.log、builder-wireless-tests/summary.json 及其 XML、builder-wireless-build.log、builder-wireless-idea.json（包含首次与最终逐文件诊断）、builder-wireless-idea-build.json。完成后本地提交，用户对 AGENTS.md 的修改排除在提交之外。下一步按[结构工具](structure-tools.md)首节复验。

## 2026-11-14 构建器AE回收、流体优先与脚下掉落

- “ME取料”文案改为“使用AE”，提示同步说明取料和回收。ConstructionMEAccess增加StorageHelper.poweredInsert入口，沿无线终端绑定/范围/权限/耗能，不查询磁铁卡或过滤配置。物品、实际抽取的流体和资源包内资源优先入网，网络未接收部分进入原本的背包/容器处理，最终余物在玩家脚下生成，初速度为零。
- BuilderDropRecovery使用只在当前挖掘调用存活的线程局部作用域，通过Forge EntityJoinWorldEvent捕获实际产生的物品；保留其他处理器已取消的结果，不搜集附近已有物品。标准采掘/时运/精准采集及BreakEvent沿原流程。四类仓室的延迟回收取得本次交付函数，已退休来源完成预留后继续按玩家回收；交付期间暂时停止捕获，防止另一轮挖掘收走已有收件人的物品；玩家已离开时使用其挖掘时脚下位置。
- ConstructionProgress用同一位置状态数组管理流体优先阶段，未完成流体在重试期间阻止普通位置执行。拆解成功抽取的目标直接完成；清障建造收集流体后把该位置移交放置阶段。只在任务建立时分类已加载目标，未加载目标等待确认，不强制加载区块。严格空间/忽略流体模式沿原替换规则。
- 新增2项必要进度行为测试，验证流体重试阻止方块提前执行、已收集流体的位置继续放置；既有背包预检、任务状态、仓室销毁/预留归还及持久化测试共同运行，共30项/6 suites通过，无失败、错误或跳过。未增加源码包含、文案或常量测试。10Java经本机IDEA格式化及逐文件errorsOnly:false检查，错误/警告/弱警告全零；MCP构建及Gradle build -x test通过，复用前述测试结果。
- 证据根C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261114/，文件为builder-recovery-tests.log、builder-recovery-tests/、builder-recovery-idea-final.json和builder-recovery-build-final.log。参考本机AE WirelessTerminalActions.insertStack和StorageHelper源码。World实际生成、终端存入、流体容器、保护插件及脚下位置仍待用户重启复验；本轮未启动游戏，不推送，本地提交。

## 2026-11-14 计算机JEI与供给配方页精简

- 资源转换JEI删除行为说明句和“本机资源”前缀，每种资源仅显示“每份资源名：数量”，材料tooltip仅标注“每份”。计算机分类关闭加工箭头及其占用的间距，材料重新居中；通用机器配方保留原箭头布局。仍使用资源自己的displayName与format方法。
- 计算机控制器GUI移除供给配方页，概览和组件使用两枚等宽AE按钮。删除配方列表、选中项、文字缓存、配方状态与进度的容器采集/客户端同步；ComputerDetailsPacket仅在组成变化时同步组件。删除仅为原页面记录的控制器配方状态数组及其提交/回滚字段、读取方法和废弃语言项。
- 迁移现有AE同步测试，保留组件定义、组成变化和清空同步验证；删除随配方页撤销的状态断言，没有新增删除、布局或文案测试。计算机结算、组件同步和JEI现有测试共30项/5 suites通过，无失败、错误或跳过。10Java经本机IDEA MCP格式化，逐文件errorsOnly:false错误/警告/弱警告均为0，MCP build_project成功。Gradle build -x test通过Spotless、JAR/reobf；测试沿前述已完成的针对性结果，不重复全仓运行。
- 证据位于C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261114/：computer-jei-cleanup-idea.json、computer-jei-cleanup-tests.log、computer-jei-cleanup-tests/及computer-jei-cleanup-build.log。API、计算机、JEI与开发规范已同步。实际游戏画面仍待重启复验，本轮未启动游戏、未推送，本地提交。

## 2026-11-14 计算机单位换算、纯输入配方和网络设备事件

- ComputerRecipe使用unitInputs/unitResources，按组件资源缺口向上取整请求份数，按声明顺序由多条转换补足缺口。已有完整份数即使不足也结算；用户最终确认“不满一份视为不存在”，余料不扣、不按比例产生资源。多输入的一份必须凑齐。无需求或资格条件不满足时不执行，未取得计算机并发时释放全部预留，组件FE不足仍结算已能转换的材料。转换多余产出仅留在本次本机计算，不能直接输出到网络。
- 新增ComputerInputRecipe和ComputerInputWork，复用RecipeProcess及其保存codec，支持普通时长、START/TICK输入和endInput声明的END输入。每个定义运行一个进程，共用计算机并发，只有声明纯输入配方才执行所属线程tick。ComputerRecipeEvent直接提供进程、阶段、网络快照和可写资源值，不提供默认输出方法。阶段修改参与原事务，失败时撤回本阶段；进度、等待END及START支付记录可保存恢复。事件结果用于下一服务器tick，后续未继续工作时不重复沿用旧结果。
- NetworkDeviceEvents全局监听与MachineType.networkEvent类型监听向默认中心、计算机、研究站、数据库及接网普通机器开放。NetworkData包含同队已加载有效身份设备的位置/类型/角色/等级/成型状态及事件前快照；hasDevice仅判断成型类型存在，不声称设备已最终准入。各角色的候选外部资源/并发接入网络总量；研究站使用修改后的速率。FE倍率接入中心、组件、研究站和普通配方输入，同步及计划执行均覆盖，输出FE保持原数量。回调只改本次候选值，不修改其他设备或直接扣费；R2D单例身份和addTo规则写入API/Javadoc。
- GUI概览改为获批预览的等宽面板，名称左对齐、数值右对齐、逐行分隔，FE实际/需求及余额紧跟需求资源并共同滚动。配方页支持单位转换及纯输入的时长/阶段输入，状态和进度按索引增量发布。沿原AE PacketWritable同步定义与double数据，没有增加客户端解析注册或整数组高频更新。JEI从转换和纯输入声明自动生成，保留普通材料匹配、FE和阶段信息。
- Java与ZS运行示例改为单位转换，添加维护纯输入配方及设备存在时的FE调整事件；Java计算机和net_demo_computer装配revision更新为v2，旧演示控制器需要重新放置。API、计算机、网络规划、JEI及run操作文档同步。
- 行为验证覆盖：2500需求的3:3向上取整、完整份数不足仍消耗及2 mB余料保留、多条转换补缺口、无需求不扣料、缺FE停供及失去并发回滚；纯输入START失败撤回事件修改、TICK推进、读档不重付START、END等待与完成；设备快照查询及实际10%组件FE扣款；普通配方同步/计划FE输入倍率及原输出数量；AE定义/进度增量同步。完整Gradle build含Spotless、JAR/reobf及1869测试/272 suites通过，无失败、错误或跳过。仅增加5项必要行为测试，其余沿用和迁移原测试。
- 45份Java经本机IDEA MCP格式化。逐文件get_file_problems(errorsOnly:false)：43份项目源码错误/警告/弱警告均为0，2份run文件被IDE排除、无法分析；MCP build_project成功。初次构建发现新文件换行格式不一致，统一为项目Windows换行后Spotless通过。27Java addon通过真实javac，15份真实ZS脚本全部编译通过，独立核心API检查通过。
- 证据根：C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261114/。最终主源码证据为computer-events-build-final.log、computer-events-tests/summary.json及XML、computer-events-idea-confirmed.json；示例为computer-events-addon-confirmed.log及computer-events-zs/script-verifier-result.json。客户端进程36552仍运行，本轮使用SkipInstall，生成Jar待安装，没有启动或停止游戏。退出客户端后执行run/prepare-tests.ps1安装；实际GUI、AE交互、JEI查询和世界行为等待用户重启复验。本阶段本地提交，不推送。

## 2026-11-14 计算机正式GUI、供给配方JEI与设备样式

- 用户批准三页预览，并要求AE原生按钮和现有仓室边框。GuiComputer直接继承AEBaseGui，ContainerComputer不添加玩家或控制器库存槽，默认ComputerController.DEVICE自动选择新界面。384×242，AE2Button切换概览、组件、供给配方，AE Scrollbar处理超出可见范围的行，滚轮只控制所在面板。移除“自身需要1并发”和配方行为说明句。
- 概览显示实际网络状态、组件停供原因、资源可用/需求、FE实耗/需求、可用FE、本机并发供给/上限与外部资源。组件页选择查看每件需求和供给，配方页显示每tick输入、资源及运行状态，区分条件未满足和缺输入。显示只读已提交事务，禁止重新执行资格条件、预留材料或消耗FE。组件总需求与FE按组成变化缓存，配方状态复用两份数组；费用与状态沿原事务提交和回滚。
- ComputerDetailsPacket只在组成变化时发送组件固定定义，配方定义首次发送；后续仅发送变动配方的索引与状态。资源复用原PacketWritable展示定义及double增量，归零移除，新监听者取得完整基线，稳定状态不生成更新包。完整组件和配方文字只在定义变化或界面初始化时生成，内部计算机资源不加入网络输出。
- 计算机JEI从装配computerRecipes只读声明生成，Java必须传入控制器使用的同一列表，ZS自动绑定。复用原材料布局及显示代更新/撤销流程，展示每tick AE材料输入、内部资源与网络资源。资源名称和数值调用自己的displayName/format，不创建机器实例探查配方。API、Java示例及专题文档同步。
- 运算仓tooltip复用槽位数量、槽位容量及分组数字格式，额外资源容量独立一行，说明为“接受计算组件以及额外资源”。网络中心外框取自gui_controller_a原像素边框，内面板复用GuiAtlas.inset一像素白框；计算机共用同一底图。中心动态高度与原资源同步规则保持。
- 此前对用户已启动JVM执行Arthas只读检查：java_computer已成型，能源仓128000 FE；实际四件组件合计需要2500冷却、96 FE/t，冷却供给0。四槽装满后没有水输入位置，原水冷配方最多也只提供1000冷却，因此全部组件停供。未修改示例结构和数值。Arthas已stop，无增强类、热更新或业务写入。computers.json、components-verified.json、hatches-verified.json、stop.json保存实际数据。
- JEI原专项76 tests/16 suites通过；计算机结算、组件与AE同步专项12 tests/4 suites通过。仅新增一个必要的AE自定义包同步测试，验证组件/材料/资源定义和状态增量；原计算机行为测试扩展实际停供、费用与回滚状态。未新增布局、文案、删除、常量或源码字符串测试。Gradle build含Spotless和JAR/reobf通过（不重复全仓测试），MCP构建通过。
- 最终21份src Java（19主、2测试）与双语文件逐份本机IDEA MCP检查，errorsOnly:false，错误、警告、弱警告全零；本轮Java均已使用IDEA格式化。run Java示例已请求格式化，IDE检查因目录被排除而不可得。原27份addon编译和15份真实ZS脚本编译通过，原先SkipInstall产物现已实际安装至run/mods，源/目标SHA256相同，见addon-installed.json。最终MCP构建与Gradle build含Spotless/JAR/reobf通过；最后复查计算机结算与自定义包5 tests/2 suites通过。组件固定信息复用原组成比较，流体余额变化不会重发定义。
- 证据目录为C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261114/computer-live-supply/、computer-jei/和computation-tooltip/，主要为idea-final.json、final-code-build.log、final-behavior-check.log、test-results/、addon-installed.json及preview-result.json。HTML切页、状态恢复与320像素窄窗口已查看，脚本错误0。正式Minecraft绘制、AE交互与真实JEI检索待用户重启复验。本阶段本地提交，不推送、不启动Minecraft。

## 2026-11-14 网络中心停用原因与运算仓标题/布局

- 用户反馈中心一直显示“网络未生效”。确认原GUI把未成型、队伍无效等全部合并为Inactive；中心不能支付每tick费用时，NetworkRuntime在选择备用中心前把其capture移除，原发布状态表也失去该中心，GUI只能取得null并再次显示同一文案。现复用原状态表保留 `INSUFFICIENT_POWER` 诊断，缺电中心仍不获得工作许可，中心选择/费用与回滚规则不变。GUI分别显示未成型、队伍无效、能源不足、无可用中心、等级/并发不足；未取得发布状态时明确显示状态未就绪。状态文字限宽，悬停可查看全文，能源不足附供电说明。
- 原run与demo中心均在生效时支付4 FE/t，单独放置/成型且没有可支付能源不会生效。计划只读查看实际JVM状态，进程检查时游戏已经退出，只有Gradle daemon；未附加Arthas或启动游戏。**用户当时具体是哪一种停用条件仍未确认**，不把源码诊断当成该世界的实际状态证据；后续以新提示与用户反馈核对。
- 四级运算仓方块本地化改为其他仓相同的带色等级前缀：`[Computation-LvN]-运算仓` / `Computation Hatch`。物理GUI与MEStorage描述共用HatchGuiTitle的等级方块键。共享资源仓GUI标题明确居左，运算仓槽位改为标准x26/y24；原195×132紧凑尺寸、玩家库存位置、容量与外部IO保持。只修正坐标与命名，没有添加布局包装、配置复制或静态镜像测试。
- 当前日志同时显示demo IO组件引用不存在的 `minecraft:items/redstone` 贴图，已更正为 `minecraft:items/redstone_dust`。没有修改日志中其他旧ME存档加载问题。
- 扩展原中心付费/备用选择行为测试，确认高阶中心缺电后发布可读的INSUFFICIENT_POWER状态、不给工作许可、低阶中心仍按原规则接替。未新增测试方法。完整 **Gradle build成功，1863 tests/271 suites，失败0、错误0**，包括Spotless、JAR/reobf；11份Java本机IDEA MCP格式化并逐文件 `get_file_problems(errorsOnly:false)`，错误/警告/弱警告全零，MCP build_project成功。27Java addon已重新编译安装，15真实SDK脚本与原核心事务检查通过，无FML/Bootstrap初始化。
- 证据目录 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261114/network-status-hatch-layout/`：`idea-results.json`、`idea-buffer.json`、`build-verified.log`、`addon.log`、`sdk.log` 与 `sdk/script-verifier-result.json`。首轮编译发现MEStorage描述仍引用旧通用名称，已迁移为等级名称并完整重建；失败日志保留。
- 下一步用户完整启动复验中心的具体状态提示、供电后生效、备用中心选择和运算仓带级别的左对齐标题/槽位/组件贴图。静态与行为验证不替代该世界的真实条件或渲染结果。本阶段本地提交，不推送、不启动游戏。

## 2026-11-14 run网络设备、组件与配方演示

- 新增run的16/31两份ZS脚本，注册 `net_demo_center`、`net_demo_computer`、`net_demo_station`、`net_demo_database` 四种专用默认控制器及 `net_demo_load` 普通联网负载机。中心一级/4并发/4 FE/t，计算机上限8并发，研究站一级/算力100与量子位10每tick速率/8 FE/t，数据库一级/16条。负载机1工位/1并行，两条普通配方无需研究门槛即可观察资源占用；结构与操作见[run演示](../run/scripts/README-network-demo.md)。所有内容只在run开发addon/脚本中注册。
- Java Item新增CPU、量子和IO三种 `NetworkComputerComponent` 实现实例，分别提供4/4/2并发；CPU算力500、量子64量子位、IO提供内存128.5/带宽256.25/存储吞吐64/信号100。每件冷却消耗500/250/250，FE16/24/8。IO资源以R2D addTo定义，固定Capture按原契约复用。新增四个资源单例和Java/ZS桥，包沿原enum布局传序号，无逐资源注册。三个组件模型引用原版图标，中英文名称已补齐。
- 计算机每tick三条供给配方：10mB水或5mB岩浆分别提供1000内部冷却，红石1提供200外部信号。三种组件各1件时1000冷却与48 FE可完全工作，六种外部资源触发中心滚动；第四槽再装CPU并补岩浆可检验算力800及并发8的本机上限。组件费用不足时全部组件停摆，已能运行的信号配方继续供给。两条普通负载分别消耗圆石/石英、产出玻璃/铁粒，使用三种不同网络资源含16.5分数占用，便于直接观察增量更新。
- `/pe_examples kit network`发放五台设备、三种组件、仓室与原料，build补全演示布局和自动补全；沿原真实玩家放置链建立所有权。`/pe_run_tests net-stock`除物品外支持水/岩浆，通过AEKey2LongMap和真实仓室端口投料。没有新增GUI或自动启动游戏的入口，没有新增镜像测试；使用已有SDK/实际addon编译及核心行为检查。
- 27份Java addon已使用当前开发类路径实际编译并安装至run/mods，15份真实CT SDK脚本全部编译通过，既有核心事务/保存/工厂检查返回成功。6份修改Java已使用本机IDEA MCP格式化，逐文件 `get_file_problems(errorsOnly:false)` 全部返回run目录被排除，错误/警告/弱警告数量不可得，未记为零诊断；MCP build_project成功，仅证明主项目构建。证据 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261114/network-demo/` 内 `addon-verified.log`、`idea-results.json`、`idea-rechecked.json`、`sdk.log` 和 `sdk/script-verifier-result.json`。
- 本阶段本地提交，不推送、不启动Minecraft客户端/服务器或FML/Bootstrap。下一步由用户完整启动并按演示文档领取/搭建/供能，复验设备入网、组件和配方费用、六行/滑块与分数显示、资源归零/恢复及关闭重开GUI；编译与核心检查不替代原生World注册或渲染验收。

## 2026-11-13 网络中心显示屏、R2D资源与增量发布

- 网络中心容器/屏幕已按获批HTML接入默认控制器：纯数据显示，无玩家背包，宽384、高162～242，1～5行动态高度，超过5行才启用滑块；滚动只改变客户端行选择。显示网络等级、活动状态、固定整数并发占用和网络资源占用/产出。资源读取在本tick工作join后、预算关闭前进行，容器复用一次创建的读取回调。
- 资源注册表/事件、默认THREAD/COMPUTE/QUBIT和canonical/freeze身份校验删除。数值供给、预算、组件消耗、研究公式/队列进度及Java/ZS参数迁移为double与Reference2DoubleMap；并发独立为long容量和整机租约。单例身份、零默认值和只读借用写入Javadoc；累加/扣减用addTo，保留实际事务与有限数量/溢出预检。内部计算机资源不进入网络输出。
- 用户最终修正采用 `NetworkResourceType extends PacketWritable`，替换此前未提交的ITextComponent数组方案。资源自己的固定包负责客户端展示数据；默认格式包携带翻译键和数量格式，自定义资源实现客户端名称/format(double)和自己的包布局。NetworkResourcePackets只登记布局解码器，不登记资源实例或逐项资源id。Java/ZS示例复用同一资源单例，示例enum包仅传序号。
- `NetworkCenterResourcePacket implements PacketWritable` 使用AE原生GuiSync自定义字段通路：新增资源发送固定定义和初值，后续仅发送资源索引、字段标记与变化的double，未变字段不重发；归零发送移除。新容器监听者取得完整基线。无变化时不创建更新包或行列表，客户端保留原行和显示顺序，成行字符串只在值变化或GUI重初始化后生成。没有服务端分页请求或每tick文本数组整包更新。
- 仅新增1项必要AE真实DataSynchronization行为检查，覆盖固定包解码、占用/上限独立增量、未变资源保留、归零移除和新容器完整基线，并核对增量字节小于初次包。迁移原预算、供给、队列、持久化和真实ZS编译行为测试；已失效的资源注册/元数据防御测试移除，没有新增getter/常量或单例违约测试。完整 **Gradle build通过：1863 tests/271 suites，失败0、错误0、跳过0**；Spotless、JAR/reobf通过，MCP build_project成功。
- 本机IDEA MCP格式化并逐文件 `get_file_problems(errorsOnly:false)` 检查 **198份src Java：197份错误/警告/弱警告全零；1份原有未实际改动的FullCtmTextureTest仍有18条CTM依赖解析错误**。6份run Java被IDE排除，未把它们记为IDE零诊断；27份Java addon已实际编译安装，13份真实CT SDK脚本编译及原核心事务检查通过，不进行FML/Bootstrap初始化。API、专题文档及原生复验脚本已迁移。
- 证据目录 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261113/network-center-gui/`：`idea-final.json`、`idea-rechecked.json`、`idea-run.json`、`idea-run-remaining.json`、`build-final-verified.log`、`addon-final.log`、`sdk-final.log` 和 `sdk/script-verifier-result.json`。初次编译/Spotless/旧run桥接失败日志保留，最终结果以上述完成记录为准。
- 下一步由用户实机复验网络中心无背包显示、动态高度/滚动、中文名称/数量格式、资源供给/占用变化、归零消失及关闭重开恢复。静态与行为验证不替代真实World或渲染验收。本阶段本地提交，不推送，不启动Minecraft客户端/服务端。

## 2026-11-13 默认数据库控制器

- 按原定需求补充可继承 `DataCenterController` 和 `DataCenter` 网络角色接口；控制器直接继承 `MachineInstance`，组合已声明的 `DataCenterStorage` 组件。等级、容量、研究内容和磁盘回执只由存储组件维护，不在控制器复制数据；没有普通配方工位或独立业务tick。自定义控制器可直接实现角色接口或使用独立存储组件，原公开存储和真实持久适配契约保留。
- 复用现有 `MachineDataCenterStorage` / `ResearchDataCenter` 的下载、已有多等级研究自动升级、磁盘导入和内容/回执codec。网络捕获读取实际存储快照并保留版本证明；活动数据库继续占1份优先并发，按等级/研究条目数/持久UUID选择单个物理库，未改权限、研究门槛、容量算法或导入恢复规则。GUI仍延缓，本轮未制作HTML、GUI或新功能。
- Java构造为 `DataCenterController(type, storageComponent)`，机器声明所有权、存储组件和 `DataCenter.DEVICE`，装配绑定存储codec并重建角色。ZS新增 `MachineType.dataCenter(id, title, structure, level, capacity)`。Java addon的 `java_data_center` 为一级/16条、控制器上方铁块；原ZS `net_database` 改用默认实现，一级/16条与原结构保留，修订为 `data-center-v1`，未另做旧v1示例迁移。API、需求和原生操作入口同步，见[数据库](data-centers.md)。
- 既有 `MachineDataCenterStorageTest` 改为真实创建/恢复默认控制器，继续检查物理选择、内容失效、复制身份、下载/同步和磁盘持久回执；没有新增getter、参数镜像或重复防御测试。完整 **Gradle build成功，1864 tests/270 suites，失败0、错误0、跳过0**，Spotless、JAR/reobf均通过。
- 5份Java使用本机IDEA MCP格式化并逐文件 `get_file_problems(errorsOnly:false)`；4份主/测试源码错误、警告、弱警告全零，1份run示例被IDE排除。MCP `build_project`成功。25份实际Java addon编译并安装，13份实际CT SDK脚本编译、既有97核心断言全部通过。证据目录 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261113/data-center-controller/`，包括 `idea-results.json`、`idea-summary.json`、`idea-build.json`、`build-summary.json`、`build.log`、`addon-result.json` 和 `sdk/script-verifier-result.json`。
- 下一步由用户实机复验数据库成型/入网、唯一选择、普通下载/自动升级/磁盘导入及退出重进后的内容与并发恢复。编译和行为验证不替代原生World结果。本阶段本地提交，不推送、不启动Minecraft客户端或服务端。

## 2026-11-13 默认计算机、运算仓与网络设备并发优先级

- 新增可继承 `ComputerController`，组合已有组件读取、物料需求和费用事务；`NetworkComputer` 只暴露并发额度与外部资源。控制器本身无FE费用、普通配方工位或独立业务tick。所有默认网络设备控制器可继承；计算机GUI继续延缓，未新增数据库控制器或研究界面。
- 四级运算仓各1/2/3/4槽，物品每槽1件且Item必须实现 `NetworkComputerComponent`；所有非物品原生容量各1000/4000/16000/64000。外部物品、流体和AE适配器共享双向库存，无自动IO。等级与内容由TE序列化，不在加载时反查方块补定义。组成事件驱动缓存，稳定库存不轮询机箱；运算仓GUI与像素纹理按用户授权直接参考现有风格制作。底图和方块预览见证据 `computation-hatches.png`。
- 组件定义可携带本机计算资源占用和每tick FE；默认控制器可限制总体并发与各资源供给。任一种组件消耗不足时全部组件供给停摆，能运行的配方独立继续；内部计算资源只在本机生成/消耗，不进入网络。`ComputerRecipe` 每tick通过已有TICK资源事务支付一份完整输入并生成该tick供给，无普通加工配方START/END或持久进度。未获并发准入只预留不支付，同tick不重复付款；同tick组成变化保留已支付配方，新组件下一tick工作。
- 计算机启动前须先从中心、外部来源或已获准计算机取得1并发，不能用自身待生效额度启动。中心免标准并发，活动数据库占1，研究站推进时申请。三类网络设备优先于普通设备，必要时按UUID收回普通租约，使其未提交工作凭据失效；旧提交结果不重放。中心同级、数据库同级/研究数及计算机同供给量以持久UUID选择，不依赖重载次序。供给变化按当前容量差调整同tick账本，新增供给立即可用，下降再恢复保留已消费/预留量，补偿只回原账本。
- Java/ZS工厂与开发示例已接入。Java `java_computer` 和 ZS `net_computer` 使用四级运算仓、组件卡、每tick1000mB水生成内部冷却；卡提供8线程/1000算力并消耗1000冷却/32FE。相关API和原生操作文档已迁移，详见[计算机与运算仓](computers.md)。
- 必要行为检查仅新增4个控制器/并发测试及1个运算仓共享IO测试，覆盖事务费用、组件全停、内部隔离、禁止自启动、研究站抢占、后成型基础设施及双向预留。既有测试夹具迁移为显式普通仓适配、启动/数据库开销及UUID选择；既有预算测试扩展下降/恢复保留消费。最终完整 **Gradle build成功，1864 tests/270 suites，失败0、错误0、跳过0**，包含Spotless、JAR/reobf。首次最终构建遗留一处数据库旧容量断言及结构异常测试的5ms时间片抢先耗尽；已分别迁移预期和显式设置异常场景时间片，原异常/失权断言保留，最终完整重跑通过。失败日志/XML与修复后日志均保存。
- **49份Java**经IDEA MCP格式化与逐文件 `get_file_problems(errorsOnly:false)`；**46份主/测试源码错误、警告、弱警告全零，3份run源码被IDE排除**。首轮一处测试的可空permit警告已显式断言并补检清零；未用抑制隐藏问题。MCP `build_project` 成功。24份真实Java addon编译安装、13份真实CT SDK脚本编译及既有97核心断言全部通过，无FML/Bootstrap初始化。证据目录 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261113/computer-controller/`，主要为 `idea-final-results.json`、`idea-final-summary.json`、`build-summary.json`、`build-verified.log`、`addon-result.json` 和 `sdk/script-verifier-result.json`。
- 下一步由用户完整启动实机复验四级运算仓过滤/容量/外部双向IO、GUI和纹理、供给/FE/缺冷却及退出重进后的基础设备优先级。编译与行为测试不替代原生World结果。本阶段本地提交，不推送、不启动Minecraft客户端或服务端。

## 2026-11-13 网络中心线程额度与开发者供给定义

- 网络中心增加 `NetworkCenterController(type, level, threadCapacity, energyPerTick)` 和对应6参数ZS入口；通过 `NetworkCenter.networkResources()` 进入原中心供给链，只有活动中心计入共享预算，与计算机/参与者相加。默认控制器的供给表构造一次后按只读契约复用，仍无配方工位或业务tick；Java/ZS示例显式提供4线程、4 FE/t。旧重载省略线程时保持0。
- 按用户纠正删除 `NetworkResourceType.maxPerTickValue` 和 ZS对应参数/属性，单件物品可提供多份线程及开发者决定的算力、自定义资源；机器直接声明供给和研究站速率同样没有类型硬上限。Java资源类型构造及ZS create均改为 `(id, logicalConcurrency)`，所有源码、测试和run调用已迁移。保留非负long、已注册类型及实际累加/倍增溢出检查。
- 默认倍率跳过无效的乘百万再除百万，修复合法Long.MAX_VALUE供给因中间乘法而拒绝的问题。更新原有行为测试，覆盖每件64 THREAD/2048 COMPUTE/10000自定义资源乘17件的实际供给、活动中心2→1线程后的真实租约准入与同tick不补额度；删除旧上限拒绝断言，不另加getter/常量测试。
- 验证：完整Gradle build/Spotless/JAR/reobf成功，1859 tests/269 suites全通过。18份Java使用IDEA MCP格式化并逐文件 `get_file_problems(errorsOnly:false)`；17份主/测试源码错误、警告、弱警告全零，1份run示例被IDE排除；MCP build成功。实际23Java addon编译安装和13份CT SDK脚本编译全部通过，既有97核心断言通过。证据目录 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261113/network-supply/`。
- API、ZS参考、需求、规划、资源和研究站文档同步；旧文档中“线程每物品上限1”和类型上限规则已撤销。下一步用户实机复验网络中心并发和自定义物品/计算机供给。本阶段本地提交，不推送，不制作GUI或启动Minecraft客户端/服务端。

## 2026-11-13 研究站控制器、实际供能与统一联网策略

- 按当前用户要求新增 `ResearchStation` 接口与 `ResearchStationController`，直接使用通用生命周期，无配方工位、无机器业务 tick。Java/ZS 默认控制器均可创建；独立实现可使用相同接口与角色组件。未增加 HTML、GUI 或其他设备实现。
- 研究公式删除单站限额，Java/ZS 的 constant/affine 只定义总需求；各站自己配置数值资源速率和 FE。每段推进为 `min(网络研究供给, 各参与站速率之和, 剩余需求)`；材料仍合摊一份 START/TICK/END。研究站在 END 与进度同批结算 FE，待机不收费；中心在生效时支付 FE，缺能改选。同设备同服务器 tick 不重复收费，费用预留共用原 ResourceBatch 的来源事务和补偿路径。
- 所有普通控制器在 `MachineInstance` 中处理联网门限：controllers.cfg 的默认值 false，Java/ZS 的 requiresNetwork 可显式覆盖，显式角色本身视为选择接网；专用中心/研究站保留职责。需要网络且无自定义角色时自动补等级0、无供给的 DEVICE。真实玩家新放置的离线物理机器也保存所有权，旧存档完全没有身份时不猜测放置者。详见 [API](../api.md#控制器是否需要网络)。
- 示例：中心等级1、4 FE/t、上铁块后能源仓；研究站等级1、速率10、8 FE/推进 tick，Java 与 ZS 均使用专用运行时。API、ZS参考、需求、网络与研究站文档同步。
- 验证完成：受影响网络/研究站/队列 79 tests/8 suites 全通过；保留异构速率、缺料/缺能、按 tick 收费、中心切换和真实配方离线覆盖的行为检查，不保留需要初始化 FML 的配置 getter 测试。完整 Gradle build 的 1859 tests/269 suites 全通过，Spotless、JAR/reobf 与 IDEA MCP 构建成功。首轮 Spotless 发现5个新增源码为LF，统一为仓库CRLF后通过，没有跳过格式检查。
- 36份修改/新增Java使用本机 IDEA MCP 格式化；逐文件 `get_file_problems(errorsOnly:false)` 后33份主/测试源码错误、警告、弱警告全零，3份run示例被IDE排除并单独记录。实际23Java addon编译安装成功，实际CT SDK的13份run脚本全部编译通过，既有97核心断言通过。证据目录 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261113/research-station-controllers/`，包括 `idea-summary.json`、`idea-build.json`、`build-summary.json`、`addon-result.json` 和 `sdk/script-verifier-result.json`。
- 下一步仅由用户实机复验控制器成型/读档、FTB队伍许可、异构研究站速率与FE；编译和行为测试不替代原生World结果。本阶段本地提交，不推送，不启动Minecraft客户端/服务端，不恢复研究GUI。

## 2026-11-13 网络中心控制器

- 仅按本轮要求实现控制器和Java/ZS创建示例，未生成HTML、未绘制或新增GUI。研究相关GUI继续延缓。
- 新增`NetworkCenter`等级职责接口和默认`NetworkCenterController`，后者直接继承通用`MachineInstance`，没有多线程/跨配方控制器、配方工位、扫描器、物料/能源需求或`NetworkRecipeWork`。公共`requiresTick()`声明在该加载代固定；默认中心返回false，`MachineController`加载时不将其登记为业务tick任务。原物理宿主和结构检查服务仍维护成型/失效，网络全局发布沿原生命周期登记；没有新增调度器。
- 中心只提供等级，不提供计算资源或modifier。继续沿原网络规划为每队选中唯一活动中心：最高等级、同级最早加载，其余冲突。Java可独立实现`NetworkCenter`并使用同一role组件，无需继承默认控制器。
- ZS新增`MachineType.networkCenter(id, title, structure, level)`，使用相同Java实现；更新run现有中心声明。Java注册示例`NetworkCenterExamples`通过公开事件创建`java_network_center`。两种示例都是控制器上方一个铁块、等级1；不附加仓室/FE或配方。新示例修订为`network-center-v1`，原示例旧存档不宣称已迁移。使用入口见[网络中心控制器](network-runtime.md#网络中心控制器2026-11-13)。
- 验证：`MachineControllerTest`增加一项完整加载→调度→保存→卸载→恢复→破坏行为，确认业务计数不推进且生命周期仍正确；与既有网络规划、网络组件及真实CT工厂测试共同运行，21 tests/4 suites全部通过。Gradle build/Spotless/JAR/reobf与MCP指定构建成功；6份正式/测试Java逐文件`get_file_problems(errorsOnly:false)`错误、警告、弱警告全零。新增addon Java被IDE排除，如实记录；实际22Java addon编译安装通过，实际SDK脚本编译及既有97核心断言通过。未启动游戏/服务端，未推送。证据：`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261113/network-center-controller/`。

## 2026-11-13 移除研究 GUI，恢复延缓状态

- 按用户明确要求删除整套现有研究GUI：研究、队列、奖励、数据库、遗忘和管理员操作页面，以及专用容器、打开入口、分页同步、图标注册和GUI文案。共删除7份生产类、4份专用测试，并移除混合GUI编解码测试中的2项研究用例；机器GUI及其测试保留。
- 研究、队列、奖励、数据库、下载、研究盘和权限/持久化的后台Java能力保留。原研究GUI文案中另被研究盘右键导入使用的11条反馈移到独立ResearchDiskText，中英文原内容保持，避免删除GUI影响现有物品交互。
- [研究GUI文档](research-gui.md)已改为延缓状态，需求和索引同步；此前“研究GUI已完成/待实机验收”记录撤销。后续仅按用户逐项要求处理，不保留占位界面或自行重做。
- 必要验证：主/测试编译输出清理后，`compileTestJava build -x test`成功，包含Spotless及JAR/reobf；未新增或运行行为测试。5份修改/新增Java本机IDEA MCP `get_file_problems(errorsOnly:false)`错误、警告、弱警告全零，MCP指定构建成功。源码无已删除GUI类或翻译键引用。证据：`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261113/remove-research-gui/`。本地提交，不推送、不启动游戏。

## 2026-11-13 再次复审、全仓格式化与统一提交

- 从 `57efff1` 的当前工作树重新复审，完整基线、四分片源码审查与逐文件覆盖记录位于 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261113/clean-spoless-review/`。重点修复及契约见 [防御性编程复审](defensive-programming-audit.md#2026-11-13-再次复审与统一格式化) 和 [BlockPos Map](blockpos-maps.md)。本轮统一收录当前未提交改动，提交日志严格采用用户指定的 `Clean and Spoless code`，不再沿用早期单独隔离暂存的方案。
- 修复真实缺陷：`BlockPos2ObjectMap(Map)` 漏复制。删除每轮归并缓冲重建/清空、隔离组全表交叉扫描、样板重复查找、结构逐格中间坐标、每帧 NBT 字符串与路径二次解析；移除残留 Frozen Map/依赖集合包装和完成数据的二次复制。保留真实可变源的一次快照、准确事务/溢出检查与异步资源退出。没有性能采样数据，不将源码分配路径减少称为已测得 TPS/FPS 提升。
- IDEA MCP `reformat_file` 覆盖全部 **1105** 份仓库 Java：801 main、280 test、21 addon、2 文档示例及1独立验证器；五批均成功。格式化后按仓库 Spotless 统一12份源码的换行符，并清理3份测试脚本文本块中5行空白尾空格。最终 `git diff --check` 和 `spotlessCheck` 通过。
- 本机 MCP `get_file_problems(errorsOnly:false, timeout:60000)` 逐文件覆盖同一1105份清单：**1081份可分析，其中1076份全级零；24份文档/run源码被IDE明确排除**。没有超时或其他工具失败。5份 CTM 相关文件仍有 **136错误、3警告、8弱警告**：`HatchCasingModels`、`CasingTextureType`、`FullCtmTextureType`、`HatchCasingModelsTest`、`FullCtmTextureTest`；集中在IDE未解析CTM依赖及其派生类型推断。保留原始诊断，未改IDE设置或用抑制隐藏。其余本轮发现的冗余变量/失去消费者的方法均已清理并补检全零。换行修正、测试夹具修复和空白清理的终态也分别补检。
- 当前完整 Gradle **build 成功，1883 tests / 273 suites，失败0、错误0、跳过0**；包含主/测试编译、Spotless、JAR/reobf及完整现有行为套件。第一次先清理主/测试编译输出，避免此前删除类的残留；换行门修复后，首轮行为测试的两处失败均为旧夹具改写借用快照：`MachineDataCenterStorageTest` 在真实可变资源源处捕获一次，`MachineDataSyncTest` 通过活动 ComponentData 修改并验证旧快照。原配置失效、许可/lease、转移/撤销和终止断言保留；修复后完整重跑通过。日志和失败XML均保留，最终日志 `gradle-build-verified.log`，汇总 `test-summary.json`。
- IDEA MCP `build_project` 返回成功且问题列表为空，证据 `mcp-build-final.json`。独立21 Java addon经 `run/prepare-tests.ps1` 重新编译并安装成功，证据 `prepare-addon.log`；没有启动 Minecraft、服务端、FML 或 Bootstrap，也没有推送。Java终态哈希见 `final-java-hashes.json`。
- 最终检查原始数据：`idea-final-root.json`、`idea-final-research.json`、`idea-final-client.json`、`idea-final-lifecycle.json` 及各 `recheck`/失败修复结果。IDE排除文件不记为零诊断；Gradle/MCP构建成功也不代替逐文件检查或用户原生画面验证。

以下为此前实施记录，早期未完成状态及测试数字由本次完整终检取代。

- 2026-11-13 防御性编程审查：初始800 main Java覆盖清单齐全；当前实现和理由见 [专项审查](defensive-programming-audit.md)。本轮删除TE加载补配/位置标签绑定、重复组件生命周期、投影round/全局窗口身份、多个Frozen/只读条目包装器及无意义二次复制。真实World/库存快照在源边界采集一次，后续按Javadoc只读借用；对应违约修改、纯字段/公式/守卫镜像测试清理。正式源码已编译通过；第一次测试因旧输出包含已删除class以及遗漏的违约测试失败，正在清理后重跑，不能沿用早期“全级零”或历史测试计数。本轮未启动Minecraft、未推送；精确覆盖、失败记录和后续最终证据均在`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261113/defensive-audit/`。

- 2026-11-13 BlockPos Map 专项：新增 BlockPos2ObjectMap，内部普通 Long2ObjectOpenHashMap；按用户原生编码、强类型接口和契约性 immutable 要求完成，无普通 Map 动态适配/链表/只读 Entry 逐项包装。迁移结构声明、显示/解码、扫描与单格选择、射线分区、临时 Tile 索引和示例放置；保留已被 Cell/Owner/Lease/Sample 持有的键。控制器从示例 Map 分离后最后显式放置。来源清单与 API 边界见[专项审查](blockpos-maps.md)。
- 验证：工作树主/测试源码编译成功，1888 tests 有11项并行修改相关失败，集合专项通过；18main IDEA全级零，21test 中CTM解析诊断及一处恒定参数警告如实记录，12run排除/未知。原始日志、XML、源码基线及本机MCP结果在 C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261113/blockpos-map/。未启动游戏/服务端或推送，保留其他修改与暂存。

- 2026-11-13 按最新要求完成六开关：完整材料需求、等待材料补充、完整空间需求、忽略世界流体、ME取料、自动AE合成，两列三行成对排列。ME取料取代“使用AE”的界面名，不额外增加使用AE按钮；合成仅ME取料开启可操作，关闭ME取料清除合成模式。等待材料补充仅完整材料需求关闭可操作；忽略世界流体仅完整空间需求开启可操作。BuilderState.Setting在available/enabled/toggle统一前置，容器逐项调用并保持IDLE门限；父选项切换会清除已失效的子选项，新等待默认关闭，既有ME 0/1/2及流体NBT键保留。
- 完整空间需求现在只认可待建位置为空气；草等可替换块也算占用，已放对目标先排除。忽略世界流体通过IFluidBlock/BlockLiquid/liquid material识别，将已有流体作为空位允许替换，不回收被覆盖流体。空间要求关闭则按BuilderMiningTool既有采掘等级/精准/时运、BreakEvent、removedByPlayer和harvestBlock挖掘；不可挖掘、未加载、高度/权限位置报告并跳过。先准备并托管材料，才挖障碍；挖后重新检查任务与空位，放置失败退款并只恢复挖后的空位，不恢复已产掉落的旧块。自动清理流体不回收，防止相邻源回填反复产生资源；原拆卸流体回收路径保持。原位置已挖后的放置失败会留下空位，等待后续尝试。
- 部分搭建+等待模式不再从预检目标中剔除缺料位置；ConstructionProgress是Task实际使用的批量游标，WAIT停在当前格并结束本批，补料后从该格继续。关闭等待仍按预算过滤初始缺料，途中缺料报告准确剩余数量并完成跳过，继续后续格；完整材料模式开工后若材料消失也等待。等待提示显示材料名。任务被采掘/库存/放置回调失效后停止本批，避免操作后续位置。3项新增真实队列行为测试覆盖等待/补料顺序、跳过/预算、临时放置失败的轮转；既有NBT回归按新前置调整，未增加静态公式镜像测试。
- GUI继续直接使用结构选择工具原on/off及悬停四图；补齐其原底图21×14固定框/阴影，六位置×四态完整输出像素差异均0，未画新开关。原384×228界面/384×256底图，树HEIGHT130；标签宽54按正常字体分行，提示以名称、状态、说明分行并限宽160；中文采用用户指定的六名称并同步英文。旧自绘settings.png及其开发输出已移除。证据C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261113/builder-policies/保留接手文件/暂存、最终源码候选、原图完整比较、IDEA/构建/测试与提交保护。原先五开关、图标按钮和只跳过障碍的说明已被本段取代；不以队列测试/编译声称真实World采掘、保护事件或GL通过，实机由用户复验。
- 验证结果：独立HEAD+本轮源码（隔离Gradle项目缓存/输出）编译与17 tests/6 suites全部通过，失败/错误/跳过0，其中3项新队列行为回归；本轮当前9Java和2语言逐文件本机IDEA errorsOnly:false错误/警告/弱警告最终全0，定向Spotless通过；既有ConstructionStateTest前次检查全0后被其他对话删除，其删除状态保持，17项为独立候选结果，容器首轮switch建议已修复。原版字库核对中英全部标签最多两行且宽度≤54。工作树构建及MCP build被同时进行的接口/集合重构阻挡：最新current-final.log有15项非本轮文件编译错误；不修改其他对话正在进行的重构，也不把独立通过说成整仓通过。首次独立测试因共用Gradle历史时主输出目录消失而失败，改用独立项目缓存/输出后通过；原始失败日志保留。真实采掘/保护回调、补料和画面仍待用户重启复验。

- 2026-11-13 仓室按钮一致性：用户明确以现有自动输入/输出外观为准，让分组匹配，不反向修改自动IO。检查普通材料/能源的单向与交互共40张底图：自动IO动态位置(4,13)/(4,31)，底图另有(4,15)/(4,33)的14×14固定底框和右/下阴影；普通分组只画states的14×14空框，缺少这层，且y50造成19px间距。原PM同样采用y13/31与该底图，保留这套实际外观。
- 最终仅新增hatch_color_button.png（42×16，normal/hover/pressed各14×16），从原底图自动IO区域提取外框、去中央图标并叠加原states空框三态；HatchGuiSprites只替换普通分组的图集切片。中央9×9色块及0/1/2px纵移、原14×14点击区和松开交互保持，额外2px为固定装饰阴影；普通分组移到(4,49)，18px节距一致。展开面板的无色按钮自动复用完整底框，ME独立大框保持。本轮初始反向调整方案已撤回，HatchToggleButton与ResourceColorSelector最终字节均与接手前一致，全部40底图/states/ME纹理未改。
- 验证：40底图×输入输出×三态共240组，在随状态移动的9×9中心以外逐像素比较差异全部0；comparison.png为5倍最近邻源图合成，明确不当作真实GL截图。2个最终修改Java逐文件本机IDEA errorsOnly:false返回错误/警告/弱警告全0，MCP指定构建成功。既有HatchToolbarInteractionTest 4项全部通过（失败/错误/跳过0），独立输出Gradle build含Spotless/JAR/reobf通过；不为像素/坐标常量新增镜像测试。首轮共享build/resources目录在processResources读取pack.mcmeta时文件缺失而失败，保留日志，使用外部独立build目录完成重跑。
- 证据C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261113/hatch-button-consistency/含接手前文件/工作树/暂存、三态前后图、verify-pixels.py/240组JSON、MCP检查与构建、两次Gradle日志和JUnit结果、精确增量提交记录。按HEAD+本轮变更构造本地提交，保留现有GUI/容器改名、其他工作树变化与暂存。未启动Minecraft/服务端、Bootstrap/FML或推送；用户重启后复验普通资源输入/输出/交互仓的分组三态与自动IO外沿/阴影和展开无色按钮。

- 2026-11-13 用户runClient日志的NoClassDefFoundError来源已确认：独立run/mods/pe_visual_examples-1.0.0-dev.jar最后修改时间为2026-11-12 14:24:46，源码MEAssemblyExamples.java已于11-13改名。旧Jar的pe.visual.examples.MeAssemblyExamples常量池仍指向MeAssemblyBlocks、MeResourceHatchBlock、MePatternAssemblyBlock及MeResourceHatchBlockEntity；主工程已有新MEResourceHatchBlock.class。Windows文件查找忽略大小写，JVM内部名称校验严格，因此日志出现wrong name。runClient只编译主工程并加载已安装addon，不会执行独立示例build.ps1；不是Mixin或旧类名配置。
- 使用run/visual-examples/build.ps1 -RefreshClasspath导出当前命名类路径并重编译，发现RunNetworkRender还引用已删除的RewardItemProtection。删除该失效保护判断，保留原生研究盘类型/数量、精确下载收据与后续数据/材料/来源断言；实际保护已归专用RewardItemEntity，不恢复全局保护类。随后21Java编译/打包/安装成功；新Jar SHA256为9e5328f67e2ffae269e1972ef407d6afcd9485b379fee55b28612f7be64f15d7，65class、383个PE常量池引用均在主输出严格同大小写存在，旧MeAssemblyExamples入口及旧Me类名/RewardItemProtection引用为0。
- 证据C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261113/stale-example-classpath/保留旧Jar/源码/文档/暂存、前后javap、artifact-check.json与本机IDEA MCP原始结果。MEResourceHatchBlock逐文件errorsOnly:false返回错误/警告/弱警告均0；两份示例Java均被IDE排除目录拒绝分析，各级数量不可得，不记全零。MCP指定构建返回成功/无问题，真实21Java编译和Jar静态检查通过；未启动Minecraft/服务端、修改IDE设置或推送。用户须重新启动复验，后续主API/类名改动先执行run/prepare-tests.ps1；本轮不增加镜像测试，按独立增量本地提交并保留其他工作区/暂存。

- 2026-11-13 构建器GUI底图配套修正：用户截图指出材料树背景与操作按钮背景不同，要求实际改Gui底图。右侧上部材料树保持原较深底色，使用原材料框底边在y145收口；下部y150..202独立按钮区以扫描器base原结构导出区的浅底色、2px原框角/边和阴影拼接，四按钮仍在y154/177、进度条上方。原384×228界面/384×256PNG尺寸不变，全部10797个像素差异限于x190..377/y145..202，其他像素差异0；未拉伸或复制导出图标/已有控件。
- 材料树HEIGHT从144对齐为136，沿该常量的裁剪、平移界限、鼠标/滚轮及tooltip范围同步调整，避免树内容进入两区域的框线/间距。仅一项Java布局常量及底图变化，构建器预检/ME/流体/外部业务逻辑保持2964ab1。BuilderStructureTree本机IDEA errorsOnly:false全级零；Gradle build -x test含Spotless、资源和JAR/reobf验证，MCP指定文件构建；此可逆布局修正不新增镜像测试、不重复业务全套。
- 证据C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261113/builder-gui-background/保存接手六文件/工作树/暂存、原扫描器底图片段坐标、限制区域像素校验、底图与四按钮源图合成、编译/IDEA及独立增量提交保护。合成图为源素材布局审查，不冒充真实GL；未启动Minecraft/服务端、附加JVM、操作桌面或推送，所有背景及当前暂存保持。旧“只清29像素/树144”的首版说明由本段及structure-tools.md当前说明替代。

- 2026-11-13 构建器扩展完成用户批准范围：右侧原面板进度条上方两行四按钮为“材料齐了才开工”“ME取料/合成”“全部能放才开工”“允许覆盖液体”，保存工具NBT且闲置时可改。384×228界面/384×256底图尺寸保持，树裁剪/平移/输入/tooltip高度同步144。结构导出三态图的边框/阴影复用，中段取无图标背景列；只清除新按钮旁旧坐标图标29像素，其他像素不变。源图合成只作布局证据，不冒充实际GL。
- 构建预检排除已放对目标和受阻/未加载/世界高度/权限位置，按当前明确规划、单格/全局选择和动态次数核对待建物品/流体。AEKey2LongMap+addTo汇总和分配，每键查询一次，数量溢出预检；流体每格1000mB、半桶不能支付整格。聊天报告准确材料/数量；允许缺料时本次只加入能完整支付的位置，途中缺料也跳过，阻挡开关关闭时受阻位置跳过。严格当前规划，不按库存自动换候选。普通/一层嵌套库存统一提取准入，可写流体handler才计入预算与付款；实际逐格库存+ME支付，失败/取消/异常退款，覆盖液体失败恢复原位置且不制造旧液体回收收益。
- ME复用AE2S1.1.1真实WirelessTerminalApi可用上下文、StorageHelper.poweredExtraction和PlayerSource，继承绑定/范围/网络/能量/权限。三档关闭/取料/取料+合成，可合成缺料通过TemporaryPseudoCraftingProvider及ContainerCraftConfirm原生批量确认；AE临时占位输出在CPU内部完成/回注真实输入，不复制工具。原确认页关闭PE容器，因此返回玩家inventoryContainer；用户等待CPU后重新开工，未加入自动恢复。不可合成缺料仍报告；退款回ME失败的剩余量给原生资源包。
- 投影对当前规划state增量检查全层，每tick最多2048，已放对格隐藏，完整匹配整轮后取消，未知/未加载/其他层缺块保留，空规划取消；30秒期限/手动切层保留。仅blockstate展示观察，不代替成型/NBT条件。流体优先识别IFluidBlock/Forge及原版水岩浆，图标用WrappedGenericStack，射线按流体格范围命中，非流体保持原生pick/collision；树/网格及样板输入每格1000mB，样板仍全层。BuilderConfig启动读config/prototype_eng/builder.cfg，interval1..1200、batch1..4096，默认1/8，完成格不占尝试量。
- 外部搭建新增StructureConstructionRegistry/RegistrationEvent，在两侧postInit结构解析后关联准确普通blockstate和已注册结构并冻结；重复/缺失ID校验，默认facing/NORTH_UP，可传完整朝向回调。ConstructionTarget贯穿绑定、GUI、材料/次数校验和运行任务，普通外部锚点无需PE控制器TE；ZenConstruction.register/registerBlock沿runtime阶段排队。Java/ZS使用、配置和用户复验入口写入structure-tools.md；Nova矩阵标明实施前基线及本轮已完成/明确不做项。
- 验证：新增14项/5 suites覆盖整格物品/1000mB预算、半桶及严格资源身份、库存+ME总预算、缺量/溢出、旧NBT默认和保存、隐藏片层缺块/未知/卸载、全覆盖/空投影取消、普通外部state登记/冻结/朝向及真实ZenScript SDK编译。完整工作树1996 tests/283 suites及只含HEAD+本轮增量的独立候选1994 tests/282 suites，失败/错误/跳过全0；完整build含Spotless/JAR/reobf通过。28Java与2语言逐文件本机IDEA errorsOnly:false错误/警告/弱警告全0，MCP指定23生产Java build成功。初轮编译两处遗留类型/局部变量重名已修；独立验证第一次漏包含生成Tags源码，补真实生成目录后全通过。Gradle常规incubator/deprecated提示保持。
- 证据C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261113/builder-expansion/含接手前文件/工作树/暂存patch、源图前后与最终按钮合成、29像素清单、Gradle/IDEA报告、独立源树/结果及增量提交保护。原两暂存项保持，工作中额外暂存的结构预览NOTICE删除也按当前index完整保留；不将任何背景重排/注释/暂存带入本轮。未启动Minecraft/服务端/Bootstrap/FML、附加JVM、操作桌面或推送；真实GUI/World/ME/保护回调及流体样板需用户重启复验。

- 2026-11-13 自动构建器Nova对照：按用户要求只读审查F:/clone/NovaEngineering-Core的ItemMachineAssemblyTool→MachineAssemblyHandler→NEWMachineAssemblyManager/AssemblyBlockArray，及AutoCraftingQueue/ContainerNEWCraftConfirm、自动层投影、RegistryAssembly和服务器配置，与PE当前StructureBuildTasks/BuilderState/GUI/ProjectionInteractions逐条核对。Nova基线80582307f7c53846c2c1fa37b605c754198ffb0d，引用的构建器文件无本地修改；PE基线774083e，接手前构建器重排/格式背景保留。
- 结论：8组核心差距为ME物品/流体取料、缺料AE合成确认队列、开工前缺料报告/齐料门槛、按库存自动候选且保留已有合法替代块、障碍处理可选策略、按完成情况自动层推进/结束、服务器构建节拍/数量配置、无需MachineControllerHost的普通外部方块结构适配；DE5档案仅次要便利功能。PE GUI当前是全量BOM，没有减库存/已有安装块；失败目标无限重试也没有准确缺料原因列表。另核对整组建造高度预检Nova有、PE仅int溢出保护且越界放置回到重试。
- 保留边界：PE已有更细occurrence次数、材料/单格选择、贴图投影/手动循环、物品/流体付款、普通优先、嵌套库存、拆卸/工具/流体回收、暂停恢复与Forge事件路径。Nova IgnoreFluids只允许替换已有液体；AutoAECrafting打开用户确认，不等于无确认自动全部提交/恢复搭建。双方本工具不写新TE NBT、不持久完整运行任务；MMCE另一个MachineAssembly的NBT能力不能算到Nova工具。PE用户指定30秒投影及绑定/GUI按钮开工不是缺功能，不擅自改回Nova。
- 完整矩阵/逐项准确源码行及优先建议已记docs/builder-nova-audit.md，并同步structure-tools.md和INDEX。证据C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261113/builder-nova-audit/含接手前文档、11入口源码快照/SHA256及精确提交保护。仅文档审查，不改生产Java/Nova源码，不新增镜像测试，不运行编译/IDE代码检查或游戏/Bootstrap/FML；不以历史通过证明本次缺口。阶段文档精确本地提交、不推送，其他对话文档背景及原暂存保留；下一步按用户确认范围实施。

- 2026-11-12 创造物品栏缺入口反馈：用户表示所有物品/方块均找不到。审查HatchBlocks/DecorativeBlocks/MEAssemblyBlocks/ParallelControllerBlocks/MachineControllerBlocks/OrientationToolItems/StructureToolItems的实际Forge Register<Block/Item>事件，注册已经存在；当前6类构造入口把方块放原版REDSTONE、工具放TOOLS，没有PE独立CreativeTabs，属于创造展示入口遗漏，不需要重复注册方块/物品。旧PM的PMCreativeTabs亦有独立页，迁移时漏接此功能。
- 新增PrototypeCreativeTab.INSTANCE，页签名称通过CreativeTabText的LocalizationEnum及itemGroup.prototype_eng语言项本地化为原型工程/Prototype Engineering；createIcon仅在实际显示时从Item.REGISTRY取orientation_tool，不在静态初始化触发工具/方块注册循环。HatchBlock、DecorativeBlock、MachineControllerBlock、ParallelControllerBlock、StructureToolItem、ControllerOrientationTool共6类构造入口统一新页，覆盖60普通仓室＋4ME＋15装饰＋5并行共84内置方块、3工具及Java/CT动态控制器/扩展组件。
- 原生枚举核验：实际Cleanroom映射ItemBlock.getCreativeTab委托block.getCreativeTab；Item.getCreativeTabs/isInCreativeTab含SEARCH规则，AEBaseBlockItem.getSubItems只在所属页调用block.getSubBlocks，AEBaseItem.getSubItems同样走所属页。无需二次注册Item或手工枚举/复制清单，普通创造页、创造搜索和外部原生消费者沿原路径读取；保留addon通过原公开setCreativeTab定制能力。审查中临时显式Item.setCreativeTab已撤回，最终PrototypeBlockItem工作字节与接手前一致。
- 验证：8个修改/新增Java及2语言逐文件本机IDEA errorsOnly:false错误/警告/弱警告全0，MCP指定文件build成功；compileJava/processResources和定向Spotless通过。初版误用旧映射getTranslatedTabLabel遇IDE/编译报错，已按实际Cleanroom CreativeTabs.getTranslationKey修正并重新构建，失败与成功日志保留。属于可静态核验的注册/赋值和原生枚举，未添加镜像测试，未启动Minecraft/Bootstrap/FML验证初始化。
- 证据C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/creative-tab/含接手前文件/工作树与暂存patch、PM复用依据、实际MC/AE枚举字节码、新页和6构造consumer字节码、本机IDEA及Gradle、精确提交保护。本轮只本地提交创造页/归属/本地化和文档，其他对话格式/Javadoc及原暂存保持；未推送、未启动游戏/附加JVM。下一步用户完整重启后翻到原型工程页，复验仓室各十阶、四ME、装饰、并行、工具及run控制器，并用创造搜索核对；构建不冒充真实客户端标签页/搜索验收。

- 2026-11-12 隔离组选择器与run跨配方示例反馈：用户明确ME点击后既不关闭也不变，本次查到精确丢事件链：AE2S 1.1.1实际`AppEngClient$1`对所有`GuiScreenEvent.MouseInputEvent.Pre`调用`handleAeMouseWheelInput`，只要true就取消整个事件；PE的ME资源GUI及样板GUI在读取`Mouse.getEventDWheel()`/delta==0之前因colorSelector.expanded返回true，所有点击/释放被取消。两处均把展开判断移到真实非零滚轮之后，保留palette对滚轮的阻挡，恢复AE原生mouseDown/mouseUp链。
- 绘制与像素：palette经WidgetContainer.drawTextFields在槽位之后绘制，但原depth仍保留槽物品深度，透明纹理又能受状态影响。本轮ResourceColorSelector在普通按钮及展开面板局部关闭depth test/write和lighting，finally恢复原depth/mask/lighting、blend开关及RGB/alpha函数，继续原source alpha混合；不清除全屏depth、不加全局渲染Mixin。普通色块原(3,3)8×8没有覆盖真实中心，改(2,2)9×9、三条3px无色条纹，hover/pressed继续下移1/2px；ME原(4,4)9×9固定。实际states原空框与IO外沿/阴影在中心外逐像素相等（三态均差异0），无需修改任何PNG。像素预览仅为源图合成，不冒充真实GL。
- 本地化按用户“隔离组：红”定义：中英ColorChannel分别为隔离组/Isolation group；新增IsolationGroupText统一17个名字，中文红/黑/浅蓝等不带“色”，无色明确“无色”，不再沿AE福鲁伊克斯当作仓室染色提示。服务器保存/资源组身份及枚举序号未改。
- run `boundary_cross_controller`核对：BoundaryExamples SCENARIOS.lanes=4，机型PROCESS_PARALLELISM/MAX_CONCURRENT_PROCESSES均4；`concurrent(true)`的cross_1..4每条显式RecipeParallelismSelection.fixed(1)，同时线程上限1；cross_repeat_limit2亦fixed(1)，线程上限2。用户观察到单条1并行符合示例配置，不能据此判定调度bug；本轮保留示例用途和限制，README补准确说明。共享并行不足/FE/TICK合批条件依然可能限制整批收集，不声称一批必有4条。
- 验证：HatchToolbarInteractionTest共4项，失败/错误/跳过0；新增真实AE WidgetContainer分发覆盖两样式全部16颜色＋无色、matching release只一次及外部关闭。5修改/新增Java逐文件本机IDEA errorsOnly:false错误/警告/弱警告全0，MCP指定文件构建成功；Gradle实际compileJava/compileTestJava/test成功，新增Java最初LF不符Spotless已只修该文件CRLF并重跑定向Spotless成功。不启动游戏、Bootstrap/FML/GL或附加JVM。
- 证据C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/isolation-palette/含接手前文件/全树与暂存patch、实际AE鼠标取消/GUI/WidgetContainer字节码、源图三态中心/外沿像素证明、IDEA/Gradle/XML、示例源码和精确提交保护。只本地提交本轮控件/17本地化/行为回归及文档；其他对话重排/Javadoc及原暂存保持，未推送。用户需完整重启复验普通/ME资源仓和样板总成16色及无色选择、按下/悬停和物品遮挡；原生GL结果仍待用户。

- 2026-11-12 CPU退出重进样板发放修复：`MEPatternAssemblyBlockEntity.entry(IPatternDetails)`原来仅以`entry.details == details`找槽；总成`rebuildPatterns`和AE CPU的`ExecutingCraftingJob`存档构造器各自调用`PatternDetailsHelper.decodePattern`，恢复后定义相同但Java实例不同，导致`canMergePatternPush=false`，普通路径`pushPattern=false`；材料被AE回注CPU，任务无法继续。多个总成提供同一定义或样板缓存重建也会触发同类拒绝。
- 归属核验：直接对项目固定依赖AE2S v1.1.1 dev JAR做javap，SHA256=`6d2e4b70074daefcf250be3646101e3f48f48109f556ed4ba033e74851c5e8b8`；确认任务恢复独立decode、原生`PatternProviderLogic.pushPattern`使用`patterns.contains`，`AEProcessingPattern.equals`比较完整AEItemKey定义，网络索引按内容相等查找提供者。本次问题属于PE实例匹配实现，不需要改AE或CPU账本。
- 修复范围：保留第一遍原实例匹配，维护已有重复样板的准确槽位；未命中时按完整`getDefinition().equals(...)`寻找当前有效槽。定义含原物品/meta/NBT（输入、输出、数量、配方类型UID），不会仅凭相同输入接收不同样板。`canMergePatternPush`、`getMaxPatternPushMultiplier`、`pushPattern`共用入口；读档重建后恢复正常识别，原完整key/long批次、溢出/事务预检不变。
- 验证：既有MEPatternAssemblyStorageTest共8项，失败/错误/跳过0，包含隔离槽保存恢复、实际配方来源与五模式/锁恢复/事务拒绝；compileJava、定向spotlessJavaCheck成功；修改Java逐文件本机IDEA errorsOnly:false错误/警告/弱警告均0，MCP指定文件build成功。匹配条件可由源码及实际AE字节码核定，未新增镜像断言或Bootstrap/FML测试。最初Gradle参数被PowerShell拆分为`.java`任务，已保留失败日志并用完整参数引号重跑成功。
- 证据`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/pattern-cpu-reload/`含接手前源码/全树及暂存patch、实际AE三类字节码、IDEA结果、Gradle日志和测试XML。未启动Minecraft客户端/服务端、Bootstrap/FML或附加JVM，未推送；只精确本地提交本轮两行修复和说明，其他对话重排/Javadoc、文档背景及原暂存保留。下一步用户在仍有待发放加工的CPU运行时退出重进，确认总成继续收料并完成任务；此前已发放且机器尚在加工的部分仍须正常等待输出，不以离线检查替代整局运行复验。

- 2026-11-12 仓室机械壳基底连接：用户追加仓室与机械外壳/彼此均不连接。原壳3mcmeta的connect_to只含本体，仓室用带图案的独立16px复合面且无CTM。新增prototype_eng:casing与HatchCasingModels，64模型/123基底sprite接入，共384个base面，324叠加面排除；仅实际使用该type的壳/HatchBlock同渲染face互连，非组保留原connect_to，不新增parallel自连。原生CTM邻接/遮挡/内角保持，原图、模型和图标/等级ring不变。123张派生sheet按native 256邻域/1024象限唯一映射保留细节；125952像素及187项输入哈希双重独立核对，8×before/after/壳仓混排确认共享边真实改动、细节改动0。作者原复合底纹差异保留，没有阈值猜测抠图。
- CTM缓存与可选边界：最初每邻域同步查找及同LOWEST预扫描方案已撤去。当前native CTM自身两个bake handler也是LOWEST，故事件只切换epoch；首次实际渲染读完整模型、仅从裸parent quad/sprite识别6面，再经CHM每state/reload缓存，无邻接热路径全局锁或递归context。native world/preview使用canonical clean state，未引入无需求的wrapper处理。实际移除所有CTM JAR后subscriber类加载、getMethods/getDeclaredMethods/forced lookup通过；无外部CTM方法签名。正式3测试覆盖64模型×3朝向、6面/2层双向/内角遮挡、负类/face和reload竞争，不启动游戏/FML/GL。
- 颜色按钮再修正：用户新4图指出小框浮空、底部纯白。逐像素确认states的空框与原自动IO外沿相同，问题不是取错frame。HATCH框面normal/hover/held下移0/1/2px而色块曾固定，现跟随；ME内嵌9×9仍固定。纯白条对应source第13列RGBA(255,255,255,0)，混合未启用使透明RGB显露；颜色控件按原AE2Button启用局部alpha blend，Gui.drawRect后恢复白色和混合，不改通用GuiAtlas/自动IO/任何PNG。展开面板hover做绝对到GUI坐标转换。两样式及release行为保留，四态/透明对照为源像素合成，不冒充实机GL。仅ResourceColorSelector变化，MCP全级零；证据color-button-press/。
- 六玻璃光照：此前已非opaque、lightOpacity=0，但AE isFullSize=true使isFullCube=true、GLASS.blocksMovement=true进isBlockNormalCube，原生AO取0.2，且mod未获vanilla注册末尾neighborBrightness初始化。仅glass分支追加AE setFullSize()（设false）及useNeighborBrightness=true，AO与邻居采样对齐原生玻璃，保留FULL_BLOCK_AABB碰撞和原透明层。实际构造baseline遇SoundEvents Bootstrap guard立即停止，未反射/Unsafe伪造或启动Bootstrap；保存失败事实并以原生source/字节码、javac和MCP全级零核对两属性，未加镜像常量测试；证据decorative-glass-light/。
- 本轮统一验证：7项专项/3 suites、完整gradlew build含Spotless的1981 tests/278 suites失败/错误/跳过0。按钮/装饰2Java本机IDEA errorsOnly:false错误/警告/弱警告0；CTM3Java因IDE未导入新增compileOnly分别9/18/46错误，另type1警告1弱警告、test2弱警告为缺失super类型级联，如实保留，实际-Xlint:unchecked javac干净、Gradle编译及native行为测试通过。未操作IDE设置或桌面。生产/测试只规范3个新Java行尾符合既有Spotless。
- 精确候选验证：以颜色样式提交99ed5fb独立导出，仅加入本轮259路径；GUI去除背景Javadoc和swatch方法移动，玻璃只向HEAD插入两属性，保留其他对话格式。独立完整build含Spotless实际执行12任务、1979 tests/277 suites失败/错误/跳过0（比工作树少用户暂存JEI测试2项）。最终MCP定向build成功problems空；两套JAR均含新type/class及123派生图，126元数据一致，187原始输入哈希全同。首次准备因玻璃else格式上下文冲突停止，但shell误继续构建原HEAD，candidate-base-warmup.log明确排除验证；解决为精确两行插入后完整候选重新编译/测试成功，保留全过程，不把基线构建当本轮通过。
- 证据`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/hatch-casing-ctm/`含owned前后、源码/字节码、独立审核、native/noCTM探针、派生像素/同尺度8×对照、统一构建/XML/MCP、精确候选和提交保护；相关按钮/玻璃证据为上述同级目录。原生atlas与实际GL仍需用户客户端复验，不把纯Java或合成图当实机结果；本轮未启动Minecraft/FML/GL、附加JVM或推送，其他对话Javadoc/依赖注释与原暂存保留。

- 2026-11-12 颜色按钮样式拆分：上一轮共享小框使ME样板按钮未覆盖原17×18纹理，用户截图指出边框残留。ResourceColorSelector新增显式Style.HATCH/ME：普通仓14×14、8px色块、默认(4,13)；ME17×18、9px色块、默认(1,13)，样板显式(1,43)。绘制分别调用states空框与io_mode空框；折叠/展开边界和下方无色选项跟随样式，原release/取消/颜色逻辑共用。没有修改任何PNG或自动IO按钮。现有HatchToolbarInteractionTest的颜色手势遍历两样式，3项全部通过，Spotless通过；5正式Java及1测试Java本机IDEA errorsOnly:false错误/警告/弱警告均0。证据C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/color-selector-styles/含截图、接手前文件、实际源图切片合成预览和检查。未启动游戏、未推送；当前追加的机械外壳基底连接需求继续独立处理。

- 2026-11-12 GUI二次纠正与分层渲染：用户明确仅改仓组颜色和附近背景，上轮擅自换自动IO图、17×18框及LED已撤回；自动IO恢复states.png原14×14、(4,13)/(4,31)与原状态，保留matching release。颜色独立14×14空框，20张材料背景延伸挂耳，仅[0,49,21,71)变化，y<48自动IO像素全同。首版白名单右界20遗漏x20旧主边，用户截图后再次由GUI子代理逐张修复；before2完整保留，20图4×接缝对照确认孤立竖线消失且底角/主边连续。
- ME滑块二次纠正：前版x178越出实际内轨，接口下轨y99多1；现内轨x175，单仓y25/高70，接口y25与98/高67。GuiMEResourceHatch共享普通HatchScrollbar，30px滚轮/180–360ms平滑、按轨即定位及拖动一致；按68/72px真实viewport而非截整行计算max，窗口overscan配合first全局行减pixelScroll绘制。原生AE disabled直接用源sprite；样板3张7×12启用图裁自原slot像素，移除无消费者自造hatch_scrollbars图集。
- 分层发暗根因：用户进一步确认仅特定覆盖层暗、底壳正常。73模型/160元素/912 native FaceBakery quad（330 nonDiffuse）顶点白色、六面法线单位轴，翻转shade不改vertexData。CTM extra.light=15在无Optifine时将ITEM转含UV1的BLOCK，无NORMAL；真实LightUtil探针证实BLOCK→ITEM normal=0x0、color=0xffffffff，基底ITEM保留0x00810000。HEI快路径忽略shade/UV1逐层处理，原生Forge.renderLitItem会处理，不能用全模型light0/1污染替代该原因。新增PrototypeBlockItem继承AEBaseBlockItem并实现公开ISlowRenderItem，本库仓室/装饰/机械与并行Item注册统一native path；Optional.Interface无JEI剥空marker，公共构造不含客户端类型。不改原几何/纹理/shade，不加全局渲染Mixin。
- 本轮验证：9项真实按钮release/滑块拖动与像素边界通过，完整gradlew build含Spotless及1978 tests/277 suites失败/错误/跳过0，14个修改Java逐文件本机IDEA errorsOnly:false错误/警告/弱警告全0，MCP指定文件构建成功problems空。首轮只因新增PrototypeBlockItem的LF/CRLF被Spotless拒绝，已仅修该新文件后通过，失败日志保留。最终20图接缝为像素修复，未重复无关测试。无现存Minecraft进程，Arthas技能只用于确认PID/主类，未附加GradleDaemon或启动游戏；CTM Quad本身依赖atlas未直接调用，按实际字节码及native LightUtil验证，不将离线图当GL实机结果。
- 精确候选验证：以2f1ed96导出独立工程，仅加入本轮43路径（含1删除），Java按接手前基线三方合并，2处冲突仅保留颜色swatch尺寸变化和Item父类，未夹带全仓Javadoc/方法移动。独立完整build含Spotless的1976 tests/276 suites失败/错误/跳过0，15任务实际执行；与完整工作树差2项为排除用户暂存JEI测试。最终20图接缝同时纳入候选，不以修前资源验证替代最终内容。
- 证据`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/gui-model-correction/`含用户四图/运行2f1ed96日志，GUI两轮before与白名单/20图接缝，模型/source/HEI/Forge字节码及native探针、IDEA/Gradle/XML、隔离候选与提交保护。此前库存反向/间歇现象缺对应层运行证据，最终原生GL仍由用户完整重启复验，不能据marker或离线检查宣称全部画面已解决。仅本地精确提交；全仓Javadoc等背景、用户JEI测试暂存/NOTICE删除及Lumenized运行依赖注释独立保留，不推送。

- 2026-11-12 GUI/模型十图反馈：用户明确授权拆任务，三个子代理分别处理样板操作、GUI控件和模型/CTM，主线程处理光照、语言、合并及统一构建。催化剂回弹根因是自定义click后继承mouseReleased重复投递，现matching release仅发送一次；普通AEItemKey直接取真实ItemStack，左一组/右半量限一组，Shift进背包，非物品用容器，不自动生成资源包。乘除无效/溢出/不能整除的样板保持原槽，继续其他槽；有变化才更新版本。工具按钮matching release、旧模式sprite保持到释放、模式左循环/右AE GridSelectionPopup，服务器严格验证直接选择模式。标题框内居中、语言显式换行与限宽、容器提示复用AE原生图标链。
- UI统一PM17×18工具条框和独立启用LED，修右键pressed残留及颜色面板被底层槽抢事件；资源scrollbar12×15、样板7×12。hatch_scrollbars图集15片交互图保留PM像素，5片disabled为单独灰色无握柄，不再借用pressed列。光照核对真实AEKey.ItemKeyRenderHandler finally关闭单独light0/1/color-material；普通仓/ME/样板slot出口复用AE native restore，JEI及自有图标/结构预览按局部作用域捕获并恢复灯、材质/normal/shade，避免仅开GL_LIGHTING却留下关闭光源。未增加全局Minecraft/RenderItem拦截。
- CTM根因：源元数据含失效proxy/namespace，当前依赖不认识optifine_full_3tile；部分32px四分连接图误作基础面。新增本模块FullCtmTextureType，复用真实TextureContextCTM邻接/遮挡，47种状态从原始三图映射，30面各自16px基础+3source sheet，恢复前轮误判删除的90sheet，全部源图字节核对；库存/disableCTM使用独立基础面。并行五阶及外部默认6类使用机械ControllerOrientation.placement、full及24向状态，水平spin复用ControllerRotatedModel；原ME/并行elements/UV/display核对沿作者，不造新几何。另递归核对两源目录及ZIP中的全部JSON/BBModel，15种装饰方块有源模型的geometry/UV/display保持等效，其余只有纹理/CTM，未发现被当前模型替换的薄片或盖板几何；证据decorative-model-matrix.json及decorative-model-source-search.json。新增CTM同坐标modCompileOnly，保留用户原Lumenized运行依赖注释和其他依赖背景。
- 验证：34项专项/6 suites全零；完整gradlew build含Spotless与1976 tests/277 suites失败/错误/跳过0。新增3项真实按钮/颜色release与native CTMLogic+Submap+源PNG的256邻域/47图块验证；不以镜像常量测试代替实际交互。首次尝试Quad rebake触发其静态读取Minecraft atlas的NPE，未反射造游戏，改验证生产实际选择的native Submap/源像素；真实Quad/GL仍待客户端。20个本轮Java的本机MCP errorsOnly:false错误/警告/弱警告均0；新FullCtmTextureType及测试的IDEA模型未导入新CTM compileOnly而报API解析错误，不能记作零，实际Gradle编译和测试通过。早期UI写入中widget overload和新增文件行尾Spotless问题已修，保留失败日志。
- 精确候选验证：将任务开始后HEAD导出到独立目录，按接手前基线三方合并本轮功能（四处上下文冲突逐项复核，只保留新增import/按钮声明/单次release分支，非本轮Javadoc/格式/依赖注释不纳入）。仅HEAD加本轮187路径候选的完整build含Spotless实际执行15任务通过，1974 tests/276 suites失败/错误/跳过0，排除用户暂存JEI测试的2项；没有借工作区并行修改掩盖提交缺项。最终本机MCP定向构建成功problems空；20既有API已同步的Java全级零，2新CTM静态检查的依赖模型限制如上保留。JAR包含自定义CTM类、90source sheet及独立disabled滚动图集，语言无重复键。
- 证据`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/gui-model-feedback/`含三子任务原始来源/逐图映射/像素清单/精确增量/IDEA结果，以及主线程统一日志/测试XML/光照依据/候选隔离和提交保护。当前工作树有全仓Javadoc等并行变化，只提交本轮功能增量；原暂存JEI测试、NOTICE删除、语言/依赖及其他背景独立保留。不启动Minecraft/FML、不推送；用户需完整重启，使用ctm_gallery观察各面/转角、六朝向并行控制器、背包/JEI前后槽光照、催化剂不回弹和原生选择器。

- 2026-11-12 其余12个Mixin按实际消费者复核：移除MinecraftPreviewGuiMixin全部displayGuiScreen/EventBus/onGuiClosed/runTick/runTickMouse接管，移除GuiScreenPreviewMixin初始化事件改写及向全部GuiScreen添加tooltip接口。删除PreviewScreenGuard、全局retired/blocked及其20项模拟原生调用顺序测试；导航保留4项Back释放和客户端队列行为。PreviewScreenTransitions只负责自身AE switchToScreen/returnFromSubScreen、原生displayGuiScreen及槽位恢复，不阻断其它GUI输入或改写事件派发结果。
- 原生tooltip桥由GuiStructurePreview和GuiBuilderInstrument直接实现；外部宿主使用Forge公开GuiUtils和原生getItemToolTip，保留物品字体/稀有度及事件。拖动回调同步改用原始int坐标接口。GuiContainerPreviewMixin的原窗口指针及进入子页时光标保留属于实际调用需要：当前依赖GuiContainer.initGui会写openContainer，Container.onContainerClosed会丢弃/清空光标，因此只保留本次预览的这两个窄入口及原生drawSlot桥。NBT、ZS动态成员、模型包围盒/距离/提交、资源包来源、HEI注册/鼠标优先级、标记CTM纹理均有真实消费者，逐项理由见docs/mixins.md，未为减少计数裁减功能。
- 最终2通用+8客户端共10项Mixin，独立JAR/reobf无删除的两个GUI Mixin及PreviewScreenGuard class。隔离源码完整1970 tests/274 suites失败/错误/跳过0，Spotless通过；7个修改Java与其余9个Mixin逐文件本机IDEA errorsOnly:false错误/警告/弱警告均0，MCP指定文件构建成功。验证首次遇到IDE占用intermediateToNamed.zip，后续复用已生成的同版本Cleanroom产物（-x createMinecraftArtifacts），没有修改IDE设置或启动游戏。日志/XML/源码/诊断/产物审查见C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/remaining-mixin-audit/。真实GUI返回和HEI/GL仍需客户端复验，只本地提交，不推送，原暂存和并行格式改动独立保留。

- 2026-11-12 按用户反馈撤除奖励/下载全局保护：移除NetHandlerPlayServer、Container、InventoryPlayer、EntityPlayer、EntityPlayerMP、EntityLivingBase、ItemStack、ArmorProperties、EnchantmentThorns、EntityItem、TileEntityHopper共11个Mixin及配置条目；删除RewardInteractionEvents、RewardPlayerActions、RewardPlayerInventory、DownloadPlayerInventory和RewardItemProtection。普通玩家交互、背包tick、主动使用、经验拾取、耐久、消失诅咒、死亡掉落、重生及漏斗不再检查交付标签。标签常量移至ItemDeliveryTemplates，仅服务于奖励自身的片段识别。
- 发放器改为直接创建RewardItemEntity，按Forge实体注册和原生RenderEntityItem注册客户端显示。该实体确认前独立持有物品并保存DeliveryPending，普通服务器物品查询返回空，漏斗空堆栈移除由该实体自身拒绝；确认后恢复普通EntityItem行为，不改写全局实体或漏斗。奖励恢复记录合并移至ServerResearch登录回调，不注入玩家NBT读取，也不在每次创建发放器时重复执行。未确认结果保留本次领取记录，不冻结玩家。下载已提交材料以COMMITTED记录恢复，不要求玩家继续维持旧after库存，避免用全局锁维持历史镜像。
- 撤除两个只验证旧光标存档的测试，其余实际NBT/RegionFile验证改为专用奖励实体ID和DeliveryPending。隔离源码完整1990 tests/274 suites失败/错误/跳过0，Spotless通过；18个保留/新增Java本机IDEA errorsOnly:false全级零，MCP指定文件build成功。独立JAR/reobf检查2通用+10客户端Mixin，旧11个Mixin class均不存在，奖励实体/注册/恢复类存在。证据C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/reward-local-delivery/。没有启动Minecraft，真实实体跟踪/拾取/漏斗及重载仍待实机；本轮不添加模拟游戏的镜像测试。仅本地提交，保留其它对话在ServerResearch、ClientProxy等同文件的改动和原暂存。用户补充要求的其它Mixin审查继续进行。

- 2026-11-12 JEI重复皮肤入口移除：用户明确不要弃用或效果重复的包装，直接删除`JeiVisuals.Fluid`尺寸枚举及`FluidSkin`记录，取消上一轮保留的转发兼容层。通用`JeiSlot`/AEKey皮肤保持原有实现，不新增替代别名。正式源码、测试、示例Java和ZS全仓检索均无旧入口引用；当前JEI说明已删除保留兼容层的承诺。工作区已有全仓Javadoc/格式等并行修改，本轮按独立声明删除精确提交，保留这些背景内容。
- 验证：`gradlew.bat build -x test --console=plain`含Spotless、正式Java编译及资源/JAR/reobf通过；本机IDEA MCP对JeiVisuals逐文件errorsOnly:false错误/警告/弱警告0，指定文件MCP build成功且problems空。生产JAR和build/classes/java/main、build/resources/main均没有JeiVisuals$Fluid或JeiVisuals$FluidSkin旧class。本轮只删除无消费者声明，没有新增或执行测试。证据`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/remove-fluid-skin-api/`含构建/MCP、源码与产物清查、删除前基线及精确提交保护；不启动游戏、不推送，原暂存及其他并行工作保持。

- 2026-11-12 未使用纹理清理：审查全部740张正式PNG，以正式/示例Java和ZS、模型/方块状态JSON、纹理mcmeta及当前有限动态路径为依据，确认305张无消费者后备份并删除，剩435张。JEI删129张：fluid_module与gas_module各34、未被公开Energy枚举声明的旧尺寸40、connector_arrow_module15和未使用plaid覆盖6；仍支持的Energy/Plaid/Module全部枚举外观均保留，不能只按默认页当前选择判断。JEI剩62张。其它删除：CTM目录无模型/元数据引用的导出备用图100、旧GUI与不用状态69、旧pure_rounded_glass目录6和无模型引用的wrench_e1，共减少1,869,534字节源PNG；没有删除已引用的注册方块基础面/CTM/Bloom或动态GUI状态。
- 资源槽使用AUTOMATIC通用AEKey皮肤；上一轮曾留下的Fluid/FluidSkin转发入口已按用户后续要求删除。未改配方材料身份、AEKey渲染/数量/tooltip/JEI交互或能源外观。直接路径与各GUI动态状态、JEI公开枚举的保留清单均逐项检查存在；完整build含Spotless通过，1994 tests/275 suites失败、错误、跳过0；修改Java本机IDEA MCP errorsOnly:false错误/警告/弱警告0，指定文件MCP build成功。没有为静态资源清理增加镜像测试。
- 打包核验305项在生产JAR、build/resources/main和build/classes/java/main均不再存在，源码PNG剩435、JEI62；确认没有孤立mcmeta或新增模型/元数据缺图。源文件、逐项删除原因/哈希、公开动态路径保留清单、测试XML/构建/MCP及精确提交保护存于`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/unused-textures/`。删除的文件包含前轮按来源修复但从未有正式消费者的mix备用图等，当前依据以此轮清理为准。只本地提交，不推送、不开子代理、不启动Minecraft/FML；用户原暂存JEI测试与NOTICE删除及其他线程工作保留，原生客户端渲染仍需用户复验。

- 2026-11-12 原始类型回调：`StructurePreviewPanel`单格/整类材料选择及`BuilderStructureTree`分段回调的字段和监听器参数改为fastutil `ObjectIntBiConsumer<T>`，JEI文本宽度改由`TextWrapper.apply(Text,int)`接收；不保留BiConsumer/BiFunction装箱重载。`StructureSnapshotTest`仅面积查询的Supplier改成`BooleanSupplier`，没有新增测试。编译器AST检查1078个main/test Java，去重后仅剩`StructureWork`字段和便捷构造器的`Supplier<Boolean>`；同一action对象由`PlannedTaskExecutor.Job<Boolean>`直接执行，使用Boolean单例，结果和异常沿原`Result<Boolean>`传递，保留以避免为每个泛型任务创建适配回调。嵌套Result属于任务结果对象，纯对象函数接口保留。
- 验证：原有`RecipeInformationLayoutTest`、`JeiRecipeIntegrationTest`、`RecipeJeiGenerationTest`、`PreviewScreenNavigationTest`、`StructureSnapshotTest`共50项/5 suites，失败/错误/跳过0；定向Spotless通过。3个修改生产Java、2个直接调用方及1个测试Java逐文件本机IDEA `errorsOnly:false`错误/警告/弱警告均0，MCP指定文件build成功。字节码6处选择回调指令为`ObjectIntBiConsumer.accept(Object,int)`，换行指令为`TextWrapper.apply(Text,int)`，这些调用不经过Integer装箱桥。证据`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/primitive-callbacks/`。隔离候选排除原有`BuilderStructureTree`导入整理和Row可见性改动；只本地提交本轮变化，其他对话和原暂存独立保留，未开子代理/启动游戏/推送。

- 2026-11-12 结构预览子界面保留泛型：原GuiStructurePreview同时接受独立与任意父容器，却固定继承AEBaseGui<AEBaseContainer>。现改为GuiStructurePreview<C extends AEBaseContainer> extends AEBaseGui<C>，父构造器要求AEBaseGui<C>，公开open方法保留C；独立standalone工厂返回GuiStructurePreview<ContainerStructurePreview>，私有构造器参数为C。Session和Mixin的观察引用使用GuiStructurePreview<?>，全部创建点用类型推断，没有原始类型、强转或unchecked压制。子页继续沿AE原生switchToScreen/returnFromSubScreen及原Session事件保护工作。
- 对比AE2的GuiKeyTypeSelection<C>泛型子页实现，未按宽泛父容器类型复制。4个修改Java逐文件本机IDEA errorsOnly:false错误/警告/弱警告均0，MCP指定文件build成功；隔离HEAD源码加本轮4文件编译及现有PreviewScreenNavigationTest共24项通过，失败/错误/跳过0，定向Spotless通过。首轮隔离构建遗漏生成Tags源码目录导致编译失败，已仅修正外部验证脚本并复跑成功，未为检查修改项目构建文件或添加镜像测试。真实GL/HEI与父页返回仍待用户客户端复验。证据C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/preview-subscreen-types/。只本地提交本轮源码和文档段落，不推送；其他对话的共享文档修改及暂存单独保留。

- 2026-11-12 ME仓室GUI纹理返工：按用户截图纠正上一版擦除框跨不同画布尺寸套用的问题。先将全部10张新增GUI源图覆盖恢复，再逐图移除：`gui_item_bus`/`gui_item_io_bus`旧x=0挂耳及右侧升级栏、`gui_mix_bus`/`gui_mix_io_bus`各自x=0空按钮轮廓和右侧升级栏、样板图右侧升级栏。资源图左边框按原邻接像素补齐；资源/mix/样板的各自坐标明确记录在纹理修图清单，退回/模式/颜色按钮、背包/滚动槽、主框线与底部slot sprite均保留。5张通用slot、样板slot、io_mode和palette atlas直接从原图复制，像素没有修改；共享工作区后续重编码不影响RGBA核对结论，不承诺最终PNG字节与原图相同。
- 用户点名item命名的ME总成图片已改名为`gui_bus/gui_resource_bus.png`与`gui_bus/gui_resource_io_bus.png`，`GuiMEResourceHatch`已引用通用命名。5张背景按像素白名单逐像素断言擦除外与原图一致；mix/样板主区完全一致；逐张放大前后图证明边框完整且没有半列升级残迹。Java `GuiMEResourceHatch`本机IDEA MCP `errorsOnly:false`无错误/警告/弱警告，MCP指定文件构建成功。完整Gradle `build -x test`含Spotless、资源/JAR/reobf及check通过；本轮纯像素、资源名称和静态引用修复，没有增加镜像测试。证据与源纹理、基线、像素清单、修图程序、对比图和构建日志位于`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/gui-artwork-repair/`。
- 打包再次验证10张图与源码及build/resources/main显示像素一致，构建仅清理全透明像素RGB，旧item资源名在源目录和JAR中均无残留。共享工作区中途修改结构预览时，MCP重查曾报其`StructurePreviewPanel.java`中GuiScreen赋值给GuiContainer的类型错误；保留失败证据，没有代改这部分进行中的工作。其负责线程后续修复后，最终本机MCP指定GUI文件构建恢复成功且problems空，早先Gradle通过证据及纹理/打包核对也仍有效。
- 仍需用户完整重启核对运行时截图和纹理引用；没有启动游戏或推送。初始182份工作区修改中9份是本轮用户要求返工的GUI，目标外173份文件按哈希保护；原暂存JEI测试与随后其它对话新增的暂存变动均保留。本轮只纳入GUI纹理、直接引用、规范和状态记录。

- 2026-11-12 控制器物品库存：MachineType提供固定controllerInventorySlots(int)默认0及ToIntFunction<MachineInstance>动态返回，动态优先，无函数/未装配/已注销时使用固定值；0..16明确校验。默认4×4由真实原生AppEngSlot连接持久化ControllerInventory，开放格行优先，关闭格白色覆盖且拒绝点击/快速移动/拖动/收集；关闭保留物品，完整槽位随TE保存并参与AE正常附加掉落。库存按需分配数组，getStackInSlot及forEachAvailable/forEachStored不复制集合，ItemStack借用遵守服务端owner读取。MachineControllerHost和MachineLifecycleHost接外部宿主，MachineInstance可取得控制器库存，未绑定返回空。移除旧page/PlayerSlot临时门及占位说明，不新增空扩展页。
- ZS提供固定和ControllerInventorySize回调配置，ControllerContext组件按实际机器复用，ComponentData包装首次读取后复用，inventoryStack返回副本、forEachInventory遍历开放格。已在既有真实ZenScript编译执行测试中读取机器数据7→5并验证固定2，新增Java动态配置及空原生库存/非法保存的行为覆盖。最终隔离源码复跑1994 tests/275 suites，失败/错误/跳过0，定向Spotless通过；16个修改Java本机IDEA errorsOnly:false错误/警告/弱警告均0，MCP指定文件构建成功。已核对AE原生绘制顺序，白色覆盖位于槽位之后的drawFG；api.md与api-zs-reference.md本机诊断均0。docs/machine-gui.md原有绝对路径链接78项警告和独立代码片段11项错误仍保留，新增库存段落诊断0，未借本任务扩大文档修改。未启动Minecraft/FML，真实非空ItemStack的NBT往返、掉落及鼠标/GL显示未实机验证；检查过AE原生槽、移物和持久化通知接口。早期测试曾尝试继承final ItemStack而编译失败，已删除该夹具，未为测试启动游戏注册表。证据`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/controller-inventory/`。保留原暂存与其它对话背景，阶段只本地提交，不推送。

- 2026-11-12 样板槽隔离脱离颜色：按用户澄清修正上一轮实现，非空`ResourceInputGroup.partition`保留完整槽身份并将颜色规范为透明色，只有无色且空分区才是可通用读取的库存。各样板槽始终独立扫描，自身颜色为TRANSPARENT/RED/BLUE均不改变读取范围；接入自身槽、本总成前缀匹配的共享催化剂和其他未分区无色仓，不接入其他槽、其他总成催化剂或有色普通仓。输出成员筛选排除无关分区，保持自身输出和通用无色输出。底层StorageContext/身份/事务预留与来源回执未更换，未隔离模式继续按总成颜色分组。
- 验证：两项真实行为用例替换上一轮“无色合并样板槽”的错误预期；覆盖三种总成颜色、外部无色同key/异key供料、重复仓引用、其他槽/同色仓/其他总成催化剂拒绝，以及运行中保存、旧有色分区解码规范、更换颜色后原槽恢复、缺料时不借下一槽与补料续跑。完整`gradlew.bat build --console=plain`含Spotless通过，1991 tests/274 suites失败/错误/跳过0；3个修改Java本机IDEA MCP逐文件`errorsOnly:false`错误/警告/弱警告均0，指定文件MCP build成功且problems空。初稿恢复测试补回真实方块宿主的bindIdentity步骤并修正测试IO时间定义，未为测试改写生产持久化或生命周期。
- 规范、API和run验证说明已同步：取消“无色样板跨槽合并”的前轮说明；原me_pattern示例可验证颜色不影响槽隔离，外部仓供料需要声明包含这些仓的结构，邻近摆放不视为结构成员。证据`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/pattern-slot-isolation/`含测试XML/日志、IDEA/MCP及精确提交保护。仅本地提交，不推送、不开子代理、不启动Minecraft/FML；GUI、World与真实AE网络仍待用户复验，原暂存JEI测试和15份背景文件保持。

- 2026-11-12 福鲁伊克斯默认色与无色通用库存（前轮记录，样板隔离规则已由上述修正替代）：按用户当时要求，`ResourceHatch`、`BufferedResourceHatch`、普通/ME资源方块实体、样板总成及三个容器均默认`AEColor.TRANSPARENT`；普通/ME资源仓NBT缺少颜色时也回落无色，已保存的明确颜色保留。允许配置和加载透明色；当时`ResourceInputGroup`把无色partition规范为空，使无色独立成组且不参与颜色或样板槽隔离。各有色组可读取同一份无色输入、向无色输出结算，有色库存之间仍不能拼料；原物理StorageContext/identity、预留和来源回执保持共用，没有复制余额或另建结算系统。
- GUI保留原16色顺序与原调色板图片，下方增加使用原io_mode按钮和AE福鲁伊克斯三色的无色项；客户端动作使用AE公开VALUES完整枚举校验，普通仓、ME资源总成和样板总成均可设回无色。run的`/pe_me_examples color ... TRANSPARENT`和补全同步接通；颜色与样板隔离示例改为先显式设红/蓝色，再分别验证无色通用读取，避免旧文档把默认色写作红色。
- 验证：3项新增真实行为回归覆盖无色独立/红蓝共享、重复物理仓去别名和索引验证失效、双控制器交叠START预留不重复付款，以及样板无色跨槽/有色隔离和存储/进程保存恢复。完整`gradlew.bat build --console=plain`通过，Spotless及1990 tests/274 suites失败、错误、跳过均0；14个修改正式/测试Java逐文件本机IDEA MCP `errorsOnly:false`最终错误/警告/弱警告0，MCP指定文件build成功且problems空。初稿测试修正NBT save调用签名、显式库存proof验证和完成进程detach，未修改生产扫描/生命周期以迎合测试。21个addon Java经Java25重新完整编译并安装，run修改Java仍被IDEA排除，分析结果unknown，不记作零诊断。
- 证据保存在`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/uncolored-groups/`，包括完整测试XML/构建日志、IDEA原始与最终结果、本机MCP构建、addon构建及工作区/暂存保护。入口[颜色契约](block-registration.md#颜色与样板隔离)、[Java API](../api.md)、[run验证步骤](../run/scripts/README-me-assemblies.md)。本阶段仅本地提交，不推送、不开新子代理、不启动Minecraft/FML；实际颜色控件渲染、ME网络、客户端重启与World交互由用户复验，原JEI暂存测试和背景依赖/示例/结构树/语言/纹理修改保留。

- 2026-11-12 run中的新ME与连接纹理示例：新增13/24两个真实CT脚本，6机器、5池、9配方，覆盖通用输入/输出、机械接口、样板槽隔离和共享催化剂、颜色输入组、五阶及Java/ZS外部并行控制器、48种输出和跨int的long物品/流体。原13台/106配方和已有核心/网络/渲染/组合结构示例保留。`MEAssemblyExamples`仅通过公开配置API设置颜色/标记，从实际注册配方生成AE加工样板；stock拒绝直接写ME实际缓存。搭建几何由脚本实际canonical结构导出，真实AE节点设置放置玩家归属。
- 用户追加的连接纹理场景使用`CtmGalleryExamples`：启动后枚举全部prototype_eng注册方块并加入两种外部并行示例，排序后每类排列3×3地面、3×3后墙、3×3转角墙，共27格，类型间分隔。注册为真实结构、同一布局用于显式build与gallery-check，所有位置预验空气/加载/权限；gallery-list提供实际朝向后的ID/坐标。覆盖检查只证明实际方块匹配，不冒充CTM视觉通过。原始3tile元数据回退等既有渲染限制继续在专题说明。
- 验证：21个addon Java经javac25完整编译并安装，目标Jar SHA256为`7426fec4ceff75aa2efee4c5d976c063869b8e6a99251c8874dd4e3e08e4f862`；原生pack.mcmeta=3、两语言资源和构建产物一致。真实SDK718编译13脚本全过，运行原10/20核心脚本97PASS/0FAIL；其余新增脚本涉及Forge/AE注册表，仅编译不执行。6个修改Java本机IDEA MCP逐文件errorsOnly:false因run排除返回unknown，不记作零诊断；两ZS/两语言/新专题及run入口文档全级零，原COVERAGE两处、原可视README六处表格弱警告保留；主项目MCP build成功problems空。没有修改正式库源码或启动Minecraft/FML，也未重跑正式库全测试。
- 入口[ME/连接纹理操作](../run/scripts/README-me-assemblies.md)、[覆盖矩阵](../run/COVERAGE.md)、[最新验证记录](../run/verification/last-result.json)；证据`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/run-me-examples/`保留准备/失败与修复、实际SDK日志、源码指纹、MCP拒绝分析原文及精确提交保护。原暂存JEI测试、依赖/结构树/示例缓存/语言和图片背景保留；本阶段本地提交不推送，实机World/ME/PAT/连接纹理仍待用户。

- 2026-11-12 排序及初始化容量：ResourceLocation/UUID使用自身自然顺序，RecipeRegistry、MachineRecipe、研究展示、配置编码与配方网络扩展不再通过toString排序；RecipeDefinitionManifest顺序校验及RecipeProcess预算排序树同步使用ResourceLocation。动态候选保留完整NBT比较和逐字符预算，直接引用namespace/path，使用原始字段游标，避免额外字符串及StringComparison临时对象。RequirementPath自身编码顺序和规范化文件路径有单独要求，未机械更改。
- 构造检查覆盖1076个正式/测试/示例Java，AST列出2722个集合构造（正式1758）；360余处明确容量按来源数量、已解析长度、真实槽位/参与者或通常6项确定。31个AE有序表使用直接继承Object2LongLinkedOpenHashMap并实现AEKey2LongMap的AEKeyLinkedOpenHashMap，保留插入顺序和addTo，避免依赖无容量构造器的LinkdOpenHashMap默认分配；无序/饱和表保原实现。私有requirement分组直接冻结自有ObjectList，删除二次复制。未知规模/可空的延迟列表、长期动态注册表及树/并发/自定义集合保留原语义，未批量把所有集合改成6。
- 验证：131个修改Java（含一个既有测试文件）均通过本机IDEA MCP errorsOnly:false全级检查，MCP指定文件构建成功。本轮独立改动副本Spotless通过；当前工作树1976项/273 suites剩4项失败，与相同源码撤去本轮修改的对照完全一致，集中于机器生命周期、网络及新资源组测试。仅HEAD加本轮改动的独立源码完整1961项/269 suites全部通过；既有真实配方清单通信测试改用alpha与alpha.beta两个命名空间，覆盖自然顺序与字符串顺序不一致的边界，没有新增测试方法。早期检查修正了声明范围、数组长度、可选JSON及被拒队伍的提前读取；一次并发验证输出互相覆盖，最终使用独立目录串行重验，保留失败记录。证据`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/collection-capacity/`，含构造清单、容量决定、源码合并、IDEA、测试对照及独立提交验证。独立全量测试后的最后一次MCP构建返回超时且无诊断，不作为成功依据；此前两次MCP build成功。记录文档保留原有表格3条弱警告及历史链接30条警告。最终串行独立测试1961项通过，附带全局Spotless检查受到另一对话未格式化新文件影响；本轮副本定向Spotless已通过，未格式化其文件。提交只含本轮修改，保留另一对话ME/资源分组功能及用户原暂存；不启动游戏、不开子代理、不推送。

- 2026-11-12 枚举 values() 缓存：全仓库正式、测试及本地 visual-examples 源码检查后，22个需要重复读取的本库枚举公开声明顺序 VALUES（HatchTier 原私有 TIERS 同步替换），调用方统一复用，删除重复私有缓存。EnumFacing 使用其原生 VALUES；BlockOrientation、BlockRenderLayer、ClickType、Mirror 无可访问公共缓存，集中到 ExternalEnumValues。必须复用枚举公开 VALUES，禁止修改共享数组；外部枚举已有公开缓存时直接使用，否则集中缓存一次。保留两个只执行一次的测试局部枚举 values()，集合 Map.values() 不属于本轮替换范围。序号顺序及共享数组写入审查通过。
- 验证：57个正式/测试Java本机IDEA MCP逐文件 errorsOnly:false 错误、警告、弱警告均0，指定文件 build_project 成功。主源码和测试源码编译通过，本轮独立改动 Spotless 检查通过；共享 ContainerResourceHatch 使用仅含本轮改动的副本检查，另一对话新增分组逻辑及行尾保留。4个被Git忽略的run示例文件同步更新，全部示例通过javac编译（禁用依赖源码隐式编译），IDEA因目录排除无法检查。全量1970项/273 suites有24项失败；隔离复制源码后撤去本轮改动，对照1973项/273 suites复现相同24项失败及异常类型，新增3项来自并发编辑，不能宣称全量通过。未新增测试，未启动游戏或推送。后续提交前再次调用MCP构建时，另一对话新接入的样板总成尚缺 MEPatternAssemblyBlockEntity，产生12条编译错误（均位于其ME样板相关文件），因此最新工作树整体构建未通过，未修改这些进行中的文件。并发开发期间新增的 ContainerMEPatternAssembly 另有3处枚举 values()（Mode 1处、ClickType 2处）；其 Mode 所属 MEPatternAssemblyBlockEntity 尚未创建，该组源码仍在被另一对话修改，未覆盖或提交这些未完成文件，需其完成后复查缓存。两份记录的IDEA检查保留INDEX原表格1条弱警告及implementation-status历史链接30条警告，本轮新增内容无诊断。证据：`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/enum-values/`。提交只纳入本轮57源码及两份记录，共享容器只提交枚举import和两处调用替换；原暂存JEI测试及其它对话改动保留。

- 2026-11-12 方块与ME总成阶段完成：15个装饰方块统一AEBaseBlock/AEBaseBlockItem（含素面外壳），4个通用ME总成与MMCE默认4/16/64/256/512五阶并行控制器，共24个固定新增注册。并行采用五张独立染色PNG、原始外部默认模型，Java/ZS创建/GUI/API文档齐全。资源输入目标补足默认18槽、无标记无限输出、仅ME实际传输、无意义升级/自动IO图案清除；样板每页36、页数配置、五模式、批量×/÷2/3/5/8、无限long输入/催化剂/输出、真实ICraftingProvider/PatternContainer/合并推送与PAT远程返回均已接入。全资源仓16色分组、样板逐槽隔离和共享催化剂已贯通扫描/准入/持久化。
- 验证与修复：完整工作树build含Spotless为1987 tests/274 suites，失败/错误/跳过0；精确候选独立编译及1985 tests/273 suites全零（排除原暂存JEI测试的2项），最终本机MCP build_project成功problems空。65个本轮Java逐文件 errorsOnly:false 最终错误/警告/弱警告均0，最后恢复绑定二文件另行重查零；语言/API/新专题文档无新增诊断，INDEX原表格1弱警告与实施进度历史报告链接警告保持。早期失败暴露分组验证1额度饥饿、retained搜索清空及restore在成型前冻结空能源成员，均修正：分组候选保canonical顺序，按保存颜色/partition重绑当前结构且不跨组借料。真实输入token只在全阶段成功、锁/fence外发布精确来源回执，全stage实际表先发布；probe/rollback不通知，跨来源long溢出不改变事务成功语义。样板按实际供料UUID追踪锁归属、按完整实际材料签名匹配运行配方，覆盖同色普通仓/样板/催化剂混合来源及恢复。新增回归为真实事务/隔离/扫描/生命周期，不为静态资源新增测试。
- 证据与边界：`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/me-assemblies/`含全量XML、Java/MCP、失败与修复日志、提交候选与保护清单，同级`me-gui/`、`decorative-blocks/`、`parallel-controller/`保留像素/模型/本机AE2S1.1.1调用链及真实CT编译证据。mix.zip九图可见像素一致但共享工作树有重编码及透明RGB清理，不宣称原字节相同；不支持的3tile CTM仅保留资源及有效基础面。完整注册/中英文与参数入口[方块与ME总成](block-registration.md)，用户弃用专仓及预览/测试标识未新增；没有纹理/模型的损坏来源引用不臆造方块。原暂存JEI测试、背景依赖/结构树/示例/双语限额及无关图片改动保留；按要求精确本地提交、不推送、不启动Minecraft/FML。实际GUI、AE网络/PAT、透明面、CTM与Bloom仍需客户端复验。

- 2026-11-12 AE资源包插入：用户明确授权一个子代理实现，并澄清包括输入仓、输出仓和混合仓。ContainerResourceHatch复用AE2S GenericResourcePackageItem的isPackage/unwrap/wrap，普通点击、数字键、双击及背包Shift快移按包内完整AEKey与long数量写真实存储；拒绝保留原包，部分接受重建余量包，全部接受清空包。HatchSlotActions遵守类型、指定槽、容量与已有预留；HatchPackageTransfer在input完全未接受时才尝试output，部分接受后保留当前侧及余量，不跨两侧拆分。普通物品、流体容器和自动化方向保持原规则。两项真实回归添加于ResourceHatchWindowTest，验证当前窗口、预留空间、类型/占槽/满仓拒绝，以及input-only/output-only/mixed的35亿跨槽long数量。
- 验证与限制：34 tests/4 suites失败、错误、跳过均0；定向Gradle测试、Spotless、build -x test与MCP build_project通过。3main+1test共4Java本机IDEA MCP errorsOnly:false错误/警告/弱警告均0，主线程复核最终文件SHA与子代理验证指纹一致。首轮仅测试释放预留时缺少context锁及新文件行尾检查失败，均修正后复跑通过。测试使用真实versioned window、SlottedResourceBuffer与解包后的GenericStack，未构造原生包ItemStack或启动Minecraft/FML；原生包编解码和GUI接线以AE2S源码核对、实际编译验证，仍待用户客户端复验。证据为`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/hatch-resource-package/`中的result.json、idea-final.json及4份XML。api.md、api-zs-reference.md、docs/hatches.md均全级零；INDEX.md保留原有表格的1条弱警告，implementation-status.md有30条历史构建报告链接警告，均不涉及本轮新增内容，未把它们计作本轮全级零。原背景与暂存JEI测试保持；按项目要求精确本地提交，不推送。

- 2026-11-12 Java/ZS API 文档改写：按用户附带的 AE2S 文档结构重写仓库根目录[api.md](../api.md)和[api-zs-reference.md](../api-zs-reference.md)，不迁回开发记录目录。Java和ZS分别讲调用已有功能与扩展行为，按注册、机器、配方、结构、仓室、研究、网络和客户端集成说明用途、参数、返回对象与调用关系；删除无方法说明的全量签名目录。保留中文、fastutil公开接口约束、LocalizationEnum及pack.mcmeta要求。补充类型与装配接线、四阶段IO、自定义并行、世界事实和模型声明示例；按源码修正研究prerequisite/mutex与bindGeckoTo...方法名，明确ZS声明可在服务端解析，Java模型对象仅客户端加载。
- 本轮验证：文中3段Java及两份既有Java示例通过javac 25，7段ZS片段通过CraftTweaker 4.1.20.718实际编译器；片段仅编译，未执行脚本或启动游戏。两份API文档本机IDEA MCP逐文件errorsOnly:false最终错误/警告/弱警告均0；仅对Markdown表格做对齐，保留代码块原文。22个API文档链接、代码围栏、两文档禁用表述及原暂存/背景保护校验通过。文档本地提交供用户核对，不推送。证据保存在`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/api-documentation/rewrite/`。文档本身未新增测试；后补研究公式/奖励builder的参数说明和内置资源仓的解包行为。

- 2026-11-12 测试清理：清点277个测试Java/1963项，审查短方法、直接数学和重复覆盖候选；按断言核对相关源码与保留测试，不将清单筛选等同逐方法全量审计。真实资源事务、并发归属、持久化恢复、客户端输入与API集成路径保留。删除`StructurePreviewInteractionTest`仅验证AE方向枚举四次恒等式的方法；删除`ControllerRotatedModelTest`独立twist映射方法，该表对生产使用的水平朝向已由实际四边形/法线渲染测试覆盖，额外垂直朝向不会进入模型旋转。保留玩家可见顺时针约定、控制器模型渲染、交互方向及结构变换行为测试。`GuiNumbersTest`原每个线程重复执行1000遍相同11条断言，缩为8线程同时各执行一遍，仍覆盖Locale格式、正负long边界及k/M/G舍入。最终1961 tests/270 suites失败/错误/跳过0；`build --rerun-tasks` 与Spotless通过，三修改Java本机MCP `errorsOnly:false` 错误/警告/弱警告0，IDE `build_project` 成功且problems空。未改生产代码、不添加测试；原依赖/结构树/双语改动、暂存JEI测试、`docs/INDEX.md~` 字节及暂存状态均未变化，未开子代理、启动Minecraft或推送。

- 2026-11-12 高性能集合/流审查：正式746Java全部经过JDK AST定位，初始1000候选/271文件，覆盖集合构造、copyOf/copy/clone、addAll/putAll、toArray/arraycopy及流；不把容量构造和只读view误称为复制。正式64个stream与21个toList入口全部改为保原顺序/短路的循环，Files.walk串行管线改访问器，原无parallelStream；run忽略addon仅1条命令补全stream属非发布冷路径，未动示例/测试断言。最终copyOf候选112→87；调用点计数不是运行时分配/耗时测量。
- 本轮66Java的核心效果：ComponentMap按图revision复用装配/有序bindings及不可变依赖，MachineInstance宿主注册时发布COW快照、scanner登记后才重建；SlottedResourceBuffer按有效revision缓存全量/最近key快照，builder直接移交，单key用无哈希表的immutable singleton。NetworkResourceModifier仅重用私有final已验证非负canonical向量，负flat和任意外部map仍验证复制/封闭entry；输入系统走已有frozen token移交，私有TickGroup/context/provider/站点表不二次复制。资源窗口按revision/页复用，研究团队/blacklist/knownMembers和结构/客户端owner/listener/tile/hide成员表仅变化时重建；图/来源/permit最终门没有简化。绘制/Bloom双缓冲交换并清空再复用，failure revoker按准确state/view变化失效；frustum不展开锚点、Gecko命中不冻两套骨骼set、可见样本先筛后排。定义ID排序移ResearchRegistry.freeze，all()登记顺序保持；GUI切片只在最终边界冻结。各私有材料/说明/几何结果移交已完成builder。
- 必要保留项按[分配审查](allocation-performance.md)逐类列明：外部可变输入/作者回调跨yield结果、准确资源/业务/continuation清单、这一tick的新授权事实、有不同排序/内容的结果、可变payload/可写数组和可重入故障清理快照。不能以fastutil或unmodifiable活视图替代原所有权，也不宣称所有剩余复制都在冷路径。标准active预览输入tick无复制，仅首次需关闭时才冻结未访问后缀；关闭仍按原顺序隔离重入。剩余静态AST台账保留源码宿主与表达式，分配规模需真实负载另行测量。
- 沿用既有测试，无新增镜像/公式/getter测试；最终完整Spotless/build1963tests/270suites失败/错误/跳过0。早期编译遗漏List import、末次优化私有排序帮助方法签名时遗漏其既有测试入口均已修复（测试ABI保留），IDE发现私有List/ObjectList参数、文件访问器注解、singleton clone安全和限定名样式均已修/按真实immutable clone语义窄注释，最终66Java本机MCP逐文件errorsOnly:false错误/警告/弱警告0、无超时，MCP build_project成功problems空。每次完整测试后只有发现新的实际复制/失效点才继续修改并重跑，日志均保留。证据 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/collection-allocation-audit/` 含AST前后/复制台账、成功与早期失败日志、最终XML/IDE原始结果、源码指纹和精确提交保护。未启动Minecraft/World/FML/Bootstrap、未开子代理/推送；原依赖/BuilderTree/双语背景、暂存JEI测试及INDEX.md~保持，总体Goal暂停。

- 2026-11-12 共享仓室并发核实：审查ResourceHatchBlockEntity.storage缓存/StructureRefresh只绑定引用、MachineInstance.affinityKeys与MachineRecipeExecution传递分组/稳定组内顺序、Simple/ResourceRecipeIndex按context的key最大值去别名、Resource/EnergyRequirementSystem按context去重，以及SlottedResourceBuffer锁/revision/holds与StorageFence失败释放。内置共享余额的资源/FE扣款及输出预留已有容器层保证，异步回调/工作亦按共享identity分组串行；只读扫描仍并行。本轮没有发现需要修复的重复扣料/复制产物路径，也没有把只读库存结果当作全局配额。
- 明确当前行为限制：probe会补偿释放临时预留，Admission只登记本机进程与并行占用，两个控制器可同看一份库存并都选中较高并行；实际阶段重预留使后到者等待，不付款/推进。即使同线程，只要两次扫描都早于真实START，也仍会超额选中。若要求准入就保证总选中并行与共享库存一致，需另定全局准入分配、公平性及START token交接/取消/保存恢复规则，不能靠分组串行暗中宣称已解决。当前推荐以容器预留和事务为基础，shared-affinity串行减少竞争，运行语义未改。
- 在既有ControllerExecutionPolicyTest新增1项完整共仓回归：MultithreadController与CrossRecipeController共用真实资源/FE余额，并向第二台重复绑定同仓室；四policy逐一证明双方均选2并行、库存6只支付并完成一份2并行，另一份START不开始/进度0，产物6和FE10→2准确；一台invalidateStructure不失效共享仓室，补库存6/FE8后另一台完成，产物总12/FE2且其原独立仓未被误扣。异步组内normal回调实测同线程。既有输入同时reserve、输出容量、旧snapshot、反序多锁和真实ResourceBatch补偿一并通过。最终49tests/7suites失败/错误/跳过0，Spotless/filtered tests/build成功15s；未重复全项目测试。修改test本机MCP errorsOnly:false最终错误/警告/弱警告0，无超时；初检两项fixture空性警告已用准确非空局部值修复，MCP build_project成功problems空。证据 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/shared-hatch-audit/` 含Git保护、日志/XML、诊断及精确提交。三处专题/索引状态同步；未启动Minecraft/World/FML/Bootstrap、未开子代理/推送，原背景/暂存保留，总体Goal仍暂停。

- 2026-11-12 单输入不限输出：SimpleRecipePool.Entry的单output改为只读规范outputs列表，create新增List重载并保单输出便捷形式；Entry.of/freeze/withExistingJeiPage和CT Pool.simple完整保留任意个固定END输出，允许空输出。输入仍是一个固定START条目及任意正long数量，AEKey/long postings与库存匹配策略未改，其它原有需求限制保持。既有CT真实Compiler流程改为双输出并核canonical/provider/codec；新增1项真实冻结→库存命中→START扣料/END多类型出料及空输出消耗流程，无静态镜像测试。
- 默认JEI按池类型自动选择SingleInputRecipePage：单输入常驻、最多24组输出/页，六列四行上限；通用页仍16组/侧/页。两者按当前配方及当前材料页实际数量生成紧凑网格，不补齐空框，箭头垂直居中、说明紧跟材料区；同池最大所需高度含完整换行及仅必要的分页区，不再固定148px。对照MMCE CategoryDynamicRecipe.buildRecipeComponents、RecipeLayoutPart.getMaxHorizontalCount的实际组件排布/量测原则，保留PM九宫格背景/槽框/进度/能量素材。wrapper捕获准确Data及每页几何，翻页清空并移除原native slots后重排，输入/输出offset与FE透明槽同步，tooltip回调不按页累加；fallback/tooltip与实际ingredient同坐标。完整索引与样板分组保持long数量及候选关系，不因分页丢项；自定义/有效外部页优先，专用页显式支持prepareUpdate，旧wrapper不误读新Data。
- 新增1项真实wrapper交互回归：27个混合类型/long输出、跨页保输入、撤销旧native槽/移动坐标、单次tooltip、全量查询/样板及prepared定义替换前后隔离；原默认wrapper分页/小配方/字体高度行为回归同步新实际槽数量。最终focused52tests/8suites和完整1962tests/270suites失败/错误/跳过全0，Spotless/build成功39s；末次仅注解清理后必要build -x test成功20s。首轮新fixture误用不存在的ProcessResult.successful方法导致compileTestJava失败，已改为真实SUCCESS身份，原失败与后续通过日志均保留。6main＋4test共10Java逐文件本机MCP errorsOnly:false最终错误/警告/弱警告全0，无超时；MCP build_project成功problems空。初检注解、Math.clamp和未使用方法/构造器已修，不留新增无用入口。六文档同步当前规则与CT多输出示例。原始Git保护、日志/XML/IDE结果/源码指纹与精确提交记录位于 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/single-input-multi-output/`。未开子代理/启动Minecraft/服务端/FML/Bootstrap/推送，原背景/暂存及INDEX.md~保持，总体Goal仍暂停。实际GL、鼠标/书签/查询及样板编码仍待用户完整重启复验。

- 2026-11-12 JEI左侧候选：定位嵌入式原生slot在侧栏动画中受fullyVisible整槽clip门限制，现JEI候选直接使用最终坐标，standalone原动画保持；wrapper使用Int2Object/IntSet缓存并按真实stack/坐标变化更新IGuiItemStackGroup，移除每帧clear/reinit。隐藏/滚动/选择改变及关闭撤旧槽；native pick暂空不保存在图标缓存。左键只调用alternativeCell、右键调用整类alternative清理旧local，当前候选可右键统一；原生物品tooltip通过addTooltipCallback追加两个固定枚举的中英操作提示，书签/R/U及非左右鼠标绑定保留，固定BOM仍只读浏览。
- HEI本地InputHandler真实源码确认其HIGHEST、receiveCanceled且ingredient点击先于wrapper.handleClick；旧Forge订阅同级取消不能阻止配方查询。新增client-only @Pseudo HeiPreviewInputMixin在handleMouseEvent HEAD调用现有PreviewEmbeddedInput路由，原mouse订阅移到唯一入口而非重复投递，保留准确screen/drawn viewport/owner/token/freshness及独占release/drag；其它区域无消费。源码与MCP核注入目标签名并编译通过，未启动原生客户端验证注入/GL效果。最终Spotless/build -x test成功21s，6Java＋Mixin JSON＋两语言逐文件本机MCP errorsOnly:false错误/警告/弱警告全零、MCP build成功；本轮未新增/运行测试。原始Git保护、诊断与构建在 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/jei-material-input/`。原依赖/Tree/语言rate背景、暂存JEI测试及INDEX.md~保持；未推送/开子代理/启动游戏，总体Goal仍暂停。新增Mixin需要用户完整重启，资源刷新不能替代。

- 2026-11-12 跨配方统一批次：CrossRecipeBatch在第一真实work capture封闭整机所有宿主，时间精确Σ(duration×parallel)/Σparallel向上取整；START最终改并行后首TICK前重算，成员共享按有效并行加权速度及进度，短配方不提前END，已运行批次暂停扫描/准入。单位并行固定TICK输入和输出以AEKey/NBT数量聚合匹配，概率/分配/溢出/有效overlay参与；不相同的配方保留其它批次工作。确定性资源与FE原总量按累计进度和环形尾差精确分摊，PN等价key按实际数值资源比较并真实按份额计量，仍守原owner/lease/预算门。任一成员正常拒绝，原coordinator将该批其它未决阶段一并补偿，TICK不先推进、END不先出料；多个真实组件宿主合并驱动且每物理tick只推进一次。同步直接入口使用原batch协议的inline executor，无新增线程/池。
- Process运行时duration独立于canonical定义，GUI只改进度分母，内部调度不进入玩家文本。可选CrossBatch NBT保存准确UUID/时长/冻结并行/材料及能耗路径尾差；能耗路径与完整图匹配，整组恢复先拒混入不同batch/时长或无时钟成员，再改旧槽。概率/检查点/外部opaque TICK合同保守，不把平铺相同key冒充相同事件；RecipeRequirementSystem.crossRecipeTickIo默认按payload区分，明确无IO返回null，自行按批次份额计量才可声明crossRecipeRetimesTickIo。PN绑定每进程重建，曾被默认对象身份误区分的真实回归已修为资源向量等价，无放松权限检查。
- 本轮在既有测试文件只增三项真实流程回归：非整数加权(2×1＋4×2)/3→4，输入/输出/无TICK不兼容拒绝，FE43、water10、steam20、最终product3及途中NBT恢复/阻塞END共同补偿；START并行1→3与不同速度共同时钟；真实scheduler多个宿主仅推进一次及输出满导致全部TICK回滚后恢复，并确认跳过已工作后续宿主仍完整恢复normal/post。最终完整构建成功35s，1960tests/270suites失败/错误/跳过全0，18Java（16main＋2test）本机MCP errorsOnly:false错误/警告/弱警告全零，MCP build成功problems空。随后仅将纯对象尾差表改为JDK不可变entry视图，底层仍fastutil所有权副本，防entry.setValue绕过只读，必要build -x test通过。早期全量1958项通过后继续多宿主与最终权重复核，full PN旧断言暴露opaque绑定身份问题，专项及完整复跑通过；失败/修复轨迹保留。证据在 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/cross-recipe-batch/`。未开新子代理/启动Minecraft/推送，原依赖/Tree/双语背景、暂存JEI测试及INDEX.md~保持，总体Goal仍暂停。

- 2026-11-11 默认控制器GUI截图收尾：主背景剥除贴图内第二页空tab，像素差异bounds为[1,22,19,44)且主体边框不变；PNG源文件保持不变，实际绘制仅取主体和主tab两块。删正文结构名称重复、标题/状态区/占位图手工tooltip；线程悬停只呈现被截断的原因、完整配方ID及有效并行，没有额外内容的idle行不弹框。结构仅按lifecycle.formed显示未成型/已成型，去掉检查gate引起的“等待检查”切换；执行模式和四种策略仅供作者/内部调度，不进入玩家GUI。移除相关10个固定枚举及中英各10个无使用项；两语言432键、无重复，剩余15个MachineGuiText均有双语键。`spotlessApply build -x test`成功56s，最终构建成功20s，本轮依用户要求未运行/添加测试；两Java及两语言逐文件本机IDEA errorsOnly:false全级零，MCP build_project成功problems空。贴图像素核对、源码初始bytes、Git保护与后续精确提交证据在 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/controller-gui-cleanup/`。原依赖/BuilderStructureTree差异、暂存JEI测试及INDEX.md~均保持；未启动Minecraft/推送。

- 2026-11-11 配方异步策略与组合池：新增ControllerExecutionPolicy四值，用户最终明确默认FULL_ASYNC；Builder/实例/Scheduling优先级、Policy NBT兼容旧Mode、CT声明与GUI包/双语均接实际消费者。正式MachineRecipeExecution捕获policy及shared affinity，复用原UnionFind分组：组内组件回调稳定顺序串行、独立组真实并发。TickDispatch及ScheduledExecution用一次性worker claim，dispatch仍有准确creator守卫；capture中途失败、拒绝/timeout和owner中断先实际join、全部claim归还再聚合结果，原claim列表与batch保留供异常恢复，不以Future取消当退出。
- 发现路径由owner捕获准确pool Selection与generation，再独占worker驱动原CandidatePass/index；不混用禁止持machine的RecipePureComputation合同。同轮多机先捕获再批量派发原worker池，不逐台提交等待；共享批次每台只消费自己的准确receipt，实际join仍属于本次scheduler周期，不宣称跨tick独立后台运行。finishDiscovery后owner预算化复核live proof，失效重取，再factory/selector/FE/权限/START及工位准入。库存无候选的stock稳定路径0factory/selector/进程，未知factory/动态/custom回调保守保留仍可需main临时probe。多线程上次完成ID只在真实COMPLETED发布，取消/失败不覆盖、恢复清空；先当前canonical/选池/组验证，再单项库存界及完整probe，失败同预算回整池且不重复本次失败项。跨配方按上次成功ID在新pass二分轮转，无列表复制/预算刷新。
- CompositeRecipePool公开组合Simple/Default/custom/nested，child null只本池fallback、empty明确拒绝，原strategy/current/validation及priority保留；同canonical去重、同ID异对象拒绝、共享bound取max，freeze按准确canonical递归保配置/机器。实际Selection浅捕获provider，多池组合16项有界线程安全缓存在discovery线程冷编译；单项index引用LRU64。新增beginMatch纯库存预算cursor，Default/Simple缓存postings逐项计费、单key不枚举1000无关key，不建逐候选Process/RecipeInventoryMatch列表。CT Pool.combine保原Zen recipe/codec/revision，冲突拒绝，完整Compiler验证。显式组合应在children定义完整后声明；不把后续另池append悄悄写入不可变成员。
- 工作仍走原PlannedRecipeCoordinator。synchronous视图prepare/source都在caller，synchronousSources只source inline、纯prepare保原workers并发，避免占用lane再派同lane的嵌套死锁；异步coordinator首次固定lane构造，pending在原线程续办，实际prepare worker退出另有join-only入口，owner不消费其receipt。RecipeRequirementSystem.requiresOwnerThread元数据按进程实际含machine-provider/嵌套children引用去重并缓存，PN系统true；含owner-only宿主业务保main而prepare/source仍异步，WorkPermit/World事实及team账本owner检查未放松。四policy纯资源矩阵、新nested owner-only及原PN两个kernel并发/材料FE/COMPUTE回归均真实通过。
- 最终完整spotlessApply/build成功28s，1957tests/270suites失败/错误/跳过全0，新增29项真实行为回归（复用多场景矩阵），含四策略×两controller线程/付款/输出/owner snapshot、空库存/补库存/旧worker意见撤回、快速单项重试、9轮公平、混合providers及冷缓存worker、CT/保存、inline/source-inline并发、claim异常/中断与shared/独立affinity，另有双入口latch证明多机发现重叠及共享批次单机失败归还。首次编译仅等待并行分工的catalog接口、矩阵发现dispatch creator未移交、完整build发现旧PN owner假设，均保留失败证据并修实际接线。先前完整1955项通过后补批量发现，1957项首轮仅既有结构重载用例受5ms真实切片波动失败；只为该重载身份/绑定用例明确2s切片，保留4096工作额、5s总期限及全部断言，生产结构策略未改。最终完整构建全通过。459枚举key EN/ZH无缺，正式两语言各442条无重复。31main＋14test共45Java及两语言逐文件本机MCP errorsOnly:false错误/警告/弱警告0，无超时；MCP build成功problems空。原始结果、最终源字节/删减背景隔离见 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/async-recipe-policy/`，最新构建/XML/复查为discovery-batch-*；子任务专项在同日根目录及async-recipe-scan/execution-policy/。不启动客户端/服务端/FML/Bootstrap、不推送，原背景/暂存保持，总体Goal暂停；游戏GUI/World与外部事件线程适配仍由用户实际验证。

- 2026-11-11 未使用lang清理：按用户确认未发布工程不保留兼容占位，删除7个语言枚举中92个无实际消费常量，及双语对应条目；再删未注册的无等级仓室4键、旧预览unknown requirement/BOM/罗盘8键，共中英各104。字段引用审计使用Java25 ClassFile API排除枚举编译器生成的clinit/$values自引用，再核正式/示例源码、JSON和CT脚本；未把公共声明/values枚举自身当作真实消费。保留实际使用的60仓室生成名、10边界场景pool标题、4渲染pass标题、2研究盘/1外部仓名，共77动态键；2Cherish进度JSON＋36脚本Text字段解释余下38个间接枚举，不误删。当前正式各438/示例各94、455枚举键中英无缺，四lang无重复/集合不对称。
- 完整spotlessApply/build成功45s，既有1928tests/264suites失败/错误/跳过0，未新增测试；7Java与两语言逐文件本机MCP errorsOnly:false错误/警告/弱警告0、无超时，MCP build成功problems空。证据 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/unused-lang/` 保存写前背景/暂存、每语言准确104删键、92枚举清单、classfile/source/JSON/脚本及77动态键归属、最终审计/测试XML/构建/MCP与精确提交记录。示例资源无需修改/重装；未开子代理/启动游戏/服务端/FML/Bootstrap/推送，原背景和暂存保留，总体Goal暂停。

- 2026-11-11 默认控制器GUI/库存匹配：核对MMCE GuiMachineController/GuiFactoryController真实信息，默认GUI新增formed、本地化结构名（客户端目录显式名称/机器标题fallback）、运行状态、运行线程/容量或配方数、long全机并行占用/上限与执行模式。inactive宿主保留formed/结构身份，processing禁止显示检查状态；没有真实来源的蓝图/红石/耗时不虚构。空扩展tab/占位页隐藏，主tab客户端getLocal；中文扩展历史英文值纠正。多线程声明行保留，跨配方仅显示实际进程、有效并行及recipe ID，空dynamic槽不占页，失败仍参加overall汇总。原13像素滑块错误拉宽38后盖在列表，已移回x120独立槽道，同步绘制/hover/drag命中。
- RecipePool新增match(AEKey2LongMap)首个候选与match(AEKey2LongMap,int)有序只读RecipeInventoryMatch列表；canonical输入数量上界独立计算，不预留共享材料/证明FE或权限。Default/Simple缓存固定输入索引供库存API使用，实际两类scanner通过原预算化beginCandidates共用匹配规则/上界，再做真实START、FixedIo与准入；未知输入/工厂/preparation/数量selector/并行modifier保守回退。单配方API只读所需keys、单输入key扫描用snapshotFor(key)定向capture，保留alias max/跨context饱和addTo及binding/revision证明；Long.MAX_VALUE余额不作有限并行上界。多池同配方bound取max，primitive索引仍fastutil；仅stock标准线性路径安全缩小搜索。
- 本轮新增4项真实行为回归：跨配方动态页/取消收缩/有效并行与包往返、两个库存API的canonical顺序/独立数量/只读库存及饱和、两controller×两pool百万父并行仅一次probe准入库存可用2、库存命中但缺FE仍拒绝START；既有fresh-adapter回归强化为全snapshot抛错证明单key路径。既有小预算跨tick回归发现完成proof恰好耗尽credit会反复重校验，保留完成游标至可继续discovery后通过。首次focused21中上述旧回归和新fixture缺END输出仓各失败1；已修真实停滞及fixture，失败日志保留。最终focused21/3suites、完整1928/264suites失败/错误/跳过全0，Spotless/build成功44s；之后仅补共享服务所有权inspection注释，必要build -x test成功19s，无需重复行为测试。
- 16Java（14main＋2test）及两正式语言逐文件本机MCP errorsOnly:false最终错误/警告/弱警告0，无超时，MCP build_project成功且problems空。初检3项和后继共享服务resource诊断均修复或按准确所有权作窄抑制；没有关闭IDE检查。正式13＋示例3枚举合计547key中英无缺，正式语言无重复。准确before/background、focused/full XML/log、IDE原始结果、最终字节和提交保护证据位于 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/controller-gui-pool-matching/`。未开子代理、未启动客户端/服务端/FML/Bootstrap、未推送；原背景/暂存保留，总体Goal暂停。真实GUI中文/滑块/背包/World状态及运行时列表变化仍需用户完整重启复验。

- 2026-11-11 控制器视角放置/九宫格转向已接通：MachineControllerBlock保留原六面front，ControllerOrientation将视角up投影到front平面得到top/spin，垂直退化有yaw回退。OrientationToolOrientations提供共用Part、20/60/20框架与命中逆变换；中心按当前front旋转90°或对齐命中面，四边用cross-axis刚体90°/180°同时转front/top，四角保持。启用转向工具增加onItemUseFirst防GUI抢占，副手让出入口；潜行仍按格操作，旧循环24向移除，空气切模式保持，四角不收费。纯相对变换仍在host owner FIFO读最新方向，有效格保持原配置耐久成本。
- 新增客户端OrientationToolGridRenderer：指向实际controller host的命中面才绘制，主/副手启用工具识别；青线/有效格金色/无效角暗色，前中心转动箭头、非前中心准星。共享point/part坐标且hit按原生包float精度，无独立屏幕选格；深度测试开启/不写深度，GL状态与buffer恢复。双语枚举tooltip移除旧潜行循环文案、补中心/四边提示。构造器融合档案仍只供拆卸，不增加物品工具效果。
- 既有OrientationToolOrientationsTest更新旧交互预期并覆盖六面×全部24向、中心4转、边目标、角无效、翻转往返保留twist及FIFO组合；新增1项必要视角放置几何回归，原生旋转模型既有4项同过。首次专项一项仍期望重设的NORTH顶部，核刚体转动后修为正确SOUTH；最终完整spotlessApply/build成功41s，1924tests/264suites失败/错误/跳过0。6main＋1test及两语言逐文件本机MCP errorsOnly:false最终错误/警告/弱警告0，MCP build与533枚举key核对、源指纹和提交保护见 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/controller-face-grid/`。未启动游戏/服务端/FML/Bootstrap、未开子代理/推送，原背景/暂存保留，整体Goal暂停；实际GL/原生放置/点击/保存退出重进仍待用户完整重启复验。

- 2026-11-11 构造器融合/拆卸：新增动态无序IRecipe，一个构造器＋一个工具永久消耗，getRemainingItems全EMPTY，不返还容器或旧工具；当前工具完整数据/附魔档案覆盖，保留绑定/材料选择，任务状态与进度复位。双语tooltip说明仅拆卸、不可取回和覆盖无返还。用户后续明确只用于拆卸并反馈AE误认扳手：确认AE以wrench harvest level>=0识别，中间物品覆盖把默认3级暴露给所有类别，现全部撤去；不复制顶层ench，不提供物品tool classes/level/speed。
- 拆卸按准确actual state/工具类别及等级预验，保留权限、BreakEvent、removedByPlayer/onPlayerDestroy/harvestBlock与经验，明确传档案快照供精准采集/时运等使用，不借主手附魔。未融合保持3级基线，建造清障不使用档案。流体过权限/事件后按Forge真实源抽取；直接及一层modifiable背包容器在副本填充后准确消费/替换，支持堆叠空桶/部分容量，余物满时正常给出/掉落；未装入余量掉AE GenericResourcePackageItem保留NBT/数量。不可抽流水不造桶，未知handler不删，源抽成功完成目标避免邻居补水反复收集。创造不产资源。
- 最终完整spotlessApply/build成功36s，既有1923tests/264suites失败/错误/跳过0，无新增镜像/静态测试；7Java与两语言逐文件本机MCP errorsOnly:false错误/警告/弱警告0，MCP build及源码字节/key/精确提交核对见 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/builder-tool-fusion/`。未启动客户端/服务器/FML/Bootstrap、未开子代理/推送。合成消耗、附魔掉落、容器/保护回调和控制器交互仍需完整重启复验，不以既有测试冒充新World行为已运行。原暂存/背景保留，总体Goal保持暂停。

- 本轮本地源码提交 `1a05dd9388eaabd3f66e27d75fc25ebece83c622`，105路径；使用独立index排除原暂存测试、依赖/正式语言背景及Tree的Row可见性背景单行，候选Tree经javac。提交后同步原index仅限任务路径，原暂存patch及保护文件工作字节均一致；`exact-commit-result.json`记录核验，未推送。

- 2026-11-11 本地化与严格集合审查已完成源码/验证：用户确认的addon缺pack.mcmeta根因已补，构建强制metadata=3及小写语言资源；19Java新Jar安装成功并核源/目标SHA。另修核心/World/network/render结构translated、固定英文key、native/external大小写及客户端工具名称；结构声明优先、明确机器fallback用于panel/右树。13正式＋3示例枚举527key精确EN/ZH齐全，四语言表无重复，固定literal仅在枚举。ExampleText真实Zen SDK暴露，全部11实际脚本编译，10/20执行97核心PASS、completed=true；World脚本不冒充运行。
- primitive集合从内部字段到公开参数/返回值严格fastutil：AEKeyType容量/比例R2L、选择/次数O2I、目录/渲染路径IntList、布尔展开表O2Boolean，示例姿态FloatList；不保留boxed JDK兼容重载。其它普通JDK对象表/队列/栈也迁移并保持排序身份编码/队列次序。oversize池和清理队列使用reference linked set；保留BitSet密集操作、跨线程ConcurrentLinkedQueue、纯对象Gecko具体HashMap覆盖及owner投影/所有权转移视图。fastutil只读wrapper的entry.setValue漏洞被既有测试发现，容量/比例及预览选择改独立immutable entry并验证primitive/boxed继承桥；AEKey2LongMap及addTo/溢出事务保护保留。754main/addon Java与11脚本扫描直接boxed primitive集合/包装数组0。约束已更新development-spec，细节及例外见[专项审查](localization-collections-audit.md)。
- 最终完整spotlessApply/build成功22s，1923tests/264suites，failures/errors/skipped全0；新增1项必要标题行为回归，既有选择测试加条目不可变断言，其余测试仅迁移真实API。28main＋47test逐文件本机MCP errorsOnly:false最终错误/警告/弱警告0；11修改run Java被排除/诊断未知，pack和两语言全级零，MCP build成功。验证与264 XML、SDK、IDE原始结果、源码指纹、Jar和精确提交/背景保护在 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/localization-collections-audit/`。首次目标被客户端占用，用户本轮回复“已退出”后重新编译安装；未启动游戏/服务端/FML/Bootstrap、未开子代理/推送。实际本地化/界面/组合结构/World支付保存仍待用户启动复验，总体Goal保持暂停，背景及原暂存保留。

- 组合结构批次最终复核：`build-complete.log`含Spotless/build -x test成功20s，最终GuiBuilderInstrument全级零，`idea-build.json`成功；`final-verification/`为11脚本compiler passed、97核心PASS且completed=true。`run/verification/last-result.json`已按19Java、11脚本、24专项更新准确源指纹，当前addon已安装且源/目标SHA256一致。原生World和GUI结果仍未执行。

- 2026-11-11 用户指出缺少子结构和可拓展结构可视示例，已补真实12 preinit/23普通loader脚本：nested_shape为root→左右wrapper→同一个pod→marker，共享对象实际复用而非平铺假树，BOM26；expandable_shape为root→min1/max4、Y步长1的slice→只在最后段后出现的9金块cap，BOM13+9n（22/31/40/49）。两个真实processing owner、真实80/100tick配方（沙1→玻璃2/4、FE320/400），由95安装准确codec/目录。新增run-only CompositeStructureExamples，搭建逐格来自注册后的canonical图和StructureBuildPlan，命令预检空地、方向、1–4界限，控制器最后放置；structure-check实际World capture→冻结worker evaluation→owner freshness、26或13+9n材料、两次pod/marker或真实repetitions＋唯一cap旋转origin断言，未自动执行。客户端pe_structure_example通过既有next-tick queue与准确player/world/connection/container/window打开生产panel，可指定1–4段及朝向。两语言增加对应机器、子节点、池和kit说明；原13台/106配方保持。
- 补样例时确认旧构造器slice slider只更新右树，左view和服务器构建都用默认Map.of。现BuilderState保存按child-edge occurrence的SliceSelections，构造器同一view settings驱动右树/预览/材料/投影，slice动作复用准确工具/host joined边界并按当前catalog SLICE及min/max验证；构建、单格材料验证也读取同一saved counts。换绑清除实例段数，关闭重开保留。replaceSelections原子安装材料和段数；段数变化重建后补读新增格的已保存局部材料，旧token不能覆盖。新增一个必要行为回归：真实NBT复制后，共享两子实例1/3段、预览与common构建plan位置/次数/锚点相同，另wrapper不变。
- 验证证据位于 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/composite-examples/`：`build-focused.log`含Spotless、24 tests/2 suites（19 Interaction＋5 ToolState）、build成功28s，failures/errors/skipped均0；本次未跑完整测试或引导Minecraft。19Java addon javac/jar并安装成功；11实际脚本SDK718全部compiler passed，10/20真实执行及97核心PASS仍通过，新12/23只编译、未在headless中假执行Forge注册。官方6main＋1test逐文件MCP errorsOnly:false最终错误/警告/弱警告零；首次发现不必要全名限定和非捕获组已窄修，4修改run Java仍excluded/unknown，两语言全级零。后续最终build/SDK/IDE复核见同目录最终记录。真实World、FTB、工具库存支付、退出重进、原生渲染/JEI及上述新机器的注册/成型运行均待用户重启验收。原暂存与背景保留，未启动Minecraft/服务端/FML/Bootstrap、未推送，总体Goal保持暂停。

- 本批最终收口：补齐JEI只读材料槽的鼠标点击向原生focus传递后，`build-final.log`再次含Spotless/build -x test成功18s；Panel再次errorsOnly:false全级零，最终MCP build成功。两语言逐项核对ExampleText的30个准确key均齐全。22项专项为前一次通过结果，此后没有改核心模型或样板付款逻辑，也未重复运行完整测试。

- 2026-11-11 五张截图的结构预览交互反馈：统一JEI/构造器固定用料网格为5列×8行、从左到右再向下，按实际134×163纹理把107×157内容区和右侧轨道分开，接真实滚轮/拖动滚动条；两者完整用料都按同一display＋实际候选统计，不因选中某方块退化为只显示该方块1件。构造器/独立页为每个可见条目维护实际AppEngSlot与独立inventory index，经AEBaseGui.findSlot进入正常悬停/HEI focus，阻止这些纯展示槽的库存点击/热键写入；JEI由准确layout注册真实IGuiItemStackGroup，在原生draw/highlight/tooltip/key lookup中使用，不再仅画图标。裁剪外/关闭/选择变更的旧槽撤销。无新增Mixin。
- 右材料树读同一preview settings，包含CellMaterialSelections及具体候选拆分；例：单格玻璃替换同时108＋1，整种109，显示图标和名称绑定这一实际choice。选择后清理面板状态并保留“原pick恢复不是新点击”，外部点击或Esc关闭，Esc再按才退出。分层滑块上为maxY、下为minY，轨道滚轮上增下减。HEI RecipeTransferButton.init首次在异步panel未建立时缓存错误；现在准确layout在view token或完整materials身份改变后重做原生init，仍保持全结构BOM与严格未就绪/partial拒绝，不依赖当前片层截断。机器物品/方块客户端改用LocalizationEnum.getLocal；示例ExampleText及两语言key统一小写，结构标题继续读取同一声明key。
- 验证：首次build暴露AEBaseGui.getSlotUnderMouse为final，已改用其protected findSlot扩展点并重编通过。`build-second.log`正常build -x test成功31s；`build-focused.log`含Spotless、22 tests/2 suites（StructurePreviewInteractionTest18＋PatternRecipeTransferTest4）及build成功32s，failures/errors/skipped均0，未新增测试、未重跑全部测试。10主Java逐文件本机MCP errorsOnly:false错误/警告/弱警告全0，两份addon语言也全0；ExampleText.java仍因run excluded拒绝分析，不记作零；MCP build成功。证据在 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/preview-feedback/` 的IDE/构建/专项XML及最终记录。18Java addon已重编，首次目标被运行客户端占用；用户明确“已退出”后安装新Jar，源/目标SHA256一致。未启动Minecraft/服务端/FML/Bootstrap，原暂存测试和背景修改保留；本批实际布局/书签/转移/分层及中文效果仍需完整重启后复验，总体Goal保持暂停。

- 2026-11-11 接续上一对话完成 run 示例/脚本阶段收尾（无子代理）：新增统一 `run/README.md`，既有13台/106配方保留，全部18 addon Java经当前命名compile/runtime类路径编译打包，`prepare-tests.ps1`导出成功并安装 `run/mods/pe_visual_examples-1.0.0-dev.jar`。真实SDK718对全部9份实际脚本编译通过，10/20经真实注册dispatch/freeze执行，97项核心断言全通过。修正run夹具漏驱动 `ScanAttempt.computation/sources`，沿真实source apply/resolve与同一预算推进；扫描仅探测不扣款，首tick才核START付款，再保存并验证原/恢复进程剩余9tick的END输出。SAM固定选择5，避免不足4物料的负例回退建议后恰好付4。未改正式库逻辑、未新增主测试。验证器增加可直接运行的默认类路径/最新addon classes/证据目录。
- 最终证据在 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/run-coverage/`：`closing-prepare.log`（classes/导出成功13s）、`final-verification/script-verifier-result.json`（completed=true，9 compiler passed，2核心脚本executed）、同目录原始log（97 PASS、0 FAIL）、`closing-idea.json`（18 addon Java＋验证器逐文件errorsOnly:false，全部excluded/outside content roots，错误/警告/弱警告unknown）。未修改IDE设置，不能称run代码IDE全级零；此前1921 tests/1007Java为历史正式库证据，本阶段没有重跑完整测试。原生用例已提供World Query、独立外部过滤仓、真实研究盘编码、同机工位网络付款、旧配方跨v2与真实anchor/page检查入口；覆盖矩阵仍明确复杂IData等细分边界及所有N/V待用户实机。按用户最新指示，总体Goal保持暂停。原背景与暂存测试保留，未启动Minecraft/服务端/FML/Bootstrap，未推送。

- 2026-11-11 原生复验交接文档补缺：`crafttweaker.md`原入口仅有待观察表，现补普通crafttweaker loader的完整SDK member/INDEX/IData/snapshot脚本和明确PASS/FAIL标记，并按既有README的169材料/候选/实际编码与运行中退出重进给出精简顺序。源码依据为ZenComponentData、ZenComponentDataMembers、ZenComponentDataMemberMixin及现有ZenRecipeBridgeTest同helper用例；SDK718原生IData.asBool/asInt/asMap、ScriptFile默认loader和GlobalFunctions.print均按本地源码核对。README本身已有准确命令/坐标/数量，未改忽略目录或部署run/scripts。现有VisualExamples装配仅workSlots/recreated scanner，没有普通componentData或FTB/研究/数据库/五网络角色/复杂渲染绑定；局部data脚本每启动重建，不能证明owner保存、同步与动画通过。写前、Git状态及复核依据保存到 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/resumed-goal/native-handoff-review/`。本次只核源码和文档，未新增或运行测试、build、IDE检查或游戏；1921/264和1007Java仍为此前代码门证据。`run/logs/latest.log`仍2026-11-10 21:17，早于本轮，不作新实机证据；整体Goal仍active，用户原生结果未反馈。

- 2026-11-11 CT第四阶段及全树Java验证已精确本地提交：渲染 `8c5ba388`（`8c5ba388ede223e1c85c5ede9e473f8261b2dbf4`）12Java；factory/recipe/JEI `f4b749e5`（`f4b749e5da2cbf40e62903905529a4f70adf818d`）20Java；diagnostics `58fc925f`（`58fc925fafd33a92c52361e6b66bd1a645e1a39a`）7路径。三批39 unique paths无交叠，含38现存Java与1删除；MachineType仅归诊断批。G1–G5已接实际公共Java消费者，当前代码scope已闭合，独立审计未发现其它确证代码缺口。旧“待迁移/实施中”记录均按原时点阅读；总体Goal仍active，等待用户原生验收，未推送、未启动Minecraft/服务器/Bootstrap/FML。
- 渲染在ClientProxy.postInit把资源声明交给原生renderSnapshots/renderer共用MachineRenderBindings，启动phase先关闭再回调，reload不重放；typed/data CSV/data单名/声明动画优先序、四pass、slice/structure、旋转local offset及world Y保持。Basic renderer取准确attachment/完整装配/匹配display代的数据，data身份同时约束draw/hide接受，worker只得冻结名称/坐标/朝向/epoch。真实owner factory用于装配新建和restore，scanner/work host沿owner调用；cooperative factory decorator保留advance/current及unknown输入保证，只有准确codec支持PROCESS才附data。最终fixed/int SAM selection在完整准入前生效，原START/TICK/END物料/FE/PN ledger费用仍按最终并行缩放；simple/addon pool保留原输入策略和准确recipe/codec。JEI options与命名独立page句柄由client event交给原registry，默认页使用原row的概率/long数量，外部UID继续只机器入口。
- 首3项Compiler专项曾有JEI夹具断言失败：query icon身份是一单位，真实显示row为long数量；已仅修夹具，通过真实native tooltip callback和wrapper/pattern输入验证7/9数量。最终 `whole-goal-build-final.log` 含Spotless完整build成功50s；`whole-goal-final-xml/summary.json` 为1921 tests/264 suites，failures/errors/skipped全0。新factory Compiler覆盖真实owner创建、budget yield、SAM准入与准确restore，物料/FE/PN实际支付沿共有ledger的既有行为覆盖；render公开event/冻结worker输入及JEI两次真实registry事件/native布局有覆盖，未称ClientProxy/FML/GPU/HEI实机执行。
- 官方当前735main＋271test＋generated Tags共1007Java逐文件本机get_file_problems(errorsOnly:false)错误/警告/弱警告全零。原1008raw诊断3warnings/5weak warnings，以6窄修和删除无调用私有PreviewAmountText闭合；public流体/十阶/codec/HEI兼容入口全部保留，NBT shadow访问符对齐真实target。全树accepted原始响应与每文件当前SHA绑定，20最后复检全零，38修改源码及generated Tags完整编号读回匹配当前普通bytes；Tags的sourceSets/generate/compile证据独立保留。最终 `whole-goal-mcp-build-final.json` isSuccess:true/problems:[]。没有把1007全树检查说成1007全文读回；真实全文范围为38修改源码＋Tags。Gradle既有vector/弃用与非Java DSL提示不冒充Java诊断。
- 全树精确scope/raw/当前绑定/读回见 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/resumed-goal/full-idea-current/final/`；原日志/XML与MCP build在同级resumed-goal，独立代码审查见goal-completion-audit.md（第三基线历史）及ct-fourth-review.md，阶段归属/最终gate/每次before/result保护在ct-fourth-exact。每次仅临时GIT_INDEX_FILE提交owned paths，再同步这些real-index entries；原staged.patch、未拥有entries/flags、全部工作bytes与5背景raw文件保持。dependencies剥离既已提交4行CT依赖后等同最早背景；原暂存JeiResourceReloadTest、两语言、INDEX.md~均未混入提交。
- SDK718普通data member/IData真实Compiler与同helper已有验证，实际Mixin注入仍须用户重启客户端；owner World sampler、保存/客户端同步、FTB授权/原生数据库与五网络角色、GUI/工具/投影/真实HEI/AE样板和复杂Gecko/Bloom仍待实机。可复验入口为[CT使用与原生复验](crafttweaker.md)及既有run/visual-examples/README.md；忽略示例目录被IDEA拒绝分析，不在1007官方scope，既有示例安装记录不代表本轮已经实际play。

- 2026-11-11 CT第三阶段已完成本轮独立复核、验证及精确本地提交：结构 `d1684042`（`d1684042e57effc78eadf57a875f83e8906656f5`）15Java；高级配方 `1c67c9b3`（`1c67c9b3efc1bb287dde973bdd76777519724e10`）12Java；研究/资源/网络与共享phase `33e09a88`（`33e09a880c69e4d71b71b40a907db2addf97ef2b`）33Java。60 unique owned Java，三清单无交叠；shared DefinitionRegistrations/ScriptRegistrationEvents/CommonProxy仅研究/网络拥有。总体Goal仍active，完整scope独立审计继续；不提前宣称整体完成，未推送、未启动Minecraft/服务器/Bootstrap/FML。
- 结构完整custom/query/Capture→owner采样→detached Facts共用公共Java契约，NBT双侧复制；Template/Slice/composite/offset/displayed传递真实controller，base/旋转local offset与biomeName保持，旧2arg/budget hooks回退。纯计划缓存不跳过callback，query使用进入freshness proof；UNAVAILABLE/采样错误/callback错误仍区分。JSON predicate phase在既有event返回/freeze前dispatch，未知callback不猜材料。SDK718的any类型保留字使脚本需用`Predicate.anyOf(...)`调用OR；Java `any`保留。入口 [CT使用](crafttweaker.md) 及 `ct-custom-structure/scope-and-evidence.md`、`any-alias-repair.md`。
- 高级配方薄桥保留实际RandomOutputPool完整权重、chance及三种attribute operation；CUSTOM输入分配使用detached source/资源数组及原proposal预验，拒重复/超量来源，独立FE用`context.isEnergy`识别。匿名SAM返回明确`as AllocationPortion[]`原生数组；partial资源/FE patch及外部typed requirement/overlay按准确type/path/codec绑定，旧进程和历史revision不按最新名称换闭包，END效果完成前保留。AEKey数量仍AEKey2LongMap/addTo。真实必要行为及最终12源码证据见 `ct-advanced-recipes/final/`。
- 研究/资源/网络沿canonical Java API注册metadata、计算组件、连续阶段/资格/材料/奖励/nonce下载及五种native角色。ResearchWorld与ServerResearch Session启动捕获同一个frozen permission policy，PREPARED下载/磁盘恢复重验准确target/owner/session与来源；已支付义务保留原代恢复，不把续行改成start授权。reward/manual takeover仍用原actor/领取/持久回执协议。网络role读取真正committed计算槽/数据库，并使用原CODEC/persistence barrier；recipe gate按准确对象和priority发布，脚本不能用声明的capacity或UUID替换服务器owner事实。依据见 `ct-research-network/permission-and-phase-audit.md`、`scope.md`。
- 最终实际 `ct-third-build-final.log` 正常build含Spotless成功25s，`ct-third-final-xml/summary.json`准确1918 tests/261 suites，failure/error/skipped全0；修正后ct-third-focused-fixed.log成功15s，同四专项最终XML（从final-xml准确提取）8 tests/4 suites全零；focused-xml与repair-xml保留首轮/中间失败轨迹，未冒充最终全零。首专项失败源及修复证据保留：真实718 `any`语法、独立FE判别/明确typed array，以及旧fixture先缓存primitive caster却未载IData/data扩展；现fixture在首GenericRegistry载实际SDK IData和ExpandAnyDict/ExpandDataStringDict/ExpandInt/ExpandBool/ExpandString，未修改SDK全局caster/equality/array实现、未反射清cache、未增加镜像测试。普通data member/INDEX前阶段采用真实Compiler同helper，实际Mixin注入仍未实机。
- 60Java最终逐文件本机get_file_problems(errorsOnly:false)错误/警告/弱警告全零，无timeout/isError；struct15的 `final-mcp-readback.json`/`source-list.json`/`final-source/`、advanced12的 `final/mcp-final.json`/`readback-final.json`/`ordinary-bytes.json`及research33的 `mcp-final-33-problems-and-full-readback-raw.json`/`owned-final-current-manifest.json`完整读回与当前普通bytes均匹配。`ct-third-mcp-build-final.json` isSuccess:true/problems:[]；Gradle原vector/弃用及非Java DSL弱警告单独保留。独立终审 `ct-third-review.md` 零确证功能gap。证据均从 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/resumed-goal/` 进入，不复跑无变化测试。
- 三提交仅HEAD+各自owned路径临时GIT_INDEX_FILE，随后只同步owned real-index entries。源码/保护/commit parent证明见 `ct-third-exact/approval.json`、`{structures,advanced,research-network}/before.json`及`result.json`：原staged.patch、未owned索引条目/flags和全部当前工作bytes保持；dependencies原背景剥除已提交的4行CT依赖后等同baseline，另四背景raw一致。真实World sampler、FTB/native数据库/网络、SDK注入、原生保存/客户端同步及既列GUI/HEI/视觉验收仍待用户自行重启游戏，真实Compiler与纯行为通过不冒充这些运行结果。

- 2026-11-11 CT第二阶段与普通data实际保存边界已完成本轮复核、验证和精确本地提交：dirty-save `b08e17ef`（`b08e17efed6cb6fd48de85701e3d87258b7532e2`）仅三Java；client variants/updates与SDK桥 `b5543fdc`（`b5543fdca593aada9e8dc41711ec8d8709767d10`）仅十Java＋Mixin profile；typed structure/hatch `b40ed52b`（`b40ed52b89823eaf170d7749403157e4987bf9be`）仅十Java。阶段按3/11/10路径顺序提交，未并行改real index；原5背景、staged.patch、未拥有index entries/flags及全部工作字节保持。总体Goal active，未推送、未启动Minecraft/服务器/Bootstrap/FML。
- 原生dirty-save真实P2：本机MinecraftServer.tick自动save在FML END前，provider保存后清chunk dirty；原TE mark/observe先于当次新work，最后自动保存tick在END写新Data并立即停服时，same-worldTime最后save可跳过。现TE原tick guard后加入Session的一tick native-controller队列，scheduler实际join/network END后取batch并旋转新列表，再按准确server/world/TE与原clock调用markDirty，正常路径仅O本tick控制器；STOP在native最后save前保守全loaded快照标记一次。保留comparator/neighbor回调且当前batch不受重入追加影响；不从worker操作World、不读copy NBT、不消耗sync revision、不提前close或在MAIN-resolve前硬join。WorldEvent.Save在provider之后，未冒充保存前保证。原始字节码、源及最终编译javap见 `resumed-goal/native-save-order/`、`data-dirty-save/final-after-spotless/`。
- 客户端variant从明确本地event私下prepare next snapshot与冻结providers，未install服务器/codec目录；旧key不会重绑新base/source。私有candidate在public register前缓存，保留已绑定后listener异常/重入时的准确事实，无额外显示权限。runtime Updates捕获真正publisher/session/snapshot，共用原Java发布；过期会话/目录准确拒绝，通知失败仍published=true、已发布目录和历史codec不回滚，late key沿原onRegistered/current-owner Ready重发，DECLARED未就绪门保持。普通data INDEX/member/IData转换用真实Zen Parser/Compiler验证；SDK718动态member getter缺可赋值partial，必要单类@Pseudo Mixin仅针对ZenComponentData未知members，保原native成员/expansion与其它type。descriptor/profile和同helper专项已核，实际Mixin注入仍待用户重启，未称原生运行通过；API data仍不依赖CT。
- typed结构/仓室桥复用公共StructureDefinitions→原Template/Slice/pattern/predicates及公共HatchConfigurationUpdates；实际模板/切片与子结构位置、输入/输出独立、十阶、AEKeyType基准/覆写、native units/溢出与用户能源限额保持。startup phase与实际server owner异步request不另建系统，pending/失败不伪称成功。本阶段当时仅typed gates，不替代完整custom-validator；当时后继仍需controller-aware/facts/SAM、JSON predicate phase、weighted RandomOutputPool/full attribute operations/CUSTOM allocation/partial overlay与外部需求/PN绑定、resource/research/network等脚本面。output-only resource+chance及addition/single-source已可声明，不按五个类型名推断全部能力。独立复核入口 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/resumed-goal/ct-second-review.md`、`ct-next-scope-review.md`。
- 最终实际 `ct-second-build-final.log` build（含Spotless）成功42s；`ct-second-final-xml/summary.json` 准确1910 tests/257 suites，failure/error/skipped全0，包含五项真实ZS专项。本阶段23Java及一个Mixin配置最终本机get_file_problems(errorsOnly:false)错误/警告/弱警告全零，完整readback/当前字节与候选一致；不是把前批35和本批23相加成新的unique总数。证据按 `ct-client-updates/`、`ct-structure-hatches/final-after-spotless/`、`data-dirty-save/final-after-spotless/` 进入；`ct-second-mcp-build-final.json` isSuccess:true/problems:[]。精确提交、代码字节及背景保护见 `exact-commits/{data-dirty-save,client-updates,ct-structure-hatches}/result.json`。源码未变化时未重复测试；Gradle既有vector/弃用提示与非Java库配置弱警告单独保留。游戏内真实SDK注入/World保存/网络与视觉验收仍由用户完成，不将逻辑脚本、源/字节码和IDE检查冒充实机。

- 2026-11-11 CT 首批已精确本地提交 `3d73cde9`（完整 hash `3d73cde98ec94d25be9828142d77b709326e195e`，parent `4b3073d4`），仅21 Java＋Gradle2共23路径。功能为可选 CT2 接入、普通 IData/ComponentData 桥、机器/装配声明与明确注册 phase、配方池/资源及多阶段需求、命名 matcher/selector/overlay 的具体不可变绑定、跨脚本声明域与 common manifest 身份声明；复用已有 Java 校验/执行/codec，不新增全局可变回调表。真实 Zen 编译执行验证包含于本次工作区完整构建，未启动游戏。完整 CT 尚未完成：客户端独立 manifest provider、准确服务器 session/局部替换 facade、结构/仓室配置、研究/网络定义及普通 data 的实际脚本用法继续；总体 Goal active。
- 本批已提交35 Java（结构1＋普通data13＋CT21）当前逐文件本机 get_file_problems(errorsOnly:false)错误/警告/弱警告全零，完整 readback/当前字节匹配；最终 `build-final2.log` 与 `final-xml/summary.json` 准确1907 tests/256 suites、failure/error/skipped全0，`mcp-build-final.json` isSuccess:true/problems:[]。CT依赖已由用户正常重新导入；Gradle repository 两条既有非Java DSL弱警告保留，未改IDE设置或把它们计入Java全级零。CT精确候选/代码哈希/提交保护从 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/resumed-goal/exact-commits/ct/result.json` 进入：dependencies只提交 HEAD＋明确4行 CT增量，用户 Lumenized 注释等原背景继续留在working diff；原staged.patch/index条目flags及全部工作字节均保持，Git剩余严格5项背景。未推送；原生客户端/世界/网络与已列视觉实机验收仍待用户，不因源码阶段通过而改为游戏通过。

- 2026-11-11 恢复后的普通 Java 前置已完成本轮实现、独立复核和精确本地提交：`85e27669` 仅 StructureReloadCoordinator 一 Java，`df783f0d` 仅普通数据13 Java。总体 Goal 保持 active，后继 CraftTweaker 继续；未推送、未启动 Minecraft/服务端/Bootstrap/FML。恢复范围、独立同步复核及精确提交证据分别从 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/resumed-goal/scope-audit.md`、`data-review.md`、`exact-commits/{structure,data}/result.json` 进入，逐文件代码哈希和完整工作字节保护见各阶段 before/result。
- 首完整 build 准确1907 tests/256 suites、failure1/error0/skipped0，唯一失败为既有 StructureReloadTest 的 reused-host/late-unload 路径。实际生产原因：enrollLoaded 把 fastutil live MapEntry 放入列表，前项 unloaded 的 remove/shift 使后项 entry 的底层表索引失效，getKey 可为 null 或别的映射；不是 CT 回调或时序夹具故障。现先冻结准确 MachineLifecycle+Loaded 对再删除，并保留当前表 reference 复验。只修生产 Java，未改或放宽旧测试；原失败日志/XML/诊断与最终源码见 `named-definitions/structure-reload-failure/`。
- 普通 ComponentData 不依赖 Zen/IData；锁内操作、NBT 入/出参及 Snapshot 均隔离，真实变更先预检 revision 溢出，不变写入不推进。DataComponents.MACHINE/PROCESS 共用既有机器/进程组件及显式 codec，withProcessData 保留真实 cooperative creation 的 advance/current/result。MachineDataSnapshots 在 joined native owner 边界捕获全部实际 host/slot/process 与普通 data，按引用保留 transfer 身份、拒同 ID/seed 替代，缓存不变组件 NBT、移除死亡引用；客户端只读完整事实，不造运行 MachineInstance。Data 与 Render 为原生 SPacketUpdateTileEntity 的独立 sibling，getUpdateTag 首片、changed 余片及 ChunkWatch 完整重放共用既有有界分片/确认，未成型及无 render view 均可发布数据。普通不变 tick 不重编码/重新分片；render 变动仍可能携带缓存 Data 首片，未宣称全零网络成本。
- 独立复核的五项真实边界已闭合：同客户端 TE 重附使用 joined/watch-local 更高 replay header、canonical 保持且复用冻结 bytes；合法 native 新 generation 提前撤旧 Data，不借同代 Render sequence/view 门；Data 在严格新 generation 可换 per-TE UUID，同代 foreign 仍拒且 Render session 锁保持；初次 watch 先 cold-freeze 再请求 replay；严格升 generation 清旧 revision 域下界，避免 g1/rev500 经新 g2 partial/reset 后误拒 g2/rev1。每片发送仍复验准确源 parts/canonical header 与原玩家连接/watch，poison/乱序/未完成/退休及旧包拒绝保持。两项实际同步测试在原测试内扩展这些行为，未另写 getter/公式或镜像实现测试；完整细节见 data-review。
- 最终实际 `build-final2.log` 的 build（含 Spotless）成功，`final-xml/summary.json` 为1907 tests/256 suites，failure/error/skipped全0。早期普通 core3与注册阶段2的专项5全零；首 Data2+既有 Chunks11专项13/2全零早于全部复核修正，只保留原出处，最终证明以最后完整构建为准。`data-sync/final-after-spotless/` 的14 Java（普通13+结构1）逐文件本机 get_file_problems(errorsOnly:false)错误/警告/弱警告全零，14完整读回匹配当前，完整 source bytes已保存；`mcp-build-final.json` isSuccess:true/problems:[]。Gradle仍有既有vector incubator/弃用提示，未将MCP全级零表述为编译器全零提示。
- 精确提交只使用 HEAD+拥有路径的临时 GIT_INDEX_FILE，提交后只同步拥有 real-index entries；原 staged.patch、未拥有 index entries/flags 和全部当前工作文件 byte 保持。INDEX.md~、原暂存 JeiResourceReloadTest 与两语言4项 raw bytes等同最早 baseline；dependencies 原背景在只剥离4行明确 CT 可选依赖时也逐 byte 一致，当前整个文件和未提交 CT 增量均保持。没有把任何 CT/Gradle/registration 候选混进这两源码提交。
- CT 首批机器/配方声明、IData 桥、注册 phase及名称/manifest 声明域随后已阶段提交 `3d73cde9`，准确范围及保护见本页最新条目。当前35拥有 Java（上述14+CT21）已随最终 build构建及本机全级检查，实际依赖已由用户正常重新导入。named 的配方桥15与其余6 Java当前文本匹配检查证据见 `named-definitions/mcp-ct-imported-*.json` 及 `crafttweaker/final-after-spotless/mcp-and-full-readback.json`；不沿用早期缺 IDE 依赖的诊断作为当前阻塞。Gradle repository 两条既有 DSL 弱警告单独保留，不混入 Java 全级零。客户端独立 manifest provider、准确 session/局部替换 facade、结构/仓室配置、研究/网络定义与普通 data 的实际脚本用法仍是后继；GUI DSL/独立 Modern 不恢复，Applied-Flux 暂缓。真实原生 World/网络/客户端数据读取及全部已列视觉验收仍待用户实机，逻辑序列化与IDE检查不冒充游戏通过。

- 2026-11-11 总体 Goal 已恢复。本轮先读 INDEX/Git，再按需核规格及 PE/PM/PN 源码；范围审计保存到 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/resumed-goal/scope-audit.md`。定义替换 A–E、输入分配、结构并发/计划缓存、仓室重配置/自动 IO 等历史待办已有后继源码，不重新列为当前缺口。本轮不凭类存在或旧测试数量宣称新增行为验证。
- 命名定义与负责代理一致确认：NamedResourceMatcher/SelectiveModifierDescriptor/RecipeOverlayModifierDescriptor 的具体回调可经需求及同 ID 新 RecipeRegistry.Definition/revision/RecipeDefinitionUpdates.replace 重建；RecipeProcessCodecs 的引用及历史 revision 解析保留旧闭包，overlay 仍由宿主显式传准确 descriptor 列表。未发现需要新增全局可变注册表的明确 Java 需求；CT 名称解析留在声明域，运行进程不能按名称取最新闭包。
- 普通 ZSData 保留机器/进程键值 NBT、快照、保存恢复及实际客户端同步效果，核心不依赖 Zen/IData。原 ComponentType、MachineAssembly/MachineComponentCodec 与 RecipeProcessNbt/ProcessComponentCodec 可复用；ComponentData/DataComponents 和 CT 基础候选正在实施，尚未完成本轮交接/检查/构建。控制器现有 joined observe/原生 TE 包/ChunkWatch 可作为真实同步入口，但当前只发送 Display/Render，MachineGuiSnapshot 只有分页状态；需补完整数据、准确 slot/process 身份、revision dirty 发布和失效撤销，不能用候选 codec 或 revision 字段冒充同步完成。
- 本轮范围审计未构建、写或运行测试、调用新的 IDEA 代码检查、启动 Minecraft/Bootstrap/FML、推送或提交。原工作区背景保留；后继验证必须逐文件本机 MCP errorsOnly:false 并记录错误/警告/弱警告。历史暂停事实及先前验证按原日期阅读；当前 Goal 恢复不将用户待实机复验改为已通过。

- 2026-11-10 根据材料仓水桶tooltip截图改为直接复用AE2S原生文案和效果，源码本地提交 `cf27716`，仅GuiResourceHatch一个Java。对照实际GuiMEStorage.renderHoveredToolTip：可清空容器优先drawTooltipWithHeader(Tooltips.getEmptyingTooltip(ButtonToolTips.StoreAction,...))，左右键分别为存入手持物品和存入所含资源；可装填容器沿ButtonToolTips.FillAction、Tooltips.muted/of与TextComponentItemStack显示左键装填。原生富文本/内嵌图标及深灰操作、灰色对象样式均由AE生成，不再调用自有EmptyContainer/FillContainer拼接“倒入材料仓；Shift处理全部容器”长句。操作提示优先于底层资源详情，空光标的名称/类型/数量/容量与图片提示保持；未修改点击、Shift整批、服务端权限或库存逻辑。旧公开翻译枚举/键保留兼容，未改两语言。
- 验证：Spotless/build -x test成功，未新增或运行测试；该最终Java逐文件本机MCP get_file_problems(errorsOnly:false)错误/警告/弱警告全零，完整前后read_file与磁盘一致；MCP build isSuccess:true/problems:[]。Gradle保留既有vector incubator/弃用提示。写前、最终源码、原始MCP与构建日志及精确提交证据在 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/hatch-container-tooltip/`。原依赖/两语言/INDEX.md~字节和原已暂存JeiResourceReloadTest完整patch保持。未启动Minecraft/服务端、Bootstrap/FML或桌面IDE，真实tooltip渲染仍待用户重启复验；未推送，总体Goal保持暂停。

- 2026-11-10 结构JEI空样板已修，源码本地提交 `ac66590`（6Java＋中英各2键），未推送。根因是结构wrapper只登记controller输出检索、Category没有原生材料槽，AE通用处理器因此取得空资源；原PE处理器仅覆盖普通pool。现结构UID为普通样板终端及PEA终端注册同一长数量导入器，准确wrapper提供完整Scene材料快照与控制器×1；普通池原流程保留。
- 完整model.cells排除原点控制器，保留当前settings的切片数量、global与cell选择，不按层/scan/visible或渲染预算样本裁剪。已知空气省略，未知/partial/无真实pick材料拒绝，不写部分样板。无显式选项时按已准备真实表示状态匹配候选，修复默认0缺失但画面显示后续候选时的导入差异。原生pick使用无片层过滤的StructurePickWorld，流体1000mB/格与自动搭建规则一致；显示项先分组，再用AEKey2LongMap/addTo累计完整AEKey/NBT及long数量，溢出预检保留。快照缓存及model/token/场景/世界/资源重载/关闭守门防止旧页导入。
- 保留AE优先级和事件/包链，当前所选材料作为singleton候选，不让书签或网络优先级改变当前选择。新客户端静态事件订阅者StructurePatternOutput监听真实PatternRecipeTransferEvent，仅对结构UID加工输出的控制器副本使用本地化“原名-结构”/“original name-Structure”，其余NBT不变，数量1；名称以导入时语言固定保存。继续事件前后容量预检、事件取消和序列化后再验当前快照，失败前不清终端。独立审查核对实际AE与Cleanroom事件注册/GenericStack long编码链，最终未发现剩余阻塞。
- 可视示例仅改忽略目录run/visual-examples的VisualExamples.java与README：boundary_structure的109个玻璃位置接受GLASS/STAINED_GLASS且GLASS默认，结构标题使用类型本地化名称，原170实体布局不变。示例5源码Java25 javac/jar成功，已安装run/mods/pe_visual_examples-1.0.0-dev.jar，SHA256为179DD3B619CA1895AC4D5374139CB54FC39AA809E0F9BAFA8CEF5E6D20570544；源指纹、安装Jar与构建产物/编译class逐字一致且不夹带库类。README说明完整输入铁57＋玻璃109＋资源仓2＋能源仓1＝169，底/中/顶层仍169；当前JEI候选入口替换整种109，构造器直接点格108+1/右侧双击109，设置独立且导入不读工具NBT。原README误写JEI单格108+1已在冻结前按源码纠正，原证据保留。
- 验证：未新增或运行测试。首必要构建因BUCKET_VOLUME误用FluidRegistry常量失败，改为实际Fluid.BUCKET_VOLUME；其后Spotless/compileTestJava/build -x test成功，默认候选细化后同命令再次成功；compileTestJava只编译已有测试。6Java及两语言本机MCP errorsOnly:false最终错误/警告/弱警告均零，完整前后read_file与磁盘一致，MCP build isSuccess:true/problems:[]。可视示例Java已调用MCP但因run为排除目录被IDE拒绝，不能记全级零；README6条表格弱警告均已由写前证明为既有，完整读回一致，源码正确性另由真实javac编译确认。Gradle仍有既有vector incubator/弃用提示。
- 证据 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/structure-jei-import/` 含validation写前/源码冻结、原始构建失败与最终日志、8文件MCP/全文对比/精确隔离提交，examples写前/更正/最终源码及部署核对，review/final-read-only-review.md。两语言只提交原HEAD＋精确新增后缀，原语言修改、依赖修改、原已暂存JeiResourceReloadTest完整patch及INDEX.md~字节保持。未启动Minecraft/服务器、Bootstrap/FML或桌面IDE；真实终端编码、导入后NBT名称与GL视觉仍待用户重启复验，总体Goal保持暂停。

- 2026-11-10 按用户新要求调整机械构造器，源码本地提交 `2f4cdac`（16Java＋中英各8个新增语言键），未推送。右键不同控制器只绑定，右键已绑定控制器打开，潜行右键绑定并打开；服务器在控制器边界再次校验玩家/准确工具/原容器/世界和权限。两件工具补原生物品使用tooltip。右侧单击材料保持线框，250ms同行双击可选材料在左侧固定面板展开全部候选；固定材料按钮显示完整BOM并展开右侧材料分组。构造器撤去狭窄候选轨和树内候选子列表，原大面板使用6列×8行可滚动原生槽位网格，候选包含当前项；展示库存改用AE原生库存/槽位，避免InventoryBasic把大数量截为64。
- 预览方块替换按准确相对坐标保存CellMaterialSelections，只改当前格；右侧双击模式写全局MaterialSelections并清除该材料全部单格覆盖。显示、投影观察和实际搭建共同消费局部优先选择，朝向变化旋转坐标键；服务器重新验证当前绑定计划的准确格/完整材料候选/朝向，不能借别的目录项授权。未保存默认0继续保留未显式选择语义，已保存0正常生效。最终只读复核补修View每次候选重建重置中间层的问题：首次初始化后保留当前层，仅按含控制器的新范围限位。原GUI切片仍仅预览、服务器构建默认minCount边界保留。
- GUI世界投影采用30,000ms单调时钟期限，关闭界面后仍可显示至到期；移动/旋转/切层不续期。构造器由持久BuilderIdentity和准确绑定关联同一玩家/世界/连接，首次库存NBT同步滞后只允许原ItemStack引用承接；必须手持对应构造器才截获Shift＋滚轮。正向底层→顶层→完整→底层，反向相反，层范围含独立控制器零层；初始采用GUI当前片层或三维完整投影。到期由tick/render撤销意图并释放绘制缓存；既有扩展/命令无限期project API不变。
- 验证：未新增或运行测试，统一Spotless/compileTestJava/build -x test成功，片层保持补修后的同命令再次成功；compileTestJava仅编译现有测试。16Java及两语言逐文件本机IDEA get_file_problems(errorsOnly:false)最终错误/警告/弱警告均零，完整前后read_file与磁盘全文一致；MCP build isSuccess:true/problems:[]。首最终检查在Panel发现冗余return和浮点参数上下文中的整数除法两条警告，调整共享投影成功分支及整数槽位坐标后清零；保留原报告。Gradle日志仍有既有incubator vector和弃用提示，不把IDEA全级零表述为编译器无警告。
- 证据入口 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/builder-ux/`，含三代理before/handoff/冻结源码、root validation/build-*.log、18文件原始MCP及完整读回比较、最终源码快照和精确提交脚本/结果。提交使用隔离索引，语言只提交原HEAD＋本批精确后缀，原有语言修改仍未暂存；原已暂存JeiResourceReloadTest的完整patch、依赖修改及INDEX.md~字节保持。未启动Minecraft/服务端、Bootstrap/FML或桌面IDE；真实GUI/GL和自动搭建仍待用户复验。截图紫黑物品的静态审查确认当前PE/AE2S/Cleanroom pick链返回独立注册物品的meta0，模型注册链存在，本批没有据此宣称新增视觉修复。总体Goal保持暂停。

- 2026-11-10 修复层预览完全空白：Scene把meshes.renderScene与tiles.draw限制在threeDimensional，导致已有层过滤渲染根本未调用；现两模式共用原入口，整机成型模型继续只在三维绘制。独立控制器允许在层模式解析、零层绘制，使用formingModelsVisible避免沿用隐藏的成型控制器状态。PreviewBlockAccess在层模式把隐藏Y层作为空气，恢复切面顶/底面的可见性；原layer缓存失效逻辑不变。
- 层线框在原有2048准备访问预算中建立Y索引，包含内部截面格而非仅三维全局边界；树高亮遵守Y过滤。滑块用sceneBounds而非仅材料bounds，包含独立控制器零层。源码仅改Scene/BlockAccess/Panel三个文件，未改GUI布局、匹配/网络/库存或资源。按用户要求未新增测试、未执行测试；Spotless、compileTestJava/build -x test通过，最终控制器显示细化后的build -x test也通过。3Java本机MCP errorsOnly:false错误/警告/弱警告均零、完整源码读回一致；MCP build isSuccess:true/problems:[]。
- 写前、冻结源码、原日志、MCP/读回及源码复核在 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/preview-layer/`。背景依赖、两语言、原暂存JeiResourceReloadTest及INDEX.md~字节/索引保持。未启动Minecraft/服务端、Bootstrap/FML或桌面IDE，真实GL层画面待用户复验。源码已本地提交 `edfff6b`，未推送，总体Goal仍暂停。

- 2026-11-10 按用户截图修复结构预览与构建器：Panel/Tree原先将state meta直接当物品damage，服务器payment另用damageDropped；现三处均沿StructurePickWorld调用原生getPickBlock，保留完整state/properties、独立代表state/TE与作者tile NBT，不扫描meta、不反射、不替换真实方块；支付核对实际item/meta/tag。原非物品流体付款保留。
- 左侧物品通过本地展示Slot调用实际宿主drawSlot（保留AE覆写）；HEI RecipesGui是GuiScreen，使用其正常原生RenderItem/overlay。原GuiScreenPreviewMixin增加renderToolTip桥，独立GUI/构建器/HEI均消费正常物品tooltip与Forge事件，撤去物品上的自定义Requirement/Key提示。候选与材料各自滚动、裁剪和命中，列表滚轮不传给相机，当前代表保持固定。
- 相机back向量pitch的Y分量与GL绘制逆矩阵相反已更正；原准备预算内建立section粗筛，按同一射线原生collisionRayTrace取最近实际命中。悬停与点击共用该路径，hover与selected均用原生selected bounding box、较粗亮线及关闭深度测试/写入；换格直接切换，同格重复点击不清空，空画布清选。原代次、owner、可见性及准确cell身份门保持。
- 验证轨迹：首编译通过；首专项65/7仅新增代数断言错误1项，修正断言后65/7全零；其后完整1903 tests/253 suites全零。用户随后要求不对静态可推断内容写测试，已撤去全部5个新增静态用例及新增测试类，最终仅更新既有controller点击选择测试的预期，没有新增测试方法。最终 `spotlessApply compileTestJava build -x test` 通过，未在删静态用例后重复执行测试；不得把此前1903计作最终保留测试数。17个最终Java本机MCP errorsOnly:false错误/警告/弱警告全零、完整源码读回匹配；MCP build isSuccess:true/problems:[]。原检查发现限定符、旧未用helper及匿名provider等诊断均已精确修正。
- 原日志/XML、写前、full-tested/verified-final快照、17Java原始MCP及本次源码复核在 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/preview-native-items/`。用户依赖/两语言/原暂存JeiResourceReloadTest/INDEX.md~的字节与索引保持；未启动Minecraft/服务端/Bootstrap/FML或原生Block/Item测试初始化，未操作桌面IDE。真实GL线框、HEI原生提示、模组pick hook与实际搭建仍待用户重启客户端复验，不能以资源重载应用新增Mixin方法。源码已本地提交 `a1aa5f1`，未推送，总体Goal保持暂停。

- 2026-11-10 用户新要求“输入/输出/交互仓破坏时按AE掉出材料”已实现并验证。此前ResourceHatchBlockEntity没有实现AE的addAdditionalDrops，HatchBlock仅把全部库存写入方块物品；现由ResourceHatchBlock的专用itemDropData保存空Input/Output及原配置，ResourceHatchBlockEntity接入AEBaseTileBlock/WrenchHook实际共用的附加掉落入口。普通AEItemKey掉物品堆，大数量和非物品资源使用AE原生资源包；提前避开AEItemKey的500列表上限和amount+stackSize-1溢出，不截断long或合并两侧同key溢出。独立能源仓的掉落数据不改。
- BufferedResourceHatch在既有两侧有序锁中永久退休；SlottedResourceBuffer单独标记destruction，与普通卸载invalidate区分。无活动token时交付准确totals并清槽，重复回调不再生成库存；有活动token时保留原journal直到最后complete/rollback，覆盖输入退款、输出撤销和外部部分结算。旧snapshot/capability当场失效，后续余额仅交给已捕获的销毁回调；worker结算不访问世界，在物理锁/fence退出后安排服务器线程沿AE Platform.spawnDrops交付。
- 新增8项纯行为回归，覆盖三方向、多类型、两侧同key各Long.MAX_VALUE、重复掉落/旧引用、settings-only物品再放置、pending输入拒绝apply、applied输入complete/rollback、临时输出两种终结、最后token责任、外部partial receipt及worker/回入。专项49 tests/7 suites、最终 `gradlew.bat spotlessApply build --console=plain` 1898 tests/252 suites，失败/错误/跳过均零、staleXml=[]。7Java逐文件本机MCP errorsOnly:false的错误/警告/弱警告全零，完整源码规范化读回匹配；MCP build isSuccess:true/problems:[]。原测试一处nullable警告修正后补检，证据保留。背景依赖/两语言/原暂存JeiResourceReloadTest/INDEX.md~字节与索引保持。
- 写前、冻结源码、各轮原日志/XML、逐文件MCP/读回、构建与源码审查在 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/hatch-drops/`；未启动Minecraft/服务端或Bootstrap/FML/native Item/Block测试初始化。正常破坏、创造、爆炸和扳手路径按本地AE源码核对，真实实体生成及资源包拾取仍待用户复验。源码已本地提交 `5f87ce7`，未推送，总体Goal仍暂停。

- 2026-11-10 接续上一对话完成 JEI 静态回退、结构声明同源显示和仓室退出提示三项修复。JEI category 的默认量测、初始 wrapper 和 query identity 使用同一个 descriptions Snapshot；静态复用限定 recipe/provider 对象身份，默认页仍 prepareUpdate，旧 opaque 自定义页只在准确 pool/description/已确认 page Data 不变时沿原 factory；资源重建回到原 local baseline，managed declaration、失效 epoch、token 和原生确认门均保留。`Display was not measured for this category` 的保护断言没有移除。
- 具体 blocks/state、NBT 与组合谓词现在保存声明事实并派生 intrinsic display，Pattern → Template/Slice → Definition/准确 Node → codec → 预览与构建器同源消费；显式逐格覆盖继续优先。完整 state properties 与浅 NBT 分开传输和生成材料键，未独立注册的同 ID 子结构按对象身份保留；codec v2 含 node displays/complete/properties，真实手写 v1 字节 fixture 验证旧字段读回。未知 matcher 不执行推断，非零 offset 不冒充当前格材料；未决投影 complete=false，观察为 UNKNOWN，构建器跳过并提示，非法 properties 安全拒绝。原有显式完整 NBT 展示的构建器仍只放 blockstate，不新增 TileNBT 写入能力。
- 窄审发现并修复两项额外边界：独立 `nbt(empty)` 仍要求 TILE_NBT 存在，不能被抹成可匹配的无约束显示；宽 OR/author options 在创建搜索 continuation 前扣展开额度，不能只限制 pop 次数而先分配巨大 frontier。新增纯行为分别覆盖无/有空方块实体的真实 matcher 结果，以及共享 1000 臂 OR 的 1000 次组合在预算耗尽时保留明确 partial seed。hard material 支持检查保持，不把已知矛盾当作未决候选。
- resource/energy 两物品提示先检查真实客户端 owner，非 owner 不查询 ClientProxy actor 或 connection；完整 EffectiveProfile/资源 legacy 数量继续经纯物品解析显示，缺目标时使用现有 AwaitingConfiguration。原 actor 线程门不变。GuiNumbers 将可变 US NumberFormat/DecimalFormat 改为每线程实例，新测试以八线程各1000轮直接覆盖实际 grouped/compact 与 long 边界。
- 验证已执行：首轮联合专项109 tests/15 suites、首轮完整1888/251；空NBT修正专项43/5；最终 `gradlew.bat spotlessApply build --console=plain` 为1890 tests/251 suites，全部0 failures/errors/skipped，staleXml=[]。33 Java（含保留背景 JeiResourceReloadTest）逐文件本机MCP `errorsOnly:false` 的ERROR/WARNING/WEAK_WARNING均零，完整项目源码读回与磁盘文本一致；MCP build `isSuccess:true/problems:[]`。原始日志、各轮XML、MCP响应、规范化读回核验、写前/最终源码和背景索引证明在 build 外 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/preview-fixes/resumed-validation/`；独立复核在同级 `audit/`。背景依赖、两语言、原暂存JeiResourceReloadTest与INDEX.md~的磁盘字节及暂存状态保持。
- 五个可视示例源码已使用当前主工程输出和已导出开发 classpath重新编译，构建记录 `visual-examples-result.json` 证实 installed=true，更新 `run/mods/pe_visual_examples-1.0.0-dev.jar`；示例无需新增第二套显示注册。源码已本地提交 `35de846`，未推送。未启动 Minecraft 客户端/服务端或 Bootstrap/FML 初始化；真实 HEI、GL/World/注册表、工具建造及 Forge shutdown 仍待用户复验。总体 Goal 保持暂停，本轮只完成另行授权的缺陷修复。

- 2026-11-10 新粘贴日志确认关世界线程缺陷，未修源码/运行新构建：`MinecraftServer.run→handleServerStopped→GameData.revertToFrozen/fireRemapEvent→ForgeModContainer.mappingChanged→reloadSearchTrees→populateSearchTreeManager→ItemStack.getTooltip→HatchItemTooltip.authoritative→ClientProxy.hatchConfigurations` 在 Server thread 抛 client-owner IllegalStateException。物理客户端的 SideOnly 不保证每次 tooltip 都在 Client thread；resource/energy 两入口都无条件query同步配置。HatchItemProfiles 的 NBT/配置解析无需 world/tile；HatchConfig 的各配置query只读一次volatile immutable State，可以作为明确的无权威安全路径，不能把默认伪称服务器事实或取消客户端actor门。异常出现在17:58退出，17:40缺declaration key只是另一路警告，不能把退出错误当作此前JEI/空框共同根因。相关源从63518f6至当前无差异，原用户日志保存在build外 `preview-empty-diagnosis/user-tooltip-shutdown.log`。三项确认缺陷均待实现修复，总体Goal保持暂停。

- 2026-11-10 用户反馈“预览mod配方全部消失、结构只有控制器和线框”已只读确认，尚未修源码/重编示例/运行新验证。JEI：`PrototypeJeiPlugin` 的 localStaticBaseline 使用 `RecipeJeiDisplays.frozenCopy()`，仅 provider 无 descriptions；该基线的 snapshot 虽复制缓存仍为空，生成新 display。原 AutoLayout data 按 registration display 引用键量测，STATIC initialPagesMatch 只检 pool 后 initialUpdates 复用旧量测，构造器209查新对象失败；rejectGeneration 撤 token 并隐藏全部旧/候选池wrapper。这是 PE 静态回退缺陷；server gen0/keynull 发 declarationRequired=false 本应允许静态，missing-key警告本身不能定因。
- 结构：可视示例全部沿 `VisualExamples.install` 调用 shape-only runtime structure 注册，`StructureDefinition(shape)` 的 displays 默认为空；catalog/预览保留 positions/bounds，但无可绘方块表示，只剩未知线框和独立controller anchor。匹配结构实际有内容，缺的是显示映射。现装示例Jar及五源码与其 build-result 来源一致，最近日志运行 PE@63518f6，与当前 relevant JEI/结构文件无差异；不是把旧游戏当成已验证新仓室修复。具体链与出处在 build外 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/preview-empty-diagnosis/`。总体Goal保持paused，后续优先修这两项并补真实同代描述/测量行为覆盖，不用此前1872测试代表本次实机链通过。

- 2026-11-10 仓室颜色/物品发暗单项反馈已修复，源码本地提交 `16640be`，未推送；总体 Goal 仍暂停，未继续命名回调/ZSData/CT。现场未 Lumenized 日志有30次未知 BLOOM 元数据错误，CTM回退无light/专层的普通纹理；原发光面shade=true使item仍参加方向漫反射。现44模型/52发光元素shade=false且外壳先绘制、30自有metadata布尔标记经精确typed CTM optional Mixin：真实BLOOM存在原对象不变，否则deepCopy仅改layer为CUTOUT，保light15。共享HatchBlock CUTOUT保plain Forge alpha测试，不变opaque/fullCube/存储行为。全部163PNG、6动画、UV/几何/credit/父链/普通外壳AO保持，独立逐字段审查通过。
- 本次fresh专项4 tests/1 suite、完整build（含Spotless）1872 tests/248 suites，0 failures/errors/skipped；4Java+Mixin配置5文件本机MCP errorsOnly:false全级零、完整首读/读回匹配，MCP build成功。79源码/资源当前bytes仍等同构建前snapshot，5项背景（含用户Gradle依赖修改）bytes保持；没有Minecraft、Bootstrap/FML或native GL运行。新原日志/XML/MCP及before/after来自build外 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/hatch-model-parity/`，实机重启后验收无CTM/仅CTM/加Lumenized组合；不能仅F3+T应用新Mixin。

- 2026-11-10 定义替换 A–E、已有 JEI 页面绑定和 AE 网络包结构完成本轮实现与验证，源码已本地提交 `644e710`，未推送。新的工作区专项 67 tests/12 suites、完整 build（含 Spotless）1868 tests/247 suites，全零；67 Java 本机 MCP `errorsOnly:false` 的错误/警告/弱警告均零，完整读回匹配当前源码，MCP build `isSuccess:true/problems:[]`。新原始日志/XML/检查索引在 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/unified-final/`，root 八文件记录在 `parent-final-mcp`，网络七文件 CRLF 后记录在 `network-ae-layout/mcp-after-crlf-seven.json`。完整计数来自本次 XML，包含保留的原有未跟踪测试；没有执行 Minecraft、Bootstrap/FML 或原生客户端调度。
- 同 ID 定义替换保持 canonical 池 priority/机器反查、旧进程和历史 codec；扫描同代验证和实际 scheduler/server session/PN 共同发布边界已接线。远端只传显式声明身份及 revision；客户端本地声明独立、分片/重连/冲突/重试拒旧、原生 JEI 查询映射确认后才激活显示 token。缺少声明明确未就绪；仅未连接本地或服务器明确 STATIC notice 可显示首个本地静态基线。详情见 [定义替换](recipe-definition-replacement.md)。
- 用户新增已有 JEI 页面规则由主代理完成：`RecipePool.hasExistingJeiPage()` 与 `existingJeiPageId()`；默认/简单池 freeze 和替换保留设置。有有效已注册 UID 时不建本池 category/wrapper/transfer，仅将池的机器注册为该 UID 的 catalyst；所有插件完成后解析 late UID，空/未知 ID 回退自有页，明确禁用的分类保持禁用。新增三项实际流程测试，覆盖 late 注册、fallback 和双池 canonical 替换/机器绑定。
- 网络包按真实 AE2S 结构：三个包位于 `network/clientbound`，通过 AE 的 final from/toBytes 和 protected read/write；统一 handler 捕获接收连接，委托 AE 唯一 owner 调度，再核连接身份和原 session/manager 门；`InitNetwork` 集中注册/发送，原 0/1/2 discriminator 和协议体保持。IDEA 和纯行为证据不代表原生 Minecraft scheduler 已实机运行。
- 用户确认手动清理 build/.idea，原阶段 before/日志/XML 已丢失。A/B 最初 106/14 的容量夹具失败及随后 132/18 全零仅有会话历史，本次 fresh 完整结果覆盖最终源；recovery 的现树备份不冒充最早 before。Git 已前进到用户提交 `b2dee38 spotless`，Gradle TaskProvider 修复及之前大量已落实现包含于该基线。本批只提交可归属增量，保留两语言文案、`JeiResourceReloadTest` 和 `INDEX.md~` 背景。下列旧记录按发生时点阅读，旧 stage 路径可能已不存在。

- 仓室/结构批次的共享文档已按三方增量本地提交 `0aa0fd4`（三源码阶段为e35604e/2c55f70/812c0f9）。独立docs-only工具及3文档候选通过窄审，Markdown编译/测试明确不适用，原暂存patch、flags和工作字节保留。随后已解除新阶段源码门：high开始定义替换A的稳定可选resolver/目录Snapshot与Prepared/真实工位持久边界，max复核合同；初始before与方案见 `build/staging/definition-replacement/registry-versioning/`，共享文档新阶段写前见同级 `shared-before/`。A目前在实施，未运行新验证或提交，不能把旧1814/237当作其通过证据；B/C/D/E仍是明确后继工作。

- 本批三个阶段已精确本地提交：`e35604e` 结构纯计划缓存、`2c55f70` 仓室profile/重配置/实际自动IO、`812c0f9` 逻辑大槽窗口/禁用滑块及能源输入链。共79路径/73Java，工作区完整构建1814 tests/237 suites全零，73Java及两语言最终本机errorsOnly:false全级零、全文读回匹配，MCP build成功。各阶段候选已编译并独立审查；后继HEAD重新生成core/window，源码候选逐byte等同已编译版本，仅core一处测试时序说明文字窄修，不重复无变化编译。每次提交均确认index已协调、原暂存patch/flags/工作字节不变，无恢复待办。未推送。准确候选与提交保护见continued-java-plan/exact-commit-preparation的resumed-final-1/cache、resumed-core-final-3/core、resumed-window-final-4/window；恢复stage最终报告和日志为统一入口。原未跟踪JeiResourceReloadTest相对03:15旧保护基线的差异早于本线程起点，当前字节已保留并单独记录，未回退旧基线。

- 本批最终完整验证已运行：`run-resumed-full.py`正常Gradle `spotlessApply build --rerun-tasks`，1814 tests/237 suites、0 failures/errors/skipped、staleXml=[]、formatChanged=[]；73Java当前字节与构建保存sources一致。此前helper-only 10 tests/1 suite全零；203/37的唯一失败经独立核实为每tick四槽轮转时序夹具，保留生产预算，在第二tick断言原3数量并证明缓存立即刷新，未放宽最终结果。最终MCP build isSuccess:true/problems:[]；两语言逐文件errorsOnly:false全级零、完整读回匹配。core49Java和窗口13Java最终证据已冻结，cache11Java正补当前格式对应证据；原始日志/XML、MCP构建与语言结果均位于 `build/staging/chat-goal-recovery-2026-11-10/`。阶段精确提交尚待最终检查/专题冻结；未推送、未启动游戏。

- 本轮仓室联合验证已真实执行两次：`focused-resumed`在MachineHatches静态前向引用处失败，最小类名限定修复后`focused-resumed-repair1`主代码编译通过，但两份背景network测试的字段前向引用阻止compileTestJava。两轮均0 tests/0 suites，所有旧XML标记stale，未冒充测试通过；原日志/摘要保存在恢复stage。core补真实TE限额setter回入、两侧先预检后发布，helper的精确R预留P1已二审成立，使用真实LV1配置及partial/holds回归。邻居替换与同TE库存内容变化的generic旧队列延迟P2继续修复，保持公平遍历和每tick最多一次snapshot；当前未完整验证/提交。

- 恢复后续轮继续推进，上一轮属有效进展：现有窗口14 owned已冻结，禁用滑块静态核对覆盖全部十阶原预留轨道，FE输入允许-1并在服务端拒绝无效低值；core能源-1/0、真实basis/槽位文案、坏存档及服务器配置同步42 Java全级MCP/全文读回通过，max独立源码复核无新增确定问题。三代理句柄均重新核对为running。自动IO未实际执行的原因已确认是缺少邻居消费者；使用已有TE tick及AE外部策略，正补原生预留的精确partial终结以抵御正常回调重入，并以每TE轮转游标避免大槽全仓扫描。当前新传输源码尚未冻结或统一运行测试，不以旧完整测试计数为其通过证据。

- 2026-11-10 新对话恢复：已读取上一对话 `01a1be84-51c8-77c3-a2a0-d6ed5a834138` 的分页消息记录，并从其本地会话 goal 事件找回原文；用户已亲自开启当前 goal，核对为 active、无 token 预算。接续 HEAD `92c2566`，工作区850修改/39未跟踪及1暂存许可证删除均保留。原交接末尾遗漏的最新指令已补回：不足滚动时仍显示禁用滑块、修复材料/能源自动输入输出并默认关闭、能源限制默认-1（0禁止、-1无限制）。当前由high核心/high窗口/max只读审计接续，保留阶段最早before；当前构建和提交尚未完成，不把旧测试视为新源码证据。恢复记录 `build/staging/chat-goal-recovery-2026-11-10/`。

- 2026-11-10 当前批次联合专项169 tests/23 suites全零（含缓存11新增、窗口8项及仓室初版9项）；结构缓存独立复核未发现确定缺陷。仓室核心独立复核3项P2为合法槽位被压实、线程校验前修改请求、现代NBT缺字段回落，均已修复并经二次审查关闭，新增7项行为回归。修复专项65 tests/12 suites出现1个请求测试失败：请求提取60FE实际受LV1每次32限制，余额68拒绝缩容正确；只修测试为32+28并验证中间拒绝，生产未改，待重跑。窗口独立复核4项P2正在修复，不以此前8项通过代替。原始结果见 `build/staging/continued-java-plan/{focused-first-results,focused-repair-results}`；所有最终验证/提交尚未完成。

- 2026-11-10 后继 Java 阶段已启动：纯结构计划/朝向复用由原结构代理实施，独立审查已明确共享实例并发安全、并发 miss 可重复计算和首真实 tick 的原语义；新源码写前/归属入口 `build/staging/structure-plan-cache/`。仓室安全重配置独立审查已确认 clearRemoved 的FE截断、旧fence作用域与新context初始化分段、原动态槽数及不对称侧适配四项更正，并已授权实施。81只是默认布局；PE当前原生signed-short窗口限制仍需对照PM实际VarInt链，不能自动收缩为新公开上限。局部定义替换仍是待独立复核方案，未授权实施。两个源码阶段均未验证/提交，Java完整后再接CT。共享文档本轮 earliest before 为 `build/staging/continued-java-plan/before/`。
- 2026-11-10 总 goal 恢复后的三项 Java 缺口已实现并通过统一验证，已精确本地提交：输入 `b49f62c`、结构并发 `239b52d`、网络参与者 `ad8c584`。输入来源策略恢复 SPLITTABLE/SINGLE_SOURCE/CUSTOM，覆盖资源/FE、扫描与概率预检、同步/预算/overlay；同 key 独立投影保留。CUSTOM 提供稳定事实身份、初始完整 AEKey 余额及当前余量，真实上下文/锁/授权仍独立校验。ImmutableResourceAmounts 共享不可写 entry 实现，预算 builder 逐项 addTo，build O(1) 转移所有权；原生全仓提取模拟用 totals−holds 的已有索引。专题 [输入来源分配](input-allocation.md)，首 before/复核/专项见 `build/staging/input-allocation-policy/`。
- 跨控制器周期检查接入原 scheduler 相邻 FIFO 批次，按 workerThreads 限宽，同 owner 不同批；原生端口读取与 matcher 均并发。全批实际退出后关闭原窗口，所有 owner 完成回调结束后才准备下一轮；每个 job 独立 deadline，短任务不借用同批长 deadline。首真实 tick 及完整发布复核保留。新增 10 项行为测试，入口 `build/staging/structure-parallel-reuse/`。纯结构计划/朝向复用尚未实施；方案已独立复核，后继明确共享实例并发安全、并发 miss 可重复构建及首检 COOPERATIVE/STRICT 语义。
- PN 外部参与者接入默认服务器 refresh：准确注册句柄、活动/owner-team/version 快照、供给与工作/来源声明，共享整机 lease/向量预算、原工作 plan/commit/cancel/幂等及跨代补偿。UNKNOWN 保留责任；已关闭 runtime 的后继补偿仍必须收束，首次授权复验异常与原工作取消共用故障路径。17 项行为测试，专题 [网络参与者](network-participants.md)，证据 `build/staging/network-participants/`。
- 统一首轮 compileJava 暴露三处 ResourceRequirement record 解构漏适配，已修并补关联行为验证。第二轮实际 1744 tests/224 suites 有 5 个输入测试失败；修复测试中执行后重设预算、清理推进不足及资源实体依赖未初始化 AEConfig 的夹具问题。4096 槽稀疏测试按真实各阶段计费调整总 guard，每次仍为 1 unit、空槽访问≤1，余额/异常断言未放松，生产预算未修改；临时 StackWalker 已删除。资源保存/退休由已有 BufferedResourceHatch 验证，不冒充完整资源 TE 或游戏生命周期证据。专项最终 111 tests/11 suites 全零，所有失败、实际步数和原始日志/XML保留在 `input-allocation-policy/test-runs/`。
- 最终统一 `spotlessApply build --rerun-tasks` 仅格式化拥有的 37 Java（实际无新格式变化），1744 tests/224 suites，0 failures/errors/skipped，所有 XML 均为本轮生成。36 Java 主代理逐文件本机 read_file→get_file_problems(errorsOnly:false)，InputAllocationTest 末次由所属代理检查；全级零、完整读回与磁盘一致。MCP build isSuccess:true/problems:[]。完整构建/检查证据位于 `build/staging/resumed-goal-plan/unified/`；精确候选/背景保护/提交从同级 `exact-commit-preparation/` 进入。未启动 Minecraft/服务端/Bootstrap/FML，未推送。
- CT 只读计划已核对 PM 实际 Zen 注册与加载链，PN 无已注册 Zen 面。尚缺安全仓室重配置及已加载 TE 传播、局部定义替换边界；ZSData 可由普通桥接组件与已有 codec 承载，不另造核心框架。先完成 Java 后接 CT，Applied-Flux 暂缓。RESCAN/isCore 在 PM 创建时被丢弃，不虚构原有效语义。
- 三阶段精确候选已另行编译并经独立 max 复核；41 路径首 before/缺席证明、成员顺序、注释/import 与实际 tree delta 对齐。后两阶段基于新 HEAD 重建，candidate 字节与已审查编译版本完全一致。提交保护证实原暂存 patch 及所有工作文件字节不变；两次索引缓存并发变化在提交前安全中止，确认 HEAD/entry/flag/暂存及工作字节未变后重试成功，审计记录保留。
- 用户已回复两件工具“尚未复验”；全部游戏视觉/实际交互仍为待验收，新 GUI 反馈优先，继续已恢复总目标。

- 2026-11-10 两件工具实际无法打开：日志已定位ContainerStructureTool将AE动作最大消息设为32768，但API允许范围0..16384，构造即抛异常。改用AE默认注册重载；原始多次异常保留在build/staging/pm-tool-gui-parity/runtime-before.log，不再把已有GUI类当作运行通过。
- 继续逐项对照PM原Scanner/BuildInstrument UI及TreeDiagram：补世界端点/选区/小范围方块轮廓，指南针34px/中央加号/阴影，原点重设关闭自动识别、朝向重设不立即重扫；树平移初始化/边界、节点高亮、材料排序/颜色/命中矩形、原连接线和无数据状态。撤去原PM没有的任务/进度/树整行附加tooltip。124张原纹理仍逐字节一致。大选区改为原完整外表面，六面惰性迭代每帧4096读取，替代会漏方块的稀疏采样。
- 验证：完整1694 tests/221 suites全零；末次命名静态迭代器清理后的5项专项/build通过。10 Java及两语言本机errorsOnly:false全级零、全文读回与磁盘一致，MCP build成功。IDE旧缓存曾仍报已修复case block，经read_file实际刷新后全零；迭代器匿名/非static返回诊断已改具名static类，无压制检查。日志/XML/写前/原资源证据及精确提交均在build/staging/pm-tool-gui-parity。未启动游戏，真实视觉仍待用户重新运行客户端复验。
- 用户已恢复总goal并要求本块完成后返回后续目标；本阶段本地提交后继续剩余Java能力迁移/核对，复验反馈优先处理。其他背景和原暂存许可证删除、INDEX.md~、未跟踪JeiResourceReloadTest全部保留，不推送。


- 2026-11-09 JEI/控制器连续实机反馈：删除“适用机器”标题、悬停/选择面板，保留原生控制器催化剂、独立结构预览和静态绑定API。按PM JeiPanelRuntime/JeiBackgroundSpec恢复jei_base原PNG/2px九宫格背景，完整4×4双侧材料框保留，文字/图标/页脚让出边框。物品与GenericStack非物品共用阶段＋消耗/产出＋数量提示，去掉每单位1和独立阶段行，概率随role分开；候选/检查点与样板Tick语义保留。
- 控制器第二页漏槽定位为原代码只处理AppEngSlot，而AE玩家槽是普通Slot。现以PlayerSlot页状态控制可见性与插入/取出，服务端PAGE验证和slotClick门控同向生效，原27＋9布局与物品保持。按PM DefaultMachineUI确认第二页仅为扩展内容区。没有启动游戏，不以纯测试证明视觉完全一致。
- 验证：39 tests/10 suites专项，完整1693 tests/221 suites零失败/错误/跳过；12 Java及两语言本机get_file_problems(errorsOnly:false)全级零，最终MCP build成功。初版测试空格差异失败及传null的测试调用警告均已修正，日志保留。代码/语言、原背景字节、日志/XML、本机报告和精确提交入口build/staging/jei-catalyst-only。其他工作区背景、用户原暂存许可证删除、INDEX.md~与未跟踪JeiResourceReloadTest保留。
- 用户又指出两件结构工具GUI无法打开并要求完全迁移。后续日志已定位ContainerStructureTool显式32768动作上限超过AE16384导致创建即失败；GUI源码存在不能当作已可运行证据。该独立后续修复从build/staging/pm-tool-gui-parity恢复，未列为本阶段完成；其余代理/总goal保持暂停。


- 2026-11-09 能量JEI截图复核：找到PM的io_test_jei.zs，自定义176×130布局显式使用18×18电池；DefaultJeiMachineLayout首个能量节点显式选1×3，之前仅从renderer默认值判断“默认文字”的表述已更正。当前默认页电池与原空/满图和输入/输出LED四图逐字节一致，仍按此前双侧4×4与完整说明要求排布。本次修正能量ingredient的交互区域，从整行说明收回实际18×18图标。随后按用户截图删除所有常驻说明文字及箭头加工时间的重复悬停提示；原生电池/材料和有用途的按钮提示保留。既有多页测试更新为验证说明/箭头不再返回重复tooltip，全文绘制及按字体扩展高度仍保留。13 tests/3 suites全零，build成功，2 Java本机errorsOnly:false全级零，MCP build成功。证据build/staging/jei-energy-hitbox；未启动游戏，仍不宣称整个布局与截图一致。

- 2026-11-09 PM 工具/光照与 JEI 能量：主代理补入范围结构选择器、机械构建器，原模型及 124 张 PNG 原字节复用，AEBaseGui 保留 PM 原控件坐标、树/预览/按钮/提示。扫描选区、自动/手动原点和 24 朝向、当前 JSON 导出/唯一 id；构建器真实服务端建造/拆卸、材料/流体扣还、绑定失效、暂停/恢复与 Forge 事件已接线。原 PM 无导出算法的开关保留 UI/NBT，不冒充新功能。入口 [结构工具](structure-tools.md)。
- 控制器旋转按真实 VertexFormat 转 POSITION/NORMAL，保留 UV/tint/sprite/diffuse；光照 face 与剔除桶分别旋转，null 桶不迁入方向桶，90°整轴旋转避免浮点漂移。四项模型测试通过。JEI 恢复 PM 的独立能量 ingredient：列表红石/荧石、方向×一次/逐 tick 四条目、数量无关查询索引、配方能源说明上的透明提示/检索槽；原材料 GenericStack 及样板导入分组保持。
- CleanMix 的 implementation 关闭 transitive，注解处理器声明保留。dependencyInsight 原证据为 Gson 2.2.4 经 CleanMix 进入 testRuntimeClasspath；修复后实际测试 classpath 加载 gson 2.14.0，并以同一 classpath 成功调用 JsonParser.parseString。未通过游戏初始化规避依赖问题，未启动客户端；用户再次 runClient 的实际结果仍待复验。
- 验证：光照专项4项、工具/光照专项11项、JEI能量合并专项10项均通过；完整 full-final 为 1693 tests / 221 suites，零失败/错误/跳过。最后 JEI 空值注解与 Renderer record 调整后两项专项和 build 成功；33 Java、两语言和 dependencies.gradle 本机 get_file_problems(errorsOnly:false) 全零，无超时，最终 MCP build isSuccess:true/problems:[]。首轮旧Gson NoSuchMethodError、早期编译修复及 IDEA 警告保留原证据；最终日志、XML与报告在 build/staging/pm-tools-and-lighting。
- 本阶段用 before→final 增量生成独立提交候选，保留用户原暂存 PM 许可证删除、docs/INDEX.md~、未跟踪 JeiResourceReloadTest 与其他背景修改。精确提交及工作字节保护记录从 stage/exact-commit 进入。未推送、未启动 Minecraft/服务端/Bootstrap/FML；工具视觉/真实建造、旋转光照及 JEI 查询仍待用户复验，其他代理和总 goal 继续暂停。


- 2026-11-09 默认JEI页修复：仅材料分页；两侧各16个PM空槽背景独立于ingredient数量绘制；说明不截断、不另开页，按实际Minecraft字体换行与池内最大高度扩展Y，能源图标与多行文字取较高者，页脚点击/悬停/滚轮同步。移除默认Definition/Runtime技术介绍；加工时间只画一次且参与换行，阶段/概率/候选/FE文案参考MMCE。GenericStack、同槽轮播、Tick×duration和全量样板导入保持。专项33 tests/8 suites、正常完整build的1682 tests/217 suites全部零失败/错误/跳过；12 Java及两语言的本机errorsOnly:false错误/警告/弱警告全零，MCP build成功。首次旧标签边界断言失败、固定参数清理遗漏导致编译失败、两份新Java行尾格式检查失败均修正并保留原记录。原有未跟踪JeiResourceReloadTest只适配无游戏字体fixture并保留未跟踪状态，不混入本地提交；用户原暂存删除和其他背景均保护。写前、日志/XML、本机MCP及精确提交在build/staging/jei-default-layout，未启动游戏。

- 2026-11-09 交互仓/升级槽反馈：逐张检查42张原图，删除所有材料/能源仓的独立装饰槽栏；能源输入输出仓内部四格区域被移除，原电池整体右移23像素，标题/数量/速率框扩宽23像素，真实hit/clip区域同步。材料仓界面按主体像素宽度居中，修复交互仓Lv3/4输出左边界123→119、槽区顶部对齐24，保留槽数及双方真实存储。去掉穿过全宽标题的旧竖线，材料tooltip分别标明输入/输出，槽位使用占用槽数而非去重key数，容量/AEKey/容器提示继续沿原路径。
- 用户纠正能源交互仓应为两份独立容器。PM本地EnergyHatchBlockEntity实际只有一份storage、Storage/Energy存档和main端口，EnergyHatchGUI仅首根电池动态接线；此前主代理将PE现状当作正确需求是错误判断。本轮按用户明确需求建立输入/输出独立EnergyBuffer/context：外部充入→输入、机器消耗←输入、机器产出→输出、外部抽取←输出。机器capability及存储身份分开，Forge仅提供信息性汇总且饱和到int，方向性操作不跨余额；保留原单缓存Forge构造与GUI宿主默认方法供外部旧实现使用。
- 双侧在有序StorageContext锁下保存、改限额与失效；NBT按InputEnergy/OutputEnergy保存，旧PE单Energy值仅恢复到输入侧，不复制至输出。卸载/加载/重挂载均退休两侧旧引用。GUI新增输出电量/容量同步，两个电池及数量行各读自己的余额/容量，电池整个外框、数量与速率图标均有对应tooltip；run示例README的共享余额旧说明已更正。
- 验证：新加4项真实方向/预留/模拟/long汇总、双侧存档与生命周期、旧单余额迁移测试；专项28 tests/6 suites、完整1680 tests/216 suites均零失败/错误/跳过。首次新增用例用40 FE超过Lv1每次32 FE上限而失败，修正用例投料为30、预留20，原失败日志/XML保留；未放宽真实限额。10 Java本机errorsOnly:false错误/警告/弱警告全零；42图的边界/旧升级槽透明区/原电池与填充像素验证通过。完整原始验证、写前、最终MCP及精确本地提交从build/staging/hatch-io-layout进入。没有启动游戏，实机GUI/成型和两侧网络交互仍待用户复验。

- 2026-11-09 用户截图反馈后的 GUI 二次修复：文本不再仅照抄坐标，按原纹理内框限制宽度并垂直居中，长标题等比缩放/完整悬停；能源输入文字修正 1px 且绘于 tooltip 之前，机器和结构标题同样约束。材料仓恢复 PM 的“槽位/已存”容量提示、空行与 AEKey tooltip/图片，补非物品容器操作说明；滚动区域同时约束 AE isHovering。超堆叠上限包装物品的 CLONE 改走本仓服务端创造模式校验，其他原事务保持。
- 自动IO/分页/关闭按钮通过 AE WidgetContainer 登记并实现 ITooltip，解决仅 addButton 不会被 AE tooltip 收集的问题。关闭使用 AE SimpleIconButton/CLEAR，删除原自制控件与3张 MUI 图/NOTICE；104个纹理/模型资源及60个引用改为 material 命名，236个关联检查通过，像素和方块注册ID保持。原 PM 的4×4控制器槽是临时占位库存，当前保留图案和说明但不再接受真实物品；修复原固定Idle文字为整机聚合状态，增加页外进程覆盖测试。
- 验证：专项40 tests/6 suites、完整full-build和最终verified-build均1676 tests/216 suites零失败/错误/跳过；最后绘制修正后的中间final-build曾有结构节拍测试1次失败（默认5ms切片），原失败XML保留，未改后台或测试掩盖，单独12项及最终全量复查通过。14 Java与两语言本机errorsOnly:false全级零，最终MCP/提交候选编译、原始XML、资源打包及精确提交/背景保护入口 `build/staging/gui-feedback/`。最后仅将资源 tooltip 文案/空行对回PM原文，由最终编译与MCP覆盖。实机视觉、tooltip、中键、关屏重开仍未由用户验收，不自行启动游戏。
- 用户额外授权的6.1-sol/xhigh子代理已交付run示例：13台机器、13池、106配方，覆盖64条同池、16/17/33槽、候选/long/逐tick/多进程、能源输入/输出/混合仓与最大170实际方块结构。build命令和运行声明共用方块表，stock/charge经过真实资源/FE接口。Java 25编译与Jar安装成功，五Java本机全级检查因run被IDEA排除而拒绝，不能记零诊断；未改IDE设置或启动游戏。详情及命令见run/visual-examples/README.md，证据见build/staging/run-boundary-examples/handoff.md。其他代理及总goal继续暂停。

- 2026-11-09 GUI 原效果修复：主代理按 PM 实际源码恢复 ItemHatch/ItemIOHatch 分级 PNG、槽区/玩家背包、自动 IO 按钮与滚动；EnergyHatch 192×168 原背景/能源条及无背景速率框；GuiMachine 384×256 两页背景、临时 4×4 inventory、七行进度和原文字。去除擅加的流体 GUI 控件及“工位”文案。通用槽继续 AEBaseGui/GenericStackDisplayInventory/ContainerItemStrategies 的多类型渲染与容器操作。用户明确能源解析使用 AE，因此直接调用 MathExpressionParser，移除 EvalEx Jar、临时源码及其依赖，无需新增 Gradle 重载。
- 结构预览恢复 184×220 原图、裁剪动画、材料/替换栏、切片滑块和原相机参数；界面使用原 native renderBlock，保留扩展 state/着色/CTM，世界投影透明度不再污染 GUI。控制器 synthetic 原点显示/拾取、切片线框及替换后选择恢复已接入；相机初始控制器中心、reset 结构中心；数量文字按原 AMOUNT_TEXT。关闭按钮原平铺九宫格保留，补左/右键和重叠场景点击优先级。模型按 PM 实际 RotatedBakedModel/TwistMath 恢复，24 朝向及顶点/法线/UV 验证通过；仓室核对 324 资产并恢复 90 个 variant/alias 文件。实机 GL/纹理/交互尚未由用户验收，不能据构建声称完全一致。
- JEI 按用户后续确认保留按池自动排布/分页、恢复 PM 原槽位/能源/进度纹理，移除重画灰底/额外 Input/Output 标题。物品使用原生 ingredient，所有非物品使用 GenericStack 包装及 AEKeyRendering；两者共享 ITEM bucket。多可选材料使用 JEI 同槽候选列表，对应输入/输出按槽顺序对齐，支持嵌套 fuzzy/selective 和同 key 不同数量；显示及导入读取同一分组，候选由 AE2S 的优先级选择。逐 tick 资源按 durationTicks×数量导入，不额外拒绝概率、多可选材料或动态示例。普通与 PEA 终端每池接入完整 wrapper 数据、AE 事件/SET_FILTER/加工元数据；容量/溢出写前检查，无新 Mixin。
- 验证：GUI 专项 ae-focused-2 为 49 tests/5 suites；最终候选与导入专项 alternatives-focused 为 30 tests/6 suites，全零。最后正常完整 build --rerun-tasks 48 秒成功，15 tasks 全执行、1675 tests/216 suites，0 failures/errors/skipped，见 alternatives-full-build.log/result.json 和原始 XML。49 Java 的 get_file_problems(errorsOnly:false) 全级零（idea-complete-final、idea-displayed-final、idea-alternatives-final 合并），最终 MCP build 成功（idea-build-final.json）；两语言文件本机检查也为零。保留真实失败日志及旧诊断，不以测试代替实机。修复范围见 [gui-parity.md](gui-parity.md)，before/最终报告/精确候选入口 `build/staging/gui-original-parity/`；本地提交仅组合本阶段差异，保留背景，不推送、不启动游戏。
- 用户总 goal 与全部子代理仍暂停。用户实机复验仍需仓室物品/非物品 slot、能源编辑、机器分页、控制器朝向、独立/JEI 结构预览，以及普通/PEA 样板终端候选、完整数量和非物品导入。PN 源码未发现原已实现 GUI，不凭空设计。

- 2026-11-09 用户 17:20 与 17:25 两份实机崩溃已分别定位并完成源码/依赖修复，实机结果仍待用户重新启动验证。语言切换引发资源重载，PE 再次发送页面注册事件时原单次冻结注册表拒绝注册，导致插件移除；当前降级 JEI 4.22 还在 VanillaPlugin 注册期间被 AE2S 调用不存在的 `Config.isRecipeCategoryDisabled(String)`，因此不能仅处理最后的空分类异常。恢复 AE2S 原依赖 `mezz:jei:4.35.1`，不添加假分类或吞异常。
- JEI 每次原生类别阶段重新打开现有页面/显示注册表：保存首轮前的 client-init 声明，每轮移除上轮事件页/provider/catalyst，重建默认页、描述与 wrapper 相关输入，并撤销旧绘制布局。原显式 custom page 实例契约、重复注册拒绝、完整验证后发布和失败后重试保留；绑定/描述回调中的 reset 被拒绝。新增 3 项行为测试覆盖连续 3 轮绑定、失败重试与旧布局撤销，未引入 Minecraft/Bootstrap/FML 初始化。独立复核未发现未闭合 P1/P2。
- 世界渲染崩溃为 Lumenized `Shaders.initShaders` 缺 `ShaderObject$ShaderType`。按原 PM 添加 `modRuntimeOnly 'codechicken:CodeChickenLib:3.3.5'`，既有 Cleanroom 仓库仅追加 `codechicken` group 路由；不修改外部 Jar、禁用 Bloom 或新增 Mixin。最终实际 prepareClientRun/prepareServerRun 与公共发现路径解析成功，两端各有且仅有一份 CCL、HEI、Lumenized、CTM；纯 JDK classfile 核验 Lumenized 使用的 6 个 CCL 类/14 个成员签名全部存在，没有执行 GL/游戏类初始化。
- 验证：正常完整 `gradlew.bat build --console=plain` 52 秒成功，15 任务中 11 执行/4 up-to-date；1661 tests/213 suites、failure/error/skipped 均为 0。6 Java 与 dependencies.gradle 本机 `get_file_problems(errorsOnly:false)` 全级零、完整读回一致，MCP build `isSuccess:true/problems:[]`，构建后冻结输入未变。repositories.gradle 为 0 错误/0 普通警告/2 原弱警告，落于未修改的 exclusiveContent/maven 块，准确写前对比保留，不声称整个 Gradle 工程零警告。真实附件、日志、写前、回归/XML、依赖解析/ABI、IDE 与精确提交证据入口 `build/staging/dev-runtime-crashes/`、`build/staging/jei-resource-reload/`。未自行启动客户端/服务端，切换语言、进世界、JEI 与仓室视觉均仍需实机复验。

- 2026-11-09 开发启动映射修复阶段已实施并生成验证。用户真实runClient日志链为CTM资源重载加载AbstractCTMBakedModel → Lumenized visitor/ObfMapping MCPRemapper.getConfFiles:323的new File(null)；首缺net.minecraftforge.gradle.GradleStart.srg.notch-srg，随后也要求csvDir。当前Cleanroom MDG compatibility(false,false)不自动接FG2属性；使用现有createMinecraftArtifacts additionalResults公共producer，不加依赖、改Jar或关CTM/Lumenized。
- extra.gradle只增加31行：真实notchToIntermediaryMapping与csvMapping provider，Sync只解fields.csv/methods.csv到build/moddev/legacy-mcp-csv，run systemProperties.put保持lazy值，taskBefore和两prepare依赖确保先生成文件，原srg.srg-mcp保留。实际prepareClientRun prepareServerRun exit0，9任务4执行/5up-to-date；没有启动client/server/FML/Bootstrap或为dev配置重跑全1658测试。纯JDK仅抽三个原始-D行按真实Java arg-file规则读回client/server路径，两进程exit0；notch方向正确，fields420090B/methods576464B及SHA逐字同MDG Zip和resolved stable39，实际func_188616_a,getQuads,0,存在。
- 正式Gradle本机get_file_problems(errorsOnly:false)实际0错误、2警告、0弱警告；两旧closure的真before175–187/515–521与current206–218/546–552逐字相同，新31行无诊断，不声称全文件零警告。真b9b写前已经存在named/zip等未知背景，不能根据HEAD差异归为本阶段，也未回退/重构它们。独立review已按真正before纠正早期归因并放行；当前文件/VMargs/纯JDKprobe/映射SHA证据入口 `build/staging/dev-startup-mapping/`。genuine-before、原用户crash边界、+31差异、旧warning上下文和精确本地候选/背景保护完整保留。客户端是否通过及JEI/仓室/Bloom视觉仍等用户自行重启观察，本阶段不伪称游戏验收；Modern b9b5dee阶段验证/精确提交保持有效。

- 2026-11-09 Modern 有效策略已直接并入当前 Java 25 scheduler/Gecko 管线并完成验证：默认 CPU PLATFORM_POOL 保留，显式 VIRTUAL_PER_TASK 的 per-task worker 不受 workers 上限约束，有限 affinity/source lane 仍单 worker 串行；原 pending/source/structure 实际退出、finished、owner FIFO、Registration、once queue 与 deadline 的安全重配义务保留。策略命令/配置与 effective/pending 自身标签已接入，未建立第二后端、SPI、Jar 或线程池层。
- Gecko 当前 baker/cache 使用 read-only SoA 与每 cube 精确 packed 输出，任意有效顶点数量均可处理，mixed 52 顶点/1456 字节的三个真实输出一致；primitive/Matrix API 不泄漏 Vector 类型，私有 lazy helper 由 boot module gate 选择，无反射/异常能力回退。正常编译/测试/Javadoc 解析 jdk.incubator.vector；运行不解析模块或强制 scalar 均正常，只有显式 module+min4 验证实际链接 helper。当前硬件 Ryzen 7 7735H/AVX2/FloatSpecies 8lane 中 Vector scatter 写出及额外分配无稳定优势，默认 Integer.MAX_VALUE 保持标量；不宣称 GPU/整机 TPS 改善。
- 验证：首次 combined focused178 tests/28 suites及修后 render focused54 tests/10 suites全零；最终正常 build --rerun-tasks 为1658 tests/212 suites全零、15任务全执行、14源码/脚本/语言输入 raw 不变。11 Java本机 get_file_problems(errorsOnly:false)错误/警告/弱警告全零，完整 numbered readback逐行等于磁盘，最终MCP build成功。初次IDE19项Vector modulegraph错误经用户明确Gradle reload后消失；原19诊断、tools/list、重载后实查与最早before完整保留。focused wrapper首次仅在成功结果/XML写出后打印尾日志因WindowsGBK失败，UTF8窄修记录保留，不把它冒充Gradle失败或重复构建。
- 性能证据：原9pilot因短预热/未知用户reload及index边界全部不用于默认阈值；追加仅quad4/1、cube24/1、mixed/16×真实DirectIntBuffer/BufferBuilder六场景，2秒预热+3×500ms、3独立fork及旧/新顺序交替。长样本确认tiny eager map成本后仅通用primary exact array+其他distinct size lazy map窄修；保存真实修前/修后和三个最终scalar fork、GC原日志，未重复旧候选9mode。CPU跨fork/OS/GC时钟仍有漂移，逐bake Java allocation不包含首次cache/native target成本；SoA payload为20N字节加array/reference headers，不称cache免费。真实旧baseline仅class rename、全int属性checksum/正确性oracle保留；这是纯CPU harness，非JMH执行或游戏验收。
- 最早thread15及math4+additional1路径before、初次/修后冻结、真实编译失败与UTF8 wrapper repair、测试XML/full日志、module/helper链接与benchmark raw、最终IDE/完整读回/MCP和18路径精确本地候选/背景保护入口 `build/staging/modern-inline-integration/` 与 `build/staging/gecko-modern-math/`。IDE模块重载由用户执行，未改IDE设置、未操作桌面；本阶段本地提交，不推送、不启动Minecraft/服务端/Bootstrap/FML。其余PM/PN迁移、工位契约/JEI/最后CraftTweaker与Applied-Flux暂缓按索引继续。

需求依据：[开发文档](development-spec.md)。仅记录实际完成的工作与验证证据，不将设计目标标为已实现。

项目定位为纯库：机器、配方、研究内容和玩法数值由使用方定义；内置仓室为通用组件，独立示例不进入主产物。

## 当前状态

- 2026-11-09 结构异步/预算/首真实 tick 阶段实现与验证完成，保留此前四文件兼容修复。具体默认实体在原 scheduler 的 joined worker 中从有限已加载 Chunk 读取和检查方块；通用 host 与旧 public Template/Slice/predicate 保留实际 virtual 行为。默认 Java/JSON 工厂逐项续办 transform、声明、匹配、捕获、discovery、排序、冻结及 pending soft edges；准备候选没有执行权。默认 cooperative 在同一 owner 窗口完整执行实际 fresh capture、原 worker rematch/实际退出、used/whole-area/provider/capability/absence/current 证明与单次树/仓室/port 安装，所有实际阶段及强制 close 成本和等待耗时均记录。strict 明确 NEEDS_MORE_BUDGET；live read 的三单位原子最小量可通过 requiredAtomicUnits 查询，极小时间下无 fact 进展也明确不足。UNAVAILABLE/预算等待保持合法 accepted 树、formed、hatches/slots，独立 readiness 暂停执行；真实首 host tick 同步检查，load-era UNAVAILABLE 不消耗机会，配置/owner 撤权及故障仍沿原 retire/join 路径。
- 结构验证：首次合并 focused 73 tests/9 suites（其中 JEI 20/5），结构扩大 focused 218 tests/25 suites；最终正常 `gradlew.bat build --rerun-tasks --console=plain` 由唯一 owner session22591 实际执行全部15任务，1636 tests/207 suites，failure/error/skipped 全为0，覆盖最新实际成本账本与同 ID prepared group 拒绝断言。39结构Java 本机 MCP get_file_problems(errorsOnly:false) 全级零，完整 IDEA/disk 源文逐文件39/39一致，MCP build isSuccess:true/problems[]；完整重跑后当前源码保持相同。原 earliest-before、四 repair before、原失败/修正、实际日志/XML、MCP/readback 与精确归属见 `build/staging/structure-async-budget/`，两预算合同见 `build/staging/structure-budget-plan/policies.md`。独立审查无未闭合 P1/P2；精确本地提交及背景保护记录见对应stage，未推送/未启动游戏、服务端或 Bootstrap/FML，原生 World/chunk/GL 实机证据仍未验收。
- JEI 原生装饰、皮肤和候选布局本轮完成，保留原 PM 资源/native 几何、weighted 多 pick 与默认/自定义 hooks；闭合流体满 inset、同 screen button/key/wheel 撤权及 dynamic 身份组的三项正式 P2。JEI focused20 tests/5 suites、13 Java MCP全级零与完整读回一致，本轮1636/207正常完整重跑覆盖；本地提交5ac7908，证据 `build/staging/jei-native-decorators/`、[JEI说明](jei.md)。显式 ResourceRecipeIndex 的同 context 临时 adapter freshness P2同时闭合：稳定 input identity/context/原 QuantityCapture revision 与原 adapter 一并验证，此前 null/invalid 输入变可用使旧意见 stale，重新 query 得到准确输入；三个新增 work1 行为测试后 suite7 tests 全过，2 Java 本机 MCP全级零/完整读回一致，本地提交2d3237e，独立 before 与候选见 `build/staging/resource-index-fresh-adapters/`。两默认 scanner 原路径保持。整体 PM/PN 迁移继续，工位 RESCAN/isCore 契约、调度后端与其余保留能力按索引推进，CraftTweaker最后、Applied-Flux暂缓。

- 2026-11-09 控制器与配方池阶段已实现并验证：公开可继承 MultithreadController/CrossRecipeController、原装配默认 PLANNED_PARALLEL、整机并行余额与配方线程上限、事件最终数量覆盖、接口式通用/简单池及预算化 live freshness。focused70/9、实际完整重跑1620/206均零失败/错误/跳过；本机 IDEA 逐文件全级零、完整读回一致，最终 MCP build 成功。最早 before、真实失败/最终日志与精确本地提交入口 `build/staging/controller-shared-parallel/`、`build/staging/recipe-pool-strategies/`；独立审查 `build/staging/controller-pool-plan/review.md`。整体目标继续；结构异步/预算仍未验收，后续入口 `build/staging/structure-async-budget/CHECKPOINT-CONTROLLER-PRIORITY.md`；RESCAN/isCore 待契约，JEI 剩余及后端继续，CT 最后、Applied-Flux 暂缓。
- 验证证据：最终 focused handle82773，70 tests/9 suites；正常 full2 的1619/206/11失败原日志/XML完整保留。10结构测试与当前首tick/joined/UNAVAILABLE语义由独立 repair 窄修，另1旧空组预算夹具改500真实requested groups并保留全部断言，增加单组≤32单位证明。full-third只记录缓存build成功；最终唯一owner强制重跑handle37482、exit0、15tasks全执行、1620 tests/206 suites且零失败/错误/跳过，见full-final-rerun.log、full-final-results.json、full-final-xml。Controller17 Java与pool22 Java及live追加逐文件本机MCP errorsOnly:false零错误/警告/弱警告、完整读回一致；最后预算夹具再次全级零，最终MCP build_project isSuccess:true/problems[]。
- 两真实默认装配沿原worker并发重叠的回归、同步/retained final5超limit2的资源FE/PN计费、每新tick work1的纯Creation/Check续办、公平轮换、库存变化与公开空dynamic restore均通过。共享占用沿owner所有host的active/pending核验，减少cap保留运行工作；简单池稳定输入策略由实际owner hook判断，未知输入变换回退完整候选。
- 原结构四repair文件TaskScheduler、StructureRefresh、ControllerStructureUpdatesTest、StructureReloadTest及其最早WIP不纳入本阶段提交；旧JEI、用户gradle.properties/依赖修改与全部背景保留。准确before→final仅本阶段差异合成到HEAD后本地提交，不push、不启动Minecraft/服务端/Bootstrap/FML。结构discovery/极小预算/完整时间成本与原生loaded chunk链仍待验收。旧显式ResourceRecipeIndex的同context临时adapter freshness P2在审查后续队列保留，两默认scanner无external index，不据本阶段测试宣称它已修复。
- 2026-11-09 用户当前优先转向多线程控制器、跨配方控制器、共享整机并行与配方事件最终并行覆盖，以及配方池接口化。整体 goal active；结构异步/预算/首 tick 链收束为未验收 WIP，不提交。当前续点与真实46 tests/6 suites早期focused验证边界见 `build/staging/structure-async-budget/CHECKPOINT-CONTROLLER-PRIORITY.md`；后增area/discovery/freeze游标尚未编译、MCP或完整build，原before与背景保留。

- 2026-11-09 用户已恢复完整 PM/PN 迁移 goal；ModularUI 撤除后的暂停为历史边界。当前继续结构异步检查、两种预算与首真实宿主 tick 完整链；既有20 Java WIP和准确 before 保留，结构链尚未验收，整体目标 active。入口 `build/staging/structure-async-budget/WORK-IN-PROGRESS.md` 与 `build/staging/structure-budget-plan/policies.md`。

- 2026-11-09 历史记录：用户当时暂停完整迁移目标，本块完成 AE GUI/ModularUI 撤除后停止；现整体目标已恢复。当前五个具体 GUI 均直接继承 AEBaseGui，源码无 MUI GUI 基类、Widget/Drawable 调用或 modularui 资源命名空间；实际清理前直接依赖与9个真实编译/运行/处理器配置、135个classpath Jar 类/metadata均无MUI，未编造原有依赖删除。现以准确 com.cleanroommc:modularui 坐标在全部 configuration 排除防止后继依赖引回；after实际图/files与before完全一致，AE/HEI及必要依赖保留，当次主/dev/sources 3个Jar无MUI。正常完整build1579 tests/200 suites全零；五GUI本机 IDEA MCP errorsOnly:false全级零、完整项目读回/磁盘5/5一致、MCPbuild成功。证据/准确before/精确本地提交入口 `build/staging/mui-removal/`。此前结构20Java未完成WIP完整保留，冻结及原before/保护/待续入口 `build/staging/structure-async-budget/STOPPED-WIP.md`；编译通过不表示其异步/预算/首tick/收尾链完成，该次停止为历史边界，现整体目标 active。原581背景、四个结构新增未跟踪Java与INDEX备份保留，未push/未启动游戏或服务端。后续GUI与JEI只走AE或Minecraft原生Java，禁止MUI依赖、Widget/Drawable/基类和资源命名空间；Arrow/Cycle历史来源/许可仅留staging审计，不恢复运行依赖，也不在本块实现未迁decorator。
- 本块唯一运行配置改动是 `gradle/scripts/dependencies.gradle` 的 configurations.configureEach 精确排除 com.cleanroommc:modularui。原项目源码/直接坐标无MUI；9个真实 compile/runtime/processor 配置及135 distinct Jar在before和after均无MUI模块、类包或mod metadata，完整components与实际files相等；最终所有configuration的excludeRules实际核对通过，包括dev/mod/sourceSets相关配置。当前3个主/dev/sources Jar未含MUI，历史staging来源和许可证据完整保留，未删除缓存/用户文件或制造替代UI框架。
- 本次正常build原handle27011 exit0，validation-first.log BUILD SUCCESSFUL42s；full-results.json/XML1579 tests/200 suites，failure/error/skipped均0。5 GUI当前raw未变，原生AE继承与本机MCP逐文件errorsOnly:false全级零、完整read_file含终行5/5一致，MCP build_project isSuccess:true/problems[]。没有相关Java修改或新增镜像/UI测试，没有继续结构功能/修复；当前完整build仅证明本块在现工作树可构建，不代替结构WIP未完成链的行为/最终IDE验收。
- 精确MUI before→final阶段提交与 `build/staging/mui-removal/` 证据单独保存，20结构WIP raw全部保留；结构core-v1/当前stopped固定候选/真实原诊断/原56潜在路径before不重建。该次用户暂停和本块完成后停止为历史边界，现 goal active；后继JEI只允许AE/native Java，旧Arrow/Cycle MUI来源不授权恢复MUI module/资源ID。本地提交，不推送、不启动游戏或服务端。

- 2026-11-09 PN 个人遗忘与管理员绝对等级本阶段实现和验证已完成：Java → 原 Server MAIN → 原 AE 容器/默认 GUI 已接；个人仅本人/当前队伍的普通 DATABASE_AND_ITEM，阈值 k 删除 k 及以上个人后缀；管理员操作员按 PLAYER/TEAM 来源绝对设置，0 删除，离线玩家与显式空/历史稳定队伍 ID 支持。保留完整领取资格/组/片段/时间，管理不创建资格或执行奖励/开始事件，无材料/FE/XP费用。下载预留和所有保留旧队伍的冻结完成保护，原协调先结算后 prune；precommit 异常准确 rollback，IO 故障保留 committed after 与原 pendingSave 并释放自身凭据。11新增行为，早期 focused10/3、最终扩大受影响497 tests/54 suites、正常完整build1579 tests/200 suites全过；13 Java 本机 IDEA MCP errorsOnly:false全级零、完整项目文件读回/磁盘13/13一致、MCP build成功，15 Java/语言源码资源完整构建及最终MCP后raw稳定。独立V5审计已闭合两来源guard清理与小窗口按钮重叠，无新增P1/P2。准确before、固定V1–V5、真实原失败/诊断、最终日志/XML/MCP/精确提交入口 `build/staging/research-actions/`，审计 `build/staging/research-actions-plan/audit-final-v5.md`，见[服务器研究](server-research.md)、[研究界面](research-gui.md)。581原tracked背景修改与INDEX备份保留，本阶段本地提交；未推送/未启动Minecraft或服务端，实机GUI/FTB/网络包未验收。整体目标继续：工位策略待用户契约，结构预算已确认两模式待落实，JEI剩余/性能后端继续，CT最后，Applied-Flux暂缓。
- 本阶段新增7项World/3项容器与同步/1项真实ManualResearch完成保护行为，涵盖后缀遗忘、绝对上调/降至0、全部三类领取证据保持、其他成员云等级、离线/空历史队伍、拒绝不建表、换队下载预留、外部writer BUSY、IO准确pendingSave重试、precommit真实authority异常后两来源可再次写入、V2包后续GuiSync哨兵与原窗口清理主错误/suppressed。ManualResearch测试通过既有包内真实材料编译入口证明效果前completionIntent与支付后冻结成员恢复；不新建Item/Bootstrap/FML，不放松World AEItemKey校验。GUI可达入口/服务器FTB平台适配以源码与MCP检查，未伪造Minecraft实机。
- 验证：focused-sixth10 tests/3 suites；最终扩大affected-third497 tests/54 suites，原handle13951 exit0；full-build-final1579 tests/200 suites，原handle31865 exit0，正常assemble/Spotless/test/check/build通过；failure/error/skipped均0。13 Java逐文件IDEA MCP get_file_problems(errorsOnly:false)零错误/警告/弱警告，无timeout/isError；完整read_file含末尾换行与磁盘13/13一致，MCP build_project isSuccess:true/problems[]；15源码资源在正常完整构建及最终MCP后raw稳定。独立冻结V5审计两项P1/P2已闭环，报告SHA 5DFDFB7977C77F9B5EEF420A52B18B4D4FAECEA86B71E67531DA861BCD771DA5。原错误注解/fixture/协议失败与受影响first478/47中3失败均保留，后继真实日志/XML准确记录，不将失败阶段标通过。
- earliest-before、21路径固定V1–V5和四Java窄审修、原581背景SHA/index/status/binary diff及INDEX备份、最终测试/MCP/完整读回/精确提交证据入口 `build/staging/research-actions/`。World沿原单writer/operate/pendingSave；正向复用completion receipt但个人奖励levels为空，负向复用down-only source receipt；guard与回调错误由precommit rollback覆盖，committed IO故障只complete并保留after/精确待写快照。MAIN所有新旧ACT均保留原窗口finalized清理；客户端目标UUID/team/level仅是意图，角色和来源权限来自服务器重新捕获。仅阶段差异本地提交，原581背景修改保留；未推送，未启动游戏/服务端/Bootstrap/FML。

- 2026-11-09 用户已恢复整个 PM/PN 迁移目标，D3 的停止句记录当时边界；已闭合模型链不重开，整体目标继续。当前 Java 选择器速度便捷预设本阶段实现和验证已完成，后继工位策略、结构预算、PN研究操作、JEI剩余、性能后端继续；CT最后，Applied-Flux仍暂缓。
- 本阶段公开 SelectiveContext 的默认 addProcessSpeed/mulProcessSpeed，原 putProcessAttributeModifier 承接 tracked 局部效果；独立 SelectiveModifiers.processSpeedAddition/processSpeedMultiplier 返回现有 SelectiveModifierDescriptor，构造时冻结/验证 NumericAttributeModifier，未引入第二注册表、XxxImpl或codec。ADDITION与MULTIPLY_TOTAL因子factor−1与旧PM实际入口一致，零/负倍率沿原max(0,PROCESS_SPEED)进度消费；相同局部名称按选择路径/descriptor序号隔离，同apply重复写仍为原局部替换。接口扩展钩子保持可重写。
- 新增5项实际行为：继承/foreign速度与有序加/倍预设作用于实际TICK工作进度；上下文重复写与兄弟选择局部隔离；后继真实异常撤全部速度并退款子业务且保留foreign；严格process NBT恢复不重放回调、阻塞END保留倍率、完成才清自身；零/负倍率保留成功刻时钟且取消清理。focused5 tests /1 suite、受影响79 tests /10 suites、最终正常 `gradlew.bat build --console=plain` 1568 tests /198 suites，failure/error/skipped均0，assemble/Spotless/test/check通过。3 Java本机IDEA MCP逐文件get_file_problems(errorsOnly:false)最终零错误/警告/弱警告，无timeout/isError，完整read_file项目文本/磁盘3/3一致，不据此声称未保存IDE Document；MCP build_project isSuccess:true/problems[]。首MCP测试2 warning+1 weak warning（恒定参数、返回匿名transaction、未用lambda参数）已最小测试修正并复检，原证据保留。源码raw SHA正常完整构建前后及最终MCP后稳定，SHA仅作证据/提交保护，未加getter/hash镜像测试。
- 准确earliest-before、581 tracked背景原SHA/index/status/binary diff和INDEX备份保护、固定V1/V2及最小delta、初/终MCP、focused/affected/full原XML与日志、最终统一清单/精确本地提交证据入口 `build/staging/java-recipe-presets/`。仅本阶段earliest-before→final差异进入本地提交；原581背景修改与INDEX备份保留，不推送、不启动Minecraft/服务端/Bootstrap/FML。CT回调桥/脚本注册仍后续，整体其他迁移与实机验收未计完成。见[配方](recipes.md)、[功能核对](recipe-feature-parity.md)、[事件专项](pm-recipe-events-audit.md)。

- 2026-11-08 D3 B+C+D 整条渲染链实现与验证已完成；按用户当前指示完成整个 B+C+D 后停止。B 使用既有 GeckoLib Forge 1.12.2 的 3.0.31 坐标（该发布包内 VERSION 为 3.0.30），原资源 owner 在选定 native FileResourcePack 后独立打开 ZipFile/entry stream，worker 读取和解压；FolderResourcePack 使用原验证入口，自定义 pack/覆盖的 manager 保留原字节语义并在 owner 冻结。两个 client accessor mixin只读取原native domain/pack列表；Gecko JSON/ImageIO 消费仅限资源字节，不声称metadata或getAllResources完整等价。准确resource epoch、source coalescing、active reader退出与失败清理保持原源句柄义务。

- B 原独立 ModelBuildExecutor/CPU任务和同一 uploader保留：骨骼静态/临时静态/动画分区、typed animation/layer覆盖、24向/模型自身offset、镜像UV和法线、普通builder/packed bulk/mapped两槽输出、忙reader回退、8 MiB bounded合批与owned buffer池。Mapped unmap失败拒绝整个结果，原Error及suppressed清理保持；reader lease在retire后至真实退出期间仍持有原资源，拒绝native cleanup派发保留原队列。运行时 origin沿原 coarse camera grid=max(256,max(2,renderDistanceChunks)*32)，floor/floorDiv负坐标安全并检查数值/溢出；不同机器共用帧origin，边界变化撤旧owner/隐藏权限。实际CPU发射的world AABB与accepted coverage合并，未读write-only mapped memory。

- C 公开 `MachineControllerRenderer<T extends AEBaseTile & MachineControllerHost>` 保留真实 `Class<T>`、typed view/snapshots/models与可重写 bounds/maximumDistanceSquared；native register消费者实际使用类令牌及两处bounds/一处distance redirect，仅Basic绑定默认TE。RenderChunk worker只得到constant global分类，owner才读World/view并裁剪；未知、新view、失效与origin变化使用有限保守边界避免native clipping零乘无穷产生NaN，生产refmap已核对distance→func_145833_n。原drawBatch和RETURN边界复用同一pass链，普通控制器combinedLight、独立lightmap坐标、透明模型中心远→近、client arrays/绑定与GL状态恢复保持。可用原生Bloom ticket/FBO/layer时保留同一fork经过0/1/2回调或显式worldPass结束，RenderWorldLast和tick兜底释放；CMH仅formed+current+完整且有真实vertices的替代取得准确native slot/collection身份，重叠及外部键保留，旧view失效立即撤draw/hide权。晚到Bloom native draw失败由实际提交State捕获tile/State/View，经同一pass/Batch回调撤准确owner/hide；后继View或独立同cache外部State保持自己的scope。native instance查询保留isInvalid→null，stale状态、hider、rejected清理队列、snapshot与GL矩阵/数组/lightmap/绑定恢复逐项尝试并聚合错误，保留原Error及suppressed清理。

- D 在原Scene/Panel/AEBaseGui/HEI链上增加可选MachineType上下文和形成模型开关，按当前selected occurrence与用户slice范围构建anchors，原owned preview Frame经同一B+C uploader即时绘制，无临时machine实例或服务器执行。GUI复用原camera matrix，translationCamera为ZERO，排序眼点使用原camera ray.origin；控制器previewState为公开typed钩子。原camera/2D、BOM、代表项、导航/父页返回与controller排除保持；40PNG、原路径及NOTICE未改。

- 验证：最终focused53 tests /10 suites、受影响161 tests /19 suites、正常 `gradlew.bat build --console=plain` 1563 tests /197 suites，failure/error/skipped均0，assemble/Spotless/test/check通过。56 Java本机IDEA MCP逐文件get_file_problems(errorsOnly:false)零错误/警告/弱警告、无timeout/isError；56完整read_file项目文本与磁盘一致，不据此声称未保存IDE Document，MCP build_project成功。61源码资源在正常完整构建及最终MCP后raw SHA一致。保留B原ABI/旧Gson兼容和catch名称编译失败、C原addVector/Panel签名/record accessor编译失败、一次finite corner测试+0/-0断言失败及修正后的原日志/XML；独立固定V1/V2/V3审计的共享origin、新view裁剪、GUI排序眼点三P2及晚Bloom scope/原生invalid/清理义务P2和native SRG映射项已闭环。最早formal-before、准确窄推广、固定输入、最终源码/MCP/原生映射/完整验证与64路径before→final精确提交入口 `build/staging/machine-rendering/`。572原背景修改和INDEX备份保留；本地提交，不推送，不启动Minecraft/服务端/Bootstrap/FML。真实World watcher/网络包、GL/Bloom视觉/driver删除成功、HEI输入实机未验收；本轮完成后停止，整体其他保留能力不计完成。

- 2026-11-08 D3-A 成型渲染状态同步与纯绑定/锚点本块实现和验证已完成。MachineRenderSnapshot 仅读已安装 lifecycle match，按 parent/child-edge 保留完整 accepted occurrence、实际 origin/step/count、covered memberships/去重 positions/controller bounds、实际 ComponentMap IDs 和 typed animation。capture 在joined owner边界复验准确 machine/host/configuration/catalog；明确要求declared machine type，不授执行权限。MachineAnimationState 沿既有 TYPE/Factory/MachineComponentCodec 及实际assembly恢复，公开setter只更新immutable层/checked revision，joined TE observer合并变化；没有第二套组件同步或新并发框架。

- 保留 ControllerDisplayData 五字段构造，在 sibling Render 中strict schema/UTF-8/full signed xyz zigzag分片。TE两原生更新入口只使用同一冻结首片，ControllerRenderSync在原世界/原connection/watch与已加载chunk精确核验后沿同pos/type原TE包发送其余片，ChunkWatch joined boundary补发全部片。ServerStructureReloads按实际candidate/published catalog对象配对准确view；reload发布短窗口先metadata-only unformed撤权，随后observer补完整新代。支持64 MiB/4096片、65,536 occurrences/components、1,048,576位置membership/重复/输出anchors与256动画层；超限或坐标溢出显式拒绝，无截断/clamp。client部分包保留旧完整事实但撤view，只有完整严格解码与准确完成目录相遇后一次安装Display+Render；原连接/TE/Display序号、binding/resource epoch或卸载失效先撤权，旧close不能撤新登记。

- MachineRenderBindings按原registration identity替换/关闭；pure StructureRenderAnchors保持formed结构声明优先、unformed machine/component fallback与typed层→默认层→默认名，无animation则无layers。accepted origin/step不二次旋转或加结构offset；PER_SLICE零片自身无anchor但children保持实际origin-step+childOffset接受坐标；模型自身offset只旋转一次。hidePositions按root flag gate整树actual coverage并补controller，真正隐藏仍须current且可绘制替代，A没有注册native hider或执行Gecko/GPU/TESR。

- focused24 tests /4 suites、受影响122 tests /17 suites通过；最终正常 `gradlew.bat build --console=plain` 1510 tests /187 suites，failure/error/skipped全部0，assemble/Spotless/test/check通过。20 Java本机IDEA MCP get_file_problems(errorsOnly:false)零错误/警告/弱警告、无timeout/isError，MCP build_project成功。最终逐Java完整read_file项目文本/当前磁盘20/20一致，不据此宣称未保存IDE Document；16main仅CRLF转换后的normalized文本20/20与最后诊断输入一致，诊断复用范围明确。20当前raw源码正常full构建前后及最终MCP读回后稳定。

- 原A与fix-p2候选/审计保持，三P2已关闭：native encode clone阻断NBT数组别名，receive失效回调后复验exact header/complete，publish仅installer成功且原owner/header未被重入替代后提交fact。四shared在D2最终版本上窄重接并通过独立审计，保留D2资源/Input/OpenQueue/Command与typed/null-default配置/owner入口。真实初compile唯一fixture旧常量错误、原MCP诊断和第一次full仅LF/CRLF Spotless失败均留存；只修本块16main行尾，无全库SpotlessApply。准确formal-before、20重接/诊断修正、24行为与122/1510运行日志XML、MCP全级/完整项目读回、23路径最终before→final清单/差异入口 `build/staging/machine-rendering/a/integration/`。本块纯测试不证明原生World/chunk观看、真实网络包或GL视觉。未推送、未启动Minecraft/服务端/Bootstrap/FML；A当时按本块范围停止；随后B+C+D的完整结果与本轮停止点见上方当前状态。


- 2026-11-08 用户进一步澄清：基类职责原则适用于所有已公开的继承扩展点，已同步到开发文档 5.2，并由 R33 引用。共同机制、契约及必要身份/绑定/所有权不变量由基类保持，默认实体/组件/业务选择由本仓库具体实现绑定；注册工厂与消费者实际调用可扩展创建/查询/行为入口。只读核对当前 R31/R33 的 typed T/Class/create 全链、真实 controllerFactory/createItem 派发、canonical type/Item 对应校验、GUI/仓室能力接口及 AE 无参创建合同，未发现新的扩展阻碍或语义回退。不可变值对象可保留 final；具体实现可固定默认类型和业务选择，已承诺的继承扩展点不得封闭；本次为三文档澄清，沿用 R33 既有验证，没有新增源码或重跑测试/MCP/build。

- 2026-11-08 结构 D2 GUI/交互/JEI 本阶段实现与验证已完成。GuiStructurePreview 直接继承 AEBaseGui；StructurePreviewScreens、公开 concrete Scene/Panel 供机器原 GUI 和独立 RecipePoolJeiPage 组合。机器子页复用原 Container/window，HEI 即时父页保留；GuiOpen/InitPre/InitPost 按真实原生顺序，精确 screen/player/world/connection/container/window/catalog owner 和 scoped close 保护处理嵌套替换、撤销、取消与返回，不保留旧窗口输入权限。AE原Slot/x/y/enabled快照在取消/重入中恢复；viewer不执行inventory click、AE wheel库存操作或MouseTweaks，HEI slots为空。Esc/背包/Back等原生已消费按下等待release；内嵌camera跨draw刷新准确时间戳/坐标，并跨普通关屏持有准确button的一次up消费凭据，新的同button down先撤销旧凭据。

- 相机平滑轨道/平移/缩放、自转暂停、viewport/scissor/ray/pick共同坐标已接；相对Layer只限制场景和世界投影，不减少full BOM。材料使用long与fastutil addTo，保留unknown/mismatch/unloaded和整行混合匹配过滤；代表项选择按完整StructureDisplay身份，occurrence按子边路径选片。View用Request.advance剩余visits逐cell/BOM/prune续办，索引完整后才发布model；观察稀疏状态/knownCounts避免完成时完整unknown初始化。材料native名字按model/代表项/resource/语言失效，rows按token/count/name/query/sort/filter/scan缓存，稳定帧不重建/重排；变更时全BOM排序和单次全cell点击拾取仍是显式CPU边界。Scene mesh/overlay游标独立，不撤销D1轮换样本pending。ProjectionOrientations复用AE v1.1.0 rotateClockwiseAround(axis.getOpposite())：其正UP实为WEST，预览正向契约NORTH/UP→EAST，以首转/逆转与全24向四转行为验证；不改C/D1变换。

- 复用D1真实atlas/quad/VBO与准确代表block/meta邻接BlockAccess；owned TE仅独立create，附真实client world和模型相对position但不插入World、不tick、不发包。tileNbt严格SNBT深拷贝覆盖x/y/z，NativeTiles唯一调用一次handleUpdateTag(ownTag.copy())，应用后重设准确world/position；实际AE #upd分支与readFromNBT/loadTag不等价，不使用异常兼容回退。PE controller不伪造authoritative isAttached/Display更新，D3typed成型视觉另接。create/draw异常立即传播，取得实体后的部分失败先invalidate，clear/close尝试所有清理并聚合抛出；GL/lightmap/matrix恢复保持finally。40 PNG（目录38+根2）及NOTICE原路径保留，语言枚举实现LocalizationEnum。

- 新增47项纯行为分3 suites：navigation24、owned TE7、interaction16（含最后6项首转、跨帧drag/跨关屏release、低预算索引、缓存稳定与资源/语言/代表项/代失效）。focused47/3、受影响82/8全过；最终正常 gradlew.bat build --console=plain1486 tests /183 suites，failure/error/skipped均0，assemble/Spotless/test/check通过。41 Java本机IDEA MCP get_file_problems(errorsOnly:false)零错误/警告/弱警告，无timeout/isError；逐文件完整read_file项目文本/磁盘41/41一致，不据此声称未保存IDE Document；MCP build_project isSuccess:true/problems[]。85源码资源当前raw SHA构建前后及MCP后稳定。

- 初次compile的Vec3d.lengthVector ABI不存在已改实际length；真实AE正轴首转失败XML、原MCP诊断、focused41/3与受影响82/8原证据均保留。第一次完整build只因35Java行尾Spotless失败，精确41Java转CRLF normalized无语义变化后正常完整通过；一次受影响命名过滤实际只跑61/5已如实记录，最后路径修正82/8。推广13共享文件按当前before重接增量，不覆盖原D1/既有import成员次序；72新路径与13共享路径，加4文档共89路径精确before→final清单/快照/patch见build/staging/structure-preview-gui，固定推广输入promotion-input-final-v1及后续audit-delta-functional-v1不变。独立增量静态审计关闭drag/owned-release/首转和CPU建议；历史UNRUN审计不冒称执行证据。未推送、未启动Minecraft/服务端/Bootstrap/FML；纯测试不证明真实GL/TESR/注册表、HEI输入和网络包实机行为，D3模型/动画/Bloom/隐藏与整体其他保留能力继续。见[结构定义](structures.md)、[JEI](jei.md)。

- 2026-11-08 物理方块基类泛型本阶段修复完成。`HatchBlock<T extends AEBaseTile>` 与 `MachineControllerBlock<T extends AEBaseTile & MachineControllerHost>` 改为真正抽象基类；protected Class<T> 构造与 typed createHatch/createController、公开 createTileEntity、继承 getTileEntity、typed 状态钩子和共同交互贯通。ResourceHatchBlock、EnergyHatchBlock、BasicMachineControllerBlock 才固定本仓库实体，注册器/Item/声明工厂事件使用<?>，无 raw/unchecked 擦型或 runtime Host 猜型。外部 AEBaseTile+MachineControllerHost 独立实现仍可接入；十阶三方向60仓、资源/FE效果及资产 ID 未改。

- AE/Forge 原生入口按本地源码核对：AE final createNewTileEntity 直接 public 无参反射，正常 Block/Chunk 路径调用状态创建钩子，Forge 注册 ID 加无参构造后读 NBT，ItemBlock 先 BlockEntityTag 后 placedBy。默认仓仅无参且从未读NBT时按准确当前对应方块补模式/等级，旧视图失效；显式与保存/partial NBT不覆盖。Chunk.validate 在 TE map.put 前执行，默认控制器用实际 syncOrientationFromBlockState 捕获空数据的类型/完整朝向，保存/同步精确附着兜底；不提前装配、不生成placer、不覆写runtime。新增4配置行为测试覆盖能源旧引用/限额/容量、显式与完整/partial NBT优先、资源布局、默认控制器首装配前保存/方向/runtime保护。真实World/Block/Item注册初始化未在JUnit模拟。

- 验证：完整 compileJava/compileTestJava 成功；focused8 tests /3 suites、受影响298 tests /43 suites、最终正常 gradlew.bat build1439 tests /180 suites，failure/error/skipped均0，assemble/Spotless/test/check通过。13 Java本机 IDEA MCP get_file_problems(errorsOnly:false)最终零错误/警告/弱警告，无timeout/isError；初次两个文件3项warning（缺@NotNull两项、空字符串拼接一项）已MCP修改后逐文件复验消除。13项目文件完整read_file与磁盘文本一致，此读回不声称检查未保存IDE Document；MCP build_project isSuccess:true/problems[]。13 Java raw SHA构建前后及MCP后稳定。准确before/raw+HEAD/index/status/完整背景diff、固定候选和本项delta、初/终诊断及日志/XML统一入口 `build/staging/block-tile-generics/`；本地精确提交按本项delta进行，背景status与INDEX备份保留，不整文件吞背景。独立max审计以正式盘核定；未推送、未启动Minecraft/服务端/Bootstrap/FML，D2/D3和实机验收未计完成。见[仓室](hatches.md)、[控制器](controller-integration.md)与[机器声明](machine-types.md)。

- 2026-11-08 结构 D1 原生方块模型世界投影本阶段实现与验证已完成。沿 C `StructurePreviews.project(...BLOCK_MODEL...)` / ClientProxy / 实际 RenderWorldLast 接入 atlas 四层 baked 模型与相对16³ VBO，保留 fullbright 0x00F000F0、BLOCK顶点alpha 0.65、tint、深度测试不写深度和polygon offset。只解析当前完整model已发布display的首个有效block/meta；状态facing/axis按C基础到请求朝向转换，已展开位置不二次旋转，不运行matcher/factory，不将NBT展示条件当state properties。未知代表项与尚未准备/预算延迟样本暂显BOX；完成后交付实际原生模型，GUI选择/TESR-NBT属于D2。

- `PreviewBlockModelCache` 保留独立8模型LRU与原96 chunks/frame、128 chunks以内全访；空/远/可见区块都计一次访问并前移游标，不为一个VBO draw强塞cell权重。静态分组/开chunk/状态/layer/getQuads/单quad/逐layer upload按独立工作预算续办。hideDisplayedMatches或layer过滤、无VBO路径只消费C已按访问付费Sample，复用同一QuadCursor增量准备/发射CPU quads；静态pending不另同步全quad烘焙。CPU准备绑定准确model/cell，C样本轮换或临时过滤保留pending进展，稳定多样本以公平工作游标推进，最终实际选中顶点再按原远→近样本顺序提交，低预算不会永久只出首项BOX。外部模型/tint/getQuads回调和driver上传/绘制是合作/原生边界，库不宣称可抢占这些调用。

- 目录代/resource epoch/断连/外部 `previews.close()` 与代理替换先撤销旧上传/绘制权限，再逐项释放owned builder/VBO；每次模型回调后及upload前后复核，迟到返回handle单次close而不登记。close订阅逆注册顺序、错误线程拒绝、重入/重复关闭不重复delete，失败继续其他义务并保持VMError身份原样抛出；closed仅表示撤销和清理尝试，不证明driver删除成功。原生GL恢复完整绑定/client数组/矩阵及相关状态，VBO COLOR数组之后先resetColor再恢复捕获RGBA，保持MC缓存与真实GL一致。D1世界路径没有PM async reader/pin调用；这里只复用客户端独占池，D3已复用原uploader实际合批与reader lease/retire后的延迟归还；没有另加未使用的BucketMergeTask或pin接口。

- 新增18项真实纯行为，原16保留且追加稳定双样本极低预算不饥饿、公平工作后的透明提交顺序；focused18 tests /1 suite、受影响130 tests /12 suites全通过。正常完整 `gradlew.bat build --console=plain` 最终1435 tests /179 suites，failure/error/skipped均0，assemble/Spotless/test/check通过。12 Java本机 IDEA MCP逐文件get_file_problems(errorsOnly:false)零错误/警告/弱警告，无timeout/isError，完整read_file项目文件文本/磁盘12/12一致；MCP build_project isSuccess:true/problems[]。实际当前盘raw SHA在最终构建前后及MCP读回/检查后12/12稳定；最终构建原session19154在暂停前后核实为28s正常终态，没有因恢复重复构建或启动服务。

- C最终提交09f554e的12 Java与D1冻结基底normalized文本12/12相同，仅CRLF差异，按固定delta逐段重接4 overlay及7新生产/1测试，没有整文件覆盖C合法修正。独立审计的稳定样本饥饿与VBO真实COLOR恢复两项P2已最小修复；初次MCP全限定import、owned-close、computeIfAbsent及unused诊断、一次IDE旧Document覆盖四处诊断清理的实际快照均保留，之后使用本机MCP原生patch同步修正并全级复检。准确15路径formal-before/最终清单、462路径背景与INDEX备份保护、candidate/base/修正01–04/delta、原日志/XML、独立当前raw取样和最终IDE证据入口 `build/staging/structure-preview-block-models/verification/`。未推送、未启动Minecraft/服务端或Bootstrap/FML/native Block/Item测试初始化；纯测试不证明真实OpenGL/World/注册表视觉，D2 AEBaseGui/JEI/代表项选择/TESR-NBT和D3模型/动画/Bloom/隐藏继续，整体重开发未完成。见[结构定义](structures.md)。

- 2026-11-08 结构 C 基础预览模型与世界盒投影本阶段实现与验证已完成。StructurePreviews.client 沿 ClientProxy 惰性服务与实际 ClientTick END/RenderWorldLast，公开 request/advance/model/BOM 与 project/move/stop；只消费已完成服务端权威 StructureCatalogView，不读本地JSON或运行matcher。模板/切片按子边 occurrence 路径选数、min默认与min/max夹取，根旋转、零片 base-sliceOffset、固定控制器排除和坐标last-wins保持原语义；OPAQUE/无display明确未知。Model.Builder私有列表单owner一次freeze，零复制只读结果；完整display值按long fastutil addTo累计全结构BOM，相对Layer不改BOM，默认32项代绑定LRU。实际CPU盒轮廓/半透明盒/组合支持距离/层/展开扫描帧额度与展示命中隐藏，普通白/未加载黄轮廓保留；DISPLAY_MATCH等五状态仅代表state观察，不授予成型权威。准确world/intent/request/model/generation/statuses/cursor私有round在observer回调后全量重验，旧成功/失败不能覆盖替代意图/世界/代。见[结构定义](structures.md)。

- C固定原候选独立三项P2已闭环：Forge缺ID先containsKey避免默认AIR，isBlockLoaded(position,false)排除EmptyChunk且不加载，observer重入复核精确私有round并使旧异常无权取消替代round。实际cleanroom mapped MC/Forge源码完整依据与原/修正候选清单保留。推广首次MCP reformat把两个既有共享文件的IDE旧文本写回，focused compile真实失败（缺2参cache与previews入口）已留日志/写前，随后MCP.apply_patch恢复已审增量；必要Request static显式owner、局部非空/API unused/deprecation inspection修正另存delta-1/2，逻辑权限保持。首完整build只因8个新增生产Java LF换行Spotless失败，捕获delta-3准确before后仅转CRLF，normalizedTextEqual 8/8，不运行全项目spotlessApply。

- C新增26项纯行为，focused26 tests /2 suites、扩大受影响126 tests /14 suites均通过；正常最终 `gradlew.bat build --console=plain` 1417 tests /178 suites，failure/error/skipped均0，assemble/Spotless/test/check通过。12 Java本机MCP逐文件get_file_problems(errorsOnly:false)全级零，无timeout/isError；完整read_file项目文件文本/磁盘12/12一致，不据此声称未保存Document；MCP build_project isSuccess:true/problems[]。12 Java构建前后及最终MCP SHA稳定。准确formal-before、462份既有背景修改与INDEX备份保护基线、原/修正候选与窄delta、原失败日志、focused/affected/full原XML、最终12源码和15路径统一清单/快照入口 `build/staging/structure-preview/verification/`。未推送、未启动Minecraft/服务端，未用Bootstrap/FML/native Block/Item测试fixture；真实OpenGL/World/注册表视觉实机未验收。完整纹理方块模型、复杂模型隐藏/碰撞/VBO/Bloom、预览GUI/JEI、结构准备工作预算、其他剩余Java与最后CT仍继续，Applied-Flux暂缓；整体重开发未完成。

- 2026-11-08 R32 机器声明配方池与动态选择本阶段已实现并验证。`MachineType.Builder.recipePool(ID)` 与不可变 `recipePoolIds()` 声明静态池，`RecipeRegistry.freeze(types)` 在 RecipeRegistrationEvent 后预检全部前向引用，再同次发布 canonical 池、`RecipePool.machines()` 机器反查与目录；失败不部分发布。`MachineInstance` 可继承，框架实际唯一调用 `getRecipePools(RecipeCatalog)`；装配 `instanceFactory` 在新建/恢复都交付准确 canonical type 的全新空实例。默认 typed 机器仅声明池，零声明/空动态选择没有自动候选；显式 untyped 库实例保留传入全目录，动态可选任意传入 canonical 池，伪造/异目录拒绝。

- 每个逻辑扫描 pass 只采样一次，在 RecipeWorkBudget yield 间复用，fresh 等价 immutable List 仍能推进；ADMITTED/EXHAUSTED/安全 reset 后重新采样，原目录顺序/跨池 canonical recipe 去重和池内 group 过滤保持。同步和 bounded admission 把准确 Selection 交付原工位；活动/执行/faulted attempt 拒绝 reset，先结算原 probe/source 清理义务。既有直接 start/startIn、运行/恢复/detach 进程和全部资源/FE/研究/计算/并发/owner/deadline/source lanes 保持。JEI 直接消费静态 pool.machines()，注册实际 canonical 控制器原生 catalyst，默认页本地化机器数与名称/ID tooltip；运行时选择不改静态关联或分类。

- 新增14行为，focused37 tests /4 suites、额外受影响92 tests /12 suites、旧自动扫描fixture复验12 tests /2 suites全通过。首focused37/1为headless I18n locale缺失，测试同包轻量Locale helper初始化并恢复null后37/0；无反射、Bootstrap/FML/nativeItem初始化。首完整build因Catalog/Slots行尾Spotless失败，按输出确认逻辑文本相同后仅CRLF修正；随后完整1391/4是两旧typed机器fixture缺显式池声明，先捕获准确before，再按实际catalog补.recipePool且保留全部原扫描/生命周期/预算断言。正常最终 `gradlew.bat build --console=plain` 1391 tests /176 suites、failure/error/skipped均0，assemble/Spotless/test/check通过。19 Java本机MCP逐文件 `get_file_problems(errorsOnly:false)` 零错误/警告/弱警告、无timeout/isError；完整 `read_file` 项目文件文本/磁盘19/19一致，不据此声称未保存Document；MCP build_project成功、21源码资源测试构建前后与最终MCP SHA稳定。原失败日志/XML、准确formal-before与追加before、固定候选及修正delta、最终输出/统一清单见 `build/staging/machine-recipe-pools/verification/`。背景修改与INDEX备份保留；未推送、未启动Minecraft或服务端。真实OpenGL、原生catalyst实机、JEI额外联动及整体剩余Java/渲染/CT不计本阶段完成。

- 2026-11-08 块二 B 扫描内部工作预算本阶段实现与验证已完成。RecipeScanningSystem 在原组件/lifecycle 游标处把真实 ScanAttempt 交给 MachineRecipeExecution；同一 owner 以原 current attempt/deadline 驱动目录 union/顺序、index 交集、factory 增量创建、属性祖先/overlay 读取、固定 IO/START probe 与 admission，候选/probe 限额保持独立。内置访问在执行处计费，暂停保留准确游标、进程及预留，不用候选数掩盖内部成本；无义务的纯暂停只复用无授权事实，跨 tick 重捕获当前来源/许可。旧同步 scan 和 Stage.acquire 的子段保持原语义。

- 同轮先捕获全部隐藏纯 kernel 再派发，Preparation/Prepared/Scoped/Stage 贯通精确 captureOnlyPreparation 许可；默认 false，资源初始事实/Timeline 捕获可推进，FE 和 opaque 副作用回调保持原序，Prepared entered 后不再允许穿越。root/nested preparation 派发前按 stage/path/expected identity 撤回进程缓存；严格嵌套 flat candidate parent 链恢复原 ancestor，pop 仍严格 LIFO。每个 continuation owner prepare 返回后重新检查 forwardAllowed 才捕获下一批，失权只沿原 rollback；successfulTicks 溢出先 O(1) 拒绝，正常同步 TICK 建立准确 activeTick。

- StorageFence claim、ResourceBatch 分组/标量与事务预检、source apply/query/resolve、Slotted 原槽/部分日志和 notification 的内置循环均按实际工作续办；精确 partial native token 保留到确认，退款先按全量撤销量检查总余额溢出，再重验每个原 part，失败前不改槽/余额/revision。取消的原部分 claim 准确 drain 后，failed forward bind 的独立 additional cleanup 用原附加事务完成；UNKNOWN 业务完成前不退材料。source.fullySettled 使用 O(1) confirmed count，局部回退的 ROLLED_BACK 后缀不能掩盖仍 APPLIED 的历史前缀。明确 commit 拒绝决定 ROLLBACK 时本片继续原清理；正常 terminal batch 等待真实退出、消费/reclaim 一次 receipt；预算耗尽返回准确 pending，Success(false) 且 source 未 workYielded 仍为 UNKNOWN，不重播。外部默认 snapshot/matcher/comparator/opaque callback 是合作回调边界，标量算术保持必要溢出与事务预检，不能把外部回调内部耗时当作可抢占。

- B 最初候选 92 tests / 12 suites 全过，但扩大受影响原运行 628 tests / 83 suites 有 41 failures；原固定49源码/XML与准确写前保留。按共同根因修复而非增预算或删业务断言；新增双槽退款溢出1项，最终受影响 629 tests / 83 suites 全过，最后两个授权重验定向 41 tests / 3 suites 全过。旧 PureRecipePreparation fixture 时机调整在原8单位预算驱动到 first hold 后取消，保留全部 hold/cancel/最终余额断言；另一次正常 full build 1377 tests / 174 suites 有2个研究站回归失败，原输入/XML保留；修正测试包装器在owner捕获前截取空kernel的时机并保留原reservation/终态，生产仅使明确Decision.ROLLBACK的commit拒绝在同片续原清理，原断言/预算不变，研究站/协调器/网络定向37 tests / 3 suites全过。overlap 强化为 workPerAdvance(1)、两实际 native worker latch 会合，晚 opaque 回调验证前两个 hold 已真实预留。最后正常完整 `gradlew.bat build --console=plain` 1377 tests / 174 suites，failure/error/skipped 均0，assemble/Spotless/test/check通过；52 Java 本机 MCP逐文件 `get_file_problems(errorsOnly:false)` 零错误/警告/弱警告，无 timeout/isError，完整 `read_file` 项目文件文本/磁盘52/52一致，不据此声称未保存 Document。MCP build_project成功、52 Java构建前后与最终MCP SHA一致。准确49写前+3追加写前、6文档真实写前、历史失败输入、checkpoint-12研究修正后52Java、最终统一清单/快照、原日志/XML、独立审计与保护结果见 `build/staging/recipe-scan-budget/verification/`。未推送，未启动Minecraft或服务端；本阶段不表示任意首次tick投影、结构预览/复杂渲染、JEI额外联动或游戏验收完成。

- 2026-11-08 结构 A 启动期严格两阶段 JSON 与共享目录/机器装配原子发布本阶段实现与验证已完成。CommonProxy 的 PreInit 只严格解析并冻结结构 DTO，PostInit 经内置/外部谓词注册事件 freeze 后收集 Java 定义，解析完整 JSON/Java 子结构 DAG，并在全部机器引用/装配检查成功后一次发布 MachineTypeRegistry 的私有不可变 ResolvedRuntime；失败不发布半套状态。StructureCatalog 保留未被机器直接引用的定义及稳定代身份；模板/切片、canonical 子对象、独立候选 NBT OR 与额外谓词 AND、相对验证器读取/旋转、冻结 regex、translationKey/LocalizationEnum 名字与独立 display 均已接。DAYTIME 捕获真实 world.isDaytime，与 day-cycle WORLD_TIME 独立。详见[结构定义](structures.md)。

- A 的独立候选审计四项已修复：Gson 2.2.4 的最小词法补丁只检查字符串外完整 token，合法 `1E-3` 继续交给外部数值参数，`truE/falsE` 拒绝；结构根只有真正不存在或可访问空目录才接受为空，非目录/读取失败报告；工厂未知 ID 准确定位 `$.validators[0].id`；整数按精确数值与 signed int 范围判断，`1/1.0/1e0` 等价，非整数拒绝且范围检查先于 stripTrailingZeros。不升级 Gson、不增加第二套解析器。新增 21 项真实纯行为测试，正常受影响运行 112 tests / 14 suites、完整 `gradlew.bat build --console=plain` 1285 tests / 161 suites 全部零失败/错误/跳过，assemble/Spotless/test/check 通过。18 Java 本机 IDEA MCP `get_file_problems(errorsOnly:false)` 零错误/警告/弱警告、无 timeout/isError，完整 `read_file` 项目文件文本与磁盘一致，不据此声称未保存 Document；MCP build_project `isSuccess:true`、`problems:[]`，18 Java 构建前后及 MCP 检查 SHA 一致。原始候选与审计、修复候选、准确 formal-before、统一 final 清单/快照及原始输出保存在 `build/staging/structure-json/`，测试 XML 见 `test-results-affected-final/` 和 `test-results-full-final/`。未推送，未启动 Minecraft 或服务端，未添加 Bootstrap/FML/native Block/Item 测试初始化。

- 2026-11-08 结构 B 运行中重载与客户端权威目录/缓存同步已实现并验证。实际 permission-2 `/pe_structures reload` 经原 TaskScheduler joined owner boundary，复用 A 严格 DTO reader/完整 JSON+冻结 Java resolver，预检全部机器结构引用、准确 loaded host 与有界客户端展示数据后原子替换一次 registry；canonical 装配对象保持。整批 callback-free 撤销旧配置身份后才逐宿主暂停、安装新配置并立即重匹配；同朝向也清除/重建公开仓室与结构组件，过期成功/失败和复用 host 的旧 lifecycle 无发布权。pause 回调失败保留旧目录/client sequence、旧配置为 null 且旧绑定暂停/故障，不安装新配置、不恢复旧授权；已提交目录在后续个别刷新回调异常时仍广播并报告原异常。

- 实际 GLOBAL Loaded 回调仅记录精确 machine/host/lifecycle，离开 load gate 后自动登记独立 ReloadableStructureHost；显式 ControllerStructureUpdates owner 不重复构造、不由 service 代 tick。外部宿主无须继承内置 TE，自定义生命周期 registry 可交付实际 Loaded；需实现 callback-free install 与永久精确 structureLifecycleCurrent。live server session 使用其原 scheduler，foreign scheduler 的公开构造→attach→register 显式拒绝发生在任何表写入前；无 Session 的独立逻辑 owner 能力保持。服务器登录发送当前完整展示图，Template/Slice 原相对几何、共享 child 身份、名字/display 保留，opaque 外部 shape 显式提供 preview 职责后才有几何；不发送 matcher/factory。UUID session/成功 sequence、8 MiB 有界严格 UTF-8 codec 与实际 16 KiB 分块只在完整合法新代到齐后一次替换客户端 view/cache，部分/旧代/错连接/冲突/畸形数据保留旧完成视图；断连清理且旧断连不清新连接，同 manager 重复通知不清目录，缓存与订阅按精确代/对象身份隔离。

- B 原 22 项行为初次正常运行通过，独立 max 审计发现 foreign scheduler 静默略过造成第二 owner 的 P2，最小实际入口拒绝修复及第 23 项纯行为/直接静态转发复核闭环，未增加测试 API/native Session fixture。最终受影响正常 Gradle 187 tests / 24 suites、一次完整 `gradlew.bat build --console=plain` 1308 tests / 164 suites 均零失败/错误/跳过，assemble/Spotless/test/check 通过；24 Java 本机 IDEA MCP errorsOnly:false 全级零，全部 isError:false/无 timeout，完整 read_file 项目文件文本与磁盘一致，不据此声称未保存 Document。MCP build_project 成功，26 源码资源完整构建前后与 24 Java 最终 MCP SHA 一致。独立审计 `build/staging/structure-reload/audit-b.md`，准确正式写前/只读候选/历史 checkpoint/修正 delta、统一最终清单与快照、真实 XML/MCP/构建输出见同目录。1063 个非本阶段源码/文档文件 SHA 与推广前一致，索引保持空；本阶段实现与验证已完成、未推送，未启动 Minecraft/服务端或新增 Bootstrap/FML/native Block/Item 初始化。后续仍包含预览/投影渲染、切片/BOM/display override 消费、模型隐藏、复杂渲染与实机验收，不能将全部结构功能标为完成。

- 2026-11-08 块二 A 正式模式与独立宿主已实现并验证：公开 `PlannedMachineTask extends ScheduledTask` 仅交付当前真实 `MachineInstance`，Instance/Controller 与外部包装共用原机器执行流程。公共三参 TaskScheduler 默认安装机器入口，显式内部 custom factory 保留；无契约/无 lifecycle 的正式注册及 Runnable 正式提交仍拒绝。原 NetworkRecipeExecution/Factory 就地改名 MachineRecipeExecution/Factory，泛化执行不依赖 PN；ServerTaskSchedulers 仅追加普通 CONCURRENT NetworkRecipeWork admission 与真实 tick/refresh，研究-before-ordinary 原顺序保持。全部 mode 采样识别 typed 正式宿主，捕获原 Registration、active、宿主/底层 mode、机器与 lifecycle；独立 tickGeneration/tickOpen 撤销旧前向权。准确 pending 先发布再进入 lifecycle gate，重复同机宿主在 gate 前拒绝。owner prepare 在 capture 冻结原 callback，formal 组件边界刷新后再次重验 current，再改变 begun/cursorDone 或执行 begin/advance/finish；失权复用原 retire/cleanup，旧 pending 不取得新 deadline/callback/授权。MAIN → CONCURRENT join → planned、资源/FE 来源并行、PN numeric 随并行量与 THREAD 整机 1 的规则保持；扫描内部预算未纳入 2A。

- 2A 新增 5 项实际宿主行为，覆盖公共三参 scheduler + Controller.load/register 的无 PN 资源/FE START/TICK/END、两纯 kernel 重叠和 owner 组件顺序、外部包装/登记替换、同机别名拒绝、mode/active/绑定变化及 owner prepare 撤权后后继 normal/recipe 不执行、余额不变与 gate 释放。原 PN numeric/THREAD、实际 source apply 退出/卸载补偿、UNKNOWN/旧 tick/tryClose 的 3 项用例运行 CONCURRENT 与正式双模式；原控制器拒绝正式注册的测试按新语义改为成功注册和 INVALIDATED 双清理异常聚合、准确注销/不重放。正常定向 18 tests / 2 suites，最终受影响 170 tests / 20 suites，完整 `gradlew.bat build --console=plain` 1264 tests / 160 suites 均零失败/错误/跳过；assemble、Spotless、test、check 通过。12 Java 本机 IDEA MCP `get_file_problems(errorsOnly:false)` 零错误/警告/弱警告、无 timeout，完整 `read_file` 项目文本与磁盘逐行一致，不据此声称未保存 Document；12 源码在完整构建前后 SHA 稳定。证据 `build/staging/planned-mode-hosts/verification/targeted-2/`、`verification/affected-final/`、`verification/full-final/`、`idea-final-raw.json`、`idea-final-verification.json`；只读 P2 窄审见 `audit-2a.md`，写前保护/真实 baseline、统一最终清单和不可变快照见 `formal-write-before.json`、`formal-baseline/`、`final-manifest.json`、`final-verified/`。最初新 fixture 漏工位 codec 导致 5 项初始化失败、旧正式拒绝断言导致受影响 1 项失败，修正及中间记录保留；没有初始化游戏/FML。既有背景修改与 JEI 本地提交状态保留；本阶段实现与验证已完成，未推送、未启动 Minecraft 或服务端。

- 2026-11-08 JEI 配方池默认/独立自定义页面已接入：HEI 4.35.1 原生分类/包装/ingredient 生命周期，客户端按稳定池 ID 发布一个生效页面实例；默认 IO 最大槽数布局与每侧 16/信息 4 分页，独立 custom 直接实现同一接口并拥有自己的背景、坐标和交互。公开展示提供器仅按准确 type 只读定义，不执行 matcher/modifier/随机或运行阶段；AEKey/GenericStack 保存原 long，单位查询图标与真实数量分离，FE 独立说明，LocalizationEnum 标题/文案及两语言各追加 31 键。全池 display 与当前全部 registered ingredient 统一 capture 原生 helper UID，任何 wrapper/index 发布前对所有已知冲突 key 一致降级、保留原图标来源/long/条件及提示；正常查询沿原生 helper，未知后续 NBT 变体不被宣称全域精确。详见[JEI 页面](jei.md)。

- 本 JEI 阶段最终正常两 suite 12 行为全部通过，完整 `gradlew.bat build --console=plain` 为 1259 tests / 159 suites，零失败/错误/跳过，assemble/Spotless/test/check 通过；17 Java IDEA MCP `errorsOnly:false` 零错误/警告/弱警告、无 timeout，逐文件完整 `read_file` 项目文本与磁盘一致，不据此声称未保存 Document buffer；MCP `build_project` 返回 `isSuccess:true`、`problems:[]`，19 源码资源在完整构建前后 SHA 稳定，17 Java 在 MCP 验证后无变化。证据 `build/staging/jei-pool-migration/verified-jei-tests-result.json`、`verified-jei-test-xml/`、`verified-full-build-result.json`、`verified-full-build-test-xml/`、`mcp-final-problems.json`、`mcp-final-read-disk-consistency.json`、`mcp-verified-build-project.json`、`verified-pre-full-build-sha.json`、`verified-post-full-build-sha.json`、`verified-after-mcp-source-sha.json`。独立 P2 窄复核及最终验证见同目录 `audit.md`、`final-audit.md`；真实写前 baseline、22 路径精确最终清单及不可变快照见 `formal-baseline.json`、`docs-write-baseline.json`、`final-manifest.json`、`final-verified/`。早先真实 Item fixture 意外触发 FML Loader 并失败、发生日志轮转；原记录/日志保留，修复后只用已有轻量 AEKey/ingredient fixture 验证跨池及 registered 集合 UID 冲突、正常对照查询、原 long/图标来源，不能冒称真实 ItemStack/NBT/native helper 运行通过。未启动游戏或服务端；真实 OpenGL 与客户端原生查询未验收，额外配方转移/一键填充/书签/结构预览/历史 decorator 资产不计本阶段；已本地提交 `caf721849b8cc01d96e16a66717407daa0fafcc4`，未推送。

- 2026-11-08 块一真实 pure prepare/冻结事实/内部工作预算已实现并验证：服务器 CONCURRENT 网络配方与研究材料消费者复用既有 runPrepare，owner 绑定与纯 kernel 分离，派发前保留准确 Batch、等待实际退出并按原有序结果发布一次。资源 owner 按来源/数量/revision 增量捕获，当前余额合并、需求复制/缩放、选择、预检、真实预留及锁安装都在实际访问处扣减；FE 包括空/无效来源访问。概率、随机逐次抽样、动态完整匹配/规范 NBT 编码/排序及 payload/source 精确内容证明在 worker 续办，动态匹配先保留全部排序结果，owner 过滤当前非零可用项后才限 maxCandidates。透明暂停保持原获取段及准确 token，不人工 stage/append/expose；取消退款，UNKNOWN 保留原确认义务。网络及 ResearchStationWork.drive 仅在原 deadline 与原 current attempt 内继续 work yield，不续权或重充 numeric。进程缓存只保存无授权纯事实，跨 tick 重捕获来源/permit/lease，终态清除且不保存；ResourceRequirement/ResourceRequirementPatch 复用私有规范化冻结列表，owner 不再深遍历 payload.equals。旧 Stage.acquire 同步模式与 prepared 模式各自继承到后续子段，两个原手动 deferred 检查点回归已通过。

- 块一最终正常 `gradlew.bat build --console=plain`：1247 tests / 157 suites，零失败/错误/跳过，assemble、Spotless、test、check 全通过；33 Java 本机 IDEA MCP `errorsOnly:false` 全级零诊断，read_file/磁盘 33/33 一致，MCP build_project 成功，34 源码/资源文件构建前后 SHA 一致。独立只读审计无剩余确定缺陷，见 `build/staging/planned-consumer-audit/review-block1-final.md`。证据 `build/staging/recipe-pure-prepare/verification/full-final-2/`、`idea-final-33.json`、`idea-verification-result.json`、`idea-build-final.json`、`formal-build-sha-stability.json`；原代码写前基线 `formal-before/`，文档写前基线与源码/资源/文档统一最终清单、不可变快照见同目录 `docs-write-before-manifest.json`、`final-manifest.json`、`final-verified/`。外部默认 snapshot、matcher/comparator 与 opaque callback 仍是合作式单次回调边界；正式 PLANNED_PARALLEL、独立宿主自动接线与扫描预算属于块二，不能以本块显式入口冒充完成。Schema 5 永久破坏材料恢复、R30 接口盘和共同导入状态保留；未推送，未启动游戏或服务端。专题见[执行边界](planned-execution.md)、[配方](recipes.md)、[网络消费者](network-recipes.md)及[功能核对](recipe-feature-parity.md)。

- 2026-11-07 永久破坏研究材料会话已实现并验证：真实 ControllerBroken/未装配 raw 控制器→World 生命周期接线，先等待原 source/fence/owner 退出；同服 suspend 保留原 process 仅取消现场，成功 resume 释放旧引用；历史阶段 IO 不退款，已决定 UNKNOWN 仍确认原结果。cold raw 无已拥有进程/token 时精确终结局部恢复状态，取消故障拒绝旧 tag 再保存。queued/parked 和 replacementData 保留准确当前保存身份，native 已换方块时不将新方块认作旧控制器。Schema 5 保存可选原物理方块凭据，重启后只读已加载原位置与实际 Host live/raw 身份恢复遗漏销毁；未加载、registry 缺失和外部未知均不能判毁。新增 10 项 World 行为，原 UNKNOWN 核心用例改验永久销毁，完整 `gradlew.bat build --console=plain` 1224 tests / 156 suites，零失败/错误/跳过，assemble/Spotless/test/check 通过；18 Java 本机 IDEA MCP errorsOnly:false 零错误/警告/弱警告。23 文件构建前后 SHA 一致，独立只读审计无剩余确定缺陷；原生 Chunk/DimensionManager/AE2S 调用顺序依据真实源码静态复核，不以 JVM 行为测试冒充游戏验收。源码证据见[研究站执行](research-stations.md)，报告 `build/reports/idea/research-station-destruction-final.json`，基线/准确清单/SHA/完整测试证据 `build/staging/research-station-destruction/`。本阶段已精确本地提交，未推送，未启动游戏或服务端，原背景保留。

- 2026-11-07 扩展阶段已完成实现与验证：AE2S 物理基类/开放继承、仓室接口/GUI、流体每次 fill/drain 转移限额及 clear/source fence、组件亲和和任意轻量结构端口；MachineAssembly Schema 2 持久保存成型次数、同代 refresh 不增，恢复不带形成授权。见[组件扩展](component-extension-migration.md)、[机器持久化](machine-persistence.md)、[控制器集成](controller-integration.md)、[仓室](hatches.md)。共同定向 80 tests / 12 suites 含新增 8 项组件/结构行为；最终完整 `gradlew.bat build --console=plain` 1179 tests / 153 suites，零失败/错误/跳过，assemble/Spotless/test/check 全通过。79 Java Document/磁盘一致，IDEA MCP `errorsOnly:false` 零错误/警告/弱警告（40 本次格式改动复检，39 原始 SHA 未变复用原零诊断）；MCP build_project `isSuccess:true`、`problems:[]`，79 文件构建前后和 MCP 后 SHA 无漂移。证据 `build/staging/component-extension/full-build-final-result.json`、`full-build-final-test-results/`、`pre-final-full-build-sha256.json`、`post-final-full-build-sha256.json` 与 `build/reports/idea/component-extension-inspections-79-final.json`、`component-extension-document-formatted-final.json`、`component-extension-build-final.json`。原阻塞为 IDE Git 新文件确认对话框，用户处理后已同步并修复迟到写；40 文件受限规范化有 token/import 不变证明（11 扩展新 API、29 历史下载文件，无背景语义修改），未运行全项目格式化。准确 index 候选与四个原用户文件局部合成见同目录 `exact-index-manifest.json`；原 23 文件、其他背景修改及 `docs/INDEX.md~` 保留。下载已提交 `f180bfc`，扩展阶段已本地提交；未推送，未启动游戏或服务端。

- 普通物品化研究下载已真实接线：CommonProxy 发布材料事件注册并 freeze，ServerResearch/默认 AE2 GUI 绑定原 actor/window、队伍/活动物理数据库、槽位和 nonce，调用真实 `createOutput` 后冻结完整 native Count=1 模板及独立 long 数量。ResearchWorld 唯一 Schema 3 存档保存操作、armed 材料 intent、原成员或直属来源费用及 terminal nonce/完整 CONFIRMED 片段；费用与输出完成等级独立，DATABASE_AND_ITEM 依实际数据库已存目标而非逐成员达到目标。材料前重查 FTB/权限/物理与黑名单/互斥/原 before 预约，材料提交后按原义务恢复；来源保存失败保留 pending+after、complete 短 writer，准确 flush 成功才解约。SOURCES_COMMITTED 后不再要求当前来源恰为旧 after。未知材料/交付凭据不补扣、不补发，明确完整 before 才能 abort。详见[物品化下载](research-downloads.md)。
- 本下载阶段新增 18 项 World 行为测试，全 `gradlew.bat test --console=plain` 为 1164 tests / 150 suites，零失败/错误/跳过。World 核心 8 Java、材料修复 2 Java、旧 schema 契约测试 1 Java 均取得 IDEA MCP errorsOnly:false 完整零错误/警告/弱警告，证据 build/reports/idea/download-world-final.json、download-world-verification-final.json；平台/来源检查见 download-platform-final.json。41 槽行为测试实际发现并修正最后槽移除后空 NBT list 原生存盘形态导致的材料 after 比较失败；共享 ItemDeliveryTemplates 再仅递归规范 native 存盘会变型的空列表；新增一项真实 `.dat` 写回读后的已观察片段恢复测试，下载/奖励受影响 suite 在合并定向运行中全部通过（该运行唯一失败为另一阶段 fixture，已独立修复重跑）。共享 2 Java IDEA MCP 全级零诊断，证据 download-native-template-final.json 和 build/reports/tests/ae-physical-extension/combined-run-output.txt。没有启动 Minecraft 或服务端。
- 2026-11-07 R30 接口式用户盘与真实导入共同事务已完成实现、验证与精确本地提交：使用方正常注册自己的 Item 并提供物理 tier/布局；Carrier 与 ResearchDiskEncodingEvent.register 沿既有精确 AEItemKey 注册共用普通转换及原生 NBT/ForgeCaps 输出，库不内置物品、等级枚举或数量表。统一 LOWEST RightClickBlock hook 尊重已有取消/useItem DENY，在方块 GUI 前调用公开 helper 接实际导入。编码仅 researchTierForLevel ≤ diskTier；只有导入目标要求 diskTier ≤ databaseTier，完成等级独立。ResearchDiskCarrier 支持外部盘/特殊数据直接写入，不加研究树、正式配方或等级表。World Schema 4 独立盘 operation 保存原 actor/team/physical target、数据库 before/after 与准确单件/全库存 before/after；World PREPARED→player PREPARED→databaseArmed durable→DB 原子内容+receipt/真实恢复源回读→World DATABASE_COMMITTED→单槽消费/玩家 COMMITTED durable→World COMPLETED→双方凭据清理/RELEASED。未 armed 可准确取消；首次明确拒绝可安全 ABORTING，未知 callback/落盘结果及 armed 缺失凭据不猜成功、不重扣或丢义务。原物理 UUID/owner/位置/存储绑定恢复独立于换队和重选；正常数据库更新保留 receipt。服务器实际右键、Java 请求/取消、登录/tick 及原物品保护已接。最终 29 Java IDEA MCP errorsOnly:false 零错误/警告/弱警告、无 timeout，源码构建前后 SHA 一致；新增 35 项实际行为（World 23、数据库侧 12），覆盖故障/nonce/tier/权限/单槽/原物理目标/native DB.dat 与 RegionFile 写回读和重载，共同完整 build 1214 tests / 156 suites 零失败/错误/跳过、assemble/Spotless/test/check 通过。独立只读审计三项已闭环，报告 build/staging/research-disk-audit/report.md。当前 main/dev/sources Jar 逐项核对，Carrier/Interactions 存在、内置盘类/模型/专有 item 文案零残留。证据 build/reports/idea/research-disk-inspections-final.json 和 build/staging/research-disk-workflow/full-build-final-result.json、full-build-final-test-results/、pre-build-java-sha256.json、post-build-java-sha256.json、jar-verification-final.json。基线、源码修改前副本和受限格式证明见 `build/staging/research-disk-workflow/`。盘阶段已精确本地提交，未推送；未启动游戏或服务端。详见[物品化下载](research-downloads.md)。

- 数据中心下载与自动同步阶段新增 44 项行为测试，覆盖云权限/成员与只读边界、真实外部存储授权、连续下载与同 tick 预算、普通升级过滤、dirty 异常保留已写内容、数据库分页/编解码和旧点击换队。完整构建 1093 tests / 143 suites 全通过；20 个 src Java 加 Tags 共 21 文件 IDEA MCP errorsOnly:false 零错误/警告/弱警告，build_project 成功。证据 build/reports/idea/datacenter-download-final.json。原 23 份修改保留，未启动游戏或服务端。

- 数据中心普通下载、自动同步与 GUI 已接：ResearchWorld 捕获当前云来源和动作权限，ResearchDataCenters 按外部存储接口核对准确物理实例；DataCenterResearchAccess 写后刷新且沿用原 tick 预算。自动同步在研究结算后的首个普通准备边界每 tick 一次，仅升级已存普通多等级研究。数据库页绑定最后绘制的队伍/数据库/条目；原研究页的开始/接管/黑名单也补齐原队伍端到端绑定，个人奖励仍独立于队伍。详见[数据中心](data-centers.md)。

- 研究客户端已接入：ResearchWorld.project 按当前成员和权限产生只读视图，不创建来源/保存/执行开始条件；默认 GuiResearch 直接继承 AEBaseGui，ContainerResearch 复用 AE2 GuiSync/窗口动作，提供目录、队列、奖励、文案和图标，以及开始/接管/黑名单/领取。原队伍与准确 queue entry、窗口和玩家实例参与校验；本人历史奖励不依赖当前队伍。主列表/详情各 6 行分页，完整选择组可达。MC 同步先于输入的时序通过最后绘制身份与目标值绑定处理；旧 Gson 不支持 record 动作参数的问题已在研究与原机器分页 DTO 一并修正。详情见[研究界面](research-gui.md)。
- 研究视图与 GUI 阶段新增 40 项行为测试：只读投影的权限/成员/重入/保存边界、分页与实际进度/材料映射、完整奖励组浏览、严格 packet、文案文件/schema，以及实际 Gson 动作编解码。完整构建 1049 tests / 138 suites 全通过；20 个 src Java 加 Tags 共 21 文件 IDEA MCP errorsOnly:false 零错误/警告/弱警告，build_project 成功。证据 build/reports/idea/research-gui-final.json。没有启动游戏，原 23 份修改保留。

- PN 普通配方消费者已接通：NetworkRecipeExtensions 在真实注册事件中有序发布；NetworkRecipeWork 合并机器默认与逐配方研究/数值需求，真实 START/TICK/END 检查选中物理数据中心、按并行量占用 numeric，并按整机 UUID 共享一份 THREAD。扫描不占额度；授权失效与物料/FE/业务同阶段补偿，历史完成 tick 不重扣或退款。
- 物理数据中心已有外部 DataCenterStorage 接口、MachineDataCenterStorage 组件及严格 NBT；普通数据库下载和自动云同步已接服务器，特殊/ITEM_ONLY 不自动升级，黑名单不删除已存内容。普通物品转换事件/扣料/扣级/产物交付与恢复已接；接口式分级盘编码/真实导入消费与数据库共同恢复已完成，使用方自行注册盘物品/等级布局。
- 服务器默认 CONCURRENT 网络机器已自动进入 owner 协调：保留真实机器游标、扫描顺序、生命周期门限和原来源 lanes 并行；配方结算结束才运行后继 normal/post。多工位与别名不重复执行；旧 tick、卸载和 UNKNOWN 保留原代清理。显式 MAIN 沿用同步；独立三参 TaskScheduler 默认接 typed 正式机器，普通 CONCURRENT 网络 admission/refresh 由服务器注入。块一 pure prepare/预算、2A 正式模式及 2B 扫描内部预算均已接并验证。详见[配方消费者](network-recipes.md)。
- 真实计算物品供给已接通：注册表在资源表 freeze 后发布；MachineComputerComponents 复用公开通用仓槽，按 committed 内容和 long 数量累计单物品限额后的供给。Sources/provider/StorageContext 版本证明在外部 FE/材料锁及 source fence 内不重读、不追加锁。未知普通物品不供给，实际仓负责内容恢复。
- 研究站显式 Java 消费者已接通：真实站点捕获/续办、同维度合摊来源、完整材料周期及 END 同批 grant/completion。材料一次成功 TICK 与速度无关，独立并行基数为 1，保留后续选择/属性效果；原 source lanes/退出/UNKNOWN 逻辑复用。完整材料 codec 可对新宿主恢复，只重试未成功阶段。详见[研究站执行](research-stations.md)。
- 检查点与候选局部回退已接真实执行：RequirementAlternatives 在候选开始前建立 ResourceBatch.Savepoint，Blocked/Failure 后只撤销候选及完整嵌套后缀，确认后按声明顺序改选。同步和 PlannedRecipeCoordinator 共用原 fence/来源 lanes；跨工位成功前缀保留，普通 continuation 仍可跨来源并行。UNKNOWN、超时及未退出回调保留原 Stage 和补偿义务，取消扩大为整批回退且不重放，见[检查点审计](checkpoint-execution-audit.md)。
- 奖励效果前凭据阶段新增 27 项行为测试，覆盖 prepare/世界检查点顺序、保存失败与失权、完整 NBT 凭据、双文件未发出证明及加载合并后普通保存不降级。完整构建 1009 tests / 134 suites 全通过；11 个 src Java 加 Tags 共 12 文件 IDEA MCP errorsOnly:false 零错误/警告/弱警告，build_project 成功。实际玩家加载时序与生产 Jar 的 readEntityFromNBT 映射已核对；未启动游戏。证据 build/reports/idea/research-reward-receipts-final.json。原 23 份修改保留。
- 研究站自动服务器阶段已接：ResearchWorld 每队持有材料消费者，调度器在普通工作之前持有 PlannedExecution；来源未退出或 UNKNOWN 阻止新捕获，结清后保存。Version 2 世界存档绑定准确队头/原站/完整材料；失权后的 stored 会话凭真实原站只做取消，异常保留原进程不重放。已结清异常释放执行所有权并令世界 faulted，正常业务 Failure 清理后保留队列以供后续工作。
- 正 tier 玩家 Java 入队已接：ServerResearch.requestStart 复用 MAIN 提交与已有刷新，执行时重查玩家/FTB/原publication；ResearchStations.admission 只读实际设备等级与当前可用 numeric，不抢 THREAD、不扣材料。客户端界面和 packet 已接入，见[研究界面](research-gui.md)。
- 服务器奖励 Java 领取已接：ResearchWorld 持有准确 RewardSession，逐次完整世界检查点仅放行自己的玩家写入；旧 pending 先重写，组/片段不重放。ServerResearch.requestReward 走 MAIN 并重验实际玩家会话；确认落盘后清交付标签，登录及掉落后续加载补清已确认片段。平台文件证据与剩余恢复保护见[服务器奖励](research-rewards.md)。
- 奖励明确未调用/零效果的尝试保存 RETRY_PLANNED，重试保持原计划。原生交互保护已接：必要 Mixin 在原 MAIN 方法阻止物品操作，保留死亡奖励并在 Clone 前移交，保护光标关闭/存档、装备损耗、掉落更新及漏斗提取；不取消玩家死亡。共享查询位于独立 API 包，第三方直接改栈仍须遵守该契约。确认清理先重写原 pending，不能根据只读内存快照提前清标签。
- 奖励效果前持久凭据已接：prepare 保存玩家 PREPARED，世界保存 DELIVERING 后先持久 ISSUING 再操作物品；准确未发出恢复先保存 RETRY_PLANNED。玩家加载时合并 live/UUID.dat/单人 Data.Player，任一 ISSUING 或缺失源保留未知，防普通保存覆盖强证据；确认后仅删除准确自身凭据。
- 接口式研究盘和特殊磁盘共同持久恢复、Schema 5 永久破坏材料会话与块一实际 pure prepare/预算已完成；2B 扫描内部预算已完成；仍待个人遗忘/管理员操作、结构投影/复杂渲染/JEI 额外联动和最终 CT。普通物品化下载已真实接通，整体 PM/PN 重开发尚未完成。

## 阶段记录

以下按各阶段当时状态记录；当前完成度以上方及索引为准。

- 2026-11-07（普通物品化研究下载）：对照旧 PN 实际 execute/resume/材料凭据与原来源义务后接通注册、真实服务器/GUI、唯一世界 Schema 3、准确槽位材料凭据、researchId 预约、原成员/直属扣级、完整 native 输出计划及终态清理。事件成功冻结后不重跑；材料和世界保存失败保留准确 pending，after 或缺失凭据不推定效果；CONFIRMED 输出片段保留供卸载实体后续加载清标签。World 新增 18 项故障/恢复行为测试，完整 test 1164 tests / 150 suites 全通过；本子阶段 11 Java IDEA MCP 全级零诊断，证据 download-world-final.json、download-world-verification-final.json；平台和来源另有 download-platform-final.json。当时分级盘核心仅提供 addon 编码材料/输出与导入规则，实际共同导入事务后由 R30 阶段补齐；最终使用方注册物品，库不内置盘。

- 2026-11-07（研究视图与 GUI）：研究客户端已接入：ResearchWorld.project 按当前成员和权限产生只读视图，不创建来源/保存/执行开始条件；默认 GuiResearch 直接继承 AEBaseGui，ContainerResearch 复用 AE2 GuiSync/窗口动作，提供目录、队列、奖励、文案和图标，以及开始/接管/黑名单/领取。原队伍与准确 queue entry、窗口和玩家实例参与校验；本人历史奖励不依赖当前队伍。主列表/详情各 6 行分页，完整选择组可达。MC 同步先于输入的时序通过最后绘制身份与目标值绑定处理；旧 Gson 不支持 record 动作参数的问题已在研究与原机器分页 DTO 一并修正。详情见[研究界面](research-gui.md)。
- 研究视图与 GUI 阶段新增 40 项行为测试：只读投影的权限/成员/重入/保存边界、分页与实际进度/材料映射、完整奖励组浏览、严格 packet、文案文件/schema，以及实际 Gson 动作编解码。完整构建 1049 tests / 138 suites 全通过；20 个 src Java 加 Tags 共 21 文件 IDEA MCP errorsOnly:false 零错误/警告/弱警告，build_project 成功。证据 build/reports/idea/research-gui-final.json。没有启动游戏，原 23 份修改保留。
- 复用前检查了旧 PN 实际响应处理及 content/reward 元数据，确认没有现成研究 GUI；读取 AE2 窗口动作/自定义同步实现与 MC 输入顺序。测试实际发现并修正 Gson 旧版本缺少 parseReader/keySet，旧 record 参数的默认解码也经实际 class+Gson 2.8.0 取证失败后修正。准确接管 entryId 分支及平台窗口/角色证明通过静态审查；不为这条分支强造游戏 fixture。个人遗忘/管理员操作、下载/磁盘/自动同步和永久破坏会话继续保留欠项。

- 奖励效果前凭据阶段新增 27 项行为测试，覆盖 prepare/世界检查点顺序、保存失败与失权、完整 NBT 凭据、双文件未发出证明及加载合并后普通保存不降级。完整构建 1009 tests / 134 suites 全通过；11 个 src Java 加 Tags 共 12 文件 IDEA MCP errorsOnly:false 零错误/警告/弱警告，build_project 成功。实际玩家加载时序与生产 Jar 的 readEntityFromNBT 映射已核对；未启动游戏。证据 build/reports/idea/research-reward-receipts-final.json。原 23 份修改保留。

- 奖励原生保护阶段新增 2 项实际 NBT 文件行为测试，覆盖光标持久化、跨库存/光标重复、改变/缺失/损坏及单人宿主恢复。完整构建 982 tests / 132 suites 全通过；19 个 src Java 加 Tags 共 20 文件 IDEA MCP errorsOnly:false 零错误/警告/弱警告，build_project 成功。生产 Jar 已包含配置、10 个 Mixin 及生成 refmap；未运行游戏，注入点依据实际源码/字节码与编译映射核验。证据 build/reports/idea/research-reward-protection-final.json。原 23 份修改保留。

- 确定零效果恢复阶段：新增 5 项行为测试，完整构建 980 tests / 132 suites 全通过；8 文件 IDEA MCP 全级零诊断、build_project 成功。World 用例验证失败的重试记录先准确重写，再经真实 NBT 重载恢复，不依赖扫描猜测缺失；不确定回执和失权后的已观察效果继续保留。证据 build/reports/idea/research-reward-no-effect-final.json。

- 服务器奖励阶段新增 24 项行为测试；完整构建 975 tests / 132 suites，零失败/错误/跳过。9 个阶段 src Java 加 Tags 共 10 文件 IDEA MCP 全级零诊断，build_project 成功。证据 build/reports/idea/research-rewards-server-final.json。

- 候选局部回退阶段新增 24 项行为测试；完整构建 951 tests / 130 suites，零失败/错误/跳过。12 个阶段 src Java 加 Tags 共 13 文件 IDEA MCP errorsOnly:false 零错误/警告/弱警告，MCP build_project 成功。证据 build/reports/idea/checkpoint-alternatives-final.json。原 23 份修改保留，未启动游戏或服务端。

- 检查点分段执行阶段：新增 24 项行为测试；完整构建 927 tests / 128 suites 全通过，19 文件 IDEA MCP 全级零诊断，MCP build_project 成功。证据 build/reports/idea/checkpoint-continuation-final.json。

- 顺序存储原语阶段新增 17 项行为测试；完整构建 903 tests / 126 suites 全通过，9 文件 IDEA MCP 全级零诊断，MCP build_project 成功。证据 build/reports/idea/sequential-storage-final.json。

- 玩家研究入队阶段：新增 7 项行为测试；完整构建 886 tests / 124 suites 全通过，4 文件 IDEA MCP 全级零诊断，MCP build_project 成功。证据 build/reports/idea/research-admission-final.json。

- 研究站服务器/存档阶段新增 42 项行为测试；完整 Gradle 构建通过 879 项测试、123 suites，零失败/错误/跳过。本阶段 18 个 src Java 与 Tags 共 19 文件 IDEA MCP errorsOnly:false 零错误/警告/弱警告，MCP build_project 成功。证据 build/reports/idea/research-stations-server-final.json。原 23 份用户修改保留，未启动游戏或服务端。

- 研究站显式消费者阶段新增 34 项行为测试，完整 Gradle 构建通过 837 项测试、118 suites，零失败/错误/跳过；14 个 src Java 与 Tags 共 15 文件 IDEA MCP 全级零诊断，build_project 成功。证据 build/reports/idea/research-stations-core-final.json。未启动游戏，原 23 份用户修改保留；计算物品原生 ItemStack 转换仍仅静态核对。

- 计算组件供给阶段验证：新增 6 项行为测试，并将同步/planned 配方夹具接入真实供给边界；完整构建 803 项测试、113 suites 全通过，12 文件 IDEA 全级零诊断，MCP build_project 成功。证据 build/reports/idea/computer-supply-final.json。
- 服务器阶段回归覆盖真实入队/材料/END grant、跨 runtime 原站恢复、world writer 失败、UNKNOWN/关闭、存档转队清理、取消异常不重放、已结清 acquisition/commit 故障与正常 Failure、FTB 部分不可用和 owner callback 恢复。手动 COMMITTED 保存失败仍由既有 ManualResearchTest 验证；服务器分支的适配器分类静态复核，不伪称无游戏测试已执行真实背包。
- 检查点再次核对 PM：外层共同回滚必须保留，阶段可见性修复还需同事务临时资源/补偿额度及受控子阶段推进；当前未改实现，详见[检查点审计](checkpoint-execution-audit.md)。
- R29 的顶层材料阶段顺序已按真实进程实现；既存 CheckpointRequirementSystem 内部的子阶段预获取/延后提交仍需修正嵌套 selector 顺序，不能据顶层周期验证声称任意嵌套组合已完成。
- PN 普通配方阶段验证：新增 56 项行为测试，完整 Gradle 构建通过 797 项测试、112 suites，零失败/错误/跳过；50 个 src Java 与 Tags 共 51 文件 IDEA MCP 全级零诊断，build_project 成功。证据 build/reports/idea/network-recipes-final.json。

- 服务器研究阶段已完成：ResearchWorld 管理共享玩家来源、队伍研究/黑名单/队列/手动会话；ServerResearch 在真实 FML 生命周期、既有 tick boundary、主世界保存/卸载、玩家登录退出中执行，并提供 Java 手动开始/接管。独占压缩原子存档；旧 pending 先重试，关闭失败不丢会话；FTB 不可用暂停，研究失效先处理扣料与完成义务再 prune。来源、接口、修复和边界见[服务器研究](server-research.md)。
- 本阶段新增 50 项行为测试，完整构建通过 741 项测试、104 suites，零失败/错误/跳过。本机 IDEA MCP 对 16 个本阶段 Java 与 Tags 共 17 文件逐个 errorsOnly:false，零错误/警告/弱警告；build_project 成功。证据 build/reports/idea/server-research-final.json。真实文件 IO 有测试，未启动游戏；原 23 份用户修改保留。

- 手动研究执行阶段已完成：ManualResearch绑定准确队列项，ManualMaterials按requirementId/inputIndex保留独立进度、每个未完成项各投1个；公开ManualResearchInventory与真实Minecraft背包实现保存完整before/after及PREPARED/COMMITTED/SETTLEMENT_CONFIRMED。九状态会话/NBT、暂停接管、冻结成员/等级/时间的完成传播和准确队头删除已接到执行链。正常缺料不固定PREPARED库存；世界checkpoint异常先重存准确状态，同进程未消费证明允许补准备，重载缺证据仍不重扣。旧source的41槽范围与同步执行保留，移除PM planned桥接。服务器存档owner、tick/登录退出/成员协调及操作入口仍待接，见[手动研究](manual-research.md)。

- 本阶段验证：`gradlew.bat spotlessApply build --console=plain`通过691项测试、101 suites，零失败/错误/跳过；新增44项材料计划、会话/NBT、真实队列/完成状态机及回执恢复逻辑测试。IDEA MCP对本阶段14个src Java和Tags共15文件逐个errorsOnly:false，零错误/警告/弱警告、无超时；build_project成功。证据`build/reports/idea/manual-research-final.json`。未初始化Bootstrap/FML或运行游戏；真实Minecraft背包和磁盘IO尚无实机验收。原23份未暂存修改完整保持。

- 配方事件专项复核：独立子代理重新核对PM定义、预设和调用点。功能清单移除机器tick及机器生命周期，明确区分需求START/TICK/END、选择提交回调、检查点/属性效果、动态matcher条件与进程钩子。进程Pre/Normal/Post内置回调为空；PE公开RecipeProcessFactory支持按配方安装外部组件，scanner调用工厂、process实际派发，不能只看MachineRecipe字段判断扩展缺失。旧Failure清空工位且继续POST，没有独立取消/失败事件，PE cancel为新增清理。对应Java调用已核对，CT桥和速度便捷预设仍待最后处理，PN逐配方研究/计算消费者仍缺。此次仅更新文档，未构建、未改Java，现有源码修改和未提交服务器研究阶段保留。

- 研究启动/队列阶段已实现：ResearchPermissionPolicy保留PN默认同队/管理角色规则；TeamResearchStart在当前证明下校验权限、设备等级、结构资格与真实actor/resources条件后入队，不扣物料或numeric，重复/满队/忙返回业务结果。回调后重验authority及queue epoch，异常原样传播。TeamResearchQueue保留容量5、稳定entryId、多站numeric独立授予、同entry/time去重、grant/prune可逆提交及严格NBT。prune不用匿名startable缓存；队列及mutation强制准确owner线程，回滚递增epoch防旧plan复活。材料/逻辑lease/真实站点/手动session及服务器存档服务尚未接入，不能据此称完整研究流程完成。

- 本阶段验证：`gradlew.bat spotlessApply build --console=plain`通过647项测试、97 suites，零失败/错误/跳过；新增14项queue和7项启动行为测试。本机IDEA MCP对本阶段涉及的30个src Java及Tags共31文件逐个errorsOnly:false，零错误/警告/弱警告、无超时；build_project成功。证据`build/reports/idea/research-queue-start-final.json`。原23份工作区修改逐文件与阶段基线完全相同。

- PN工作单元审计见[pn-research-execution-audit.md](pn-research-execution-audit.md)：旧计费仅绑定每tick候选operation，planned process为空，普通路径无逐配方研究/计算消费者。新实现需要明确计费阶段/并行语义，已向用户核对；不能复制旧反复投START材料的缺口。

- 功能优先。独立复审确认PM配方有需求阶段、选择提交回调、动态匹配条件/脚本、检查点/属性效果、进程组件钩子；这些Java调用已迁，CT尚缺。此前将“没有顶层events字段”泛化为“没有运行时配方回调/DSL”的说法已修正，具体源码证据见[PM配方事件复审](pm-recipe-events-audit.md)。

- 研究功能本阶段已实现：公开定义/阶段/公式/冻结注册；双来源资格与真实startCondition；TeamResearchCompletion按个人/直属队伍策略创建等级及UNCLAIMED资格、准确事务补偿；ResearchRewardClaimer按固定选择执行事件与物品片段并恢复；玩家/队伍NBT。外部callback/checkpoint异常保留准确状态后原样传播，显式RETRY_LATER才作为业务暂停。尚未接完整研究队列/手动与研究站推进/逐配方研究计算消费者/服务器存档/领取packet和UI/下载/物品交互冻结，见[研究功能](research-features.md)。

- CommonProxy/ClientProxy用途已修正：主类四个现有生命周期方法仅委托；CommonProxy负责配置、能力、GUI、定义注册及服务器启动/停止。ClientProxy.preInit先调用super，再注册模型事件；模型辅助类不再自行订阅。已对照Cleanroom源码确认ModelRegistryEvent在preInit分发后触发，客户端注册时序有效。

- 本阶段验证：`gradlew.bat spotlessApply build --console=plain`通过626项测试、95 suites，零失败/错误/跳过（新增研究行为测试33项）。本机IDEA MCP对所有本阶段涉及的59个src Java及Tags共60文件逐文件errorsOnly:false，零错误/警告/弱警告、无超时；MCP build_project成功。报告`build/reports/idea/research-and-proxies-final.json`。未启动Minecraft/服务端，实机交互仍未验收。

- 调度器planned所有权已实现：公开PlannedExecution按advance/awaitExit/finished/cancel职责划分，内部factory不暴露任意host提交。TaskScheduler在普通join后先持准确cycle再执行，旧pending在任何新业务前恢复，正常false不故障、不丢ordinary队列；初始取消后等实际退出并有界清理，跨tick只清理。取消未确认或await无退出证明均保留，wholecycle完成加退出证明才开放boundary。tryClose在原lane上先清理，closingRequested保留关闭请求，tick清完也须再确认线程池终止才排卸载。prepare新增beforeDispatch，复用原runner；真实机器factory、组件cycle/登记代、PN消费者和纯prepare扩展仍待接，mode仍拒绝。见[调度所有权](scheduler-planned-ownership.md)。

- 可暂停机器边界已实现：ComponentMap.captureDispatch在无回调时冻结同一图，begin全pre、advance逐normal、finish全post且首错停止，失败/重入/跨线程不重放；原普通tick与process post语义不变。MachineLifecycle.beginScheduled的准确句柄跨暂停持RUNNING，前进/清理分开，全部已观察工作槽quiescent才释放；替换组件不隐藏原义务，正常pending返回false，故障不复活。新增MachineWorkSlots.quiescent事实查询。尚未接真实MachineInstance处理器拦截、跨机器scope、TaskScheduler或服务器，PLANNED_PARALLEL仍拒绝；先清旧pending以防fence/join死锁、清理后关闭lane与PN授权缺口已记录，详见[机器tick边界](machine-tick-boundaries.md)。

- 真实跨宿主阶段协调已接入：TickGroup先验证/捕获全部host，begin后共享callbackProcess防跨host重入，子batch完成仍持lease至全组关闭。PlannedRecipeCoordinator保留真实current Stage与partial，正常拒绝先单阶段原lane补偿再获取后槽；成功预留合批source apply、owner授权前后重验/业务提交、原lane终态确认后release/ack。不可逆COMPLETE不被通知故障回滚；UNKNOWN/仍running保持pending，awaitExit独立证明实际退出；forward期限不续，cleanup续期只恢复确认。runner新增beforeDispatch准确句柄交付，直接派发/时钟故障完整stop/freeze且wrapper不漏退出计数。阶段内部可显式调用；真实TaskScheduler/服务器、纯prepare扩展、预算消费与退休接线仍待完成，见[真实配方协调](planned-recipe-coordinator.md)。

- 工位批次入口已接入：MachineWorkSlots.TickBatch捕获真实slot/process并在pre前持宿主lease，begin顺序运行实际回调、nextRound每进程一个当前Stage、currentStages保留partial。tryFinish等当前轮完全结算，post逐个尝试且不重放，健康终态detach；未知局部事务保留pending，故障进程留槽。宿主与process边界共同拒绝批次期间save/admission/普通tick/转移/取消/提前post；默认RecipeExecutor显式批次，自定义同步executor执行前拒绝批次替换。PN receipt提交后错误要求RESERVED的旧probe缺陷已记入审计。正式coordinator/预算与退休join仍待接，详见[工位批次](work-slot-batches.md)。

- 真实阶段会话已接入：RecipeStageExecutor.Acquisition保留成功/拒绝/异常库存、过滤SUCCESS重复业务、末尾生命周期transition，同步观察准确source/business终态；旧execute/probe共用该入口。RecipeProcess.TickSession/Stage在pre前登记、获取前持lease，校验准确session/host/thread/state/version，零事务同样防重入；prepared取消可discard，0速度每轮仅一次TICK。整round绑定准确ResourceBatch与原token，finished后才ack；普通异常立即post但pending保留，planned确认前不post，恢复不清故障标记。工位批次已接，coordinator/预算消费仍待接，详见[阶段会话](recipe-tick-sessions.md)。

- 文档恢复入口：先读 [INDEX.md](INDEX.md)，再按任务定位章节；根 AGENTS.md 和 README 已链接该入口。索引维护当前检查点与下一步，本文件维护详细状态和证据。
- 业务确认/revision额度已补齐：公开ReversibleTransaction由RequirementTransaction直接扩展；ResourceBatch逐实例commit/terminal/query，成功项不重放、准确REVERSIBLE才重试，UNKNOWN保留pending。ScopedRequirement保存原RequirementPath和冻结Tick，准确终态才关闭一次，拒绝commit重放与terminal/query重入，原故障标记不被确认恢复擦除。checkpoint/selector通过TransactionGroup确认全部子与自有效果，无自身query的失败仍UNKNOWN。StorageContext为apply/终态和独立invalidate保留额度，普通mutation不侵占，pending归还未用apply；token仅增加byte余量。详见[事务恢复](transaction-recovery.md)，阶段handle/session已接，正式coordinator仍待接。
- 跨lane资源批次基础已完成：StorageFence全域try-claim、source单域/owner全域短锁scope和ordinary访问隔离；ResourceBatch沿准确context稳定source分组，全部apply实际退出后owner提交，授权前后重验，整批决定后才complete，失败先业务再逆序source补偿。ResourceReservation.resolution为可选准确证明，内置资源/FE提供真实状态；UNKNOWN不盲重试，成功token不重放，终态全部确认才release。通知在全域锁下冻结并由owner发布，修正reader抢先drain和非法scope污染pending的问题。业务query与revision清理额度已补齐；真实阶段已接会话，正式coordinator仍未接入，invalidate作用域要求见[资源批次](deferred-resource-batches.md)。
- planned 执行屏障基础已完成：PlannedCancellationToken 保留首 reason、准确独立注册与锁外全部通知；PlannedDeadline 支持 nanoTime 负值/绕回。内部 PlannedTaskExecutor 借用 worker/source lanes，保留 PM 稳定 source 映射和有序结果；接受、实际入口、结果发布都重查共享 deadline，停止后 queued 永久惰性、running 结果不确定且迟到返回不能覆盖。Batch 提供独立实际退出证明，中断等待不提前返还所有权。正式 coordinator/source 结算/真实配方尚未接线，PLANNED_PARALLEL 仍拒绝；旧 planned 配方适配缺少真实进程，后续须复用既有阶段并解决跨 operation 延迟 complete，详见[执行屏障](planned-execution.md)与[PM/PN 审计](planned-migration-audit.md)。
- 每 tick 计算账本已接入：NetworkRuntime.begin/end 包住真实 server END 调度，capture epoch 不触发补充；队伍首份成功容量、余额、lease和操作键保留至tick结束。同机器每logical维度一份lease，中心免标准THREAD，保持实际请求顺序。numeric研究供给与普通余额独立；完整向量预检后addTo，过期receipt拒提交但可原代幂等补偿。WorkPermit绑定准确Publication/identity revision/Registration，owner操作重验本批全部Capture；组件入口校验绑定，worker仅读取发布状态。账本仅保存去重键，避免持有旧receipt的发布引用。普通配方/研究/planned自动消费仍待接，不等于共同gate已消费额度；重验性能边界见[预算说明](network-budgets.md)。
- 计算资源注册已接入：NetworkResourceRegistry 保留标准 thread/compute/qubit，NetworkResourceRegistrationEvent 在 post-init 的配方/机器 runtime 解析前注册并冻结。完整 metadata 对照权威表，相等 record 不要求对象身份一致；NetworkRuntime/NetworkPlanner 明确接受冻结表，设备、flat/ppm 及参与者的资源声明均检查，元数据漂移或未注册键使捕获失败并撤销旧许可。单物品供给和研究阶段限额仍随对应执行链迁移，不误套设备/全队总量；旧 lease、双份 numeric 预算、同 tick 重捕获及过期补偿审计见[计算资源](network-resources.md)。
- 网络运行时已接入：MachineNetworkDevice 显式角色组件在未发布装配安装永久 gate，recreated 恢复，ownership 按依赖先load。NetworkRuntime owner捕获、同批规划和证明/registry revision重验后volatile发布；失败/过期/显式revoke不回退旧批次。复制来去的unique ABA、同位置旧卸载、加载失败均不能恢复或撤销错误代。TaskScheduler prepare位于每次MAIN action前与CON捕获前，服务器finally撤销；ordinary并行/join不变。canProcessRecipes保留formation，低层scanner/工位/进程叠加recipeWorkAllowed，失权不退休普通组件且恢复不重START。每tick预算核心与owner凭据已接，研究/普通配方消费和正式planned仍须接，详见[网络运行时](network-runtime.md)。
- 队伍/网络规划核心已接入：OwnerTeamResolver 与直接 FtbOwnerTeamResolver，具体不可变结果保留离线 owner、有效 PLAYER/SERVER 和成员语义。NetworkPlanner.capture 每 owner 一次查询，检查重复设备/参与者、参与者 epoch、权威注册 metadata 与成员互相一致；plan 可在 worker 只读执行。保留中心/数据中心优先级和满库选择、等级状态、通用 DEVICE，中心+合格电脑+同队参与者合计后一次 exact flat/ppm，数量使用 fastutil addTo；所有公开 map/entries 冻结。规划核心已由真实角色组件、服务器整批发布和共同网络门限接入；组件供给/研究阶段限额、预算消费/研究及完整参与者仍待接。详见[网络规划](network-planning.md)。
- PN 持久身份已接入：MachineOwnership 为显式组件，复用 MachineAssembly 内置 codec 和生命周期；FRESH 由真实放置者创建 machine/owner UUID，RESTORED 保留旧身份，FakePlayer 不授 owner。MachineIdentityRegistry 绑定服务器会话与准确 MachineInstance，World 引用 + pos 定位，不含类型；同位置替换撤旧句柄，旧卸载不删新代，重复 UUID 全部失去唯一性且剩一个可恢复。所有变更/枚举限定 owner 线程，关闭会话永久撤销；身份不保存 team/epoch/lease/ready，也不授权工作。当前队伍、中心与共同网络门限已接；预算、研究与正式提交许可仍待接，详见[身份说明](machine-identity.md)及[PN 审计](pn-identity-migration-audit.md)。
- 已完成：工程标识、Java 25 模板、需求基线；固定 AE2S `v1.1.0:dev` 与 HEI `4.35.1`；移除模板示例 Mixin；开发包和生产重混淆构建。
- 独立资源后端已完成：ResourceHatch 返回 ResourceStorage，槽位扩展由 SlottedResourceStorage 表达；SlottedResourceBuffer 独立持有 AEKey/long 余额、可用量、输入数量预留及输出容量预留。MEStorage、GenericInternalInventory 与 GUI 均为共享同一 context 的适配层，不再依赖 GenericStackInv 持有核心状态。外部仓室仍通过公开接口扩展，不依赖内置 TileEntity。FE 独立 long 存储已用同一无 AEKey 字段的预留生命周期参与并发批结算。
- P1 已接入：资源/能源各输入、输出、混合三方向十阶，共 60 个方块及物品注册；方块实体保存和能力暴露、挖掘保留内容、Java 容器和直接继承 AEBaseGui 的资源/能源界面。十阶默认值来自 PM ItemHatchConfig/ItemIOHatchConfig、FluidHatchConfig 与 EnergyHatchConfig，均可配置。资源输入/输出独立滚动，最多 5 行并随分辨率压缩，隐藏槽禁用且索引保持；能源 GUI 为 176×214，使用原 16×66 纵向条，支持速率/自动标志、Enter 提交和完整 long tooltip。实际 GUI/游戏交互未运行验证。
- 能源职责已接入：EnergyOutput 及公开发现能力、EnergyHatch 双职责、ForgeEnergyPort 三方向，每次操作限额同时约束机器与 Forge，并随设置动态更新；模式/等级/限额/自动标志写入 NBT。能源重载以当前配置容量为准并裁剪保存量，资源仓仍保留保存容量。PM 限额并非累计 tick 预算，自动标志也尚未发现邻居 tick 传输调用链；本项目保留设置/保存，不宣称邻居自动传输已实现。
- 美术已复制：PM item_hatch 与 energy_hatch 十阶三方向原模型 60 份、方块 PNG 144 张、CTM/Bloom 元数据 30 份（其中 6 份还带动画），另有 gui_energy_hatch 的 22 张 PNG，保留 credit 与 bloom 元素。原仓室走标准 Forge 模型与这些元数据，外部 CTM/BLOOM 层环境的实际效果未验证；机器自定义Gecko/Bloom管线已由D3 B+C+D接通并完成本轮静态/纯行为验证，真实GL/Bloom视觉仍缺实机证据。
- 本地化已接入：GuiText 实现 AE2S LocalizationEnum，客户端使用 getLocal，容器标题使用 text 组件；禁止 GUI 拼键和裸翻译键调用。最终本机 IDEA MCP 逐文件检查零错误、警告、弱警告，MCP 构建及 Gradle 完整构建均通过，证据见下。
- P2 已迁移组件/需求基础：软依赖拓扑、组件多系统、Pre/Normal/Post 调度与 tick 事件适配；配方按需求职责分组、外部类型绑定及 start/tick/end 整阶段协调结算。RequirementTransaction 上交全部资源/FE 预留，业务 commit 仍可补偿，全部成功才 complete；获取/应用/业务异常完整逆序清理，完成/通知故障不再回滚终态令牌。
- 固定需求已接入：MachineHatches 保存独占执行边界安装的公开仓室绑定；RecipeRequirements 的 ResourceRequirement/EnergyRequirement 经公开配方池执行 start/tick/end，支持多 AEKey 类型、各阶段固定 IO、来源别名去重、单次 FE 限额及显式 voidExcessOutputs。数量定义为单次执行量，执行时使用进程有效并行数并按 PM 的 long 饱和规则缩放。资源需求已接概率/随机产物及模糊动态输入，选择器与需求 overlay 已接入，FE 保留原独立数量语义。原因由 RecipeText 本地化枚举提供。
- 属性与单进程循环已接入：MachineAttributes 将根层/进程 overlay 合为一个实际类，以属性 ID 寻址；AttributeModifier 保留外部运算接口，NumericAttributeModifier 提供 PM 三种运算，支持本地遮盖、实时继承和局部状态快照。RecipeProcess.tick 保留 START 一次成功、完成前后检查、成功 TICK 才推进和 END 阻塞只重试 END；double 绝对进度及 long 成功刻数随资源同阶段可补偿提交。Tick 上下文在获取前冻结，组件 pre/tick/body/post 使用同一 dispatch。此循环已接入多工位宿主、扫描 admission 与取消/失败清理，真实 planned 调度仍待迁移。
- 属性需求已接入：START 添加自己的 modifier，使后续获取看到效果，失败只撤销本需求成功添加的 modifier；END 在全部业务 commit 成功后的 complete 局部清理，避免输出提前失去倍率，也避免整层快照抹去其他需求的业务修改。有限 base/amount/fallback 与每次运算结果严格校验；父属性在多个进程并行执行期间必须保持稳定，读取不写缓存。PM 的 ENERGY_EFFICIENCY 目前只声明，没有可迁移的内置能耗公式，未自造玩法计算。
- 概率与加权输出已接入：ResourceChance 的百分比与可选属性乘数决定资源执行次数，保留 PM 的整倍数加二项抽样、正 long 饱和量及固定数量保守检查。进程固定 ProbabilityTuning，成功刻索引用于 TICK 盐；默认仍为 PM 的 Poisson/固定 Gaussian 表近似，可选择小 n 精确 Bernoulli。临时预检占用释放后才保留真实用量，允许多个零概率检查共享；输出按真实选中 AEKey 与固定输出一起预留，拒绝不会留下部分产物。加权整数抽签按 entry 无放回，全部候选必选时批量缩放；普通随机池仍按执行次数循环，其异步预算尚待 planned 集成。
- 检查点已接入：CheckpointRequirement 可包装任意需求，在 scaled/unscaled 冻结时间线上跨阈值触发完整子 START/TICK/END；time=0 在父 START 执行一次，子 TICK 使用零宽上下文。子事务汇总所有令牌上交外层，拒绝立即停止后续子阶段，业务和资源共同补偿，complete 不能先于其他父需求 commit；临时上下文涵盖子 TICK 获取和全部业务回调，结束或抛错后恢复。进程状态及子选择/锁已接入严格 NBT；工位整组恢复及宿主生命周期边界已接入；实际 TileEntity/结构匹配与调度集成仍待迁移。
- 模糊动态输入与逻辑解析锁已接入：公开 ResourceMatcher/NamedResourceMatcher 直接绑定稳定行为，FuzzyInputGroup 按声明顺序选择，DynamicInputGroup 将所有匹配 key 规范排序后截断；类型、资源 ID 与完整 NBT 参与排序，扩展可提供稳定全序。解析先扣固定及前组保守需求，成功获取后才安装 ResourceInputLocks，失败只撤本次新增选择；零概率也预检并保持身份。完整 RequirementPath 捕获所有返回事务回调，复用子定义不会共享包装器状态。逻辑锁已通过进程 codec 保存恢复；动态全扫描/排序/NBT 成本仍待 planned 预算。
- 选择器已接入：按顺序选第一个 START 成功候选，拒绝候选立即补偿业务和令牌；provisional 选择可供检查点后续子阶段读取，外层失败会撤销，包括 disabled 状态。公开 SelectiveModifier/Context/Descriptor 保留外部扩展，追踪自身进程属性修改，部分异常局部补偿；END 失败保留已生效属性，全部业务成功才清理。终态完成链聚合外部 complete 故障并继续其他回调、令牌及通知，不回滚或重放终态。
- 需求 overlay 已接入：RecipeOverlayApplier/Type 绑定不可变的外部 payload 转换，ResourceRequirementPatch 覆盖四种 IO 和余量策略，EnergyRequirementPatch 覆盖刻输入/输出和余量策略；null 继承、空列表清空、0 为有效值，其余字段保留。RecipeOverlays 按完整路径及 writer 层 ID 保存，写时计算缓存，替换保留原顺序；局部撤层后重算剩余层，清空要求没有未完成句柄。RecipeRequirement 的有效视图保留 canonical definition，获取前统一解析一次，嵌套同样生效，已获取资源事务不重算。显式 pipeline 按声明/重复顺序应用，失败撤自身修改；选择器受追踪 overlay 在 START 失败和 END complete 清理，END 阻塞保留。层及所有权已接入严格进程 codec，外部 applier 必须纯且支持剩余层重组。
- 旧固定资源流程已改为内部 ResourceTransferPlan/Run 迁移材料，不再定义公开 MachineRecipe 或从公开池选择配方。本轮已改用独立 ResourceStorage，保留 4 项守恒/检查点/别名测试；预留、补偿和并发另有专门行为用例，不能用此固定流程代替完整需求处理器。未接入机器且无调用方的固定资源 ResourceTransferNbt 已移除；正式进程/组件持久化采用 RecipeProcessNbt；整组宿主发布使用 MachineWorkSlotsNbt；已接宿主卸载/新实例恢复边界，真实世界恢复仍待集成。
- 严格进程持久化已接入并验证：RecipeProcessNbt 固定 canonical recipe/revision/graph，保存 seed/tuning、double progress、long successfulTicks、started 与完整结果、本地属性、有序 overlay 层、解析锁、选择器自有效果，以及组件实际装配/依赖和未安装 dependent 的 pending 约束。exact NBT 类型、未知/重复/坏引用全部拒绝；fresh process 先创建所有组件再按依赖恢复，最后跨组件及宿主校验成功才返回。selector 只绑定现有效果，不重跑 START/modifier。open transaction、pending Change 和抛错 tick 拒绝保存。外部 overlay 历史必须提供 validator；嵌套正阈值 checkpoint 仅推断可证明关系，不声称恢复未保存的历史触发区间。
- 多工位宿主及整组恢复已接入并验证：MachineWorkSlots 保留有序定义、隐式 main 与 group 白名单，通过受检查 admission 拒绝 foreign owner、重复/跨 host process 和不匹配组。MAX_CONCURRENT_PROCESSES 只限制新加入；降低上限不驱逐已运行或保存的进程。单一同步 RecipeExecutor 每槽每刻执行一次；Blocked 保留，正常终态释放并保留结构化结果，已保存终态不重跑 executor；抛错 host 禁止重跑与保存。detach 只移交独占进程，不执行 END、不退历史消耗，不冒充取消。MachineWorkSlotsNbt 先完整校验 layout/revision/结果与各进程再替换整组和 attachment，失败保留旧工位；ProcessResultNbt 共用严格结果格式。isCore/restartPolicy 是保留元数据，旧 RESCAN 倒计时本就未接线。
- 扫描 admission 已接入并验证：RecipeCatalog 冻结配方池声明顺序、canonical 身份和工位 group 范围，外部索引使用同一完整 scope 并区分 null/empty/交集。RecipeScanner 排除运行 recipe ID，选择首个空兼容槽，每次最多发布一个 NEW 进程；候选/probe 限额可续查，默认下降穷举，完整 probe 明确单调时才二分，long 防边界溢出且 best 发布前重验。factory、seed/tuning 与 owner/lifecycle 受校验，扫描故障后拒绝继续。
- 扫描事务与局部准备已接入：RecipeStageExecutor.probeStart 共享正式 acquire，成功/拒绝/异常都撤回全部业务和资源/FE token，不提交或推进生命周期。RecipeScanPreparation/RecipeScanProbes 按顺序准备、逆序撤回等价首刻局部状态，实际组件 callback 只执行一次；外部不可逆/世界副作用不能自动投影。setResolvedBase 屏蔽已计入的父 modifier、保留本地 modifier，属性快照及 Version2 NBT 严格记录 InheritModifiers。
- 固定 IO 预筛已接入并验证：FixedIoScanConstraint 对 flat 内置资源/能源、无动态包装/随机量/回调的候选读取有效 overlay，复用 probeStage 的整阶段预留和完整回滚。TICK/END 分别检查当前量与容量，不 commit、不推进；零时长跳 TICK，void 使用真实系统语义。跨阶段输入可能释放同 context 输出空间时跳过受影响阶段，资源跨 AEKeyType 共槽也识别，默认混合仓两侧独立时正常检查。默认 scanner 三参构造安装该约束，显式构造由调用方配置；各独立阶段通过不等于联合首 tick 保证。
- 内置资源索引已接入并验证：ResourceRecipeIndex 使用 AEKey 倒排，Footprint 明确声明完整 factory/preparation/overlay/调参范围内的必需 START 输入下界。forFixedInputs 从受支持的真实内置输入提取，仍需显式 stableInputs 承诺；未知/动态/未声明/纯能源配方保守保留。按 context/key 取 alias 最大量，跨 context 及重复声明键的数量聚合饱和为必要下界；匹配全部声明键，保持 canonical scope 和目录顺序。不 reserve、不重建资源类型系统。
- 扫描内部工作预算仍待迁移：目录、索引、factory/constraint、动态排序/NBT、随机逐次抽样及嵌套需求成本尚未接完整工作/deadline 预算。独立当前阶段预筛不能证明后续资源可行；动态完整生命周期的等价投影和真实 planned 仍未完成。
- 显式取消与失败清理已接入并验证：RecipeProcess.cancel 进入 CANCELLED，业务 Failure 进入 FAILED，保留 committed started/progress/ticks 与结构化 Failure 原因，不执行 END、不退历史 IO。按根需求执行逆序调用 cancel，再对预先捕获的组件按依赖逆序调用 ProcessAbortListener；回调故障继续其余参与者并聚合，poison 禁止执行与保存。host.cancel 协调结果与挂接，cancelAll 逆槽尝试全部工作；故障宿主能清其他稳定进程但不能复活，失败进程留槽诊断。普通区块卸载/保存不自动取消；现已接结构失效暂停与控制器破坏取消的宿主边界。
- 精确内置归属已补齐：RequirementAttributeState 跟踪完整路径/属性及实际安装的 Renamed modifier 对象；START rollback、END 与 abort 只删除准确自有对象，foreign 同 ID 碰撞不 claim，替换违约保留 foreign 并抛错。END removeAtEnd=true 清本路径历史安装目标，false 保留；abort 清所有 owned。修复私有包装导致默认 codec 无法保存活动内置属性的问题；localModifier 只读本层，避免归属检查复制整份属性图。Selector 只向选中未完成 child 传播取消；组件清理逆 selection、overlay 后 modifier 各族逆序，逻辑锁清空，其他写入方效果保留。
- 取消持久化与执行边界已验证：进程 NBT Version2 保存归属/清理回执，恢复绑定已有对象并检查已记录效果缺席，不重放 START/modifier/abort；FAILED/CANCELLED 不留活动内置归属，非 abort 状态不能带回执。回执不证明任意外部历史副作用，外部 validator 仍必需。任何抛错 tick 或清理故障后，同一进程拒绝再次 tick，即使资源已补偿或已经终态；正常 Blocked 仍可重试。每层 overlay 写时核验直接子项的 canonical identity/顺序不变，防止 selector 重排后取消错误 child。
- 机器类型、附宿主装配/恢复、控制器运行时及实际Block/Item/TileEntity/Forge调用已接入；完整24向、结构并发刷新、放置者和独立显示/默认模型已有实现，见[控制器集成](controller-integration.md)。自动扫描及全局空组语义、默认/自定义 Java GUI 和方向工具已接入；正式 planned、严格结构 JSON 与注册、完整预览/渲染、JEI、研究与计算、CraftTweaker 仍待迁移。
- 暂缓：Applied-Flux 兼容；后续仍使用带 v 前缀的 `v1.0.0:dev` 坐标，当前不拉取该依赖。
- 必须继续迁移：研究/队伍、并行调度、结构/投影/渲染及其他未被明确取消的 PM/PN 功能效果。实现策略仍需按源码审查；正式机器与玩法数值不属于待开发内容。

- 机器生命周期边界已接入并验证：MachineLifecycleHost/ControllerLifecycleHost 提供宿主身份与服务端线程约束，MachineLifecycle 一次挂接到实例。组件依赖顺序后接全局注册顺序，统一捕获参与者；保留 FRESH/RESTORED。未成型仅停扫描/工位，普通卸载保留进程可由新实例恢复，破坏先闭门再 broken/cancelAll/unloaded，不 END/退历史 IO。加载失败自动对同一捕获参与者发 LOAD_FAILED 清理，异常全部聚合且机器不再执行/保存。
- 生命周期并发与故障边界：共享 VarHandle gate 拒执行/生命周期重叠和重入，生命周期先要求服务端线程与无活动 acquisition；faulted但quiescent进程仍允许外部卸载清理。损坏组件图的异常清理保留最后有效组件快照并补充无排序装配/当前全局监听，原错误仍抛出。注册表 synchronized 去重和精确订阅取消修复旧 check-add 竞态。工位 codec 检查机器保存边界但不持有跨序列化锁；普通真实join与结构发布已接，控制器保存/自退出和PN权限仍待实际调用。详见 [机器生命周期](machine-lifecycle.md)。

- 结构定义与匹配已接入：复用AE2 BlockOrientation的24向，缓存整数StructureTransform；MachineStructure保留外部形状职责，模板/切片按PM顺序匹配，独立结果树保留每次occurrence计数与覆盖位置。固定controller排除、相对validator旋转、零片children锚点在规划/匹配/收集中统一，未加载实际试探不能当普通切片不匹配。
- 结构捕获层已接入：StructureQuery显式读/拷贝/等价契约，ReadPlan冻结并去重潜在area与query-position；WorldStructureSource只在主线程读取且不强加载。Snapshot区分未加载/缺失/捕获失败，未用潜在分支不自动否决，使用失败事实则抛错，Error直接中断；NBT捕获与交付均深拷贝。evaluate独立记录实际读取证明，包含失败slice probe/验证器；事实不等价则重捕获全计划并按当前结果匹配，时间改变而条件仍真也可正常发布，旧访问错误可由新短路分支跳过。
- 结构发布及公开仓室重建已接入：StructureRefresh服务端prepare、脱离宿主的worker Request.evaluate、服务端publish/fail；latest request和稳定配置代对象拒旧成功/失配/失败与ABA。MachineLifecycle.refreshStructure在同一TRANSITION gate内复核及一起安装匹配树/仓室，再通知真正formed变化；同朝向重新发现也替换绑定。真正当前失配才清绑定，失稳候选返回false保留等待重试；最后事实复核的必要读取失败仍抛错，不能隐成无限重试。当前失败故障机器，已失权异常只报告，不故障替代配置；入口拒重入，卸载实例不能重新发布。
- 实际世界适配：ControllerLifecycleHost固定World，活controller检查World/位置/invalid/已加载/同TE身份，清理仍可在TE移除后执行。HatchCapabilities专用事实和发现共用公开接口，resource/FE输入/FE输出独立收集，复核provider及能力身份和有效性，不要求内置TE继承；Request与协调器暴露捕获诊断。尚待实际控制器及PN owner变化调用、调度join/失稳重试、工作预算、严格JSON与预览/渲染，真实World/TE/Forge未运行验证。详见[结构说明](structures.md)及[源码审计](structure-migration-audit.md)。

- 普通真实调度已接入：TaskScheduler复用PM并查集/固定线程池/single lanes和有序key hash分配lane，组内按登记顺序且首错停止；无key任务真实并行。私有FutureTask不cancel，所有accepted动作在异常/提交拒绝/中断时仍先join，中断末尾恢复并抛错；tick故障永久拒新执行/提交，注销和close可清理，关闭失败保留资源而不重启。MAIN登记代和执行对象identity分别防旧候选复活/同tick二跑，MAIN后采集当前CON元数据，不阻止正常放置/破坏其他控制器。
- 机器和服务器普通接线已接入：MachineInstance实现ScheduledTask，MachineScheduling选择模式并保持默认CONCURRENT，公开资源/能源storageIdentity形成真实共享affinity；未成型仍运行普通组件，卸载/破坏/故障不调度。FMLServerAboutToStart创建确切server会话，ServerTick.END推进并join，FMLServerStopped关闭；普通workers/lanes沿用PM配置默认。没有注册正式机器。PLANNED当前明确拒绝，没有降级；两join、PN权限预算、补偿、性能统计/后端与实际控制器仍须后续完成。详见[调度说明](scheduling.md)与[控制器审查](machine-controller-migration-audit.md)。

## 验证记录

- 2026-11-07（scheduler planned 所有权）：`gradlew.bat spotlessApply build --console=plain` 成功，593 tests / 91 suites，failure/error/skipped 全为 0。新增 6 项真实资源/完整cycle调度测试及 2 项 prepare 句柄行为测试，覆盖未完成source实际退出、UNKNOWN关闭重试、取消失败禁止继续advance、owner中断后真实退款和关闭请求不会被tick恢复遗忘。IDEA 本机 MCP 对 336 个 src Java 加 Tags 共 337 文件逐个 `get_file_problems(errorsOnly:false)`，最终文件集合无遗漏/重复、零错误/警告/弱警告且无超时；MCP `build_project` 成功，problems 为空。报告 `build/reports/idea/scheduler-planned-ownership-final.json`。原 23 份修改的内容及diff与阶段基线一致，保持未暂存；本阶段本地提交，不推送。未操作桌面IDE或启动游戏/服务端。


- 2026-11-07（机器 tick 边界）：`gradlew.bat spotlessApply build --console=plain` 成功，585 tests / 90 suites，failure/error/skipped 全为 0。新增 4 项组件游标与 7 项持续生命周期行为测试，包含已观察 replacement 被再次移除后不能提前释放 gate 的回归。IDEA 本机 MCP 对 334 个 src Java 加 Tags 共 335 文件逐个 `get_file_problems(errorsOnly:false)`；最终文件集合无遗漏/重复、零错误/警告/弱警告且无超时，最终修改两文件重新检查。MCP `build_project` 成功且 problems 为空。报告 `build/reports/idea/machine-tick-boundaries-final.json`。未操作桌面 IDE，未启动游戏/服务端/Bootstrap/FML。原 23 份文件逐字内容和 diff 与阶段基线一致，继续未暂存；本阶段本地提交，不推送。


- 2026-11-07（真实多宿主阶段协调）：`gradlew.bat spotlessApply build --console=plain`通过574项测试（88 suites，无失败/错误/跳过）。新增TickGroup 9项、runner异常边界4项、真实协调器11项行为测试，覆盖整组capture原子性/跨host作用域/统一释放、派发前句柄与直接/clock异常实际退出、真实FE START/TICK/END与0speed、拒绝先退hold、整批逆补偿、partial/pre故障、UNKNOWN恢复及过期cleanup期限、inflight取消、通知异常不重放。IDEA MCP对332个src Java加Tags共333文件逐个errorsOnly:false，零错误/警告/弱警告，无超时；MCP build_project成功。报告`build/reports/idea/planned-recipe-coordinator-final.json`。原23份修改逐diff核对一致并保持未暂存，未启动游戏/服务端。
- 当前验证边界：协调器可显式执行真实多宿主阶段与source lane结算；TaskScheduler/服务器调用、独立纯prepare扩展/内部工作预算、PN实际budget receipt及取消/退休接线仍未完成，PLANNED_PARALLEL尚未开放。

- 2026-11-07（工位阶段批次）：`gradlew.bat spotlessApply build --console=plain` 通过550项测试（85 suites，零失败/错误/跳过）。新增10项真实工位批次行为测试：共享FE的START/TICK/END轮次、Blocked/Failure不停止其他槽、prepared取消、容量下降、捕获身份/线程边界、后续pre故障、post聚合、UNKNOWN source/business确认、部分round创建、自定义executor保留，以及raw acquisition/pre/post/需求回调跨进程重入拒绝。修复post拒绝入口后误标已执行的问题。IDEA MCP对328个src Java与Tags共329文件逐个errorsOnly:false检查，零错误/警告/弱警告，无超时；MCP build_project成功。证据`build/reports/idea/work-slot-batches-final.json`。全部检查仅用本机MCP，未运行游戏/服务端；原23份未暂存修改分离保留。
- 本阶段边界：仅完成真实工位批次入口与宿主作用域；多宿主整体捕获/回调作用域、正式planned coordinator、网络预算消费及退休实际join仍须接入。

- 2026-11-07（真实阶段会话）：`gradlew.bat spotlessApply build --console=plain` 通过 540 项测试（84 suites，零失败/错误/跳过）。新增组件会话、acquisition和真实进程会话行为测试，覆盖同round共享源补偿、原冻结Tick/START效果、0速度/0时长、零事务重入、旧句柄与跨线程拒绝、prepared丢弃、同步/延迟post、source/business未知确认和终态通知故障。IDEA MCP 对 327 个 src Java + Tags 共 328 文件逐个 `errorsOnly:false`，零错误/警告/弱警告且无超时，MCP build_project成功。报告 `build/reports/idea/recipe-sessions-final.json`；未运行游戏/服务端。原23份未暂存修改分离保留；重构Executor中原清理代码的展开格式随职责迁移到accumulate/rethrow，提交版本与保留工作副本仅在这些原格式部分有空白差异。
- 本阶段不宣称正式planned已完成：工位批次入口、coordinator、网络许可/预算消费、取消/退休join仍是下一阶段工作。

- 2026-11-07（事务确认与版本额度阶段）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，513项测试（81 suites）无失败/错误/跳过。新增18项行为测试：6项真实资源/FE版本额度，6项业务与Scoped恢复，6项真实checkpoint/selector聚合恢复；覆盖普通修改不能侵占apply/终态/失效额度、未知/after-mutation/query失败、准确确认不重放、冻结Tick/路径、terminal/query重入、父子确认和其他writer效果保留。没有反射注入、游戏/Bootstrap/FML初始化或常量/getter/hash专项测试。
- 2026-11-07（事务恢复 IDEA 证据）：最终全程通过本机MCP逐文件 `get_file_problems(errorsOnly:false)` 检查324个src Java和Tags共325文件，零错误/警告/弱警告且无超时；MCP `build_project` 成功、`problems:[]`。报告 `build/reports/idea/transaction-recovery-final.json`。原23份修改保留，RequirementTransaction仅本轮API契约改动暂存，原有格式修改继续未暂存。
- 2026-11-07（恢复边界审计）：修复Scoped失败后无条件关闭、同方向terminal重入，以及复合wrapper丢失准确子query的问题。selector自有cleanup缺少公开准确query时仍UNKNOWN，不能凭child完成掩盖自身失败；确认后原persistenceFailure不清除。正式acquired-stage handle、stage version、tick session、工位批次及planned coordinator/预算接线仍待完成。

- 2026-11-07（跨lane资源批次阶段）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，495 项测试（78 suites）零失败/错误/跳过。新增18项行为测试：10项fence和8项批次结算，涵盖真实并行source、资源/FE的读写和保存隔离、取消后实际退出、部分apply及业务失败的准确补偿、授权撤销、UNKNOWN与已确认终态、拒绝持锁/嵌套调用后恢复、全部通知异常和确定性reader抢跑。未增加游戏/Bootstrap/FML初始化或getter/hash专项测试，测试计数器也未使用Atomic包装。
- 2026-11-07（跨lane资源批次 IDEA 证据）：最终通过已启用的本机MCP逐个 `get_file_problems(errorsOnly:false)` 检查319个src Java和Tags共320文件，零错误、警告、弱警告且无超时；MCP `build_project` 成功、`problems:[]`。报告 `build/reports/idea/deferred-resource-batches-final.json`。原23份改动保留，HatchInventoryPort只暂存本阶段lockAll调用，原Javadoc格式修改继续未暂存。
- 2026-11-07（跨lane结算审计边界）：ResourceBatch先决定不可逆完成再调用complete；terminal抛错后沿准确token的resolution确认，UNKNOWN不重试。业务Runnable尚无query，失败保留pending而不假关闭；真实RecipeProcess的阶段handle/tick session/工位批次驱动和ScopedRequirement确认式关闭仍待接。原revision算术未保证终态清理额度的问题已记录，须在正式planned接线前解决；owner失效须进入准确fence scope，不能在scope外等待自己。

- 2026-11-07（planned 执行屏障阶段）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，477 项测试（76 suites）零失败/错误/跳过。新增 10 项行为测试覆盖取消注册/注销竞态、锁外通知与异常汇总、真实 prepare 并行及有序结果、超时迟到/时钟绕回、排队惰性、同 source 跨批查询补偿串行、提交拒绝、中断后实际退出，以及实际入口和结果发布重查 deadline。没有 getter/常量/hash 专项测试或 Minecraft/Bootstrap/FML 初始化。
- 2026-11-07（planned 执行屏障 IDEA 证据）：最终复查直接通过已启用的本机 MCP，逐文件 `get_file_problems(errorsOnly:false)` 覆盖 315 个 src Java 与 Tags 共 316 文件，零错误、警告、弱警告且无超时；MCP `build_project` 返回 `isSuccess:true`、`problems:[]`。报告 `build/reports/idea/planned-execution-final.json`。原 23 份格式/注解 diff 逐字保持不变。
- 2026-11-07（planned 原实现审计）：确认旧 PM 工位的 process 始终为空、PN prepare/commit 仅 operation 序号和 numeric receipt，不能当成真实配方迁移。旧 runner 结果终态不证明动作退出；coordinator 直接 throw 清理、discovery rollback pending、source 短提取与确认重试问题已记录。sourceRevision 在完整 ledger 链确有检查，不误报。正式 coordinator、source 结算、真实 RecipeProcess 与预算消费仍未完成，下一步须解决既有事务锁归属和跨 operation 延迟 complete，不能 source 投料后再次调用 tick 双重消费。

- 2026-11-07（网络预算阶段）：复用PN每机器每tick lease、完整numeric向量预留、两份numeric与原book补偿的语义，分离server tick与capture epoch。修复旧句柄仅靠tick标签仍可提交的问题；独立复查修正只验请求机器proof而漏掉依赖中心的缺口。新增8项行为测试，并在复制存档集成测试验证实际组件凭据失效/恢复；没有getter/常量/hash专项测试。普通配方、研究、完整参与者和正式planned消费链仍未完成。
- 2026-11-07（网络预算验证）：最终 `gradlew.bat spotlessApply build --console=plain` 成功；74 suites、467项测试零失败/错误/跳过。本机IDEA MCP逐文件检查310个src Java及Tags共311文件，全部 `errorsOnly:false`，零错误/警告/弱警告且无超时；MCP build_project成功且problems为空。报告 `build/reports/idea/network-budgets-final.json`。原23份修改保留未暂存，未操作桌面或初始化/启动Minecraft。

- 2026-11-07（计算资源注册阶段）：迁入 PN 的权威注册/封闭语义，修正旧注册复制对象却要求 research 声明同一实例、computer calculator 仅校验 logicalConcurrency 等边界。新增 1 项运行时组合回归覆盖跨 capture 供给 metadata 漂移、未注册类型、仅修饰器/参与者出现的键、失败撤权后恢复，以及合法设备总量超过 per-item 上限。原规划和机器组件测试显式使用独立冻结表；未添加 getter/常量/hash 专用测试。
- 2026-11-07（计算资源注册验证）：`gradlew.bat spotlessApply build --console=plain` 成功；72 suites、459 项测试全部通过，无失败/错误/跳过。本机 IDEA MCP 对 307 个 src Java 和 Tags 共 308 文件逐个 `get_file_problems(errorsOnly:false)`，最终零错误/警告/弱警告且无超时；MCP build_project 成功且 problems 为空。证据 `build/reports/idea/network-resources-final.json`。未操作桌面或启动 Minecraft/Bootstrap/FML 初始化。原 23 份格式/注解修改继续保留未暂存。

- 2026-11-07（网络运行时）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，458 项逻辑测试全部通过，无失败、错误或跳过。新增 12 项覆盖身份修订防ABA、MAIN/CON prepare顺序及故障、整批失效/证明过期/跨线程约束，以及真实assembly/FE/scanner/工位/进程的暂停恢复、保存复制和部分load失败新代隔离。低层原formation契约保持，原retirement回归用例继续通过；未初始化游戏或使用反射。
- 2026-11-07（网络运行时）：本机 IDEA MCP 对 304 个 src Java 和 Tags 共 305 文件逐个 `errorsOnly:false`，最终零错误、警告、弱警告及超时；MCP `build_project` 成功且 `problems:[]`。报告 [network-runtime-final.json](../build/reports/idea/network-runtime-final.json)。新runtime句柄使用static类与显式所属runtime；测试清理不再引入常值参数。未操作桌面或启动客户端/服务端。
- 2026-11-07（网络运行时审计）：PN旧START发布在PM END调度前，未覆盖所有普通配方；新共同条件包括直接scanner/工位/进程阶段，既有事务完整结束后再暂停。MAIN回调之间重新捕获以反映外部变化，网络计划当前在owner同步完成；尚无性能压测或正式planned证据。FTB依赖版本已在Mod声明与开发依赖一致配置。预算必须按游戏tick单独结算，不能按捕获epoch重充。

- 2026-11-07（队伍/网络规划）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，446 项逻辑测试全部通过，无失败、错误或跳过。新增 13 项覆盖成员换队快照、选择/满库/等级/角色、汇总与修饰顺序、每 owner 一次查询/真实 worker、重复/迟到输入、矛盾成员、故障传播、exact 边界和 map entry 不可变。删除两项仅测参数/getter 的初稿，不增加游戏初始化或反射。
- 2026-11-07（队伍/网络规划）：本机 IDEA MCP 对 299 个 src Java 和 Tags 共 300 文件逐个 `errorsOnly:false`，最终零错误、警告、弱警告及超时；MCP `build_project` 成功且 `problems:[]`。报告 [network-planning-final.json](../build/reports/idea/network-planning-final.json)。全程不操作桌面、不启动游戏；FTB 的真实 Universe 生命周期尚未运行验证。
- 2026-11-07（队伍/网络规划审计）：FTB 使用旧 Curse 文件坐标；将 repositories 提前到 MDG 首次解析前，并对 Curse group 限定两 Curse 仓库，解决插件仓库抢先查询及已使用仓库不能改过滤器的问题。保留 PN 数据中心已存研究优先和被动电脑贡献；修复 accepted owner 分支延迟去重、重复贡献二次构建及只读 entry 穿透。DATA_CENTER 等级 0 的旧声明/运行实现矛盾统一按声明允许，仍需要活动中心；不新增无中心工作语义。

- 2026-11-07（PN 持久身份）：`gradlew.bat spotlessApply build --console=plain` 成功，433 项逻辑测试全部通过，无失败、错误或跳过。新增 14 项覆盖多副本冲突及恢复、同位置不同类型替换、迟到卸载不删新代、引用身份/线程/会话边界、严格 NBT，以及真实 assembly/lifecycle 搬运与部分加载失败清理。没有游戏初始化、反射、哈希或 getter 专用测试。
- 2026-11-07（PN 持久身份）：本机 IDEA MCP 对 283 个 src Java 和生成 Tags 共 284 文件逐个 `errorsOnly:false`，清理诊断并复查后最终零错误、警告、弱警告及超时；MCP `build_project` 返回 `isSuccess:true`、`problems:[]`。报告 [machine-identity-final.json](../build/reports/idea/machine-identity-final.json)。registry 借用句柄更新使用局部 resource 标注并说明不能关闭的原因，测试夹具明确关闭。只使用 MCP，未操作桌面或启动游戏。
- 2026-11-07（PN 源码复核）：保留 UUID/owner 持久化、所有重复 UUID 拒绝及加载顺序；修正按位置无条件卸载、位置键包含类型和 runtime 可变身份问题。旧 pending/planned/station 清理、planner 延迟去重、快照异常绕过撤权与 world 清理聚合仍须随下阶段接线修正。FTBLib 持久玩家支持离线 owner、PLAYER/SERVER 和无队长服务器队伍；尚未加入 FTB 依赖或把身份唯一性冒充许可，详见[PN 审计](pn-identity-migration-audit.md)。

- 2026-11-07（自动配方/机器界面/工具）：RecipeScanning 显式组件声明复用旧工位与事件驱动处理；工位先创建、scanner 恢复时重建，runBefore 保证同 tick 扫描后处理，恢复不重跑 START。RecipeRegistry 完整构造池和共享 catalog 后单次 volatile 发布。空 groups 在 catalog/index/扫描/直接 admission/restore 一致表示全局，包含无组配方，混合显式/wildcard 工位按各自规则接收。详见[配方](recipes.md)。
- 2026-11-07（GUI/方向工具）：默认 GuiMachine/ContainerMachine 直接继承 AE2 基类，公开两侧 Java factory 注册；自定义容器必须绑定实际 TE，客户端匹配类型。owner FIFO join 后重验窗口和 TE，只同步可见最多七行不可变快照，保留进度、阻塞/失败原因和真实背包；修复 AE2 Scrollbar 直接调用缺命中检查吞掉背包左键的问题。PM 临时库存/固定 Idle/空扩展页不作为真实机器功能。方向工具保留原两模式、24 向及 DOWN top=SOUTH、采掘/武器/附魔/耐久、十项配置、模型和成就，手持时控制器让出右键。详见[机器 GUI](machine-gui.md)、[方向工具](orientation-tool.md)。
- 2026-11-07（AEKey 数量表）：存储三表、快照、配方合并/输入解析与索引改用 AEKey2LongMap，增减 addTo；快照总量复制后仅遍历实际预留量扣减，避免逐总量 key 查预留表。保留 Linked 顺序、溢出前置预检、零条目删除、跨来源饱和和 alias 最大值语义；快照 UnmodifiableMap 拒绝 addTo。复用已有资源/事务测试，仅补已有不可变快照用例的新增写入口验证；未增加 hash 性能断言。详见[存储](storage-redesign.md)。
- 2026-11-07（本阶段验证）：最终 gradlew.bat spotlessApply build --console=plain 成功，419 项测试零失败/错误/跳过。较上一阶段新增 18 项逻辑用例：自动控制器处理/恢复 7 项、全局组/索引 4 项、GUI 快照 3 项、方向数学 4 项。IDEA MCP get_file_problems(errorsOnly:false) 覆盖 276 个 src Java 和生成 Tags 共 277 文件，修改后复查 59 份，最终零错误/警告/弱警告且无超时；MCP build_project 返回 isSuccess:true、problems:[]。报告 build/reports/idea/machine-gui-final.json。全部检查使用现有本机 MCP，无桌面操作，也未启动 Minecraft、Bootstrap/FML。原 23 份工作区修改保留不提交；三个重叠文件只提交本阶段功能修改。实际 Forge/GUI/模型交互仍无游戏内证据。


- 2026-11-07（控制器世界接线）：新增类型/运行时注册事件，全局MachineTypeRegistry整批校验并同时发布结构/assembly，零声明也注册通用TE。Block factory/空构造/read只存类型、朝向和NBT，server update过Forge取消窗口后load；已装配BlockSnapshot恢复先检查保存边界、退旧代再由新controller恢复，不直接覆盖组件。setup失败也清理已登记runtime。完整方向在owner FIFO操作，修正外部A→原方向漏队列及相对变换提前求值；结构按PM 20/5节奏真实CONCURRENT评估、join后发布、失稳暂停下tick重试。客户端仅类型/朝向/formed/显示代与序号，旧包拒绝；放置者限本TE实际玩家，不授PN权限。默认模型沿用PM 48状态和inventory，复制7PNG与6份JSON/metadata并保留credit。见[世界接线](controller-integration.md)、[资产来源](controller-assets.md)。
- 2026-11-07（控制器世界接线验证）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，401项测试零失败/错误/跳过，新增15项（5 runtime发布、7结构调度、3数据/24向/显示）。本机MCP逐文件 `get_file_problems(errorsOnly:false)` 覆盖259个src Java和Tags共260文件，最终零错误/警告/弱警告且无超时；MCP build_project成功、problems为空。证据 `build/reports/idea/controller-integration-final.json`。主类功能接线单独暂存，原有格式/注解增删保持；其他22份原diff逐字未变，全部原改动保留未暂存。未运行Minecraft、Bootstrap/FML或桌面；普通TileEntity构造会触发AttachCapabilitiesEvent，因此没有用new TE冒充纯逻辑测试。
- 2026-11-07（真实调用顺序复核）：对当前Cleanroom sources核验ItemBlock先onLoad后NBT及pending反向顺序、Forge取消/BlockSnapshot二次read、Template read→mirror→rotate、Chunk保存早于TE卸载。补查ForgeChunkManager确认正常dormant会清TE map并从NBT重建，撤回“正常休眠复用Java TE”的早先判断。异常保存失败/自定义loader同TE重加且旧卸载晚到仍需精确Chunk卸载代证明，不添加宽泛自动复活。真实世界时序、模型/CTM/GUI仍无实机证据，余下范围保持。

- 2026-11-07（控制器运行时阶段）：MachineController持有一次装配和独立对象身份登记，load后注册，注册失败卸载/注销并聚合，旧代退出不注销新代。停止先经合法边界admission再retire，同一MAIN回调的卸载/破坏按最强原因合并，回调返回或所有accepted worker物理退出后清理。独立fastutil FIFO保留fault后的清理；close只有证明executor终止才排空并关闭边界接收，否则保留资源/队列供重试。未装配/失败未返回机器时保留复制的原NBT，已装配始终检查codec；退休volatile不保存、不复活，阻止新阶段/工位/probe/admission，当前事务/回滚完整结束。见[控制器运行时](machine-controller.md)。实际TE、24向/配置、结构刷新调度、放置身份与客户端仍须继续。
- 2026-11-07（控制器运行时验证）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，386项逻辑测试零失败/错误/跳过，较装配阶段新增27项（11调度边界、6退休、10控制器）。覆盖真实两个worker退出、异常/中断后清理、FIFO/关闭终止证明、阶段提交与探测预留回滚、MAIN自卸载升级破坏取消工位、恢复时序/原NBT隔离、注册失败聚合、同位置新旧代及故障不复活。本机MCP逐文件 `get_file_problems(errorsOnly:false)` 检查245个src Java及Tags共246文件，最终零错误/警告/弱警告且无超时；MCP build_project成功，problems为空。证据 `build/reports/idea/controller-runtime-final.json`。原23份diff逐字保持且未暂存；未启动游戏、Bootstrap/FML初始化或操作桌面。构建仍报告既有Gradle未来版本弃用提示，不是Java检查诊断。

- 2026-11-07（附宿主装配阶段）：新增MachineAssembly/MachineComponentCodec，复用属性与工位/进程NBT。附host后factory，保存图预检无factory，完整创建后按依赖恢复，根属性先恢复并按ID补缺默认，完整校验后load；不自动登记scheduler。组件codec可返回immutable替代，replaceValue保留实际图。实际顺序、动态边、pending和被删除声明按NBT V1恢复；MachineHatches能力不恢复。ASSEMBLING/PERSISTING门限保护完整回调并在故障后永久停止，保存故障仍允许已加载监听清理。详见[机器持久化](machine-persistence.md)。实际TE与Forge接线、PN身份/权限、planned仍待后续。
- 2026-11-07（附宿主装配验证）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，359项测试零失败/错误/跳过。新增15项装配顺序、动态图/不可变替换、默认属性与modifier-only、NBT隔离、未知/坏图预拒、回调非法修改/失败不复活、load清理及实际工位续跑和跨线程gate用例。MCP逐文件 `get_file_problems(errorsOnly:false)` 覆盖241个src Java及Tags共242文件，零错误/警告/弱警告、无超时；MCP build_project成功。证据 `build/reports/idea/machine-assembly-final.json`。原23份diff逐字未变，未运行游戏或Bootstrap/FML初始化，未操作桌面。

- 2026-11-07（机器声明阶段）：新增不可变MachineType与MachineTypeRegistry，保留PM声明字段、默认模式和LocalizationEnum显示契约。整批注册/关闭和后置结构绑定均完整校验后发布，规范对象不重建，拒绝重入和同ID仿造。ComponentMap声明验证复用实际系统拓扑；typed实例附宿主/load前不调度，显式工位factory读取类型布局/组，已有模式组件优先。只做库入口，未注册正式机器。默认属性自动补缺、机器级NBT/TE及PN配置仍须后续；详见[机器声明](machine-types.md)。
- 2026-11-07（机器声明验证）：`gradlew.bat spotlessApply build --console=plain` 成功，344项测试零失败/错误/跳过，新增12项批次/规范身份/重入/元数据图/真实调度/工位准入行为用例。本机IDEA MCP逐文件 `get_file_problems(errorsOnly:false)` 检查238个src Java及Tags共239文件，最终零错误、警告、弱警告且无超时；MCP build_project成功、problems为空。报告 `build/reports/idea/machine-types-final.json`。全程MCP，无桌面/游戏/Bootstrap/FML初始化。原23份修改保留，22份diff逐字相同；MachineInstance重叠功能按原布局单独暂存，剩余差异只涉及原格式。

- 2026-11-07（普通调度阶段）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，332项测试零失败/错误/跳过。新增17项真实并发/机器集成行为用例，覆盖重叠worker与join、共享key传递串行及稳定lane、MAIN登记/卸载/破坏/新增、同对象二跑拒绝、owner元数据、下一tick提交、独立失败聚合、被拒派发仍drain、中断恢复、faulted及close不复活；不写hash/getter/常量专用测试。未运行Minecraft或Bootstrap/FML初始化。
- 2026-11-07（普通调度IDEA证据）：本机MCP逐文件 `get_file_problems(errorsOnly:false)` 覆盖234个src Java及Tags共235文件，最终零错误、警告、弱警告且无文件超时；MCP build_project成功、problems为空。报告 `build/reports/idea/ordinary-scheduler-final.json`。全程MCP无桌面操作；原23份改动保留，其中两文件功能改动单独暂存，原有格式/导入顺序增删行完全相同，其余21份diff逐字相同。FML真实会话与游戏交互仅有接线/编译证据。

- 2026-11-07（结构发布阶段）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，315项测试零失败/错误/跳过；新增16项实际读取证明/宿主测试，涵盖未访问分支、失败slice增长、时间重算、可变事实显式比较、旧分支异常短路、真实worker、同方向换仓、三公开职责、陈旧结果/配置ABA/卸载、发现失稳重试、故障隔离、重入和执行重叠。最后复核读取异常也验证为当前故障，不能无限重试。没有游戏/Bootstrap/FML初始化或常量/hash/getter测试。
- 2026-11-07（结构发布IDEA证据）：本机MCP逐个 `get_file_problems(errorsOnly:false)` 覆盖226个src Java及Tags共227文件，最终零错误、警告、弱警告且无文件超时；MCP build_project为isSuccess:true、problems为空。报告 `build/reports/idea/structure-publication-final.json`。全程MCP，不操作桌面；原23份格式/注解diff逐字比对未变。实际控制器调用和真实调度仍未完成，当前发布契约不代表这些能力已完成。

- 2026-11-07（结构匹配IDEA证据）：本机MCP逐文件 `get_file_problems(errorsOnly:false)` 检查218个src Java及Tags共219文件，零错误、警告、弱警告且无文件超时；MCP build_project成功且problems为空。分批最终报告 `build/reports/idea/structure-matching-final.json`。

- 2026-11-07（结构匹配阶段）：`gradlew.bat spotlessApply build --console=plain` 成功，299项测试无失败/错误/跳过。新增22项：24向/576朝向组合与坐标边界、捕获隔离及潜在分支、NBT/AND/OR/未加载谓词、嵌套模板/贪心切片、固定控制器、旋转validator、零片、多occurrence。没有启动Bootstrap/FML或游戏；真实World/TE/能力捕获、IBlockState行为仍缺实机证据。

- 2026-11-07（机器生命周期IDEA证据）：本机MCP逐文件 `get_file_problems(errorsOnly:false)` 覆盖198个src Java文件及生成Tags共199文件，零错误、警告、弱警告且无文件超时；MCP build_project `isSuccess:true`、problems为空。分批报告 `build/reports/idea/machine-lifecycle-final.json`。

- 2026-11-07（机器生命周期阶段）：`gradlew.bat spotlessApply build --console=plain` 成功，277 项逻辑测试无失败/错误/跳过。新增17项聚合测试覆盖监听身份/并发注册取消、事件顺序与捕获、失败全清理、卸载保存新实例恢复不重 START、结构暂停而其他组件续跑、破坏不 END/退历史 IO、活动预留/跨线程/重叠/重入及损坏组件图清理。
- 2026-11-07（生命周期源码复核）：修复 PM 普通处理器缺 formed 门、load 失败漏清先前注册、卸载/破坏回调前未关 active，以及全局注册 none→add 竞态；保留 PN FRESH/RESTORED 和运行注册清理用途。此阶段不代表 TileEntity 世界实机、结构匹配、PN owner/epoch或planned两次join已迁完。

- 2026-11-07（取消/失败清理阶段）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，260 项逻辑测试全部通过，无失败、错误或跳过。新增 20 项聚合行为用例覆盖 NEW/RUNNING/Blocked 取消、历史 IO 不退款、detach 转移、Failure 自动清理、依赖顺序/多回调故障/批量部分失败、归属精确替换、selector/逻辑锁/回执、活动属性默认 codec 及终态恢复无重放。另更新 14 个旧异常后继续 tick 的预期，保留首次补偿/时钟/数量/归属证明并验证故障后拒绝推进；正常 Blocked 重试未改。
- 2026-11-07（取消/失败清理阶段）：本机 IDEA MCP 对 187 个 src Java 文件及生成 Tags 共 188 文件逐个 `errorsOnly:false`，最终零错误、警告、弱警告且无文件超时；MCP `build_project` 成功、`problems:[]`，报告 [process-abort-final.json](../build/reports/idea/process-abort-final.json)。首次整批 Node 调用超时重置后，重新连接既有本地 MCP 并分批落盘完整复查；没有操作桌面、改 IDE 设置或启动游戏。
- 2026-11-07（取消边界源码复核）：普通 PM stop/clear/业务失败只移除工位，不退款或额外 END；普通区块卸载保存进程，结构失效不自动清槽，新显式取消不擅自接成卸载策略。planned 取消补偿本次未完成 source 操作，仍须保留 COMPENSATION_PENDING、精确 after-image 与运行权限失效后继续补偿；本轮同步取消不替代这些后续多线程机制。

- 2026-11-07（固定预筛/资源索引阶段）：`gradlew.bat spotlessApply build --console=plain` 成功，240 项逻辑测试通过，无失败、错误或跳过。新增 10 项聚合行为用例覆盖多需求/别名容量、FE 单次限额、默认扫描选并行与真实提交、零时长/void、跨类型共享槽位释放、动态回调保守跳过/有效 overlay、TICK 上下文与异常回滚、倒排 scope/通用候选、多类型 alias/hold 及总需求超过 long 的合法边界。
- 2026-11-07（固定预筛/资源索引阶段）：本机 IDEA MCP 逐个对 181 个 src Java 文件和生成 Tags 共 182 文件执行 `errorsOnly:false`，零错误、警告、弱警告且无超时；MCP `build_project` 成功、`problems:[]`，报告 [fixed-io-index-final.json](../build/reports/idea/fixed-io-index-final.json)。全程 MCP，无桌面操作或游戏初始化。
- 2026-11-07（固定预筛/资源索引源码复核）：保留 PM 固定阶段当前量/容量判断和 key 倒排目的，改用现有批预留避免重复使用同一余额；输入可释放后续共享输出空间时不误拒。固定输入声明只提供必要下界，索引没有证明真实 START 成功或完整未来可行性；保持未声明候选并要求声明覆盖全部外部改写。内部工作预算、取消和真实多线程仍待迁移。

- 2026-11-07（扫描 admission 阶段）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，230 项逻辑测试全部通过，无失败、错误或跳过。新增 28 项行为用例覆盖组/索引交集、真实调度顺序/去重、非单调模糊输入、int 最大边界与旧 best 重验、预算续查及固定 seed/tuning、父倍率与局部 modifier/NBT、START 资源/FE/选择回滚、首刻可逆投影和多处清理异常。无常量/哈希/getter 专用测试或游戏初始化。
- 2026-11-07（扫描 admission 阶段）：本机 IDEA MCP 对 177 个 src Java 文件及生成 Tags 共 178 文件逐个 `errorsOnly:false`，最终零错误、警告、弱警告且无超时；MCP `build_project` 成功、`problems:[]`。报告 [recipe-scanning-final.json](../build/reports/idea/recipe-scanning-final.json)。全程通过本地 MCP 检查，未操作桌面或启动游戏。
- 2026-11-07（扫描审计边界）：修复旧 group/index 范围、无类型候选交集契约、有效父倍率重复应用、非单调完整 START 二分和 int 溢出风险。START acquisition/rollback 不执行 selector commit modifier；普通组件 pre/tick 不直接模拟。固定 END/TICK 预筛、内置资源索引和内部工作预算尚待迁移，阶段提交不表示扫描或整体重开发全部完成。

- 2026-11-07（工位宿主阶段）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，202 项逻辑测试全部通过，无失败、错误或跳过。新增 13 项聚合行为用例覆盖真实 onSchedule/执行器、Blocked/终态、降低并发上限、owner/group/跨 host 排他、资源与 FE 移交不重复扣费、不执行 END、重入与故障拒绝、整组坏数据不发布、末尾解码失败及恢复别名隔离。没有常量/哈希/getter 专用测试或游戏初始化。
- 2026-11-07（工位宿主阶段）：本机 IDEA MCP 对 164 个 src Java 文件及生成 Tags 共 165 文件逐个 `errorsOnly:false` 检查，最终零错误、警告、弱警告且无超时；MCP `build_project` 成功、`problems:[]`，报告 [work-slots-final.json](../build/reports/idea/work-slots-final.json)。修正 import、Math.clamp 与测试事务/非空契约等诊断，全程使用 MCP，未操作桌面或启动游戏。
- 2026-11-07（源码复核）：PM 实际并发上限仅用于 admission，不能误作恢复驱逐规则；旧公开 mutable collection 可绕过 owner/group 与唯一归属，新入口统一核验。旧 executor 列表未找到注册实现，单 driver 保留扩展职责且消除额外重复推进的结构风险。旧 planned 假工位只提供元数据，后续复用稳定定义及真实 planned 状态。扫描仍需修复索引 group 范围不一致、未知需求漏检查、共享余量重复模拟、有效并行值二次倍率和非单调谓词二分；取消不等于 END，PN 旧 epoch/lease 不可恢复为权限。


- 2026-11-07（严格进程持久化阶段）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，189 项逻辑测试全部通过，无失败、错误或跳过。新增 36 项覆盖 exact NBT 与别名隔离、外部 modifier/overlay、真实资源/FE 阻塞续跑、概率延续、选择器不重跑及 END 局部清理、动态组件依赖/未来安装顺序、坏数据整体拒绝、嵌套检查点与保存边界。测试初稿调用已删除的顺序查询方法，已改用真实组件 tick 回调验证；未增加游戏初始化或常量/哈希/getter 专用测试。
- 2026-11-07（严格进程持久化阶段）：本机 IDEA MCP 对 153 个 src Java 文件及生成 Tags 共 154 文件逐个 `errorsOnly:false` 检查，最终零错误、警告、弱警告且无超时；MCP `build_project` 返回 `isSuccess:true`、`problems:[]`。报告 [process-persistence-final.json](../build/reports/idea/process-persistence-final.json)。仅使用本机 MCP，没有操作桌面或启动 Minecraft。
- 2026-11-07（源码复核）：保留 PM 的局部属性、进程种子和组件状态目的，修复缺字段默认值、未知组件跳过、选择器引用未验证、mutable NBT 共享及自定义 modifier 丢行为的问题。显式 revision 由宿主保证函数兼容；不恢复 PN epoch/lease/ready authority，factory/workslot 宿主装配、扫描/取消与真实多线程仍待迁移。


- 2026-11-07（需求 overlay 阶段）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，153 项逻辑测试全部通过，无失败、错误或跳过。新增 8 项覆盖真实多类型 IO、FE、清空固定 IO 后保留高级需求、多个写入方层顺序/局部补偿、纯函数故障、有效视图和嵌套路径；另有 13 项 pipeline/选择器集成测试覆盖顺序/重复、真实资源参数冻结、外层回滚、END 阻塞/异常和其他写入方效果保留。修复了测试初稿的括号与重复实例 ID，最终无跳过；未引入游戏初始化或 getter/常量/哈希专用测试。
- 2026-11-07（需求 overlay 阶段）：本机 IDEA MCP 对 133 个 src Java 文件及生成 Tags 共 134 文件逐个 `errorsOnly:false`，全部零错误、警告、弱警告且无超时。MCP `build_project` 返回 `isSuccess:true`、`problems:[]`；报告 [requirement-overlays-final.json](../build/reports/idea/requirement-overlays-final.json)。修正测试匿名返回及泛型写法提示，检查全程使用本机 MCP，没有操作桌面或启动 Minecraft。
- 2026-11-07（源码复核）：复用 PM 内置 IO/FE 字段覆盖语义和显式 modifier 顺序，补齐旧嵌套需求绕过 overlay、自定义数据缺乏公开写入口、热替换 applier 及失败留下部分修改的问题。旧 NBT 序列化/恢复共用可变 compound、先清空再跳过坏条目等问题已记录，当前 typed 内存层不冒充完整 NBT 恢复；下一阶段严格保存恢复必须处理这些问题。实际扫描/取消和 planned 多线程继续保留。
- 2026-11-07（模糊动态/解析锁/选择器阶段）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，132 项逻辑测试全部通过，无失败、错误或跳过。新增 5 项动态候选匹配/排序/完整 NBT/截断行为、7 项资源解析与阶段补偿、14 项选择器拒绝/禁用/嵌套/属性所有权/重试，以及 3 项完成故障链测试。覆盖真实资源余量、选择锁局部撤销、终态故障继续清理和不重放；无哈希、常量或 getter 专用测试，无游戏初始化补丁。
- 2026-11-07（模糊动态/解析锁/选择器阶段）：本机 IDEA MCP 对 121 个 src Java 文件及生成 Tags 共 122 文件逐个 `errorsOnly:false` 检查，全部零错误、警告、弱警告且无超时。MCP `build_project` 返回 `isSuccess:true`、`problems:[]`；报告 [input-selection-final.json](../build/reports/idea/input-selection-final.json)。ITEM_ONLY 作为外部配方入口作精确 unused 标注；其 item+metadata 行为仅静态核对，没有启动游戏或添加 Bootstrap/FML 初始化测试。
- 2026-11-07（源码复核）：保留 PM 模糊顺序、动态 matcher、选择器全程固定候选和 modifier 效果；修正截断先于排序、重复使用固定/前组余量、Blocked 候选 commit、失败残留选择及 END 失败提前清属性。嵌套身份改用 parent/type/id 和长度分帧，避免 1.12 ResourceLocation 字符造成歧义。需求 overlay、完整恢复/扫描/取消和实际 planned 多线程仍未完成。
- 2026-11-07（概率与检查点阶段）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，103 项逻辑测试全部通过，无失败、错误或跳过。新增 11 项抽样/分布策略/边界/无放回行为、13 项检查点时间线/嵌套/拒绝及异常补偿、6 项资源概率集成行为；后者覆盖零概率共享预检、>100% 属性倍率、阻塞刻重试、实际随机 key 容量、全选/丢弃和输出预检故障后释放输入占用。未增加哈希、常量或 getter 专用测试。
- 2026-11-07（概率与检查点阶段）：本机 IDEA MCP 对 102 个 src Java 文件及生成 Tags 共 103 文件逐个 `errorsOnly:false`；修复测试匿名返回提示，对外部 binomial 默认策略入口作精确 unused 标注并说明用途，最终所有错误、警告、弱警告为零且无超时。MCP `build_project` 返回 `isSuccess:true`、`problems:[]`；报告 [probability-checkpoints-final.json](../build/reports/idea/probability-checkpoints-final.json)。全程使用 MCP，没有操作桌面或启动游戏。
- 2026-11-07（源码复核）：复用 PM ChanceMath/BinomialSampler/WeightedSampling 和 CheckpointRequirementSystem 的计算目的及触发流程，修正非有限概率静默归零、极大 chance 上界溢出、double 权重抽签精度、真实随机 key 空间检查、旧流体刻索引停滞、time=0 不触发及子生命周期拒绝后继续获取。普通随机池的大次数遍历、解析锁/选择状态和恢复依然需要后续迁移，不将这些剩余项标作完成。
- 2026-11-07（属性与单进程循环阶段）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，73 项逻辑测试全部通过，无失败、错误或跳过。在原 52 项基础上新增 6 项属性计算/overlay/快照/非法恢复行为、7 项包围业务的组件回调顺序与异常清理、8 项进程集成行为；涵盖三阶段阻塞与重试、属性局部补偿、冻结时间线、三阶段完成后通知故障不重放、有效并行与 long 饱和边界。未新增哈希、常量或 getter 专用测试。
- 2026-11-07（属性与单进程循环阶段）：本机 IDEA MCP 对 89 个 src Java 文件及生成 Tags 共 90 文件逐个 `errorsOnly:false`；修复泛型写法提示，对尚待扫描器使用的公开并发属性仅作精确 unused 标注并说明用途，复查后全部零错误、警告、弱警告且无超时。MCP `build_project` 返回 `isSuccess:true`、`problems:[]`；报告 [process-attributes-final.json](../build/reports/idea/process-attributes-final.json)。全程使用 MCP，没有操作桌面或启动游戏。
- 2026-11-07（源码复核）：复用 PM 属性三运算、overlay 和 FactoryRecipeProcessor 的阶段循环，修正易丢失失效信号的属性缓存及固定父实例引用；实际计数改用 double/long，状态纳入阶段提交。已核对并记录旧扫描器有效并行值写 base 后可能再次倍乘、二分上界溢出、流体随机刻索引停滞和检查点预估速度不一致；完整扫描、随机需求、检查点与持久化仍未迁移，不宣称这些路径已修复。
- 2026-11-07（需求与 FE 协调阶段）：最终 `gradlew.bat spotlessApply build --console=plain` 成功，52 项逻辑测试通过、无失败或跳过。在原 37 项基础上增加 7 项跨需求阶段补偿/终态故障用例、4 项能源预留与并发用例、4 项公开配方池到固定内置需求的集成用例；能源方向/限额/重载等原用例继续通过。未增加哈希、常量或 getter 测试。
- 2026-11-07（需求与 FE 协调阶段）：本机 IDEA MCP 对 79 个 src Java 文件与生成 Tags 共 80 个文件逐个使用 `errorsOnly:false`；修复能源边界冗余条件后复查全部改动文件，最终无错误、警告、弱警告及超时。MCP `build_project` 返回 `isSuccess:true`、`problems:[]`；报告 [recipe-energy-final.json](../build/reports/idea/recipe-energy-final.json)。只使用 MCP，没有操作桌面或启动游戏。
- 2026-11-07（源码复核）：核对 PM 固定物品/流体/FE 及高级需求，确认选择器回滚后遗留索引可能跳过 START 扣料、END 失败可能误删 modifier、重复流体/FE 模拟、随机输出容量界和动态候选截断顺序等风险。审计和后续依赖已补到 [migration-audit.md](migration-audit.md) 与 [recipes.md](recipes.md)。当前固定需求修正了逐次模拟与跨类型完成边界；高级选择/概率缺陷仍在未来迁移项中，没有声称已修完。
- 2026-11-07（独立资源存储阶段）：`gradlew.bat spotlessApply build --console=plain` 成功，37 项逻辑用例全部通过、无跳过；包含原 25 项和新增 12 项。新增用例覆盖共享数量/容量占用、跨 key 空槽竞争、成功完成后再次预留、应用失败反向补偿、外部修改参与者列表与通知异常、失效令牌、快照、long 边界、8 线程预留竞争及 32 轮反序双存储并发结算，以及双侧恢复的溢出/预留拒绝。没有哈希、常量或 getter 专用测试。
- 2026-11-07（独立资源存储阶段）：最终本机 IDEA MCP 检查 67 个 src Java 文件与生成 Tags，共 68 个文件；逐文件 `errorsOnly:false`，全部 `errors:[]`，无超时。MCP `build_project` 返回 `isSuccess:true`、`problems:[]`。报告 [storage-final.json](../build/reports/idea/storage-final.json)。只对 VarHandle 间接写字段、外部同步入口使用精确 unused 抑制；并发测试的 ExecutorService 手动 shutdownNow 并有界 awaitTermination，局部 resource 抑制防止 TWR close 在真实死锁时无限等待。没有关闭任何 IDE 检查。
- 2026-11-07（独立资源存储阶段）：混合仓恢复用例验证的是 NBT 解码后的 `restoreContents` 双侧原子边界，未引导 AE2/FML 注册环境，未验证 GenericStack NBT 编解码、GUI 或游戏内流体交互。生产代码已将工作线程变更通知改为 VarHandle 脏标记，服务端 tick 与失效/卸载回调冲刷 markDirty；真实调度、owner/epoch/lane、FE 事务及世界生命周期仍待集成。
- 2026-11-07（源码复核）：复用 PM ItemResourceStorage 的按 key 汇总、稳定槽位及 BitSet 分配思路，修正可变数量快照与 long 算术边界；普通资源转移不创建临时分配列表/数组。审查确认底层预留账本成功 finalize 缺口、部分提取及输出补偿风险、来源身份分裂和 PN 提交后仍要求 RESERVED 的生命周期风险，详见 [storage-redesign.md](storage-redesign.md)。未运行旧项目复现，不宣称完整 planned 调度已迁移。
- 2026-11-07：改用本机 IDEA MCP 完成检查。已启用服务的 `mcpServer.xml` 端口为 64343，通过 SSE `http://127.0.0.1:64343/sse` 连接并在 `tools/list` 发现 `get_file_problems` 与 `build_project`。对 57 个 src Java 文件及 1 个生成 Tags 文件逐个使用 `errorsOnly:false`，全部 `errors:[]`，无错误、警告、弱警告及超时；最终报告为 [final.json](../build/reports/idea/final.json)。后续检查沿用 MCP，不操作桌面或修改 IDE 设置。
- 2026-11-07：MCP `build_project` 返回 `isSuccess:true`、`problems:[]`；最终 `gradlew.bat build` 成功，含生产重混淆与 25 项逻辑用例，其中 7 项能源覆盖三方向、动态机器/Forge 限额、重载裁剪及旧引用失效等行为。未启动 Minecraft 客户端或服务端，GUI/游戏验收未列为通过。
- 2026-11-07：静态核对 128 份模型 JSON 的模型/纹理引用，无缺失；18 个 GuiText 枚举项的中英语言键完整，格式占位一致。源码未发现裸 `TextComponentTranslation` / `I18n` 调用；未建立资源哈希、常量或 getter 测试。
- 2026-11-07：早先错误选择桌面 IDEA 检查，被用户 Escape 中止且报告未导出；用户纠正后改用上述 MCP，修复诊断并取得最终零问题结果。早先中断不再作为当前状态。
- 2026-11-06：`gradlew.bat --version` 确认 Gradle 9.8.1 使用 Java 25；系统 PATH 中的 Java 8 未被 Gradle 启动器采用。
- 2026-11-06：早期构建从 4 项逻辑用例扩展至 P1 的 7 项，再至固定资源原型的 11 项，验证双缓存方向、鼠标转移、同源去重、部分收取/付款与检查点守恒；这些证据不代表独立存储、完整需求迁移或 NBT/游戏验收通过。
- 2026-11-06：组件与需求基础迁移通过 `gradlew.bat spotlessApply build --console=plain`，含生产重混淆及 20 项逻辑测试。新增 9 项覆盖软依赖/替换/重装、外部系统事件顺序和失败终止，以及外部需求的整阶段回滚/重试、状态隔离、三个阶段及异常清理。没有宣称真实调度器、NBT 或游戏运行已经验证。
- 早期依赖排查曾启动临时服务端并正常关闭，发现普通 implementation 导致 AE2 插件类加载冲突，改用 MDG 的 modImplementation 后完成基础加载。该记录发生在仓室核心接入之前，不是当前业务功能的游戏验证。
- 进程 NBT 已取得独立逻辑测试证据；真实注册环境中的 AE2 key、能力注册、GUI 与游戏交互尚未取得运行证据；不自行启动客户端或服务端。
- 直接测试 Forge FluidStack 需要 Bootstrap/FML 注册流程；普通 JUnit 引导还遇到 Gson 运行库冲突。该游戏依赖用例未纳入当前通过集，没有用反射、替身注册表或大批附属依赖绕过它。混合仓流体方向目前依据 AE2 适配器源码和本项目分离视图核对，实际流体交互仍待运行验证。

## 提交约定

阶段完成后本地提交，不推送。测试限于静态推断无法充分确认的行为；测试证据、构建结果与游戏验证分别记录。

集合实现优先使用 fastutil；本轮容量表采用原生 long 映射，能力适配缓存采用引用身份映射。没有自行实现反射扫描或通过捕获异常维持常规资源流程。

当前实施先完成源码、构建及必要逻辑测试，不继续自行启动客户端或服务端。此前的两个临时服务端已经正常停止。


## 2026-11-09 调度统计/配置阶段（已实现并验证）

- 起点 HEAD `ffea51fbc1830fb243285ecc85ef08e76013852b`。真实 8 路径 write-before 保存 `build/staging/scheduler-statistics-config/scheduler-before-manifest.json` 与 scheduler-before；新行为测试 absent-before 单独记录，未重构或覆盖此前结构/JEI/index 的原始 before。
- 已审查 PM TaskSchedulerImpl、SchedulerMetrics、JavaTaskSchedulerBackend、SchedulerServerCommand、PmSchedulerConfig 和 SchedulerRuntimeSettings。保留 metricsEnabled 仅门控定期日志、真实 tick cadence、包含 join 的 concurrent wall、原 p95 floor(n×95/100)；typed 7 wall/5 count report 接入原 TaskScheduler，不制造另一套 scheduler/backend。
- 原 Session/TaskScheduler 只增加不可变 effective/pending settings 与安全 tick entry 安装，先旧 pending 实际退出/finished 和 owner FIFO，再退休需要调整的原池；不调用 close/tryClose、不丢 Registration/一次性队列、不续期旧 forward deadline。actual FML 注册 permission-2 command 接线与配置真实 reload 已实现，6 个重载/计时行为测试及 6 个 metrics/command 测试已通过。status 显示真实登记数量及 pending/closing/faulted/boundaryReady/closed，而非假定文件值立即生效；保留 PM 的大小写/metrics 别名。
- 用户 D04 明确“直接完全并入，不需要独立实现”：正式 spec/index/scheduling 已同步，后续 Modern 的有效算法与线程策略直接进入 Java 25 主工程当前调度/渲染管线，不保留独立模组、双 Jar 或另一套独立后端。
- 统一 focused `test --rerun-tasks --tests com.circulation.prototype_eng.scheduler.*`：session33684/39s、120 tests/17 suites、0 failures/errors/skipped、10任务全执行；原11 frozen source hashes未变。首次正常完整重跑 session42596 在4新生产Java的LF/Spotless检查停止（编译成功，未执行全test），失败日志原样保留；真实repair-before与line-endings-repair-result证明仅CRLF变化，normalized文本完全相同，没有全仓spotlessApply。最终正常 `build --rerun-tasks` session27824/45s：1648 tests/210 suites全零、15任务全执行；full-v2-result/XML/log及sourcehash证据均保留。
- 11 Java本机逐文件 get_file_problems(errorsOnly:false) 的错误/警告/弱警告全零；final-idea-checks（4纯行尾修改后由post-repair-idea-checks覆盖）及完整final-idea-readback/final-readback-result证明11/11 contiguous并与disk逐行一致。final MCP build isSuccess:true/problems:[]，post-mcp-source-result证明11 raw source均未变。IDE stale reformat覆盖过Status/mainfinally计时/public便利注释三个刚写delta，已通过MCP apply_patch恢复且最终全文/构建覆盖，原before未改。
- 精确候选按17 owned路径的真正write-before→final delta graft当前HEAD，既有Java背景成员保留；stage/exact-commit记录独立候选审查、提交及raw工作字节保护。scope外晚capture581文件明确NOT earliest，原结构ffea保护记录可追溯原字节；不伪称晚capture为stage起点。没有推送或启动Minecraft/服务端/Bootstrap/FML，实机验收仍由用户自行启动。
