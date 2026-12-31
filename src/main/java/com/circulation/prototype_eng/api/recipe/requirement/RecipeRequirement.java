package com.circulation.prototype_eng.api.recipe.requirement;

import ae2.api.stacks.AEItemKey;
import ae2.api.stacks.AEKey;
import com.circulation.prototype_eng.api.recipe.requirement.RequirementThreading.Step;
import com.circulation.prototype_eng.api.storage.RecipeOwnerCalls;
import com.circulation.prototype_eng.api.recipe.overlay.RecipeOverlays;
import com.circulation.prototype_eng.api.recipe.process.RecipeProcess;
import com.circulation.prototype_eng.api.recipe.process.RequirementPath;
import com.circulation.prototype_eng.recipe.PreparedRequirement;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class RecipeRequirement<C> {
    private final Map<AEKey, Preview> previews;
    private final ResourceLocation id;
    private final RecipeRequirementType<C> type;
    private final C payload;
    private final RequirementPath rootPath;
    private final RecipeRequirement<C> definition;
    private final RequirementThreading startThreads;
    private final RequirementThreading tickThreads;
    private final RequirementThreading endThreads;

    RecipeRequirement(ResourceLocation id, RecipeRequirementType<C> type, C payload) {
        this(id, type, payload, Map.of());
    }

    private RecipeRequirement(ResourceLocation id, RecipeRequirementType<C> type, C payload, Map<AEKey, Preview> previews) {
        this.previews = previews;
        this.id = id;
        this.type = type;
        this.payload = payload;
        rootPath = new RequirementPath(null, type.id(), id);
        definition = this;
        var system = type.system();
        startThreads = system.threading(payload, RecipeStage.START);
        tickThreads = system.threading(payload, RecipeStage.TICK);
        endThreads = system.threading(payload, RecipeStage.END);
    }

    private RecipeRequirement(RecipeRequirement<C> definition, C payload) {
        this.definition = definition;
        previews = definition.previews;
        startThreads = definition.startThreads;
        tickThreads = definition.tickThreads;
        endThreads = definition.endThreads;
        id = definition.id;
        type = definition.type;
        rootPath = definition.rootPath;
        this.payload = payload;
    }

    public record Preview(@Nullable AEKey icon, List<String> tooltips) {
        public Preview {
            tooltips = List.copyOf(tooltips);
        }
    }

    public Map<AEKey, Preview> previews() {
        return previews;
    }

    public RecipeRequirement<C> withPreview(AEKey actual, AEKey icon) {
        var old = previews.get(actual);
        return preview(actual, new Preview(Objects.requireNonNull(icon), old == null ? List.of() : old.tooltips()));
    }

    public RecipeRequirement<C> withPreviewNBT(AEItemKey actual, NBTTagCompound nbt) {
        var stack = actual.toStack(1);
        stack.setTagCompound(nbt.copy());
        return withPreview(actual, AEItemKey.of(stack));
    }

    public RecipeRequirement<C> withTooltip(AEKey actual, String... lines) {
        var old = previews.get(actual);
        return preview(actual, new Preview(old == null ? null : old.icon(), List.of(lines)));
    }

    private RecipeRequirement<C> preview(AEKey actual, Preview preview) {
        if (previews.isEmpty()) return new RecipeRequirement<>(id, type, payload, Map.of(actual, preview));
        var updated = new HashMap<>(previews);
        updated.put(actual, preview);
        return new RecipeRequirement<>(id, type, payload, Map.copyOf(updated));
    }

    public RecipeRequirement<C> withPreviewsFrom(RecipeRequirement<?> source) {
        if (source.previews.isEmpty()) return this;
        if (previews.isEmpty()) return new RecipeRequirement<>(id, type, payload, source.previews);
        var updated = new HashMap<>(previews);
        updated.putAll(source.previews);
        return new RecipeRequirement<>(id, type, payload, Map.copyOf(updated));
    }

    public RecipeRequirement<C> redeclare(C replacement) {
        return new RecipeRequirement<>(id, type, replacement, previews);
    }

    public RequirementThreading threading(RecipeStage stage) {
        return switch (stage) {
            case START -> startThreads;
            case TICK -> tickThreads;
            case END -> endThreads;
        };
    }

    public boolean requiresOwner(Step step) {
        return startThreads.requiresOwner(step) || tickThreads.requiresOwner(step) || endThreads.requiresOwner(step);
    }

    private @Nullable RequirementPreparation capture(RecipeProcess process, RecipeStage stage) {
        var policy = threading(stage);
        return policy.requiresOwner(Step.PREPARE) && RecipeOwnerCalls.onWorker()
            ? RecipeOwnerCalls.call(() -> prepare(process, stage, policy)) : prepare(process, stage, policy);
    }

    private @Nullable RequirementPreparation prepare(RecipeProcess process, RecipeStage stage, RequirementThreading policy) {
        var binding = type.system().prepare(process, this, stage);
        if (binding == null || policy == RequirementThreading.ASYNC) return binding;
        return new RequirementPreparation() {
            private final @Nullable RecipePureComputation computation = captureComputation();

            private @Nullable RecipePureComputation captureComputation() {
                var kernel = binding.computation();
                return kernel != null && policy.requiresOwner(Step.COMPUTE) ? new RecipePureComputation.OnOwner(kernel) : kernel;
            }

            @Override
            public @Nullable RecipePureComputation computation() {
                return computation;
            }

            @Override
            public RequirementTransaction acquire() {
                return policy.requiresOwner(Step.ACQUIRE) ? RecipeOwnerCalls.call(binding::acquire) : binding.acquire();
            }

            @Override
            public boolean ownerWorkMetered() {
                return binding.ownerWorkMetered();
            }

            @Override
            public boolean captureOnlyPreparation() {
                return binding.captureOnlyPreparation();
            }

            @Override
            public void retainPureFacts() {
                if (policy.requiresOwner(Step.PREPARE)) RecipeOwnerCalls.run(binding::retainPureFacts);
                else binding.retainPureFacts();
            }

            @Override
            public void withdrawPureFacts(RecipePureComputation expected) {
                var original = unwrap(expected);
                if (policy.requiresOwner(Step.PREPARE)) RecipeOwnerCalls.run(() -> binding.withdrawPureFacts(original));
                else binding.withdrawPureFacts(original);
            }
        };
    }

    private static RecipePureComputation unwrap(RecipePureComputation computation) {
        return computation instanceof RecipePureComputation.OnOwner(var original) ? original : computation;
    }

    private static RequirementPreparation ownerFacts(RecipeProcess process, RecipeStage stage, RequirementPreparation prepared) {
        return new RequirementPreparation() {
            @Override
            public boolean ownerWorkMetered() {
                return prepared.ownerWorkMetered();
            }

            @Override
            public boolean captureOnlyPreparation() {
                return prepared.captureOnlyPreparation();
            }

            @Override
            public @Nullable RecipePureComputation computation() {
                return prepared.computation();
            }

            @Override
            public RequirementTransaction acquire() {
                return prepared.acquire();
            }

            @Override
            public void retainPureFacts() {
                prepared.retainPureFacts();
            }

            @Override
            public void withdrawPureFacts(RecipePureComputation expected) {
                process.withdrawPureFacts(stage, unwrap(expected));
                prepared.withdrawPureFacts(expected);
            }
        };
    }

    public ResourceLocation id() {
        return id;
    }

    public RecipeRequirementType<C> type() {
        return type;
    }

    public C payload() {
        return payload;
    }

    /**
     * Canonical immutable definition retained by effective views returned to requirement callbacks.
     */
    public RecipeRequirement<C> definition() {
        return definition;
    }

    /**
     * An immutable effective view retaining identity and the original definition, without editing either.
     */
    public RecipeRequirement<C> withPayload(C replacement) {
        return payload == replacement ? this : new RecipeRequirement<>(definition, replacement);
    }

    /**
     * Root paths are shared by all processes; nested wrappers add only their own ancestry.
     */
    public RequirementPath path(@Nullable RequirementPath parent) {
        return parent == null ? rootPath : new RequirementPath(parent, type.id(), id);
    }

    /**
     * Structural declaration lets alternative owners establish isolation before any child effects.
     */
    public boolean usesContinuations() {
        if (type.system().continuedAcquisition(payload)) {
            return true;
        }

        var elements = type.system().children(payload);
        for (int index = 0; index < elements.size(); index++) {
            var child = elements.get(index);
            if (child.usesContinuations()) {
                return true;
            }
        }

        return false;
    }

    private RequirementTransaction invoke(RecipeProcess process, RecipeStage stage) {
        return threading(stage).requiresOwner(Step.ACQUIRE)
            ? RecipeOwnerCalls.call(() -> invokeStage(process, stage)) : invokeStage(process, stage);
    }

    private RequirementTransaction invokeStage(RecipeProcess process, RecipeStage stage) {
        return switch (stage) {
            case START -> type.system().start(process, this);
            case TICK -> type.system().tick(process, this);
            case END -> type.system().end(process, this);
        };
    }

    public RequirementTransaction acquire(RecipeProcess process, RecipeStage stage) {
        return process.acquireRequirement(this, stage, () -> {
            var overlays = process.components().get(RecipeOverlays.TYPE);
            var effective = overlays == null ? this : overlays.resolve(this, process.requirementPath());
            if (process.usesPurePreparation()) {
                var prepared = effective.capture(process, stage);
                if (prepared != null) {
                    return new PreparedRequirement(ownerFacts(process, stage, prepared));
                }
            }
            return process.usesPurePreparation()
                ? new PreparedRequirement(() -> process.withSynchronousRequirements(() -> effective.invoke(process, stage)))
                : effective.invoke(process, stage);
        });
    }

    /**
     * Captures one nested child's effective definition at its actual candidate arrival. The binding
     * retains owner scope; its kernel alone may leave the owner. Opaque callbacks remain synchronous,
     * including any nested child calls they perform. This method neither reserves nor acquires effects.
     */
    public RequirementPreparation prepareBinding(RecipeProcess process, RecipeStage stage) {
        var path = path(process.requirementPath());
        return process.withPreparationContext(path, () -> {
            var overlays = process.components().get(RecipeOverlays.TYPE);
            var effective = overlays == null ? this : overlays.resolve(this, path);
            var prepared = effective.capture(process, stage);
            return new RequirementPreparation() {
                @Override
                public boolean ownerWorkMetered() {
                    return prepared != null && prepared.ownerWorkMetered();
                }

                @Override
                public boolean captureOnlyPreparation() {
                    return prepared != null && prepared.captureOnlyPreparation();
                }

                @Override
                public @Nullable RecipePureComputation computation() {
                    return prepared == null ? null : prepared.computation();
                }

                @Override
                public void retainPureFacts() {
                    if (prepared != null) {
                        process.withPreparationContext(path, () -> {
                            prepared.retainPureFacts();
                            return null;
                        });
                    }
                }

                @Override
                public void withdrawPureFacts(RecipePureComputation expected) {
                    if (prepared != null) {
                        process.withPreparationContext(path, () -> {
                            process.withdrawPureFacts(stage, unwrap(expected));
                            prepared.withdrawPureFacts(expected);
                            return null;
                        });
                    }
                }

                @Override
                public RequirementTransaction acquire() {
                    return process.acquireRequirement(RecipeRequirement.this, stage,
                        () -> prepared == null ? process.withSynchronousRequirements(() -> effective.invoke(process, stage)) : prepared.acquire());
                }
            };
        });
    }

    /**
     * Terminal cleanup preserves the same effective definition and nested path as normal callbacks.
     */
    public void cancel(RecipeProcess process) {
        process.cancelRequirement(this, () -> {
            var overlays = process.components().get(RecipeOverlays.TYPE);
            var effective = overlays == null ? this : overlays.resolve(this, process.requirementPath());
            if (requiresOwner(Step.CANCEL)) RecipeOwnerCalls.run(() -> type.system().cancel(process, effective));
            else type.system().cancel(process, effective);
        });
    }
}
