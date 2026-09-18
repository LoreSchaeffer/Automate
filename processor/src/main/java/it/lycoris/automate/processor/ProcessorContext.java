package it.lycoris.automate.processor;

import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.Element;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.Diagnostic;

/**
 * A globally accessible singleton context for the Annotation Processing environment.
 * <p>
 * This class eliminates the need to pass the {@code ProcessingEnvironment} instance down
 * through deep parser and generator call stacks. It provides centralized, thread-safe access
 * to compiler utilities like {@code Elements}, {@code Types}, and the {@code Messager} for
 * logging compilation errors and warnings.
 * <p>
 * Crucially, the internal instance is forcefully re-assigned on every compilation round
 * to prevent referencing stale environments during incremental builds in IDEs or Gradle.
 */
public class ProcessorContext {
    private static ProcessorContext instance;
    private final ProcessingEnvironment env;

    private ProcessorContext(ProcessingEnvironment env) {
        this.env = env;
    }

    /**
     * Initializes or refreshes the global context singleton.
     * <p>
     * Must be called at the very beginning of the {@code process} loop in {@code AutomateProcessor}.
     *
     * @param env The current active processing environment provided by the compiler.
     * @throws IllegalArgumentException If the provided environment is null.
     */
    public static void init(ProcessingEnvironment env) {
        if (env == null) throw new IllegalArgumentException("ProcessingEnvironment cannot be null!");
        instance = new ProcessorContext(env);
    }

    /**
     * Retrieves the active processing context.
     *
     * @return The singleton instance.
     * @throws IllegalStateException If the context has not been initialized.
     */
    public static ProcessorContext getInstance() {
        if (instance == null) throw new IllegalStateException("ProcessorContext not initialized!");
        return instance;
    }

    /**
     * Retrieves the compiler's Element utility, used for extracting Javadoc and scanning members.
     *
     * @return The {@code Elements} instance.
     */
    public Elements getElements() {
        return env.getElementUtils();
    }

    /**
     * Retrieves the compiler's Type utility, used for resolving TypeMirrors and primitive casting.
     *
     * @return The {@code Types} instance.
     */
    public Types getTypes() {
        return env.getTypeUtils();
    }

    /**
     * Retrieves the file creation utility, used to emit generated Java and TS files.
     *
     * @return The {@code Filer} instance.
     */
    public Filer getFiler() {
        return env.getFiler();
    }

    /**
     * Retrieves the logging utility to report build-time diagnostics.
     *
     * @return The {@code Messager} instance.
     */
    public Messager getMessager() {
        return env.getMessager();
    }

    /**
     * Retrieves the compiler options passed via {@code -Akey=value} arguments.
     *
     * @return An unmodifiable map of option keys to values.
     */
    public java.util.Map<String, String> getOptions() {
        return env.getOptions();
    }

    /**
     * Emits a compilation error. This will typically halt the build process.
     *
     * @param message The error message to display in the compiler output.
     */
    public void logError(String message) {
        getMessager().printMessage(Diagnostic.Kind.ERROR, message);
    }

    /**
     * Emits a precise compilation error linked to a specific AST element.
     *
     * @param message The error message.
     * @param element The AST element causing the error.
     */
    public void logError(String message, Element element) {
        getMessager().printMessage(Diagnostic.Kind.ERROR, message, element);
    }

    /**
     * Emits a compilation warning.
     *
     * @param message The warning message to display in the compiler output.
     */
    public void logWarning(String message) {
        getMessager().printMessage(Diagnostic.Kind.WARNING, message);
    }

    /**
     * Emits a precise compilation warning linked to a specific AST element.
     *
     * @param message The warning message.
     * @param element The AST element causing the warning.
     */
    public void logWarning(String message, Element element) {
        getMessager().printMessage(Diagnostic.Kind.WARNING, message, element);
    }
}
