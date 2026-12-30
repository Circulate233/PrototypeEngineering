# Prototype Engineering

[简体中文](#简体中文) · [English](#english) · [Java API](api.md) · [ZenScript API](api-zs-reference.md)

## 简体中文

Prototype Engineering（PE）是面向 Minecraft 1.12.2 的多方块机器与研究系统框架。模组作者和整合包作者可以用 Java 或 ZenScript 定义机器、配方和研究路线。PE 提供控制器、仓室和工具，具体机器和科技树由模组或整合包提供。

- **多方块结构**：组合模板、子结构和可重复的结构段。在游戏内预览结构、投影搭建位置、自动搭建和拆卸。结构不完整时，控制器会提示首个不匹配的坐标。
- **机器与配方**：一台机器可以使用多个配方池，并行处理不同配方。支持催化剂、环境条件、概率产物和分阶段消耗，也可以导入其他模组的配方。
- **资源与自动化**：通过仓室接入物品、流体、能量和其他 AE 资源。安装对应模组后，还可以使用魔力、源质、生命源质、恶魔意志和星能。
- **研究与计算网络**：用前置研究、等级和奖励组织科技树。玩家可以手动研究，也可以通过队伍网络中的计算机、研究站和数据库推进研究。

**运行环境**：Minecraft 1.12.2、Cleanroom、Java 25。必需模组为 AE2 Supergiant 1.2.12 或更高版本、FTB Library 5.4.7.2、FTB Utilities 5.4.1.131 和 GeckoLib 3。使用 ZenScript 时还需安装 CraftTweaker 2。

[下载](https://github.com/Circulate233/PrototypeEngineering/releases/latest) · [Java 与 ZenScript 指南](api.md) · [脚本参考](api-zs-reference.md) · [示例](docs/api-examples/) · [反馈问题](https://github.com/Circulate233/PrototypeEngineering/issues)

## English

Prototype Engineering (PE) is a framework for multiblock machines and research in Minecraft 1.12.2. Mod and modpack authors can define machines, recipes, and research paths in Java or ZenScript. PE supplies the controllers, hatches, and tools. The mod or modpack supplies the machines and tech tree.

- **Multiblocks:** Combine templates, substructures, and repeatable sections. Preview a build, project it into the world, or assemble and dismantle it automatically. The controller reports the coordinates of the first block that does not match.
- **Machines and recipes:** Assign multiple recipe pools to one machine and run different recipes in parallel. Use catalysts, environmental conditions, chance outputs, and staged consumption, or import recipes from other mods.
- **Resources and automation:** Connect items, fluids, energy, and other AE resources through hatches. Optional integrations add support for mana, essentia, Life Essence, Demon Will, and starlight.
- **Research and computing networks:** Organize a tech tree with prerequisites, levels, and rewards. Players can research by hand or use computers, research stations, and databases on a shared team network.

**Requirements:** Minecraft 1.12.2, Cleanroom, Java 25, AE2 Supergiant 1.2.12 or later, FTB Library 5.4.7.2, FTB Utilities 5.4.1.131, and GeckoLib 3. ZenScript support requires CraftTweaker 2.

[Download](https://github.com/Circulate233/PrototypeEngineering/releases/latest) · [Java and ZenScript guide (Chinese)](api.md) · [Script reference (Chinese)](api-zs-reference.md) · [Examples](docs/api-examples/) · [Report an issue](https://github.com/Circulate233/PrototypeEngineering/issues)

[LGPL-3.0-only](LICENSE) · [PrototypeMachinery license](docs/licenses/PrototypeMachinery-LICENSE)
