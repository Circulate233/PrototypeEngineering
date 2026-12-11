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

Java 公开类位于 `com.circulation.prototype_eng.api.recipe.importing.astralsorcery`，ZenScript 类位于 `mods.prototype_eng.recipe.importing.astralsorcery`。每个池在首次读取时枚举原生注册表。所有池的创建回调接收可编辑配方及来源 ID，返回 `false` 可排除该条配方。

| 类名 | 读取与转换 |
| --- | --- |
| `AltarRecipePool` | 读取各阶祭坛，展开中央格、外圈和聚能中继器材料。保留原时长、星能用量、夜间规则及星座聚焦。只能在原生祭坛中执行的升级，以及调用原生方块实体计算产物的配方会记录跳过原因。 |
| `InfusionRecipePool` | 读取注魔器固定产物配方。液态星能按注魔器液池数量作为前置条件，按原配方概率和单池或多池规则消耗。 |
| `TransmutationRecipePool` | 读取星光转化表。原生方块状态转换为对应物品，原生光束成本换算成星能点数。配方有星座光束限制时检查输入仓当前聚焦。 |
| `GrindstoneRecipePool` | 读取原生研磨台物品配方，按实际输入调用原生研磨计算。无效果时返还该次投入，物品变化和倍增按返回结果结算。 |

```zenscript
import mods.prototype_eng.recipe.importing.astralsorcery.AltarRecipePool;

val pool = AltarRecipePool.create("pack:astral_altar", "pool.pack.astral_altar", "v1",
    function(recipe, sourceId) {
        return sourceId != "pack:excluded_altar_recipe";
    });
pool.register();
```

星能点数属于独立需求，液态星能属于普通流体材料。光井在世界中按天空、光束和催化剂磨损持续产液，导入池覆盖上表四类设备行为。
