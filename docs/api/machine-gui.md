# 控制器界面 API

[API 目录](../../api.md) · [ZenScript 参考](../../api-zs-reference.md)

## 主页面信息行

默认控制器的右侧正文可通过 `MachineGuiInfoEvent` 追加信息。标题固定在顶部，正文状态和追加行使用同一个可滚动区域。较长的文本会按可用宽度换行，正文超过十个显示行时出现 AE 滑块。鼠标滚轮在右侧信息区移动正文，也可拖动滑块到末尾。左侧工位列表有自己的滚动位置。

在 Java 声明机器时使用 `MachineType.Builder.onEvent(MachineGuiInfoEvent.class, handler)`。扩展已声明的机器可在初始化时调用 `MachineGuiRegistry.registerInfo(machineId, handler)`。机器自身的监听器先执行，按 ID 注册的监听器随后按注册顺序执行。

```java
builder.onEvent(MachineGuiInfoEvent.class, event ->
    event.addLine(new TextComponentTranslation("gui.pack.machine_temperature", readTemperature(event.machine()))));
```

在 ZenScript 中使用 `machine.onGuiInfo(handler)` 声明机器自己的监听器，或用 `MachineType.onGuiInfo(machineId, handler)` 扩展已有机器。事件提供 `controller` 和当前查看玩家 `viewer`。两侧 API 的 `addLine` 都支持直接传入字符串或本地化文本组件。

```zenscript
import mods.prototype_eng.MachineType;
import mods.prototype_eng.MachineGuiInfoEvent;
import mods.prototype_eng.text.Text;

MachineType.onGuiInfo("pack:reactor", function(event as MachineGuiInfoEvent) {
    event.addLine(Text.translate("gui.pack.machine_readout").color("aqua"));
});
```

服务端在默认容器打开且机器实例可用时采集正文。回调在机器工作线程完成后的读取点执行，每次从空的追加行开始，回调内只读取机器和世界状态。追加行通过独立的 AE 容器同步字段发送，客户端负责翻译和换行。编码结果相同时不重复发送，追加字段最多使用 64 KiB。

## 控制器库存

默认控制器左下角提供16个 AE 通用资源格。`controllerInventorySlots(int)` 设置开放数量，默认0；函数重载按当前机器计算，优先于固定值。函数缺失、被设为null、机器尚未装配或已注销时使用固定值；合法范围为0到16，越界抛出IllegalArgumentException。动态函数在服务端工作线程结束后的边界执行，必须只读取状态，禁止修改机器、库存或世界。

`machine.controllerInventory()` 返回AE的 `GenericStackInv`，实现 `GenericInternalInventory`。`getStack(slot)` 返回不可变 `GenericStack`，空格为null；`getKey(slot)` 返回 `AEKey`，`getAmount(slot)` 返回long数量。`insert/extract(slot, key, amount, Actionable)` 返回实际操作量，`Actionable.SIMULATE` 只模拟。默认物品容量遵守最大堆叠数，其他资源容量为 `Long.MAX_VALUE`；可用 `setCapacity(AEKeyType, long)` 设置类型容量。

默认实现 `ControllerInventory` 的 `availableSlots()` 返回开放数，`forEachAvailable((stack, slot) -> ...)` 遍历开放格（含null空格），`forEachStored(...)` 只遍历有资源的格子，含临时关闭格。`MachineControllerHost.controllerStack` 和 `forEachControllerStack` 同样使用 `GenericStack`。必须在服务端拥有机器执行权时访问库存，禁止配方工作线程直接操作库存；异步计算前必须采集只读数据。

格子从左到右、从上到下开放。未开放格子覆盖半透明白色，点击、拖动、双击、数字键、Shift移动与AE资源操作共用服务端开放状态检查。关闭格子保留资源，重新开放后恢复访问。存档保存完整资源键和long数量，读取时显式转换旧物品格式，不触发存取回调；拆除控制器通过 `AEKey.addDrops` 生成物品或AE真实资源包。

`MachineType.Builder.onControllerInsert(callback)` 和 `onControllerExtract(callback)` 分别注册置入和取出监听器，签名均为 `(machine, key, amount, slot)`。key为真实 `AEKey`，amount为实际变化的正long数量，slot为从0开始的物理槽位。也可按类注册 `builder.onEvent(ControllerInventoryEvent.Insert.class, event -> ...)`，取出事件为 `ControllerInventoryEvent.Extract`，事件类型位于 `com.circulation.prototype_eng.api.machine.event`。

模拟、拒绝、零量、相同内容写入和读档不触发事件；同格更换资源先通知取出旧资源，再通知置入新资源。回调在操作完成后执行，不能取消操作，可以继续操作库存。默认控制器在服务端调度边界分发事件，已替换或已注销的机器不会收到旧操作事件。自定义宿主提供自己的库存时，必须把实际操作接入对应机器类型的事件分发。

## 自定义容器和界面

在公共侧，`MachineGuiRegistry` 按机器类型 ID 注册 `BiFunction<InventoryPlayer, MachineControllerHost, ? extends AEBaseContainer>`。两侧 mod 初始化时安装相同容器绑定，重复 ID 拒绝。工厂负责创建绑定准确宿主的有效容器。没有绑定时使用该设备的默认容器。外部实体可独立实现宿主接口，无需继承默认控制器实体。

在客户端初始化时，通过 `MachineScreenRegistry` 指定容器类型和界面工厂：

```java
// common 初始化：MyContainer 直接继承 AEBaseContainer，构造调用 super(player, host.blockEntity())。
MachineGuiRegistry.register(typeId, MyContainer::new);

// client 初始化：MyGui 直接继承 AEBaseGui<MyContainer>。
MachineScreenRegistry.register(typeId, MyContainer.class, MyGui::new);
```

界面工厂接收 `(container, playerInventory)`。自定义容器需要在客户端注册与其类型对应的界面工厂，每个类型只能绑定一次。

自定义容器负责绑定目标、校验访问和修改权限，以及向客户端同步数据。界面类只在客户端注册。
