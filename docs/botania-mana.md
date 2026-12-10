# 植魔魔力仓与资源 Key

安装 Botania 后注册三种魔力仓。每种都有四级，方块 ID 分别为 `prototype_eng:mana_input_hatch_N`、`prototype_eng:mana_output_hatch_N` 和 `prototype_eng:mana_mixed_hatch_N`，其中 `N` 为 1 至 4。

输入仓接收魔力脉冲，也可在顶部放置火花，从附近装有火花的魔力池接收魔力，供机器作为普通资源消耗。机器通过普通资源输出将魔力产物放入输出仓。输出仓向六面相邻的魔力发射器供魔，单次至多补满发射器，按实际扣除的数量传输。交互仓同时支持这两套功能。配方输入、配方输出、脉冲、火花和发射器都使用同一个存储槽，共用余额、容量和配方预留。

仓室没有容器界面。手持森林法杖看向仓室会显示 Botania 原生魔力条，右键会在聊天栏报告当前值和容量，原交互仍可执行。

三类仓室采用 D 版镂空晶核模型。客户端用服务端同步的存量和容量计算魔力液面高度，液面在上下晶核底座之间升降。空仓没有液面，存量达到或超过容量时显示满仓液面。液面使用 Botania 魔力池的动态纹理，并遵循 Botania 的着色器设置。

## 绑定供魔

将森林法杖切到绑定模式，潜行右击魔力输出仓或交互仓，再潜行右击距离仓室 6 格以内的魔力接收方块。可绑定魔力发射器、魔力池，以及通过 Botania 收集器或火花接口提供容量的接收方块。每个仓室保存一个绑定，重新绑定会替换原目标。将法杖切到功能模式，潜行右击仓室可解除绑定。

仓室优先给绑定目标供魔，剩余可用魔力继续供给相邻发射器。仓室按接收方实际收到的数值扣除魔力。目标所在区块卸载时暂停绑定供魔，重新加载后继续，绑定坐标随仓室保存。

| 等级 | 默认容量 | 容量参考 | 待制作的外观 |
| --- | ---: | --- | --- |
| I | 10,000 | 稀释魔力池 | 活石 |
| II | 1,000,000 | 魔力池 | 魔力钢 |
| III | 10,000,000 | 10 个魔力池 | 源质钢 |
| IV | 100,000,000 | 100 个魔力池 | 泰拉钢 |

在 `config/prototype_eng/mana_hatches.cfg` 各 `tierN` 的 `capacity` 字段配置原始 Mana 数量，最大值为 `Integer.MAX_VALUE`。同级的三种仓室读取同一个字段。重启后加载新配置。降低容量时保留已存魔力，可继续由配方消耗或供应发射器，余额降到新容量以下后才重新接收魔力。拆下仓室时，魔力随 AE 资源包回收。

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
