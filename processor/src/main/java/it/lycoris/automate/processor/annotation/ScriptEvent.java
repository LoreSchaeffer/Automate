package it.lycoris.automate.processor.annotation;

import java.lang.annotation.*;

@Retention(RetentionPolicy.SOURCE)
@Target(ElementType.TYPE)
@Repeatable(ScriptEvents.class)
public @interface ScriptEvent {
    Class<?> value();
}
