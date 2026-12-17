package com.circulation.prototype_eng.api.network.recipe;

import com.circulation.prototype_eng.api.recipe.MachineRecipe;
import com.circulation.prototype_eng.api.recipe.RecipeRegistry;
import com.circulation.prototype_eng.api.recipe.scanning.RecipeCatalog;
import com.circulation.prototype_eng.api.research.ResearchRegistry;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Ordered definition callbacks and immutable exact-object PN bindings, retaining historical work.
 */
@SuppressWarnings("unused")
public final class NetworkRecipeExtensions {
    public static final NetworkRecipeExtensions INSTANCE = new NetworkRecipeExtensions();
    private final ObjectArrayList<Registration> registrations = new ObjectArrayList<>();
    private final Reference2ObjectOpenHashMap<MachineRecipe, Configuration> configured = new Reference2ObjectOpenHashMap<>();
    private long nextSequence;
    private boolean publicationStarted;
    private List<Registration> configuration = List.of();
    @Nullable
    private ResearchRegistry research;
    @Nullable
    private volatile Snapshot frozen;
    @Nullable
    private volatile PublicationBinding publicationBinding;

    public void register(NetworkRecipeExtension extension) {
        register(0, extension);
    }

    /**
     * Ascending priority, then registration order, matches PN's extension order.
     */
    public synchronized void register(int priority, NetworkRecipeExtension extension) {
        if (publicationStarted) throw new IllegalStateException("Network recipe extension registration has ended");
        long sequence = nextSequence;
        nextSequence = Math.incrementExact(nextSequence);
        registrations.add(new Registration(priority, sequence, extension));
    }

    /**
     * Failed initial publication remains unavailable and cannot replay callbacks or register again.
     */
    public void publish(RecipeCatalog catalog, ResearchRegistry research) {
        beginPublication(research);
        var recipes = new ObjectArrayList<>(catalog.recipes());
        recipes.sort(Comparator.comparing(MachineRecipe::id));
        publishInitial(recipes);
    }

    /**
     * Current and declared historical objects must all have accurate PN gates before machine restoration.
     */
    public void publish(RecipeRegistry.Snapshot catalog, ResearchRegistry research) {
        beginPublication(research);
        var identities = new ReferenceOpenHashSet<MachineRecipe>();
        var recipes = new ObjectArrayList<MachineRecipe>();
        var elements = catalog.catalog().recipes();
        for (int index4 = 0; index4 < elements.size(); index4++) {
            var recipe = elements.get(index4);
            if (identities.add(recipe)) recipes.add(recipe);
        }
        var elements5 = catalog.historicalDefinitions();
        for (int index5 = 0; index5 < elements5.size(); index5++) {
            var definition = elements5.get(index5);
            if (identities.add(definition.recipe())) recipes.add(definition.recipe());
        }
        recipes.sort(Comparator.comparing(MachineRecipe::id)
                               .thenComparing(recipe -> Objects.requireNonNullElse(catalog.revision(recipe), "")));
        publishInitial(recipes);
    }

    private void beginPublication(ResearchRegistry research) {
        synchronized (this) {
            if (publicationStarted)
                throw new IllegalStateException("Network recipe extension publication already started");
            publicationStarted = true;
            if (!research.isFrozen()) {
                throw new IllegalStateException("Network recipe extensions need frozen research definitions");
            }
            this.research = research;
            registrations.sort(Comparator.comparingInt(Registration::priority).thenComparingLong(Registration::sequence));
            configuration = registrations;
        }
    }

    private void publishInitial(List<MachineRecipe> recipes) {
        var completed = new Reference2ObjectOpenHashMap<MachineRecipe, NetworkWorkRequirements>(recipes.size());
        for (int index3 = 0; index3 < recipes.size(); index3++) {
            var recipe = recipes.get(index3);
            completed.put(recipe, configure(recipe));
        }
        synchronized (this) {
            frozen = new Snapshot(this, completed);
        }
    }

    public boolean published() {
        return frozen != null;
    }

    public Snapshot snapshot() {
        var current = frozen;
        if (current == null) throw new IllegalStateException("Network recipe extension index is unavailable");
        return current;
    }

    public boolean isCurrent(Snapshot expected) {
        return frozen == expected;
    }

    /**
     * Cached configuration is deliberately invisible here until its prepared union is installed.
     */
    public NetworkWorkRequirements require(MachineRecipe recipe) {
        return snapshot().require(recipe);
    }

    /** Display-only definitions such as computer input recipes may be outside the published catalog. */
    public @Nullable NetworkWorkRequirements find(MachineRecipe recipe) {
        var current = frozen;
        return current == null ? null : current.requirements.get(recipe);
    }

    /**
     * Adopts the table for the same concrete session that owns recipe directory publication.
     */
    public synchronized PublicationBinding bindPublication(RecipeRegistry.Publication publication) {
        publication.requireOwner();
        if (!publication.live() || !canBindPublication()) {
            throw new IllegalStateException("Network recipe publication is already active or closed");
        }
        publicationBinding = new PublicationBinding(this, publication);
        return publicationBinding;
    }

    public synchronized boolean canBindPublication() {
        snapshot();
        var current = publicationBinding;
        return current == null || !current.publication.live();
    }

    /**
     * Callbacks use the original frozen research/resources and execute outside the publication monitor.
     */
    public Prepared prepare(Snapshot expected, Collection<MachineRecipe> declaredRecipes) {
        var binding = publicationBinding;
        if (binding != null) binding.publication.requireOwnerBoundary();
        if (!isCurrent(expected)) throw new IllegalArgumentException("Foreign or stale network recipe snapshot");
        var unique = new ReferenceOpenHashSet<MachineRecipe>(declaredRecipes.size());
        var additions = new ObjectArrayList<MachineRecipe>(declaredRecipes.size());
        for (var recipe : declaredRecipes) {
            if (!expected.requirements.containsKey(recipe) && unique.add(recipe)) additions.add(recipe);
        }
        additions.sort(Comparator.comparing(MachineRecipe::id));
        var next = expected;
        if (!additions.isEmpty()) {
            var union = new Reference2ObjectOpenHashMap<>(expected.requirements);
            for (int index1 = 0; index1 < additions.size(); index1++) {
                var recipe = additions.get(index1);
                union.put(recipe, configure(recipe));
            }
            next = new Snapshot(this, union);
        }
        if (!isCurrent(expected) || publicationBinding != binding || binding != null && !binding.publication.live()) {
            throw new IllegalArgumentException("Network recipe snapshot or publication changed during preparation");
        }
        return new Prepared(this, expected, next, binding);
    }

    @SuppressWarnings("DataFlowIssue")
    private NetworkWorkRequirements configure(MachineRecipe recipe) {
        var roots = recipe.executionRequirements();
        for (int i = 0; i < roots.size(); i++) NetworkRecipeWork.inspect(roots.get(i), research);
        if (configuration.isEmpty()) return NetworkWorkRequirements.EMPTY;
        Configuration state;
        synchronized (this) {
            state = configured.get(recipe);
            if (state != null) {
                if (!state.complete)
                    throw new IllegalStateException("Network recipe configuration is already in progress: " + recipe.id());
                if (state.failure instanceof RuntimeException failure) throw failure;
                if (state.failure instanceof Error failure) throw failure;
                return state.requirements;
            }
            state = new Configuration();
            configured.put(recipe, state);
        }
        var builder = NetworkWorkRequirements.builder();
        try {
            for (int index2 = 0; index2 < configuration.size(); index2++) {
                var registration = configuration.get(index2);
                registration.extension.extend(recipe, builder);
            }
            var requirements = builder.build();
            if (requirements.isEmpty()) requirements = NetworkWorkRequirements.EMPTY;
            requirements.validate(research);
            synchronized (this) {
                state.requirements = requirements;
                state.complete = true;
            }
            return requirements;
        } catch (RuntimeException | Error failure) {
            synchronized (this) {
                state.failure = failure;
                state.complete = true;
            }
            throw failure;
        }
    }

    public synchronized boolean canInstall(Prepared prepared) {
        return publicationBinding == null && matchesPrepared(prepared);
    }

    private boolean matchesPrepared(Prepared prepared) {
        var capturedBinding = publicationBinding;
        return prepared.owner == this && !prepared.consumed && frozen == prepared.expected
            && prepared.publicationBinding == capturedBinding
            && (capturedBinding == null || capturedBinding.publication.live());
    }

    public synchronized void install(Prepared prepared) {
        if (publicationBinding != null)
            throw new IllegalStateException("Adopted network bindings publish only with their recipe directory");
        installPrepared(prepared);
    }

    private void installPrepared(Prepared prepared) {
        if (!matchesPrepared(prepared))
            throw new IllegalStateException("Foreign, stale or consumed network recipe preparation");
        prepared.consumed = true;
        frozen = prepared.next;
    }

    private record Registration(int priority, long sequence, NetworkRecipeExtension extension) {
    }

    private static final class Configuration {
        private boolean complete;
        @Nullable
        private NetworkWorkRequirements requirements;
        @Nullable
        private Throwable failure;
    }

    public static final class Snapshot {
        private final NetworkRecipeExtensions owner;
        private final Reference2ObjectOpenHashMap<MachineRecipe, NetworkWorkRequirements> requirements;

        private Snapshot(NetworkRecipeExtensions owner, Reference2ObjectOpenHashMap<MachineRecipe, NetworkWorkRequirements> requirements) {
            this.owner = owner;
            this.requirements = requirements;
        }

        public NetworkRecipeExtensions owner() {
            return owner;
        }

        public NetworkWorkRequirements require(MachineRecipe recipe) {
            var value = requirements.get(recipe);
            if (value == null)
                throw new IllegalArgumentException("Recipe is outside the published network catalog: " + recipe.id());
            return value;
        }
    }

    public static final class Prepared {
        private final NetworkRecipeExtensions owner;
        private final Snapshot expected;
        private final Snapshot next;
        @Nullable
        private final PublicationBinding publicationBinding;
        private boolean consumed;

        private Prepared(NetworkRecipeExtensions owner, Snapshot expected, Snapshot next, @Nullable PublicationBinding publicationBinding) {
            this.owner = owner;
            this.expected = expected;
            this.next = next;
            this.publicationBinding = publicationBinding;
        }

        public Snapshot expected() {
            return expected;
        }

        public Snapshot next() {
            return next;
        }
    }

    /**
     * Private capability retained by the combined publisher; exact registry ownership stays mandatory.
     */
    public static final class PublicationBinding {
        private final NetworkRecipeExtensions extensions;
        private final RecipeRegistry.Publication publication;

        private PublicationBinding(NetworkRecipeExtensions extensions, RecipeRegistry.Publication publication) {
            this.extensions = extensions;
            this.publication = publication;
        }

        public boolean canInstall(Prepared prepared) {
            synchronized (extensions) {
                return extensions.publicationBinding == this && extensions.matchesPrepared(prepared);
            }
        }

        public void install(Prepared prepared) {
            publication.requireOwnerBoundary();
            synchronized (extensions) {
                if (!canInstall(prepared)) throw new IllegalStateException("Stale network recipe publication");
                extensions.installPrepared(prepared);
            }
        }
    }
}
