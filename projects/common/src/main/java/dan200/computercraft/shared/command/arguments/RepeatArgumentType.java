// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
// SPDX-FileCopyrightText: 2026 Vinícius Pontin
//
// SPDX-License-Identifier: MPL-2.0

package dan200.computercraft.shared.command.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import dan200.computercraft.shared.command.Exceptions;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.arguments.SerializableArgumentTypes;
import net.minecraft.commands.suggestions.SuggestionContext;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Reads one argument multiple times.
 * <p>
 * Note that this must be the last element in an argument chain: in order to improve the quality of error messages,
 * we will always try to consume another argument while there is input remaining.
 *
 * @param child The argument to parse for each value.
 * @param <T>   The type of each value returned.
 */
public record RepeatArgumentType<T>(SerializableArgument<T> child) implements SerializableArgument<List<T>> {
    public static final Type<RepeatArgumentType<?>> TYPE = new Type<>(
        SerializableArgumentTypes.CODEC.fieldOf("child").xmap(RepeatArgumentType::new, RepeatArgumentType::child),
        SerializableArgumentTypes.STREAM_CODEC.map(RepeatArgumentType::new, RepeatArgumentType::child)
    );

    @Override
    public List<T> parse(StringReader reader, ParseContext context) throws CommandSyntaxException {
        List<T> out = new ArrayList<>();
        while (true) {
            reader.skipWhitespace();
            if (!reader.canRead()) break;

            var startParse = reader.getCursor();
            out.add(child.parse(reader, context));

            if (reader.getCursor() == startParse) {
                throw new IllegalStateException(child + " did not consume any input on " + reader.getRemaining());
            }
        }

        if (out.isEmpty()) throw Exceptions.ARGUMENT_EXPECTED.createWithContext(reader);

        return Collections.unmodifiableList(out);
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) throws CommandSyntaxException {
        var reader = new StringReader(builder.getInput());
        reader.setCursor(builder.getStart());
        var previous = reader.getCursor();
        while (reader.canRead()) {
            try {
                child.parse(reader, context.getSource());
            } catch (CommandSyntaxException e) {
                break;
            }

            var cursor = reader.getCursor();
            reader.skipWhitespace();
            if (cursor == reader.getCursor()) break;
            previous = reader.getCursor();
        }

        reader.setCursor(previous);
        return child.listSuggestions(context, builder.createOffset(previous));
    }

    @Override
    public Collection<String> getExamples() {
        return child.getExamples();
    }

    @Override
    @SuppressWarnings("unchecked") // The child codec determines T for each decoded argument.
    public Type<RepeatArgumentType<T>> type() {
        return (Type<RepeatArgumentType<T>>) (Type<?>) TYPE;
    }
}
