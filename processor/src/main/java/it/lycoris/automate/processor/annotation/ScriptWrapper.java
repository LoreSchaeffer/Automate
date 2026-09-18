package it.lycoris.automate.processor.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a Java class for secure wrapping, TypeScript generation, and MCP Tool adaptation.
 * <p>
 * Processed during Phase 5. The {@code AutomateProcessor} parses the public members of the annotated
 * class and generates:
 * <ul>
 *   <li>A secure Java proxy class (the "Wrapper") that delegates to the original instance,
 *       preventing JavaScript from using reflection to access private native fields.</li>
 *   <li>A TypeScript interface representing the wrapped API.</li>
 *   <li>An MCP (Model Context Protocol) Adapter containing JSON schemas for all exposed methods,
 *       allowing AI agents to invoke them as discrete tools.</li>
 * </ul>
 * Any unrecognized types returned or accepted by the exposed methods are automatically enrolled
 * in the Auto-Queue (Ghost Types).
 */
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.TYPE)
public @interface ScriptWrapper {
    /**
     * The explicit name to use for the generated wrapper class and TypeScript interface.
     *
     * @return The wrapper name. If empty, defaults to the original simple class name appended with "Api".
     */
    String value() default "";
}
