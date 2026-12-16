# 神秘时代源质仓

[API 目录](../../api.md) · [ZenScript 参考](../../api-zs-reference.md)

安装 Thaumcraft 后注册源质输入仓 `prototype_eng:essentia_input_hatch` 和源质输出仓 `prototype_eng:essentia_output_hatch`。每个仓室可混存多种源质，每种源质按数量计入同一个容量上限。两类仓室共用 `config/prototype_eng/essentia_hatches.cfg` 中的 `general.capacity`，默认 256 点，重启后生效。降低容量时保留已存源质，余额降至容量以下才继续入库。

## 管道与标签

- 输入仓经接口从相邻管道吸取源质，供机器配方消耗。无标签时接受管道送来的各种源质。输出仓接收配方产物，由管道按当前需要的种类抽取。配方产物会等待仓室有足够容量。
- 每个仓室只有一个接口，放置时接口朝点击的面。用神秘时代的施法器右击可将接口转到点击面的对面，潜行右击转到点击面。也可用 AE 扳手旋转。直接连接 ME 存储总线时同样使用接口面。
- 使用标记过的神秘时代标签指定一种源质。空白标签可用于当前只存有一种源质的仓室。标签限制后续写入，输出仓的管道和 ME 接口也只供应标签指定的种类。其他已存源质留在仓内，取下标签后可以继续输出。空手潜行右击取下标签，空手右击查看各类余额、标签和接口朝向。
- 仓室损坏时用 AE 资源包回收源质，方块物品保留标签。

## Java 和 ZenScript

Java 调用 `ResourceKeys.essentia("aer")` 或 `ResourceKeys.essentia("thaumcraft:aer")`，得到当前环境的 `AEKey`。未安装 Thaumcraft 或源质标签未知时返回 `null`。使用普通资源需求即可声明一次、逐 tick 或检查点结算。

```zenscript
import mods.prototype_eng.ResourceKey;
import mods.prototype_eng.recipe.Resource;

val air = ResourceKey.essentia("aer");
val fire = Resource.essentia("ignis", 16);
```

安装 [Thaumic Energistics Supergiant](https://www.curseforge.com/minecraft/mc-mods/thaumic-energistics-supergiant/files/9422781) 时直接使用其 Key。仅安装 Thaumcraft 时，PE 向 AE 注册同一 `thaumicenergistics:essentia` 类型，兼容 `Aspect` NBT 字段与包体，并处理要素安瓿和原版源质罐的 AE 存储交互。
