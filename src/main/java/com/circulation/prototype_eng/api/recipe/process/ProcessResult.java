package com.circulation.prototype_eng.api.recipe.process;

import it.unimi.dsi.fastutil.objects.ObjectLists;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;

import java.util.List;
import java.util.Objects;

/**
 * Expected business results. Argument lists are borrowed immutable values for the result's lifetime;
 * callers must not modify them after construction. Broken contracts are never translated into Blocked.
 */
public sealed interface ProcessResult {
    ProcessResult SUCCESS = Success.INSTANCE;

    static ProcessResult success() {
        return SUCCESS;
    }

    static ProcessResult blocked(ITextComponent message) {
        return new Blocked(message);
    }

    static ProcessResult failure(boolean destructRecipe, ITextComponent message) {
        return destructRecipe ? new Failure(message) : new Blocked(message, true);
    }

    private static ITextComponent text(String reason, List<String> arguments, String json) {
        return json.isEmpty() ? new TextComponentTranslation(reason, arguments.toArray())
            : Objects.requireNonNull(ITextComponent.Serializer.jsonToComponent(json), "Process message");
    }

    default boolean failed() {
        return this instanceof Failure || this instanceof Blocked blocked && blocked.failed();
    }

    default ITextComponent message() {
        return switch (this) {
            case Success ignored -> new TextComponentString("");
            case Blocked blocked -> text(blocked.reason(), blocked.arguments(), blocked.messageJson());
            case Failure failure -> text(failure.reason(), failure.arguments(), failure.messageJson());
        };
    }

    enum Success implements ProcessResult {INSTANCE}

    record Blocked(String reason, List<String> arguments, String messageJson, boolean failed) implements ProcessResult {
        public Blocked {
            Objects.requireNonNull(reason);
            Objects.requireNonNull(arguments);
            Objects.requireNonNull(messageJson);
            if (!messageJson.isEmpty())
                Objects.requireNonNull(ITextComponent.Serializer.jsonToComponent(messageJson), "Message JSON");
        }

        public Blocked(String reason, List<String> arguments, String messageJson) {
            this(reason, arguments, messageJson, false);
        }

        public Blocked(String reason, List<String> arguments) {
            this(reason, arguments, "");
        }

        public Blocked(ITextComponent message) {
            this(message, false);
        }

        public Blocked(ITextComponent message, boolean failed) {
            this("", List.of(), ITextComponent.Serializer.componentToJson(message), failed);
        }


        public Blocked(String reason) {
            this(reason, ObjectLists.emptyList());
        }
    }

    record Failure(String reason, List<String> arguments, String messageJson) implements ProcessResult {
        public Failure {
            Objects.requireNonNull(reason);
            Objects.requireNonNull(arguments);
            Objects.requireNonNull(messageJson);
            if (!messageJson.isEmpty())
                Objects.requireNonNull(ITextComponent.Serializer.jsonToComponent(messageJson), "Message JSON");
        }

        public Failure(String reason, List<String> arguments) {
            this(reason, arguments, "");
        }

        public Failure(ITextComponent message) {
            this("", List.of(), ITextComponent.Serializer.componentToJson(message));
        }


        public Failure(String reason) {
            this(reason, ObjectLists.emptyList());
        }
    }
}
