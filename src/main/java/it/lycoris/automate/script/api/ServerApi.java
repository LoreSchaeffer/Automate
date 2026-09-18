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

public class ServerApi {
    private final MinecraftServer server;
    private final GameRulesUtils gameRulesUtils;

    public ServerApi() {
        this.server = Automate.getServer();
        if (server == null) throw new IllegalStateException("Server is not available");
        this.gameRulesUtils = new GameRulesUtils(server.getGameRules());
    }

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
        try {
            int result = server.getCommands().getDispatcher().execute(command, server.createCommandSourceStack());
            return new CommandResult(result);
        } catch (CommandSyntaxException e) {
            return new CommandResult(0, e.getMessage());
        }
    }

    public MinecraftServer getServer() {
        return server;
    }

    public GameType getDefaultGameType() {
        return server.getDefaultGameType();
    }

    public void setDefaultGameType(GameType gameType) {
        server.setDefaultGameType(gameType);
    }

    public boolean isHardcore() {
        return server.isHardcore();
    }

    public ServerLevel getOverworld() {
        return server.overworld();
    }

    public ServerLevel getNether() {
        return server.getLevel(ServerLevel.NETHER);
    }

    public ServerLevel getEnd() {
        return server.getLevel(ServerLevel.END);
    }

    public ServerLevel getLevel(String namespace, String path) {
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(namespace, path)));
    }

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

    public ServerLevel[] getAllLevels() {
        List<ServerLevel> levels = new ArrayList<>();
        for (ServerLevel serverLevel : server.getAllLevels()) {
            levels.add(serverLevel);
        }

        return levels.toArray(new ServerLevel[0]);
    }

    public int getPlayerCount() {
        return server.getPlayerCount();
    }

    public String[] getPlayerNames() {
        return server.getPlayerNames();
    }

    public ServerPlayer[] getPlayers() {
        return server.getPlayerList().getPlayers().toArray(new ServerPlayer[0]);
    }

    public Difficulty getDifficulty() {
        return server.getWorldData().getDifficulty();
    }

    public void setDifficulty(Difficulty difficulty) {
        server.setDifficulty(difficulty, true);
    }

    public String getMotd() {
        return server.getMotd();
    }

    public String[] getCommands() {
        return server.getCommands()
                .getDispatcher()
                .getRoot()
                .getChildren()
                .stream()
                .map(CommandNode::getName)
                .toArray(String[]::new);
    }

    public ServerLevel findRespawnDimension() {
        return server.findRespawnDimension();
    }

    public BlockPos getRespawnPosition() {
        return server.getRespawnData().pos();
    }

    public int getClearWeatherTime() {
        return server.getWeatherData().getClearWeatherTime();
    }

    public void setClearWeatherTime(int clearWeatherTime) {
        server.getWeatherData().setClearWeatherTime(clearWeatherTime);
    }

    public boolean isThundering() {
        return server.getWeatherData().isThundering();
    }

    public void setThundering(boolean thundering) {
        server.getWeatherData().setThundering(thundering);
    }

    public int getThunderTime() {
        return server.getWeatherData().getThunderTime();
    }

    public void setThunderTime(int thunderTime) {
        server.getWeatherData().setThunderTime(thunderTime);
    }

    public boolean isRaining() {
        return server.getWeatherData().isRaining();
    }

    public void setRaining(boolean raining) {
        server.getWeatherData().setRaining(raining);
    }

    public int getRainTime() {
        return server.getWeatherData().getRainTime();
    }

    public void setRainTime(int rainTime) {
        server.getWeatherData().setRainTime(rainTime);
    }

    public boolean isUsingWhitelist() {
        return server.isUsingWhitelist();
    }

    public WorldData getWorldData() {
        return server.getWorldData();
    }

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
