# 模组资源声明与自动发现

[API 目录](../../api.md) · [ZenScript 参考](../../api-zs-reference.md)

在公共侧通过 `ModResourceRegistrationEvent` 声明一次模组 ID。PE 会从该模组的资源目录读取结构、研究基础内容、翻译和分页。普通资源包添加翻译无需注册。

```java
import com.circulation.prototype_eng.api.resource.ModResourceRegistrationEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

@Mod.EventBusSubscriber(modid = "novaeng_core")
public final class PeResources {
    @SubscribeEvent
    public static void register(ModResourceRegistrationEvent event) {
        event.register("novaeng_core");
    }
}
```

该事件在 PE 的 postInit 中、研究定义与机器运行时注册事件之前发布。监听器必须在公共侧注册，禁止限定为客户端；独立服务端也需要加载结构和基础展示。声明必须使用已加载的 mod ID，同一 ID 重复声明会报错。

## 约定目录

打包后保留以下 `assets` 路径。文件使用 UTF-8 编码和小写 `.json` 后缀，根节点为 JSON 对象。

```text
assets/novaeng_core/prototype_eng/
├─ structures/
│  ├─ energy_core.json
│  └─ segments/energy_ring.json
└─ research/
   ├─ data/
   │  └─ energy/basic.json
   ├─ zh_cn/
   │  └─ energy/basic.json
   ├─ en_us/
   │  └─ energy/basic.json
   └─ pages/
      └─ energy.json
```

- `structures/**/*.json`：每个文件定义一个结构，结构 ID 使用 JSON 的 id 字段。
- `research/data/<研究路径>.json`：研究 ID 为 assets 命名空间与研究路径，例如 novaeng_core:energy/basic。
- `research/<语言>/<研究路径>.json`：对应研究、对应语言的文本覆盖，例如 zh_cn/energy/basic.json。
- `research/pages/<分页ID>.json`：文件名决定分页 ID，例如 energy.json 为 energy，禁止嵌套分页目录。

资源路径中的命名空间 可以与声明的 mod ID 不同，PE 扫描该模组资源来源内的上述目录。重复研究 ID 和语言、重复分页 ID、重复结构 ID 均报告来源并拒绝整批候选。分页 ID 是全局 ID，建议使用模组前缀避免冲突，例如 novaeng_core_energy。

## 研究基础内容与分页

研究等级、阶段、材料、前置、耗时及奖励行为继续通过 ResearchRegistrationEvent.registry() 注册 ResearchDefinition。展示文件不创建研究定义。

研究 novaeng_core:energy/basic 的基础内容放在 assets/novaeng_core/prototype_eng/research/data/energy/basic.json：

```json
{
  "title": "Basic energy",
  "summary": "Build the first energy system.",
  "description": ["Complete this research to continue."],
  "visibility": "always",
  "icon": {"kind": "item", "id": "minecraft:redstone"},
  "rewards": {
    "novaeng_core:starter": {
      "title": "Starter reward",
      "description": "The reward description."
    }
  }
}
```

字段填写直接显示的文本。visibility 支持 always、after_prerequisites、after_completion；省略时使用 Java/ZS 定义。奖励文字的键使用实际奖励组完整 ID。

分页 energy 放在 assets/novaeng_core/prototype_eng/research/pages/energy.json：

```json
{
  "title": "Energy technology",
  "priority": 10,
  "layout": "manual",
  "researches": ["novaeng_core:energy/basic"],
  "positions": {"novaeng_core:energy/basic": [40, 20]}
}
```

researches 可以包含其他命名空间的已注册研究，layout 支持 auto 或 manual。分页名称的本地化键为 gui.prototype_eng.research_page.energy；客户端存在该键时使用本地化名称，否则使用 JSON title，二者均缺失时显示翻译键。

## 资源包新增翻译

普通资源包无需 Java 代码或模组声明。为研究 novaeng_core:energy/basic 新增简体中文翻译时，把文件放在资源包的 assets/novaeng_core/prototype_eng/research/zh_cn/energy/basic.json：

```json
{
  "title": "基础能源",
  "summary": "建立第一套能源系统。",
  "description": ["完成后继续后续能源研究。"],
  "rewards": {
    "novaeng_core:starter": {"title": "起步奖励"}
  }
}
```

资源包根目录需要正常的 pack.mcmeta，例如：

```json
{"pack":{"pack_format":3,"description":"PE 研究翻译"}}
```

客户端用当前 Minecraft 语言和研究 ID 直接查询原生资源管理器，无需在模组里预先列出语言。模组自带翻译与普通资源包走同一读取路径，按原生资源包由低到高的优先级合并。对象字段递归合并，description 等数组整体替换；高优先级文件只写 title 时会保留低优先级的其他字段。本地 config 翻译编辑覆盖最后应用。没有当前语言时使用服务器基础文本，不自动读取 en_us 作为备用语言。

翻译只能改变名称、简介、说明和奖励文字。服务端图标、可见模式、分页成员、布局、结构和研究规则不会由客户端资源包替换。分页名称通过资源包中的 `assets/<namespace>/lang/<语言>.lang` 翻译，例如 gui.prototype_eng.research_page.energy=能源科技。

修改、启用或禁用资源包后使用 F3+T 或正常资源重载，翻译缓存和当前界面内容会失效；切换语言也会更新显示。解析失败记录资源包名称、资源 ID 和异常。

## 结构与配置覆盖

在 `assets/<namespace>/prototype_eng/structures/` 中为每个结构创建一个 JSON 文件。机器的 `structureId` 引用文件内的 `id`。子结构可以跨 Java 和 JSON 引用。例如，在控制器上方一格要求一个铁块：

```json
{
  "id": "novaeng_core:energy_core",
  "type": "template",
  "pattern": [
    {"pos": {"x": 0, "y": 1, "z": 0}, "blockId": "minecraft:iron_block"}
  ]
}
```

模板局部 Y 和旋转后的 Y 范围为 `-2048～2047`，实际位置还须在世界允许建造的范围内。可用子结构或重复切片分段描述大型结构。

`config/prototype_eng/structures/` 中同 ID 的结构会整体覆盖模组定义。客户端与服务端各自读取结构文件。执行 `/pe structures reload` 只重载服务端结构。

研究配置目录为 `config/prototype_eng/research_content/`。基础内容位于 `data/<namespace>/<研究路径>.json`，翻译位于 `<语言>/<namespace>/<研究路径>.json`，分页位于 `data/<分页ID>.json`。对象按字段合并，数组整体替换。编辑器将修改写到配置目录，删除覆盖文件后重载即可恢复模组内容。

`/pe research reload` 重新读取模组和配置目录中的研究内容，失败时保留原目录。客户端翻译通过资源重载刷新。

结构和研究文件可替换为同名 BIN，导出指令、离线工具和覆盖规则见[二进制预编译](resource-compilation.md)。

## 结构解析周期缓存

JSON、BIN、配置目录、模组资源和重载共用当前解析周期的方块解析器。MachineRuntimeRegistrationEvent.blocks() 提供同一个 Java 解析入口，注册回调内的 ZS 方块谓词也使用该解析器。已提供原生状态时可调用 blocks().state(state)，不再进行方块 ID 和元数据解析。

解析器统一复用方块查询、元数据状态、属性状态、带 NBT 的匹配条件、显式显示和正则展开结果。相同原生状态及 NBT 的不同声明形式复用同一结果。解析失败也记录在本周期缓存中，调用位置仍会报告错误。NBT 或属性不同的定义分别处理。

StructureJsonLoader.resolve(...) 自动建立并结束周期。需要让 Java 注册与后续文件解析共用缓存时，使用 StructureResolution.open(blocks) 并在 try-with-resources 中完成整个注册和解析过程。同一解析器的嵌套周期在最外层结束时释放缓存，异常退出也会释放。缓存不保存在结构定义中，不跨重载使用，也不跨线程共享。

直接调用其他模组或 Minecraft 的注册表 API 不经过 PE 解析器。需要共享解析结果时，必须使用当前周期的 blocks() 或 StructureResolution.current()，传入的 NBT 和属性映射按只读处理。
