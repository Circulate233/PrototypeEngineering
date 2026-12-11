package com.circulation.prototype_eng.api.registration;

import com.circulation.prototype_eng.api.integration.top.ProbeInfoRegistrationEvent;
import com.circulation.prototype_eng.api.machine.MachineRuntimeRegistrationEvent;
import com.circulation.prototype_eng.api.machine.MachineTypeRegistrationEvent;
import com.circulation.prototype_eng.api.network.resource.NetworkComputerComponentRegistrationEvent;
import com.circulation.prototype_eng.api.recipe.RecipeDeclarationRegistrationEvent;
import com.circulation.prototype_eng.api.recipe.RecipeRegistrationEvent;
import com.circulation.prototype_eng.api.research.ResearchRegistrationEvent;
import com.circulation.prototype_eng.api.research.ResearchServerConfigurationEvent;
import com.circulation.prototype_eng.api.research.download.ResearchItemDownloadRegistrationEvent;
import com.circulation.prototype_eng.api.structure.json.StructurePredicateRegistrationEvent;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.function.Consumer;

/**
 * Deferred declarations share the existing synchronous Java registration events and their validation.
 * Each phase closes before delivering callbacks. Startup definitions cannot be replayed as a reload.
 * List arguments and results, including nested lists, must support constant-time indexed access.
 */
public final class DefinitionRegistrations {
    private static final Phase<MachineTypeRegistrationEvent> MACHINES = new Phase<>("machine types (#loader preinit)");
    private static final Phase<RecipeRegistrationEvent> RECIPES = new Phase<>("recipes");
    private static final Phase<RecipeDeclarationRegistrationEvent> DECLARATIONS = new Phase<>("recipe declaration manifest");
    private static final Phase<MachineRuntimeRegistrationEvent> RUNTIME = new Phase<>("machine runtime");
    private static final Phase<NetworkComputerComponentRegistrationEvent> COMPUTER_COMPONENTS = new Phase<>("computer components");
    private static final Phase<ResearchServerConfigurationEvent> RESEARCH_SERVER = new Phase<>("research server configuration");
    private static final Phase<ResearchRegistrationEvent> RESEARCH = new Phase<>("research definitions");
    private static final Phase<ResearchItemDownloadRegistrationEvent> DOWNLOADS = new Phase<>("research item downloads");
    private static final Phase<StructurePredicateRegistrationEvent> STRUCTURE_PREDICATES = new Phase<>("structure predicates");

    private static final Phase<ProbeInfoRegistrationEvent> PROBES = new Phase<>("probe information");

    private DefinitionRegistrations() {
    }

    public static void probes(Consumer<ProbeInfoRegistrationEvent> declaration) {
        PROBES.add(declaration);
    }

    public static void dispatch(ProbeInfoRegistrationEvent event) {
        PROBES.deliver(event);
    }

    public static void machines(Consumer<MachineTypeRegistrationEvent> declaration) {
        MACHINES.add(declaration);
    }

    public static void recipes(Consumer<RecipeRegistrationEvent> declaration) {
        RECIPES.add(declaration);
    }

    public static void runtime(Consumer<MachineRuntimeRegistrationEvent> declaration) {
        RUNTIME.add(declaration);
    }

    public static void declarations(Consumer<RecipeDeclarationRegistrationEvent> declaration) {
        DECLARATIONS.add(declaration);
    }

    public static void dispatch(MachineTypeRegistrationEvent event) {
        MACHINES.deliver(event);
    }

    public static void dispatch(RecipeRegistrationEvent event) {
        RECIPES.deliver(event);
    }

    public static void dispatch(MachineRuntimeRegistrationEvent event) {
        RUNTIME.deliver(event);
    }

    public static void dispatch(RecipeDeclarationRegistrationEvent event) {
        DECLARATIONS.deliver(event);
    }

    public static void computerComponents(Consumer<NetworkComputerComponentRegistrationEvent> declaration) {
        COMPUTER_COMPONENTS.add(declaration);
    }

    public static void research(Consumer<ResearchRegistrationEvent> declaration) {
        RESEARCH.add(declaration);
    }

    public static void downloads(Consumer<ResearchItemDownloadRegistrationEvent> declaration) {
        DOWNLOADS.add(declaration);
    }

    public static void structurePredicates(Consumer<StructurePredicateRegistrationEvent> declaration) {
        STRUCTURE_PREDICATES.add(declaration);
    }

    public static void dispatch(NetworkComputerComponentRegistrationEvent event) {
        COMPUTER_COMPONENTS.deliver(event);
    }

    public static void dispatch(ResearchRegistrationEvent event) {
        RESEARCH.deliver(event);
    }

    public static void dispatch(ResearchItemDownloadRegistrationEvent event) {
        DOWNLOADS.deliver(event);
    }

    public static void dispatch(StructurePredicateRegistrationEvent event) {
        STRUCTURE_PREDICATES.deliver(event);
    }

    public static void researchServer(Consumer<ResearchServerConfigurationEvent> declaration) {
        RESEARCH_SERVER.add(declaration);
    }

    public static void dispatch(ResearchServerConfigurationEvent event) {
        RESEARCH_SERVER.deliver(event);
    }

    static final class Phase<E> {
        private final String name;
        private ObjectArrayList<Consumer<E>> declarations = new ObjectArrayList<>();
        private boolean sealed;

        Phase(String name) {
            this.name = name;
        }

        synchronized void add(Consumer<E> declaration) {
            if (sealed) throw new IllegalStateException("Definition registration is closed for " + name);
            declarations.add(declaration);
        }

        void deliver(E event) {
            ObjectArrayList<Consumer<E>> callbacks;
            synchronized (this) {
                if (sealed)
                    throw new IllegalStateException("Definition registration was already delivered for " + name);
                sealed = true;
                callbacks = declarations;
                declarations = null;
            }
            for (int index = 0; index < callbacks.size(); index++) {
                var callback = callbacks.get(index);
                callback.accept(event);
            }
        }
    }
}
