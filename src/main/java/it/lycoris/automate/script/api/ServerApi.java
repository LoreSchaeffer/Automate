package it.lycoris.automate.script.api;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import it.lycoris.automate.Automate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.WorldData;

import java.util.ArrayList;
import java.util.List;

/**
 * API for interacting with the Minecraft server, levels, game rules, and players.
 * Provides access to server-side information, broadcasting, and command execution.
 */
public class ServerApi {
    private final MinecraftServer server;
    private final GameRulesUtils gameRulesUtils;

    public ServerApi() {
        this.server = Automate.getServer();
        if (server == null) throw new IllegalStateException("Server is not available");
        this.gameRulesUtils = new GameRulesUtils(server.getGameRules());
    }

    /**
     * Broadcasts a message to all players on the server.
     *
     * @param message The message to broadcast.
     */
    public void broadcast(String message) {
        Automate.broadcastSystemMessage(Component.literal(message));
    }

    /**
     * Logs an info message to the server console.
     *
     * @param message The message to log.
     */
    public void log(String message) {
        Automate.LOG.info(message);
    }

    /**
     * Logs an info message to the server console.
     *
     * @param message The message to log.
     */
    public void info(String message) {
        Automate.LOG.info(message);
    }

    /**
     * Logs a warning message to the server console.
     *
     * @param message The message to log.
     */
    public void warn(String message) {
        Automate.LOG.warn(message);
    }

    /**
     * Logs an error message to the server console.
     *
     * @param message The message to log.
     */
    public void error(String message) {
        Automate.LOG.error(message);
    }

    /**
     * Executes a command on the server as the server itself.
     *
     * @param command The command string to execute (without a leading slash).
     * @return A CommandResult containing the result code and any error message.
     */
    public CommandResult executeCommand(String command) {
        try {
            int result = server.getCommands().getDispatcher().execute(command, server.createCommandSourceStack());
            return new CommandResult(result);
        } catch (CommandSyntaxException e) {
            return new CommandResult(0, e.getMessage());
        }
    }

    /**
     * Gets the underlying MinecraftServer instance.
     *
     * @return The Minecraft server.
     */
    public MinecraftServer getServer() {
        return server;
    }

    /**
     * Gets the default game type of the server.
     *
     * @return The default game type.
     */
    public GameType getDefaultGameType() {
        return server.getDefaultGameType();
    }

    /**
     * Sets the default game type for the server.
     *
     * @param gameType The new default game type.
     */
    public void setDefaultGameType(GameType gameType) {
        server.setDefaultGameType(gameType);
    }

    /**
     * Checks if the server is running in hardcore mode.
     *
     * @return true if the server is in hardcore mode, false otherwise.
     */
    public boolean isHardcore() {
        return server.isHardcore();
    }

    /**
     * Gets the Overworld server level.
     *
     * @return The Overworld level.
     */
    public ServerLevel getOverworld() {
        return server.overworld();
    }

    /**
     * Gets the Nether server level.
     *
     * @return The Nether level.
     */
    public ServerLevel getNether() {
        return server.getLevel(ServerLevel.NETHER);
    }

    /**
     * Gets the End server level.
     *
     * @return The End level.
     */
    public ServerLevel getEnd() {
        return server.getLevel(ServerLevel.END);
    }

    /**
     * Gets a specific server level by its namespace and path.
     *
     * @param namespace The namespace of the dimension (e.g., "minecraft").
     * @param path      The path of the dimension (e.g., "overworld").
     * @return The server level, or null if not found.
     */
    public ServerLevel getLevel(String namespace, String path) {
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(namespace, path)));
    }

    /**
     * Gets a specific server level by its identifier string (e.g., "minecraft:overworld").
     *
     * @param dimension The dimension identifier.
     * @return The server level, or null if not found.
     */
    public ServerLevel getLevel(String dimension) {
        String namespace = "minecraft";
        String path;

        if (dimension.contains(":")) {
            String[] parts = dimension.split(":", 2);
            namespace = parts[0];
            path = parts[1];
        } else {
            path = dimension;
        }

        return getLevel(namespace, path);
    }

    /**
     * Gets an array of all loaded server levels.
     *
     * @return An array of all server levels.
     */
    public ServerLevel[] getAllLevels() {
        List<ServerLevel> levels = new ArrayList<>();
        for (ServerLevel serverLevel : server.getAllLevels()) {
            levels.add(serverLevel);
        }

        return levels.toArray(new ServerLevel[0]);
    }

    /**
     * Gets the number of players currently connected to the server.
     *
     * @return The player count.
     */
    public int getPlayerCount() {
        return server.getPlayerCount();
    }

    /**
     * Gets an array of the names of all connected players.
     *
     * @return An array of player names.
     */
    public String[] getPlayerNames() {
        return server.getPlayerNames();
    }

    /**
     * Gets an array of all connected server players.
     *
     * @return An array of connected players.
     */
    public ServerPlayer[] getPlayers() {
        return server.getPlayerList().getPlayers().toArray(new ServerPlayer[0]);
    }

    /**
     * Gets the current server difficulty.
     *
     * @return The server difficulty.
     */
    public Difficulty getDifficulty() {
        return server.getWorldData().getDifficulty();
    }

    /**
     * Sets the server difficulty.
     *
     * @param difficulty The new difficulty.
     */
    public void setDifficulty(Difficulty difficulty) {
        server.setDifficulty(difficulty, true);
    }

    /**
     * Gets the Message of the Day (MOTD) of the server.
     *
     * @return The MOTD string.
     */
    public String getMotd() {
        return server.getMotd();
    }

    /**
     * Gets an array of all available root commands on the server.
     *
     * @return An array of command names.
     */
    public String[] getCommands() {
        return server.getCommands()
                .getDispatcher()
                .getRoot()
                .getChildren()
                .stream()
                .map(CommandNode::getName)
                .toArray(String[]::new);
    }

    /**
     * Finds the default dimension where players respawn.
     *
     * @return The respawn dimension level.
     */
    public ServerLevel findRespawnDimension() {
        return server.findRespawnDimension();
    }

    /**
     * Gets the default world respawn position.
     *
     * @return The respawn BlockPos.
     */
    public BlockPos getRespawnPosition() {
        return server.getRespawnData().pos();
    }

    /**
     * Gets the remaining time for clear weather.
     *
     * @return The clear weather time in ticks.
     */
    public int getClearWeatherTime() {
        return server.getWeatherData().getClearWeatherTime();
    }

    /**
     * Sets the remaining time for clear weather.
     *
     * @param clearWeatherTime The time in ticks.
     */
    public void setClearWeatherTime(int clearWeatherTime) {
        server.getWeatherData().setClearWeatherTime(clearWeatherTime);
    }

    /**
     * Checks if it is currently thundering.
     *
     * @return true if thundering, false otherwise.
     */
    public boolean isThundering() {
        return server.getWeatherData().isThundering();
    }

    /**
     * Sets whether it is currently thundering.
     *
     * @param thundering true to start thundering, false to stop.
     */
    public void setThundering(boolean thundering) {
        server.getWeatherData().setThundering(thundering);
    }

    /**
     * Gets the remaining time for thundering.
     *
     * @return The thunder time in ticks.
     */
    public int getThunderTime() {
        return server.getWeatherData().getThunderTime();
    }

    /**
     * Sets the remaining time for thundering.
     *
     * @param thunderTime The thunder time in ticks.
     */
    public void setThunderTime(int thunderTime) {
        server.getWeatherData().setThunderTime(thunderTime);
    }

    /**
     * Checks if it is currently raining.
     *
     * @return true if raining, false otherwise.
     */
    public boolean isRaining() {
        return server.getWeatherData().isRaining();
    }

    /**
     * Sets whether it is currently raining.
     *
     * @param raining true to start raining, false to stop.
     */
    public void setRaining(boolean raining) {
        server.getWeatherData().setRaining(raining);
    }

    /**
     * Gets the remaining time for rain.
     *
     * @return The rain time in ticks.
     */
    public int getRainTime() {
        return server.getWeatherData().getRainTime();
    }

    /**
     * Sets the remaining time for rain.
     *
     * @param rainTime The rain time in ticks.
     */
    public void setRainTime(int rainTime) {
        server.getWeatherData().setRainTime(rainTime);
    }

    /**
     * Checks if the server is using a whitelist.
     *
     * @return true if using whitelist, false otherwise.
     */
    public boolean isUsingWhitelist() {
        return server.isUsingWhitelist();
    }

    /**
     * Gets the WorldData object of the server.
     *
     * @return The world data.
     */
    public WorldData getWorldData() {
        return server.getWorldData();
    }

    /**
     * Gets the utility object to manage game rules.
     *
     * @return The game rules utility instance.
     */
    public GameRulesUtils getGameRules() {
        return gameRulesUtils;
    }


    public record CommandResult(int result, String errorMessage) {
        public CommandResult(int result) {
            this(result, null);
        }
    }

    public enum GameRuleType {
        BOOLEAN,
        INTEGER,
        STRING,
        DOUBLE,
        FLOAT,
        LONG,
        UNKNOWN
    }

    public record GameRule(String id, GameRuleType type, Object defValue) {
    }

    @SuppressWarnings("unchecked")
    public class GameRulesUtils {
        private final GameRules gameRules;

        private GameRulesUtils(GameRules gameRules) {
            this.gameRules = gameRules;
        }

        public String[] getAllIds() {
            return gameRules
                    .availableRules()
                    .map(gr -> gr.getIdentifierWithFallback().toString())
                    .toArray(String[]::new);
        }

        public GameRule[] getAll() {
            return gameRules
                    .availableRules()
                    .map(gr -> {
                        String id = gr.getIdentifierWithFallback().toString();
                        Object val = gameRules.get((net.minecraft.world.level.gamerules.GameRule<Object>) gr);
                        Object defValue = gr.defaultValue();

                        GameRuleType type = GameRuleType.UNKNOWN;
                        switch (val) {
                            case Boolean _ -> type = GameRuleType.BOOLEAN;
                            case Integer _ -> type = GameRuleType.INTEGER;
                            case String _ -> type = GameRuleType.STRING;
                            case Double _ -> type = GameRuleType.DOUBLE;
                            case Float _ -> type = GameRuleType.FLOAT;
                            case Long _ -> type = GameRuleType.LONG;
                            default -> {
                            }
                        }

                        return new GameRule(id, type, defValue);
                    })
                    .toArray(GameRule[]::new);
        }

        public boolean getBooleanGameRule(String id) {
            net.minecraft.world.level.gamerules.GameRule<?> rule = getRuleById(id);
            if (rule == null) throw new IllegalArgumentException("GameRule '" + id + "' does not exist.");

            Object val = gameRules.get((net.minecraft.world.level.gamerules.GameRule<Object>) rule);
            if (val instanceof Boolean) return (Boolean) val;
            throw new IllegalArgumentException("GameRule '" + id + "' is not of type BOOLEAN.");
        }

        public int getIntGameRule(String id) {
            net.minecraft.world.level.gamerules.GameRule<?> rule = getRuleById(id);
            if (rule == null) throw new IllegalArgumentException("GameRule '" + id + "' does not exist.");

            Object val = gameRules.get((net.minecraft.world.level.gamerules.GameRule<Object>) rule);
            if (val instanceof Integer) return (Integer) val;
            throw new IllegalArgumentException("GameRule '" + id + "' is not of type INTEGER.");
        }

        public String getStringGameRule(String id) {
            net.minecraft.world.level.gamerules.GameRule<?> rule = getRuleById(id);
            if (rule == null) throw new IllegalArgumentException("GameRule '" + id + "' does not exist.");

            Object val = gameRules.get((net.minecraft.world.level.gamerules.GameRule<Object>) rule);
            if (val instanceof String) return (String) val;
            throw new IllegalArgumentException("GameRule '" + id + "' is not of type STRING.");
        }

        public double getDoubleGameRule(String id) {
            net.minecraft.world.level.gamerules.GameRule<?> rule = getRuleById(id);
            if (rule == null) throw new IllegalArgumentException("GameRule '" + id + "' does not exist.");

            Object val = gameRules.get((net.minecraft.world.level.gamerules.GameRule<Object>) rule);
            if (val instanceof Double) return (Double) val;
            throw new IllegalArgumentException("GameRule '" + id + "' is not of type DOUBLE.");
        }

        public float getFloatGameRule(String id) {
            net.minecraft.world.level.gamerules.GameRule<?> rule = getRuleById(id);
            if (rule == null) throw new IllegalArgumentException("GameRule '" + id + "' does not exist.");

            Object val = gameRules.get((net.minecraft.world.level.gamerules.GameRule<Object>) rule);
            if (val instanceof Float) return (Float) val;
            throw new IllegalArgumentException("GameRule '" + id + "' is not of type FLOAT.");
        }

        public long getLongGameRule(String id) {
            net.minecraft.world.level.gamerules.GameRule<?> rule = getRuleById(id);
            if (rule == null) throw new IllegalArgumentException("GameRule '" + id + "' does not exist.");

            Object val = gameRules.get((net.minecraft.world.level.gamerules.GameRule<Object>) rule);
            if (val instanceof Long) return (Long) val;
            throw new IllegalArgumentException("GameRule '" + id + "' is not of type LONG.");
        }

        public void setGameRule(String id, Object val) {
            net.minecraft.world.level.gamerules.GameRule<?> rule = getRuleById(id);
            if (rule == null) throw new IllegalArgumentException("GameRule '" + id + "' does not exist.");

            switch (val) {
                case Boolean b -> {
                    if (rule.valueClass() != Boolean.class) throw new IllegalArgumentException("GameRule '" + id + "' is not of type BOOLEAN.");
                    gameRules.set((net.minecraft.world.level.gamerules.GameRule<Boolean>) rule, b, server);
                }
                case Integer i -> {
                    if (rule.valueClass() != Integer.class) throw new IllegalArgumentException("GameRule '" + id + "' is not of type INTEGER.");
                    gameRules.set((net.minecraft.world.level.gamerules.GameRule<Integer>) rule, i, server);
                }
                case String s -> {
                    if (rule.valueClass() != String.class) throw new IllegalArgumentException("GameRule '" + id + "' is not of type STRING.");
                    gameRules.set((net.minecraft.world.level.gamerules.GameRule<String>) rule, s, server);
                }
                case Double v -> {
                    if (rule.valueClass() != Double.class) throw new IllegalArgumentException("GameRule '" + id + "' is not of type DOUBLE.");
                    gameRules.set((net.minecraft.world.level.gamerules.GameRule<Double>) rule, v, server);
                }
                case Float v -> {
                    if (rule.valueClass() != Float.class) throw new IllegalArgumentException("GameRule '" + id + "' is not of type FLOAT.");
                    gameRules.set((net.minecraft.world.level.gamerules.GameRule<Float>) rule, v, server);
                }
                case Long l -> {
                    if (rule.valueClass() != Long.class) throw new IllegalArgumentException("GameRule '" + id + "' is not of type LONG.");
                    gameRules.set((net.minecraft.world.level.gamerules.GameRule<Long>) rule, l, server);
                }
                case null, default -> throw new IllegalArgumentException("Unsupported value type for GameRule '" + id + "'.");
            }
        }

        private net.minecraft.world.level.gamerules.GameRule<?> getRuleById(String id) {
            return gameRules.availableRules()
                    .filter(rule -> rule.getIdentifierWithFallback().toString().equals(id))
                    .findFirst()
                    .orElse(null);
        }
    }
}
