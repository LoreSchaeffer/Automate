package it.lycoris.automate.processor.model;

import java.util.*;

/**
 * Represents a single JSON export definition for a native Java class.
 * <p>
 * Each JSON file in {@code src/main/resources/api/exports/} maps to one instance.
 * The {@code target} field is the fully qualified class name of the Java type to export.
 * <p>
 * The {@code include} and {@code exclude} lists are mutually exclusive: only one may
 * be non-empty. When both are empty, all public non-static members are exported.
 *
 * <pre>{@code
 * {
 *   "target": "net.minecraft.server.MinecraftServer",
 *   "include": [],
 *   "exclude": ["halt", "isRunning"],
 *   "descriptions": {
 *     "getPlayerList()": "Gets the server player list."
 *   }
 * }
 * }</pre>
 */
public class ExternalTypeDefinition {
    private String target;
    private String global;
    private Boolean shared;
    private List<String> include = new ArrayList<>();
    private List<String> exclude = new ArrayList<>();
    private Map<String, String> descriptions = new HashMap<>();

    /**
     * Returns the fully qualified name of the target Java class.
     *
     * @return The target FQN (e.g., {@code "net.minecraft.server.MinecraftServer"}).
     */
    public String getTarget() {
        return target;
    }

    /**
     * Returns the global variable name for this type, if it should be injected into the Rhino root scope.
     *
     * @return The global variable name (e.g., "Server"), or null if this is a standard external type.
     */
    public String getGlobal() {
        return global;
    }

    /**
     * Indicates whether this global should be instantiated per-script (false) or globally shared (true).
     *
     * @return True if shared or not specified, false if explicitly local.
     */
    public boolean isShared() {
        return shared == null ? true : shared;
    }

    /**
     * Returns the whitelist of method signatures or field names to exclusively export.
     * <p>
     * An empty list means no whitelist filtering is applied.
     *
     * @return An unmodifiable list of member signatures to include, never null.
     */
    public List<String> getInclude() {
        return include != null ? Collections.unmodifiableList(include) : Collections.emptyList();
    }

    /**
     * Returns the blacklist of method signatures or field names to exclude from export.
     * <p>
     * An empty list means no blacklist filtering is applied.
     *
     * @return An unmodifiable list of member signatures to exclude, never null.
     */
    public List<String> getExclude() {
        return exclude != null ? Collections.unmodifiableList(exclude) : Collections.emptyList();
    }

    /**
     * Returns custom TSDoc descriptions to override native Javadoc in the generated TypeScript.
     * <p>
     * Keys are method signatures (e.g., {@code "getPlayerList()"}) and values are the custom descriptions.
     *
     * @return An unmodifiable map of signature-to-description overrides, never null.
     */
    public Map<String, String> getDescriptions() {
        return descriptions != null ? Collections.unmodifiableMap(descriptions) : Collections.emptyMap();
    }
}
