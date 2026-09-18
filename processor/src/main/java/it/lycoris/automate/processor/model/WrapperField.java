package it.lycoris.automate.processor.model;

import javax.lang.model.type.TypeMirror;

/**
 * Represents an exposed field within a {@code @ScriptWrapper} or {@code @ScriptGlobal} class.
 *
 * @param name          The exact name of the field in the original Java class.
 * @param type          The raw AST TypeMirror of the field, enabling precise generics/array handling.
 * @param tsDescription The TSDoc documentation string.
 * @param isFinal       A boolean flag indicating if the field is {@code final}.
 */
public record WrapperField(
        String name,
        TypeMirror type,
        String tsDescription,
        boolean isFinal
) {
}
