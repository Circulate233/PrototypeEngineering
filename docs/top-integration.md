# The One Probe 兼容与扩展

PE 要求 AE2S 1.1.3 或更新版本。机器探测通过 `ae2.api.integrations.igtooltip.TooltipProvider` 接入，由 AE 采集信息并发送给
TOP。工位进度与能源条使用 AE 的 `TooltipBuilder.progress(long, long, ProgressStyle)`；Waila 的纯文本构建器显示同一快照中的文字。TOP
保持可选依赖。

PE 的原生补充通过 `META-INF/services/ae2.api.integrations.theoneprobe.TopIntegration` 注册。该服务只注册能源显示配置和自定义文本元素，能源仓关闭
TOP 重复的 int 能量条。必须在 AE 正文回调的当前节点插入文本元素，禁止额外注册一次正文采集。自定义文本沿用 AE
`TextComponents` 网络编解码，保留翻译参数、样式、物品文本和已注册的自定义组件，在客户端翻译。

默认机器信息包含所有者、成型与运行状态、运行线程或活进程数、并行使用量，以及最多六条工位或活进程的状态、进度条和阻塞原因。百分比沿用控制器配置；潜行时显示成功运行时间和配方声明时长，tick
换算成秒。声明时长不作为剩余时间预测。超过六行时显示剩余工位数。工位进度条按实际进度比例生成，包含小于一 tick 的进度。

并行控制器显示已选并行和最大并行。能源仓分别显示输入、输出两侧的真实 long 储量、容量及能源条。资源仓显示两侧槽数，不逐格扫描库存。存储被其他线程占用时显示忙碌。ME
材料仓与样板总成显示在线、缺少频道、离线或正在启动，探测不创建节点。控制器显示首个结构不匹配世界坐标、最近成功工作刻实际接收和送出的
FE，以及最近 32 次控制器回调和配方搜索的平均经过时间。数值包含等待时间，输出作废的 FE 不计入已送出量。

## 注册追加或替换

公开入口为 `api.integration.top.ProbeInfoRegistrationEvent` 和 `ProbeInfoRegistry`。注册事件在公共 PostInit 末尾通过
Forge 事件总线发布，随后冻结。扩展 API 只依赖已必需的 AE2S，不要求安装 TOP。

使用方在 PreInit 中调用 `MinecraftForge.EVENT_BUS.register(AddonProbeIntegration.class)`，再注册采集和正文方法：

```java

@SubscribeEvent
public static void register(ProbeInfoRegistrationEvent event) {
    event.registry().registerMachine(new ResourceLocation("example", "reactor"),
        ProbeInfoRegistry.Mode.APPEND,
        (player, host, data) -> data.setInteger("slots", host.controllerInventory().size()),
        (host, context, tooltip) -> {
            int slots = context.serverData().getInteger("slots");
            tooltip.addLine(tooltip.localize("top.example.component_slots") + ": " + slots);
            tooltip.progress(slots, 16, new ProgressStyle().suffix(" / 16"));
        });
}
```

示例类型分别来自 `com.circulation.prototype_eng.api.integration.top`、`net.minecraft.util` 和
`ae2.api.integrations.igtooltip.styles`；事件注解为 Forge `SubscribeEvent`。语言文件提供
`top.example.component_slots=组件槽位`。

`registerMachine(typeId, mode, serverDataProvider, bodyProvider)` 按机器类型 ID 精确匹配。
`registerBlockEntity(tileClass, mode, serverDataProvider, bodyProvider)` 匹配方块实体类及子类。两者直接接受 AE 的
`ServerDataProvider` 与 `BodyProvider`。必须在注册事件内完成注册，禁止重复注册目标或冻结后继续注册。

`APPEND` 在默认信息之后追加。`REPLACE` 取消 PE 默认正文。其他匹配扩展仍执行；方块实体注册按注册顺序执行，精确机器类型最后执行。方块标题和其他模组的信息由各自提供器负责。

Java 扩展可以直接调用 AE 构建器的 `horizontal`、`vertical`、`text`、`item`、`itemLabel`、`entity`、`icon` 和 `progress`
。布局、物品、实体、图标和进度样式来自 `ae2.api.integrations.igtooltip.styles`。需要原生文本组件时调用
`com.circulation.prototype_eng.integration.top.TopIntegration.text(tooltip, component)`，TOP 使用自定义元素，Waila
在客户端显示格式化文本。

## 采集与正文调用

机器采集必须经过 `MachineControllerHost.readGuiAtBoundary`，等工作线程结束后读取。其他方块实体在服务端线程采集，存储读取必须遵守各自锁规则。每项扩展获得独立
NBT，正文的 `TooltipContext.serverData()` 只包含该扩展的数据。

必须将正文需要的运行时值全部写入采集 NBT，禁止在正文重新读取机器或仓室的可变状态。TOP 在服务端组装正文，Waila/Jade Legacy
在客户端组装正文。必须使用 `TooltipBuilder.localize` 或原生文本组件提供翻译，禁止在服务端调用客户端 `getLocal()`。

集成按玩家、机器及潜行状态保存最近完成的快照。同一任务只排队一次，目标或潜行状态变化时舍弃旧结果；首次等待显示正在更新。延期回调必须更新自有快照并重新检查玩家、世界、目标和请求身份，禁止持有当前请求的
NBT 或构建器。登出和世界卸载清除记录。采集及正文异常记录日志并抛出。

## ZS 注册与绘制

普通启动脚本通过 `mods.prototype_eng.top.ProbeInformation` 注册，在同一个 Forge 注册事件中执行。
`machine(id, mode, collector, body)` 使用机器类型 ID；`blockEntity(javaClassName, mode, collector, body)` 使用方块实体
Java 类全名。`mode` 接受 `append` 或 `replace`，不区分大小写。错误类名、错误模式、重复注册和注册关闭后提交声明均报错。

```zenscript
import crafttweaker.data.IData;
import mods.prototype_eng.top.ProbeInformation;
import mods.prototype_eng.top.ProgressStyle;
import mods.prototype_eng.text.Text;

ProbeInformation.machine("example:reactor", "append",
    function(context) {
        return {slots: context.controller.inventorySize} as IData;
    },
    function(context, builder) {
        val count = context.data.slots.asLong();
        builder.progress(count, 16,
            ProgressStyle.create().numberFormat("none")
                .prefix(builder.localize("top.example.component_slots") + ": " + count + " / 16"));
        builder.component(Text.translate("top.example.hint"));
    });
```

采集回调返回 IData map。`Capture` 提供 `x/y/z`、`world`、`player`、`machine` 和 `controller`。`machine` 表示目标是否实现
`MachineControllerHost`，`controller` 只允许在机器已装配时读取。必须只在采集回调中读取机器，禁止保留采集上下文或控制器包装用于异步操作。返回数据会被复制，不受原
IData 后续修改影响。

正文 `Context` 提供 `data`、`player`、`hitX/hitY/hitZ`。`data` 是该项扩展采集结果的副本。`Builder` 提供 `localize`、`text`、
`component(Text)`、`horizontal`、`vertical`、`progress`、`item`、`itemLabel`、`entity` 和 `icon`。`entity` 接受实体 ID 或
CraftTweaker `IEntity`；`item/itemLabel` 接受 `IItemStack`。`icon(texture, u, v, width, height[, style])`
使用纹理像素坐标。根构建器及所有子布局只在当前正文回调有效，回调结束后再次调用报错。

五个样式类均位于 `mods.prototype_eng.top`，通过 `create()` 创建，使用同名链式方法设置参数。未设置参数采用后端默认值：

| 类型            | 可设置参数                                                                                                                                |
|-----------------|-------------------------------------------------------------------------------------------------------------------------------------------|
| `ProgressStyle` | width、height、borderColor、backgroundColor、filledColor、alternateFilledColor、showText、numberFormat、prefix、suffix、lifeBar、armorBar |
| `LayoutStyle`   | borderColor、spacing、alignment；noBorder() 删除边框                                                                                      |
| `ItemStyle`     | width、height                                                                                                                             |
| `IconStyle`     | width、height、textureWidth、textureHeight                                                                                                |
| `EntityStyle`   | width、height、scale                                                                                                                      |

`numberFormat` 支持 `full/compact/commas/none`，`alignment` 支持 `top_left/center/bottom_right`。颜色采用 ARGB int。进度与容量使用
long，不转换为 int。纯文本后端按插入顺序展开布局，省略图标和实体图片，进度显示 `prefix + 格式化当前值 + suffix`；设置 `none`
时必须自行在 prefix/suffix 提供完整文字。

## 建议 AE 开放的 TOP 完整接口

此前提案已由 AE2S 1.1.3 的公共绘制方法与原生扩展入口覆盖。本项目按实际签名接入：

```java
import ae2.api.integrations.igtooltip.TooltipBuilder;
import ae2.api.integrations.theoneprobe.TopBlockContext;

public final class NativeProbeBody {
    public static void append(TooltipBuilder tooltip) {
        tooltip.extension(TopBlockContext.class)
            .ifPresent(context -> context.info().text("native element"));
    }
}
```

`TopIntegration` 的全名为 `ae2.api.integrations.theoneprobe.TopIntegration`。AE 只在 TOP 已加载时通过同名 ServiceLoader
文件发现服务，并在其 IMC 回调调用 `void register(ITheOneProbe top)`。通过 `ITheOneProbe` 可注册方块和实体提供器、标题覆盖、配置提供器、自定义元素工厂及使用独立
overlay。原生 TOP 的接口能力可直接使用。

`TopBlockContext` 包含 mode、info、player、world、state、hit；`TopEntityContext` 包含 mode、info、player、world、entity、hit。AE
子布局返回的 `context.info()` 指向当前子节点。必须只在当前正文回调内使用上下文及构建器。原生 TOP 类只能放入可选服务实现，禁止让公共生命周期和
ZS 包装依赖 TOP 类型，否则无 TOP 环境会类加载失败。

必须在两端以一致顺序注册元素工厂，禁止仅在客户端注册；TOP 使用运行时分配的整数元素 ID。客户端字体、纹理和 GL
操作必须留在客户端元素绘制方法，禁止在服务初始化或服务端组装正文时调用。

## 游戏内复验

完整重启后检查未成型、空闲、运行、暂停和失败机器，确认工位进度、并行及潜行耗时；检查输入/输出独立能源条和超过 int 的数值。分别注册
Java 和 ZS 的 APPEND/REPLACE，切换玩家、目标和潜行状态检查数据更新。用不同客户端语言检查带参数错误、自定义文本和行顺序；另在未安装
TOP 的环境检查正常加载。自动化构建和无窗口测试不能代替游戏画面验收。
