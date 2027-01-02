# ZenScript API 使用参考

[模组介绍](README.md) · [Java 与 ZenScript 指南](api.md) · [脚本示例](docs/api-examples/zs/)

ZenScript 类型名采用 `mods.prototype_eng` 命名空间。`IData`、`IWorld` 和 `IItemStack` 使用 CraftTweaker 原生类型。

使用前必须 import 完整类型名。`MachineType/MachineFactory/MachineComponent` 位于 `mods.prototype_eng`；配方类型位于 `.recipe`，结构位于 `.structure`，仓室位于 `.hatch`，研究位于 `.research`，计算资源位于 `.resource`，网络位于 `.network`，模型位于 `.render`，JEI 设置位于 `.jei`。例如配方需求写 `import mods.prototype_eng.recipe.Requirement;`，研究阶段写 `import mods.prototype_eng.research.ResearchStage;`。

## 脚本从哪里开始

`#loader preinit` 用于机器类型，因为控制器需要在 Forge 注册方块时创建。配方、结构和研究通常放在 `#loader crafttweaker`。两个 loader 的脚本变量不共用；`Bindings.scope("example:recipes")` 用 ID 取得双方共用的配方声明表。

常用入口按任务分组如下：

| 要完成的工作       | 使用的类型                                                                | 结果                                               |
| ------------------ | ------------------------------------------------------------------------- | -------------------------------------------------- |
| 声明机器           | `MachineType`、`MachineFactory`                                           | 创建机器类型、选择控制器并绑定扫描配置。           |
| 定义库存和配方     | `Bindings`、`Pool`、`Recipe`、`Requirement`、`Resource`                   | 组织资源需求并登记扫描目录。                       |
| 改变匹配或执行规则 | `Matcher`、`InputAllocation`、`SelectiveModifier`、`ParallelismSelection` | 为配方提供脚本函数，决定资源如何匹配、分配和执行。 |
| 定义结构           | `Structure`、`Pattern`、`Predicate`、`Query`                              | 声明方块位置、子结构及需要采集的世界事实。         |
| 配置仓室           | `ResourceSide`、`EnergySide`、`Configuration`                             | 设置默认容量或提交运行时改配请求。                 |
| 声明研究和网络     | `Research`、`ResearchStage`、`NetworkConfiguration`                       | 设置研究等级、交付方式及机器网络角色。             |
| 绑定显示           | `RenderBindings`、`Options`、`Page`                                       | 绑定模型、配方显示方式或 Java 页面。               |

## 声明机器

`controllerInventorySlots(count)` 设置控制器开放资源格数，默认0，合法范围0到16。函数重载接收 `ControllerContext`，必须只读取状态，禁止修改数据、库存或世界。未配置函数、机器尚未装配或已注销时使用固定值；用 `null as ControllerInventorySize` 移除函数后恢复固定值。`controller.data` 是 `componentData()` 安装的数据，`controller.inventorySize` 返回上次采集的开放槽数。

`ControllerContext`、`ControllerInventorySize` 和 `ControllerSlotVisitor` 都位于 `mods.prototype_eng`。例如先配置固定2格，再根据机器数据计算开放数：

```zenscript
import mods.prototype_eng.MachineType;
import mods.prototype_eng.ControllerContext;

val machine = MachineType.create("example:assembler", "machine.example.assembler", "example:assembler");
machine.componentData().controllerInventorySlots(2);
machine.controllerInventorySlots(function(controller as ControllerContext) as int {
    return controller.data.getInt("inventory_slots", 2);
});
machine.register("v1");
```

`machine.onGuiInfo(handler)` 为所声明机器的默认主页面追加信息。用 `MachineType.onGuiInfo(machineId, handler)` 扩展已有机器。处理器接收 `MachineGuiInfoEvent`，可读取 `controller` 和 `viewer`，并用 `addLine(String)` 或 `addLine(Text)` 在正文追加信息。[主页面信息行用例](docs/api/machine-gui.md#主页面信息行)

`onControllerInsert(callback)` 与 `onControllerExtract(callback)` 分别注册置入和取出回调，参数均为 `(controller as ControllerContext, key as ResourceKey, amount as long, slot as int)`，触发规则与Java相同：

```zenscript
#loader preinit
import mods.prototype_eng.MachineType;
import mods.prototype_eng.ControllerContext;
import mods.prototype_eng.ResourceKey;

MachineType.create("example:controller", "machine.example.controller", "example:shape")
    .componentData().controllerInventorySlots(4)
    .onControllerInsert(function(controller as ControllerContext, key as ResourceKey, amount as long, slot as int) {
        controller.data.setLong("last_insert_amount", amount);
        controller.data.setInt("last_slot", slot);
        controller.data.setString("last_key", key.id);
    })
    .onControllerExtract(function(controller as ControllerContext, key as ResourceKey, amount as long, slot as int) {
        controller.data.setLong("last_extract_amount", amount);
        controller.data.setBool("last_slot_empty", controller.inventoryEmpty(slot));
    })
    .register("inventory-v1");
```

`ResourceKey` 包装完整 `AEKey`，包含附加模组类型和次级数据。`item(IItemStack)`、`fluid(ILiquidStack)` 创建键，`sameKey(other)` 比较完整键，`withAmount(long)` 创建配方Resource，`Resource.key` 取得其键。type、id、isItem、isFluid提供属性，`toTag/fromTag` 使用完整资源键NBT编解码。

`controller.inventoryStack(slot)` 返回 `mods.prototype_eng.recipe.Resource`，`inventoryKey(slot)` 返回 `ResourceKey`，空格均为null。脚本必须先用 `inventoryEmpty(slot)` 判断空格，再读取资源属性；禁止对这些原生类型使用未定义的 `== null` 或 `!= null` 运算符。`inventoryAmount(slot)` 返回当前long数量，`inventoryCapacity(key)` 返回该键最大容量。`insertInventory(slot, resource, simulate)` 与 `extractInventory(slot, key, amount, simulate)` 返回实际long操作量，simulate为true时不修改、不触发事件。`forEachInventory(visitor)` 遍历开放格，参数为 `(slot as int, stack as mods.prototype_eng.recipe.Resource)`，空格stack为null。

`MachineType.create(id, translationKey, structureId)` 创建机器声明。链式方法会把设置写入此声明，`register()` 使用稳定存档版本 `"1"`，`register(revision)` 使用指定版本；两者同时安排机器类型和运行装配的注册，并结束声明。注册后不能再修改机器。

| 方法                                            | 对声明的影响                                                                                                |
| ----------------------------------------------- | ----------------------------------------------------------------------------------------------------------- |
| `recipePool(poolId)`                            | 把配方池加入机器扫描范围。                                                                                  |
| `recipeGroup(groupId)`                          | 在已选池中进一步筛选配方组，不会自动添加配方池。                                                            |
| `attribute(id, base)`                           | 设置并行、速度等机器属性的基础值。                                                                          |
| `componentData()`                               | 给机器安装库提供的普通 NBT 数据组件，并绑定它的保存方式。                                                   |
| `component(handle)`                             | 安装 Java addon 创建的组件和该组件对应的装配设置。                                                          |
| `factory(handle)`                               | 改用 `MachineFactory.multithreaded()` 或 `crossRecipe()` 创建逻辑控制器。                                   |
| `processing(bindings, candidates, probes)`      | 安装工作槽和自动扫描器。两个正整数分别限制一次扫描的候选量和尝试数；bindings 为名称声明域；扫描和工位保存使用实际配方源的统一 codec，不要求机器与全部配方共用一个 scope。 |
| `idleRecipeScanTicks(ticks)` | 设置无变更时的自动配方复查间隔，必须为正整数，默认 100 tick。仓室变更会触发下一个可执行 tick 的检查，同一轮收到的多次通知合并处理。 |
| `workSlot(name, groups, isCore, restartPolicy)` | 为多线程控制器声明逻辑工位及其配方组和阻塞后的重扫方式。                                                    |
| `executionPolicy(policy)`                       | 选择扫描和可异步配方工作使用主线程还是工作线程。默认值为 `FULL_ASYNC`。                                     |
| `executionMode(mode)`                           | 设置机器调度方式，与上述配方执行策略分别生效。                                                              |
| `network(configuration)`                        | 给机器添加对应网络角色、身份及网络配方组件。                                                                |
| `requiresNetwork(required)`                     | 显式覆盖普通控制器的联网门限；省略时遵循 `controllers.cfg` 的默认值（false）及显式角色声明。 |
| `networkEvent(callback)`                        | 为本类型安装网络设备事件，修改本次候选资源、并发、速率和耗能倍率。 |
| `computerInputRecipe(recipe)`                   | 为默认计算机添加按普通时长及 START/TICK/END 执行的纯输入配方。 |
| `controllerModel(modelId)`                      | 绑定控制器模型声明，不会改变机器的结构或配方。                                                              |

机器 API 不会替调用者创建对应的配方池和结构；这些定义必须在其它阶段注册。`MachineComponent` 只接收 Java addon 已经创建的组件，脚本没有无 codec 地生成任意 Java 组件的入口。

`MachineFactory.multithreaded()` 让控制器为不同工位分别扫描，工位完成配方后优先重试上次成功配方。`crossRecipe()` 允许把 IO 兼容的不同配方合成一批。`executionPolicy` 分别选择扫描和正式工作的线程。扫描包含候选查找、进程实例创建、试运行和扫描准入，正式工作包含机器 tick 和配方执行。

`workSlot` 的 `name` 在同一机器内唯一，`groups` 为空数组表示接受所选池内所有配方。`isCore` 保存工位的核心标记。`restartPolicy` 使用 `LOCKED_RETRY` 或 `RESCAN`：前者保留当前进程重试阻塞阶段，后者提出稍后重扫的请求，不会因此丢弃进程或产生固定冷却时间。通常没有额外调度需要时保留 `LOCKED_RETRY`。

`ComponentData.create()` 和 `ComponentData.from(data)` 创建可编辑的独立数据对象。成员访问、键索引及 `getInt/setInt` 等方法负责读写它自身的 NBT。普通 ZS 对象不会自动关联世界中的机器；只有 `componentData()` 安装的机器组件或 API 回调的 `context.data` 才由对应保存配置管理。

`getInt/getLong/getDouble/getBool/getString(key, defaultValue)` 在键缺失时返回给定默认值，对应 `set...` 写入确定类型。`has/remove/clear` 检查或删除键。`asIData()` 返回当前快照的只读 IData 包装，快照未变时复用包装；`merge(data)` 把输入内容写入当前对象。需要保存进程局部数据时，必须使用进程 codec 已包含的数据组件，机器的 `componentData()` 不会代替这项设置。

## 创建配方与配方池

### 共用脚本声明

`Bindings.scope(id)` 让 preinit 与普通 loader 访问同一份具名声明。`defineMatcher/defineSelective/defineOverlay` 保存后续按 ID 查找的函数定义，`matcher/selective/overlay` 取出已声明对象。重新定义只影响之后的查找，不会改变已创建配方中已捕获的对象。

使用 `Bindings.registerPools(pools, historical)` 一次登记当前配方池、池内配方 codec 和需要恢复的旧版配方。该方法绑定机器扫描器使用的配方恢复表，并关闭该 scope 的定义表。已经使用它时，禁止再次对同一配方调用 `pool.register()`。

`Bindings.declareManifest(setId, version)` 为完整配方目录声明 ID 与版本。客户端和服务端各自使用本地定义。

### 选择配方池

普通 `Builder.create/from` 和模组导入回调共用同一编辑 API。`addInput/addOutput/addInputPerTick/addOutputPerTick(id, Resource)` 追加材料；`removeInput/removeOutput/removeInputPerTick/removeOutputPerTick(id, index)` 删除一个逻辑槽；`clearInputs/clearOutputs(id)` 或无参版本清空指定或全部顶层材料。`energy(id, input, inputPerTick, outputPerTick, output)` 修改四阶段 FE。`requirement(id)` 查询需求快照，`replaceRequirement/removeRequirement` 替换或删除整项需求。可用 `isResource/isEnergy` 判断类型，`inputCount/outputCount/inputCandidates(index)/output(index)` 查看材料，`inputsPerTick/outputsPerTick` 查看 TICK 材料，`energyInput/energyInputPerTick/energyOutputPerTick/energyOutput` 查看 FE。索引从零开始，模糊或动态输入按整组删除，动态展示候选不代表实际可匹配资源。编辑保留未改方向、概率、来源分配及事件，缺失需求或错误类型明确报错。完整行为与脚本见[普通配方编辑](docs/api/recipe-imports.md#编辑普通配方)。

`Pool.create(id, titleKey, recipes)` 创建普通池，适用于有多个输入、FE、逐 tick IO 或复杂输出的配方。`Pool.simple(...)` 建立只有一个固定开始输入的索引池，允许任意数量的固定结束输出及研究和网络资源需求。`Pool.combine(...)` 把多个池组成一个机器扫描入口，保留每个子池的匹配规则，但不会自动注册子池。

所有池均可调用 `.auxiliaryInputs(Resource[])` 设置整池公共 START 辅助输入。例如 `Pool.simple("example:washing", "pool.example.washing", recipes).auxiliaryInputs([Resource.fluid(<liquid:water>, 1)])` 为每份配方增加 1 mB 水，N 并行按 N 倍支付。材料类型、数量、倍率、来源分配、缺料与事务处理均沿普通固定输入，主辅同键累加。普通材料配置保留原候选策略，单输入池仍只看原主输入。方法返回新池，重复设置替换列表，传 `[]` 清除，必须使用返回值注册。新池自动把原 codec 重绑到完整配方，保留 revision、自定义组件、overlay 和校验函数；更改需求后必须更新 revision，按准确配方对象登记的行为须使用新池实际配方。

`.requirements(Requirement[])` 追加全池公共需求，`.event(id, stage, async, callback)` 添加普通可逆阶段事件。`.durationTicks/.groups/.maxThreads/.parallelism` 设置全池配方字段。公共任意回调需求不能证明原输入数量稳定时，匹配保留完整组兼容候选。`Builder.create(id, ticks)` 和 `Builder.from(recipe)` 使用相同需求与事件入口，`build(revision)` 创建配方。该阶段事件 callback 接收 `EventContext` 并返回 `EventTransaction`；具体事务及 probe 规则见[配方池公共配置](docs/api/recipe-imports.md#通用阶段事件)。

配方事件的注册方法必须在处理器前传入 `async`，例如 `builder.onRecipeStart(true, handler)`。`true` 沿用 `executionPolicy` 为当前阶段选择的线程，`false` 指定服务端主线程。详见[回调线程与主线程任务](docs/api/recipe-execution-policy.md#zs-回调线程)。

Builder、Pool 和 MachineType 还提供 onRecipeCheck、onRecipeStart、onRecipeTick、onRecipeFinish、onRecipeFailure、onRecipeOutputs，以及明确的 pre/post check 和 tick 方法。控制回调直接返回 mods.prototype_eng.recipe.Result.success()、blocked(message) 或 failure(destructRecipe, message)。Text 和 Style 包装提供 Minecraft 原生文本、本地化参数、颜色及悬停和点击事件。材料视图、回滚与失败结果规则见[类型化配方事件](docs/api/recipes.md#类型化配方事件与原生消息)。

mods.prototype_eng.sync.Packets 提供 registerClientbound、registerServerbound 和运行时 get。注册所得 PacketType 可通过写缓冲区回调向指定玩家、全体、维度、范围、跟踪实体或服务端发送，接收回调获得缓冲区与实际玩家上下文。字段方法和请求回复示例见[脚本自定义包](docs/api/script-packets.md#zs-注册和收发)。

`mods.prototype_eng.recipe.importing.<modid>` 按来源模组分包，每种配方提供独立池类，例如 `minecraft.FurnaceRecipePool`、`ic2.CompressorRecipePool` 和 `tconstruct.MeltingRecipePool`。各类 `create(id, titleKey, revision[, callback])` 创建自己的实例，构造和配置时不读取来源，首次实际读取才转换。callback 可修改 Builder，返回 false 拒绝收录；省略或传入 `null` 时不调用回调，也不转换仅供回调使用的数据。每种池直接定义额外参数，熔炉为 `function(recipe, experience)`，其中 experience 是保留原生小数的 float；匠魂熔炼为 `function(recipe, temperature, usableTemperature)`，匠魂合金只有 `function(recipe)`。IC2 普通物品加工池提供 `IData metadata`，其他机器按实际来源定义参数；NC 普通加工池提供 `durationTicks/energyPerTick/radiation` 和 `IData[] extras`，多方块再提供专有参数。各个配方池的完整类型、参数顺序和默认底层见[机器目录](docs/api/machine-recipe-pools.md)，公共规则见[模组配方导入](docs/api/recipe-imports.md#来源组与回调参数)。

导入池的 `.poolType("single_input")` 和 `.poolType("general")` 分别选择实际的 `SimpleRecipePool` 与 `DefaultRecipePool`。导入池按各来源实际输入形状设置默认类型，见[机器目录](docs/api/machine-recipe-pools.md)。必须在首次读取、匹配或注册事件初始化之前设置，设置本身不读取来源；经过辅助材料、公共需求、时长或 JEI 配置后仍可调用，修改同一导入实例并返回当前对象。熔炉创建回调增加其他普通输入时，先在初始化前设为 `general`；其他来源切成 `single_input` 后必须恰好保留一个平铺的固定、fuzzy 或 dynamic START 主输入。公共辅助材料独立追加，不参与主输入计数。多个主输入、TICK 资源输入或 `SELECTIVE/CHECKPOINT` 会明确报错，不自动改回通用池。两种切换及无额外参数回调的完整脚本见[ZS 用例](docs/api/recipe-imports.md#zs-用例)。

`.poolType("addon:custom")` 支持 Java 模组通过 `RecipePoolType.register(typeId, factory)` 注册的任意底层工厂。字符串未包含命名空间时统一使用 prototype_eng，完整 ID 为 prototype_eng:single_input 和 prototype_eng:general 的内置类型也通过该注册表查询。必须在脚本选择前完成注册，未知 ID 明确报错，禁止改用默认池。完整接口见[底层类型注册](docs/api/recipe-imports.md#选择实际底层池)。

`existingJeiPage(uid)` 让该池沿用已经存在的 JEI 分类入口。`jeiOptions(options)` 设置概率提示和候选材料的显示方式。这些设置方法返回一个新池；必须把返回结果用于注册。`customJeiPage(Page.named(id))` 只引用 Java 页面，并不会自行创建 JEI 布局。

### 创建配方和资源需求

`Recipe.create(id, revision, durationTicks, requirements)` 创建有时长和需求的普通配方。`withGroups(...)` 还设置所属配方组及其同时运行的线程上限。`withSelection(...)` 在此基础上设置本配方的最终并行选择规则。`revision` 是保存兼容版本，改变需求含义或外部回调后应更新它。

`withGroups` 的完整参数次序为 `(id, revision, durationTicks, requirements, groups, maxConcurrentThreads)`；`withSelection` 在最后再接一个 `ParallelismSelection`。时长可以为 0，线程上限必须为正数。配方的 `id` 和 `revision` 属性可用于检查实际注册的对象。

`Resource.item(stack, amount)` 和 `Resource.fluid(stack, amount)` 分别创建物品与流体资源；`amount` 直接指定本需求数量，不会乘以方括号物品自身的堆叠数。`fromTag(data, amount)` 从序列化的 AEKey 身份还原资源，`toTag()` 只写入资源种类，不包括数量。`withAmount(...)` 返回相同种类的新数量对象。`isItem`、`isFluid` 用于判断类型，只有物品资源才能读取 `item`。

`ResourceKey.mana()` 和 `ResourceKey.mekanismGas("oxygen")` 取得当前注册的魔力或气体 Key。来源不可用时返回 `null`。确认来源存在时，也可使用 `Resource.mana(amount)` 和 `Resource.mekanismGas(name, amount)` 创建带数量的资源，用于普通资源需求。见 [植魔魔力仓与资源 Key](docs/api/botania-mana.md)。

下表说明常见需求如何安排材料：

| 需求方法                     | 处理内容                                        | 适用情况                         |
| ---------------------------- | ----------------------------------------------- | -------------------------------- |
| `Requirement.resources(...)` | 开始时消耗固定输入，完成时交付固定输出。        | 一次性物料转换。                 |
| `resourceIO(...)`            | 同时设置开始、逐 tick 和结束阶段的物料。        | 有持续物料消耗或产出的配方。     |
| `energy(...)`                | 设置独立 FE 的开始、逐 tick 和结束数值。        | 机器电力。                       |
| `fuzzyInput(...)`            | 开始时从固定候选资源里选择一种。                | 多种可替代原料。                 |
| `dynamicInput(...)`          | 用 `Matcher` 从捕获库存中寻找资源。             | 匹配条件由脚本函数决定的输入。   |
| `selective(...)`             | 按顺序尝试候选需求，并应用成功分支的 modifier。 | 依据库存选择配方分支。           |
| `checkpoint(...)`            | 达到指定进度或工作 tick 后执行子需求。          | 延迟产物或阶段性条件。           |
| `attribute(...)`             | 在开始时添加机器属性修饰，并可在结束时移除。    | 临时速度、并行数或其它属性效果。 |
| `combineResources(...)`      | 将多项资源需求合成一项资源需求。                | 共用来源分配或复杂输入声明。     |

`resources(id, inputs, outputs)` 的两个数组分别是开始消耗和结束产出。`resourceIO(id, inputs, inputsPerTick, outputsPerTick, outputs, voidExcessOutputs)` 在中间增加每 tick 输入、输出。没有某一阶段的资源时传空数组。`energy(id, input, inputPerTick, outputPerTick, output, voidExcessOutputs)` 使用相同次序的数值。

例如，以下需求在开始消耗 2 个铁锭，每 tick 消耗 1 mB 水，结束产出 1 个金锭；没有每 tick 输出，也不允许丢弃装不下的产物：

```zenscript
#loader crafttweaker
import mods.prototype_eng.recipe.Requirement;
import mods.prototype_eng.recipe.Resource;

var cooled = Requirement.resourceIO("example:cooled",
    [Resource.item(<minecraft:iron_ingot>, 2)],
    [Resource.fluid(<liquid:water>, 1)],
    [],
    [Resource.item(<minecraft:gold_ingot>, 1)], false);
```

数量均按单个并行单位填写。`voidExcessOutputs` 只影响输出装不下的部分；输入不足仍会阻塞。物料与 FE 的每 tick 数量只在成功工作时结算。跨配方控制器合批时会按统一时间计量，只有单位并行的逐 tick 物料输入和输出都相同才能合批。

`fuzzyInput(id, candidates, amount)` 把 candidates 当作资源种类列表，实际需求数量由 amount 决定。`dynamicInput(id, matcher, pattern, amount, displayedCandidates, maxCandidates)` 用 pattern 与 matcher 选择库存资源；displayedCandidates 用于展示，不能代替真实库存判断，maxCandidates 限制动态候选数量。

`Requirement.presence(id, inputs)` 将只有 START 输入的普通资源需求转换为非消耗存在条件，支持固定、fuzzy、dynamic 及来源分配。它在 START 检查后立即释放临时预留，数量不随并行扩大，不扣料、不长期占用。禁止传入输出、逐 tick 材料、概率、随机输出或溢出丢弃选项。JEI 显示存在数量，加工样板跳过该条件，见[非消耗材料条件](docs/api/machine-recipe-pools.md#非消耗材料条件)。

`Requirement.catalyst(id, input, consumptionPercent, modifiers, tooltips)` 声明可选催化剂。多个候选用 `Requirement.catalystAlternatives(id, candidates, consumptionPercent, modifiers, tooltips)`，按顺序尝试。消耗概率按百分数填写，填 0 时不消耗。一份催化剂供本次全部并行使用。最后一个参数是共用说明，每行可以填翻译键或原文。

```zenscript
import mods.prototype_eng.recipe.Builder;
import mods.prototype_eng.recipe.Requirement;
import mods.prototype_eng.recipe.Resource;

val gem = Resource.item(<minecraft:diamond>, 1);
val crystal = Resource.item(<minecraft:emerald>, 1);
val catalyst = Requirement.catalystAlternatives("example:gem", [gem, crystal],
    0, [], ["example.catalyst.tip"])
    .withTooltip(gem, ["example.diamond.tip"])
    .withPreviewNBT(gem, {display: {Name: "共鸣钻石"}})
    .withPreview(crystal, Resource.item(<minecraft:emerald_block>, 1));
val recipe = Builder.create("example:polishing", 40)
    .addInput("example:io", Resource.item(<minecraft:iron_ingot>, 1))
    .addOutput("example:io", Resource.item(<minecraft:gold_ingot>, 1))
    .addRequirement(catalyst).build("v1");
```

普通资源需求也支持这三个链式方法。第一个参数按资源键匹配，忽略数量。`withPreviewNBT` 替换展示物品的完整 NBT，`withPreview` 替换图标。两者都只影响客户端显示。候选说明由 `withTooltip` 单独设置，接在共用说明后面。

`Builder.loadJEI(false)` 跳过 PE 的 JEI 登记，保留机器匹配和运行。直接用 `Recipe.create`、`Recipe.withGroups` 或 `Recipe.withSelection` 时也可以在末尾传入 `false`。省略时默认登记。

`checkpoint(id, time, child, scaleWithProcess)` 的 time 为非负阈值。scaleWithProcess 为 true 时看配方进度，为 false 时看成功工作 tick；time 为 0 时在开始阶段执行子需求。`selective(id, candidates, modifiers)` 按候选次序尝试，选中后才应用 modifiers。

`attribute(id, attributeId, modifierId, amount, operation, applyAtStart, removeAtEnd)` 设置一项属性修饰。operation 使用 `ADDITION`、`MULTIPLY_BASE` 或 `MULTIPLY_TOTAL`，依次表示平加、按基础值计算增量、按当前值乘以 `1 + amount`。`attributeAddition(...)` 省略 operation 并使用平加。applyAtStart 与 removeAtEnd 控制修饰的加入和移除时机。

`chance(percent, attribute)` 和 `randomOutputs(candidates, weights, pickCount)` 设置概率与加权输出，只接受资源需求。它们返回带新设置的需求；必须接住返回值。重复资源可作为多个抽取条目，权重逐项对应候选，单轮不会重复抽取同一个条目。

`chance` 的 percent 使用百分数，`50.0` 表示 50%；没有概率修饰属性时第二个参数传 null。`randomOutputs` 的 weights 长度必须等于候选数，pickCount 是每轮抽取数。随机输出、概率和固定输出的实际费用由需求系统统一计算，不能用 JEI 展示的概率值自行扣料。

`singleInputSource()` 和 `customInputAllocation(allocation)` 决定一个输入项目如何在捕获的仓室来源间分配。前者要求单个来源足够提供该项输入，后者使用作者给出的分配函数。使用 `combineResources` 时，应先组合原始资源项，再添加概率、随机输出、过量丢弃和来源分配设置。

## 脚本自定义配方行为

### 匹配和输入分配

`Matcher.exact()` 检查资源身份完全相同，`itemOnly()` 按物品及 metadata 匹配，不比较 NBT。`Matcher.create(id, callback)` 则调用脚本的 `matches(candidate, pattern)` 函数；该函数只回答是否匹配，不能消耗资源。

`InputAllocation.create(id, callback)` 接收一次缩放后的输入量和这次扫描捕获的来源，回调返回 `AllocationPortion.create(sourceIndex, amount)` 数组。索引来自 `AllocationSource.index`，不是槽位号；每一项数量必须大于零，来源索引不能重复，总数必须等于 `context.amount`。处理 FE 时 `context.isEnergy` 为 true，`resource` 是 null。

### 选择并行和修改需求

`ParallelismSelection.fixed(n)` 始终选用指定正整数。`create(callback)` 让函数根据扫描建议返回最终并行数；库仍会检查库存和需求，选择器不代表库存预留。

例如，机器本身允许更高并行，而某条配方最多处理 2 份时，可以提供下面的选择器，再作为 `Recipe.withSelection` 的最后一个参数传入：

```zenscript
#loader crafttweaker
import mods.prototype_eng.recipe.ParallelismSelection;

var atMostTwo = ParallelismSelection.create(function(suggested as int) {
    return suggested > 2 ? 2 : suggested;
});
```

`SelectiveModifier.speedAddition(...)` 添加速度属性，`speedMultiplier(...)` 使用直接倍率，例如 `1.25` 表示速度乘 1.25。`create(id, async, callback)` 允许通过 `SelectiveContext` 添加属性修改或 patch 需求。

`OverlayModifier.create(...)` 为需求层创建命名修饰器，必须在需要应用它的 Java addon 流程中显式使用。`putResourcePatch` 和 `putEnergyPatch` 修改目标需求字段，资源数组为 null 时保留原值，空数组清空该项；FE 数量用 long 的 -1 保留原值，0 明确清零。两种 patch 的 `voidExcessOutputs` 使用 int：-1 保留、0 禁止、1 允许。`putOverlay` 连接 Java addon 创建的需求覆盖对象。目标必须是当前配方定义中实际使用的需求对象。

选择上下文的 `candidateIndex` 从 0 开始，`selectionId` 标识本次选择；`modifierId/modifierOrdinal` 标识当前修饰器。`addProcessSpeed(id, amount)` 平加速度，`mulProcessSpeed(id, factor)` 乘直接倍率；`putAttribute` 使用前述 operation 规则。`putResourceIO` 设置完整四阶段资源，`putEnergyRates` 设置两个 FE tick 数值，二者的过量丢弃参数仍为 boolean。部分修改使用 `putResourcePatch(target, layerId, inputs, inputsPerTick, outputsPerTick, outputs, int option)` 或 `putEnergyPatch(target, layerId, long inputPerTick, long outputPerTick, int option)`，FE 数量及过量丢弃选项不能再传 null。

这些回调可能异步运行，也可能因库存变化和扫描重试而再次调用。必须只根据传入参数和不可变定义计算；不能修改世界、玩家背包或脚本全局状态。`context.data` 是进程数据，但直接修改它不自动加入需求层的撤销处理。

### 配方目录更新

`Updates.forServer(server)` 取得当前服务器的更新入口。`replace(replacements, setId, version)` 提交替换配方定义及新目录身份并返回 `UpdateTask`；它不能增加池或改变池成员。等待 `done` 后再读 `result`，或者用 `onComplete(function(result) {...})` 接收完成结果，然后检查 `result.published`。`status` 解释结果状态，`failure` 给出异常文本，没有异常时为空字符串。服务器主线程不能阻塞等待这个任务。

`Bindings.declareClientVariant(setId, version, replacements)` 可预先声明客户端使用的配方变体。服务端替换只影响新扫描，运行中的进程继续使用原配方与编解码器。

## 定义结构并读取世界事实

### 普通谓词与复合结构

`Pattern.create()` 创建相对坐标表，链式 `put(x,y,z,predicate)` 设置每个位置的方块条件。相同位置不能重复添加。

`Predicate.block(id)` 按方块匹配，`state(...)` 按完整 block state 匹配，`nbt(data)` 匹配 tile NBT。`all(predicates)` 要求全部成立，脚本 OR 使用 `anyOf(predicates)`；SDK 的 `any` 与脚本类型语法冲突。实例方法 `at(x,y,z)` 把检查条件放到指定相对位置。`notAir()`、`hasTileEntity()` 和各类仓室谓词用于常见结构格。

`Structure.template(...)` 创建固定父结构，`Structure.slice(...)` 创建可重复的结构部分。两者都接收 ID、朝向、父节点偏移、pattern、整体验证器和 child 结构。切片另外声明 `minCount/maxCount` 及每次重复的三轴步进。`translated(key)` 返回新结构并设置显示名称；`register()` 将定义提交到结构目录。

父结构的 `children` 应直接引用之后注册的结构对象。共享子结构可以被多个父结构复用，但同一个 ID 不能用不同对象重复声明。切片 child 只附加在最后一段，可用于随结构长度移动的顶部或端盖。

在父结构中传入 `[body, extension.optional()]` 可将 `extension` 及其后代标为可选分支。`optional()` 返回新引用，原来的 `extension` 仍能在其他位置作为必需结构使用。只有完整匹配的分支才参与成型。构建器中取消勾选会忽略整条分支，重新勾选会恢复切片数量和下级开关。

### 自定义验证器

`Predicate.custom(validator)` 仅开放默认基点的基础事实。需要其它世界信息时，使用带 `facts`、`customFacts`、`offsets` 和 `controllerOffsets` 的形式声明所有读取项。两种偏移都随结构朝向变换：`offsets` 相对当前结构基点，`controllerOffsets` 相对控制器。

例如，下面的采样函数读取当前位置亮度；验证器从复制后的事实中判断是否达到 8。把 `enoughLight` 放入结构的 validators 或相应位置的 predicate 后才会参与结构判断：

```zenscript
#loader crafttweaker
import crafttweaker.data.IData;
import crafttweaker.world.IWorld;
import crafttweaker.world.IBlockPos;
import mods.prototype_eng.structure.Query;
import mods.prototype_eng.structure.Predicate;
import mods.prototype_eng.structure.Facts;

var light = Query.create("example:light", function(world as IWorld, position as IBlockPos) {
    return world.getBrightness(position) as IData;
});
var enoughLight = Predicate.custom([], [light], [[0, 0, 0]], [], function(facts as Facts) {
    return facts.read(light).asInt() >= 8;
});
```

`Query.create(id, capture)` 在服务器主线程读取 `IWorld` 与 `IBlockPos`，并把结果返回为 `IData`。返回值被复制后才会给 `Facts` 验证函数使用。验证器通过 `Facts.read(query)`、`at(...)`、`atWorld(...)` 和 `controller` 查看快照。未声明或不可用的事实不能读取；验证器禁止捕获 World 引用再直接查询世界。

若 JSON 结构要引用脚本谓词，调用 `predicate.register(id)` 在结构谓词注册阶段声明它。该注册只把 predicate 加到可查找表，不会自动把 predicate 应用到结构；JSON 再通过该 ID 引用它。

## 声明并行控制器

`mods.prototype_eng.ParallelController` 必须在 `#loader preinit` 阶段创建并注册。

| 方法                                  | 参数与行为                                                                                       |
|---------------------------------------|--------------------------------------------------------------------------------------------------|
| `create(id, translationKey, maximum)` | 创建定义；ID 唯一，语言键取对应中英文件，maximum 为正 int。                                      |
| `model(modelId)`                      | 指定含 `normal` 与 `inventory` 变体的方块状态资源并返回当前定义；省略时使用 `prototype_eng:parallelization_controller`。 |
| `register()`                          | 注册额外方块/物品/默认实体；之后不能继续修改或重复注册。                                         |

```zenscript
#loader preinit
import mods.prototype_eng.ParallelController;
ParallelController.create("example:parallel_module", "tile.example.parallel_module.name", 32)
    .register();
```

内置五级默认最大贡献为 4、16、64、256、512，分别为普通、强化、精英、超级、终极；文件
`config/prototype_eng/parallel_controllers.cfg` 可修改。右键 GUI 选择 0 到最大值的当前贡献。

机器 `attribute("prototype_eng:process_parallelism", internal)` 是内部贡献；结构中的控制器当前贡献相加后，受
`attribute("prototype_eng:max_process_parallelism", cap)` 限制。未声明 cap 时为 `Integer.MAX_VALUE`
。多线程和跨配方工作共用此整机额度，已运行进程不因降低额度被取消。

## 配置仓室

`ResourceSide.itemEquivalent(slots, capacity)` 按槽数和单槽物品等价值设置资源容量。流体默认以 1000 mB 折算一个物品单位。带代表资源和比例的重载用于自定义资源类型。`nativeCapacities(slots, resources)` 直接按每种 AEKeyType 的原生单位设置上限，同一种 AEKeyType 不能重复。

`EnergySide.create(capacity, transfer)` 分别指定 FE 容量和外部单次传输限额，机器内部消耗及产能不受传输限额约束。`Configuration.resources/energy(tier, input, output)` 将两侧设置组合成一阶仓室；input/output 可各自为 null，但不能同时为空。两侧均提供时形成混合仓，彼此仍是独立存储。

`configureDefaults(configurations)` 设置启动时的默认仓室容量。`request(server, configurations)` 只能在对应服务器主线程调用，返回异步 `Update`。由后续服务器回调检查 `done`，完成后再读取 `result`，禁止在主线程循环等待。顶层更新完成不代表每个仓室都已经应用设置，`hostStatuses` 会说明哪些仓室因忙碌或容量不足等待处理。运行中需要传入的 `IServer` 必须由实际服务器上下文提供，脚本没有用于伪造服务器对象的工厂。

## 研究与奖励

`ResearchFormula.create()` 创建网络资源公式。`.constant(type, total)` / `.affine(type, base, slope)` 添加总量；`.perTick(type, limit)` / `.affinePerTick(type, base, slope)` 添加单站每 tick 上限。对于研究时间 T，总量 R 与上限 u 按 `R = u × T`、`u = R / T` 换算，数量为 double，不取整。`affine` 的实际值为 `base + slope × (目标等级 - 本段首级)`。同一资源的多次添加相加，包括混用总量与 tick 定义；合计总量除以 T 得到最终单站上限。只接受网络资源，手动研究禁止网络资源需求。

`ResearchStage.create(first, last, tier, durationTicks, formula)` 创建连续等级段。`durationTicks` 为正 long，单位为单站基准 tick；两台实际工作站在条件充足时可每服务器 tick 合计推进 2 tick。各 stage 必须完整且无重叠地覆盖 `1..maxLevel`。必须先完成 formula 定义，再传给 stage，后续禁止修改该 formula。

`.material(requirement)` 只接受静态总量输入，例如 `Requirement.resources(id, inputs, [])`。禁止逐 tick 输入、输出、概率、模糊或动态输入以及自定义来源分配；手动研究只接受物品。同种 AEKey 合并为一种材料，数量使用 long。材料逐种支付，每次实际支付都减少该种剩余需求；不要求各材料同时凑齐。开放进度比例按 `Σ(已付量 / 总量) / 材料种类数` 计算，没有材料要求时为 1。例如 A×2、B×10、C×100，支付 A×1 开放 1/6，缺少 A 可以先支付 B 或 C。

每项网络资源在已支付材料开放的比例内独立累计。网络增量取普通设备结算后余额、各参与站 `min(研究单站 tick 上限, 本站资源速率)` 之和、剩余总量及已支付材料开放的额度中的最小值。总时间必须同时受材料开放比例和每项网络资源累计比例限制，只能推进这些比例支持的完整 tick；任一正需求的网络资源累计为 0 时不能推进。供给较快的资源可以先累计，落后资源补足后再继续推进总时间。每台实际工作站占 1 并发并支付工作 FE；只有材料付款、尚不足以开放一个完整时间 tick 时，也会由一台站承担这次工作费用。

每个队伍按研究 ID 和目标等级分别记录进度。队列最多容纳 5 项，每次只推进队首。调整顺序、移出队列或卸载研究站都会保留已投入的材料、网络资源和研究时间，重新入队后可继续研究。

同队的研究站可以跨维度协作，使用普通设备工作后剩余的并发额度和网络资源。普通研究汇总符合条件的同队研究站输入，手动研究只使用当前在线贡献者的背包。界面按 `剩余可用 / 剩余需消耗` 显示材料，可用量最多显示到剩余需求量。详见 [Java 研究 API](api.md#研究与计算网络)。

first/last 包含首尾等级，tier 为 0 时由玩家手动投料，正数表示研究站阶数。`prerequisite(id, minimumLevel)` 要求前置研究达到指定等级，`mutex(id, minimumLevel)` 则在对应研究达到该等级时阻止这一阶段。奖励方法的 level 是研究的实际等级，必须位于本段范围内。

`Research.create(id, maxLevel, specialOnly, deliveryPolicy, stages, condition)` 组装整项研究。maxLevel 是最大等级，specialOnly 限制普通研究入口，deliveryPolicy 选择 `DATABASE_AND_ITEM` 或 `ITEM_ONLY`，只控制下载方式；普通研究完成一律写入完成时各队员的个人等级。`stages` 是等级段数组，condition 是入队资格函数。下载等级费用由下载配方定义，研究不设置该参数。配置完毕调用 `register()` 提交定义。

注册前可调用 `.visibility("AFTER_PREREQUISITES")` 设置总览可见性。可选 `ALWAYS`（默认，不主动隐藏）、`AFTER_PREREQUISITES`（达到所有前置要求等级后可见）、`AFTER_COMPLETION`（本研究完成至少一级后可见）。任何隐藏的前置都会隐藏依赖它的研究。此设置不改变入队条件；服务端基础展示文件的 `visibility` 字段可以覆盖脚本设置。

`Research.alwaysAllowed()` 表示资格函数不增加额外条件，实际权限仍会由服务器规则检查。自定义资格函数读取 `targetLevel`、`networkCenterLevel`、`sharedLevel(researchId)` 和 `available(resource)` 等捕获事实，返回 bool；它不能修改资源或把当前数量当作后续工作已经预留的数量。`unlock(effectId, targetId, level)` 声明达到指定等级后的解锁效果，必须在研究定义被注册前完成。

服务端 `config/prototype_eng/research_content/` 的 `data/<namespace>/<path>.json` 提供基础展示，`data/<pageId>.json` 定义分页成员、布局和 `priority`（越小越靠前）。客户端按当前语言叠加名称、简介、说明与奖励组文字。图标内置 `item`、`fluid` 和 `icon` 三种类型，扩展解析器由 Java addon 在客户端注册；奖励组文字在 `rewards` 对象中按完整组 ID 提供。具体文件格式与编辑方式见[研究基础内容与分页](docs/api/mod-resources.md#研究基础内容与分页)及[Java 研究 API](api.md#研究与计算网络)。内容文件不注册业务研究。

研究总览的打开入口由 Java addon 使用 `ResearchGuiAccess` 封装，脚本不注册默认打开按键或物品，也没有自动打开总览的方法。管理员通过 `/pe research edit [在线玩家名]`（命令权限等级 2）打开编辑模式，省略参数开自己，控制台须指定目标。目标玩家无需 OP，授权限于本次容器，关闭或换容器以及授权者离线、重连或失权后撤销。编辑模式右键可创建空分页、移入已注册研究及编辑 JSON；基础展示保存到服务端，语言文字用收到的基础展示校验后保存到当前客户端。总览视角单独保存在客户端，Java 打开、编辑和保存方法见 [API](api.md#研究与计算网络)。

`ResearchServer.permissions(callback)` 设置服务端权限回调。回调的 action 和返回值使用 Java 对应枚举的字符串名称；不添加特例时调用 `context.standardDecision(action)`。在启动阶段注册，否则研究服务可能已完成初始化。

`ResearchReward.create(groupId)` 创建可领取的奖励组，链式 `.item(childId, resource)` 添加物品奖励，`.event(childId, callback)` 添加自定义交付函数。总览按需取得奖励展示，物品显示为数量槽，事件显示 ID，多个子项自动换行。自定义展示类型由 Java addon 注册。childId 在组内必须唯一且保持稳定。事件结果为 `APPLIED`、`ALREADY_APPLIED` 或 `RETRY_LATER`，分别表示本次已交付、此前已交付和稍后重试。使用玩家、研究、等级、奖励组和 child ID 组成的事件身份去重；保存确认失败可能导致回调重试，不能再次发放已经完成的奖励。

脚本奖励组使用默认展示：物品显示原生槽位，事件显示子项 ID。奖励组标题和说明通过基础展示与语言文件填写；自定义奖励展示类型由 [Java API](api.md#研究与计算网络) 注册。

`ResearchDownloads.register(id, material, researchId, researchLevel, levelCost, outputTemplate)` 注册单输入、单输出的研究下载配方。每次消耗一件 material，产物及数量来自 outputTemplate，researchLevel 为配方要求的研究等级，levelCost 为来源付款等级，允许 0。附加 callback 的重载使用 `callback.createOutput(context)` 返回实际产物，返回 null 或空物品表示本次不匹配，不产生无对应输出的错误提示；outputTemplate 用于 JEI 静态展示。必须保证回调只构造输出，禁止扣库存、修改研究或世界。

实现 Java `ResearchDiskCarrier` 接口的物品直接支持默认存盘操作，不需要在脚本注册。空盘下载每次支付来源 1 级并编码所选研究的 1 级，不接受下载等级参数。服务端费用预览依据来源付款后队伍可见等级的实际下降，下降为 0 时显示“无”。

`ResearchImports.register(id, material, researchId, levels, output)` 注册物品导入数据库的配方，每次消费一件输入，把该研究的已存等级累加 levels，再生成输出。最高等级、目标数据库阶级、容量和互斥要求必须通过，不能用取最大值代替累加。导入不扣队伍来源研究等级。附加 callback 的重载接收 `ResearchImportContext`，返回 `ResearchImportResult.create(output, tier).research(researchId, levels)`；可多次添加研究，底层使用 `addTo` 累加，返回后禁止继续修改。返回 null 表示本次不匹配。

已编码存盘由接口直接处理，每份向盘内研究累加 1 级并返回同一物品的空盘。盘的内容和物理阶级均由实际输入物品读取，不需要注册物品、metadata 或阶级对应的转换配方。

两类自定义注册均通过同一下载注册阶段发布。JEI 自动展示自定义研究下载和导入配方的输入、输出及研究说明；默认存盘下载与导入不参加 JEI，使用方自行说明。默认数据库的输入、输出槽随机器组件保存，切换模式或关闭界面不清空；云端写库继续通过云端服务方法执行。

## 网络资源与显示

`ComputingResource.network(id, translationKey, pattern)` 创建网络资源；`.computer(...)` 创建本机内部资源。库不预置资源，也不要求注册资源实例。`id` 和 `internal` 是只读属性，`pattern` 为 Java 浮点格式，例如 `%.2f FLOP/t`。资源数量和研究速率使用 double，并发为独立 long，不能加入资源数量表。

资源表为 `Reference2DoubleMap<NetworkResourceType>`，直接按对象身份处理。必须创建一次并复用同一对象；相同 ID 的第二次创建会得到不同的资源键。跨 loader 需要由 Java addon 返回包装同一 `NetworkResourceType` 的 `ZenComputingResource`；`Bindings` 只共享配方声明，不保存计算资源。库不检查单例身份或重复 ID。

`ComputingResources.create().add(resource, amount)` 累加非负有限数量，`amount(resource)` 查询当前值，缺项为 0。底层累加使用 `addTo`。必须完成数量表后再交给控制器、组件、研究站或换算定义，交付后禁止修改。`ComputingModifier.create().flat(resource, amount)` 添加固定修饰，`.multiplierPpm(resource, amount)` 添加百万分比增量，`500000` 表示额外 50%。

Java 自定义资源实现 `NetworkResourceType`，包含 `id()`、`internal()`、`packetType()`、客户端 `displayName()` 和 `format(double)`，并实现 AE 的 `PacketWritable.writeToPacket(ByteBuf)`。自定义包布局在两侧初始化时通过 `NetworkResourcePackets.register(packetType, decoder)` 提供解码器；默认格式资源已内置解码器。这里只注册包布局，不逐项注册资源。

网络中心显示资源的供给量和占用量。计算机内部资源只供本机使用，不加入团队资源表。

## 默认网络设备

在 `#loader preinit` 中调用下列工厂，再调用 `register(revision)`。四种默认 Java 控制器均可继承，专用角色也保留接口实现方式。

| 工厂 | 参数及行为 |
| --- | --- |
| `MachineType.networkCenter(id, translationKey, structureId, level, threadCapacity, energyPerTick)` | 正整数网络等级、非负 long 并发和 FE/t；活动中心提供等级与并发，实际生效时扣 FE。 |
| `MachineType.researchStation(id, translationKey, structureId, level, rates, energyPerTick)` | 正整数研究站等级、`ComputingResources` 速率表和非负 long FE/t；缺项速率为 0，实际参与研究时扣 FE。 |
| `MachineType.computer(id, translationKey, structureId, concurrencyLimit, resourceLimits, recipes)` | 非负 long 总并发上限、`ComputingResources` 资源上限及 `ComputerRecipe[]` 换算定义；未列资源没有额外控制器上限。 |
| `MachineType.dataCenter(id, translationKey, structureId, level, capacity)` | 非负整数等级、正整数容量；容量按不同研究条目数计数，内容及回执由持久存储组件保存。 |

中心还提供 `(id, translationKey, structureId, level)` 和 `(id, translationKey, structureId, level, energyPerTick)` 两个重载，省略的并发为 0，省略的 FE 为 0。这些工厂不需要 `processing` 或普通配方工作槽。计算机只在声明纯输入配方时执行 tick，默认异步，本体不收 FE；组件决定其工作 FE。

中心不占并发。计算机启动前必须由中心或其他已获准设备先提供 1 份并发，不能用自己的待生效供给启动。活动数据库占 1 份；计算机和数据库优先于普通设备。研究站在普通设备后使用剩余并发，实际工作时每站占 1 份。条件相同时使用持久 UUID，准入不依赖加载顺序。

默认计算机只从运算仓采集组件。四级运算仓分别为 1/2/3/4 槽，物品每槽 1 件，非物品每槽容量为 1000/4000/16000/64000。物品的 `Item` 必须实现 Java `NetworkComputerComponent`；非物品接受已注册的任意 AEKey 类型。允许外部插入和抽取，没有自动输入或输出。组件缓存由运算仓组成变化事件更新。

数据库只会自动升级库中已有且满足条件的多等级研究。首次存入一项研究时，需要下载或导入。配方只查询队伍当前启用的数据库，多台数据库的内容不会合并。

普通控制器使用 `.requiresNetwork(true/false)` 覆盖 `config/prototype_eng/controllers.cfg` 的 `network.defaultRequiresNetwork`，默认 false。未显式覆盖时，配置默认值和已声明网络角色决定共同工作门限。显式 false 只取消共同联网门限，保留配方自身的网络资源和研究要求；四种默认专用控制器始终保留其网络角色。

## 计算机组件与配方

组件物品由 Java 实现 `NetworkComputerComponent.capture(item, computer)`，返回 `Capture(concurrencyPerItem, resourcesPerItem, requiredResources, energyPerTick, current)`。单件物品的并发和资源没有固有上限；供给、消耗的资源表均为 double/R2D，并发和 FE 为 long。全部组件的消耗必须完整满足；任一种资源或组件 FE 不足时，全部组件供给归零，不扣组件 FE，已经支付的完整换算份数仍保留。

`ComputerComponent.fixed(resources).register(item)` 为已有物品身份登记固定适配，固定供给的并发为 0、FE 为 0、需求为空。默认运算仓仍要求物品自身实现组件接口，登记适配不会改变运算仓的接收规则；接口实现优先于适配表。需要脚本使用动态供给、并发或消耗时，由 Java addon 创建并提供对应 `ZenComputerComponent`。

`ComputerRecipe.create(id, Resource[] unitInputs, ComputingResources unitResources)` 定义一份材料换算。组件结算时按缺口计算 `ceil(缺口 / 每份产出)`，多产出取各资源所需份数的最大值，多个定义按声明顺序补足剩余缺口；无缺口不扣材料。例如 1 mB 水换 1 冷却，2500 冷却消耗 2500 mB；3 mB 换 3 冷却时消耗 2502 mB。

材料不足时尽量支付已有完整份数；一份多输入必须全部满足，不足一份不消耗、不按比例产出。换算仅供本机组件使用，即使定义的资源类型为网络资源，换算余量也不向网络提供、不跨 tick 累计。对外资源由满足消耗的组件提供。定义清单同时自动进入计算机 JEI 分类，材料和资源按“每份”展示。

`ComputerInputRecipe.create(id, revision, int duration, Requirement[] inputs, callback)` 定义普通时长的纯输入配方，再用 `.computerInputRecipe(recipe)` 加入计算机声明。回调默认随工作阶段执行，也可在 `callback` 前传入 `async as bool`，传 `false` 只将此回调切换到主线程。它使用普通 START/TICK/END、等待及保存机制，每个定义独立运行一个进程，共用计算机已取得的 1 份并发。输入需求禁止物料和 FE 输出；普通静态、模糊、动态输入及来源分配可继续使用。

结束时的一次输入使用 `ComputerInputRecipe.endInput(requirement)` 包装只声明 START 输入的需求，例如 `endInput(Requirement.resources(id, inputs, []))`。回调没有固定输出参数，通过 `event.values` 修改资源、并发、需求或能耗倍率。成功阶段的修改用于下一服务器 tick 的供给结算；失败撤回该阶段修改，已成功支付的 START 不重付，未继续工作时不延用旧效果。组件停供不会取消纯输入进程。输入定义和阶段状态自动保存，修改定义、顺序、输入或回调时必须更新装配及配方 revision。

## 网络设备与纯输入事件

`Events.onDevice(callback)` 注册全局监听，`.networkEvent(callback)` 注册机器类型监听。两种入口的类型均为 `mods.prototype_eng.network.DeviceEvent`，回调在服务器所属线程执行，公开 `network`、`values` 和 `machineType`。全局监听先于类型监听；一次 tick 可以重复发布，必须只修改本次 `values`，禁止直接扣材料、修改其他设备或累加外部持久状态。

`event.network` 是 `Data`：`teamId`、`tick`、`devices` 为只读属性，`hasDevice(typeId)` 查找本队本次捕获中已经成型的指定类型。`devices` 包含同队全部已加载、身份有效的设备，也包括未成型和未获准设备；每项 `Device` 提供 `type/id/owner/role/level/formed/dimension`。需要遍历时先保存 `devices` 数组，再按索引读取。快照来自事件及费用结算之前，不能当作修改后的最终供给，也不能保留到后续发布。

`event.values` 是 `Values`，包含 `resources`、`required`、`researchRates` 三个 `ResourceMap` 和可读写的 `concurrency`、`energyMultiplier`。`ResourceMap.get(type)` 查询，`set(type, amount)` 替换，`add(type, amount)` 用 `addTo` 累加，`remove(type)` 删除；`add` 可用负数扣减，但结果必须为非负有限值。资源键仍必须复用同一单例。修改完成后禁止保留并继续操作这些对象。

纯输入回调参数为 `mods.prototype_eng.network.ComputerRecipeEvent`，同样提供 `network`、`values`，另有 `stage`（`START/TICK/END`）、`progress`（double）和 `duration`（int）。每个工作 tick 从组件基础值重建候选值，连续效果应在 TICK 阶段修改。

```zenscript
import mods.prototype_eng.network.Events;
import mods.prototype_eng.network.DeviceEvent;

Events.onDevice(function(event as DeviceEvent) {
    if (event.network.hasDevice("example:efficiency_module"))
        event.values.energyMultiplier = event.values.energyMultiplier * 0.9;
});
```

## 普通配方的网络要求

`Builder` 和 `Pool` 均可直接调用 `.requireResearch(id, minimumLevel)` 和 `.requireNetworkResource(resource, amountPerWorkUnit)`。前者检查活动数据库内的研究等级，后者声明单并行每个工作单位的网络资源消耗。池方法返回新池，必须使用返回值注册。池内已有和后续追加的配方都会继承条件。

```zenscript
val recipe = Builder.from(baseRecipe)
    .requireResearch("example:automation", 2)
    .requireNetworkResource(compute, 4.0)
    .build("v2");
Pool.create("example:processing", "pool.example.processing", [recipe])
    .requireResearch("example:automation", 1)
    .requireNetworkResource(compute, 8.0)
    .register();
```

同一研究取最高等级，同一资源累加。上例的 JEI 页面会自动显示二级研究的本地化名称和 12 单位资源需求。正时长配方每个成功运行的 tick 按实际工作量消耗，零时长配方在开始时消耗，结束时复核权限。临时失去网络条件会等待并保留进度。

批量需求可用 `NetworkRequirements.create().research(id, minimumLevel).resource(resource, amountPerWorkUnit)` 构建，再传给 `builder.networkRequirements(demands)`、`pool.networkRequirements(demands)` 或 `Requirement.network(id, demands)`。提交后禁止继续修改该需求对象。`demands.bind(recipe, priority)` 仅供目录扩展使用，绑定具体的配方对象，替换后必须重新绑定。

`NetworkRecipes.register(priority, callback)` 在目录发布时追加要求，数值小的优先，同优先级保持注册顺序。回调参数为 `(NetworkRecipeContext, NetworkRequirements)`；上下文提供 `id/durationTicks/maxConcurrentThreads/requirements`，以及 `matches(recipe)` 和 `inGroup(groupId)`。它处理配方声明，不读取运行机器。

`NetworkConfiguration.create(id, roleName, level, supply, modifier, dataCenterCapacity, defaults)` 安装普通控制器的所有权、角色和网络配方组件。`roleName` 为 `NETWORK_CENTER/COMPUTER/RESEARCH_STATION/DATA_CENTER/DEVICE`；只有 DATA_CENTER 使用正容量，其他角色容量为 0，中心和研究站等级为正。COMPUTER 加入组件采集器，DATA_CENTER 加入持久存储。该方法没有并发参数，也不创建上述专用控制器；需要默认设备行为时使用对应的 `MachineType` 工厂。

Java 接口见[研究与计算网络](api.md#研究与计算网络)和[计算机与运算仓](api.md#计算机与运算仓)。

## 客户端渲染与 JEI

`RenderBindings.gecko()` 创建 Gecko 绑定 builder，设置 geo、texture 和可选 animation 后，调用 `bindGeckoToMachineType(machineId, binding)`、`bindGeckoToComponentType(componentId, binding)` 或 `bindGeckoToStructure(machineId, structureId, binding)` 提交。登记后必须停止修改该 builder；动画层列表由声明和派生缓存只读借用，禁止追加或修改已有层。这些 ZS 方法只登记资源声明，可放在普通脚本中；实际模型读取和渲染由客户端处理。

`geo/texture/animation` 接受资源路径，前两项必填。`defaultAnimation` 选择默认动画，`animationLayer` 按顺序增加动画层，`animationStateKey/animationLayersStateKey` 从普通数据读取动画名或以逗号分隔的动画层。`modelOffset` 与 `yOffset` 调整模型位置；`pass` 接受 `default`、`transparent`、`bloom`、`bloom_transparent`；`sliceMode` 选择切片每段绘制或整个结构只绘制一次。

例如，模型与纹理文件位于资源包中时，用以下声明把它们绑定到熔炼机：

```zenscript
#loader crafttweaker
import mods.prototype_eng.render.RenderBindings;

var model = RenderBindings.gecko()
    .geo("example:geo/smelter.geo.json")
    .texture("example:textures/blocks/smelter.png");
RenderBindings.bindGeckoToMachineType("example:smelter", model);
```

`Options.create(chanceOverlay, candidates)` 创建某个配方池的显示设置；`candidates` 选择 `alternatives` 或 `expanded`。`Options.defaults(...)` 设置全局默认值，`pool.jeiOptions(...)` 则只设置指定池。

脚本 `Page.named(id)` 引用 Java 页面注册时提供的 ID。该调用只取得注册句柄，不创建布局。Java 客户端需先通过 `ScriptJeiEvents.page(id, page)` 注册实际 `RecipePoolJeiPage`，脚本再调用 `customJeiPage(...)` 使用它。Java 的模型对象和 JEI 页面类必须仅从客户端初始化入口加载；脚本中的声明本身可在专用服务器解析。

完整示例按 [机器声明](docs/api-examples/zs/00_machine.zs)、[切片与子结构](docs/api-examples/zs/10_content.zs)、[配方与自定义回调](docs/api-examples/zs/20_extensions.zs)拆成三个脚本。

AE 原生物品文本通过 Text.item 创建，脚本可使用 CustomTexts.register 注册自定义文本类型，完整开放显示、JSON 和网络编解码回调。方法与示例见[ZS 文本组件](docs/api/text-components.md)。
