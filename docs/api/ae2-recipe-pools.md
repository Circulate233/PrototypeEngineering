# AE2 Supergiant 配方池

[API 目录](../../api.md) · [ZenScript 参考](../../api-zs-reference.md)

Java 包为 `com.circulation.prototype_eng.api.recipe.importing.ae2`，ZenScript 包为 `mods.prototype_eng.recipe.importing.ae2`。各池在首次读取时从 AE2S 或 Forge 的当前注册表导入。回调先接收可编辑的配方和来源 ID，再接收下表中的设备参数。返回 `false` 排除该条配方。石英切割和存储元件升级回调提供 Forge 配方 ID。其余无注册 ID 的来源按来源数据生成 ID。

| 池 | 回调附加参数 | 转换规则 |
| --- | --- | --- |
| `InscriberRecipePool` | `String mode, long energyFePerTick, ItemStack[] top, ItemStack[] middle, ItemStack[] bottom` | 保留各槽候选。压印只消费中间材料并检查两侧模板，压制会消费两侧材料。 |
| `ChargerRecipePool` | `long energyFe, ItemStack[] input` | 读取充能转换配方，采用 5 tick 的固定工时并在开工扣除换算后的原生能耗。 |
| `CrystalAssemblerRecipePool` | `String fluidId, long fluidAmount, int[] itemAmounts, long energyFePerTick` | 保留各物品组数量和流体 AEKey，流体数量保持 `long`。没有流体时 `fluidId` 为空字符串。 |
| `CrystalFixerRecipePool` | `IBlockState inputState, IBlockState outputState, int fuelAmount, double successPercent, long energyFe` | 消耗燃料并保留成功概率。尝试失败时返还实际投入的方块。PE 按 40 tick 和完整进度的能耗结算。 |
| `CondenserRecipePool` | `String mode, boolean fluidInput, long inputAmount` | 物质球和奇点各提供物品、流体两种输入配方。使用 AE2S 配置的原生阈值，并检查对应容量的元件。流体按 AE 每操作单位换算为 mB。 |
| `FluidTransformRecipePool` | `String fluidId, boolean entangled` | 在库存中检查一桶原生转化流体，扣除注册配方中的反应材料。 |
| `ExplosionTransformRecipePool` | `boolean entangled` | 将原生爆炸转化材料交给 PE 机器处理。量子纠缠奇点按每组并行独立生成配对频率。 |
| `EntropyRecipePool` | `String mode, IBlockState inputState, IBlockState outputState, String inputFluid, String outputFluid, boolean requiresAdapter` | 保留加热、冷却、方块、流体和掉落结果。库存无法表达的世界状态提供给创建回调。 |
| `CraftingUnitUpgradeRecipePool` | `IBlockState inputState, IBlockState outputState, ItemStack upgrade` | 消耗原合成单元方块和升级材料，产出目标方块。 |
| `QuartzCuttingRecipePool` | `int ingredientCount, ItemStack output` | 按实际投入调用原生剩余物方法，结算切割刀磨损、损坏及容器返还。 |
| `StorageCellUpgradeRecipePool` | `ItemStack inputCell, ItemStack inputComponent, ItemStack outputCell, ItemStack returnedComponent` | 使用实际投入的元件计算产物，保留元件 NBT 并返还旧组件。 |
| `StorageCellDisassemblyRecipePool` | `ItemStack cell, ItemStack[] components, boolean portable` | 检查元件为空，返还配方组件及实际安装的升级卡。便携元件的电量随原配方的能源元件返还。 |

充能器和存储元件拆解默认使用单输入池，其余使用通用池。能耗通过 AE2S 的电力倍率和 FE 单位换算。流体浸泡、爆炸转化和工具操作在 PE 内按 1 tick 的批次执行。创造样板、普通工作台合成和物质炮弹药属性由各自的系统处理。压印命名与可充电工具补电属于 AE 设备的运行逻辑。

Java 的 `ItemStack` 和 `IBlockState` 分别对应 ZenScript 的 `IItemStack` 和 `IBlockState`。压印模式参数为 `inscribe` 或 `press`，熵变模式为 `heat` 或 `cool`。回调数组按原生材料组顺序给出，空槽返回空数组。熵变无对应状态时传入 `null`，无对应流体时传入空字符串。`requiresAdapter` 为真时，回调可补齐库存输入或产物。没有回调的条目记录跳过原因。

```zenscript
import mods.prototype_eng.recipe.importing.ae2.InscriberRecipePool;

val presses = InscriberRecipePool.create("pack:processor_press", "pool.pack.processor_press", "v1",
    function(recipe, sourceId, mode, energyFePerTick, top, middle, bottom) {
        return mode == "press";
    });
presses.register();
```
