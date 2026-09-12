package it.lycoris.automate.commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import it.lycoris.automate.script.ScriptManager;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.Permissions;

public class AScriptCommand {
    private static final DynamicCommandExceptionType ERROR_SCRIPT_NOT_LOADED = new DynamicCommandExceptionType(id -> Component.translatable("commands.ascript.notLoaded", id));
    private static final DynamicCommandExceptionType ERROR_SCRIPT_LOAD_FAILED = new DynamicCommandExceptionType(id -> Component.translatable("commands.ascript.load.single.failed", id));
    private static final DynamicCommandExceptionType ERROR_SCRIPT_RELOAD_FAILED = new DynamicCommandExceptionType(id -> Component.translatable("commands.ascript.reload.single.failed", id));

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_AVAILABLE = (_, builder) ->
            SharedSuggestionProvider.suggest(ScriptManager.getAvailableScripts(), builder);

    private static final SuggestionProvider<CommandSourceStack> SUGGEST_LOADED = (_, builder) ->
            SharedSuggestionProvider.suggest(ScriptManager.getLoadedScripts(), builder);

    public static void register(final CommandDispatcher<CommandSourceStack> dispatcher, final CommandBuildContext context) {
        dispatcher.register(
                Commands.literal("ascript")
                        .requires(src -> src.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))

                        .then(Commands.literal("load")
                                .executes(AScriptCommand::loadAll)
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .suggests(SUGGEST_AVAILABLE)
                                        .executes(AScriptCommand::loadSingle)
                                )
                        )

                        .then(Commands.literal("unload")
                                .executes(AScriptCommand::unloadAll)
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .suggests(SUGGEST_LOADED)
                                        .executes(AScriptCommand::unloadSingle)
                                )
                        )

                        .then(Commands.literal("reload")
                                .executes(AScriptCommand::reloadAll)
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .suggests(SUGGEST_AVAILABLE)
                                        .executes(AScriptCommand::reloadSingle)
                                )
                        )
        );
    }

    private static int loadAll(CommandContext<CommandSourceStack> ctx) {
        int count = ScriptManager.loadAll();
        ctx.getSource().sendSuccess(() -> Component.translatable("commands.ascript.load.all.success", count), true);
        return 1;
    }

    private static int loadSingle(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String name = StringArgumentType.getString(ctx, "name");

        if (ScriptManager.loadScript(name)) ctx.getSource().sendSuccess(() -> Component.translatable("commands.ascript.load.single.success", name), true);
        else throw ERROR_SCRIPT_LOAD_FAILED.create(name);

        return 1;
    }

    private static int unloadAll(CommandContext<CommandSourceStack> ctx) {
        int count = ScriptManager.unloadAll();
        ctx.getSource().sendSuccess(() -> Component.translatable("commands.ascript.unload.all.success", count), true);
        return 1;
    }

    private static int unloadSingle(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String name = StringArgumentType.getString(ctx, "name");

        if (ScriptManager.unloadScript(name)) ctx.getSource().sendSuccess(() -> Component.translatable("commands.ascript.unload.single.success", name), true);
        else throw ERROR_SCRIPT_NOT_LOADED.create(name);

        return 1;
    }

    private static int reloadAll(CommandContext<CommandSourceStack> ctx) {
        ScriptManager.unloadAll();
        int count = ScriptManager.loadAll();
        ctx.getSource().sendSuccess(() -> Component.translatable("commands.ascript.reload.all.success", count), true);
        return 1;
    }

    private static int reloadSingle(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        String name = StringArgumentType.getString(ctx, "name");

        ScriptManager.unloadScript(name);

        if (ScriptManager.loadScript(name)) ctx.getSource().sendSuccess(() -> Component.translatable("commands.ascript.reload.single.success", name), true);
        else throw ERROR_SCRIPT_RELOAD_FAILED.create(name);

        return 1;
    }
}
