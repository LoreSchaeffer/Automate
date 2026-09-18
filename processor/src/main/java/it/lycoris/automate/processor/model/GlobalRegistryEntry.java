package it.lycoris.automate.processor.model;

/**
 * Represents a global variable mapping to be injected into the Rhino JavaScript {@code Scriptable} root scope.
 * <p>
 * Types annotated with {@code @ScriptGlobal} are instantiated at runtime and bound to the Rhino environment.
 * The {@code AutomateProcessor} collects these entries and uses the {@code JavaGenerator} to emit the
 * {@code AutomateGlobalsRegistry}, which handles the {@code ScriptableObject.putProperty} initialization.
 *
 * @param variableName The string identifier for the global variable as exposed to JavaScript (e.g., "Server", "Events").
 * @param originalFqn  The fully qualified name of the Java class to be instantiated and injected.
 * @param shared       Whether this global is instantiated globally once (true) or per-script (false).
 */
public record GlobalRegistryEntry(
        String variableName,
        String originalFqn,
        boolean shared
) {
}
