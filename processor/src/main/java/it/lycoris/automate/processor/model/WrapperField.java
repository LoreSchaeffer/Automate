package it.lycoris.automate.processor.model;

public record WrapperField(
        String name,
        String typeFqn,
        String tsDescription,
        boolean isFinal
) {
}
