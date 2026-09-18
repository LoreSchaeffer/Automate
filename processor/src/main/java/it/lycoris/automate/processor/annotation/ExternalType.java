package it.lycoris.automate.processor.annotation;

import java.lang.annotation.*;

/**
 * Instructs the {@code AutomateProcessor} to manually generate TypeScript definitions for a native Java class.
 * <p>
 * This annotation is processed during Phase 2 (before the Auto-Queue is enabled). It takes absolute precedence
 * over the Auto-Queue mechanism. If an external type is explicitly declared using this annotation, the
 * Auto-Queue will skip it. This allows developers to fine-tune the generated TypeScript by excluding
 * specific methods or providing custom TSDoc descriptions that override the native Javadoc.
 * <p>
 * Must be placed on a configuration class (e.g., {@code ExternalTypesConfig}).
 */
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.TYPE)
@Repeatable(ExternalTypes.class)
public @interface ExternalType {
    /**
     * The target Java class to be exported to TypeScript.
     *
     * @return The {@code Class} literal of the target type.
     */
    Class<?> target();

    /**
     * A whitelist of exact method signatures or field names to exclusively export to the generated TypeScript.
     * <p>
     * E.g., {@code {"getName()", "count"}}.
     * Spaces are automatically stripped during parsing.
     * <p>
     * <b>Note:</b> This property is mutually exclusive with {@code exclude}. A compilation error will be thrown if both are populated.
     *
     * @return An array of member signatures to include.
     */
    String[] include() default {};

    /**
     * A blacklist of exact method signatures or field names to exclude from the generated TypeScript.
     * <p>
     * E.g., {@code {"hashCode()", "equals(java.lang.Object)"}}.
     * Spaces are automatically stripped during parsing.
     *
     * @return An array of member signatures to omit.
     */
    String[] exclude() default {};

    /**
     * Custom TSDoc descriptions to inject into the generated TypeScript, overriding any native Javadoc.
     * <p>
     * Format: {@code "signature: description"}.
     * E.g., {@code "getBlockState(net.minecraft.core.BlockPos): Gets the block state at the given position."}.
     *
     * @return An array of mapped descriptions.
     */
    String[] descriptions() default {};
}
