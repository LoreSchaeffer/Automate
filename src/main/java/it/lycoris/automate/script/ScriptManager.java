package it.lycoris.automate.script;

import it.lycoris.automate.script.api.AutomateGlobalsRegistry;
import it.lycoris.automate.script.api.ScriptApi;
import net.fabricmc.loader.api.FabricLoader;
import org.mozilla.javascript.Context;
import org.mozilla.javascript.Function;
import org.mozilla.javascript.Scriptable;
import org.mozilla.javascript.ScriptableObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

public class ScriptManager {
    private static final Logger LOG = LoggerFactory.getLogger(ScriptManager.class);
    private static final Path SCRIPTS_DIR = FabricLoader.getInstance().getGameDir().resolve("automate").resolve("scripts");
    private static final Map<String, Scriptable> SCRIPT_SCOPES = new ConcurrentHashMap<>();
    private static Scriptable sharedScope;

    public static void init() {
        try {
            if (!Files.exists(SCRIPTS_DIR)) {
                Files.createDirectories(SCRIPTS_DIR);
                createTsDefinitions();
                createDefaultScript();
            }

            try (Context ctx = Context.enter()) {
                sharedScope = ctx.initStandardObjects();
                AutomateGlobalsRegistry.registerAll(sharedScope);
            }

            int count = loadAll();
            LOG.info("Loaded {} Scripts", count);
        } catch (IOException e) {
            LOG.error("Failed to initialize script directory: {}", e.getMessage(), e);
        }
    }

    public static int loadAll() {
        int count = 0;
        SCRIPT_SCOPES.clear();

        try (Stream<Path> paths = Files.walk(SCRIPTS_DIR)) {
            List<Path> scriptFiles = paths
                    .filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".js"))
                    .toList();

            for (Path file : scriptFiles) {
                String scriptName = getScriptNameFromPath(file);

                if (loadScriptFile(file, scriptName)) count++;
            }
        } catch (IOException e) {
            LOG.error("Error walking script directory: {}", e.getMessage(), e);
        }

        return count;
    }

    public static boolean loadScript(String scriptName) {
        Path scriptPath = SCRIPTS_DIR.resolve(scriptName + ".js").normalize();

        if (!scriptPath.startsWith(SCRIPTS_DIR) || !Files.exists(scriptPath)) {
            LOG.warn("Script file '{}.js' not found or invalid path.", scriptName);
            return false;
        }

        return loadScriptFile(scriptPath, scriptName);
    }

    public static int unloadAll() {
        int size = SCRIPT_SCOPES.size();
        SCRIPT_SCOPES.clear();
        return size;
    }

    public static boolean unloadScript(String scriptName) {
        return SCRIPT_SCOPES.remove(scriptName) != null;
    }

    public static Collection<String> getAvailableScripts() {
        try (Stream<Path> paths = Files.walk(SCRIPTS_DIR)) {
            return paths
                    .filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".js"))
                    .map(ScriptManager::getScriptNameFromPath)
                    .toList();
        } catch (IOException e) {
            LOG.error("Error fetching available scripts: {}", e.getMessage());
            return List.of();
        }
    }

    public static Collection<String> getLoadedScripts() {
        return SCRIPT_SCOPES.keySet();
    }

    public static void onServerTick() {
        if (SCRIPT_SCOPES.isEmpty()) return;

        try (Context ctx = Context.enter()) {
            SCRIPT_SCOPES.forEach((scriptName, scope) -> {
                try {
                    Object funcObj = scope.get("onTick", scope);
                    if (funcObj instanceof Function jsFunc) jsFunc.call(ctx, scope, scope, new Object[0]);
                } catch (Exception e) {
                    LOG.error("Error executing onTick for script '{}': {}", scriptName, e.getMessage());
                }
            });
        }
    }

    private static boolean loadScriptFile(Path file, String scriptName) {
        try (Context ctx = Context.enter()) {
            String scriptContent = Files.readString(file);

            Scriptable scriptScope = ctx.newObject(sharedScope);
            scriptScope.setPrototype(sharedScope);
            scriptScope.setParentScope(null);

            ctx.evaluateString(scriptScope, scriptContent, file.getFileName().toString(), 1, null);

            SCRIPT_SCOPES.put(scriptName, scriptScope);
            LOG.info("Loaded script: {}", scriptName);
            return true;
        } catch (Exception e) {
            LOG.error("Error evaluating script '{}': {}", scriptName, e.getMessage());
            return false;
        }
    }

    private static String getScriptNameFromPath(Path path) {
        String relative = SCRIPTS_DIR.relativize(path).toString();
        return relative.replace("\\", "/").replaceFirst("\\.js$", "");
    }

    private static void createTsDefinitions() {
        Path tsDefinitions = SCRIPTS_DIR.resolve("api.d.ts");

        if (!Files.exists(tsDefinitions)) {
            try (InputStream inputStream = ScriptManager.class.getClassLoader().getResourceAsStream("api.d.ts")) {
                if (inputStream == null) throw new IOException("TypeScript definitions 'api.d.ts' not found in mod resources.");
                Files.copy(inputStream, tsDefinitions);
            } catch (IOException e) {
                LOG.error("Failed to create TypeScript definitions: {}", e.getMessage(), e);
            }
        }
    }

    private static void createDefaultScript() throws IOException {
        Path defaultScript = SCRIPTS_DIR.resolve("default.js");

        if (!Files.exists(defaultScript)) {
            try (InputStream inputStream = ScriptManager.class.getClassLoader().getResourceAsStream("default.js")) {
                if (inputStream == null) throw new IOException("Default script 'default.js' not found in mod resources.");
                Files.copy(inputStream, defaultScript);
            }
        }
    }
}
