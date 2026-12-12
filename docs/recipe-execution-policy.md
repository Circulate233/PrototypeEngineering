# 配方发现、执行策略与组合池

## 选择执行策略

`ControllerExecutionPolicy` 把候选发现和机器工作分开选择；按用户明确选择，新建 `MultithreadController`/`CrossRecipeController` 默认 `FULL_ASYNC`。

| 策略 | 候选发现 | 普通机器回调与配方工作 |
|---|---|---|
| `FULL_ASYNC`（默认） | worker | 尽可能在 worker |
| `ASYNC_SCAN`（半异步1） | worker | 主线程 |
| `ASYNC_WORK`（半异步2） | 主线程 | 尽可能在 worker |
| `SYNCHRONOUS` | 主线程 | 主线程 |

Java 在机器创建声明中调用 `MachineType.Builder.executionPolicy(ControllerExecutionPolicy.ASYNC_SCAN)`；CT 对应 `.executionPolicy("ASYNC_SCAN")`，其余三个枚举名相同。scheduling组件保存Policy；策略由作者配置，属于内部调度，不在玩家GUI或tooltip中显示。旧存档只有Mode时按原ExecutionMode恢复，不擅自改变已有机器的执行位置。非空policy由原正式planner承接，`ExecutionMode`仍用于普通任务及旧声明，不新增另一套线程池或机器调度器。

## 需求与事件的线程选择

生命周期、GUI 信息和结构更新事件在各自的调用位置执行。只注册这些事件不改变配方工作线程。机器 tick、配方执行通知、配方检查、开始、运行、完成、失败和产物回调按监听器选择线程。注册父事件类型会匹配对应子类。

Java 的 `MachineType.Builder.onEvent`、`RecipeBuilder.onEvent`、`RecipeConfiguration.Builder.onEvent` 和 `RecipePool.withEvent` 在事件类和回调之间接受 `CallbackThread` 参数。`RecipeBuilder.onResults` 的第一个参数也可以填写该枚举。旧签名默认在主线程调用监听器。直接实现 `RecipeResultEvent` 可以覆盖 `thread()`。使用 `CallbackThread.ASYNC` 必须保证回调只读取线程安全的数据或操作当前独占的配方状态。该选项沿用调用方的执行策略，同步策略和主线程准入不会额外派发任务。

```java
import com.circulation.prototype_eng.api.scheduler.CallbackThread;

builder.onEvent(RecipeStartEvent.class, CallbackThread.ASYNC, event -> {
    var snapshot = event.process().environment();
    return checkStart(snapshot, event.parallelism());
});
builder.onEvent(RecipeStartEvent.class, CallbackThread.OWNER, event -> {
    return checkWorld(event.machine());
});
```

监听器按注册顺序执行，先机器再配方。主线程回调结束后，后续异步监听器回到原工作线程。可拒绝的事件返回失败时停止后续监听器。`event.addTransaction(transaction)` 沿用添加事务时的执行线程，也可用 `event.addTransaction(CallbackThread.OWNER, transaction)` 单独指定。提交按添加顺序执行，回滚按相反顺序执行。旧式 `RecipeEventHandler` 可通过 `threading()` 单独指定各步骤，默认随控制器策略执行。

`new InventoryInputRequirement(checkThread, check, consumptionThread, consumption)` 分别指定可用性检查和消耗选择的线程。`new SelectiveModifierDescriptor(id, thread, modifier)` 指定选择器或催化剂的单个修改器线程。两个构造器省略线程参数时，自定义回调默认在主线程执行。库存汇总、资源检查、催化剂匹配和内置速度修改器可在工作线程执行。

`RecipeRequirementSystem.threading(payload, stage)` 分别为 `START`、`TICK`、`END` 声明线程。声明在创建需求定义时计算，运行时覆盖数量和属性沿用定义的声明。选择 `RequirementThreading.ASYNC` 允许调度器使用工作线程，`OWNER` 要求全部步骤在主线程，`OWNER_EFFECTS` 允许纯计算在工作线程。旧实现覆盖 `requiresOwnerThread()` 并返回 true 时默认采用 `OWNER_EFFECTS`。同步策略不会因为需求允许异步而启动工作线程。

| `RequirementThreading.Step` | 作用范围 |
| --- | --- |
| `PREPARE` | 在当前需求到达时捕获输入，取得计算任务，保留和撤回计算结果 |
| `COMPUTE` | `RecipePureComputation.advance`。计算对象自身也可用 `requiresOwnerThread()` 指定主线程 |
| `ACQUIRE` | `start`、`tick`、`end` 或 `RequirementPreparation.acquire` 及有序后续操作 |
| `COMMIT` | 业务提交前检查、提交及提交后验证 |
| `COMPLETE` | 提交已确认，释放撤销信息 |
| `ROLLBACK` | 撤销预留或业务修改 |
| `CANCEL` | 配方取消时解除长期效果 |
| `CONTEXT` | 枚举可能访问的存储域 |

`CONTEXT` 与 `CANCEL` 只要有一个阶段要求主线程就会生效。其余步骤只约束所声明的阶段。`RecipeProcess.requiresOwnerThread()` 汇总需求阶段和事件的声明，不能据此推断整组调度位置。需求内部还可以局部调用主线程。

以下声明让开始阶段在主线程读取外部数据、提交、完成和回滚，纯计算和基于快照的预留可在工作线程执行。若预留也要读写原生对象，必须加入 `Step.ACQUIRE`。

```java
private static final RequirementThreading START_THREADS = RequirementThreading.onOwner(
    Step.PREPARE, Step.COMMIT, Step.COMPLETE, Step.ROLLBACK);

@Override
public RequirementThreading threading(MyInput payload, RecipeStage stage) {
    return stage == RecipeStage.START ? START_THREADS : RequirementThreading.ASYNC;
}
```

`Step` 是 `RequirementThreading` 的内部枚举。若物理存储本身必须在主线程访问，创建时使用 `new StorageContext(onChanged, true)`。调度器在获取物理锁之前选择线程，同一存储域的检查、应用、完成与回滚在同一线程处理。生命源质和恶魔意志按实际输入、每刻转移或输出选择主线程预留，存储结算也在主线程进行。普通资源、能量和同组其他需求可继续异步。

## ZS 回调线程

ZS 在回调前增加一个 `async as bool` 参数。`true` 允许在当前工作线程执行，`false` 要求使用服务端主线程。它遵循控制器的执行策略。扫描时的最终准入、试运行和显式同步策略仍可能在主线程调用允许异步的回调。省略参数时保留旧脚本的行为。

| 注册位置 | 用法 | 省略时 |
| --- | --- | --- |
| MachineType、Builder、Pool | `onRecipeStart(async, handler)` 等全部类型化配方事件，含 PRE、POST 和输出 | 主线程 |
| MachineType | `onMachinePreTick(async, handler)`、`onMachineTick(async, handler)`、`onMachinePostTick(async, handler)` | 主线程 |
| MachineType | `onEvent("tick", async, callback)`、`onRecipeEvent(kind, async, callback)` | 主线程 |
| Builder | `onResults(async, callback)` | 主线程 |
| Builder、Pool | `event(id, stage, async, callback)` | 随控制器策略执行 |
| Requirement | `condition(id, reason, async, check)`、`inventoryInput(id, reason, async, check, consumption)` | 主线程 |
| SelectiveModifier | `create(id, async, callback)` | 主线程 |
| 允许附加事务的配方事件 | `event.transaction(async, transaction)` | 沿用添加事务时的执行线程 |

`inventoryInput` 的两个回调共享同一个开关。字符串形式的机器事件只有 `preTick`、`tick`、`postTick` 参与工作线程调度。加载、卸载、结构更新、控制器破坏和 GUI 在原调用位置执行。

## 向主线程提交任务

Java 使用 `com.circulation.prototype_eng.api.scheduler.Sync`，ZS 导入 `mods.prototype_eng.Sync`。任务提交和同步调用的时机不同。

| 方法 | 执行时机 | 返回值 |
| --- | --- | --- |
| `Sync.addSyncTask(action)` | 异步线程提交后立即继续。调度器等待已接受的工作实际退出，在下一个可执行的主线程边界按入队顺序处理。嵌套提交排到队尾。主线程空闲时提交可以立即处理 | 无 |
| `Sync.runSync(action)` | 当前机器或配方回调等待主线程执行完这一段，再从原线程继续 | 无 |
| `Sync.callSync(supplier)` | 与 `runSync` 相同，同时返回计算结果 | Java 为 `T`，ZS 为 `crafttweaker.data.IData` |

排队任务独立于配方事务。即使配方随后失败或取消，已提交的任务仍会执行。必须在排队前保存需要的不可变数据，禁止在任务里继续操作已结束的事件、库存预留或临时产物列表。需要随配方撤销的修改必须注册事务。排队任务抛出运行时异常时记录错误并继续处理后续任务，等待式调用的异常会传回发起者。

`runSync` 和 `callSync` 在主线程直接执行。在异步线程中，仅支持 PE 调度器管理的机器 tick 和配方执行回调。禁止持有物理存储锁等待主线程，禁止主线程回调等待同一工作线程或下一刻。普通后台线程在服务端运行期间可用 `addSyncTask`，没有活动调度器时提交会抛出异常。纯计算任务、库存检查和准入试运行禁止发布副作用。

~~~zenscript
import mods.prototype_eng.Sync;
import mods.prototype_eng.recipe.Builder;
import mods.prototype_eng.recipe.Result;

var builder = Builder.create("example:async", 200);
builder.onRecipeStart(true, function(event) {
    val id = event.recipeId;
    val count = Sync.callSync(function() {
        return event.parallelism as crafttweaker.data.IData;
    }) as int;
    if (count > 1) {
        Sync.addSyncTask(function() { print(id); });
    }
    return Result.success();
});
~~~

上例用并行数演示 ZS 返回值转换。实际脚本可以在异步事件中直接读取 `event.parallelism`，只在需要读取主线程数据时使用 `callSync`。

~~~java
import com.circulation.prototype_eng.api.scheduler.Sync;

int light = Sync.callSync(() -> world.getLight(pos));
if (light > 0) {
    var target = pos.toImmutable();
    Sync.addSyncTask(() -> world.checkLight(target));
}
~~~

## 环境快照

`EnvironmentSnapshot.capture(host)` 在主线程读取控制器坐标、维度、群系注册名、世界时间、昼夜、月相、降雨和雷暴。记录中不持有世界或方块实体。工作线程可直接读取该记录，也可用 `EnvironmentConditions.Declared.check(snapshot)` 求值。配方回调可以调用 `process.environment()`，未绑定生命周期时返回 null。扫描试运行与正式执行分别按需捕获，各自复用快照。正式开始时重新读取，避免沿用扫描时已经过期的天气或时间。

普通 `RecipeCondition` 默认使用主线程。仅使用不可变数据或环境快照的自定义条件可以覆盖 `RecipeCondition.requiresOwnerThread()` 返回 false。Java 和 ZS 内置环境预设自动使用快照。

共享仓室的安全基础是物理StorageContext的预留/版本/事务，分组串行用于减少冲突；只读扫描仍可并发。当前准入没有长期保留物料，多个控制器可能按同一时点库存选中较高并行，实际阶段不足的一方等待且不推进，不把扫描建议当成共享库存配额。四策略的真实共仓验证及全局准入分配的设计边界见[共享仓室](storage-redesign.md#共享仓室的并发与并行边界2026-11-12)。

## 异步发现与主线程准入

主线程捕获本次canonical池选择、工位范围及目录generation；多池选择只复制provider引用，不在此处枚举全量配方。`beginScan(limits, true)`交付`discoveryWork()`给一个独占worker，推进原`CandidatePass`和池索引。worker读取输入存储的独立数量捕获、计算候选及数量上界；池/index扩展仍须遵守纯发现合同，不能运行START、扣料或写机器/世界。库不因选择异步而允许纯发现回调发布副作用。

同一轮机器先各自在owner捕获发现任务，再批量派发原worker池，避免逐台提交并等待而把空载扫描串行化。批次实际退出后，每台只消费自己的准确结果，再由主线程调用`finishDiscovery`并预算化复核目录、绑定、有效性和quantity revision；过期意见重取。随后factory、最终数量selector、FE/条件/权限、START probe以及工位准入都在owner进行。没有把“库存命中”当作实际资源预留，也不会在worker发布Process或工位状态。发现批次仍在本次正式scheduler周期内join，不宣称扫描任务可独立跨tick后台运行。

固定输入的空库存/无候选发现不会创建`RecipeProcess`、START事务或逐候选`RecipeInventoryMatch`对象。池索引、canonical顺序、共享组合视图和上次配方单项索引复用缓存；单输入池直接读所需key，不枚举无关库存。通用/自定义/动态输入无法证明必要下界时保留候选，之后仍可能需要主线程构造临时进程做真实探测，不宣称所有扩展的空载均零分配。

## 完成后的继续搜索

多线程每个声明工位仅缓存上次真实完成的配方ID。新扫描先按当前目录重新解析canonical、验证本次选池和工位组，再只探该配方；成功可绕过整池发现，失败沿剩余预算回到正常候选发现，同pass不重复探该失败项。取消、失败和手工detach不改成功历史；工位恢复清空这份瞬态提示，不把它当作持久化授权。已知stock线性路径的单项重试也复用固定输入数量上界，父并行100万、库存仅够2时只需一次真实probe；未知factory/selector/modifier保持保守搜索。

跨配方控制器以“上次准入成功配方之后”为下一完整pass的轮转起点；当前pass的offset保持不变，每个实际候选仍检查一次，成功不刷新预算。不复制或旋转配方列表，按当前generation既有priority二分起点；上次配方暂不在候选中仍按其目录位置继续，定义已删除则回到起点。真实START/共享并行/每配方线程上限继续决定准入，轮转不预留共享库存。

2026-11-12起，跨配方以[封闭批次](cross-recipe-batches.md)运行：空载收集相同TICK输入/输出的成员，原时长按并行加权，运行期间扫描暂停，统一完成/结算后再从轮转位置选择下一批。不同原时长不会造成短配方提前出料并反复补入。四种线程策略仍承接同一批次/事务协议。

## 多个提供者的组合配方池

`CompositeRecipePool(id, titleKey, children)`组合Simple、Default、自定义及其它组合池。child顺序决定组合自身首次出现的canonical顺序；相同canonical对象只出现一次，同ID不同对象拒绝。同配方被多个child接受时数量上界取最宽松值；任一child的null意见仅回退该child，empty意见不回退。

`match(inventory)`、`match(inventory, parallelism)`与预算化`beginMatch(inventory, parallelism, groups)`均保留这套顺序和去重；只读库存结果给出各配方独立上界，不能当作候选组已分摊材料。`beginCandidates(machine, groups)`保留每个child的策略、预算和freshness proof。冻结/替换把准确canonical和机器反查递交原child策略，不把它们改成平铺Default池。

实际`RecipeCatalog.Selection`对混合多池使用这一个组合入口，之后仍按全目录priority排序并与外部index取交集。最多16种provider身份序列缓存组合；首次编译发生在真正推进discovery的线程，因此异步策略不在主线程冷构建组合目录。工位上次配方索引另有最多64项引用缓存；这些缓存都不持有资源或执行许可。

CT可直接组合已完整声明的池，child无需另行register：

```zenscript
var mixed = Pool.combine("addon:mixed", "addon.pool.mixed", [simplePool, generalPool]);
mixed.register();
```

此接口保留准确ZenRecipe、codec和revision，同一配方的不同codec/revision绑定拒绝。显式组合应在child定义完整后创建；后续给另一个已注册child追加条目不会修改旧不可变组合的成员。机器动态选择多个已经冻结的池时，框架自动使用当前选择构建/复用组合，不受此声明时点限制。

## 验证入口

`ControllerExecutionPolicyTest`使用真实scheduler/controller，覆盖四策略×两控制器的发现、factory/selector/probe、普通回调、START/TICK/END线程及材料/FE支付；双入口latch证明多机发现确实重叠，单机发现失败仍等待其它已接收任务退出并正确归还全部生命周期。`AsynchronousRecipeDiscoveryTest`覆盖空库存0factory/selector、补料后准入、worker结果收据前库存变化拒旧，以及单项重试上界；`CrossRecipeRotationTest`覆盖真实库存变化的连续9轮公平准入。组合测试覆盖混合provider、canonical/组/交集/宽松bound、失效、缓存及CT编译；ownership回归覆盖中途capture异常、中断和准确claim归还。最终数量及IDE证据见[实施进度](implementation-status.md)。本轮不启动游戏，实际World回调和画面仍由用户复验。
