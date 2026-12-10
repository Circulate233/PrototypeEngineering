# 模组资源声明与自动发现

模组必须在公共侧声明自己携带 PE 资源。PE 只扫描已声明模组的资源来源，禁止遍历所有已加载模组的 Jar。一个模组只需注册一次 mod ID，结构、研究基础内容、语言与分页均按约定目录自动发现，无需逐文件注册。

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

该事件在 PE 的 postInit 中、研究定义与机器运行时注册事件之前发布。监听器必须在公共侧注册，禁止限定为客户端；独立服务端也需要加载结构和基础展示。声明必须使用已加载的 mod ID，同一 ID 重复声明会报错。同一 Jar 中多个已声明模组共用的资源来源只扫描一次。Forge 的 ModContainer.getResource() 提供打包 Jar 或开发资源目录，开发环境无需复制资源到 config。

## 约定目录

源文件放在 src/main/resources 下，打包后保留 assets 路径。只读取小写 .json 后缀，文件使用 UTF-8，根节点必须为 JSON 对象。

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

- structures/**/*.json：每个文件定义一个结构，结构 ID 使用 JSON 的 id 字段。
- research/data/<研究路径>.json：研究 ID 为 assets 命名空间与研究路径，例如 novaeng_core:energy/basic。
- research/<语言>/<研究路径>.json：对应研究、对应语言的文本覆盖，例如 zh_cn/energy/basic.json。
- research/pages/<分页ID>.json：文件名决定分页 ID，例如 energy.json 为 energy，禁止嵌套分页目录。

模组源码中的 namespace 可以与声明的 mod ID 不同，PE 扫描该模组资源来源内的上述目录。重复研究 ID 和语言、重复分页 ID、重复结构 ID 均报告来源并拒绝整批候选。分页 ID 是全局 ID，建议使用模组前缀避免冲突，例如 novaeng_core_energy。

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

字段填写直接显示的文本。visibility 支持 always、after_prerequisites、after_completion；省略时使用 Java/ZS 定义。奖励文字的键使用实际奖励组完整 ID。完整字段见[研究总览](research-overview.md)。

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

翻译只能改变名称、简介、说明和奖励文字。服务端图标、可见模式、分页成员、布局、结构和研究规则不会由客户端资源包替换。分页名称通过资源包内普通 assets/<namespace>/lang/<语言>.lang 翻译，例如 gui.prototype_eng.research_page.energy=能源科技。

修改、启用或禁用资源包后使用 F3+T 或正常资源重载，翻译缓存和当前界面内容会失效；切换语言也会更新显示。解析失败记录资源包名称、资源 ID 和异常。资源流成功或失败均关闭。

## 结构与配置覆盖

JSON 结构放在 assets/<namespace>/prototype_eng/structures/ 内，字段格式见[结构说明](structures.md)。机器的 structureId 引用文件内 id，文件名不决定结构 ID。子结构可以跨 Java 和模组 JSON 引用。方块或状态解析失败时记录来源与字段位置，替换为基岩默认状态继续加载；未知子结构、环和结构整体格式错误仍拒绝候选。

config/prototype_eng/structures 下同结构 ID 的完整定义整体覆盖模组定义。/pe structures reload 会重新扫描已声明来源和 config，发现新增、修改及删除的文件，全部检查通过后原子发布。

研究 config 路径保持不变：基础内容为 config/prototype_eng/research_content/data/<namespace>/<研究路径>.json，翻译为 <语言>/<namespace>/<研究路径>.json，分页为 data/<分页ID>.json。研究对象按字段合并，数组整体替换。编辑器只写 config 覆盖文件，不修改或解压 Jar。删除覆盖后重载恢复模组内容。

/pe research reload 会重新扫描已声明模组的研究目录并读取 config，失败时保留已发布目录与 revision。启动时建立一次模组内容缓存，服务器新会话重新读取模组内容；平时展示查询不扫描 Jar。客户端翻译按需缓存，资源重载清除缓存。服务器研究重载不替代客户端资源重载。
