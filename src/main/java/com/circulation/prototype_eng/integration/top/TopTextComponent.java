package com.circulation.prototype_eng.integration.top;

import ae2.text.TextComponents;
import io.netty.buffer.ByteBuf;
import mcjty.theoneprobe.api.IElement;
import net.minecraft.client.Minecraft;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.text.ITextComponent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Objects;

public final class TopTextComponent implements IElement {
    static int elementId;
    private final ITextComponent text;

    TopTextComponent(ITextComponent text) {
        this.text = text.createCopy();
    }

    static TopTextComponent read(ByteBuf data) {
        return new TopTextComponent(Objects.requireNonNull(TextComponents.readFromPacket(new PacketBuffer(data)), "Probe text component"));
    }

    @Override
    public int getID() {
        return elementId;
    }

    @Override
    public void toBytes(ByteBuf data) {
        TextComponents.writeToPacket(new PacketBuffer(data), text);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void render(int x, int y) {
        Minecraft.getMinecraft().fontRenderer.drawString(text.getFormattedText(), x, y, 0xff5555);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getWidth() {
        return Minecraft.getMinecraft().fontRenderer.getStringWidth(text.getFormattedText());
    }

    @Override
    @SideOnly(Side.CLIENT)
    public int getHeight() {
        return Minecraft.getMinecraft().fontRenderer.FONT_HEIGHT;
    }
}
