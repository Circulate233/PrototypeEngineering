# The One Probe 兼容与扩展

机器探测通过 AE2S 公开的 `ae2.api.integrations.igtooltip.TooltipProvider` 接入。`META-INF/services/ae2.api.integrations.igtooltip.TooltipProvider` 注册本项目提供器，AE 负责向 TOP 注册和发送信息。TOP 保持可选依赖，原生 `getTheOneProbe` IMC 注册能源显示配置和文本组件元素，关闭能源仓重复的 int 能量条。文本组件元素读取同一 AE 快照中的消息，以 AE TextComponents 文本格式发送，在客户端按各自语言绘制。

默认机器信息包含所有者、成型与运行状态、运行线程或活进程数、并行使用量，以及最多六条工位或活进程的状态、百分比和阻塞原因。潜行时同时显示成功运行时间与配方声明时长，按 tick 换算为秒；声明时长不作为剩余时间预测。超过六行时显示剩余工位数。AE 当前 `TooltipBuilder` 只公开文本接口，因此使用百分比文字展示进度。

并行控制器显示已选并行和最大并行。能源仓按输入、输出分别显示真实 long 电量与容量。资源仓显示两侧总槽数，不逐格扫描库存。存储被其他线程占用时显示忙碌。ME 材料仓与样板总成读取现有节点，显示在线、缺少频道、离线或正在启动；探测不创建节点。控制器显示运行进程最近一次成功工作刻实际接收和送出的 FE，输出作废的部分不计。控制器回调和配方搜索分别显示最近 32 次调用的平均经过时间。计划执行时每次恢复执行单独计样，数值包含等待时间。

## 注册追加或替换

公开入口为 `api.integration.top.ProbeInfoRegistrationEvent` 和 `ProbeInfoRegistry`。注册事件在公共 PostInit 末尾通过 Forge 事件总线发布，随后冻结注册表。扩展 API 只依赖已必需的 AE2S，不要求安装 TOP。

使用方在 PreInit 中调用 `MinecraftForge.EVENT_BUS.register(AddonProbeIntegration.class)`，然后注册自己的采集和正文方法：

```java
import ae2.api.integrations.igtooltip.TooltipBuilder;
import ae2.api.integrations.igtooltip.TooltipContext;
import com.circulation.prototype_eng.api.integration.top.ProbeInfoRegistrationEvent;
import com.circulation.prototype_eng.api.integration.top.ProbeInfoRegistry;
import com.circulation.prototype_eng.api.machine.MachineControllerHost;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

public final class AddonProbeIntegration {
    @SubscribeEvent
    public static void register(ProbeInfoRegistrationEvent event) {
        event.registry().registerMachine(new ResourceLocation("example", "reactor"),
            ProbeInfoRegistry.Mode.APPEND,
            AddonProbeIntegration::collect, AddonProbeIntegration::describe);
    }

    private static void collect(EntityPlayer player, MachineControllerHost host,
                                NBTTagCompound data) {
        data.setInteger("slots", host.controllerInventory().size());
    }

    private static void describe(MachineControllerHost host, TooltipContext context,
                                 TooltipBuilder tooltip) {
        tooltip.addLine(tooltip.localize("top.example.component_slots") + ": "
            + context.serverData().getInteger("slots"));
    }
}
```

语言文件提供 `top.example.component_slots=组件槽位`。必须把数值写入采集 NBT，在正文中通过 `TooltipBuilder.localize` 翻译标签；禁止在服务端调用客户端 `getLocal()`。正文使用 AE 的 `addLine`、`addLabel` 和格式方法，可直接委托机器自己的方法。

`registerMachine(typeId, mode, serverDataProvider, bodyProvider)` 按机器类型 ID 精确匹配。`registerBlockEntity(tileClass, mode, serverDataProvider, bodyProvider)` 匹配方块实体类及子类。两者直接接受 AE 的 `ServerDataProvider` 与 `BodyProvider`，拒绝重复目标注册，冻结后禁止继续注册。

`APPEND` 在默认信息之后追加正文。`REPLACE` 取消本项目默认信息，由自定义正文完整提供所需内容。所有匹配的方块实体注册按注册顺序执行，精确机器类型注册最后执行；任一匹配项使用 `REPLACE` 时，其他自定义贡献仍会执行。方块标题及其他模组的信息由各自的提供器负责。

## 采集与正文调用

机器采集必须经过 `MachineControllerHost.readGuiAtBoundary`，等工作线程结束后读取。其他方块实体在服务端线程采集，读取存储仍须遵守各自锁规则。每项扩展获得独立的 NBT，正文的 `TooltipContext.serverData()` 只包含该项写入的数据，避免不同扩展同名键冲突。

必须把正文需要的运行时值全部写入 NBT，禁止在正文中重新读取机器或仓室的可变状态。TOP 在服务端同步执行 AE 正文，Waila/Jade Legacy 在客户端执行正文，正文不得依赖客户端专有类或服务端运行时对象。`TooltipContext` 提供当前命中位置和玩家；AE 的采集接口不提供 TOP 探测模式或命中面。

集成按玩家当前机器及潜行状态保存最近完成的 NBT 快照。同一采集任务只排队一次，更换机器或潜行状态时舍弃旧结果；首次等待显示正在更新。延期回调只更新自有快照，重新检查玩家、世界、目标与请求身份，禁止持有当前请求的 NBT 或构建器。登出及世界卸载清除记录。采集和正文异常记录日志并抛出。

AE 的同一提供器也可供其 Waila/Jade Legacy 集成调用；AE 当前 Waila 入口只覆盖 AE 方块及方块实体，外部非 AE 方块实体的类型注册主要供 TOP 使用。

## 游戏内复验

完整重启后分别探测未成型、空闲、运行及缺料机器，检查普通线程、跨配方进程、并行、六行进度及潜行耗时。探测混合能源仓验证两个独立余额及超过 int 的数量，检查资源仓和 ME 仓的不同状态。附属分别注册 `APPEND` 和 `REPLACE`，切换玩家、目标和潜行状态，确认自定义方法与数据正确更新；另使用未安装 TOP 的环境检查正常加载。

## 建议 AE 开放的 TOP 完整接口

以下为 AE2S 上游接口提案。核对版本为 Minecraft 1.12.2，对应 PE 编译依赖 `curse.maven:the-one-probe-245211:2667280`。AE 当前的 `TooltipBuilder` 支持文字，`TopTooltipBuilder` 私有持有当前 `IProbeInfo`，`BlockEntityInfoProvider.addProbeInfo` 已经拿到 TOP 原生参数，但只向扩展提供玩家、命中位置和 NBT。

### 注册和当前节点

建议在 AE 中提供以下两个入口。示例为拟议的 Java 签名。

```java
// ae2.api.integrations.igtooltip
public interface TooltipBuilder {
    default <T> Optional<T> extension(Class<T> type) {
        return Optional.empty();
    }
}

// ae2.api.integrations.theoneprobe
public interface TopIntegration {
    void register(ITheOneProbe top);
}

public record TopBlockContext(ProbeMode mode, IProbeInfo info, EntityPlayer player,
                              World world, IBlockState state, IProbeHitData hit) {}

public record TopEntityContext(ProbeMode mode, IProbeInfo info, EntityPlayer player,
                               World world, Entity entity, IProbeHitEntityData hit) {}
```

在 AE 收到 TOP 的 IMC 回调后，按注册顺序调用每个扩展的 `register(top)` 一次。可以为 `TopIntegration` 独立设置 ServiceLoader 服务。只在 TOP 已加载时发现并实例化该服务。公共的 `TooltipProvider`、`TooltipBuilder` 及 Waila 实现均无需加载 TOP 类。元素工厂必须在客户端和专用服务端以相同顺序注册，因为这个版本由 TOP 分配整数类型 ID。

AE 转入正文回调时，`extension(TopBlockContext.class)` 或 `extension(TopEntityContext.class)` 返回当次的实际命中及绘制节点。嵌套容器应返回子容器的 `IProbeInfo`，这样扩展可以在同一行混用 AE 元素和 TOP 原生元素。该上下文只在本次回调内有效。TOP 的正文组装可以在服务端执行，Minecraft 客户端的字体、纹理和 GL 调用应放进客户端元素的绘制方法。延用 AE 已采集的 NBT，用一次快照生成文字和图形。

### 只依赖 AE 的扩展

若使用方只编译依赖 AE，完整功能需要三组公共接口。下列类型均由 AE 定义。TOP 后端负责换算为原生类型，扩展可以直接在专用服务端加载公共声明。

```java
public interface ProbeRegistration {
    void block(ResourceLocation id, int priority, BlockProbeProvider provider);
    void entity(ResourceLocation id, int priority, EntityProbeProvider provider);
    void blockHeader(ResourceLocation id, int priority, BlockHeaderOverride override);
    void entityHeader(ResourceLocation id, int priority, EntityHeaderOverride override);
    void blockConfig(ResourceLocation id, BlockConfigProvider provider);
    void entityConfig(ResourceLocation id, EntityConfigProvider provider);
    <T> void element(ResourceLocation id, Class<T> type, ProbeElementCodec<T> codec);
}

public interface ProbeNode {
    ProbeNode horizontal(LayoutStyle style);
    ProbeNode vertical(LayoutStyle style);
    void text(String text, TextStyle style);
    void item(ItemStack stack, ItemStyle style);
    void itemLabel(ItemStack stack, TextStyle style);
    void entity(Entity entity, EntityStyle style);
    void entity(String id, EntityStyle style);
    void icon(ResourceLocation texture, int u, int v, int width, int height, IconStyle style);
    void progress(long value, long maximum, ProgressStyle style);
    <T> void element(ResourceLocation id, T value);
}

public interface ClientProbeDrawing {
    <T> void elementRenderer(ResourceLocation id, ProbeElementRenderer<T> renderer);
    ProbeNode createRoot();
    OverlayStyle defaultOverlayStyle();
    void renderOverlay(OverlayStyle style, ProbeNode root);
}
```

- **采集与分派**。方块与实体分别提供服务端 NBT 采集和正文回调，正文取得同一份快照。方块分派入口接收所有 `IBlockState`，允许可空的 `TileEntity`；实体分派入口接收实际实体。两者均提供玩家、世界、探测模式及命中数据。现有 `addBlockEntityData/addBlockEntityBody` 可继续委托给对应的方块入口。每个 provider 保留自己的 ID、优先级和 NBT 命名空间。同一目标上允许多个正文提供器追加元素。
- **标题与配置**。标题回调取得独立的当前绘制节点，并返回是否替换 TOP 标准标题；返回 false 时保留后续原生处理。配置回调在当次查询的可变配置上修改选项。配置至少包括 RF 和储罐模式，以及 TOP 的拉杆、马匹、动物所有者、酿造台、刷怪笼、储罐、模组名、挖掘等级、可采集状态、作物、箱子及详细库存、红石、生物生命、成长、药水和蠹虫显示选项。支持读取既有值；布尔开关不足以表达 TOP 的三态模式。
- **自定义元素**。`ProbeElementCodec<T>` 提供 `encode(ByteBuf,T)` 和 `decode(ByteBuf)`，公共端注册类型及编解码器。只有客户端注册 `ProbeElementRenderer<T>`，提供 `width(T)`、`height(T)` 和 `render(T,int x,int y)`。AE 的 TOP 工厂将稳定的资源 ID 映射到 TOP 分配的整数 ID。两端需要以确定的相同顺序注册工厂，例如按资源 ID 排序后统一注册。不要将运行时整数 ID 写入存档。该设计允许开发者绘制已有元素无法表示的图形。
- **样式与独立 HUD**。每类元素都应能从后端默认样式开始，仅覆盖需要的字段。文字保留本地化和样式标记。布局返回可继续写入的子节点。独立 overlay 的位置、边框、偏移、背景和绘制时机由调用方指定。同一套元素签名可用于探测正文和独立 overlay。
- **后端能力查询**。正文和客户端绘制分别报告自身能力，例如嵌套布局、实体模型、自定义元素及独立 overlay。Waila 只支持文字时，调用方用文字表达同一数值。TOP 后端实现本节完整接口，上一节的原生上下文和注册 SPI 则允许直接使用 TOP 特定版本新增的能力。

### 绘制和探测能力

- **布局**。创建水平、垂直子容器，支持任意嵌套和插入顺序。子布局可设置边框色、间距和对齐。对应 `IProbeInfo.horizontal/vertical`、`ILayoutStyle`。
- **文本、物品、实体**。格式化文本、物品图标、物品名称、按标识或实例显示实体。保留原生文本样式标记（如 TextStyleClass.WARNING）、物品尺寸、实体尺寸及缩放。对应 `text`、`item`、`itemLabel`、`entity`。
- **纹理**。提供纹理 ID、源矩形、纹理尺寸与目标像素尺寸。对应 `icon`、`IIconStyle`。
- **进度**。原样接受 long 当前值和最大值。尺寸、边框、背景、两种填充色、文本开关、前后缀、数字格式、生命及护甲样式均可设置。对应 `progress(long,long,IProgressStyle)`，数字格式为 `FULL/COMPACT/COMMAS/NONE`。
- **自定义元素**。注册工厂、编码元素、解码、测量宽高及客户端绘制。使用 TOP 返回的运行时 ID。对应 `registerElementFactory`、`getElementFactory`、`IProbeInfo.element`、`IElementFactory.createElement(ByteBuf)`、`IElement`。
- **命中和模式**。方块、无方块实体的普通方块、实体分别可注册。提供 `NORMAL/EXTENDED/DEBUG`。方块命中保留位置、面、命中向量和 pick stack，实体命中保留实体和命中向量。对应 `registerProvider`、`registerEntityProvider`、`IProbeHitData`、`IProbeHitEntityData`。原生方块与实体 accessor 接口亦可由相应目标直接实现。
- **标准标题和配置**。支持方块及实体标准信息替换，保留原生布尔返回值。允许按命中目标配置 RF、储罐和原版提示项；保留 ConfigMode.NOT/NORMAL/EXTENDED。对应 `registerBlockDisplayOverride`、`registerEntityDisplayOverride`、`createProbeConfig`、`registerProbeConfigProvider`。
- **独立 HUD**。创建根布局和默认覆盖层样式，设置屏幕位置、背景、边框粗细和偏移，再在客户端绘制。对应 `getOverlayRenderer`、`IOverlayRenderer.createProbeInfo/createDefaultStyle/render`、`IOverlayStyle`。

对普通扩展，可在 AE 通用 builder 上增加 `horizontal(style)`、`vertical(style)`、`item`、`itemLabel`、`entity`、`icon` 和 `progress`。布局方法返回子 builder，元素方法写入当前节点。每种元素使用对应的样式类型，后端按自己的默认样式初始化。若要让扩展用同一套 AE 注册 API 处理普通方块和实体，也需要在 common/body 注册中分别增加方块、实体入口，允许过滤目标类型并指定优先级。只需要 TOP 的扩展可以直接使用 `TopIntegration.register` 注册原生提供器。

PE 的第一个调用点是工位进度。已有正文回调计算本地化标签后，可调用 `progress(value, maximum, style)`，长配方显示两位小数，已完整生成的标签可配合 `NumberFormat.NONE` 使用。能源仓则保留真实 long 电量及容量。Waila 可展示同一标签；扩展需要特定原生行为时通过 `extension` 检查对应后端。上游验收可用一个非方块实体方块、一个实体标题替换、一个含自定义元素的嵌套行，以及一个独立 HUD，分别核对四条调用路径。

在 TOP 后端的调用示例中，`extension` 是上述拟议方法，`top.info()` 是当前正文节点。直接使用 TOP API 的代码应放在可选集成类中。

```java
final class MachineBar {
    static void draw(TooltipBuilder builder, ItemStack stack, long stored, long capacity, String label) {
        builder.extension(TopBlockContext.class).ifPresent(top -> {
            IProbeInfo row = top.info().horizontal(top.info().defaultLayoutStyle().spacing(3));
            row.item(stack);
            row.progress(stored, capacity, row.defaultProgressStyle()
                .width(96).height(10).filledColor(0xff32a852).alternateFilledColor(0xff27914a)
                .borderColor(0xff404040).backgroundColor(0xff151515)
                .prefix(label).numberFormat(NumberFormat.NONE));
        });
    }
}
```

AE 的实现入口是 `ae2.api.integrations.igtooltip.TooltipBuilder`。TOP 专属实现位于 `ae2.integration.modules.theoneprobe`，其中 `TheOneProbeModule.apply` 负责注册，`BlockEntityInfoProvider.addProbeInfo` 接收命中数据并组装正文，`TopTooltipBuilder` 持有原生绘制节点。

## 配方失败的原生文本

配方结果消息保存完整 ITextComponent JSON，采集阶段写入 AE 快照。TOP 原生提供器读取这些已采集的消息，为每条消息附加工位名称并创建原生元素。元素通过 AE TextComponents.writeToPacket/readFromPacket 编解码，客户端绘制时解释翻译参数和样式。普通机器信息继续通过 AE 正文回调显示。Waila 在自己的客户端正文回调中解释相同组件。TOP 元素没有交互入口，组件的点击和悬停数据保留在传输内容中，控制器 GUI 提供相应原生交互。
