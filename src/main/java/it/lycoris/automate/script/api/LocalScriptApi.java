package it.lycoris.automate.script.api;

/**
 * Base contract for context-aware APIs exposed to JavaScript execution scopes.
 * <p>
 * Classes that extend this base and are mapped as {@code "shared": false} in their export definitions
 * are instantiated per-script by the {@code AutomateGlobalsRegistry}, ensuring they can safely isolate
 * their state (such as file boundaries or permissions) to the calling script.
 */
public abstract class LocalScriptApi {
    protected final String scriptId;

    /**
     * Initializes the local script API context.
     *
     * @param scriptId The identifier of the calling script.
     * @throws IllegalArgumentException if scriptId is null or empty.
     */
    protected LocalScriptApi(String scriptId) {
        if (scriptId == null || scriptId.isBlank()) {
            throw new IllegalArgumentException("scriptId cannot be null or empty for a LocalScriptApi");
        }
        this.scriptId = scriptId;
    }

    /**
     * Retrieves the identifier of the script associated with this API instance.
     *
     * @return The script identifier.
     */
    public String getScriptId() {
        return scriptId;
    }
}
