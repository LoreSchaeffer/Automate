package it.lycoris.automate.processor.generator;

import it.lycoris.automate.processor.model.*;
import it.lycoris.automate.processor.registry.TypeRegistry;
import it.lycoris.automate.processor.util.DocUtils;

import java.util.List;

/**
 * Handles the generation of TypeScript declaration files ({@code .d.ts}).
 * <p>
 * Emits strictly-typed interfaces for {@code @ScriptWrapper}s and {@code @ScriptEvent}s,
 * leveraging the {@code TypeRegistry} to translate Java types to their TS equivalents.
 */
public class TsGenerator {
    private final TypeRegistry registry;

    /**
     * Initializes the TsGenerator.
     *
     * @param registry The active TypeRegistry.
     */
    public TsGenerator(TypeRegistry registry) {
        if (registry == null) throw new IllegalArgumentException("TypeRegistry cannot be null");
        this.registry = registry;
    }

    /**
     * Generates a TypeScript interface representing a {@code @ScriptWrapper} or {@code @ScriptGlobal} class.
     *
     * @param model The fully parsed wrapper model.
     * @return The complete TypeScript interface string.
     */
    public String generateWrapperInterface(WrapperClass model) {
        StringBuilder ts = new StringBuilder();
        ts.append("declare interface ").append(model.wrapperName()).append(" {\n");

        for (WrapperField field : model.fields()) {
            DocUtils.appendTsDoc(ts, "    ", field.tsDescription());
            ts.append("    ");
            if (field.isFinal()) ts.append("readonly ");
            ts.append(field.name()).append(": ").append(registry.getTsType(field.type())).append(";\n");
        }

        for (WrapperMethod method : model.methods()) {
            DocUtils.appendTsDoc(ts, "    ", method.tsDescription());
            ts.append("    ").append(method.name()).append("(");

            for (int i = 0; i < method.params().size(); i++) {
                WrapperParam param = method.params().get(i);
                String safeName = it.lycoris.automate.processor.util.NamingUtils.sanitizeTsIdentifier(param.name());
                ts.append(safeName).append(": ").append(registry.getTsType(param.type()));
                if (i < method.params().size() - 1) ts.append(", ");
            }

            ts.append("): ").append(registry.getTsType(method.returnType())).append(";\n");
        }

        ts.append("}\n\n");
        return ts.toString();
    }

    /**
     * Generates the {@code EventsApi} TypeScript interface for script autocompletion.
     * <p>
     * Emits a nested object structure (Categories -> Events) matching the behavior of the Java proxy.
     *
     * @param categories The parsed and categorized Fabric events.
     * @return The complete TypeScript interface string, or empty if no events exist.
     */
    public String generateEventsInterface(List<EventCategory> categories) {
        if (categories.isEmpty()) return "";

        StringBuilder ts = new StringBuilder();
        ts.append("declare interface EventsApi {\n");

        for (EventCategory category : categories) {
            ts.append("    readonly ").append(category.categoryName()).append(": {\n");

            for (EventMethod event : category.events()) {
                DocUtils.appendTsDoc(ts, "        ", event.tsDescription());
                // Emit the callback function signature directly as defined by the SAM interface
                ts.append("        ").append(event.name()).append("(callback: ").append(event.tsSignature()).append("): void;\n");
            }

            ts.append("    };\n");
        }

        ts.append("}\n\n");
        return ts.toString();
    }
}