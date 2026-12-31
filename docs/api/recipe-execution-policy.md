# 配方发现、执行策略与组合池

[API 目录](../../api.md) · [ZenScript 参考](../../api-zs-reference.md)

## 选择执行策略

新建 `MultithreadController` 和 `CrossRecipeController` 默认使用 `FULL_ASYNC`。自定义机器声明工作槽组件、机器 tick 监听器或计算机纯输入配方时，未显式指定执行模式或策略也使用 `FULL_ASYNC`。`scanAsync()` 控制候选查找、进程实例创建、试运行和扫描准入。`workAsync()` 控制机器 tick 和正式配方工作。指定主线程的操作仍在服务端主线程执行。

| 策略 | 扫描 `scanAsync()` | 机器与配方工作 `workAsync()` |
| --- | --- | --- |
| `FULL_ASYNC`（默认） | 工作线程 | 工作线程 |
| `ASYNC_SCAN` | 工作线程 | 主线程 |
| `ASYNC_WORK` | 主线程 | 工作线程 |
| `SYNCHRONOUS` | 主线程 | 主线程 |

Java 使用 `MachineType.Builder.executionPolicy(ControllerExecutionPolicy.ASYNC_SCAN)`，ZenScript 使用 `.executionPolicy("ASYNC_SCAN")`。其他策略使用表中的枚举名。

## 需求与事件的线程选择

生命周期、GUI 信息和结构更新事件在各自的调用位置执行。机器 tick、配方执行通知、配方检查、开始、运行、完成、失败和产物回调支持单独指定线程。注册父事件类型会匹配对应子类。

Java 的 `MachineType.Builder.onEvent`、`RecipeBuilder.onEvent`、`RecipeConfiguration.Builder.onEvent` 和 `RecipePool.withEvent` 在事件类和回调之间接受 `CallbackThread` 参数。`RecipeBuilder.onResults` 的第一个参数也可以填写该枚举，直接实现 `RecipeResultEvent` 可以覆盖 `thread()`。省略线程声明时使用 `CallbackThread.ASYNC`，由当前阶段的策略决定在哪个线程执行。允许异步的回调只可读取线程安全的数据或操作当前独占的配方状态。需要访问主线程专属对象时，显式使用 `CallbackThread.OWNER`，或通过 `Sync.runSync`、`Sync.callSync` 执行局部操作。

```java
import com.circulation.prototype_eng.api.scheduler.CallbackThread;

builder.onEvent(RecipeStartEvent.class, event -> {
    var snapshot = event.process().environment();
    return checkStart(snapshot, event.parallelism());
});
builder.onEvent(RecipeStartEvent.class, CallbackThread.OWNER, event -> {
    return checkWorld(event.machine());
});
```

监听器按注册顺序执行，先机器再配方。同一列表中连续的主线程回调合并调度，遇到异步监听器时回到原工作线程。可拒绝的事件返回失败时停止后续监听器。`event.addTransaction(transaction)` 沿用添加事务时的执行线程，也可用 `event.addTransaction(CallbackThread.OWNER, transaction)` 单独指定。提交按添加顺序执行，回滚按相反顺序执行。`RecipeEventHandler` 可通过 `threading()` 单独指定各步骤，默认随控制器策略执行。

`new InventoryInputRequirement(checkThread, check, consumptionThread, consumption)` 分别指定可用性检查和消耗选择的线程。`new SelectiveModifierDescriptor(id, thread, modifier)` 指定选择器或催化剂的单个修改器线程。两个构造器省略线程参数时使用 `CallbackThread.ASYNC`，需要在主线程运行时显式传入 `CallbackThread.OWNER`。

`RecipeRequirementSystem.threading(payload, stage)` 分别为 `START`、`TICK`、`END` 声明线程。声明在创建需求定义时计算，运行时覆盖数量和属性沿用定义的声明。选择 `RequirementThreading.ASYNC` 允许调度器使用工作线程，`OWNER` 要求全部步骤在主线程，`OWNER_EFFECTS` 允许纯计算在工作线程。未覆盖 `threading` 的需求采用 `ASYNC`。同步策略不会因为需求允许异步而启动工作线程。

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

`CONTEXT` 与 `CANCEL` 只要有一个阶段要求主线程就会生效。其余步骤只约束所声明的阶段。需求内部还可以局部调用主线程。

以下声明让开始阶段在主线程读取外部数据、提交、完成和回滚，纯计算和基于快照的预留可在工作线程执行。若预留也要读写原生对象，必须加入 `Step.ACQUIRE`。

```java
private static final RequirementThreading START_THREADS = RequirementThreading.onOwner(
    Step.PREPARE, Step.COMMIT, Step.COMPLETE, Step.ROLLBACK);

@Override
public RequirementThreading threading(MyInput payload, RecipeStage stage) {
    return stage == RecipeStage.START ? START_THREADS : RequirementThreading.ASYNC;
}
```

`Step` 是 `RequirementThreading` 的内部枚举。若物理存储必须在主线程访问，创建时使用 `new StorageContext(onChanged, true)`。调度器在获取物理锁之前选择线程，该存储的校验、写入、完成和回滚都在主线程执行。主线程预留可以使用 `context.tryRecipeLock()`，成功后必须在 `finally` 中调用 `context.unlock()`。其他配方独占该存储时返回 `false`，禁止阻塞等待仍需主线程回调的工作线程。

生命源质和恶魔意志在工作线程检查绑定、查找共享余额并计算并行用量。有可用仓室时才在主线程访问宝珠网络或区块意志并预留。燃料和工具在工作线程收集库存、预留消耗和返还物，Forge 燃烧时间、容器和耐久回调在主线程按原库存顺序执行。

网络需求在配方工作线程读取已发布的研究快照、检查并发名额并预留资源。试运行不占名额、不扣资源。正式运行时，同一机器的多个工位共享一个名额，分别结算各自的资源用量。单资源扣减采用原子更新，多资源预留按队伍整笔检查和扣减。网络重新发布后旧授权失效，撤销只退回原 tick 的预算。

`NetworkRuntime.Capture` 和 `NetworkComputerComponent.Capture` 的 `current` 默认在服务端主线程执行。可并发读取的版本检查可声明为 `NetworkRuntime.ConcurrentProof`，例如 `(NetworkRuntime.ConcurrentProof) () -> revision == capturedRevision`。`revision` 必须对工作线程可见。禁止在该回调中读世界、访问方块实体或获取其他存储锁。供给在整个注册期内固定时可用 `NetworkRuntime.ConcurrentProof.FIXED`。

自定义结构宿主可覆盖 `MachineStructureHost.networkStructureProof(captured)`。PE 在主线程调用这个方法，工作线程只调用它返回的 `ConcurrentProof`。配置替换、控制器卸载或权限撤销后，旧校验必须返回 `false`，即使重新安装的配置内容完全相同。无法提供这种校验时返回 `null`，PE 会在主线程调用 `structureConfiguration()`。结构和供给分别选择校验线程。

外部参与者实现 `NetworkParticipant.Concurrent` 后，工作线程可调用 `state()` 和 `Capture.current()` 复核供给。两者必须只读且不能阻塞。即使参与者停用后重新启用，原版本的校验也必须失败。`capture`、`commit` 和 `cancel` 仍在主线程执行。队伍解析器只有在 `resolve` 能读取已安全发布的不可变成员数据时，才可实现 `OwnerTeamResolver.Concurrent`。默认 FTB 实现读取实时队伍数据，需在主线程复核。

计算机纯输入配方优先读取 `ComputerController.concurrentInstalledInventory()`。自定义控制器可覆盖此方法，返回当前有效的不可变组件库存；使用内置组件时可调用 `computerComponents().installedConcurrent()`。返回 `null` 时由主线程调用 `installedInventory()` 取得当前库存。这个选择只影响库存读取。

计算仓实现 `ComputationHatch.Concurrent` 后，工作线程可以调用 `isValid()`。自定义库存可将 `MachineComputerComponents.Sources.current` 声明为 `NetworkRuntime.ConcurrentProof`，绑定更换或失效时必须返回 `false`。只有绑定和全部已安装组件都能并发校验，工作线程才会复用该快照。物理槽位和组件供给仍在主线程采集。

星能仓在结构检查时绑定当前缓冲区。工作线程负责星能输入、输出和回滚，并按已发布的光束记录判断聚焦是否有效。原生控制器复用本刻采集的世界总时间。外部主机可通过 `MachineLifecycleHost.sampledWorldTick()` 提供该值，返回 `Long.MIN_VALUE` 时每轮调度按需在主线程读取一次。星辉的夜间状态、天空可见性、可见星座也按需采样。仓室卸载后旧绑定失效，必须重新检查结构才能使用新缓冲区。

## ZS 回调线程

ZS 必须在下表所列回调前指定一个 `async as bool` 参数。`true` 沿用当前阶段的执行线程，扫描阶段由 `scanAsync()` 决定，正式工作由 `workAsync()` 决定。`false` 要求使用服务端主线程。

| 注册位置 | 用法 |
| --- | --- |
| MachineType、Builder、Pool | `onRecipeStart(async, handler)` 等全部类型化配方事件，含 PRE、POST 和输出 |
| MachineType | `onMachinePreTick(async, handler)`、`onMachineTick(async, handler)`、`onMachinePostTick(async, handler)` |
| MachineType | `onEvent("tick", async, callback)`、`onRecipeEvent(kind, async, callback)` |
| Builder | `onResults(async, callback)` |
| Builder、Pool | `event(id, stage, async, callback)` |
| Requirement | `condition(id, reason, async, check)`、`inventoryInput(id, reason, async, check, consumption)` |
| SelectiveModifier | `create(id, async, callback)` |
| 允许附加事务的配方事件 | `event.transaction(async, transaction)` |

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

高度和维度预设直接读取 `lifecycle.identity()` 的控制器位置和维度。其他内置环境条件通过 `process.environment()` 按需采样。`EnvironmentSnapshot.capture(host)` 只能从主线程直接调用，结果包含控制器坐标、维度、群系注册名、世界时间、昼夜、月相、降雨和雷暴。工作线程可用 `EnvironmentConditions.Declared.check(snapshot)` 求值。

自定义条件可定义 `EnvironmentSnapshot.Source<T>`。PE 在主线程调用 `capture`，同一台机器在一次调度的同一阶段内按来源对象的身份复用结果。必须复用同一个 `Source` 实例，返回非空、不可变且不持有世界或方块实体的数据。扫描候选可以共用一次采样，正式开工会重新采样；下一次调度不沿用旧值。未绑定生命周期时，`process.environment()` 和 `process.environment(source)` 都返回 `null`。

```java
private static final EnvironmentSnapshot.Source<Boolean> NETHER =
    lifecycle -> lifecycle.host().world().provider.isNether();

static boolean inNether(RecipeProcess process) {
    return Boolean.TRUE.equals(process.environment(NETHER));
}
```

自定义 `RecipeCondition` 默认随当前阶段执行。条件可能多次求值，必须无副作用。需要读取仅能在主线程访问的数据时，使用 `RecipeCondition.onOwner(condition)` 包装该条件，或覆盖 `requiresOwnerThread()` 返回 `true`。Java 和 ZS 的内置环境预设自动使用快照。

多个控制器可以根据同一份库存各自选择并行数。实际执行时若共享资源不足，对应进程等待，不推进进度。

## 多个提供者的组合配方池

`CompositeRecipePool(id, titleKey, children)` 可以组合简单池、通用池、自定义池和其他组合池。结果按子池顺序排列。同一配方对象只出现一次，相同 ID 对应不同对象时注册失败。同一配方被多个子池接受时，取各池允许的最大数量上界。

`match(inventory)`、`match(inventory, parallelism)` 和 `beginMatch(inventory, parallelism, groups)` 按相同规则返回候选。每个配方的上界独立计算，多个候选可能使用同一份材料。

ZenScript 使用 `Pool.combine` 组合完整声明的配方池，子池无需单独注册：

```zenscript
var mixed = Pool.combine("addon:mixed", "addon.pool.mixed", [simplePool, generalPool]);
mixed.register();
```

组合时必须为同一配方提供一致的保存版本和编解码器。组合池保留创建时的成员，之后追加到子池的配方不会自动加入已创建的组合池。
