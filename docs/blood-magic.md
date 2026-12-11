# 血魔法仓与配方

安装血魔法 2.4.3-105 后注册生命源质仓 `prototype_eng:life_essence_hatch`、恶魔意志输入仓 `prototype_eng:demon_will_input_hatch` 和恶魔意志输出仓 `prototype_eng:demon_will_output_hatch`。气血与恶魔意志使用各自的配方需求和独立 JEI 材料。

## 生命源质仓

右击打开界面，将已绑定的气血宝珠放进中央槽。界面直接继承 `AEBaseGui`，通过 `AEBaseContainer`、`AppEngSlot` 和 AE 的库存适配器，让手动操作、Shift 转移与物品自动化共用同一格。空槽显示半透明的贤者气血宝珠及悬停提示，界面下方显示网络的 LP 余额及所插宝珠的容量上限。

同一个仓室负责 LP 的消耗和产出。仓室读取宝珠绑定的 UUID，通过血魔法的世界存档取得灵魂网络，绑定人离线时也可运行。多台机器使用同一拥有者的宝珠时，共用一个网络余额与配方预留。一次结算从结构中的一个可用网络完成。拆卸仓室时取回血宝珠，LP 仍由灵魂网络保存。

生命源质仓使用 M2 封核式模型。仓体有 36 个四边面，始终绘制。方块状态按槽位外观额外绘制独立的宝珠模型，六个等级共享 108 面几何并分别使用对应贴图。空仓和方块物品只绘制仓体。外壳开口使用透明贴图，外表面保留六个方向的剔除标记。

原生及第三方宝珠都通过槽内物品的 `IBloodOrb.getOrb(stack).getTier()` 选择外观。同一级使用同一宝珠模型，低于 1 级或高于 6 级分别使用最低或最高级外观。宝珠外观从现有槽位和存档恢复。仓室通过 AE 方块实体更新包同步一个字节的外观状态，切换等级或清空槽位时刷新方块模型。界面继续由原容器同步宝珠物品和 LP 数值。

## 恶魔意志仓

输入仓消耗自身区块的意志，输出仓向自身区块释放意志。同一区块、同一种意志共用余额与配方预留。支持 `default`、`corrosive`、`destructive`、`vengeful` 和 `steadfast`。输入需求可指定抽取后区块最少保留量。消耗量为零且保留量为正时只检查库存。输出需求指定释放后区块内的上限。

两种意志仓共用 PE 普通机械外壳，侧面叠加血魔法原生灵域测量仪图标，并使用 PE 的输入或输出指示灯。图标在运行时从血魔法资源读取。

## Java 和 ZenScript

Java 使用 `BloodMagicRequirements.lifeEssence(id, input, inputPerTick, outputPerTick, output)`、`demonWillInput(id, type, amount, minimumRemaining)` 和 `demonWillOutput(id, type, amount, maximumAfter)`。意志种类使用 `BloodMagicRequirements.WillType`，数量支持小数。

```zenscript
import mods.prototype_eng.recipe.Builder;
import mods.prototype_eng.recipe.Requirement;

val recipe = Builder.create("pack:blood_work", 80);
recipe.addRequirement(Requirement.lifeEssence("pack:lp", 100, 2, 0, 300));
recipe.addRequirement(Requirement.demonWillInput("pack:will_in", "corrosive", 2.5, 5.0));
recipe.addRequirement(Requirement.demonWillOutput("pack:will_out", "steadfast", 1.5, 80.0));
val declaredRecipe = recipe.build("v1");
```

气血支持开工输入、逐 tick 输入与输出、完工输出四个字段。恶魔意志默认开工输入、完工输出。数量随实际并行数缩放，区块保留量与上限按整个区块判定。资源不足时使用 PE 当前阶段的阻塞处理。

JEI 用虚弱气血宝珠显示 LP 输入，用贤者气血宝珠显示 LP 产出，用灵域测量仪显示相应种类的恶魔意志。时机、数量与区块限制显示在图标的提示中。

## 导入配方池

Java 从 `com.circulation.prototype_eng.api.recipe.importing.bloodmagic` 构造池。ZenScript 在 `mods.prototype_eng.recipe.importing.bloodmagic` 下用同名类的 `create` 方法创建池。首次读取才枚举血魔法登记的配方。创建回调接收可修改的配方和稳定的来源 ID，返回 `false` 排除该条。表中的参数接在 `recipe, sourceId` 之后。

| 池 | 回调附加参数 | 默认转换 |
| --- | --- | --- |
| `AltarRecipePool` | `int minimumTier, int lifeEssence, int consumptionPerTick, int drainPerTick` | 保留原生物品匹配和总 LP。时长按总 LP 除以原始消耗速度向上取整。默认使用单输入池。 |
| `AlchemyTableRecipePool` | `int minimumOrbTier, int lifeEssence, int durationTicks, String nativeRecipeClass, boolean requiresAdapter` | 导入原生 API 与旧式炼金桌注册表中的固定产物。保留原物品、时长和 LP。依赖实际材料计算的旧式配方由回调定义结果和相应条件。 |
| `TartaricForgeRecipePool` | `double minimumWill, double willDrain` | 使用恶魔意志输入仓的默认意志，检查最低存量并扣除实际消耗。消耗为零时只检查存量。 |
| `AlchemyArrayRecipePool` | `int durationTicks, String circleTexture, String effectId, boolean requiresAdapter` | 导入两套法阵注册表中的配方。固定产物保留原料和催化剂两个输入。世界效果由回调定义。 |
| `BindingRecipePool` | `int durationTicks, String circleTexture, String effectId` | 导入束缚法阵的原料、催化剂、产物和 300 tick 时长。 |
| `SacrificeCraftRecipePool` | `double healthRequired` | 提供原生献祭的物品输入输出。需要实体生命值的配方须由回调接入机器使用的消耗方式。 |
| `LivingArmourDowngradeRecipePool` | `String upgradeId, int level, int upgradeCost, ItemStack key` | 提供仪式材料、触发物品和降级参数。ZenScript 的触发物品为 `IItemStack`。由回调定义产物或装备修改。 |

祭坛和炼金桌默认在开工时一次扣除 LP。机器可在回调按最低祭坛阶位或宝珠阶位筛选配方。原生祭坛缺血时的进度损失保留为回调数据。需要回调适配的条目在省略回调时记录跳过原因。法阵纹理或效果 ID 缺失时对应参数为空字符串。来源注册表没有 Forge 配方 ID，PE 根据原始材料、产物和来源参数生成 ID。

```zenscript
import mods.prototype_eng.recipe.importing.bloodmagic.AltarRecipePool;

val pool = AltarRecipePool.create("pack:blood_altar", "pool.pack.blood_altar", "v1",
    function(recipe, sourceId, minimumTier, lifeEssence, consumptionPerTick, drainPerTick) {
        return minimumTier <= 3;
    });
pool.register();
```
