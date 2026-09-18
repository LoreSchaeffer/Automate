package it.lycoris.automate.processor.model;

import javax.lang.model.type.TypeMirror;

/**
 * Represents a single parameter belonging to a {@code WrapperMethod}.
 *
 * @param name The localized name of the parameter.
 * @param type The raw AST TypeMirror of the parameter.
 */
public record WrapperParam(
        String name,
        TypeMirror type
) {
}
