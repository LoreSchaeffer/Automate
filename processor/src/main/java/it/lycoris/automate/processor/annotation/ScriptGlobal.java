package it.lycoris.automate.processor.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a Java class to be instantiated and injected globally into the Rhino scripting environment.
 * <p>
 * Processed during Phase 5. The processor extracts the public members of this class to generate
 * a TypeScript interface, and generates an entry in the {@code AutomateGlobalsRegistry} using
 * the provided {@code value()} as the variable name.
 * <p>
 * Note: Unlike {@code @ScriptWrapper}, global classes do not generate a secure Java proxy class
 * or an MCP Adapter. The raw class instance is bound directly to the scope via {@code Context.javaToJS}.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface ScriptGlobal {
    /**
     * The constant variable name under which this global object will be accessible in JavaScript.
     *
     * @return The global variable identifier (e.g., "Server", "ServerScheduler").
     */
    String value();
}
