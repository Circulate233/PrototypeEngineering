# 植魔魔力输入仓与资源 Key

安装 Botania 后注册 `prototype_eng:mana_input_hatch_1` 至 `prototype_eng:mana_input_hatch_4`。仓室接收魔力脉冲，也可在顶部放置火花，从附近装有火花的魔力池接收魔力。配方通过普通资源输入读取同一份余额和预留。仓室没有容器界面，手持森林法杖看向仓室时绘制 Botania 原生魔力条。在仓室上右键使用法杖会在聊天栏报告当前值和容量，原交互仍可执行。

| 等级 | 默认容量 | 对应参考 |
| --- | ---: | --- |
| I | 10,000 | 稀释魔力池 |
| II | 1,000,000 | 魔力池 |
| III | 10,000,000 | 10 个魔力池 |
| IV | 100,000,000 | 100 个魔力池 |

在 `config/prototype_eng/mana_hatches.cfg` 各 `tierN` 的 `capacity` 字段配置原始 Mana 数量，最大值为 `Integer.MAX_VALUE`。重启后加载新配置。降低容量时保留已存魔力，余额高于新容量期间只允许配方消耗。拆下仓室时，魔力随 AE 资源包回收。仓室的模型与贴图待重新制作。

开发运行引入 [Applied Botanics Supergiant 1.1.0](https://www.curseforge.com/minecraft/mc-mods/applied-botanics-supergiant/files/9372889)。安装 AppBot 时由它注册 `appbot:mana`，PE 直接使用它的原 Key。只安装 Botania 时，PE 向 AE 注册同一类型 ID 和同样的空 NBT、空 Key 包体，并提供魔力容器、AE 传输和资源渲染处理。两种情况下 `1` 个资源数量单位都等于 `1 Mana`。PE 的内部 Key 类型不进入公开 API。

## Java 与 ZS

Java 在资源类型注册完成后调用 `ResourceKeys.mana()` 或 `ResourceKeys.mekanismGas("oxygen")`，返回 `AEKey`。来源模组缺失或气体名不存在时返回 `null`。Mekanism 气体允许传入 `oxygen` 或 `mekanism:oxygen`，安装 MEKEng 时由已注册的 MEKEng 类型解码。只安装 Mekanism 时返回 PE 的内部气体 Key。取得的 Key 直接用于已有的资源输入、定时输入、输出与库存 API。

安装 Botania 和 Mekanism 后，可在脚本中这样创建资源。

```zenscript
import mods.prototype_eng.ResourceKey;
import mods.prototype_eng.recipe.Resource;

val mana = ResourceKey.mana().withAmount(500);
val oxygen = ResourceKey.mekanismGas("oxygen").withAmount(250);
```

确认来源模组存在时，也可以直接使用 `Resource.mana(500)` 或 `Resource.mekanismGas("oxygen", 250)`。这两个方法在资源缺失时报告错误。用普通资源需求选择一次或逐 tick 结算。
