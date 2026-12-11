package com.circulation.prototype_eng.integration.crafttweaker;

import ae2.api.config.Actionable;
import com.circulation.prototype_eng.api.component.ComponentType;
import com.circulation.prototype_eng.api.data.DataComponents;
import com.circulation.prototype_eng.api.machine.ControllerInventory;
import com.circulation.prototype_eng.api.machine.MachineInstance;
import com.circulation.prototype_eng.api.machine.lifecycle.MachineLifecycle;
import com.circulation.prototype_eng.integration.crafttweaker.recipe.ZenResource;
import crafttweaker.annotations.ZenRegister;
import crafttweaker.api.minecraft.CraftTweakerMC;
import crafttweaker.api.world.IWorld;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import stanhebben.zenscript.annotations.ZenClass;
import stanhebben.zenscript.annotations.ZenGetter;
import stanhebben.zenscript.annotations.ZenMethod;

import java.util.List;
import java.util.Objects;

/**
 * One reusable script view per attached machine; inventory access requires the server owner.
 */
@ZenRegister
@ZenClass("mods.prototype_eng.ControllerContext")
@SuppressWarnings("unused") // Script methods are resolved through ZenScript annotations.
public final class ZenControllerContext {
    public static final ComponentType<MachineInstance, ZenControllerContext> TYPE = new ComponentType<>(
        new ResourceLocation("prototype_eng", "controller_inventory_context"), ZenControllerContext::new, List.of());
    private final MachineInstance machine;
    @Nullable
    private ZenComponentData data;

    public ZenControllerContext(MachineInstance machine) {
        this.machine = machine;
    }

    @ZenGetter("x")
    public int x() {
        return lifecycle().host().identity().controllerPos().getX();
    }

    @ZenGetter("y")
    public int y() {
        return lifecycle().host().identity().controllerPos().getY();
    }

    @ZenGetter("z")
    public int z() {
        return lifecycle().host().identity().controllerPos().getZ();
    }

    @ZenGetter("dimension")
    public int dimension() {
        return lifecycle().host().identity().dimension();
    }

    @ZenGetter("formed")
    public boolean formed() {
        return lifecycle().formed();
    }

    @ZenGetter("world")
    public IWorld world() {
        return CraftTweakerMC.getIWorld(lifecycle().host().world());
    }

    private MachineLifecycle lifecycle() {
        return Objects.requireNonNull(machine.lifecycle(), "Controller has no world lifecycle");
    }

    @ZenGetter("data")
    public ZenComponentData data() {
        if (data == null) {
            var component = machine.components().get(DataComponents.MACHINE);
            if (component == null) throw new IllegalStateException("Machine data component was not declared");
            data = new ZenComponentData(component);
        }
        return data;
    }

    @ZenGetter("inventorySize")
    public int inventorySize() {
        var inventory = machine.controllerInventory();
        return inventory instanceof ControllerInventory nativeInventory ? nativeInventory.availableSlots() : inventory.size();
    }

    @ZenMethod
    public void forEachInventory(ZenControllerSlotVisitor visitor) {
        int count = inventorySize();
        for (int slot = 0; slot < count; slot++) visitor.visit(slot, inventoryStack(slot));
    }

    @Nullable
    @ZenMethod
    public ZenResource inventoryStack(int slot) {
        var stack = machine.controllerInventory().getStack(slot);
        return stack == null ? null : new ZenResource(stack.what(), stack.amount());
    }

    @Nullable
    @ZenMethod
    public ZenResourceKey inventoryKey(int slot) {
        var key = machine.controllerInventory().getKey(slot);
        return key == null ? null : new ZenResourceKey(key);
    }

    @ZenMethod
    public boolean inventoryEmpty(int slot) {
        return machine.controllerInventory().getStack(slot) == null;
    }

    @ZenMethod
    public long inventoryAmount(int slot) {
        return machine.controllerInventory().getAmount(slot);
    }

    @ZenMethod
    public long inventoryCapacity(ZenResourceKey key) {
        return machine.controllerInventory().getMaxAmount(key.key());
    }

    @ZenMethod
    public long insertInventory(int slot, ZenResource resource, boolean simulate) {
        return machine.controllerInventory().insert(slot, resource.key(), resource.amount(),
            simulate ? Actionable.SIMULATE : Actionable.MODULATE);
    }

    @ZenMethod
    public long extractInventory(int slot, ZenResourceKey key, long amount, boolean simulate) {
        return machine.controllerInventory().extract(slot, key.key(), amount,
            simulate ? Actionable.SIMULATE : Actionable.MODULATE);
    }
}
