# 开发索引

恢复上下文先读本文件并检查 `git status --short`。按入口读取所需章节和源码；需求以用户当前指示及 [development-spec.md](development-spec.md) 为准，实施状态、历史检查点和验证证据集中在 [implementation-status.md](implementation-status.md)。

## 当前检查点

- 2026-12-14 结构检查、搭建、拆卸和施工动画支持世界实际允许的扩展高度，PE 的坐标编码范围为 `-2048～2047`。已在模拟世界验证 `-64～319`。见[坐标范围](structure-tools.md#世界高度与结构坐标)、[常规高度性能](defensive-programming-audit.md#2026-12-14-扩展世界高度的常规施工对照)和[验证记录](implementation-status.md#2026-12-14-世界高度适配)。下一步在实际扩高环境检查边界层光照、原版区块同步和客户端显示。

- 2026-12-14 v0.2.4 修复星辉祭坛和注魔器详情回调的客户端专用方法调用。构建和全量测试通过，配方导入及 ZS 包装的 261 个类未发现其他客户端专用直接引用。IDEA 已补查。见[回调说明](astral-sorcery.md#导入设备配方)和[版本核验](implementation-status.md#2026-12-14-v024-版本核验)。

- 2026-12-13 机器声明支持 `controllerName` 覆盖生成的物品和方块名称。研究总览的数据中心名称改为客户端解析 key，失败消息快照删除重复的原因字符串字段。线程行直接显示名称，自动工位从 `#0` 连续编号。见[名称 API](../api.md)和[实施记录](implementation-status.md#2026-12-13-控制器名称与本地化检查)。

- 2026-12-13 控制器 GUI 在客户端本地化线程名称，Java 和 ZS 直接填写翻译 key。TOP 沿用客户端本地化。见[API 用法](../api.md)和[验证记录](implementation-status.md#2026-12-13-线程名称客户端本地化)。

- 2026-12-12 构建器异步生成布局，按栈预取 ME 材料、合并生存拆卸掉落。见[施工规则和配置](structure-tools.md)、[分项测量](defensive-programming-audit.md#2026-12-12-批量供料与拆卸回收)和[验证记录](implementation-status.md#2026-12-12-批量供料与拆卸回收)。下一步在整合包中复验跨区块光照、邻居和物品实体事件，以及多人同时施工时的整刻耗时。

- 2026-12-12 结构放置和拆卸复用最近区块的光照与通知记录，单任务直接使用整批截止时间。见[同预算对照](defensive-programming-audit.md#2026-12-12-同区块放置与拆卸)和[验证记录](implementation-status.md#2026-12-12-同区块放置与拆卸)。下一步在整合包中测量生存拆卸、邻居回调与光照传播的耗时。

- 2026-12-12 ZS 对可选线程的回调强制填写 `async`，Java 需求按阶段声明线程。见[回调签名](recipe-execution-policy.md#zs-回调线程)和[验证记录](implementation-status.md#2026-12-12-回调线程参数与需求声明)。更新脚本时同时核对回调内的世界操作和事务线程。

- 2026-12-12 ZS 用单个布尔参数指定回调线程，Java 与 ZS 支持排队提交和等待式主线程调用。见[ZS 回调线程](recipe-execution-policy.md#zs-回调线程)、[向主线程提交任务](recipe-execution-policy.md#向主线程提交任务)和[验证记录](implementation-status.md#2026-12-12-zs-回调线程与主线程任务)。下一步在整合包里测量并发机器大量提交任务时的主线程耗时。

- 2026-12-12 机器 tick、配方监听器、需求步骤和物理存储可分别指定线程，环境条件使用不可变快照。见[需求与事件的线程选择](recipe-execution-policy.md#需求与事件的线程选择)、[环境快照](recipe-execution-policy.md#环境快照)和[验证记录](implementation-status.md#2026-12-12-配方分阶段线程控制)。下一步在整合包里测量多台机器同时操作同一宝珠网络时的主线程耗时。

- 2026-12-12 构建器复用连续相同的取物结果、已结清的本地扣料记录和回收用 AEKey。见[取物与回收对照](defensive-programming-audit.md#2026-12-12-逐格取物与拆卸回收)和[验证记录](implementation-status.md#2026-12-12-结构取物与回收分配)。下一步在实际整合包中分别测量采掘回调、ME 访问和批次结束后的区块更新。

- 2026-12-12 生存施工减少背包扣料复制，纯物品预检一次统计库存，分阶段释放结构数据，拆卸复用掉落收集器。见[同预算放置与库存预检](defensive-programming-audit.md#2026-12-12-生存施工与预检对照)和[验证记录](implementation-status.md#2026-12-12-生存施工与材料预检)。后续在整合包中复测生存拆卸、ME 取料和实际光照、邻居通知对整刻耗时的影响。

- 2026-12-12 施工按连续编号推进，按区块分配通知索引页，批次结束时比较光照，减少背包及流体材料查找开销。见[同预算吞吐对照](defensive-programming-audit.md#2026-12-12-连续施工与材料查找)和[验证记录](implementation-status.md#2026-12-12-施工队列与材料访问)。后续在整合包内测量多队列并行、生存回收和真实光照传播对整刻耗时的影响。

- 2026-12-12 机械构建器按区块复用光照和通知缓冲，施工分组沿用预检顺序，减少逐格材料复制和掉落分配。见[结构施工吞吐对照](defensive-programming-audit.md#2026-12-12-结构施工吞吐对照)及[验证记录](implementation-status.md#2026-12-12-结构建造与拆卸)。后续按[施工测量方法](structure-tools.md#2026-11-23-施工动画与全服预算)在实际整合包中复测天空光、生存取料、拆卸回收及多任务并行时的每刻耗时。

- 2026-12-12 研究、控制器、仓室配置和机器信息行按数据大小与压缩收益选择 GZIP，资源仓和计算仓改用 AE 更新流。修正单步配方续办，减少配方、调度和 JEI 分配。见[分配量与传输量对照](defensive-programming-audit.md#分配量与传输量对照)和[验证记录](implementation-status.md#2026-12-12-配方调度与大包传输)。客户端与服务端须同步更新。后续在整合包中对比开启原版压缩时的带宽、服务器耗时和密集 GUI 更新时的分配量。

- 2026-12-12 结构变更按区块范围通知，按生命周期核对注册。配方按需采集事务，精简仓室轮询、机器和研究界面更新，模型按完整四边形合批。见[分配量与注册耗时](defensive-programming-audit.md#配方与界面分配量对照)和[验证记录](implementation-status.md#2026-12-12-配方事务与结构监听)。后续在整合包中实测密集控制器附近连续搭建、打开大型研究页和播放多台机器动画时的耗时与内存占用。

- 2026-12-12 控制器按变化更新工位数据，减少存储事务、仓室轮询、网络规划、研究总览、结构匹配和投影绘制的重复工作。研究总览按权限提供其他成员的进度。见[分配量对照](defensive-programming-audit.md#控制器与存储分配量对照)和[验证记录](implementation-status.md#2026-12-12-控制器与存储性能复查)。后续在整合包中复测大型结构投影、密集仓室和多台计算机同时运行时的帧耗时与 GC 停顿。

- 2026-12-12 修复工位回调读取共享并行用量时漏计当前进程的问题。优化调度派发、配方扫描、结构读取计划和客户端显示。见[分配量对照](defensive-programming-audit.md#分配量对照)和[验证记录](implementation-status.md#2026-12-12-并行调度与配方扫描)。后续在整合包中复测多机并发和结构重载时的堆占用与耗时。

- 2026-12-11 默认 JEI 配方页在底部用一行图标显示环境条件。同类声明在同一个槽位的提示框中列出，JEI 物品列表与配方内图标均可用 R 或 U 查询关联配方。见[环境条件](recipes.md#环境条件)和[验证记录](implementation-status.md#2026-12-11-jei-环境条件单行与查询)。

- 2026-12-11 D 版魔力仓采用 H 版青色魔力纹理，按同步的存量比例绘制顶部液面和四侧。见[魔力仓](botania-mana.md)和[验证记录](implementation-status.md#2026-12-11-魔力仓体积渲染)。

- 2026-12-11 添加 Ender IO 的 Java 与 ZenScript 设备配方池。附魔器回调使用原版等级，灵魂绑定器回调使用实际经验点。见 [Ender IO 配方池](ender-io-recipe-pools.md)和[验证记录](implementation-status.md#2026-12-11-ender-io-配方池)。

- 2026-12-11 配方和结构定义由客户端、服务端各自加载。研究布局按打开界面的玩家发送，目录和界面响应改用分片。见[同步调整](implementation-status.md#2026-12-11-本地定义与研究按需同步)。

- 2026-12-11 结构重载测试由实际匹配线程发起请求，验证旧目录只在匹配任务结束后替换。见[结构重载测试修复](implementation-status.md#2026-12-11-结构重载测试修复)。

- 2026-12-11 Revo Font、Revo UI 和对应版本的 ModularUI UF 统一由客户端开发运行和客户端 CI 装载。见[专用服务端启动修复](implementation-status.md#2026-12-11-专用服务端启动修复)。

- 2026-12-11 默认机器主页面支持 Java 与 ZenScript 事件追加动态信息。右侧正文自动换行，超出可见范围时显示独立 AE 滑块。入口为[主页面信息行](machine-gui.md#主页面信息行)和[验证记录](implementation-status.md#2026-12-11-机器主页面信息行)。

- 2026-12-11 增加 12 个 AE2 Supergiant Java 与 ZenScript 配方池，覆盖主要设备、世界转化、石英切割和元件加工。见 [AE2 配方池](ae2-recipe-pools.md)和[验证记录](implementation-status.md#2026-12-11-ae2-supergiant-配方池)。

- 2026-12-11 生命源质仓将 M2 仓体与六阶宝珠分开烘焙，第三方宝珠按实际宝珠等级选用相同外观。见[生命源质仓](blood-magic.md#生命源质仓)和[验证记录](implementation-status.md#2026-12-11-生命源质仓模型分离)。

- 2026-12-11 星辉魔法补齐五个导入池的设备参数，加入光井，支持祭坛物品升级与原生水晶、装备类动态产物。见[星辉魔法配方池](astral-sorcery.md#导入设备配方)和[验证记录](implementation-status.md#2026-12-11-星辉魔法配方池补充)。

- 2026-12-11 新增植物魔法的 13 个 Java 与 ZenScript 配方池，含花药台、魔力池各模式及产矿和石材用花。入口为[植物魔法配方池](botania-mana.md#导入配方池)和[验证记录](implementation-status.md#2026-12-11-植物魔法配方池)。

- 2026-12-11 新增血之祭坛、炼金桌、灵魂熔炉、炼金法阵、束缚法阵、献祭合成和活化盔甲降级的 Java 与 ZenScript 配方池。入口为[血魔法配方池](blood-magic.md#导入配方池)和[验证记录](implementation-status.md#2026-12-11-血魔法配方池)。

- 2026-12-11 复查仓室与界面的 AE 基类。星能仓方块、物品、方块实体接入 AE 基类，保留星辉魔法的原生节点和旧存档。生命源质仓宝珠槽改用 `AppEngSlot`，控制器背包使用 AE 容器的槽位注册方法。入口为[星能仓](astral-sorcery.md)、[生命源质仓](blood-magic.md#生命源质仓)和[验证记录](implementation-status.md#2026-12-11-仓室与界面的-ae-基类复查)。

- 2026-12-11 Circulation Flow Networks 接入 PE 能源仓原生处理器。输入、输出与混合仓按独立余额、限额和配方预留直接结算长整数能量。见[能源兼容](mod-compatibility.md#能源仓)和[验证记录](implementation-status.md#2026-12-11-circulation-flow-networks-能源仓)。

- 2026-12-11 生命源质仓接入优化后的 M2 封核式模型，空仓 36 面，装球 144 面。槽位变动时同步宝珠外观。入口为[生命源质仓](blood-magic.md#生命源质仓)、[剩余兼容](mod-compatibility.md#mmce-与-gugu-剩余兼容)和[验证记录](implementation-status.md#2026-12-11-生命源质仓-m2-模型)。

- 2026-12-11 复查运行路径的重复检查和临时分配，涉及工位和配方扫描、能源与资源预留、结构快照、研究与网络、模型绘制及模组兼容。AE2S 1.1.3 和 1.1.5 的完整构建、Spotless 及各 2,107 项测试通过。入口为[审查记录](defensive-programming-audit.md#2026-12-11-运行路径复查)和[验证记录](implementation-status.md#2026-12-11-防御性检查与临时分配复查)。

- 2026-12-11 接入星辉魔法的星能网络、星能输入和输出仓、星座及光束条件。新增祭坛、注魔器、研磨台和星光转化的 Java 与 ZenScript 导入池。入口为[星能仓与配方池](astral-sorcery.md)和[验证记录](implementation-status.md#2026-12-11-星辉魔法星能仓与配方池)。游戏内待复验光束传输和界面。

- 2026-12-11 恶魔意志输入仓和输出仓改用 PE 普通机械外壳、血魔法原生灵域测量仪图标和对应的输入输出指示灯。见[恶魔意志仓](blood-magic.md#恶魔意志仓)和[验证记录](implementation-status.md#2026-12-11-恶魔意志仓图标叠层)。

- 2026-12-11 接入血魔法。生命源质仓从绑定宝珠读写离线灵魂网络，AE 界面使用中央单槽和半透明贤者宝珠底图。恶魔意志输入仓和输出仓读写所在区块，气血和意志提供 Java、ZenScript 需求及独立 JEI 图标。完整构建和 2,102 项测试通过。见[血魔法仓与配方](blood-magic.md)和[验证记录](implementation-status.md#2026-12-11-血魔法仓与配方)。游戏内界面和原生网络交互待复验。

- 2026-12-10 神秘时代的源质输入仓和输出仓可混存多种源质，默认共用 256 点容量规则。管道和 AE 存储共用一个六向接口，支持标签过滤，并根据 Thaumic Energistics Supergiant 的加载情况选用相应的源质 Key。入口为 [源质仓](thaumcraft-essentia.md)和[验证记录](implementation-status.md#2026-12-10-神秘时代源质仓)。下一步在游戏内复验管道、施法器和标签操作。

- 2026-12-10 魔力输出仓和交互仓支持森林法杖绑定 6 格以内的接收方块。坐标随仓室保存，绑定目标优先接收，剩余魔力继续供给相邻发射器。完整构建、Spotless 和 2,093 项测试通过。入口为[绑定供魔](botania-mana.md#绑定供魔)和[验证记录](implementation-status.md#2026-12-10-魔力仓森林法杖绑定)。下一步在游戏内复验绑定、传输和解除绑定。

- 2026-12-10 新增独立的 AEKey 催化剂需求，支持有序候选、扣料概率、开工前应用修改器和进程恢复。Java 和 ZenScript 用法见[催化剂](recipes.md#催化剂)，验证见[实施进度](implementation-status.md#2026-12-10-配方催化剂)。

- 2026-12-10 新增群系、高度、时间、维度、月相与天气的 Java 和 ZenScript 配方条件。群系和高度使用控制器方块坐标，扫描准入和开工复查均可直接使用。完整构建与 2,087 项测试通过。入口为[环境条件](recipes.md#环境条件)和[验证记录](implementation-status.md#2026-12-10-配方环境条件)。

- 2026-12-10 新增四级植魔魔力输出仓与交互仓，同级共用容量配置。普通配方产物写入输出仓和交互仓，仓室供应相邻魔力发射器。交互仓的输入和输出共用单个存储槽及事务预留。构建、Spotless 和 2,084 项测试通过。入口为 [魔力仓](botania-mana.md)及[验证记录](implementation-status.md#2026-12-10-植魔魔力输出仓与交互仓)。

- 2026-12-10 接入 Botania 和 Applied Botanics，增加四级魔力输入仓、法杖 HUD 和聊天数值、Java 与 ZS 魔力及气体 Key 工厂。构建、Spotless 和 2,081 项测试通过。入口为 [魔力输入仓](botania-mana.md)及[验证记录](implementation-status.md#2026-12-10-植魔魔力输入仓与资源-key)。游戏内待复验法杖、原生传输及 AE 导入。

- 2026-12-10 接入 Flux Networks 原生长整数传输、IC2 EU 电网和 Redstone Flux 收发。仅安装 Mekanism 时注册与 MEKEng 格式兼容的气体 Key 及 AE 处理器，MEKEng 已加载时让其注册。Java/ZS 失败事件支持清零、倒退及指定重试进度。完整 build/Spotless、2,078 项测试、真实 MEKEng 双向编解码、本机 IDEA 检查及构建已完成。入口为 [能源与气体兼容](mod-compatibility.md)、[配方事件](recipes.md#类型化配方事件与原生消息)及[验证记录](implementation-status.md#2026-12-10-能源模组mekanism-气体与配方失败进度)。下一步游戏内复验三种能源网络、气体用法和界面显示。

- 2026-12-10 接入 Applied Flux Supergiant 正式构件，通用输入仓和混合仓输入侧的 FE Key 可通过公开能源职责成型并驱动普通 FE 配方；输出隔离、资源与能源共用余额和预留、独立能源优先、视图身份缓存及可选加载已实现。完整 build/Spotless、2,074 项测试、8 Java 与依赖配置本机 IDEA 全级零诊断及项目构建通过。入口为 [Applied Flux 用法](applied-flux.md)及[验证记录](implementation-status.md#2026-12-10-applied-flux-fe-key-能源输入)。下一步游戏内复验实际 AE 导入、GUI 同步、拆装和重进。

- 2026-12-10 标准机器自动生成装配，processing/crossRecipeProcessing 自动选择控制器并绑定工作槽保存和扫描器重建；自定义工厂与组件 codec 可直接在类型中声明，显式装配优先。默认存档版本稳定为 "1"，ZS 增加 register()。完整 build/Spotless、2,067 项测试、8 Java 本机 IDEA 全级零诊断及项目构建通过，Java 文档示例实际编译通过。补丁版本 v0.1.3。入口为[机器声明](../api.md)及[验证记录](implementation-status.md#2026-12-10-标准机器自动装配与恢复)。下一步游戏内复验保存重进及配方继续执行。

- 2026-12-10 模组在公共侧ModResourceRegistrationEvent中一次声明mod ID，只扫描已声明来源，结构和研究内容按assets/<namespace>/prototype_eng/目录自动发现。客户端翻译使用原生资源管理器，资源包可新增语言、按优先级合并并F3+T重载；分页lang翻译优先于JSON名称。完整build/Spotless、2,064项测试、16 Java本机IDEA全级零诊断与项目构建通过。入口为[声明及目录用法](mod-resources.md)及[验证记录](implementation-status.md#2026-12-10-模组资源目录发现与资源包翻译)。下一步游戏内复验声明模组实际加载、研究和结构重载、语言切换及F3+T。

- 2026-12-10 清理近期研究资源与结构JSON加载中的分配：Jar研究JSON按注册表缓存，查询移除组合键与重复校验，结构从Reader直接解析并合并，分页单次排序去重，删除token临时列表/字符串及基岩日志异常包装。完整build/Spotless、2,061项测试、7 Java本机IDEA全级零诊断与项目构建通过。入口为[资源读取规则](mod-resources.md)及[验证记录](implementation-status.md#2026-12-10-资源与结构解析分配清理)。下一步游戏内复验研究编辑覆盖、语言切换和结构重载；尚无运行期性能测量。

- 2026-12-10 结构单个方块或状态解析失败时记录文件、字段、原ID及异常，替换为基岩默认状态继续加载；结构单元、显式预览与内置NBT检查统一处理，清除原状态和NBT限制。完整build/Spotless、2,061项测试及4 Java本机IDEA全级零诊断和项目构建通过。入口为[结构规则](structures.md)及[验证记录](implementation-status.md#2026-12-10-结构解析失败替换基岩)。下一步游戏内复验缺失模组方块的结构预览与成型检查。

- 2026-12-10 新增模组资源 API：研究基础内容、语言与分页通过 ResearchRegistrationEvent.contents() 注册，JSON 结构通过 MachineRuntimeRegistrationEvent.structureResource() 注册，直接读取 Jar 内 assets 资源。支持配置覆盖、编辑与结构重载，真实隔离 addon Jar 测试及完整 build/Spotless、2,060项测试通过，12 Java 本机 IDEA 全级零诊断。入口为[资源 API](mod-resources.md)及[验证记录](implementation-status.md#2026-12-10-模组研究与结构资源-api)。下一步游戏内复验实际 addon 的研究页面、语言切换、编辑覆盖及结构重载。

- 2026-12-10 控制器库存改为 AE 通用资源库存，槽位和数量使用 GenericStack/AEKey/long；Java 与 ZS 分别注册置入、取出回调，并提供实际数量和0基槽位。完整 build/Spotless、2,055项测试和真实 ZS 回调执行通过，19 Java 本机 IDEA 全级零诊断，项目构建成功。入口为[库存与回调](../api.md)、[ZS 用法](../api-zs-reference.md)、[GUI](machine-gui.md#控制器库存)及[验证记录](implementation-status.md#2026-12-10-控制器通用库存与存取回调)。下一步游戏内复验资源槽、Shift、装填/排空、关闭保留与资源包掉落。

- 2026-12-09 补齐与 AE2S 相同的 JitPack Release 安装入口；修复默认 publishToMavenLocal 空执行导致无产物，以及仓库 ZIP 遗漏 dev Jar。真实 Gradle 发布、四类 Jar/POM、隔离 HTTP 安装及缺产物/下载失败验证通过，4 文件 IDEA 全级零诊断且构建成功。入口为[验证记录](implementation-status.md#2026-12-09-jitpack-安装入口与开发产物修复)。下一步发布包含修复的新标签，等待 Release 仓库资产上传后请求 JitPack。

- 2026-12-09 修复发布时 Javadoc 错误解析 GeckoLib 内嵌源码的问题，显式限定项目与生成源码目录。原配置已在本机复现，开启文档 Jar 的完整本地 JitPack 发布和产物检查通过，IDEA 构建成功；extra.gradle 无新增诊断，保留两条既有警告。入口为[验证记录](implementation-status.md#2026-12-09-发布-javadoc-的依赖源码解析修复)。下一步重新运行远端 CI。

- 2026-12-09 接入 AE2S 1.1.3 的 TOP 绘制 API，工位进度和两侧 long 能源条使用 AE 构建器；原生配置及消息元素通过 AE ServiceLoader 注册，消息在原行插入。新增 ZS 探测注册、布局与绘制及五类样式包装。完整 build/Spotless、2,051 项测试、23 Java 本机 IDEA 全级检查及 17 份实际脚本通过，addon 已重编安装。入口为 [TOP API 与 ZS 示例](top-integration.md)及[验证记录](implementation-status.md#2026-12-09-ae-113-top-绘制与-zs-扩展)。下一步游戏内复验进度、能源条、参数本地化与可选依赖加载。

- 2026-12-06 按客户端实际字节码修复 PE 与 CMH 的回调顺序，保持控制器 geo 渲染；相同结构不再重发几何，普通数据单独同步。结构检查复用发现结果、按时间片执行并响应方块变化，6,740 坐标离线对比由 48 片降至预热后 6～9 片。修复静态页拒绝服务端初始声明导致的全部 JEI 隐藏，研究箭头改用 AE 充能器纹理；空转测试配方已移除，经批准迁移了对应测试控制器。完整 build/Spotless、2,048 项测试、实际脚本和 addon 通过，16 Java 本机 IDEA 全级零诊断。入口为[验证记录](implementation-status.md#2026-12-06-世界-geo-闪烁结构检查和-jei-注册修复)、[结构规则](structures.md#2026-12-06-世界模型与复查更新)和[JEI 初始声明](jei.md#2026-12-06-静态页面与初始声明)。下一步完整启动复验世界模型、放置和破坏响应、配方显示及研究箭头。

- 2026-12-06 修复 geo 纹理单元与绑定缓存不同步、继承光照数组导致的错纹理及黑色绘制。世界模型统一等待成型，周期检查遇临时时间不足继续执行，成型预览隐藏方块的线框与选中高亮。完整 build/Spotless、2,043 项测试、实际脚本与 addon 验证通过，梦之能量核心实际资产离屏渲染及普通/映射分批绘制像素对照通过。入口为[显示规则](structures.md#2026-12-06-geo-显示与结构复查)和[验证记录](implementation-status.md#2026-12-06-geo-纹理成型状态与预览线框修复)。下一步完整重启后复验放置、自动搭建、拆块、补块与两种预览。

- 2026-12-06 修复 ZS 控制器放置时扫描器与源 codec 不同导致的崩溃，统一多域与独立池的初始绑定，工位延后取得同一源对象。修复网络 ownership 重复保存绑定及 ME 示例缺失 blockstate。实际装配/扫描/恢复专项、完整 build/Spotless、2,042 项测试和 17 份脚本验证通过，addon 已安装。入口为[装配规则](crafttweaker.md#配方作用域与控制器装配)和[验证记录](implementation-status.md#2026-12-06-zs-控制器装配与网络声明修复)。下一步完整重启复验控制器及 geo 显示。


- 2026-12-06 ZS 开发启动改用完整 CT 718 包，合并重复元数据后再重映射。preinit 材料查询与渲染脚本类型声明已修正，示例 addon 已安装。17 份实际脚本编译/字节码校验、97 项核心行为及完整 build/Spotless、2,038 项测试通过。入口为[运行依赖与脚本校验](crafttweaker.md#开发运行依赖与脚本字节码)和[验证记录](implementation-status.md#2026-12-06-zs-启动类加载与示例脚本修复)。下一步完整重启客户端复验实际加载。


- 2026-12-06 ZS 增加 AE 物品文本及自定义组件注册。CustomTexts.register 直接接入 AE 注册表，开放显示、JSON 和网络编解码回调；Buffer、控制器与 TOP 文本采用 AE TextComponents。入口为[文本组件](text-components.md)与[验证记录](implementation-status.md#2026-12-06-ae-自定义文本的-zs-接口)。下一步复验双端脚本注册、物品名称本地化及自定义消息保存重进。


- 2026-12-06 Java 机器、配方和配方池支持按事件类注册，ZS 增加对应直接方法及事件、结果、原生文本包装。控制回调直接返回成功、暂停或失败结果。自定义包提供 Java 类型化注册及 ZS 缓冲区、收发和主线程回调。入口为 [类型化事件](recipes.md#类型化配方事件与原生消息)、[自定义网络包](script-packets.md) 和 [验证记录](implementation-status.md#2026-12-06-类型化事件原生文本与自定义包)。下一步复验不同客户端语言、控制器文本交互和双端脚本包收发。

- 2026-12-06 结构检查保留首个不匹配单元的世界坐标，控制器和 TOP 同步显示。嵌套与最少段数失败保留位置，可选段结束不提示错误，成型成功后清除。入口为 [位置提示](structures.md#首个不匹配位置) 和 [验证记录](implementation-status.md#2026-12-06-结构首个不匹配位置)。下一步游戏内复验放错、逐个修复及转向后的坐标。

- 2026-12-05 机器和配方事件、库存自选消耗、随机数量及结束产物快照已接入 Java 和 ZS。TOP 补充每进程并行、实际 FE 和耗时。下一步在 AE 发布绘图 API 后接入图形并进行游戏内复验。[配方调用时机](recipes.md#运行事件实际产物与库存输入)、[AE 接口提案](top-integration.md#建议-ae-开放的-top-完整接口)、[验证记录](implementation-status.md#2026-12-05-配方实际结果机器事件与-top-信息)。

- 2026-12-04 TOP 信息通过 AE2S `TooltipProvider` 和 ServiceLoader 接入，默认显示机器状态、线程/活进程、并行、最多六条进度及 ME 状态；能源仓显示两侧独立 long 数值。公开 API 直接采用 AE 的采集与正文回调，按机器类型或方块实体追加/替换，机器采集经过安全边界并发布 NBT 快照。完整构建、Spotless、2,015 项测试及本机 IDEA 定向构建通过，11 Java 全级零诊断。入口：[TOP 注册与方法示例](top-integration.md)、[验证记录](implementation-status.md#2026-12-04-基于-ae-探测-api-的-top-兼容)。下一步完整重启后复验默认信息、自定义追加/替换、潜行时间、混合能源大数量及无 TOP 加载。

- 2026-11-27 默认 JEI 正文只自动生成时长和 FE 数值，材料说明只写入槽位 tooltip；删除动态匹配提示与语言键，清理空候选、通用修饰器及内部 ID 正文。五组催化材料示例已完成一次性行为核对，临时校验类已删除。完整构建、Spotless 和 2,002 项测试通过，6 Java 与 2 语言本机 IDEA 全级零诊断。入口：[文本规则](jei.md#2026-11-27-正文与材料提示)、[验证记录](implementation-status.md#2026-11-27-默认-jei-正文与槽位提示)。下一步完整重启后复验示例正文高度和槽位 tooltip。

- 2026-11-27 材料仓、ME 材料仓及样板总成在每个槽位绘制前后恢复默认纹理单元、GUI 亮度、白色和物品光源，修复 GL 状态残留导致后续背包模型发暗的问题。独立离屏 OpenGL 三项像素对照、Java 25 离线完整构建、Spotless 及 2,002 项测试通过，4 Java 本机 IDEA 全级零诊断，文档无新增诊断。入口：[渲染规则与复验](gui-parity.md#2026-11-27-槽位渲染状态污染)、[验证记录](implementation-status.md#2026-11-27-gui-槽位渲染状态恢复)。下一步完整重启客户端，对照资源槽与玩家背包中的同种方块，复验数量、悬停和拖动物品。

- 2026-11-25 生存模式拆卸支持在采掘回调中移除方块，避免仓室及同类方块卡住队列。见[施工说明](structure-tools.md#2026-11-23-施工动画与全服预算)及[验证记录](implementation-status.md#2026-11-25-拆卸等待采掘回调完成)。

- 2026-11-25 构建器拆卸前主动使机器控制器变为未成型，原版同步处理后启动白壳，任务结束前暂停自动成型检查。见[施工说明](structure-tools.md#2026-11-23-施工动画与全服预算)及[验证记录](implementation-status.md#2026-11-25-拆卸前取消控制器成型)。

- 2026-11-24 搭建和拆卸按本次工作量褪色，5,000 格以内整体淡去，更大任务按约 3,000 格一段，时长统一为 12 tick。见[施工说明](structure-tools.md#2026-11-23-施工动画与全服预算)及[验证记录](implementation-status.md#2026-11-24-按施工格数褪色)。

- 2026-11-24 拆卸结束时在聊天框显示总用时。回收空间不足时保存余量，每隔 20 tick 重试，不生成掉落实体。见[施工说明](structure-tools.md#2026-11-23-施工动画与全服预算)及[验证记录](implementation-status.md#2026-11-24-拆卸计时与回收等待)。

- 2026-11-24 拆卸时整体变白，开场过渡后连续逆序拆组。见[施工说明](structure-tools.md#2026-11-23-施工动画与全服预算)及[验证记录](implementation-status.md#2026-11-24-拆卸整体变白)。

- 2026-11-24 搭建队列结束后在发起者的聊天框显示总用时。见[施工说明](structure-tools.md#2026-11-23-施工动画与全服预算)及[验证记录](implementation-status.md#2026-11-24-搭建总用时)。

- 2026-11-24 施工按面相邻方块分组，目标 500 格，最多 32 组。跨区块的同一组一起褪色。星穹观测站分为 27 个连通组，离屏满白一次提交，混合透明度两次。下一步在游戏内复验分组褪色和帧时。见[施工分组](structure-tools.md#2026-11-23-施工动画与全服预算)及[验证记录](implementation-status.md#2026-11-24-施工按相邻方块分组)。

- 2026-11-24 施工白壳合批，星穹观测站离屏满白由 76 次提交降至 1 次；施工改到 `START`，计入 `/forge tps` 的 `Overall`。服务端按 32 格和原版区块观看关系发送几何，返回只补变化区段，晚到旁观者只接收一次结束消息。Java 25 离线全量构建及本机 IDEA 检查通过。入口：[施工与复验](structure-tools.md#2026-11-23-施工动画与全服预算)、[渲染与发包实测](implementation-status.md#2026-11-24-施工渲染合批刻时与特效发包)。

- 2026-11-23 施工开场白线延长至 6–28 tick，拆卸收尾白线延长至 20 tick，施工结束提示独立显示 3 秒。入口：[施工动画](structure-tools.md#2026-11-23-施工动画与全服预算)、[验证记录](implementation-status.md#2026-11-23-施工线框与结束提示时长)。

- 2026-11-23 施工预算移入 `builder.cfg`，默认 10 ms，移除原批量格数和间隔。管理员可用 `/pe builder budget <毫秒>` 写入新值，或修改文件后用 `/pe builder reload`；执行中的队列从下一 tick 应用。星穹观测站锚点已注册水平四向，示例套装新增转向工具。入口：[预算与命令](structure-tools.md#2026-11-23-施工动画与全服预算)、[观测站复验](../run/README.md#星穹观测站)、[验证记录](implementation-status.md#2026-11-23-施工预算热修改与观测站转向)。

- 2026-11-23 外部主方块可显式注册四向、六向、二十四向。构建器、HEI、投影和方向工具共用朝向规则，固定锚点采用结构原朝向；二十四向可复用 AE 方块实体保存和同步。入口：[注册方法](structure-tools.md#外部主方块注册)、[方向工具](orientation-tool.md#两种模式与方向操作)、[方位信标](../run/README.md#方位信标)、[验证记录](implementation-status.md#2026-11-23-外部主方块旋转注册)。开发示例已更新，待游戏内复验朝向、施工及保存。

- 2026-11-23 施工按区段放置和褪色，流体最后放置。全服按队列操作实耗分配每 tick 的预算；延后的光照、邻居通知和特效发送独立处理。白线去掉共面接缝，发起者和旁观者都按完整结构范围做 32 格裁剪。外部主方块在构建器和 HEI 中可预览，搭建或拆卸由服务端成型回调决定。入口：[施工与复验](structure-tools.md#2026-11-23-施工动画与全服预算)、[外部主方块注册](structure-tools.md#外部主方块注册)、[星穹观测站](../run/README.md#星穹观测站)、[验证记录](implementation-status.md#2026-11-23-施工区段与放置预算)。下一步在同一存档复验施工吞吐、区段褪色、跨区块光照和旁观者同步。

- 2026-11-23 研究材料采用 AE 原生显示槽位：总览当前材料、详情材料与物品奖励及研究站材料使用客户端 InaccessibleSlot、AE 原生显示库存、槽位绘制与 tooltip；可见命中遵守缩放、滚动和弹窗，显示槽位阻止库存操作。JEI 直接复用 AE 自带包装转换，撤销本轮额外 ingredient 注册。27 项专项及完整 build/Spotless、1938 tests / 305 suites 通过；4 Java 本机 IDEA 全级零诊断及定向构建通过，文档无新增诊断。入口：[总览槽位](research-overview.md#点击与悬停规则)、[研究站显示](research-gui.md#正式界面)、[验证记录](implementation-status.md#2026-11-23-研究材料采用-ae-原生显示槽位)。实现完成，本地英文提交，不推送；下一步由用户重启复验材料原生显示、裁剪边界和 JEI 查询/书签。

- 2026-11-23 研究需求与总进度修复：总览详情仅显示一行有效研究站实际等级，名称删除“≥ N”，按钮与红框共用同一等级判断。总时间同时受材料开放比例和每项网络资源累计比例限制，快资源可先累计且不重复扣取，缺项为零时停止时间推进；总览与研究站显示统一，已有时间和支付记录保留。45 项专项及完整 build/Spotless、1935 tests / 304 suites 通过；10 Java 与 2 语言本机 IDEA 全级零诊断及定向构建通过，文档无新增诊断。入口：[推进规则](research-stations.md#定义与工作速度)、[总览条件](research-overview.md#点击与悬停规则)、[验证记录](implementation-status.md#2026-11-23-有效研究站需求与网络进度限制)。实现完成，本地英文提交，不推送；下一步由用户重启复验需求行及缺项/慢资源进度。

- 2026-11-22 配方池底层类型开放注册：RecipePoolType 改为按 ResourceLocation 注册的工厂类型，Java register/require 与 ZS poolType 查询同一注册表，支持 addon:custom；内置短名统一使用 prototype_eng 命名空间。注册和选择不读取来源，首次初始化才创建实际底层，冻结保留外部策略与准确配方，重复/未知 ID 及无效工厂结果明确失败。完整 build/Spotless、1930 tests / 304 suites、24 项专项、6 Java 本机 IDEA 全级零诊断及定向构建通过，文档无新增诊断。入口：[工厂注册与选择](recipe-imports.md#选择实际底层池)、[验证记录](implementation-status.md#2026-11-22-配方池底层类型开放注册)。实现完成，本地英文提交，不推送；外部模组在脚本选择类型前注册自己的工厂，未启动游戏。

- 2026-11-22 其他机器配方池扩展完成：新增 IC2 12 个、NC 19 个、匠魂 3 个、TC6 1 个和 Thermal 23 个独立 Java/ZS 池，总数 70，默认 44 个 SINGLE_INPUT、26 个 GENERAL，首次读取前均可切换。多工作模式分别建池，构造及配置不枚举来源，直接专有回调默认 null。新增非消耗存在条件用于模具和流体门槛，JEI 显示存在数量，样板只导入实际消耗；来源热量、本质、结构等条件按目录由宿主实现。完整 build/Spotless、1925 tests / 303 suites、178 Java 与 2 语言本机 IDEA 全级零诊断及定向构建通过；来源专项与全部 70 个 ZS 工厂、缺可选模组隔离通过。入口：[70 池目录与默认类型](machine-recipe-pools.md)、[非消耗材料](machine-recipe-pools.md#非消耗材料条件)、[验证记录](implementation-status.md#2026-11-22-其他机器独立配方池扩展)。本轮实现完成，本地英文提交，不推送；下一步由使用方按实际安装的来源模组绑定机器及专有条件，游戏注册与 JEI 由用户复验。

- 2026-11-22 普通配方与导入回调共用材料和能量编辑：RecipeBuilder/ZS Builder 支持四阶段材料追加与删除、按需求 ID 或全部顶层清空、四阶段 FE 调整及需求查询/替换/删除。fuzzy/dynamic 按整槽删除，随机输出保留剩余权重和 pickCount，未编辑方向、来源分配及事件保持完整；新定义和旧快照独立。完整 build/Spotless、1873 tests / 294 suites、5 Java 本机 IDEA 全级零诊断与定向构建通过，52 项专项含真实 ZS、材料/FE 事务及 NBT 恢复；文档无新增诊断。入口：[编辑方法与脚本](recipe-imports.md#编辑普通配方)、[验证记录](implementation-status.md#2026-11-22-普通配方输入输出与能源编辑)。本轮实现完成，本地英文提交，不推送；下一步由使用方在回调中使用新接口并更新 revision，游戏由用户复验。

- 2026-11-22 导入池创建回调与实际底层选择完成：各池直接定义参数，省略回调为 null，跳过回调专用数据构造及调用；熔炉保留原生 float 小数经验。熔炉、IC2 压缩/打粉、匠魂熔炼、NC 熔化默认 SINGLE_INPUT，其余七类 GENERAL，Java/ZS 的 poolType 方法允许首次读取前双向切换。单输入支持固定/模糊/动态主输入，辅助材料独立，冻结与 JEI 保留准确配方和外层池绑定。完整 build/Spotless、1865 tests / 293 suites、56 Java 本机 IDEA 全级零诊断及定向构建通过；真实 SDK 文档 Java 编译、非空回调缺可选模组隔离通过，既有文档诊断单独记录。入口：[回调签名与切换用例](recipe-imports.md)、[验证记录](implementation-status.md#2026-11-22-导入池独立回调与底层类型选择)。本轮实现完成，本地英文提交，不推送；下一步由用户按实际安装的来源模组复验配方注册与 JEI，未启动游戏。

- 2026-11-22 通用池公共配置与模组导入完成：所有池支持公共完整需求、材料、事件及配方设置；十二种来源分别提供按 modid 分包的 Java 具体池类和 ZS create，实例独立、首次访问初始化、专有上下文与 boolean 筛选。冻结保留具体类型/准确配方/机器绑定，IC2/Thermal 稳定排序，ZS 注册延迟建立 codec。完整 build/Spotless、1848 tests / 291 suites、82 Java IDEA 全级零诊断及定向构建通过。入口：[独立池与用例](recipe-imports.md)、[接口](recipes.md#配方池接口与简单配方索引)、[验证记录](implementation-status.md#2026-11-22-通用配方池配置与独立模组导入池)。阶段已完成，使用方按来源映射配置温度/本质等实际需求并维护 revision；未启动游戏，本地英文提交，不推送。

- 2026-11-22 单输入配方池支持独立公共辅助输入：Java `withAuxiliaryInputs(List<GenericStack>)`、ZS `.auxiliaryInputs(Resource[])` 为全池设置普通 START 材料，后续追加注册自动应用；候选匹配及其数量上界仍只按原主输入。辅助材料沿普通事务处理并行倍率、同键累计、来源分配和缺料等待，JEI 与样板包含完整材料。完整 build/Spotless、1817 tests / 282 suites、11 Java IDEA 全级零诊断与定向构建通过；文档既有诊断已单独记录。入口：[配方池](recipes.md#配方池接口与简单配方索引)、[ZS](../api-zs-reference.md#选择配方池)、[验证记录](implementation-status.md#2026-11-22-单输入配方池公共辅助材料)。阶段已完成，使用方按文档配置辅助材料并更新需求变更对应的 revision；未启动游戏，本地英文提交，不推送。

- 2026-11-18 研究总览支持按钮切换自动/手动布局，仅手动允许拖动，切回自动立即重排；全部导出一次保存所有分页。队伍调试按钮完成或遗忘全体成员的全部普通研究，保留奖励记录。正式命令统一为 `/pe research edit [玩家名]`、`/pe research reload`、`/pe structures reload`、`/pe scheduler ...` 和客户端 `/pe preview ...`。完整 build/Spotless、1803 tests / 281 suites、21 Java 与 4 语言 IDEA 全级零诊断及定向构建通过；HTML 脚本语法通过，既有诊断单独记录；29 Java addon 已编译安装。入口：[编辑规则](research-overview.md#编辑模式)、[命令要求](development-spec.md)、[验证记录](implementation-status.md#2026-11-18-总览布局队伍调试与统一命令)。下一步由用户完整重启复验布局切换与全部导出、队伍批量完成/遗忘和新命令；未启动游戏，本地英文提交，不推送。

- 2026-11-18 修复研究总览 tooltip 过小和鼠标遮挡：恢复总览缩放矩阵后，按原生 GUI 字号和坐标绘制。同步移除开始研究提示、服务端入队/状态投影、站点材料汇总与推进的数据库阶级限制；非手动研究仍要求网络中心与等级合格的研究站，下载/导入按各自规则检查数据库。1796 tests / 280 suites 全通过，12 Java 本机 IDEA 全级零诊断及定向构建通过；Gradle build 使用本轮验证脚本，仅排除既有 Mixin 未使用 import 的格式检查，未修改该文件。入口：[开始与提示](research-overview.md#点击与悬停规则)、[站点筛选](research-stations.md#逐项支付与材料汇总)、[验证记录](implementation-status.md#2026-11-18-研究设备条件与悬停提示修复)。下一步由用户重启客户端复验 tooltip，以及二级站配一级库/无库时的开始和推进。

- 2026-11-18 研究总览改用服务端目录：登录及变更时同步可见分页与布局，单项详情按需读取；三种可见模式会沿前置传递，空页隐藏，分页按 `priority` 升序。奖励组按注册类型编解码并独立绘制，组合自动分行，示例包含自定义展示。“野外物资”存档已确认 13 个片段，四叠主背包物品均存在；领取后同步真实背包槽，未修改存档。完整 build/Spotless、1794 项测试、44 Java 和 2 语言本机 IDEA 全级零诊断与定向构建、29 addon Java、15 ZS 和 97 项核心检查通过，addon 已安装。入口：[总览](research-overview.md#研究内容分页文件与同步)、[奖励](research-rewards.md#展示类型与同步)、[验证记录](implementation-status.md#2026-11-18-服务端研究目录与奖励组展示)。下一步由用户重启复验联机可见性、编辑保存和客户端背包更新。

- 2026-11-18 修复单人队伍读档身份漂移：默认/未入队的单人玩家按 UUID 组个人队，加入实际 FTB 队后切换；普通研究完成时向全体当时队员写个人等级，当前队按成员最高值聚合。旧空分片按规则清理，仅迁移有明确归属的旧等级与队列，保留事务及不明记录。完整 build/Spotless、1780 tests/276 suites、本机 IDEA 19 Java 全级零诊断与定向构建通过。入口：[存档规则](research-persistence.md#单人队伍与已完成研究)、[验证记录](implementation-status.md#2026-11-18-单人队伍身份与个人研究持久化)。本地现有世界的研究目录不在原路径，未覆盖实际存档；由用户完整重启后复验当前世界的完成/退出/重进。


- 2026-11-18 公开 API 与最新实现核对完成：按用户已修复后的 `1f57d52` 源码逐节核对 Java/ZS 文档，补齐研究内容/分页/视角/管理员会话及准确保存时机，纠正结构预览方法归属和 JSON 写入保证；补充数量捕获、子需求/续取、外部网络工作及二项采样入口。2 份 Java 示例与 1 份新包装的研究站片段、3 份文档 ZS 真实 SDK 编译通过，附加 2 份核心脚本执行得到 97 PASS；IDEA 增量构建成功。4 份文档全级检查错误均 0，既有警告分别记录，文档目录 Java 被 IDE 排除的结果未计为零。48 本地链接与代码围栏检查通过。入口：[API](../api.md)、[ZS 参考](../api-zs-reference.md)、[本轮证据](implementation-status.md#2026-11-18-公开-api-与最新实现核对)。本轮无剩余文档任务，既有游戏复验沿下一条检查点由用户执行；本地英文提交，不推送或启动游戏。

- 2026-11-18 研究后续修复与增量保存完成：总览保存分页/平移/缩放，勾框与顶部斜纹对齐 HTML，材料统一剩余可用/剩余需消耗并封顶；研究站手动队首改查实际贡献者背包。普通进度 dirty 到世界 Save，玩家/队伍/单笔操作分别分片，只替换变化记录，pending redo/校验/迁移保留原物品事务屏障，无新增外库。修复逐字节压缩文件写、整数 tick 舍入停滞及奖励/数据库输出 NBT 写穿；旧世界唯一坏奖励片段已备份并精确恢复。编辑指令支持管理员给指定在线玩家开启本次会话。完整 build/Spotless、1776 tests/275 suites、22 Java IDEA 全级零与定向构建、28 addon Java、15 ZS/97 核心检查通过，4 语言末次复检缺口补齐，addon 已正常安装。入口：[增量存档](research-persistence.md)、[总览](research-overview.md)、[实施证据](implementation-status.md#2026-11-18-研究视角材料口径与分片保存)。下一步用户完整重启复验材料、视角、奖励、渲染、多人编辑授权和世界保存重进；未启动游戏，不把 IO 探针当游戏性能验收，本地英文提交不推送。

- 2026-11-17 研究示例与总览右键编辑完成：新增 HTML 的十四项研究、六项复杂场景和二阶站/库，25 项始终由 Java 注册，标准 CT 入口补至三页三十项；42 新 JSON 已精确纳入版本管理。编辑模式右键添加空分页、搜索已注册研究移入当前页、编辑 data/游戏语言覆盖 JSON；手动页按右键位置新增且允许重叠，自动页重排。修复暂未注册成员保存丢失、缺基础文件时语言假保存及隐藏成员跳转。完整 build/Spotless、1753 tests/274 suites、28 addon Java、15 ZS/97 核心检查与 IDEA 定向构建通过；7 src Java 全级零诊断；4 语言曾全级通过，末次两份正式语言提示语复检因 MCP 离线未取得结果，3 run Java 因排除无法检查。addon 已正常安装且 SHA-256 一致。入口：[编辑规则](research-overview.md#编辑模式)、[研究示例](../run/scripts/README-research-overview.md)、[实施证据](implementation-status.md#2026-11-17-研究示例与总览右键编辑)。下一步用户完整重启，复验右键菜单/分页保存/手动落点/自动排列/语言编辑、示例推进和既有研究站队列边界；本地英文提交，不启动游戏或推送。

- 2026-11-17 研究站悬停崩溃修复：报告鼠标恰在三项队列下边界，原生槽位命中外扩 1 像素使索引误为 3。队列和材料列表改精确半开命中，队列高亮/点击/提示共用索引；未改名称缓存或布局。完整 build/Spotless、1751 tests/274 suites、修改 Java IDEA 全级零诊断和定向构建通过。客户端关闭后 27 Java addon 已正常编译安装，目标与产物 SHA-256 一致，上一轮占用问题已解除。入口：[实施证据](implementation-status.md#2026-11-17-研究站队列下边界悬停崩溃)、[研究站 GUI](../src/main/java/com/circulation/prototype_eng/client/gui/GuiResearchStation.java)。下一步用户完整启动复验空/三项/满队列边界和间隙，再继续研究总览复验；本地英文提交，不启动游戏或推送。

- 2026-11-17 研究总览正式实现与截图返工完成：玩家/数据库/管理员入口、客户端内容与图标、R 测试按键、队列/研究/奖励/遗忘、选择返回及编辑导出已接入。独立 1536×864 全屏参考画布修复游戏缩放和拖动跳动，修正圆槽剔除、短文字误变省略号、封闭边框及正文滚动轨道；右上显示分阶已存/总容量、中心与最高研究站，删除冗余需求/单站上限/重复提示，并通过 JEI 公开接口隐藏叠层。完整 build/Spotless、1751 tests/274 suites、27 addon Java、15 ZS/97 核心检查及 IDEA 构建通过；39 src Java 与 2 语言全级零诊断，4 run Java 被排除并以真实 SDK 编译验证。入口：[总览](research-overview.md)、[实施证据](implementation-status.md#2026-11-17-研究总览正式实现与截图返工)、[演示复验](../run/scripts/README-network-demo.md)。下一步用户退出占用 addon 的游戏，执行 `run/prepare-tests.ps1` 安装后完整启动复验；当前 addon 已编译但未替换，不把 HTML/静态核对当作游戏验收。21 JSON 已纳入本地英文提交；不启动游戏或推送。

- 2026-11-17 自适应二项概率采样完成：1 并行直接一次随机判断，小批量直接累加或随机位计数，其余按均值使用反演/BTRD；删除泊松近似与高斯表，整批成功次数、同步/切片及重试保持一致。循环外分派和中心快速接受已接入，旧直接试验开关限制为 64。隔离完整 build/Spotless、1747 tests/272 suites 及最终 41 项专项通过，5 Java IDEA 全级零诊断和定向构建通过；本机百万并行微基准约 50–54ns。入口：[概率规则](recipes.md#概率随机输出与检查点)、[实施证据](implementation-status.md#2026-11-17-自适应二项概率采样)。实现已本地提交 `9b9996d`；验证目录因应用主检出保护保留，后续开发显式使用 `F:/new/PrototypeEngineering`。下一步用户按现有启动流程复验 1 并行、百万并行和概率输出容量，保留主仓研究界面工作。

- 2026-11-16 研究站按钮预览差异修正：四按钮统一 AE 背景和 13 像素高，箭头 8×8、文字内容高 6，固定基线及底边；禁用时整颗淡化，保留浅色文字。Java 已 IDEA 格式化、全级零诊断，编译/Spotless、2 项现有研究站展示测试及 IDEA 定向构建通过。入口：[改版要求](device-gui-redesign.md#研究站)、[实施记录](implementation-status.md#2026-11-16-研究站按钮预览差异修正)。下一步用户复验按钮、禁用/悬停及点击；本地英文提交，保留 AGENTS.md。

- 2026-11-16 研究总览预览与客户端内容规则：全屏画布、AE 亮色配色与贴图，玩家与数据库接口两个构造；滚轮缩放、拖动平移，研究方块点击展开并在右侧弹出详情和操作按钮，左上角显示分页、队列与当前研究；编辑模式由详情的研究按钮立即完成研究，长按研究拖动后自动记录坐标，导出覆盖分页文件。研究名称、文字、图标、分页与布局改由客户端 `research_content` JSON 提供，`data` 基础文件由语言目录覆盖，图标按 `kind` 注册解析。本轮只有 HTML 和文档，代码未改。入口：[设计说明](research-overview.md)、[预览](previews/research-overview.html)、[实施记录](implementation-status.md#2026-11-16-研究总览预览与客户端内容规则)。下一步用户审核预览，确认后实现客户端内容加载与图标注册、总览界面、数据捕获、编辑命令，并接入数据库“选择研究”；本地英文提交，保留 AGENTS.md 用户修改。

- 2026-11-16 数据库正式界面完成：384×290 的已存列表、滚动与二次确认移出、下载/导入共用操作槽和完整背包已接入，使用 AE 按钮及既有灰紫配色。选择研究按钮按要求点击无操作，研究总览与选择返回待后续实现。完整构建、1740 tests/272 suites、Spotless 与 IDEA MCP 构建通过；9 Java、2 语言文件全级零诊断，1858 class 服务端调用检查零发现。入口：[数据库 GUI](research-gui.md#数据库界面)、[默认数据库](data-centers.md)、[实施记录](implementation-status.md#2026-11-16-数据库正式界面)。下一步用户复验实际画面与槽位操作；本轮本地英文提交，保留 AGENTS.md。

- 2026-11-15 GUI 文档与源码核对：当前共有 13 个直接继承 AEBaseGui 的正式界面类；研究站、网络中心、计算机已接入专用容器与默认入口，计算机仅概览/组件两页。数据库已有预览、操作后台和自定义下载/导入 JEI，专用 GUI 与研究总览尚未实现；其余研究页面继续延缓。旧四列材料预览、计算机三页及数据库后台待实现记录按历史时点阅读。入口：[当前核对表](implementation-status.md#2026-11-15-gui-文档与源码核对)、[机器 GUI](machine-gui.md)、[研究 GUI](research-gui.md)。下一步仍为中心“每格”说明、计算机更换组件后的 FE 状态处理和游戏内复验；数据库正式界面待预览审核。本次 8 Java 的 IDEA MCP 均拒绝分析，错误/警告/弱警告未知，未作游戏验收。五份文档已更新，暂存因 `.git/index.lock` 写权限被拒而失败，尚未本地提交。

- 2026-11-15 存档与内部同步清理完成：移除固定 Version/Schema 的读写和拒绝分支、普通 Map/Set 重复键检查、机器数据同步的临时去重集合及渲染分片 Count。30 生产 Java、13 测试 Java 已 IDEA 格式化并全级零诊断，1738 tests/271 suites、Spotless、完整构建和 MCP 构建通过。入口：[审查](defensive-programming-audit.md)、[API](../api.md)、[实施记录](implementation-status.md)。此前 V7/V6 的数字限制已删除，未增加历史字段迁移。下一步处理用户追加的中心每格说明与计算机更换组件后的 FE 状态问题。

- 2026-11-15 服务端调用客户端方法的问题已修复：五种物品名称改用公共侧翻译，机器槽位操作改用实际开放状态，群系名称直接读取 AT 公开字段；补齐 GUI、JEI、预览、数据包接收和演示展示入口的客户端限定。完整 `build`、1739 tests/271 suites、Spotless 与 IDEA MCP 构建通过；29 主 Java 全级零诊断，3 run Java 被 IDE 排除并通过 27 Java 演示包编译。入口：[调用规则](../api.md)、[实施记录](implementation-status.md)。下一步由用户重跑独立服务端启动，并复验物品名称、槽位操作和群系条件。

- 2026-11-15 结构控制器测试偶发失败已修复：测试夹具的时间片与整体超时对齐，由工作量决定让出，避免默认 5 毫秒时间片打断发布状态断言。临时延迟对照完成，原库存保持、下一 tick 重试及预算断言保留。完整默认 `build`、1739 tests/271 suites、Spotless 与 IDEA MCP 构建通过，修改的 Java 全级零诊断。入口：[实施记录](implementation-status.md)、[结构控制器测试](../src/test/java/com/circulation/prototype_eng/machine/ControllerStructureUpdatesTest.java)。下一步继续内部 FE 场景的游戏复验。

- 2026-11-15 内部 FE 与外部限速分离完成：控制器、计算机、研究站及普通/并行配方按缓存扣能，内部产能按剩余空间写入；Forge 和自动传输保留外部限速。中心删除每格并发说明，计算机需求行显示内部可供 FE，实际消耗单独显示。29 Java、2 语言文件 IDEA MCP 全级零诊断，1739 tests/271 suites、完整构建、Spotless 与 MCP 构建通过。入口：[能源 API](../api.md#仓室读写与容量)、[计算机](computers.md)、[实施记录](implementation-status.md)。下一步用户完整重启，复验一级能源仓缓存足够时双组件 64 FE 扣费及外部限速。

- 2026-11-15 存档与内部同步清理完成：移除固定 Version/Schema 的读写和拒绝分支、普通 Map/Set 重复键检查、机器数据同步的临时去重集合及渲染分片 Count。30 生产 Java、13 测试 Java 已 IDEA 格式化并全级零诊断，1738 tests/271 suites、Spotless、完整构建和 MCP 构建通过。入口：[审查](defensive-programming-audit.md)、[API](../api.md)、[实施记录](implementation-status.md)。此前 V7/V6 的数字限制已删除，未增加历史字段迁移。用户追加的中心说明与计算机 FE 问题已由后续内部能源修订处理。

- 2026-11-15 设备界面收尾修复：修正研究站队名查询、无权限显示、材料/资源悬停偏移、按钮重叠与滑块；网络中心改用 AE 滑块并在行数变化时重新布局；计算机页签与滚动条随提示条移动，状态配色补全；文字统一按原字号截断。10 Java 与 2 语言文件 IDEA MCP 全级零诊断，完整构建 1742 测试/271 suites 通过。入口：[改版说明](device-gui-redesign.md)、[实施记录](implementation-status.md)。下一步用户完整重启复验三个界面；当时记录的 3 个持久化测试失败已由后续存档清理处理。

- 2026-11-15 提交署名清理完成：删除 4 个提交中的 Claude 共同作者署名，重写对应提交及 3 个后续提交；文件树、作者、提交者和时间逐项校验一致，全引用历史无相关署名。实施记录中的预览提交引用已更新为 `424e281`。入口：[验证记录](implementation-status.md)。下一步继续既有功能复验；清理记录本地提交。

- 2026-11-15 演示包启动异常已处理：用户日志中的 `ComponentType(..., Collection)` 缺失来自 run/mods 内 11 月 14 日的旧 addon；上一轮使用 `-SkipInstall` 编译，没有替换运行包。本轮执行 `run/prepare-tests.ps1`，27 Java 重新编译并成功安装，安装包与产物 SHA-256 一致，字节码调用当前 `List` 构造器。入口：[实施记录](implementation-status.md)。下一步用户完整启动客户端复验；本轮未修改 Java 或启动游戏。

- 2026-11-15 数据库下载与导入修订完成：右侧共用持久输入、输出槽并切换操作，默认存盘按物品接口直接处理、不注册；JEI 只生成自定义下载与自定义导入页面。空盘下载支付来源 1 级并编码 1 级，导入每份累加 1 级并返回空盘，费用按队伍实际下降显示，云端写库保留独立 API。完整构建、1742 测试/271 suites、Spotless、IDEA MCP 构建通过；59 Java 已格式化，57 项目 Java 和 2 语言文件全级零诊断，2 run Java 被 IDE 排除并通过真实 SDK 编译，27 Java addon/15 ZS 通过。当时的 V7/V6 格式数字限制已由后续存档清理删除。入口：[预览](previews/data-center.html)、[GUI 要求](research-gui.md#数据库界面)、[下载与导入](research-downloads.md)、[实施记录](implementation-status.md)。下一步用户审核数据库 GUI，再实现正式界面；本地英文提交。

- 2026-11-15 三设备正式界面改版完成：研究站采用材料五列图标格、顶部工作量和参与站数、状态标签及队列卡片；网络中心采用数字框、16格并发条和资源利用率条；计算机采用异常提示条、三张数据卡、文字页签和组件卡片。9Java已IDEA格式化、全级零诊断、定向编译和Spotless通过。全仓构建受其他会话研究下载JEI改动影响，完整结果未通过。入口：[改版说明](device-gui-redesign.md)、[研究站](previews/research-station.html)、[网络中心](previews/network-center.html)、[计算机](previews/computer.html)、[实施记录](implementation-status.md)。下一步用户完整重启复验画面、滚动、悬停和按钮；本地英文提交，保留其他工作区修改。

- 2026-11-15 数据库界面重新设计：旧预览已删除。新预览左侧显示已存研究，选中后二次确认移出；右侧研究下载通过“选择研究”打开研究总览选择目标（DATABASE_AND_ITEM / ITEM_ONLY 可选，specialOnly 不可选），材料槽、箭头和输出槽完成下载，附完整玩家背包。不提供下载到数据库、云端等级对比或研究盘导入。736/320px、总览选择、移出、槽位交互和六种状态已检查，无脚本异常或横向溢出。入口：[预览](previews/data-center.html)、[GUI要求](research-gui.md#数据库界面)、[验证记录](implementation-status.md)。下一步用户核对；正式实现前需补数据库移出写入与权限、确定槽位归属并提供研究总览入口；本地英文提交，保留 AGENTS.md 用户修改。

- 2026-11-15 研究站材料网格预览已更新：固定四列图标，右下角显示当前可用/剩余需求，悬停显示名称及完整数量；其余区域沿现状。736/320px、队首切换和多行滚动已检查，无脚本异常或横向溢出。入口：[预览](previews/research-station.html)、[GUI要求](research-gui.md)、[验证记录](implementation-status.md)。下一步用户核对后接入正式 Java 材料区、简写缓存和悬停索引；本地英文提交，保留 AGENTS.md 用户修改。

- 2026-11-15 ME 样板镜像与内存卡完成：内存卡潜行右键样板总成保存位置，普通右键镜像绑定；右键另一总成复制配置并按 AE 原生规则支付、录入样板。镜像没有 GUI，按加载事件缓存来源，机器读取不查目标TE；共用库存身份、分区、context和observer，重绑/卸载撤销旧令牌。完整构建、1736测试/271 suites和MCP构建通过，13Java已格式化/全级零诊断。入口：[方块与内存卡](block-registration.md#me-样板镜像与内存卡)、[API](../api.md)、[验证记录](implementation-status.md)。下一步用户完整重启复验内存卡、样板录入和模型；本地英文提交，保留 AGENTS.md 用户修改。

- 2026-11-15 API 复核与文档更新完成：清理预算/patch/属性/联网开关的原始类型包装、缓存命中分配、拒绝结果分配、属性和研究重复遍历、保存前后整表检查。Java/ZS 文档与示例已同步最新签名及只读要求。完整构建、1727测试/269 suites、MCP构建、27 run Java/15 run ZS及2文档Java/3文档ZS通过；59Java已格式化/全级检查，58份零诊断、1份文档示例被IDE排除并以真实SDK编译。入口：[API](../api.md)、[ZS参考](../api-zs-reference.md)、[审查](defensive-programming-audit.md)、[验证记录](implementation-status.md)。下一步由用户完整重启复验；本地英文提交，保留 AGENTS.md 用户修改。

- 2026-11-15 全项目复审与 Mixin 简化完成：清理重复非空断言、集合/NBT 复制、遍历与临时对象，快照及绑定按版本复用。10项 Mixin 删除5项，3项改用公开 API、2项改用现有 AT；生产 clone 仅剩模型烘焙的一处，控制器保持24种预烘焙朝向。完整构建、1728项行为测试、MCP构建、27 Java addon 和15 ZS通过。520 Java已格式化/全级检查，503份零诊断、CTM保留5 ERROR/1弱警告、16份run被排除。入口：[审查](defensive-programming-audit.md)、[Mixin](mixins.md)、[验证记录](implementation-status.md)、[API](../api.md)。下一步用户完整重启复验；本地英文提交，保留 AGENTS.md 用户修改。

- 2026-11-15 计算机与研究站文字布局修正：计算机状态栏统一纵向位置，组件列右对齐，空组件提示居中，未成型原因不再重复；并发仅显示实际供给。研究站删除标题队伍 ID 与重复空状态，名称、等级及状态保留各自宽度。5 Java 已 IDEA 格式化及全级零诊断，MCP 构建、Gradle compileJava/processResources/Spotless 通过。入口：[计算机](computers.md)、[研究 GUI](research-gui.md)、[验证记录](implementation-status.md)。下一步由用户完整重启复验空闲、缺料及运行界面；本地英文提交，保留 AGENTS.md 用户修改。

- 防御检查、复制与循环清理完成：删除 StrictNbt、重复 codec/索引、Optional 和多余数组/集合/NBT 复制；969 个 List 增强 for 改为索引，API 要求常数时间随机访问。生产数组 clone 只保留两处共享模型顶点变换。1735 tests/269 suites、完整 Gradle build、Spotless、IDEA MCP 构建、27 Java addon 和 15 ZS 脚本通过。451 Java 已格式化/全级检查，449 份零诊断、1 份 CTM 保留 9 条依赖 ERROR、1 份 run 被排除；生成 addon 未安装。入口：[审查](defensive-programming-audit.md)、[实施进度](implementation-status.md)、[API](../api.md)。下一步由用户复验游戏行为，保留 AGENTS.md 用户修改，本地提交。

- 2026-11-14 研究站正式界面与时间/材料/网络进度已实现。逐种材料等权付款、多站加速、共享预算最低优先级、出队保留进度与 AE 行增量同步已接入。1781 tests/270 suites、Gradle build 和 IDEA MCP 构建通过；74 Java 已格式化，72 项目文件全级零诊断、2 run 被排除。Java addon 和 15 ZS 脚本编译通过，安装因目标 jar 被占用未完成。保存版本为世界 V6、队列 V3、手动 V2，旧版本未迁移。入口：[研究站](research-stations.md)、[GUI](research-gui.md)、[实施进度](implementation-status.md)。

- 用户追加要求：完成上述阶段提交后，逐项复查 b72090aacf2896c25c82c1b15135dcf0f95df30e 之后所有新类和改动，移除无实际必要的防御检查、复制和对应测试。明确包含 StrictNbt.requireKeys 的字段白名单检查。最近两个中文提交信息必须重新提交为英文，新增代码注释必须使用英文；消息和项目文档继续使用简体中文。本轮已完成，详细处理与最终验证见最新实施记录。

- 2026-11-14 构建器供电纠正：撤销误加的工具电量、充电、能量卡与传输耗电；独立绑定继续使用，配置页保留一个原生量子桥卡槽和奇点槽，主界面尺寸不变。工具提示用 AE 原生绿/红色显示已链接/未链接。入口[结构工具](structure-tools.md)，5Java已IDEA格式化且全级零诊断，构建证据见[实施进度](implementation-status.md)。下一步用户复验绑定、卡片/奇点装卸及链接提示；本地提交，AGENTS.md用户修改保留。

- 2026-11-14 构建器回收完成：使用AE开关同时控制取料及物品/流体回收；无磁铁卡过滤，未入网部分交回背包/容器，余物在玩家脚下。流体优先阶段完成后再挖方块，清障建造可继续放置；仓室延迟库存沿本次玩家回收。入口[结构工具](structure-tools.md)，验证见[实施进度](implementation-status.md)。10Java已IDEA格式化并全级零检查，针对性测试和构建通过。下一步用户重启复验AE可用/无电/满仓、容器余量、保护事件、流体顺序及脚下掉落。本地提交，不启动游戏或推送。

- 2026-11-14 计算机配方展示精简完成：JEI移除箭头及其间距，材料提示仅“每份”，资源行仅“每份资源名：数量”；控制器删除供给配方页、专用状态数组和配方定义/状态/进度同步，保留概览与组件两页。入口[计算机](computers.md)、[JEI](jei.md)。10Java已本机IDEA格式化与全级零检查，MCP构建、针对性测试和Gradle build（复用已完成测试）通过，详见[实施进度](implementation-status.md)。下一步用户重启复验两页布局、JEI简短文案与无箭头显示。本地提交，不启动游戏或推送。

- 2026-11-14 计算机单位换算、纯输入配方与网络设备事件完成：按缺口向上取整、尽量支付完整份数，不足一份不参与；转换仅供本机。纯输入复用普通START/TICK/END、时长与保存，事件修改候选资源，下一tick结算。各设备可查询同队快照并修改资源、并发、速率和FE倍率。GUI等宽面板、左右对齐、紧随资源的FE行及进度增量同步已修正。入口[计算机](computers.md)、[网络设备事件](network-events.md)、[API](../api.md)。45Java已IDEA格式化，43项目文件全级零、2run被排除；1869测试/272 suites和完整build、MCP构建通过，15真实ZS脚本通过。27Java addon生成待安装，客户端仍运行；下一步退出后执行run/prepare-tests.ps1安装，重启并重新放置已更新revision的演示计算机，复验GUI/JEI和费用。详细证据见[实施进度](implementation-status.md)。

- 2026-11-14 计算机正式GUI、JEI与设备样式：获批三页预览已接入384×242无背包界面，AE2Button切换概览/组件/供给配方，真实费用与供给状态沿AE自定义包增量同步。运算仓tooltip复用仓室格式，中心使用原像素外框和1像素白色内框。实际Java计算机四组件需要2500冷却/96 FE，冷却供给0，停供原因已确认。入口[计算机](computers.md)、[获批预览](previews/computer.html)、[JEI](jei.md)，验证和提交见[实施进度](implementation-status.md)。下一步用户重启复验正式界面、缺料/缺FE提示、滚动及JEI材料检索。

- 2026-11-14 中心状态与运算仓样式修正：缺电中心保留INSUFFICIENT_POWER诊断，GUI分别显示能源不足、未成型、队伍无效、暂无中心与状态未就绪，未再统一误写未生效；示例中心生效需4 FE/t。运算仓使用与其他仓一致的带色Computation-LvN方块名称/GUI标题，资源标题居左、槽位起点26/24；示例IO组件红石贴图改为redstone_dust。11Java经IDEA格式化/全级检查全零，完整1863测试/271 suites、MCP构建、27Java addon安装和15脚本检查通过，证据见[实施进度](implementation-status.md)。当前游戏已退出，用户当时的具体停用原因未取得运行态证据；下一步完整启动查看新的原因提示并复验标题/槽位。本地提交，不启动游戏/推送。

- 2026-11-14 run网络演示补齐：独立net_demo中心/计算机/研究站/数据库及普通负载机，三种计算组件、三条供给配方、两条无需研究的负载配方，六种外部资源含分数数量。`/pe_examples kit network`领取整套材料，原build/charge和扩展net-stock可搭建、供能、投物品与水/岩浆；入口[演示操作](../run/scripts/README-network-demo.md)。27Java addon已编译安装，15真实ZS脚本及既有核心行为检查通过；6份run Java经IDEA格式化/全级检查请求，均被IDE排除，MCP主项目构建通过，证据见[实施进度](implementation-status.md)。下一步用户完整启动，复验中心六行/滑块、占用变化、组件全停/配方独立供给与恢复；本地提交，不启动游戏/推送。

- 2026-11-13 网络中心GUI与资源增量同步完成：按[获批HTML](previews/network-center.html)实现无背包显示屏，384×162～242，超过5行本地滑块。资源无注册/默认类型，double/R2D按单例身份，addTo累加，并发独立整数。最终采用资源自己的AE PacketWritable固定展示包，后续只同步索引与变化的占用/上限double，归零移除、新容器完整基线，稳定时无更新包；已删除未提交的TextComponent数组方案。入口[网络资源](network-resources.md)、[API](../api.md#资源展示包与增量同步)。1863测试/271 suites与完整build、MCP构建、27Java addon和13脚本编译通过；198份src Java已IDEA格式化/全级检查，197份全零、1份未实际改动CTM测试保留18条IDE依赖解析错误，6份run被排除。证据见[实施进度](implementation-status.md)。下一步用户实机复验滚动、数量变化/归零及重开恢复；本地提交、不启动游戏/推送。

- 2026-11-13 默认数据库控制器完成：可继承DataCenterController组合现有持久存储，DataCenter接口角色及Java/ZS工厂已接入；原等级/容量、下载、自动升级和磁盘规则保持，活动库继续占1份优先并发，无普通配方工位或业务tick，GUI延缓。入口[数据库](data-centers.md)。5Java经IDEA格式化/逐文件检查，4主/测试全级零、1run被排除；完整1864测试、MCP构建、25Java addon与13脚本SDK编译/97核心断言通过，证据见[实施进度](implementation-status.md)。下一步用户实机复验数据库入网、存储/下载/导入及退出重进恢复；本地提交，不启动游戏/推送。

- 2026-11-13 计算机与运算仓完成：默认可继承 ComputerController、双方法 NetworkComputer 接口、四级共享运算仓及紧凑GUI/像素纹理已接入。组件消耗不足时全部组件供给停摆，配方独立继续，内部资源不外泄。启动需其他设备先提供1并发；计算机/研究站/活动数据库优先于普通设备，可收回普通租约，同条件使用持久UUID。供给变化在同tick生效，保留已消费量。入口[计算机与运算仓](computers.md)，49Java已IDEA格式化/逐文件检查，46主/测试全级零、3run被排除；完整1864测试、MCP构建、24Java addon与13脚本SDK编译通过，证据见[实施进度](implementation-status.md)。下一步用户实机复验仓IO/界面、组件费用及退出重进并发恢复；计算机GUI延缓，本地提交，不启动游戏/推送。

- 2026-11-13 网络中心线程额度与供给定义：中心增加 Java/ZS 的 threadCapacity，只有活动中心贡献供给并沿原规则收费；默认向量构造一次复用。删除资源类型 maxPerTickValue、单物品THREAD最多1及研究站类型速率上限，物品和自定义计算机的供给均由开发者定义；默认倍率消除不必要的百万倍中间乘法。API与示例已迁移，见[计算资源](network-resources.md)、[网络中心](network-runtime.md)、[API](../api.md#研究与计算网络)。完整1859测试、IDEA构建、23Java addon及13脚本编译通过；18Java已格式化，17主/测试全级零、1run被排除。证据见[实施进度](implementation-status.md)，下一步用户实机复验中心并发与自定义供给；本地提交，不推送或启动游戏。

- 2026-11-13 研究站控制器、设备耗能与普通控制器联网默认：新增 ResearchStation 接口及无配方/无业务 tick 的默认控制器；研究移除单站限额，推进取网络供给、各站速率之和及剩余需求的最小值。研究站实际推进时结算 FE，中心生效时结算 FE，同 tick 不重复。普通控制器共同基类读取 controllers.cfg 默认 false，Java/ZS 可显式覆盖；专用角色保留。真实玩家新放置的物理机器即使离线也保存所有权。Java/ZS 示例与 [API](../api.md#控制器是否需要网络)、[网络中心](network-runtime.md)、[研究站](research-stations.md)同步，无 HTML/GUI。36Java经IDEA格式化，33主/测试全级零、3run被排除；1859测试、完整构建、MCP构建、23Java addon和13脚本编译通过，证据见[实施进度](implementation-status.md)。下一步用户实机复验成型/读档、队伍许可、速率及FE；本地提交，不推送或启动游戏。

- 2026-11-13 网络中心控制器：新增NetworkCenter等级接口与默认NetworkCenterController，直接使用通用机器生命周期，不继承多线程/跨配方控制器、不创建配方工位/费用组件、不登记机器业务tick。沿现有结构检查和网络唯一活动中心选择；Java/ZS示例均为控制器上方铁块、等级1。只处理控制器，未制作HTML/GUI。入口[网络中心控制器](network-runtime.md#网络中心控制器2026-11-13)，验证见[实施进度](implementation-status.md)；后续界面等待用户逐项要求。

- 2026-11-13 按用户要求移除全部现有研究相关GUI：研究/队列/奖励/数据库/遗忘与管理员页面、专用容器/入口/同步/图标注册/文案与测试删除；后台研究能力保留。研究GUI恢复为延缓实现，后续仅按用户逐项要求处理。入口[研究GUI状态](research-gui.md)，删除范围与必要验证见[实施进度](implementation-status.md)。此前研究GUI已完成或待验记录已撤销。

- 2026-11-13 再次全仓复审与统一提交：修复BlockPos Map普通构造器漏复制；清理结构临时坐标、归并排序重复缓冲、分组/样板全表扫描、每帧NBT字符串及剩余Frozen包装，改为Javadoc只读交接。1105份Java均已通过IDEA MCP格式化并逐份检查：1076全级零、5份CTM仍有IDE依赖解析诊断、24份文档/run被排除；完整Gradle build的1883项测试全通过，MCP build及21Java addon编译安装成功。入口[复审](defensive-programming-audit.md#2026-11-13-再次复审与统一格式化)、[集合契约](blockpos-maps.md)，最终证据见[实施进度](implementation-status.md)。本次按用户授权统一提交，日志严格为`Clean and Spoless code`；下一步读取最新实施证据，实际画面/游戏行为由用户复验。不启动游戏、不推送。

- 2026-11-13 构建器六开关与实际策略已接入：完整材料需求/等待材料补充、完整空间需求/忽略世界流体、ME取料/自动AE合成三组；三项从属开关在客户端和服务器校验前置，关前置时清除从属开启状态。严格空间只认空气（可选择将世界流体视为空气），关闭则用原采掘/保护事件挖掘占位；缺料等待保留当前位置，补料后继续，不等待则跳过。直接复用结构选择工具20×13开关及21×14底框阴影，24组完整像素对照全相等；标签和tooltip显式分行。入口[工具布局](structure-tools.md#2026-11-13-构建器预检me与外部结构)，证据builder-policies/见[实施进度](implementation-status.md)。独立17项测试和本轮IDEA全级通过；整仓构建仍受其他进行中的接口重构影响。下一步用户重启复验六开关/前置、草和石块挖掘、世界流体、等待后补料及AE确认；本地提交、不推送/启动游戏，背景与暂存保留。

- 2026-11-13 分组按钮按自动IO基准修正：保留自动IO全部源码、states及40张仓室底图，仅给普通分组增加原底图同款固定底框/阴影，生成42×16三态专图；分组y49与IO y13/31等距。240组中心外像素对照差异0，展开面板无色按钮也复用。入口[隔离组控件](block-registration.md#颜色与样板隔离)，证据hatch-button-consistency/见[实施进度](implementation-status.md)。2Java本机IDEA errorsOnly:false全级零及MCP构建通过，独立输出Gradle build/Spotless与既有4交互测试通过；下一步用户重启复验三态。只本地提交，不推送/启动游戏，保留原重命名/暂存及其他修改。

- 2026-11-13 大小写重命名启动崩溃：用户日志的旧MeResourceHatchBlock来自run/mods/pe_visual_examples-1.0.0-dev.jar，旧Jar为11-12产物，主工程和示例源码已改ME；Windows按旧大小写找到新class后触发JVM wrong name。重新导出当前开发类路径，删除示例一处已移除RewardItemProtection检查，21Java重编译并安装成功；65class/383个PE引用严格大小写均匹配，无旧Me类名。证据stale-example-classpath/见[实施进度](implementation-status.md)。下一步用户重新启动复验；后续主API/类名改动先run/prepare-tests.ps1更新独立addon，直接runClient不会编译它。未启动游戏，示例目录IDEA被排除不可分析，主类全级零/MCP构建通过，本次增量本地提交，原重命名/暂存保持。

- 2026-11-13 构建器底图配套修正：按截图要求，右侧材料树底色/收口与按钮底色/边框分区；下方按钮区直接复用扫描器结构导出区浅底色和2px框角/阴影，保持按钮y154/177、原384×228界面及384×256纹理。树裁剪/输入/平移高度同步136，PNG差异仅右侧x190..377/y145..202，其余像素不变。入口[工具布局](structure-tools.md#2026-11-13-构建器预检me与外部结构)，证据builder-gui-background/见[实施进度](implementation-status.md)。业务功能沿2964ab1；底图分区取代上一条“仅29像素/树144”的首版布局，用户重启复验实际框线、底色和按钮。未启动游戏/推送，现有背景和暂存保持。

- 2026-11-13 构建器批准范围已接入：四按钮放右侧原面板内部、进度条上方，原384×228尺寸保持，树裁剪/输入同步缩至144，底图仅清除29像素旧坐标图标。齐料/位置预检、准确缺料与本次跳过、严格当前规划、ME物品/流体取料及原生缺料合成确认、整轮匹配隐藏/自动取消投影、builder.cfg间隔/批量、流体格命中/图标/每格1B样板、普通外部Java/CT锚点注册均已接线。14项新增行为/真实ZS编译，工作树1996 tests/283 suites及独立候选1994 tests/282 suites全通过，28Java+2语言本机IDEA全级零、MCP指定构建成功。入口[当前构建器](structure-tools.md#2026-11-13-构建器预检me与外部结构)，证据builder-expansion/见[实施进度](implementation-status.md)。下一步用户重启复验按钮上方位置、缺料门槛/跳过、有效无线终端取料、AE确认后补建、完整投影取消、3格流体3000mB导入及外部锚点；本轮不自动替代/推进层，不新增TileNBT写入/合成后自动恢复；本地提交、不推送/启动游戏，背景及现有暂存保留。

- 2026-11-13 自动构建器与NovaEngineering-Core只读对照完成：ME物品/流体取料、缺料AE确认队列、整批缺料报告/齐料门槛、库存候选自动选择/保留合法已有块、障碍策略、自动投影层推进、构建速率配置及普通外部方块结构适配仍有差距；DE五配置档案为次要便利项。动态段数、库存/流体搭建、排序、暂停/拆卸已有；30秒投影和绑定操作沿用户明确要求，不改回Nova。本次实际工具两边都不写TE NBT，PE另缺整组世界高度预检。逐项来源和边界见[构建器对照](builder-nova-audit.md)，证据builder-nova-audit/见[实施进度](implementation-status.md)。下一步由用户确认扩展范围；仅审查文档本地提交，未改生产源码/启动游戏/推送，原背景及暂存保留。

- 2026-11-12 创造物品栏入口补齐：注册事件已有，但缺少独立PE创造页，84内置方块分散原版REDSTONE、3工具在TOOLS。新增PrototypeCreativeTab（原型工程/Prototype Engineering），图标注册后懒取orientation_tool；6类构造入口统一页，继承的Java/CT示例控制器及扩展并行组件自动纳入。原生ItemBlock.getCreativeTab委托block、AE getSubItems及创造SEARCH沿正常枚举，未复制物品清单。8Java和2语言本机IDEA全级零、compileJava/processResources/定向Spotless及MCP build通过。入口[创造页](block-registration.md#创造物品栏)，证据creative-tab/见[实施进度](implementation-status.md)。下一步用户重启后翻到“原型工程”页及创造搜索复验，未启动游戏或推送，背景和原暂存保留。

- 2026-11-12 隔离组选择器截图反馈：ME资源仓/样板总成的handleAeMouseWheelInput在delta=0前因expanded返回true，AE AppEngClient每个MouseInputEvent.Pre都调用该入口并取消true，导致点击/松开永不到达palette。本轮先检查真实滚轮再拦截展开面板；普通/ME面板与按钮局部禁depth写入/测试和lighting，保存恢复depth、mask、blend函数/开关，修槽物品遮挡及透明帧白像素。普通9×9中心从(2,2)铺满，悬停/按下跟随0/1/2px；ME原9×9不改，原PNG保持。中英提示改隔离组/Isolation group，各17名字独立本地化，中文“隔离组：红/无色”。4项交互（含原生WidgetContainer全部17选择）、定向Spotless、5Java本机IDEA全级零及MCP构建通过。入口[隔离组控件](block-registration.md#颜色与样板隔离)，证据isolation-palette/见[实施进度](implementation-status.md)。boundary_cross审查确认cross_1–4显式fixed(1)，整机4并行和每配方线程上限1为不同约束，未改示例。下一步用户重启复验选择/穿透及全部hover/pressed效果，未启动游戏或推送，背景及原暂存保留。

- 2026-11-12 CPU工作中退出重进后无法发放样板：确认为本仓库`MEPatternAssemblyBlockEntity.entry`仅用对象身份匹配；AE2S 1.1.1读档会独立解码任务样板，原生提供者按定义相等识别。本轮保留原实例槽优先，补完整AEItemKey定义匹配，合并判断/倍数预检/实际push共用修复；8项既有存储与恢复回归、定向Spotless、本机IDEA错误/警告/弱警告全零及MCP构建通过。入口[样板总成](block-registration.md#样板总成)，证据pattern-cpu-reload/见[实施进度](implementation-status.md)。下一步用户在CPU尚有待发放工作时退出重进，确认继续供料；未启动游戏或推送，背景及原暂存保留。

- 2026-11-12 仓室基底CTM/按钮透明与玻璃光照：64仓室/123基底与机械壳双向连接，native邻接/转角/遮挡，原图与324叠加面不变；epoch懒缓存避开CTM同LOWEST事件排序。颜色小框0/1/2px色块位移、ME大框固定，修局部透明混合白条。六玻璃补非fullCube与neighbor brightness，保留零opacity和碰撞箱。7专项、完整工作树1981 tests/278 suites及独立候选1979 tests/277 suites全通过，Spotless与MCP build成功；GUI/玻璃Java本机IDEA全级零，3个CTM Java仍有IDE未同步compileOnly的解析诊断，实际javac/Gradle通过。入口[方块与GUI](block-registration.md)、[实机步骤](../run/scripts/README-me-assemblies.md)，证据hatch-casing-ctm/、color-button-press/、decorative-glass-light/见[实施进度](implementation-status.md)。未启动游戏/附加JVM/推送，真实atlas/GL仍由用户复验。

- 2026-11-12 颜色按钮样式拆分：普通仓室显式HATCH（states原14×14）；ME输入/输出/接口及样板总成显式ME（io_mode原17×18），分别恢复默认位置、色块和点击/无色选择范围，不再共享小框尺寸。现有3项交互测试覆盖两种样式并通过，Spotless通过；6Java本机IDEA errorsOnly:false全级零，纹理文件未改。入口[方块与GUI](block-registration.md)，证据color-selector-styles/见[实施进度](implementation-status.md)。机械外壳基底跨仓室连接需求同步处理中。

- 2026-11-12 GUI二次纠正与分层渲染：恢复自动IO原14×14图/位置，只改颜色小框与20张材料仓挂耳；逐图清除x20旧竖线，白名单外像素不变。ME共用普通HatchScrollbar，内轨x175/y25与98、相同像素平滑/按轨拖动。真实LightUtil定位CTM发光BLOCK格式无normal、HEI快路径转ITEM补零且忽略shade，PE方块物品经公开marker改走原生Forge逐面渲染，保留模型/纹理。9专项、完整工作树1978 tests/277 suites及独立候选1976 tests/276 suites全部通过，Spotless通过，14Java本机IDEA全级零、MCP build成功。入口[方块与GUI](block-registration.md)、[实机步骤](../run/scripts/README-me-assemblies.md)，证据gui-model-correction/见[实施进度](implementation-status.md)。本轮未启动游戏/附加JVM/推送；实际GL及此前库存反向现象留实机复验，不宣称全局光照已修复。

- 2026-11-12 GUI/模型截图反馈修复：催化剂一次release一次结算、物品真实ItemStack取放；模式左键松开循环/右键AE选择器，乘除逐槽跳过不可改项。统一17×18工具条/居中标题/限宽分行，新增独立disabled滚动条；AEKey/JEI/预览局部恢复light0/1及光照状态。30个CTM面接本模块47状态类型，恢复90张原sheet、独立16px基础面；并行控制器沿机械控制器placement/full/24向及原模型。34专项、完整工作树1976 tests/277 suites及独立候选1974 tests/276 suites全零，Spotless通过。20个Java本机IDEA全级零；新CTM2Java受IDE尚未导入新增compileOnly影响，诊断非零，实际Gradle编译/native邻域及资源验证通过。入口[方块与GUI](block-registration.md)、[实机步骤](../run/scripts/README-me-assemblies.md)，证据gui-model-feedback/见[实施进度](implementation-status.md)。需用户完整重启复验原生GUI、光照、CTM/透明面和放置方向；未启动游戏/推送，按精确增量保留背景及原暂存。

- 2026-11-12 其余Mixin逐项审查：删除MinecraftPreviewGuiMixin、GuiScreenPreviewMixin及PreviewScreenGuard/retired/blocked全局界面接管；预览只管理本身AE子页打开/关闭/返回，tooltip由自有GUI或Forge公开接口绘制。保留10项（2通用+8客户端），逐项实际消费者及理由见[Mixin审查](mixins.md)。原24项导航测试保留4项真实返回键/客户端队列行为，撤去20项旧守卫模拟流程。完整1970 tests/274 suites、Spotless、JAR/reobf、MCP build通过；7个修改Java及其余9个Mixin本机IDEA全级零，产物无删除类。证据remaining-mixin-audit/；未启动游戏/开子代理/推送，原暂存及其它对话保留。

- 2026-11-12 奖励交付移除全局保护：删除11个玩家/库存/护甲/掉落物/漏斗/网络Mixin及全局交互事件，取消光标专用存档和重生库存搬运；奖励发放器直接创建并注册RewardItemEntity，仅该实体持有待确认物品，确认后恢复普通掉落物行为。下载COMMITTED恢复只核对原扣料记录，不冻结玩家或要求库存永久等于after。1990项/274 suites与Spotless通过，18Java本机IDEA全级零，MCP build及独立JAR检查通过（2通用+10客户端Mixin，无11个旧class）。入口[奖励交付](research-rewards.md)、[下载](research-downloads.md)，证据reward-local-delivery/。其余Mixin按用户补充继续审查；未启动游戏/开子代理/推送，其他对话和原暂存保留。

- 2026-11-12 JEI重复皮肤入口移除：按用户要求直接删除`JeiVisuals.Fluid`与`FluidSkin`，不保留弃用枚举、尺寸别名或转发兼容层；资源槽直接使用`JeiSlot`与通用AEKey皮肤。全仓正式/测试/示例/ZS无旧入口引用，build -x test含Spotless通过，Java本机IDEA全级零、MCP定向构建成功；JAR及两套开发输出无旧内部类。本轮只删除声明并同步说明，验证证据见[实施进度](implementation-status.md)，入口[JEI外观](jei.md)。

- 2026-11-12 未使用纹理清理：以模型/元数据、实际Java/ZS调用及动态GUI/公开JEI枚举为消费者，740PNG删除305、保留435；JEI191→62，删除流体/气体槽68、旧能源尺寸40、连接箭头15及plaid覆盖6。资源槽统一使用通用AEKey皮肤，重复的Fluid/FluidSkin入口已删除。另删无引用CTM导出图100、旧GUI69、旧方块纹理6及扳手发光备用1；实际模型/CTM/Bloom和GUI状态资源保留。完整build含Spotless与1994 tests/275 suites全零、本机Java MCP全级零及指定文件build成功；JAR和两套开发输出均无305项残留。入口[JEI外观](jei.md#原生装饰皮肤和候选布局2026-11-09-续作)，证据见[实施进度](implementation-status.md)。下一步用户重启复验通用资源槽和装饰/结构GUI；未启动游戏/推送，背景及原暂存独立保留。

- 2026-11-12 装箱回调检查：材料单格/整类选择和构建树分段改用fastutil `ObjectIntBiConsumer`，JEI换行宽度直接接收int，快照测试改用`BooleanSupplier`。编译器AST覆盖1078份main/test Java，只保留统一任务执行器所需的`StructureWork`布尔Supplier；规则与原因见[分配检查](allocation-performance.md)。相关50项测试、Spotless和MCP build通过，3个修改生产Java、2个直接调用方及1个测试Java的IDEA全级诊断均0；字节码确认调用参数为int。证据primitive-callbacks/。本轮仅本地提交，其他对话同文件修改和原暂存保留。

- 2026-11-12 结构预览子界面类型修正：`GuiStructurePreview<C extends AEBaseContainer>`直接继承`AEBaseGui<C>`，父界面构造器接收`AEBaseGui<C>`；独立入口明确返回`GuiStructurePreview<ContainerStructurePreview>`。导航和Mixin只使用有界通配符，不再固定AEBaseContainer或使用原始类型。既有24项导航回归及Spotless通过，4Java本机IDEA全级零、MCP构建成功。入口[结构GUI](structures.md)，证据preview-subscreen-types/。下一步用户复验父页返回和槽位恢复；未开子代理、启动游戏或推送，其他对话改动及暂存独立保留。

- 2026-11-12 ME仓室GUI纹理返工：截图指出首版擦除框宽度套用错误，造成mix图右边框缺损和半列升级栏、资源图自动IO按钮残片。10张新增图均从原始`prototypemachinery/textures/gui`或`导出/gui`逐文件恢复后重做；资源图、mix图、样板图分别按原分辨率独立擦除，白名单外像素与原始纹理一致。5张sprite/palette atlas全部像素按原图恢复；item命名输入/接口图改为`gui_resource_bus.png`/`gui_resource_io_bus.png`并更新GUI引用。Gradle build -x test含Spotless及最终MCP定向构建通过，GUI引用Java本机MCP全级零；中途并行预览编译错误已由其负责线程修复，未代改其源码。10张资源及JAR显示一致，旧item资源名无残留。逐图对比与像素清单见`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/gui-artwork-repair/`，入口[纹理规则](block-registration.md)。需用户重启检查真实纹理上传和GUI绘制；未启动Minecraft/推送，本轮目标外既有背景及暂存保持。

- 2026-11-12 控制器库存：固定槽数默认0或ToIntFunction<MachineInstance>动态返回，无回调按固定值，范围0..16。真实4×4原生槽位、关闭格前景白色覆盖/服务端拒绝、缩小保留物品、TE保存/正常掉落以及读取遍历入口均接通；Java与ZS说明已补。完整1994 tests/275 suites及Spotless通过，16Java本机IDEA全级零、MCP构建成功。入口[机器GUI](machine-gui.md#控制器库存)、[实施进度](implementation-status.md)。下一步用户复验真实物品存取、关闭重开、存档/掉落和白色覆盖；未启动游戏/开子代理/推送，原背景和暂存保留。

- 2026-11-12 样板槽隔离修正：开启后每槽以总成身份/槽号独立扫描，脱离总成颜色；只共享本总成催化剂和外部未分区无色库存，不能拼别槽、借其他总成催化剂或有色普通仓。普通无色默认值和未隔离模式颜色分组保持。显式partition保留并规范为透明色，恢复兼容原有色槽标识且不切换槽位。红/蓝/无色真实供料与存档恢复用例及完整build共1991 tests/274 suites全零、Spotless通过；3个修改Java本机IDEA全级零，MCP指定文件构建成功。入口[颜色规则](block-registration.md#颜色与样板隔离)、[样板验证](../run/scripts/README-me-assemblies.md)，证据见[实施进度](implementation-status.md)。下一步用户重启验证三种颜色均逐槽隔离、催化剂和无色供料；未启动游戏/推送，背景和原暂存保留。

- 2026-11-12 run示例补齐：新增6台ME机器/5池/9配方，以及从实际注册表生成的连接纹理全方块结构；每种正式PE方块27格，附Java/ZS并行组件。`/pe_examples build ctm_gallery 0 80 0` 搭建，`/pe_me_examples gallery-check/gallery-list` 核对覆盖及展台坐标；ME材料包/真实加工样板/颜色和标记命令已接入。21个addon Java编译安装、13脚本SDK编译和97核心断言通过，MCP主工程构建成功；6个修改run Java被IDEA排除，诊断为unknown，未修改IDE设置。入口[ME与连接纹理示例](../run/scripts/README-me-assemblies.md)、[run入口](../run/README.md)，详细证据见[实施进度](implementation-status.md)。下一步用户完整重启客户端验证真实ME/PAT和CTM/Bloom；未启动游戏/推送，原背景与暂存保留。

- 2026-11-12 排序与集合容量：ResourceLocation直接参与排序，清单校验及同步/预算化要求排序一致；动态候选复用namespace/path字符游标。全仓构造清单含1758正式源码入口，360余处按来源数量、槽数、解码长度或常见6项预分配；31个有序AE数量表改用可指定容量、实现AEKey2LongMap的fastutil实现。独立提交源码完整1961测试通过；包含并发功能的工作树1976项有4项失败，撤去本轮改动对照全部复现。修改Java本机IDEA全级检查及MCP构建、定向Spotless通过；原暂存及并发功能保留。入口[分配规则](allocation-performance.md)、[实施进度](implementation-status.md)，证据collection-capacity/；未启动游戏/开子代理/推送。

- 2026-11-12 枚举缓存完成：22个重复读取的本库枚举公开 VALUES，序号解码/遍历及示例统一复用；外部优先原生缓存，无公共缓存的4类集中到 ExternalEnumValues。必须复用 VALUES，禁止修改共享数组。57Java本机IDEA全级零、MCP指定文件build、编译及独立改动Spotless通过，run示例javac通过。全量24项失败在撤去本轮改动的隔离对照中全部复现，详见[实施进度](implementation-status.md)及 enum-values/test-comparison.json；最新MCP构建受另一对话尚缺的 MEPatternAssemblyBlockEntity 阻塞；并发新样板容器的3处枚举调用待该组源码完成后复查；并发仓室内容与用户暂存保留，未启动游戏/推送。

- 2026-11-12 方块/ME总成已完成源码与全量验证：15个AE装饰方块（含素面外壳）、4个通用ME总成及5阶独立染色并行控制器，共24项；物品/气体/流体专仓继续弃用。ME目标补足、无限输出、36槽可配置样板页、五模式、AE2S合并输入/PAT远程返回与全资源仓颜色隔离已接通。真实供料回执/持久化UUID用于锁归属，恢复后按原颜色/分区重新绑定当前结构。完整build含Spotless为1987 tests/274 suites全零；65Java本机MCP全级零，提交候选独立验证及最终MCP构建见[实施进度](implementation-status.md)。入口[方块与ME总成](block-registration.md)、[Java/ZS API](../api.md)，证据`C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261112/me-assemblies/`及同级me-gui/decorative-blocks/parallel-controller。下一步为用户客户端复验GUI、ME网络、CTM/Bloom；未启动游戏或推送，保留背景与原暂存。

- 2026-11-12 [Java/ZS API 文档](../api.md)与[ZS 使用参考](../api-zs-reference.md)保留在仓库根目录，按用户提供的 AE2S 示例改写为功能说明、参数解释和使用示例，Java/ZS各分调用与扩展部分。文中3段Java、7段ZS均通过实际编译器，两文档本机IDEA全级零；示例脚本未执行。22个API文档链接及代码围栏检查通过；文档已本地提交`2877f19`供用户核对，后补研究builder参数和资源包操作说明；记录见[实施进度](implementation-status.md)。

- 2026-11-12 AE资源包插入：输入/输出/混合仓GUI均按完整AEKey和long数量解包，普通点击、数字键/双击和Shift快移接通；部分接受保留余量包，mixed快移在input完全拒绝后才尝试output，不占预留容量。34项定向测试、Spotless、build -x test及MCP build通过，4Java本机全级零。需求由用户明确授权的单个子代理实现，主线程复核后精确本地提交，不推送；尚未启动客户端验证原生包ItemStack与GUI。入口[仓室](hatches.md#AE-资源包插入)，证据与限制见[实施进度](implementation-status.md)。

- 2026-11-12 测试精简：清点277个测试Java/1963项，针对静态数学及重复覆盖候选核对实际断言；删除方向旋转的抽象恒等式测试及已被四边形渲染测试覆盖的twist映射测试，保留用户可见方向约定和真实交互/渲染测试；GUI数字格式的8×1000重复断言缩为8线程各执行一次完整边界检查。没有按名称批量删掉事务、并发、持久化等独立行为覆盖。完整 `build --rerun-tasks`：1961 tests/270 suites，失败/错误/跳过0，Spotless通过；三修改Java IDEA `errorsOnly:false` 全级零，MCP build成功。详见[实施进度](implementation-status.md)；背景和暂存保护记录不变，未开子代理/推送/启动游戏。

- 2026-11-12 集合复制/顺序流审查：AST覆盖746正式Java/初始1000候选，64个stream和21个toList入口已清零（原无parallelStream）。组件/宿主/扫描器、库存单key/全量、网络不可变向量、资源窗口、团队/黑名单、结构重载与客户端成员表按图/存储/成员变化缓存；绘制/Bloom队列移交并复用，骨骼估算仅cache miss冻结key，frustum无锚点整表构建，研究定义排序移到freeze，移除私有builder/分页的重复复制。必要外部输入/真实工作账本/变化事实/排序及故障隔离保留，不能宣称剩余复制全在冷路径。完整Spotless/build1963tests/270suites全零，66Java本机MCP全级零、MCP build通过。详见[分配与复制审查](allocation-performance.md)，证据collection-allocation-audit/；未新增镜像测试/启动游戏/开子代理/推送，原背景和暂存保留。

- 2026-11-12 共享仓室边界核实：内置仓室复用同一物理StorageContext；库存按context去别名，资源/FE按共享锁/revision/预留结算，调度已有shared-affinity传递串行。新增真实双控制器共仓/重复别名/四策略流程验证：两台均选2并行、仅一台足额执行，另一台不付款不推进；第一台失去结构后共享仓室仍可用，补料后第二台继续。49专项/7suites及Spotless/build通过，修改test本机MCP全级零、MCP build通过；本轮未改运行语义。注意库存建议并非全局配额，准入未长期持有物料，仍可超额选中后等待，不承诺公平分摊；设计建议与源码依据见[共享仓室](storage-redesign.md#共享仓室的并发与并行边界2026-11-12)。证据shared-hatch-audit/；未开子代理/启动游戏/推送，原背景与暂存保留。

- 2026-11-12 单输入不限输出/JEI动态布局：SimpleRecipePool.Entry改为完整outputs列表（可为空），保单输出便捷重载、原AEKey/long输入索引、freeze/CT/codec。自动选择SingleInputRecipePage，一个输入常驻、输出最多24组/页；通用页每侧最多16组，按当前真实数量动态网格，仅绘实际槽框，箭头居中、说明接在材料区后，同池按最大需要量测。翻页撤旧原生槽/同步坐标与FE，不累加tooltip；索引和样板保持完整。参考MMCE布局原则，保PM资产/自定义和外部页优先。52专项及完整1962tests/270suites全零，10Java本机MCP全级零及MCP build通过。入口[JEI](jei.md#2026-11-12-单输入多输出与动态材料布局)、[简单池](recipes.md#配方池接口与简单配方索引)；证据single-input-multi-output/。未开子代理/启动游戏/推送，原背景/暂存保留；实际GL和鼠标/样板操作待用户重启复验。

- 2026-11-12 JEI候选实机反馈：嵌入侧栏使用最终原生槽坐标，复用真实ingredient、不再每帧清空重建，pick暂空不永久缓存。左键改当前cell、右键整类替换清旧local，操作提示接原生物品tooltip；R/U/书签和只读BOM浏览保留。HEI InputHandler接收已取消Forge事件且先检索ingredient，故新增client-only Pseudo入口Mixin先交现有准确draw/owner/token及release桥。Spotless/build -x test、本机6Java＋配置＋两语言全级零和MCP build通过；未新增/运行测试。入口[JEI](jei.md)，证据jei-material-input/，需用户完整重启复验新Mixin；未启动游戏/推送，原背景与暂存保留。

- 2026-11-12 跨配方统一批次：按Σ原时长×最终并行/Σ并行向上取整，START改数量后首TICK前重算，封闭整机宿主成员不补入，共同速度/进度/END；TICK输入和输出均相同才合批，不同组保留到下一批。固定IO、FE及PN数值原总量沿共同时间精确分摊，尾差随批次UUID/时长/并行/路径保存，阻塞TICK/END共同补偿。原planner/lanes和owner门不变，GUI只改真实进度分母。完整Spotless/build1960tests/270suites全零，18Java本机MCP全级零及MCP build通过。入口[跨配方批次](cross-recipe-batches.md)，证据cross-recipe-batch/；新增三项真实行为回归，无静态镜像测试。未开新子代理/启动游戏/推送，原背景/暂存保留。

- 2026-11-11 默认GUI截图反馈：背景裁去原图第二页空线框；标题只显示一次，删除正文/标题/预留图案的重复tooltip，线程行只补全配方ID、有效并行及截断原因。结构仅显示formed的未成型/已成型，不读取临时processing gate显示检查中；执行模式/四策略不进入玩家正文或tooltip。同步删除10个无用枚举及中英各10键，保留作者调度配置。Spotless/build -x test及MCP build通过，两Java＋两语言本机MCP全级零。入口[机器GUI](machine-gui.md)，证据controller-gui-cleanup/；未新增或运行测试、未启动游戏/推送，原背景/暂存保留。

- 2026-11-11 异步配方策略/组合池：按用户默认FULL_ASYNC，另有ASYNC_SCAN/ASYNC_WORK/SYNCHRONOUS，Java/CT/保存/GUI接通；候选worker批量并发＋main复核准入，stock空库存不建Process。多线程优先上次真实完成ID，失败同预算回发现，单项PP上界避免百万线性probe；跨配方下一pass无复制轮转。实际多池Selection组合缓存16/worker冷编译，保child策略/全局priority/宽松bound/freshness，纯库存beginMatch与CT Pool.combine保准确codec。work fixedlane/原coordinator，shared affinity串行、独立组重叠，明确owner-only PN账本保main/纯kernel并发；独占claim真实退出归还及中断/异常回归。完整Spotless/build1957tests/270suites全零，459枚举key无缺，45Java＋两语言本机MCP全级零、MCP build通过。入口[配方执行策略](recipe-execution-policy.md)，证据async-recipe-policy/及各专项。原背景/暂存保留，未启动游戏/推送，总体Goal暂停。

- 2026-11-11 无用lang清理：7枚举删除92个无调用常量，中英各删104键（含4旧无等级仓室＋8旧预览键）。正式各438、示例各94；455枚举键无缺，77真实生成键和38个JSON/脚本间接枚举逐项保留，四语言无重复/不对称。完整Spotless/build1928tests/264suites全零，7Java＋两语言本机MCP全级零及MCP build成功。入口[本地化审查](localization-collections-audit.md)，证据unused-lang/；未开子代理/启动游戏/推送，原背景/暂存保留，总体Goal暂停。

- 2026-11-11 默认控制器GUI/库存匹配收尾：参考MMCE补真实成型/本地化结构名、状态、线程或配方数、long并行占用/上限和执行模式；空扩展隐藏、tab提示本地化。多线程保留声明线程，跨配方仅显示实际进程，独立13像素滚动条槽道不盖列表。RecipePool新增库存首项/库存＋并行候选组，两默认池共享缓存索引；单输入key定向捕获、stock线性路径数量上界及小预算完成proof续办，FE/权限/START仍权威。21专项与完整1928tests/264suites全零，16Java＋两语言本机MCP全级零及MCP build成功，547枚举key无缺/正式两语言无重复。入口[机器GUI](machine-gui.md)、[配方池](recipes.md#配方池接口与简单配方索引)，证据controller-gui-pool-matching/。未开子代理/启动游戏/推送，背景/原暂存保留，总体Goal暂停。

- 2026-11-11 控制器视角放置/九宫格：放置正面保留六面规则，顶部/spin改读视角投影；启用转向工具命中面显示20/60/20网格，正面中心90°，非正面中心对齐，四边刚体翻转front/top，四角无请求/无耐久。主副手、普通/潜行共用，空气潜行切模式保留；旧潜行24向循环已替换。共享Part/面坐标连接点击与绘制，纯相对变换仍在owner FIFO消费。完整Spotless/build为1924tests/264suites全零，6main＋1test及两语言本机MCP全级零；入口[结构工具](structure-tools.md)，证据controller-face-grid/。未启动游戏/子代理/推送，背景与暂存保留，总体Goal暂停。

- 2026-11-11 构造器工具融合与流体回收：动态无序合成永久消耗工具，仅保留当前档案，覆盖无返还，tooltip双语说明。按最新要求档案只用于拆卸的等级/类别及附魔掉落，不作为物品工具效果；已撤去造成AE误认扳手的中间接口，原绑定/打开交互保持。流体按真实源量填直接及一层背包容器，余量掉AE资源包保留NBT；取消事件不抽，流水不制造源。完整Spotless/build为1923tests/264suites全零，7Java/两语言本机MCP全级零及MCP build通过。入口[结构工具](structure-tools.md)，证据builder-tool-fusion/；无游戏启动/子代理/推送，背景与暂存保留，总体Goal仍暂停。

- 本轮源码与审查记录已精确本地提交 `1a05dd9`，未推送；105路径不含原暂存测试和背景，Row背景可见性单行另行保留，候选Tree单独编译通过。提交后原暂存patch/保护文件工作字节一致，详见专项证据 `exact-commit-result.json`。

- 2026-11-11 本地化/集合全量审查收尾：用户指出的测试addon缺pack.mcmeta已补，安装Jar metadata=3/两语言各94条/SHA一致；结构显式标题和机器fallback、工具客户端名称、native/external小写key及固定key枚举已修，527枚举项EN/ZH无缺。带primitive集合的字段/参数/返回值全部fastutil专用接口（AEKeyType为Reference2LongMap、选择表Object2IntMap、路径IntList），不留装箱JDK ABI重载；扫描735main＋19addon＋11脚本直接装箱集合/包装数组零。普通队列/栈迁移并保留身份/顺序，补entry.setValue不可变保护。完整build含Spotless为1923 tests/264 suites全零，11脚本实际SDK编译/97核心断言通过；75正式Java本机MCP全级零，11修改run Java被排除/未知，资源全级零及MCP build成功。示例已安装，无子代理/游戏启动/推送，原背景及暂存保留；详见 [本地化与集合审查](localization-collections-audit.md)，证据localization-collections-audit/。

- 2026-11-11 补齐真实子结构/可拓展结构示例：新增12/23两个实际CT脚本，nested_structure共享pod＋marker跨左右分支复用；expandable_structure为1–4段Slice及随尾段移动的一次性金盖。run新增基于canonical结构图的搭建、真实World冻结断言和显式段数客户端预览命令，具体BOM26及22/31/40/49与操作见 [组合结构示例](../run/scripts/README-composite.md)。同时贯通重复次数滑块→view/用料/投影→工具NBT→服务端occurrence上下界预验→实际构建计划；换绑清理，重开保留。19 addon Java、11脚本SDK编译和核心97断言通过；24 tests/2 suites全零含1项必要的共享occurrence/持久段数/构建对照回归，官方7Java本机MCP全级零，run修改Java因排除不可分析，两语言全级零。示例已重编安装，未启动游戏/推送；World成型、搭建、支付、退出重进及画面仍待用户，总体Goal保持暂停。证据 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/composite-examples/`。

- 2026-11-11 五张实机截图反馈已修：共享材料网格5列×8行横向逐行，内容与滚动条独立；构造器/独立预览使用真实只读展示槽，JEI发布实际ingredient槽，正常书签/检索/高亮；单格与整种选择共享view settings并按具体候选拆分右树数量。候选选择后、外部点击、Esc关闭，旧槽立即撤销；层滑块上高下低，滚轮上加下减。HEI原生转移按钮在异步材料就绪/选择代变化后重新init，消除初次未就绪缓存；客户端名称走getLocal，示例enum/lang统一小写。10主Java及示例两语言本机MCP全级零，示例Java因run排除不可分析；22项既有专项及build/MCP build通过，未新增测试。示例包已重编；首次Jar被运行客户端占用，用户回复“已退出”后安装成功并核对SHA256。需用户完整重启复验本次实际效果，总体Goal保持暂停；不启动游戏、不推送。入口 [结构工具](structure-tools.md)、[JEI](jei.md)，证据 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/preview-feedback/`。

- 2026-11-11 run 示例套件已收尾，统一入口 [run/README.md](../run/README.md) 与 [覆盖矩阵](../run/COVERAGE.md)。18 个 addon Java 编译打包并安装成功；全部9脚本实际SDK718编译、97项核心行为断言通过。补齐扫描纯计算/存储结算驱动、区分准入探测与首tick付款、固定最终5并行的不足付款拒绝，原与恢复进程END输出均通过。19个run Java（含验证器）本机MCP逐文件 errorsOnly:false 均因排除目录拒绝分析，错误/警告/弱警告未知。原生世界/FTB/保存/GUI/HEI/视觉仍待用户测试，总体Goal按用户最新指示保持暂停；未启动游戏、未推送。详细证据见实施进度。

- 2026-11-11 原生复验交接补齐：[CT文档](crafttweaker.md#用户原生复验入口)现有可复制的普通loader SDK member/INDEX/IData/snapshot完整脚本，并按SDK→既有169结构/工具→运行中退出重进排序。脚本局部data不冒充owner保存/同步；现有示例未安装componentData及研究/网络/复杂渲染场景，仍须真实接入验收。仅文档补缺，未重跑build/tests或启动游戏，整体Goal仍active；写前和源码依据在 `resumed-goal/native-handoff-review/`。

- 2026-11-11 CT第四阶段及全树Java门已完成本轮源码验证与精确本地提交：`8c5ba388` 渲染公共注册/普通data动画12Java，`f4b749e5` 真实owner工厂/最终并行选择/简单池与JEI选项20Java，`58fc925f` 全树诊断窄修7路径（6Java＋删除私有旧数量帮助类）。39路径无交叠；最终完整build含Spotless成功50s，1921 tests/264 suites全零。官方735main＋271test＋generated Tags共1007Java本机MCP errorsOnly:false全级零，38修改源码及Tags完整读回/当前bytes匹配，MCP build成功。入口 [CT使用与原生复验](crafttweaker.md)、[实施进度](implementation-status.md)；全树证据 `resumed-goal/full-idea-current/final/`、提交/背景保护 `resumed-goal/ct-fourth-exact/`。G1–G5及已确认代码scope已闭合，独立审计未发现其它确证代码缺口；旧待迁移条目按历史时点阅读。整体Goal仍active，等待用户SDK真实注入/World/FTB/数据库/网络/GUI/HEI及渲染验收。原5背景和暂存保持，未推送、未启动游戏。

- 2026-11-11 CT第三阶段已精确本地提交：`d1684042` controller-aware/custom结构15Java，`1c67c9b3` weighted/attribute/CUSTOM allocation/typed partial overlay配方12Java，`33e09a88` resource/research/native network及共享注册phase33Java，三路共60且无交叠。最终build含Spotless成功25s，1918 tests/261 suites全零；60Java本机MCP errorsOnly:false错误/警告/弱警告全零，完整读回及当前普通bytes匹配，MCP build成功。入口 [CT使用与验证边界](crafttweaker.md)、[实施进度](implementation-status.md)，最终manifest/三源码提交及背景保护在 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/resumed-goal/ct-third-exact/`。原5背景/暂存保持，未推送、未启动游戏。总体Goal active，完整scope独立审计继续；真实SDK注入/World sampler/FTB/原生数据库/网络和已列视觉实机验收仍由用户重启复验。

- 2026-11-11 CT第二阶段与原生保存修复已精确本地提交：`b08e17ef` dirty-save三Java，`b5543fdc` 客户端独立variant/准确session更新及SDK成员写入桥十Java＋Mixin配置，`b40ed52b` typed结构/仓室薄桥十Java。原自动保存早于END新work，现本tick控制器队列在实际join后标记，STOP在最终save前标记，保留comparator效果；不读NBT或提前close。最终build（含Spotless）1910 tests/257 suites全零，本阶段23Java＋配置本机MCP全级零/完整读回当前匹配，MCP build成功。真实SDK原生Mixin注入未实机，当前验证为同helper真实Compiler及descriptor/profile核对，须用户重启客户端复验。入口 [实施进度](implementation-status.md)，独立复核/原生与SDK依据/最终XML/MCP/精确提交在 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261111/resumed-goal/`。当时完整custom-validator/controller-aware/facts/JSON phase、高级配方与resource/research/network为后继，现已随最新第三阶段提交。原5背景及暂存保持，未推送、未启动游戏。

- 2026-11-10 材料仓容器tooltip按截图反馈统一AE2S：直接调用Tooltips.getEmptyingTooltip(StoreAction)显示左右键两行原生存入提示，FillAction/muted/of/TextComponentItemStack显示装填提示；优先显示操作，不再拼一行自有“倒入材料仓；Shift处理全部容器”，颜色/内嵌图标/富文本绘制与GuiMEStorage同路。仅1Java，无语言或库存行为改动；Spotless/build -x test、本机MCP全级零/全文一致及MCP build通过，未新增或运行测试、未启动游戏。源码本地提交 `cf27716`，未推送，原背景/暂存保留；入口[仓室](hatches.md)，证据 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/hatch-container-tooltip/`，总体Goal仍暂停。

- 2026-11-10 结构JEI空样板已修：结构UID接入普通/PEA终端完整资源导入链，按当前model与材料选择统计全结构用料、仅排除原点控制器，层预览不截断；AE2S事件把控制器×1输出本地化为“原名-结构”。未知/partial材料拒绝，原生pick/流体及long数量保持。6Java与两语言MCP全级零/全文一致、必要构建（跳过test）及MCP build通过，未新增或运行测试。可视示例GLASS/STAINED_GLASS候选及本地化结构标题已补，5源码javac/jar并安装run/mods成功；169完整材料、各层不变及候选/命名观察步骤在run/visual-examples/README.md。源码本地提交 `ac66590`，未推送、未启动游戏，原背景/暂存保留。入口[JEI](jei.md)、[结构](structures.md)，证据 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/structure-jei-import/`；总体Goal仍暂停。

- 2026-11-10 构造器新交互已实现：不同控制器右键只绑定、已绑定打开、潜行绑定并打开；固定材料面板显示完整可滚动BOM/候选网格，右侧单击线框、双击整种替换，预览点击只改单格。GUI投影30秒，手持对应构造器Shift＋滚轮循环底层至顶层及完整投影，初始采用GUI片层；材料替换后保留片层，两工具补用法tooltip。16Java及两语言本机MCP全级零/完整读回、Spotless及必要构建（跳过test）、MCP build通过，未新增或运行测试。源码本地提交 `2f4cdac`，未推送、未启动游戏；原依赖/两语言背景/暂存测试/INDEX.md~保留。入口[结构工具](structure-tools.md)、[结构](structures.md)，证据 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/builder-ux/`，总体Goal仍暂停。

- 2026-11-10 层预览空白已修：取消Scene对方块/TESR的三维限定，接通已有层渲染；隐藏层不再剔除切面，零层控制器及整层线框/高亮正确按层消费。滑块范围含独立控制器零层。仅3Java，源码核对、Spotless/必要构建（跳过test）、本机MCP全级零/完整读回及MCP build通过；未新增或运行测试。入口[结构](structures.md)，证据 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/preview-layer/`。源码已本地提交 `edfff6b`，未推送、未启动游戏。

- 2026-11-10 结构预览截图反馈已修：预览/构建树/实际用料统一原生getPickBlock；本地原生Slot及正常物品tooltip；候选/材料各自滚动；悬停和已选亮线框无深度遮挡；相机pitch射线纠正，最近实际命中直接切换选择。17Java本机MCP全级零/完整读回、必要构建与MCP build通过。按最新指示撤去全部新增静态测试，仅更新既有选择预期；细节与真实验证轨迹见[实施进度](implementation-status.md)。证据 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/preview-native-items/`，源码已本地提交 `a1aa5f1`，未推送。需重启客户端复验新增Mixin桥，未自行启动游戏。

- 2026-11-10 仓室破坏掉落已按新要求修复：输入/输出/交互资源仓沿AE附加掉落路径弹出材料；大数量及非物品资源用AE资源包。仓室物品只留配置与空库存，避免重新放置复制；活动事务保留到准确提交/补偿后在服务器线程掉出最终余额。专项49/7、完整1898 tests/252 suites全零，7Java本机MCP全级零、完整读回与MCP build通过；背景字节/暂存保持。入口 [仓室](hatches.md)，证据 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/hatch-drops/`。源码已本地提交 `5f87ce7`，未推送、未启动游戏。

- 2026-11-10 接续上一对话完成三项实机反馈的源码修复与验证：JEI 静态回退共享同代 descriptions/布局量测身份；具体 block/state 与结构匹配同源派生预览，不再要求示例另注册显示表；仓室 tooltip 仅客户端 owner 查询同步 actor，非 owner 保留完整物品配置或明确未就绪，数值格式器按线程隔离。入口 [JEI](jei.md)、[结构](structures.md)、[仓室](hatches.md)。

- 最新完整构建（含 Spotless）1890 tests/251 suites，失败/错误/跳过均零；33 Java 本机 MCP `errorsOnly:false` 全级零，完整源码读回一致，MCP build 成功。复核补齐空 NBT 的方块实体存在约束和宽 OR 搜索展开预算。可视示例五源码已重编并更新 `run/mods`；未启动游戏，真实 HEI、结构视觉及退出世界仍待用户复验。准确日志/XML/MCP/源码快照在 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/preview-fixes/resumed-validation/`，原诊断保留在 `preview-empty-diagnosis/`。源码已本地提交 `35de846`，未推送；总体 Goal 保持暂停，当前仅完成用户另行要求的修复。

- 总体 Goal 保持暂停。本次单独处理用户仓室方块/物品白灰及 Lumenized 物品发暗反馈，源码已本地提交 `16640be`，未推送。44 模型/52 发光元素关闭方向漫反射并改为外壳先绘制；30 标记元数据缺 BLOOM 时仅复制回退 CUTOUT，保留 light=15，有原生层时保留 Bloom；共享仓室 CUTOUT 保透明覆盖。专项4/1、完整1872/248均全零，4 Java 与 Mixin 配置本机全级零、MCP build 成功。入口 [仓室美术](assets.md)，证据 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/hatch-model-parity/`；需重启客户端复验，新 Mixin 不能仅靠资源刷新应用。

- 2026-11-10 局部定义替换 A–E、外部 JEI 页面绑定和 AE 网络包结构已完成本轮实现与验证。专项 67 tests/12 suites、完整构建 1868 tests/247 suites，失败/错误/跳过均为零；67 Java 本机 MCP 全级零、完整读回匹配，MCP build 成功。源码已本地提交 `644e710`，未推送。入口 [定义替换](recipe-definition-replacement.md)，新证据位于 `C:/Users/a1896/.codex/work-recovery/PrototypeEngineering-20261110/unified-final/`。
- 历史仓室/结构批次已本地提交 `e35604e` 结构纯计划缓存、`2c55f70` 仓室配置/自动IO、`812c0f9` 大槽窗口/禁用滑块；未推送。完整1814 tests/237 suites全零，73Java与两语言本机全级零/完整读回，MCP build成功；精确候选编译与独立复核通过，原暂存及工作字节保留。自动IO部分结算/回调重入、邻居和同TE内容变化的公平刷新已修复；材料提示仅槽位数量/槽位容量，AE默认等价与比例API保持，自动IO默认关闭，能源用户限额默认-1、0禁止且保留profile配置上限。证据从 `build/staging/chat-goal-recovery-2026-11-10/handoff.md` 进入。
- 2026-11-10 总 goal 已恢复。本批已实现输入来源策略、跨控制器周期结构检查并发、PN 外部网络参与者；独立复核发现的问题均已修复。完整构建 1744 tests / 224 suites 全零，37 Java 本机全级零及完整读回一致，MCP build 成功。已本地提交 `b49f62c` / `239b52d` / `ad8c584`，未推送；入口 `build/staging/resumed-goal-plan/plan.md`、`unified/third-results/` 及同目录 `exact-commit-preparation/`。
- GUI/两件工具修复已提交 `73233cb` / `7bcb5e5`；用户最新回复“尚未复验”。范围结构选择器、机械构建器、仓室/控制器、JEI 与样板导入的实机结果仍待用户，不能以构建通过替代。入口 [结构工具](structure-tools.md)、[GUI 修复](gui-parity.md)、[JEI](jei.md)。新反馈优先。
- 后继 Java 工作为局部配方/命名matcher及modifier定义替换，再接CraftTweaker；纯结构计划和安全仓室重配置已完成本批。`definition_replacement_audit` 正把既有独立方案收束为实际scanner/codec/JEI和远端本地声明边界，入口 `build/staging/definition-replacement/`。Applied-Flux继续暂缓。

## 下一步

- 用户完整重启后复验五组剑催化示例：正文只显示加工时间，材料的存在数量、不消耗及可选说明通过槽位 tooltip 查看；再检查动态候选轮播、样板输入和含 FE 配方的数值。规则见[JEI 文本说明](jei.md#2026-11-27-正文与材料提示)。

- 用户完整重启后复验材料仓、ME 材料仓和样板总成：在资源区和玩家背包同时放置相同三维方块，确认亮度一致；再悬停数量、滚动列表、拾起拖动并切换界面。独立 OpenGL 对照不代替游戏内结果，见[槽位渲染状态修复](gui-parity.md#2026-11-27-槽位渲染状态污染)。

- 施工：用同一存档复验星穹观测站满白时的绘制次数、帧时和 `/forge tps` 的 `Overall` 刻时；联机时双方用同一版模组，一人在原版区块观看距离内跨越施工范围的 32 格边界，检查返回后的阶段和晚到旁观者的拆卸收尾。见[游戏内复验](structure-tools.md#游戏内复验)。

- GUI：处理已登记的网络中心“每格”说明和计算机更换组件后的 FE 状态反馈；由用户完整重启复验现有正式界面。数据库按最新下载/导入预览审核后实现专用容器、界面和研究总览选择入口，其余研究页面继续延缓。当前范围和验证限制见[核对表](implementation-status.md#2026-11-15-gui-文档与源码核对)。

- 用户重启复验跨配方不同原时长但相同TICK输入/输出的统一批次：短配方不提前出料，运行时不补入，全部完成后一起结算；更换逐TICK材料量或输出后应留到其它批次。复验FE/材料总量、缺电/输出堵塞共同暂停、退出重进后的时间和尾差。源码/事务/真实executor验证入口[批次说明](cross-recipe-batches.md)，未自行启动游戏。

- 用户重启复验本轮配方线程策略：新控制器默认FULL_ASYNC，指定回调的主线程要求见[需求与事件的线程选择](recipe-execution-policy.md#需求与事件的线程选择)；作者Java/CT四策略配置、旧Mode存档恢复、混合池来源/JEI与主线程准入、运行完成后的每工位优先重试及跨配方轮转均可观察。策略不展示在玩家GUI。PN permit/预算保持owner，外部requiresOwnerThread声明要覆盖结构children。单元/Compiler/真实Executor证据不代替World/自定义事件实际线程安全，具体入口[策略说明](recipe-execution-policy.md)。

- 用户完整重启复验默认GUI：标题只显示一次，结构只显示未成型/已成型，周期结构检查不跳“检查中”，正文/标题没有重复tooltip，也不展示执行策略；空扩展按钮和背景线框均不出现。多线程保留闲置线程，跨配方每行准确对应一个活进程，结束/取消后列表和分页收缩，跨页汇总及有效并行一致。超过七行时滑块在独立槽道，拖动/滚轮不盖内容；玩家背包操作与主tab中文正常。库存API与stock单配方百万父并行→库存可用2的一次probe已有行为回归，实际World/FE/保护回调和画面仍待用户，不以编译替代。

- 完整重启复验本轮控制器：朝上/朝下分别换yaw放置，顶部随视角变化；启用转向工具，六个面的大中心、四边、四角显示/命中一致。正面中心只转spin，非正面中心对齐，边翻转保留完整朝向，四角不耗耐久；主/副手与潜行规则一致，空气切模式正常；退出重进保留方向。GL画面与真实放置/输入仍待用户，不以几何/模型测试替代。

- 用户完整重启复验本轮：构造器普通/潜行右键控制器只绑定/打开，不旋转/扳手拆卸；合成和二次覆盖不返还工具，物品自身无工具效果，结构拆卸使用当前档案的等级/精准采集/时运。再验空桶、同流体部分容器、无容量/异种流体、背包满时余物、AE包数量/NBT与保护事件取消。详见[最新操作与边界](structure-tools.md)。

- 用户完整启动客户端，先复验本轮metadata修复后的机器/结构中文（包含World子节点、网络、渲染与组合结构），再沿下面既有材料槽/JEI/构造器及组合结构步骤验收。原生注入、World、保存/支付与画面仍待用户；总体Goal保持暂停。后续扩展调用严格primitive fastutil API，见[专项审查](localization-collections-audit.md)。

- 用户完整重启，按 [组合结构实机步骤](../run/scripts/README-composite.md) 使用 `kit composite` 和两类build：嵌套26材料且两份pod/marker，拓展1–4段分别22/31/40/49材料、唯一金盖跟随末段；执行真实structure-check正/负例、投料和显式段数预览。构造器拖重复次数时左右/用料/投影同步，关闭重开/退出重进保留，对空控制器选3段实际构建40材料。SDK编译及NBT/几何行为回归不能代替这些原生结果。

- 优先复验2026-11-11本批：完整重启后核对机器中文名；JEI与构造器材料网格横向逐行且不盖滚动条，材料及候选能按原生书签键/R/U识别。构造器玻璃单格替换后左网格和右树同时108＋1，整种后109；选择后自动关闭，外部点击及Esc直接关闭。打开结构页等待预览就绪后转移键应恢复可用，任一片层仍导入完整169材料；层滑块上方对应高层、下方低层，滚轮方向一致。以上为待用户原生结果，不以22项行为测试或IDE检查替代。

- 材料仓手持水桶/空桶时复验AE原生左右键存入、左键装填提示的分行、深灰文案/灰色资源与内嵌图标；原Shift整批交互保留，但不再使用自有拼接说明。空光标时原资源名称、数量/容量提示保持。用户自行重启客户端观察，未以源码检查代替渲染验收。

- 先由用户完整重启客户端从样板终端对示例boundary_structure_controller按R进入结构页，复验展开左栏立即显示材料、左键玻璃候选只改单格(108＋1)、右键整类(109)、原生tooltip的双语左右键说明且不误跳配方。再验完整169输入/任一片层仍169及“原名-结构”控制器×1输出并实际编码；步骤见run/visual-examples/README.md。JEI与构造器各自选择独立，不用工具NBT解释结构页导入结果。忽略目录示例已编译安装，但IDE拒绝分析该目录，不能以主源码全级零冒充示例IDE结果。

- 新实机反馈优先：由用户重启客户端，先复验构造器三种绑定/打开行为、右侧双击整种与左侧单格替换、完整材料网格/滚动、30秒到期及Shift＋滚轮片层循环；再核对层预览零层控制器/线框、原生图标/tooltip、最近命中和真实搭建用料。截图紫黑物品本批仅静态审查当前pick/model链，不宣称新增视觉修复；仓室掉落/拾取/重新放置及退出世界也待实机。此前新增Mixin方法不能仅F3+T应用。

1. CT第四阶段已本地提交，G1–G5渲染/真实factory/简单池/最终并行选择/JEI选项已接实际公共消费者；先读 [CT使用与原生复验](crafttweaker.md)、`resumed-goal/ct-fourth-review.md`、`ct-fourth-exact/approval.json` 和全树 `full-idea-current/final/current-complete-summary.json`。结构custom/facts/JSON phase、高级配方、resource/research/network及此前代码scope均有后继闭合，不沿用旧缺口清单。
2. 总体Goal按用户最新指示保持暂停，等待用户测试。使用 [run统一入口](../run/README.md) 及覆盖矩阵，按顺序复验真实SDK注入、World sampler、FTB/数据库/五网络角色、保存/同步与GUI/工具/HEI/复杂渲染；记录实际结果后再判断整体完成。名称/回调冻结对象、历史codec与准确owner保持，GUI DSL/独立Modern不恢复，Applied-Flux暂缓。编译、Compiler行为测试和全树IDE门不替代实机。
3. 游戏由用户自行启动，GUI/工具/真实 HEI 页面和 AE 客户端调度仍待实机复验；纯行为测试不冒充原生运行通过。
4. 用户已确认手动清理 build/.idea。原 stage 的 before/XML/MCP 原文件未恢复，旧条目只作历史；后续证据均保存在上述 build 外 recovery 目录。

## 必须遵守

- 可静态推断的公式、限位、getter/赋值不另增测试；优先源码核对、本机IDEA检查和必要构建，仅为静态不能确认的真实行为补必要测试。
- 纯库 `prototype_eng` / `com.circulation.prototype_eng`；不添加正式机器、配方或玩法数值。先审查 PM/PN 的实际目的和实现，再复用/修正；保留未明确取消的效果及多线程能力。
- Java 25；API按真实外部职责划分，不制造 XxxImpl 镜像。集合优先fastutil，AEKey数量用AEKey2LongMap，累加/扣减优先addTo，保留溢出及事务预检；必要原子字段优先共享VarHandle，不用非必要反射或异常控制流。
- AEKey/AEKeyType负责身份，核心不用MEStorage；资源/FE仓保留十阶、三方向及公开扩展，混合仓两侧独立且各侧支持多类型，FE独立。
- GUI直接AEBaseGui，无编辑器/第二套基类/ModularUI依赖或资源命名空间。LocalizationEnum：客户端getLocal、服务器text，GUI不拼翻译键或裸调用翻译。JEI普通池每池一个默认或自定义实例；有效外部UID仅注册机器入口。
- IDEA只用本机MCP。未挂载时连接已启用的 `http://127.0.0.1:64343/sse`，先tools/list，逐文件get_file_problems(errorsOnly:false)，记录/消除错误、警告与弱警告；不得操作桌面或修改IDE设置，构建不代替检查。
- 阶段完成本地提交、不推送；不自行启动Minecraft客户端/服务端或Bootstrap/FML测试初始化，保留其他工作区修改及 `docs/INDEX.md~`。当前检查点更新本索引，详细状态/证据写实施进度。

## 按需阅读

| 内容 | 入口 |
|---|---|
| Java 与 CraftTweaker API 使用和扩展 | [api.md](../api.md) |
| 已确认需求/功能范围 | [development-spec.md](development-spec.md) |
| 实际完成度/验证证据 | [implementation-status.md](implementation-status.md) |
| CT声明/结构SAM/配方分配/研究网络及验证边界 | [crafttweaker.md](crafttweaker.md) |
| 旧实现及已知问题 | [migration-audit.md](migration-audit.md)、[machine-controller-migration-audit.md](machine-controller-migration-audit.md) |
| 检查点分段执行 | [checkpoint-execution-audit.md](checkpoint-execution-audit.md) |
| 配方阶段/预设事件的真实迁移状态与功能优先顺序 | [recipe-feature-parity.md](recipe-feature-parity.md)、[pm-recipe-events-audit.md](pm-recipe-events-audit.md) |
| 普通数据库下载/自动升级/真实物理授权/数据库 GUI | [data-centers.md](data-centers.md) |
| 普通物品转换/材料和来源费用/nonce与原生输出恢复/分级盘边界 | [research-downloads.md](research-downloads.md) |
| 研究站 GUI 与其余延缓界面 | [research-gui.md](research-gui.md) |
| 研究总览界面/客户端研究内容 JSON/分页与布局/图标解析注册 | [research-overview.md](research-overview.md) |
| 研究站/网络中心/计算机界面改版要求 | [device-gui-redesign.md](device-gui-redesign.md) |
| 研究定义/资格/入队/队列/完成传播/奖励与服务器缺口 | [research-features.md](research-features.md)、[pn-research-execution-audit.md](pn-research-execution-audit.md) |
| 研究站时间/逐项材料支付/网络累计/共同提交 | [research-stations.md](research-stations.md) |
| 服务器研究 owner/分片增量存档/FTB/玩家事件/手动入口 | [server-research.md](server-research.md)、[research-persistence.md](research-persistence.md) |
| 服务器奖励领取/准确会话/物品确认与证据清理 | [research-rewards.md](research-rewards.md) |
| 手动研究逐项投料/玩家回执/九状态恢复/暂停接管 | [manual-research.md](manual-research.md) |
| 配方/组件/事务/扫描 | [recipes.md](recipes.md) |
| 普通机器/进程数据、显式 codec、原生 dirty 同步 | [实施进度](implementation-status.md)、[DataComponents](../src/main/java/com/circulation/prototype_eng/api/data/DataComponents.java)；独立复核 `resumed-goal/data-review.md` |
| 配方输入来源分配策略 | [input-allocation.md](input-allocation.md) |
| 配方池 JEI 默认/独立自定义/外部已有页面 | [jei.md](jei.md) |
| 局部定义替换/历史版本/远端声明 | [recipe-definition-replacement.md](recipe-definition-replacement.md) |
| 机器 GUI/自定义入口 | [machine-gui.md](machine-gui.md) |
| TOP/AE 探测信息与机器自定义方法 | [top-integration.md](top-integration.md) |
| 方向工具/原交互数学 | [orientation-tool.md](orientation-tool.md) |
| 范围结构选择器/机械构建器 | [structure-tools.md](structure-tools.md) |
| 机器声明/整批绑定 | [machine-types.md](machine-types.md) |
| 装配/NBT/稳定边界 | [machine-persistence.md](machine-persistence.md) |
| PN 持久身份/准确登记/后续授权 | [machine-identity.md](machine-identity.md)、[pn-identity-migration-audit.md](pn-identity-migration-audit.md) |
| 队伍/FTB/中心规划/计算贡献 | [network-planning.md](network-planning.md) |
| 计算资源注册/单物品限额/旧预算与lease审计 | [network-resources.md](network-resources.md) |
| 实际tick预算/lease/当前代工作凭据/原代补偿 | [network-budgets.md](network-budgets.md) |
| PN 配方扩展/并行占用/真实数据中心/服务器自动协调 | [network-recipes.md](network-recipes.md) |
| 网络角色/服务器发布/共同配方门限 | [network-runtime.md](network-runtime.md) |
| 外部网络参与者/工作责任 | [network-participants.md](network-participants.md) |
| 生命周期/卸载/破坏 | [machine-lifecycle.md](machine-lifecycle.md) |
| 可暂停机器组件/持续执行gate/调度接线风险 | [machine-tick-boundaries.md](machine-tick-boundaries.md) |
| 控制器运行时/退休 | [machine-controller.md](machine-controller.md) |
| 真实 TE/朝向/结构接线 | [controller-integration.md](controller-integration.md) |
| 普通调度/服务器边界 | [scheduling.md](scheduling.md) |
| scheduler持有的planned cycle/取消/实际退出/可重试关闭 | [scheduler-planned-ownership.md](scheduler-planned-ownership.md) |
| planned 屏障/取消/实际退出与后续接线 | [planned-execution.md](planned-execution.md)、[planned-migration-audit.md](planned-migration-audit.md) |
| 真实跨宿主阶段协调/source屏障/pending/实际退出 | [planned-recipe-coordinator.md](planned-recipe-coordinator.md) |
| 工位批次/宿主lease/多进程round/结果发布 | [work-slot-batches.md](work-slot-batches.md) |
| 真实阶段/一次tick会话/延迟post/准确恢复 | [recipe-tick-sessions.md](recipe-tick-sessions.md) |
| 跨lane资源独占/批次结算/准确token恢复 | [deferred-resource-batches.md](deferred-resource-batches.md) |
| 业务query/需求作用域/复合事务/revision额度 | [transaction-recovery.md](transaction-recovery.md) |
| 集合复制/流调用/热路径分配 | [allocation-performance.md](allocation-performance.md) |
| 结构匹配/快照/发布 | [structures.md](structures.md)、[structure-migration-audit.md](structure-migration-audit.md) |
| 存储/预留/FE | [storage-redesign.md](storage-redesign.md) |
| 仓室/美术来源 | [hatches.md](hatches.md)、[assets.md](assets.md)、[controller-assets.md](controller-assets.md) |

## 本地源码

PE 当前工作区 `F:/new/PrototypeEngineering`；PM `F:/clone/PrototypeMachinery`；PN `F:/new/PrototypeNetwork`；AE2S `F:/clone/Applied-Energistics-2`；MMCE `F:/clone/ModularMachinery-Community-Edition`。PM存储入口 `src/main/kotlin/{api,impl}/storage`，planned入口 `impl/scheduler/planned`；PE按专题进入 `src/main/java/com/circulation/prototype_eng/{api,machine,recipe,scheduler,structure,research,integration}`。

索引不替代源码审查。精简前完整索引只作恢复审计，保留于 `build/staging/controller-shared-parallel/exact-commit/index-before-compaction.md`；历史事实及证据按实施进度/专题查阅。
