package com.circulation.prototype_eng.integration.crafttweaker.top;

import ae2.api.integrations.igtooltip.TooltipBuilder;
import ae2.api.integrations.igtooltip.TooltipContext;
import com.circulation.prototype_eng.api.integration.top.ProbeInfoRegistrationEvent;
import com.circulation.prototype_eng.api.integration.top.ProbeInfoRegistry;
import com.circulation.prototype_eng.api.registration.DefinitionRegistrations;
import crafttweaker.api.data.IData;
import crafttweaker.zenscript.expand.ExpandAnyDict;
import crafttweaker.zenscript.expand.ExpandBool;
import crafttweaker.zenscript.expand.ExpandDataStringDict;
import crafttweaker.zenscript.expand.ExpandInt;
import crafttweaker.zenscript.expand.ExpandString;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.Vec3d;
import org.junit.jupiter.api.Test;
import stanhebben.zenscript.ZenModule;
import stanhebben.zenscript.ZenParsedFile;
import stanhebben.zenscript.ZenTokener;
import stanhebben.zenscript.impl.GenericCompileEnvironment;
import stanhebben.zenscript.impl.GenericErrorLogger;
import stanhebben.zenscript.impl.GenericRegistry;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZenProbeBridgeTest {
    @Test
    void actualScriptRegistersScopedSnapshotAndDrawsNestedLongProgress() throws Exception {
        var output = new ByteArrayOutputStream();
        var environment = new GenericCompileEnvironment();
        var registry = new GenericRegistry(environment, new GenericErrorLogger(new PrintStream(output, true, StandardCharsets.UTF_8)));
        for (var type : List.of(IData.class, ZenProbeInformation.class, ZenProbeCapture.class, ZenProbeContext.class,
            ZenProbeBuilder.class, ZenProbeCollector.class, ZenProbeBody.class, ZenProbeProgressStyle.class,
            ZenProbeLayoutStyle.class, ZenProbeIconStyle.class, ZenProbeItemStyle.class, ZenProbeEntityStyle.class))
            registry.registerNativeClass(type);
        for (var expansion : List.of(ExpandAnyDict.class, ExpandDataStringDict.class, ExpandInt.class, ExpandBool.class, ExpandString.class))
            registry.registerExpansion(expansion);
        var script = """
            import mods.prototype_eng.top.ProbeInformation;
            import mods.prototype_eng.top.ProgressStyle;
            import mods.prototype_eng.top.LayoutStyle;
            import crafttweaker.data.IData;
            ProbeInformation.blockEntity("net.minecraft.tileentity.TileEntity", "replace",
                function(context) { return {stored: 900000000} as IData; },
                function(context, builder) {
                    val group = builder.horizontal(LayoutStyle.create().spacing(2).alignment("center"));
                    group.text("captured");
                    group.progress(context.data.stored.asLong() * 10 + 1, 18000000002 as long,
                        ProgressStyle.create().numberFormat("none").prefix("stored"));
                });
            """;
        var classes = new HashMap<String, byte[]>();
        var global = registry.makeGlobalEnvironment(classes);
        var parsed = new ZenParsedFile("probe.zs", "ProbeBridgeScript", new ZenTokener(new StringReader(script), environment, "probe.zs", false), global);
        ZenModule.compileScripts("probe.zs", List.of(parsed), global, false);
        assertEquals("", output.toString(StandardCharsets.UTF_8));
        ZenModule.classes.clear();
        ZenModule.loadedClasses.clear();
        new ZenModule(classes, getClass().getClassLoader()).getMain().run();
        var probes = new ProbeInfoRegistry();
        DefinitionRegistrations.dispatch(new ProbeInfoRegistrationEvent(probes));
        probes.freeze();
        var tile = new TileEntity() {
        };
        var snapshot = probes.capture(tile, null);
        assertTrue(probes.replacesDefaults(snapshot));
        List<Object> values = new ArrayList<>();
        TooltipBuilder builder = (TooltipBuilder) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{TooltipBuilder.class},
            (proxy, method, args) -> switch (method.getName()) {
                case "horizontal" -> proxy;
                case "text" -> {
                    values.add(args[0]);
                    yield null;
                }
                case "progress" -> {
                    values.add(List.of(args[0], args[1]));
                    yield null;
                }
                default -> throw new AssertionError(method.getName());
            });
        probes.buildTooltip(tile, new TooltipContext(snapshot, Vec3d.ZERO, null), builder);
        assertEquals(List.of("captured", List.of(9000000001L, 18000000002L)), values);
        assertThrows(IllegalStateException.class, () -> ZenProbeInformation.machine("example:late", "append", _ -> null, (_, _) -> {
        }));
    }

    @Test
    void retainedChildBuilderExpiresTogetherWithRoot() {
        var calls = new ArrayList<String>();
        TooltipBuilder value = (TooltipBuilder) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{TooltipBuilder.class},
            (proxy, method, args) -> {
                if (method.getName().equals("vertical")) return proxy;
                if (method.getName().equals("text")) {
                    calls.add((String) args[0]);
                    return null;
                }
                throw new AssertionError(method.getName());
            });
        var root = new ZenProbeBuilder(value);
        var child = root.vertical();
        child.text("inside");
        root.close();
        assertThrows(IllegalStateException.class, () -> child.text("late"));
        assertEquals(List.of("inside"), calls);
    }
}
