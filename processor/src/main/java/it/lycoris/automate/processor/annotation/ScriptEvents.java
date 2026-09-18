package it.lycoris.automate.processor.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Container annotation for {@link ScriptEvent} to support repeatability.
 */
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.TYPE)
public @interface ScriptEvents {
    /**
     * The array of script event declarations.
     *
     * @return The collected {@code @ScriptEvent} annotations.
     */
    ScriptEvent[] value();
}
