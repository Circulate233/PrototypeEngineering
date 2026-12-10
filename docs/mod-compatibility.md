# 能源网络与 Mekanism 气体兼容

## 能源仓

配方仍使用 PE 的能源仓余额。Flux Networks、IC2 和 Redstone Flux 通过各自的接口访问该余额，遵守能源仓输入输出方向、容量和外部传输限额。混合仓的输入和输出分别结算。

| 外部模组 | 连接方式 | 计量 |
| --- | --- | --- |
| Flux Networks | 将 Flux Point 接到能源输入仓，将 Flux Plug 接到能源输出仓。输出仓开启自动输出时可以主动向相邻的 Plug 送电。 | 原生 `long` 能量传输，单次操作可以超过 `Integer.MAX_VALUE`。 |
| IndustrialCraft 2 | 将 EU 电网接到能源仓。输入侧从 IC2 电网接收 EU，输出侧向电网供给 EU。 | `1 EU = 4 FE`，实际收发仍受能源仓限额和余额约束。 |
| Redstone Flux | 旧版 RF 设备可向输入仓充电或从输出仓取电。能源仓也可以主动与相邻 RF 设备收发，需开启对应的自动输入或输出。相邻设备同时提供可用 FE 时，该方向优先使用 FE。 | 原生 RF 接口以 `int` 传输，`1 RF = 1 FE`。 |

相关模组是可选依赖。普通 FE 与 [Applied Flux 的 FE Key](applied-flux.md) 继续使用各自的接入方式。

植魔专用魔力输入仓和两种资源 Key 的获取方式见 [植魔魔力仓与资源 Key](botania-mana.md)。

## Mekanism 气体

只安装 Mekanism 时，PE 向 AE 注册气体类型 `mekeng:gas`、气体与通用库存的转换，以及 AE 使用的传输、容器和客户端展示处理。气体可通过 PE 通用资源仓参与常规资源输入和输出，配方使用已有的一次结算与每 tick 结算接口。该兼容只注册 AE 类型和处理器，不添加方块、部件、物品或另一个 PE API。

气体 Key 沿用 MEKEng 1.2.1 的类型 ID、原生气体 NBT 和包编码。Key 的 NBT 使用单单位气体，库存数量由 AE 通用资源格式单独保存。检测到 `mekeng` 时由该模组注册气体类型及处理器。

构件对应 [Flux Networks 4.1.1.34](https://www.curseforge.com/minecraft/mc-mods/flux-networks/files/3178199)、[Mekanism CE Unofficial 10.0.5.222](https://www.curseforge.com/minecraft/mc-mods/mekanism-ce-unofficial/files/9339590) 和 [MEKEng 1.2.1](https://www.curseforge.com/minecraft/mc-mods/applied-mekanistics-supergiant/files/9423604)。
