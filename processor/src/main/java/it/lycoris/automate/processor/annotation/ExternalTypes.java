package it.lycoris.automate.processor.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Container annotation for {@link ExternalType} to support repeatability.
 * <p>
 * Processed natively by the Java compiler when multiple {@code @ExternalType} annotations
 * are placed on the same configuration class.
 */
@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.TYPE)
public @interface ExternalTypes {
    /**
     * The array of explicit external type declarations.
     *
     * @return The collected {@code @ExternalType} annotations.
     */
    ExternalType[] value();
}
