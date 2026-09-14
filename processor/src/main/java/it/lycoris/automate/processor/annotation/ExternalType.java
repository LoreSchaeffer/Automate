package it.lycoris.automate.processor.annotation;

import java.lang.annotation.*;

@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.TYPE)
@Repeatable(ExternalTypes.class)
public @interface ExternalType {
    Class<?> target();

    String[] exclude() default {};

    String[] descriptions() default {};
}
