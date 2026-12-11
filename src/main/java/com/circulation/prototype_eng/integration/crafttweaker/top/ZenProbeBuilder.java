package com.circulation.prototype_eng.integration.crafttweaker.top;

import ae2.api.integrations.igtooltip.TooltipBuilder;
import com.circulation.prototype_eng.integration.crafttweaker.text.ZenText;
import com.circulation.prototype_eng.integration.top.TopIntegration;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.entity.IEntity;
import crafttweaker.api.item.IItemStack;
import crafttweaker.api.minecraft.CraftTweakerMC;
import net.minecraft.util.ResourceLocation;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.Objects;

@ZenRegister
@ZenClass("mods.prototype_eng.top.Builder")
@SuppressWarnings("unused")
public final class ZenProbeBuilder {
    private final TooltipBuilder value;
    private final Scope scope;

    public ZenProbeBuilder(TooltipBuilder value) {
        this(value, new Scope());
    }

    private ZenProbeBuilder(TooltipBuilder value, Scope scope) {
        this.value = value;
        this.scope = scope;
    }

    private TooltipBuilder current() {
        if (!scope.open) throw new IllegalStateException("Probe builder is only valid during its body callback");
        return value;
    }

    public void close() {
        scope.open = false;
    }

    @ZenMethod
    public String localize(String key) {
        return current().localize(key);
    }

    @ZenMethod
    public void text(String text) {
        current().text(text);
    }

    @ZenMethod
    public void component(ZenText text) {
        TopIntegration.text(current(), Objects.requireNonNull(text).value());
    }

    @ZenMethod
    public ZenProbeBuilder horizontal() {
        return new ZenProbeBuilder(current().horizontal(), scope);
    }

    @ZenMethod
    public ZenProbeBuilder horizontal(ZenProbeLayoutStyle style) {
        return new ZenProbeBuilder(current().horizontal(style.value()), scope);
    }

    @ZenMethod
    public ZenProbeBuilder vertical() {
        return new ZenProbeBuilder(current().vertical(), scope);
    }

    @ZenMethod
    public ZenProbeBuilder vertical(ZenProbeLayoutStyle style) {
        return new ZenProbeBuilder(current().vertical(style.value()), scope);
    }

    @ZenMethod
    public void progress(long current, long maximum) {
        current().progress(current, maximum);
    }

    @ZenMethod
    public void progress(long current, long maximum, ZenProbeProgressStyle style) {
        current().progress(current, maximum, style.value());
    }

    @ZenMethod
    public void item(IItemStack stack) {
        current().item(CraftTweakerMC.getItemStack(stack));
    }

    @ZenMethod
    public void item(IItemStack stack, ZenProbeItemStyle style) {
        current().item(CraftTweakerMC.getItemStack(stack), style.value());
    }

    @ZenMethod
    public void itemLabel(IItemStack stack) {
        current().itemLabel(CraftTweakerMC.getItemStack(stack));
    }

    @ZenMethod
    public void entity(String id) {
        current().entity(id);
    }

    @ZenMethod
    public void entity(String id, ZenProbeEntityStyle style) {
        current().entity(id, style.value());
    }

    @ZenMethod
    public void entity(IEntity entity) {
        current().entity(CraftTweakerMC.getEntity(entity));
    }

    @ZenMethod
    public void entity(IEntity entity, ZenProbeEntityStyle style) {
        current().entity(CraftTweakerMC.getEntity(entity), style.value());
    }

    @ZenMethod
    public void icon(String texture, int u, int v, int width, int height) {
        current().icon(new ResourceLocation(texture), u, v, width, height);
    }

    @ZenMethod
    public void icon(String texture, int u, int v, int width, int height, ZenProbeIconStyle style) {
        current().icon(new ResourceLocation(texture), u, v, width, height, style.value());
    }

    private static final class Scope {
        private boolean open = true;
    }
}
