# 配方需求与事件 API

[API 目录](../../api.md) · [ZenScript 参考](../../api-zs-reference.md)

## 概率、随机输出与检查点

单个并行单位的执行概率以百分数表示。例如 150% 表示必定执行一次，另有 50% 的概率再执行一次。`ChanceMath.sampleTimes` 返回整批并行的实际执行次数。

`RandomOutputPool` 按整数权重无放回抽取，每轮最多选择 `pickCount` 项。普通结束产物在正式开始前确定，逐 tick 产物和检查点产物在对应阶段结算。

`Requirement.checkpoint(id, time, child, scaleWithProcess)` 在指定进度执行子需求。已完成的检查点在进度回退后不会重复扣料。

## 运行事件、实际产物与库存输入

`RecipeBuilder.onResults((process, inputs, outputs) -> ...)` 在真实 START 的输入与修饰器事务已提交、进程状态切换为运行之前调用。处理器按注册顺序共享此次执行的输出列表。Java 的 `inputs` 是不可变的 `List<GenericStack>`，每条对应实际预留的资源及数量，包含已选并行和概率结果。同一种资源来自多个仓时可以有多条记录。此列表只包含 START 已发生的 AE 资源消耗。后续工作刻及检查点各自在到达时结算。扫描可用性时不调用结果事件。

`outputs` 初始包含普通结束产物、选中分支的结束产物、加权抽取结果及原生随机数量产物。处理器可以删除、替换、插入、重排或清空整个列表。每条数量必须为正。保留下来的原始条目继续使用其溢出作废设置，新增条目默认要求完整交付。提交后复制结果，输出不足时整阶段回滚并重试。存档写入资源键、long 数量、顺序和溢出策略。回调应只编辑这份输出列表，将外部副作用放入可回滚的阶段事务；整批 START 仍可能被其他参与者撤销。

```java
final class OreRecipe {
    static void configure(RecipeBuilder builder, ResourceLocation inputId, ResourceLocation outputId,
                          AEKey oreKey, AEKey dustKey, AEKey bonusKey) {
        builder.randomInput(inputId, oreKey, 2, 5)
               .randomOutput(outputId, dustKey, 1, 3)
               .onResults((process, inputs, outputs) -> {
                   long ore = inputs.stream().filter(stack -> stack.what().equals(oreKey))
                       .mapToLong(GenericStack::amount).reduce(0L, Math::addExact);
                   if (ore >= 8) outputs.add(new GenericStack(bonusKey, 1));
               });
    }
}
```

随机数量区间含两个端点。每个并行独立抽样，数量为零时跳过转移。准入和执行使用相同进程种子与需求路径。Java 与 ZS 的配方构建器均提供 `randomInput`、`randomOutput`。ZS 的 `onResults(async, callback)` 回调接收 `(context, inputs, outputs)`。输入支持 `size/get`，输出支持 `size/get/set/insert/add/remove/clear`。同一进程收到的 ZS 输入视图不能被修改。

`RecipeRequirements.INVENTORY_INPUT` 接受 `InventoryInputRequirement(check, consumption)`。两个回调依次收到同一份可用库存快照和当前候选并行数。库存只包含该进程可访问的输入，已预留的数量已扣除。第一个回调返回 `ProcessResult`，成功时第二个回调向列表追加本次应消耗的总量。框架按资源键累加并实际预留，库存不足时回滚，禁止回调自行扣料。扫描、并行选择和真正开工均可重查，因此两个回调必须无副作用。ZS 使用 `Requirement.inventoryInput(id, unavailableReason, async, check, consumption)`，判定返回布尔值，消耗回调返回资源数组。只检查条件可使用 `RecipeRequirements.CONDITION` 或 `Requirement.condition`，无需读取库存。

### 环境条件

Java 的 `com.circulation.prototype_eng.api.recipe.requirement.EnvironmentConditions` 和 ZenScript 的 `mods.prototype_eng.recipe.Requirement` 提供以下工厂。每个工厂返回一项普通配方需求，可直接放进配方的需求列表，无需搭建检测仓。高度和维度直接使用控制器绑定信息，其他条件按需读取[环境快照](recipe-execution-policy.md#环境快照)。同一轮候选共享采样结果，正式开工时重新判断。条件未满足时返回可重试的提示，开工后时间、天气和月相变化不影响已开始的配方。

| 条件 | 工厂 | 判定 |
| --- | --- | --- |
| 群系 | `biome(id, biomes)` | 按控制器方块坐标查询，同列表内的任一群系注册 ID 匹配即通过。Java 接受 `ResourceLocation...`，脚本传字符串数组。 |
| 高度 | `height(id, minY, maxY)` | 控制器方块的 Y 坐标必须位于闭区间内。 |
| 时间 | `time(id, startTick, endTick)` | 对世界时间取 24,000 刻昼夜周期。两端包含在内，起点大于终点时跨过第 0 刻。另有 `day(id)` 和 `night(id)`，按世界的原生昼夜状态判定。 |
| 维度 | `dimension(id, dimensions)` | 按维度数字 ID 匹配任一值，支持负数。Java 接受 `int...`，脚本传整数数组。 |
| 月相 | `moonPhase(id, phases)` | 按世界的原生编号 0 至 7 匹配任一值。主世界 0 为满月，4 为新月。Java 接受 `int...`，脚本传整数数组。 |
| 天气 | `weather(id, weather)` | 使用世界当前天气状态。Java 传 `EnvironmentConditions.Weather` 的 `CLEAR`、`RAIN` 或 `THUNDER`，脚本传 `"clear"`、`"rain"` 或 `"thunder"`。降雨与雷暴各用一个值，屋顶和群系不会改变该世界状态。 |

```zenscript
import mods.prototype_eng.recipe.Requirement;

val conditions as Requirement[] = [
    Requirement.biome("pack:desert", ["minecraft:desert"]),
    Requirement.height("pack:height", 64, 96),
    Requirement.time("pack:dawn", 23000, 1000),
    Requirement.dimension("pack:overworld", [0]),
    Requirement.moonPhase("pack:moon", [0, 4]),
    Requirement.weather("pack:clear", "clear")
];
```

群系、维度和月相列表内是任选，配方中分别声明的多个条件则必须全部满足。

默认 JEI 配方页在底部用一行图标显示环境条件。群系、高度、时间、维度、月相和各天气类型分别占一个槽位，同类声明在悬停提示中逐条列出。时间使用原版时钟，维度使用原版下界传送门动画，月相会轮换显示配方声明的月相。可以在 JEI 物品列表找到这些条件，也可以在配方页上悬停图标，按 R 或 U 查看对应条件类型关联的所有配方。样板录入仍按配方的材料输入输出生成。

## 燃料与工具

燃料和工具预设分别为 Java 的 `ItemProcessingRequirement.fuel/tool` 和 ZS 的 `Requirement.fuel/toolDurability`。燃料使用 Forge 熔炉燃烧时间补足并行所需的总 tick 数，最后一件燃料按整件消耗。工具按每并行一件扣耐久，保留物品身份及 NBT，达到原版损坏条件时销毁。燃料容器、尚可使用的受损工具与输入占用在同一 START 事务内交付至输出仓。

`ItemProcessingRequirement.tool(id, matcher, damage)` 默认在当前配方线程按 `AEItemKey` 筛选候选，ZS 的 `toolDurability` 按物品类型筛选。匹配器必须无副作用，可以收到不可损坏的物品或不同仓室中的相同物品。需要读取主线程数据时使用 `ItemProcessingRequirement.tool(id, CallbackThread.OWNER, matcher, damage)`，此时只检查可损坏的物品，选够后停止。

## 机器事件

按机器声明注册 `MachineType.Builder.onEvent(EventClass.class, handler)`。成型变化通过 `MachineLifecycleEvent.FormedChanged` 获取前后状态，每次已接受的结构更新可监听 `MachineStructureUpdateEvent`。加载、卸载、破坏及 pre/normal/post tick 分别使用现有类型。配方结算后发布 `RecipeExecutionEvent`，包含进程、阶段、结果及 `STARTED/TICKED/FINISHED/BLOCKED/FAILED/CANCELLED`。显式取消没有阶段。需要事务控制时继续使用 `RecipeBuilder.event(id, stage, handler)`。

ZS 机器声明的 `onEvent(kind, async, callback)` 接受 `loaded/unloaded/formed/unformed/structureUpdate/broken/preTick/tick/postTick`。回调取得控制器和细节值，如加载边界、卸载原因或结构更新后的成型状态。机器声明的 `onRecipeEvent(kind, async, callback)` 接受上述六种配方通知，回调取得配方上下文、原因和参数；显式取消时 `context.stage` 为空字符串。

## 类型化配方事件与原生消息

ZS 必须在支持线程选择的回调前指定一个布尔参数。例如 `builder.onRecipePreTick(true, handler)` 允许异步，`builder.onRecipePreTick(false, handler)` 指定主线程。见[各入口的参数](recipe-execution-policy.md#zs-回调线程)和[向主线程提交任务](recipe-execution-policy.md#向主线程提交任务)。

Java 的 `MachineType.Builder`、`RecipeBuilder` 和 `RecipeConfiguration.Builder` 均使用 `onEvent(EventClass.class, handler)`。配方池使用 `withEvent(EventClass.class, handler)`。配方事件默认沿用当前阶段的执行线程，可在事件类型和处理器之间传入 `CallbackThread.OWNER` 指定主线程。注册按声明顺序执行，机器处理器先于配方处理器。控制事件拒绝当前阶段后停止后续同次事件处理器。配方复制、配置合并和池冻结保留具体回调。存在可改写开始行为的事件时，库存索引保留候选并交由实际准入检查。

| Java 事件类 | 调用位置 | ZS 直接方法 |
| --- | --- | --- |
| RecipeCheckEvent | 准入扫描和实际 START 的 PRE、POST | onRecipeCheck、onRecipePreCheck、onRecipePostCheck |
| RecipeStartEvent | 真实 START 已暂存材料和需求效果之后，正式完成之前 | onRecipeStart |
| RecipeTickEvent | TICK 的 PRE、POST | onRecipeTick、onRecipePreTick、onRecipePostTick |
| RecipeFinishEvent | END 的产物和需求效果已暂存之后，正式完成之前 | onRecipeFinish |
| RecipeFailureEvent | 阶段回滚后，失败状态及是否终止执行确定之前 | onRecipeFailure |
| RecipeOutputEvent | START 正式开始之前，抽取完成后的产物列表 | onRecipeOutputs |

ZS 的 Builder、Pool 和 MachineType 提供相同的直接注册方法。check 和 tick 的通用方法接收两个阶段，也可以只注册明确的 pre/post 方法。事件公开 phase、context、controller、parallelism、probing、inputs、outputs 和 result。output 事件的 inputs 为不可变视图，outputs 提供完整的增删改和重排。其他事件的材料视图供读取，开始阶段完成后的输入快照随产物保存，重载后继续可读。check 的 PRE 可以通过 event.parallelism 修改当前进程并行值，实际材料按最终值预留；预检回滚此修改。

~~~java
import com.circulation.prototype_eng.api.recipe.RecipeBuilder;
import com.circulation.prototype_eng.api.recipe.event.RecipeEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeTickEvent;
import com.circulation.prototype_eng.api.recipe.event.RecipeFailureEvent;
import com.circulation.prototype_eng.api.recipe.process.ProcessResult;
import net.minecraft.util.text.TextComponentTranslation;

final class TemperatureRules {
    static void attach(RecipeBuilder builder) {
        builder.onEvent(RecipeTickEvent.class, event -> {
            if (event.phase() == RecipeEvent.Phase.PRE && event.parallelism() > 4) {
                return ProcessResult.blocked(new TextComponentTranslation(
                    "example.temperature.insufficient", event.parallelism()));
            }
            return ProcessResult.success();
        });
        builder.onEvent(RecipeFailureEvent.class, event -> {
            if (event.canChangeProgress()) event.regressProgress(1);
            return ProcessResult.failure(false, event.cause());
        });
    }
}
~~~

~~~zenscript
import mods.prototype_eng.recipe.Builder;
import mods.prototype_eng.recipe.TickEvent;
import mods.prototype_eng.recipe.FailureEvent;
import mods.prototype_eng.recipe.Result;
import mods.prototype_eng.text.Text;

var builder = Builder.create("example:temperature", 200);
builder.onRecipePreTick(true, function(event as TickEvent) {
    if (event.parallelism > 4) {
        return Result.failure(false,
            Text.translate("example.temperature.insufficient", ["4"]).color("RED"));
    }
    return Result.success();
});
builder.onRecipeFailure(true, function(event as FailureEvent) {
    if (event.canChangeProgress) {
        event.regressProgress(1.0);
    }
    return Result.failure(false, Text.literal("检查机器状态：").append(event.cause));
});
~~~

控制回调必须返回非空结果。Java 返回 ProcessResult，ZS 返回 Result；成功返回 success()，继续后续处理器。blocked(message) 保留进度并等待下次调度；failure(false, message) 显示失败并保留配方，后续可以重试；failure(true, message) 终止本次配方。普通控制事件收到第一个拒绝结果就停止同次分发，暂停和失败均回滚当前阶段，之前成功执行的阶段已经结算。outputs 回调仅修改结束产物列表，不返回控制结果。

`RecipeFailureEvent` 可指定同一配方重试时的进度。Java 和 ZS 都提供 `resetProgress()`、`regressProgress(amount)` 和 `setRetryProgress(target)`。`canChangeProgress` 表示当前事件允许调整，`progress` 是失败前的进度，`retryProgress` 是回调当前指定的进度。数量以已应用速度倍率的工作 tick 计算。`regressProgress` 最多退到零，`setRetryProgress` 只接受零到失败前进度之间的有限值。

进度调整在执行中的 TICK 或 END 阶段被拒绝、回滚完成且进程保留重试时生效。START 失败、材料执行和协作提交冲突不支持调整。成功 tick 计数以及已经提交的输入和输出保持原值，普通逐 tick 需求在下一次成功执行时继续结算。再次达到已结算的进度区间时，进度检查点和跨配方批次按进度分摊的 FE 不会重复结算。终止配方仍按原有失败流程执行。保存时会在需要时记录已经达到的最高进度，旧存档使用现有进度作为初始最高进度。

失败回调读取 cause、destructRecipe 和 result，并返回保留或替换结果。返回 event.result 保留当前拒绝结果；返回 blocked 或 failure 替换原因和终止策略，后续失败处理器能读取已替换的结果。失败回调中的 success() 表示该处理器没有替换意见，保留当前拒绝；已经回滚的阶段不能通过此回调标记为完成。重试必须重新执行完整阶段，禁止跳过支付和产物结算。

PRE/POST 中的外部效果必须通过 event.transaction(async, EventTransaction.create(commit, rollback)) 登记完整可回滚操作，登记后仍须返回控制结果。禁止先修改世界再遗漏撤销操作。失败回调发生在回滚完成后，禁止登记事务。业务拒绝必须返回结果；回调抛异常时记录日志并按运行故障处理。

Java 的 ProcessResult.message() 返回 ITextComponent。显式文本通过原生组件构造 Blocked/Failure。内部原因标识和参数仍用于配方结果判定，显示时统一转为 TextComponentTranslation，在客户端解释。ZS 可用 Result.success、Result.blocked(Text)、Result.failure(destructRecipe, Text) 创建结果包装，并读取 successful、blocked、failed、destructRecipe 和 message。EventTransaction.result(result) 可用于已有事务式事件 API。

GUI 和探针在客户端按本地语言显示文本组件，保留翻译键、参数和样式。自定义组件需要在两端注册相同的编解码器。

Text 提供 literal、translate、translateComponents、score、selector、keybind、fromJson/toJson、append、style/withStyle，以及颜色、字体、插入、点击与悬停的便捷方法。Style 包装提供对应字段的读取、修改、父样式和清除点击/悬停方法，所有修改方法返回独立包装值。translate 接收字符串数组，translateComponents 接收 Text 数组；任意原生 JSON 参数形式可用 fromJson 表达。

机器声明还提供 onMachineLoaded、onMachineUnloaded、onStructureFormed、onStructureUnformed、onStructureUpdate、onControllerBroken、onMachinePreTick、onMachineTick、onMachinePostTick。Java 仍按对应 MachineLifecycleEvent、MachineStructureUpdateEvent 和 MachineTickEvent 的具体类注册，ZS 回调获得控制器及该事件的边界、原因、成型状态等信息。

AE 物品文本和脚本自定义类型的注册、渲染及 JSON/网络回调见[文本组件](text-components.md)。
