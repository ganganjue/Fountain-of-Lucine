package com.ganhaoton.lucine.command;

import com.ganhaoton.lucine.Lucine;
import com.ganhaoton.lucine.data.DataManager;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.commands.synchronization.ArgumentTypeInfos;
import net.minecraft.commands.synchronization.SingletonArgumentInfo;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** 可含冒号的 ID 参数（如 example:lucine_list）。必须注册 ArgumentTypeInfo，否则命令树同步会崩。 */
public final class IdArgument implements ArgumentType<String> {
    private static final List<String> EXAMPLES = List.of("example:lucine_list", "lucine_list", "ns:path");

    private static final DeferredRegister<ArgumentTypeInfo<?, ?>> TYPES =
            DeferredRegister.create(Registries.COMMAND_ARGUMENT_TYPE, Lucine.MODID);

    @SuppressWarnings("rawtypes")
    private static final DeferredHolder<ArgumentTypeInfo<?, ?>, SingletonArgumentInfo<IdArgument>> INFO =
            TYPES.register("id", () -> ArgumentTypeInfos.registerByClass(
                    IdArgument.class, SingletonArgumentInfo.contextFree(IdArgument::new)));

    public static void register(IEventBus modEventBus) {
        TYPES.register(modEventBus);
    }

    public static IdArgument id() {
        return new IdArgument();
    }

    public static String getId(CommandContext<?> context, String name) {
        return context.getArgument(name, String.class);
    }

    @Override
    public String parse(StringReader reader) throws CommandSyntaxException {
        if (reader.canRead() && (reader.peek() == '"' || reader.peek() == '\'')) {
            return reader.readQuotedString();
        }
        int start = reader.getCursor();
        while (reader.canRead() && reader.peek() != ' ') reader.skip();
        String value = reader.getString().substring(start, reader.getCursor());
        if (value.isEmpty()) {
            throw CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownArgument().createWithContext(reader);
        }
        return value;
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
        return SharedSuggestionProvider.suggest(
                new ArrayList<>(DataManager.INSTANCE.chatLists().keySet()), builder);
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }
}
