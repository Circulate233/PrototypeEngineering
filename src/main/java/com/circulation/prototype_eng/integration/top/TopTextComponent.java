package com.circulation.prototype_eng.integration.top;

import io.netty.buffer.ByteBuf;
import mcjty.theoneprobe.api.IElement;
import net.minecraft.client.Minecraft;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.text.ITextComponent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.io.IOException;
import java.util.Objects;

public final class TopTextComponent implements IElement {
    static int elementId;
    private final ITextComponent text;

    TopTextComponent(ITextComponent text) {
        this.text = text.createCopy();
    }

    static TopTextComponent read(ByteBuf data) {
        try {
            return new TopTextComponent(Objects.requireNonNull(new PacketBuffer(data).readTextComponent()));
        } catch (IOException failure) {
            throw new IllegalArgumentException("Invalid probe text component", failure);
        }
    }

    @Override
    public int getID() {
        return elementId;
    }
    @Override
    public void toBytes(ByteBuf data) {
        new PacketBuffer(data).writeTextComponent(text);
    }
    @Override @SideOnly(Side.CLIENT)
    public void render(int x, int y) {
        Minecraft.getMinecraft().fontRenderer.drawString(text.getFormattedText(), x, y, 0xff5555);
    }
    @Override @SideOnly(Side.CLIENT)
    public int getWidth() {
        return Minecraft.getMinecraft().fontRenderer.getStringWidth(text.getFormattedText());
    }
    @Override @SideOnly(Side.CLIENT)
    public int getHeight() {
        return Minecraft.getMinecraft().fontRenderer.FONT_HEIGHT;
    }
}
