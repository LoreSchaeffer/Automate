package it.lycoris.automate.processor.model;

public record EventMethod(
        String name,
        String listenerFqn,
        String originalEventField,
        String tsSignature,
        String tsDescription
) {
}
