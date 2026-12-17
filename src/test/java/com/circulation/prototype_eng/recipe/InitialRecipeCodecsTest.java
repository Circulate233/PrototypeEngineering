package com.circulation.prototype_eng.recipe;

import com.circulation.prototype_eng.api.machine.workslot.MachineWorkSlotsNbt;
import com.circulation.prototype_eng.api.recipe.DefaultRecipePool;
import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeRegistry;
import com.circulation.prototype_eng.api.recipe.persistence.RecipeProcessCodecs;
import com.circulation.prototype_eng.api.recipe.persistence.RecipeProcessNbt;
import net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InitialRecipeCodecsTest {
    private static RecipeProcessNbt codec(String id, String revision) {
        return RecipeProcessNbt.builder(new MachineRecipe(new ResourceLocation("initial_codecs", id), 10, List.of()), revision).build();
    }

    @Test
    void lateWorkSlotBindingKeepsTheSourceResolverWhileMergingIndependentDeclarations() {
        var source = new RecipeRegistry();
        var work = MachineWorkSlotsNbt.following("layout", source);
        var first = codec("first", "v1");
        var second = codec("second", "v2");
        var canonical = new RecipeProcessCodecs(List.of(first));
        source.registerProcessCodecs(canonical);
        source.registerProcessCodecs(new RecipeProcessCodecs(List.of(second)));
        assertSame(canonical, work.processCodecs());
        assertSame(first, work.processCodecs().snapshot().require(first.recipe()));
        assertSame(second, work.processCodecs().snapshot().require(second.recipe()));
        source.registerProcessCodecs(canonical);
        assertEquals(2, canonical.snapshot().codecs().size());
    }

    @Test
    void conflictingScopeCannotAlterTheSourceAndFrozenSourceRejectsMoreBindings() {
        var source = new RecipeRegistry();
        var first = codec("same", "v1");
        var canonical = new RecipeProcessCodecs(List.of(first));
        source.registerProcessCodecs(canonical);
        var before = canonical.snapshot();
        assertThrows(IllegalArgumentException.class,
            () -> source.registerProcessCodecs(new RecipeProcessCodecs(List.of(codec("same", "v1")))));
        assertSame(before, canonical.snapshot());
        source.register(new DefaultRecipePool(
            new ResourceLocation("initial_codecs", "pool"), "pool", List.of(first.recipe())));
        source.declareRevision(first.recipe(), "v1");
        source.freeze();
        assertThrows(IllegalStateException.class, () -> source.registerProcessCodecs(new RecipeProcessCodecs(List.of())));
    }
    @Test
    void batchedRegistrationRetainsPublishedSnapshotsAndImmediateReads() {
        var registry = new RecipeRegistry();
        var first = codec("first", "1");
        var second = codec("second", "1");
        var third = codec("third", "1");
        var canonical = new RecipeProcessCodecs(List.of(first));
        var original = canonical.snapshot();
        registry.batchProcessCodecs(() -> {
            registry.registerProcessCodecs(canonical);
            registry.registerProcessCodecs(new RecipeProcessCodecs(List.of(second)));
            var halfway = canonical.snapshot();
            assertSame(second, halfway.require(second.recipe()));
            assertEquals(1, original.codecs().size());
            registry.registerProcessCodecs(new RecipeProcessCodecs(List.of(third)));
            assertEquals(2, halfway.codecs().size());
            org.junit.jupiter.api.Assertions.assertNull(halfway.get(third.recipe()));
        });
        assertEquals(List.of(first, second, third), canonical.snapshot().codecs());
        assertSame(canonical, registry.processCodecs());
    }

    @Test
    void conflictingBatchAdditionDoesNotPublishAnyOfItsEntries() {
        var registry = new RecipeRegistry();
        var first = codec("first", "1");
        var accepted = codec("accepted", "1");
        var rejected = codec("rejected", "1");
        registry.registerProcessCodecs(new RecipeProcessCodecs(List.of(first)));
        var original = registry.processCodecs().snapshot();
        registry.batchProcessCodecs(() -> {
            registry.registerProcessCodecs(new RecipeProcessCodecs(List.of(accepted)));
            assertThrows(IllegalArgumentException.class, () -> registry.registerProcessCodecs(
                new RecipeProcessCodecs(List.of(rejected, codec("first", "1")))));
            org.junit.jupiter.api.Assertions.assertNull(registry.processCodecs().snapshot().get(rejected.recipe()));
        });
        assertEquals(List.of(first, accepted), registry.processCodecs().snapshot().codecs());
        assertEquals(List.of(first), original.codecs());
        registry.batchProcessCodecs(() -> registry.registerProcessCodecs(new RecipeProcessCodecs(List.of(rejected))));
        assertSame(rejected, registry.processCodecs().snapshot().require(rejected.recipe()));
    }

}
