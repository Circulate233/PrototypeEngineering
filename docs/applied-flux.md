# Applied Flux 能源输入

PE 可选兼容 [Applied Flux Supergiant 1.0.0](https://www.curseforge.com/minecraft/mc-mods/applied-flux-supergiant/files/9402938)，CurseForge 项目 ID 为 1779410，文件 ID 为 9402938。开发依赖使用该正式构件，生产包不内嵌附属。PE 在 postInit 确认 appflux 已加载后启用兼容，FE 类型必须已经由附属注册；未安装时继续使用独立能源仓。

通用输入仓、混合仓输入侧和公开 ResourceHatch 输入缓存中的 FE Key 可作为配方能源。结构的 energy_input_hatch 职责查询、控制器的能源仓发现均经过 HatchCapabilities.findEnergyInput(tile, side)。没有独立能源仓时，可以使用这些缓存完成能源输入职责并驱动配方，但结构中明确指定的方块 ID 仍必须匹配。

适配使用 FluxKey.of(EnergyType.FE) 的正式身份和相等性，数量 1 对应 1 FE。FE 余额始终保存在原资源缓存，能源视图共用 StorageContext、版本和原生预留 token。FE Key 同时作为材料和能源使用时，两个需求共同占用可用余额，能量不足会补偿已经取得的材料预留。重复发现同一来源不增加可用能源，与独立能源仓一起使用时，MachineHatches 优先排列独立能源输入，再排列共享资源缓存的能源输入，避免能源预留先占用材料所需的 FE Key。同类来源保留原顺序，纯独立来源不复制列表，按实际贡献结算。

混合仓输出侧及普通输出仓中的 FE Key 不用于供能。通用仓室通过 AE 资源操作导入 FE Key，附属原有的 Forge 能量交互功能继续按其规则工作。独立能源输入仓已经公开 Forge 能量能力，可以被附属的 FE 外部存储和导出策略访问。生产配方继续使用普通 EnergyRequirement，无需注册另一份附属专属需求。

能源视图只访问所发现侧的 ResourceHatch.input()，遵守该 ResourceStorage 的实际提取结果、模拟、版本和预留规则，不额外增加容量或丢弃来源限制。普通缓存容量仍取有效仓室配置，默认按 AEKeyType 的单位计算；不会自动改用独立能源仓的容量。数量保持 long，不经过 Forge int 数量转换。

视图按 ResourceHatch 身份缓存，当前结构仍持有视图时重复发现返回同一对象，避免结构检查反复判定职责已替换。缓存使用弱键和弱值，卸载后不会长期保留仓室。来源失效或输入缓存替换后旧视图不可继续消费，下次发现建立对应新缓存的视图。FE 与其他资源共同保存和恢复，不额外保存另一份能量余额。

EnergyInput.resourceStorage() 对共享资源视图返回原 ResourceStorage，独立 FE 来源默认返回 null。该信息用于形成时安排来源顺序，逐 tick 结算继续沿用现有预留流程。

第三方仓室提供 PE 的 RESOURCE capability 即可参与发现，无需继承内置 TileEntity；如果已经提供有效 ENERGY_INPUT capability，则优先使用原实现。自行构造 MachineHatches 时，可在确认附属存在后调用 AppliedFluxIntegration.energyInput(resourceHatch) 获取同一视图，并加入能源输入列表。ResourceHatch.input() 必须公开实际输入缓存，输出缓存或隔离分区不能作为该输入缓存返回。
