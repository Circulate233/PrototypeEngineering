# Java 与 ZS 自定义网络包

[API 目录](../../api.md) · [ZenScript 参考](../../api-zs-reference.md)

公共入口位于 api.sync。Java 在 PacketRegistrationEvent 中按资源 ID、载荷类、方向、编解码器及处理器注册 PacketType。事件在公共 PostInit 末尾发布，随后冻结。ZS 在 preinit 或普通启动 loader 中调用 Packets.registerClientbound/registerServerbound，双方必须具有相同的包 ID、方向和字段格式。运行中通过 Packets.get(id) 取得已注册的脚本包。注册关闭后再次声明会报错。

注册使用载荷类保证 Java 类型检查，线上使用资源 ID 路由。两个原生 Forge 消息分别承载客户端和服务端方向，扩展包无需占用不同的 Forge discriminator。已有 PE 原生包继续使用各自的注册入口。

~~~java
import com.circulation.prototype_eng.api.sync.PacketCodec;
import com.circulation.prototype_eng.api.sync.PacketDirection;
import com.circulation.prototype_eng.api.sync.PacketRegistrationEvent;
import com.circulation.prototype_eng.api.sync.PacketType;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.text.ITextComponent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import java.io.IOException;

public final class NoticePackets {
    public record Notice(ITextComponent message) {}

    private static PacketType<Notice> notice;

    @SubscribeEvent
    public static void register(PacketRegistrationEvent event) {
        notice = event.registry().register(new ResourceLocation("example", "notice"),
            Notice.class, PacketDirection.CLIENTBOUND, new PacketCodec<Notice>() {
                @Override
                public void encode(PacketBuffer buffer, Notice value) {
                    buffer.writeTextComponent(value.message());
                }

                @Override
                public Notice decode(PacketBuffer buffer) throws IOException {
                    return new Notice(buffer.readTextComponent());
                }
            }, (value, context) -> context.player().sendMessage(value.message()));
    }

    public static void send(EntityPlayerMP player, ITextComponent message) {
        notice.sendTo(player, new Notice(message));
    }
}
~~~

Java 使用前在 Forge 事件总线登记 NoticePackets.class。PacketContext 提供实际接收方向、玩家、serverPlayer 和 reply。客户端处理器通过已有 AE 主线程派发；服务端处理器通过玩家世界任务队列执行。连接已被替换或断开时，排队消息不再执行。客户端发来的玩家身份由连接确定，脚本字段不能替换发送者。修改方块、库存或权限数据前，处理器必须检查发送者对目标的访问权限和目标的当前状态。

PacketType 提供 sendToServer、sendTo、sendToAll、sendToDimension、sendToAllAround、sendToTracking。Java 的 encode/decode 可用于独立检查字段编解码，decode 要求完整消费缓冲区。收包时未知包、方向错误、格式损坏和回调异常均会报错，处理异常记录包 ID 与方向。原生 PacketBuffer 的字符串、NBT、物品和数组规则继续生效。

## ZS 注册和收发

~~~zenscript
import mods.prototype_eng.sync.Packets;
import mods.prototype_eng.text.Text;

var notice = Packets.registerClientbound("example:notice", function(buffer, context) {
    var message = buffer.readText();
    context.sendMessage(message);
});

var request = Packets.registerServerbound("example:request", function(buffer, context) {
    var label = buffer.readString(128);
    context.reply(Packets.get("example:notice"), function(response) {
        response.writeText(Text.translate("example.response", [label]));
    });
});
~~~

客户端事件或客户端界面可以调用以下方法发起请求。

~~~zenscript
Packets.get("example:request").sendToServer(function(buffer) {
    buffer.writeString("core");
});
~~~

向指定玩家发送时使用 sendTo(player, writer)。sendToAll(writer)、sendToDimension(dimension, writer)、sendToAllAround(dimension, x, y, z, radius, writer) 和 sendToTracking(entity, writer) 提供其他客户端目标。发送方法根据注册方向检查调用。context.player 为实际接收玩家，context.clientbound 表示接收端，context.reply(type, writer) 根据当前接收方向选择反方向发送。

Buffer 包装原生 PacketBuffer，支持 boolean、byte/unsigned byte、short/unsigned short、int、long、float、double、VarInt、VarLong、字符串、UUID、ResourceLocation、BlockPos、byte/int/long 数组、NBT、物品和 ITextComponent。写入和读取必须按相同顺序进行。writeBytes/readBytes、writeInts/readInts、writeLongs/readLongs 均采用原生带长度数组格式。readPosition 返回 X、Y、Z 数组，writePosition 接受三个坐标。readNbt/writeNbt 使用 IData compound，readItem/writeItem 使用 IItemStack，readText/writeText 使用 mods.prototype_eng.text.Text，并采用 AE 的 TextComponents 格式，支持已注册的自定义类型。remaining 和 skip 支持读取剩余数据。

writer 只可写入，handler 只可读取。缓冲区在回调结束后释放，禁止保存它供后续 tick 使用。需要保存时先复制读取结果。处理器返回时必须读完当前包，字段遗漏会报告未消费数据。数据处理与网络执行由调用方实际事件触发，本页示例不会自行发送消息。

机器和配方事件的注册与消息格式见[类型化配方事件](recipes.md#类型化配方事件与原生消息)。

AE 自定义文本类型的脚本注册、编解码与物品文本见[文本组件](text-components.md)。
