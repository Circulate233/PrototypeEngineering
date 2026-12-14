# 星辉魔法星能仓与配方池

安装 Astral Sorcery 1.10.27 后注册星能输入仓和输出仓，方块 ID 分别为 `prototype_eng:starlight_input_hatch` 和 `prototype_eng:starlight_output_hatch`。模型在 PE 机械外壳上直接引用星辉魔法的普通水晶石和天体水晶石纹理。

输入仓可见天空时按原生夜间分布、坐标星能密度和高度采集，也可通过星辉魔法的连接工具接收水晶或透镜的星光束。输出仓用星辉魔法原生网络向链接目标发射生息座星光。星能余额随仓室保存，每仓容量为 200,000 点，输出仓最多每 tick 释放 2,000 点。原生光束的一单位按祭坛使用的比例换算为 200 点。星辉魔法负责光束路由、链接持久化和传输损耗。

两种仓室方块使用 `HatchBlock`，物品使用 `PrototypeBlockItem`，方块实体以 `AEBaseTile` 接入星辉魔法的发射和接收接口。已有方块实体 ID、星能余额和链接存档可继续读取。拆除仓室时移除原生网络节点，区块卸载时保留节点与链接。

仓室界面直接继承 `AEBaseGui`，通过 `AEBaseContainer` 同步余额、容量和当前星座。星图由星辉魔法原生绘制，悬停时显示星座名。输入仓显示最近 20 tick 内收到的星座光束，输出仓显示发射星座。星能由独立配方需求读写。

## 配方

Java 使用 `AstralRequirements.starlight(id, input, inputPerTick, outputPerTick, output)`。四个数量依次为开工输入、每 tick 输入、每 tick 输出和完工输出。需求可从同方向的多个仓室分配，按实际并行数缩放。余额或容量不足时保留当前进度，当前阶段的提交和撤销沿用 PE 的预留事务。

`AstralRequirements.constellation(id, name)` 检查控制器上方天空和星辉魔法的星座出现规则。`starlightFocus(id, name)` 检查结构输入仓最近收到的同名光束。星座名可用 `aevitas` 这样的短名或完整翻译键。JEI 用普通水晶石和天体水晶石分别显示独立的星能输入及输出，数量和阶段显示在图标提示里。

```zenscript
import mods.prototype_eng.recipe.Builder;
import mods.prototype_eng.recipe.Requirement;

val draft = Builder.create("pack:stellar_alloy", 120);
draft.addRequirement(Requirement.starlight("pack:light", 4000, 20, 0, 0));
draft.addRequirement(Requirement.constellation("pack:night_sky", "aevitas"));
```

## 导入设备配方

Java 公开类位于 `com.circulation.prototype_eng.api.recipe.importing.astralsorcery`，ZenScript 类位于 `mods.prototype_eng.recipe.importing.astralsorcery`。每个池在首次读取时枚举原生注册表。回调的前两个参数为可编辑配方和来源 ID，返回 `false` 可排除该条配方。祭坛、注魔器、研磨台和星光转化通过 Java 的 `withDetails` 或 ZenScript 的 `createWithDetails` 获取下表中的额外参数，原两参数回调继续可用。光井通过 Java 构造函数或 ZenScript 的 `create` 传入详细回调。

| 类名 | 回调附加参数 | 读取与转换 |
| --- | --- | --- |
| `AltarRecipePool` | `String tier, int starlight, boolean nighttime, String focus, String upgradeTo, ItemStack preview, boolean requiresAdapter` | 保留各阶祭坛材料、原时长、星能、夜间与聚焦条件。升级以原阶祭坛物品为额外材料，产出目标阶祭坛。水晶工具、透镜、聚能水晶及原生装备升级等配方按实际材料计算产物。 |
| `InfusionRecipePool` | `int poolCount, float consumptionChance, boolean consumeMultiple, boolean acceptsChalice, ItemStack preview, boolean requiresAdapter` | 液态星能按原液池数检查库存，保留单池或多池的消耗概率。水晶工具充能保留实际投入物品的数据，并调用原生注魔器配方计算产物。 |
| `TransmutationRecipePool` | `double beamCost, int starlight, String focus, ItemStack input, IBlockState outputState` | 原生方块状态转换为物品，光束成本换算为星能点数，按原配方检查输入仓聚焦。 |
| `GrindstoneRecipePool` | `float doubleChance, ItemStack preview` | 按实际输入调用原生研磨逻辑。无效果时退回原物品，物品破损、变化及倍增按原生结果结算。 |
| `LightwellRecipePool` | `ItemStack catalyst, FluidStack fluid, float productionMultiplier, float shatterMultiplier, int color` | 从原生和脚本注册表导入催化剂，按原生匹配规则取料。每批 20 tick，从仓内结算等效星能，按倍率产液，按累计破碎概率结算是否返还实际投入的催化剂。 |

祭坛阶位采用原生枚举名，例如 `DISCOVERY` 和 `ATTUNEMENT`。无聚焦或升级目标时，相应字符串为 `null`。ZenScript 中物品、流体、方块状态分别为 `IItemStack`、`ILiquidStack` 和 `IBlockState`。空物品展示在 Java 中为 `ItemStack.EMPTY`，在 ZenScript 中为 `null`。光井回调的 `fluid` 以 1 mB 表示流体类型，`color` 为 ARGB，原生条目未指定颜色时为 `0`。

祭坛和注魔器详情回调的 `preview` 使用原生 `getOutputForMatching()` 的独立副本，可在服务端读取。禁止在配方导入期间调用 `getOutputForRender()` 等客户端渲染接口。实际产物继续按材料或适配回调结算。

额外模组若用原生方块实体计算产物，详细回调会收到 `requiresAdapter = true`。此时配方草稿包含可转换的输入和条件，回调用 `addOutput` 或 `onResults` 定义机器产物，也可返回 `false`。未配置详细回调时，这类条目会记录跳过原因。

```zenscript
import mods.prototype_eng.recipe.importing.astralsorcery.AltarRecipePool;

val pool = AltarRecipePool.createWithDetails("pack:astral_altar", "pool.pack.astral_altar", "v1",
    function(recipe, sourceId, tier, starlight, nighttime, focus, upgradeTo, preview, requiresAdapter) {
        return tier == "DISCOVERY" && !requiresAdapter;
    });
pool.register();
```

星能点数属于独立需求，液态星能属于普通流体材料。PE 光井以固定批次运行，按每 tick 一单位原生光束在开工时结算本批星能。在批次内逐 tick 按原生概率判定破碎，只结算催化剂破碎当 tick 及之前的产液。产液的小数部分以概率结算为 1 mB，JEI 显示预期产液量。天空、坐标和原生光束对星能供给的影响由星能输入仓处理。
