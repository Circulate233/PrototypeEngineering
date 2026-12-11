package com.circulation.prototype_eng.integration.crafttweaker;

import com.circulation.prototype_eng.api.machine.identity.MachineOwnership;
import com.circulation.prototype_eng.api.machine.persistence.MachineAssembly;
import com.circulation.prototype_eng.integration.crafttweaker.network.ZenNetworkConfiguration;
import com.circulation.prototype_eng.integration.crafttweaker.network.ZenNetworkRequirements;
import com.circulation.prototype_eng.integration.crafttweaker.resource.ZenComputerRecipe;
import com.circulation.prototype_eng.integration.crafttweaker.resource.ZenComputingModifier;
import com.circulation.prototype_eng.integration.crafttweaker.resource.ZenComputingResources;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ZenNetworkMachineBridgeTest {
    @Test
    void allNetworkDeclarationsBuildWithTheAssemblyOwnedOwnershipCodec() {
        for (var role : List.of("NETWORK_CENTER", "COMPUTER", "RESEARCH_STATION", "DATA_CENTER", "DEVICE")) {
            var machine = ZenMachineType.create("network_bridge:" + role.toLowerCase(Locale.ROOT), "title", "network_bridge:shape")
                                        .network(ZenNetworkConfiguration.create("network_bridge:" + role.toLowerCase(Locale.ROOT),
                                            role, 1, ZenComputingResources.create(), ZenComputingModifier.create(),
                                            role.equals("DATA_CENTER") ? 4 : 0, ZenNetworkRequirements.create()));
            var assembly = machine.buildAssembly("v1");
            assertTrue(assembly.type().componentTypes().contains(MachineOwnership.TYPE));
            assertThrows(IllegalArgumentException.class, () -> MachineAssembly.builder(assembly.type(), "v1")
                                                                              .component(MachineOwnership.TYPE, MachineOwnership.CODEC).build());
        }
        assertNotNull(ZenMachineType.networkCenter("network_bridge:built_center", "title", "network_bridge:shape", 1).buildAssembly("v1"));
        assertNotNull(ZenMachineType.computer("network_bridge:built_computer", "title", "network_bridge:shape", 8,
            ZenComputingResources.create(), new ZenComputerRecipe[0]).buildAssembly("v1"));
        assertNotNull(ZenMachineType.researchStation("network_bridge:built_station", "title", "network_bridge:shape", 1,
            ZenComputingResources.create(), 0).buildAssembly("v1"));
        assertNotNull(ZenMachineType.dataCenter("network_bridge:built_database", "title", "network_bridge:shape", 1, 4).buildAssembly("v1"));
    }
}
