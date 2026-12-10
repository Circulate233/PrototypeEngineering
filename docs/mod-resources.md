# 模组内研究内容与 JSON 结构

模组通过公共侧注册事件声明资源文件，资源直接从模组类加载器读取，无需复制到 config，也不依赖 Minecraft 客户端资源管理器。开发目录和打包后的 Jar 使用相同路径：ResourceLocation 的 namespace 对应 assets 下的目录，path 是该目录内的完整 JSON 路径。

例如资源 ID 为 novaeng_core:research/projects.json，源文件放在 src/main/resources/assets/novaeng_core/research/projects.json。注册时传入模组内的公共侧类，禁止使用客户端类作为 owner，否则独立服务端无法加载该类。资源必须是 UTF-8 JSON 对象；缺失文件、解析失败和重复注册都会报告错误。

## 研究内容

在 ResearchRegistrationEvent 中通过 contents() 注册基础内容、语言内容和分页。研究等级、阶段、需求及奖励行为继续通过 event.registry() 注册 ResearchDefinition；展示 JSON 不创建研究定义。

~~~java
@SubscribeEvent
public static void registerResearch(ResearchRegistrationEvent event) {
    var id = new ResourceLocation("novaeng_core", "energy/basic");
    var resources = event.contents();
    resources.content(id, "data", MyMod.class,
        new ResourceLocation("novaeng_core", "research/data/energy/basic.json"));
    resources.content(id, "zh_cn", MyMod.class,
        new ResourceLocation("novaeng_core", "research/zh_cn/energy/basic.json"));
    resources.page("novaeng_core", MyMod.class,
        new ResourceLocation("novaeng_core", "research/projects.json"));
}
~~~

ResearchRegistrationEvent 位于 com.circulation.prototype_eng.api.research，ResearchContentResources 位于其 content 子包。content 的参数依次是研究 ID、data 或语言代码、资源所属类、资源 ID；page 的参数是分页 ID、资源所属类、资源 ID。分页 ID 沿用现有规则，允许小写字母、数字、下划线、点和连字符，不允许路径分隔符。分页可以列出其他命名空间的研究。

基础内容示例：

~~~json
{
  "title": "基础能源",
  "summary": "建立第一套能源系统",
  "description": ["完成研究后继续后续阶段。"],
  "visibility": "always"
}
~~~

分页示例：

~~~json
{
  "title": "能源科技",
  "researches": ["novaeng_core:energy/basic"],
  "layout": "manual",
  "positions": {"novaeng_core:energy/basic": [40, 20]}
}
~~~

服务端加载基础内容并发送给客户端，客户端用当前语言的模组内容覆盖文本。语言文件只影响名称、说明和奖励文字，不能改变服务端图标及研究规则。注册在研究注册事件结束后关闭，注册验证解析的模组JSON会保留在注册表中，后续服务器会话和研究重载复用该结果；config覆盖仍重新读取。修改开发目录中的模组研究资源后必须重启游戏，才能重新建立注册表。

config/prototype_eng/research_content 下同研究、同语言或同分页的文件可以覆盖模组内容。对象按字段递归合并，数组整体替换。编辑器读取合并后的内容，保存时写 config 中的覆盖文件；删除覆盖文件后重新加载即可恢复模组内容，不会修改或解压 Jar。

## JSON 结构

在 MachineRuntimeRegistrationEvent 中逐文件注册：

~~~java
@SubscribeEvent
public static void registerRuntime(MachineRuntimeRegistrationEvent event) {
    event.structureResource(MyMod.class,
        new ResourceLocation("novaeng_core", "structures/energy_core.json"));
    event.structureResource(MyMod.class,
        new ResourceLocation("novaeng_core", "structures/energy_segment.json"));
}
~~~

事件位于 com.circulation.prototype_eng.api.machine。每个资源仍是一个完整的结构 JSON，字段格式见[结构说明](structures.md)。结构 ID 取自 JSON 的 id 字段，资源文件名不决定结构 ID。模组 JSON、配置 JSON 和 Java 结构共用子结构解析，未知引用、环及 Java/JSON ID 冲突会使整批注册失败。不同模组资源定义相同结构 ID 时也会报告错误。某个方块无法解析时记录来源及异常，并替换为基岩，继续加载其他结构内容。

config/prototype_eng/structures 下与模组 JSON 相同结构 ID 的定义会整体替换模组定义，必须提供完整结构。/pe structures reload 会重新读取模组资源和配置，并按现有完整校验、机器暂停、原子发布和客户端同步流程应用；删除配置覆盖后重载即可恢复 Jar 中的定义。

直接读取资源时，com.circulation.prototype_eng.api.resource.JsonResource 提供 read()、readObject()和openReader()。这些方法每次读取资源；openReader()返回UTF-8 Reader，调用方必须关闭。必须通过上述注册入口才能将内容接入正式研究或结构目录。ResearchContentResources的contentJson()/pageJson()返回缓存的只读JSON，调用方禁止修改；配置覆盖合并会为变化的对象节点创建新对象，未变化节点继续只读借用。
