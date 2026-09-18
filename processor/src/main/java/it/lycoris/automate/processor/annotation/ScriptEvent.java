package it.lycoris.automate.processor.annotation;

import java.lang.annotation.*;

/**
 * Registers a Fabric API Event class for automated integration into the Rhino scripting environment.
 * <p>
 * Processed during Phase 3. The {@code EventParser} scans the target class (e.g., {@code ServerTickEvents})
 * for all public static fields of type {@code Event<?>}. For each event field found, it extracts the
 * SAM (Single Abstract Method) interface type parameter, resolves the callback signature, and generates:
 * <ul>
 *   <li>A Java proxy in {@code EventsApi} to delegate script callbacks to the Fabric registry.</li>
 *   <li>A TypeScript callback definition in the {@code EventsApi} TS interface.</li>
 * </ul>
 * Any Minecraft/Fabric types used in the SAM signature are automatically enrolled into the Auto-Queue.
 */
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.TYPE)
@Repeatable(ScriptEvents.class)
public @interface ScriptEvent {
    /**
     * The Fabric Event class containing the static {@code Event<?>} fields.
     *
     * @return The {@code Class} literal of the target Fabric event registry.
     */
    Class<?> value();

    /**
     * Manually overrides the parameter names for specific SAM methods when the semantic naming fallback is insufficient.
     * <p>
     * Format: {@code "methodName:param1,param2,param3"}
     * E.g., {@code "onAllowDamage:entity,damageSource,amount"}
     *
     * @return An array of parameter override strings.
     */
    String[] paramNames() default {};
}
