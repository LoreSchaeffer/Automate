package it.lycoris.automate.processor.generator;

import it.lycoris.automate.processor.model.*;
import it.lycoris.automate.processor.registry.TypeRegistry;

import java.util.List;

public class TsGenerator {
    private final TypeRegistry registry;

    public TsGenerator(TypeRegistry registry) {
        if (registry == null) throw new IllegalArgumentException("TypeRegistry cannot be null");
        this.registry = registry;
    }

    public String generateWrapperInterface(WrapperClass model) {
        StringBuilder ts = new StringBuilder();
        ts.append("declare interface ").append(model.wrapperName()).append(" {\n");

        for (WrapperField field : model.fields()) {
            appendJavadoc(ts, "    ", field.tsDescription());
            ts.append("    ");
            if (field.isFinal()) ts.append("readonly ");
            ts.append(field.name()).append(": ").append(registry.getTsType(field.typeFqn())).append(";\n");
        }

        for (WrapperMethod method : model.methods()) {
            appendJavadoc(ts, "    ", method.tsDescription());
            ts.append("    ").append(method.name()).append("(");

            for (int i = 0; i < method.params().size(); i++) {
                WrapperParam param = method.params().get(i);
                ts.append(param.name()).append(": ").append(registry.getTsType(param.typeFqn()));
                if (i < method.params().size() - 1) ts.append(", ");
            }

            ts.append("): ").append(registry.getTsType(method.returnTypeFqn())).append(";\n");
        }

        ts.append("}\n\n");
        return ts.toString();
    }

    public String generateEventsInterface(List<EventCategory> categories) {
        if (categories.isEmpty()) return "";

        StringBuilder ts = new StringBuilder();
        ts.append("declare interface EventsApi {\n");

        for (EventCategory category : categories) {
            ts.append("    readonly ").append(category.categoryName()).append(": {\n");

            for (EventMethod event : category.events()) {
                appendJavadoc(ts, "        ", event.tsDescription());
                ts.append("        ").append(event.name()).append("(callback: ").append(event.tsSignature()).append("): void;\n");
            }

            ts.append("    };\n");
        }

        ts.append("}\n\n");
        return ts.toString();
    }

    private void appendJavadoc(StringBuilder ts, String indent, String description) {
        if (description == null || description.isBlank()) return;
        ts.append(indent).append("/**\n");

        for (String line : description.split("\\r?\\n")) {
            if (line.trim().isEmpty()) ts.append(indent).append(" *\n");
            else ts.append(indent).append(" * ").append(line.trim()).append("\n");
        }

        ts.append(indent).append(" */\n");
    }
}