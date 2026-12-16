# ZS 文本与 AE 自定义组件

[API 目录](../../api.md) · [ZenScript 参考](../../api-zs-reference.md)

ZS 的 `mods.prototype_eng.text.Text` 包装 Minecraft 的 ITextComponent，`Style` 包装原生样式。AE 的 `TextComponentItemStack` 使用 `Text.item(IItemStack)` 创建；其保存内容是完整物品堆栈，显示名称由实际显示端读取。

~~~zenscript
import mods.prototype_eng.text.Text;
import mods.prototype_eng.recipe.Result;

var itemName = Text.item(<minecraft:iron_ingot>).color("GOLD");
var message = Text.literal("缺少材料：").append(itemName);
~~~

Text 提供 literal、translate、translateComponents、score、selector、keybind、fromJson/toJson、append 及样式方法。customType 返回 AE 自定义类型 ID，普通文本返回空字符串。customJson 返回 ICustomTextComponent.writeJson 的自定义数据对象字符串，调用对象必须是自定义文本；toJson 返回包含类型、样式及兄弟组件的完整原生 JSON。customData 返回脚本自定义组件的只读 IData，其他组件调用时抛出异常。

## 注册脚本文本类型

`CustomTexts.register(id, renderer)` 在 AE 的 CustomTextComponents 注册表中注册类型并返回 TextType。renderer 接收只读 IData，返回 Text；框架在显示时调用它。默认编解码器要求 IData 为 compound，JSON 中使用 state 字段保存 SNBT，网络使用原生 NBT。TextType.create(data) 创建该类型的文本，CustomTexts.get(id) 查询已登记的脚本类型。

~~~zenscript
import mods.prototype_eng.text.CustomTexts;
import mods.prototype_eng.text.Text;
import crafttweaker.data.IData;

var missing = CustomTexts.register("example:missing_material", function(data as IData) {
    return Text.translate("example.missing_material", [data.amount.asString()]);
});

var message = missing.create({amount: 64} as IData).color("RED");
~~~

必须在两端启动脚本中使用相同 ID 注册对应类型和编解码器，且必须先注册再解析保存内容或网络消息。禁止在每次机器 tick 或每次配方事件中注册，否则 AE 会报告重复 ID。AE 注册表不提供注销接口，重复执行注册脚本必须重启游戏。注册与普通初始化脚本共用加载时机，不传输可执行脚本。

renderer 必须无副作用，并且必须在客户端和服务端都可调用。渲染、测量、复制后的显示以及读取纯文本都可能调用它，禁止在其中扣料、修改世界、注册类型或发送网络包。返回文本可以包含翻译组件、物品组件和嵌套组件，禁止递归生成自身导致无限渲染。renderer 返回文本的显式样式保留，当前组件样式作为父样式；append 添加的兄弟组件跟在渲染结果之后。

## 自定义 JSON 和网络格式

完整重载为 `CustomTexts.register(id, renderer, jsonWriter, jsonReader, packetWriter, packetReader)`，五个回调共同实现 AE ICustomTextComponent 的显示、JSON 及网络规则：

| 回调 | 参数 | 返回值 |
| --- | --- | --- |
| renderer | 只读 IData | Text |
| jsonWriter | 只读 IData | 自定义数据 JSON 对象字符串 |
| jsonReader | 自定义数据 JSON 对象字符串 | IData |
| packetWriter | Buffer、只读 IData | void |
| packetReader | Buffer | IData |

jsonWriter/jsonReader 仅负责自定义数据对象。完整 JSON 中的 ae2_custom、样式和 extra 由 AE 原生序列化扩展处理。packetWriter/packetReader 仅负责自身状态字段；框架在其后写入并恢复样式及兄弟组件。禁止读取或写入不属于自身状态的后续字段。借用 Buffer 在回调退出后失效，关闭包装不会释放外层数据包；禁止保存包装供以后使用。

以下示例把 JSON 对象字符串作为自身状态，演示五个回调的对应关系。默认 compound 编解码器适用于前一节的数量等结构化字段。

~~~zenscript
import mods.prototype_eng.text.CustomTexts;
import mods.prototype_eng.text.Text;
import crafttweaker.data.IData;

var raw = CustomTexts.register("example:json_text",
    function(data as IData) { return Text.literal(data.asString()); },
    function(data as IData) { return data.asString(); },
    function(json as string) { return json as IData; },
    function(buffer, data as IData) { buffer.writeString(data.asString()); },
    function(buffer) { return buffer.readString(32767) as IData; });

var message = raw.create("{\"label\":\"example\"}" as IData);
~~~

CustomTexts.decodeJson(typeId, dataJson) 直接调用 AE 注册表的 JSON 解码器，能够创建 Java 注册的类型。此方法接收自定义数据对象，Text.fromJson 接收完整组件 JSON，两者不能混用。回调返回空值、无效 JSON、未知类型或重复注册均报告异常；回调错误记录类型 ID 与正在执行的操作。

## 传输和保存

Buffer.readText/writeText、控制器快照与 TOP 文本元素采用 AE TextComponents.readFromPacket/writeToPacket。根组件为自定义类型时，按类型 ID 调用登记的网络编解码器；根组件为普通类型时，使用原生 JSON 文本格式，其中嵌套的自定义组件由 AE 的 JSON 扩展处理。配方结果和探测快照以原生组件 JSON 保存，支持自定义类型、嵌套组件和样式。

Text 可用于 Result.blocked(message)、Result.failure(destructRecipe, message)、PacketContext.sendMessage(message) 和 Buffer.writeText(message)。必须直接传递 Text，禁止先取 plain 或 formatted 再构造普通字符串，否则会丢失自定义类型及客户端本地化能力。

事件和事务时机见[配方事件](recipes.md#类型化配方事件与原生消息)，包注册与收发见[自定义网络包](script-packets.md)。
