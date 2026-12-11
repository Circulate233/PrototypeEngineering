# 血魔法仓与配方

安装血魔法 2.4.3-105 后注册生命源质仓 `prototype_eng:life_essence_hatch`、恶魔意志输入仓 `prototype_eng:demon_will_input_hatch` 和恶魔意志输出仓 `prototype_eng:demon_will_output_hatch`。气血与恶魔意志使用各自的配方需求和独立 JEI 材料。

## 生命源质仓

右击打开界面，将已绑定的气血宝珠放进中央槽。界面直接继承 `AEBaseGui`，通过 `AEBaseContainer`、`AppEngSlot` 和 AE 的库存适配器，让手动操作、Shift 转移与物品自动化共用同一格。空槽显示半透明的贤者气血宝珠及悬停提示，界面下方显示网络的 LP 余额及所插宝珠的容量上限。

同一个仓室负责 LP 的消耗和产出。仓室读取宝珠绑定的 UUID，通过血魔法的世界存档取得灵魂网络，绑定人离线时也可运行。多台机器使用同一拥有者的宝珠时，共用一个网络余额与配方预留。一次结算从结构中的一个可用网络完成。拆卸仓室时取回血宝珠，LP 仍由灵魂网络保存。

生命源质仓使用 M2 封核式模型。空仓的六面开窗显示凹槽，装入宝珠后按其原生阶位切换六面晶核外观。方块物品显示空仓。空仓模型有 36 个四边面，任一阶宝珠模型有 144 个四边面。外壳开口使用透明贴图，外表面保留六个方向的剔除标记。

宝珠外观从现有槽位和存档恢复。仓室通过 AE 方块实体更新包同步一个字节的外观状态，切换阶位或清空槽位时刷新方块模型。界面继续由原容器同步宝珠物品和 LP 数值。

## 恶魔意志仓

输入仓消耗自身区块的意志，输出仓向自身区块释放意志。同一区块、同一种意志共用余额与配方预留。支持 `default`、`corrosive`、`destructive`、`vengeful` 和 `steadfast`。输入需求可指定抽取后区块最少保留量，输出需求指定释放后区块内的上限。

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
