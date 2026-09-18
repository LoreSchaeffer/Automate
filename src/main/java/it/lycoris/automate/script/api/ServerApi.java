package it.lycoris.automate.script.api;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import it.lycoris.automate.Automate;
import it.lycoris.automate.processor.annotation.ScriptGlobal;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import static it.lycoris.automate.Automate.getServer;

@ScriptGlobal("Server")
public class ServerApi {

    public void broadcast(String message) {
        Automate.broadcastSystemMessage(Component.literal(message));
    }

    public void log(String message) {
        Automate.LOG.info(message);
    }

    public void info(String message) {
        Automate.LOG.info(message);
    }

    public void warn(String message) {
        Automate.LOG.warn(message);
    }

    public void error(String message) {
        Automate.LOG.error(message);
    }

    public CommandResult executeCommand(String command) {
        MinecraftServer server = getServer();
        if (server == null) return CommandResult.SUCCESS;

        try {
            int result = server.getCommands().getDispatcher().execute(command, server.createCommandSourceStack());
            return new CommandResult(result);
        } catch (CommandSyntaxException e) {
            return new CommandResult(0, e.getMessage());
        }
    }

    public ServerPlayer[] getOnlinePlayers() {
        MinecraftServer server = getServer();
        if (server == null) return new ServerPlayer[0];

        return server.getPlayerList().getPlayers().toArray(new ServerPlayer[0]);
    }

    public String[] getOnlinePlayerNames() {
        MinecraftServer server = getServer();
        if (server == null) return new String[0];

        return server.getPlayerList().getPlayers()
                .stream()
                .map(p -> p.getName().getString())
                .toArray(String[]::new);
    }

    public int getPlayerCount() {
        MinecraftServer server = getServer();
        return server != null ? server.getPlayerCount() : 0;
    }



    public record CommandResult(int result, String errorMessage) {
        public static CommandResult SUCCESS = new CommandResult(1);

        public CommandResult(int result) {
            this(result, null);
        }
    }
}
