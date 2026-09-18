package it.lycoris.automate.processor.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Controls the visibility and documentation of individual methods and fields within a
 * {@code @ScriptWrapper} or {@code @ScriptGlobal} annotated class.
 * <p>
 * By default, the {@code WrapperParser} exposes all public methods and fields. This annotation
 * can be used to explicitly hide a public member (acting as a blacklist), or to provide a
 * custom TSDoc description that overrides the native Javadoc.
 */
@Retention(RetentionPolicy.SOURCE)
@Target({ElementType.METHOD, ElementType.FIELD})
public @interface ScriptExposed {
    /**
     * A custom documentation string to be emitted in the TypeScript definition file and the MCP JSON schema.
     *
     * @return The custom description, or an empty string to defer to the native Javadoc.
     */
    String tsDescription() default "";

    /**
     * Determines whether this member should be exported to the scripting engine.
     * <p>
     * Set to {@code false} to hide a public method/field from the generated wrapper, TypeScript, and MCP schema.
     *
     * @return {@code true} if the member is exposed, {@code false} if it should be completely ignored.
     */
    boolean exposed() default true;
}
