package com.circulation.prototype_eng.recipe;

import com.circulation.prototype_eng.api.client.jei.ClientRecipeDeclarations;
import com.circulation.prototype_eng.api.client.jei.RecipeJeiDisplays;
import com.circulation.prototype_eng.api.recipe.DefaultRecipePool;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeDeclarationKey;
import com.circulation.prototype_eng.api.recipe.RecipeDeclarations;
import com.circulation.prototype_eng.api.recipe.RecipeRegistry;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirementSystem;
import com.circulation.prototype_eng.api.recipe.requirement.RecipeRequirementType;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecipeDeclarationsTest {
    private static ResourceLocation id(String name) {
        return new ResourceLocation("remote_definition", name);
    }

    private static RecipeDeclarationKey key(String revision) {
        return new RecipeDeclarationKey(id("declarations"), revision);
    }

    private static RecipeRegistry.Snapshot snapshot() {
        var first = new MachineRecipe(id("z_first"), 2, List.of());
        var second = new MachineRecipe(id("a_second"), 3, List.of());
        var registry = new RecipeRegistry();
        registry.register(new DefaultRecipePool(new ResourceLocation("alpha.beta", "b_pool"), "pool.b", List.of(second)));
        registry.register(new DefaultRecipePool(new ResourceLocation("alpha", "a_pool"), "pool.a", List.of(first, second)));
        registry.declareRevision(first, "v1");
        registry.declareRevision(second, "v1");
        registry.freeze();
        return registry.snapshot();
    }

    private static RecipeJeiDisplays displays() {
        var displays = new RecipeJeiDisplays();
        displays.freeze();
        return displays;
    }

    @Test
    void commonDeclarationsRequireExplicitVersionsAndCannotRebindEquivalentLookingObjects() {
        var declarations = new RecipeDeclarations();
        var registered = snapshot();
        declarations.register(key("v1"), registered);
        declarations.register(key("v1"), registered);
        assertSame(registered, declarations.get(key("v1")));
        assertThrows(IllegalArgumentException.class, () -> declarations.register(key("v1"), snapshot()));
        assertThrows(IllegalArgumentException.class, () -> declarations.register(key("alias"), registered));
        var staticRegistry = new RecipeRegistry();
        staticRegistry.register(new DefaultRecipePool(id("static_pool"), "pool", List.of(new MachineRecipe(id("unversioned"), 1, List.of()))));
        staticRegistry.freeze();
        assertThrows(IllegalArgumentException.class, () -> declarations.register(key("static"), staticRegistry.snapshot()));
        assertEquals(1, staticRegistry.catalog().recipes().size());
    }

    @Test
    void localProviderCopyStaysSealedAndCannotRebindOrRegisterBeforeFreeze() {
        var declarations = new ClientRecipeDeclarations();
        var snapshot = snapshot();
        var source = displays();
        declarations.register(key("v1"), snapshot, source);
        declarations.register(key("v1"), snapshot, source);
        var bound = Objects.requireNonNull(declarations.get(key("v1")));
        assertNotSame(source, bound.displays());
        source.beginRegistration();
        assertThrows(IllegalStateException.class, () -> declarations.register(key("v1"), snapshot, source));
        var customType = new RecipeRequirementType<>(id("custom_display"), new RecipeRequirementSystem<>() {
        });
        source.register(customType, (_, _, _) -> {
        });
        source.freeze();
        assertThrows(IllegalArgumentException.class, () -> declarations.register(key("v1"), snapshot, source));
        assertThrows(IllegalStateException.class, bound.displays()::beginRegistration);
        assertThrows(IllegalArgumentException.class, () -> declarations.register(key("v1"), snapshot(), source));
        assertThrows(IllegalStateException.class, () -> declarations.register(key("unfinished"), snapshot, new RecipeJeiDisplays()));
        assertNull(declarations.get(key("unfinished")));
    }

    @Test
    void failingDeclarationListenersDoNotPreventLaterCommittedDeclarationConsumers() {
        var failure = new IllegalStateException("first consumer");
        var laterFailure = new IllegalArgumentException("second consumer");
        var common = new RecipeDeclarations();
        var called = new boolean[1];
        common.onRegistered((_, _) -> {
            throw failure;
        });
        common.onRegistered((_, _) -> {
            called[0] = true;
            throw laterFailure;
        });
        var snapshot = snapshot();
        assertSame(failure, assertThrows(IllegalStateException.class, () -> common.register(key("v1"), snapshot)));
        assertTrue(called[0]);
        assertEquals(List.of(laterFailure), Arrays.asList(failure.getSuppressed()));
        assertSame(snapshot, common.get(key("v1")));

        var client = new ClientRecipeDeclarations();
        var clientCalled = new boolean[1];
        client.onRegistered(() -> {
            throw failure;
        });
        client.onRegistered(() -> clientCalled[0] = true);
        assertSame(failure, assertThrows(IllegalStateException.class, () -> client.register(key("v1"), snapshot, displays())));
        assertTrue(clientCalled[0]);
        assertSame(snapshot, Objects.requireNonNull(client.get(key("v1"))).snapshot());
    }
}
