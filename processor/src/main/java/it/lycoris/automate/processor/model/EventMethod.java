package it.lycoris.automate.processor.model;

import javax.lang.model.type.TypeMirror;

/**
 * Represents a single parsed Fabric event endpoint (typically a SAM interface callback).
 *
 * @param name               The camelCase name of the event method exposed to scripts.
 * @param listenerType       The raw AST TypeMirror of the SAM interface expected by the Fabric event.
 * @param originalEventField The exact name of the static {@code Event<?>} field in the Fabric class.
 * @param tsSignature        The fully resolved TypeScript callback signature.
 * @param tsDescription      The Javadoc extracted from the event.
 */
public record EventMethod(
        String name,
        TypeMirror listenerType,
        String originalEventField,
        String tsSignature,
        String tsDescription
) {
}
