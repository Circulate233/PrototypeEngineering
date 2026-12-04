# The One Probe 兼容与扩展

机器探测通过 AE2S 公开的 `ae2.api.integrations.igtooltip.TooltipProvider` 接入。`META-INF/services/ae2.api.integrations.igtooltip.TooltipProvider` 注册本项目提供器，AE 负责向 TOP 注册和发送信息。TOP 保持可选依赖，原生 `getTheOneProbe` IMC 只注册能源显示配置，关闭能源仓重复的 int 能量条。

默认机器信息包含所有者、成型与运行状态、运行线程或活进程数、并行使用量，以及最多六条工位或活进程的状态、百分比和阻塞原因。潜行时同时显示成功运行时间与配方声明时长，按 tick 换算为秒；声明时长不作为剩余时间预测。超过六行时显示剩余工位数。AE 当前 `TooltipBuilder` 只公开文本接口，因此使用百分比文字展示进度。

并行控制器显示已选并行和最大并行。能源仓按输入、输出分别显示真实 long 电量与容量。资源仓显示两侧总槽数，不逐格扫描库存。存储被其他线程占用时显示忙碌。ME 材料仓与样板总成读取现有节点，显示在线、缺少频道、离线或正在启动；探测不创建节点。机器没有实际能耗统计时，禁止用静态配方需求推算实际 FE/t。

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
