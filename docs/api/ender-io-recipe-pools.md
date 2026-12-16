# Ender IO 配方池

[API 目录](../../api.md) · [ZenScript 参考](../../api-zs-reference.md)

支持 Minecraft 1.12.2 的 Ender IO 5.3.72 和 EnderCore 0.5.78。创建池时只保存参数，首次读取配方时需要安装 Ender IO 的机器模块。

Java 类型位于 `com.circulation.prototype_eng.api.recipe.importing.enderio`。ZenScript 使用 `mods.prototype_eng.recipe.importing.enderio` 下同名类型，调用 `create(id, titleKey, revision[, callback])` 后用 `register()` 注册。喷漆机在回调前另接收涂料物品。所有池默认使用 `general`。

| 设备 | 池类 | 默认导入行为 |
| --- | --- | --- |
| 合金炉 | `AlloySmelterRecipePool`、`FurnaceRecipePool` | 分别读取合金配方和机器的原版熔炼模式。 |
| SAG 磨粉机 | `SagMillRecipePool` | 保留全部产物及逐件独立概率，按未使用研磨球时的基础配方导入。 |
| 切片拼接机 | `SliceAndSpliceRecipePool` | 保留材料和产物。加工要求库存内有可用的斧和剪刀。 |
| 发酵罐 | `VatRecipePool` | 按合法槽位备选组合计算原生流体投入和产出。 |
| 灵魂绑定器 | `SoulBinderRecipePool` | 为每种支持的生物展开配方，按实际灵魂瓶计算产物，返还空瓶。 |
| 附魔器 | `EnchanterRecipePool` | 为可达的附魔等级展开配方，按原生规则计算书、材料和青金石。 |
| 有线充电器 | `WiredChargerRecipePool` | 使用原生充电预览逻辑获取空电样品、充电后的 NBT 和实际 FE 变化。 |
| 喷漆机 | `PainterRecipePool` | 传入一种涂料作为可复用材料，按原生模板生成该涂料可加工的目标和 NBT。 |
| 天气方尖碑 | `WeatherObeliskRecipePool` | 从原生天气任务读取流体和耗电，完成时在控制器位置发射对应火箭。 |
| 斯特林发电机 | `StirlingGeneratorRecipePool` | 使用原生燃料时长、FE/t 及容器返还。 |
| 燃烧发电机 | `CombustionGeneratorRecipePool` | 读取注册燃料及冷却液组合，按原生燃烧计算结果转为整数流体配比和 FE/t。 |
| 僵尸、弗兰肯僵尸、末影发电机 | `ZombieGeneratorRecipePool`、`FrankenZombieGeneratorRecipePool`、`EnderGeneratorRecipePool` | 使用各自流体、桶燃烧时长及 FE/t。 |
| 岩浆发电机 | `LavaGeneratorRecipePool` | 使用配置的岩浆消耗和基础电容下的标称 FE/t。 |

加工设备使用基础电容配置换算默认时长，开工时扣除对应总 FE。发电配方在运行时按 tick 输出。岩浆发电机的环境散热、副产物和过热属于原机的世界行为。切片拼接机的工具作为存在条件处理。原生电动刷怪笼和太阳能板属于持续运行设备。合成器使用 Forge 合成表。

## 回调

普通回调接收 `recipe` 和 `details`。`details` 提供 `sourceId`、`minimumTier`、`energyInput`、`energyOutputPerTick`、`variant` 和 `enchantmentLevel`。`variant` 按池提供设备的变体标识，例如目标生物 ID、附魔 ID、研磨球增益模式、液体配方逻辑或目标天气。返回 `false` 跳过一条配方。

经验回调只提供设备实际使用的单位。

| 池 | 回调的额外参数 | 单位 |
| --- | --- | --- |
| `EnchanterRecipePool` | `int xpLevelCost` | 原版等级，取 Ender IO 当前配置下的原生扣级数。 |
| `SoulBinderRecipePool` | `int xpPointCost` | 原版经验点，取灵魂绑定器实际从经验容器扣除的点数。 |

PE 默认通过 Ender IO 的液态经验消耗支付这些费用。灵魂绑定器按实际点数换算 mB。附魔器将从 0 级达到 `xpLevelCost` 的累计经验换算为固定 mB，作为库存机器的默认材料。创建回调可以替换默认经验材料，接入自己的经验来源。

```zenscript
import mods.prototype_eng.recipe.importing.enderio.EnchanterRecipePool;

val pool = EnchanterRecipePool.create("example:eio_enchanting", "pool.example.enchanting", "v1",
    function(recipe, details, xpLevelCost) {
        return xpLevelCost <= 30;
    });
pool.register();
```
