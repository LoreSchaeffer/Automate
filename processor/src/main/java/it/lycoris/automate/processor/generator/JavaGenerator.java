package it.lycoris.automate.processor.generator;

import it.lycoris.automate.processor.model.*;
import it.lycoris.automate.processor.registry.TypeRegistry;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

public class JavaGenerator {
    private final TypeRegistry registry;

    public JavaGenerator(TypeRegistry registry) {
        if (registry == null) throw new IllegalArgumentException("TypeRegistry cannot be null");
        this.registry = registry;
    }

    public String generateWrapper(WrapperClass model) {
        StringBuilder body = new StringBuilder();
        Set<String> imports = new TreeSet<>();
        imports.add(model.originalFqn());

        body.append("/** AUTO-GENERATED CLASS. DO NOT MODIFY. */\n");
        body.append("public class ").append(model.wrapperName()).append(" {\n");
        body.append("    private final ").append(model.originalSimpleName()).append(" instance;\n\n");

        body.append("    public ").append(model.wrapperName()).append("(").append(model.originalSimpleName()).append(" instance) {\n");
        body.append("        this.instance = instance;\n");
        body.append("    }\n\n");

        body.append("    public ").append(model.originalSimpleName()).append(" getRawInstance() {\n");
        body.append("        return this.instance;\n");
        body.append("    }\n\n");

        for (WrapperField field : model.fields()) {
            String simpleType = registry.getSimpleName(field.typeFqn());
            addImportIfNeeded(imports, field.typeFqn());

            String capitalizedName = field.name().substring(0, 1).toUpperCase() + field.name().substring(1);

            body.append("    public ").append(simpleType).append(" get").append(capitalizedName).append("() {\n");
            body.append("        return this.instance.").append(field.name()).append(";\n");
            body.append("    }\n\n");

            if (!field.isFinal()) {
                body.append("    public void set").append(capitalizedName).append("(").append(simpleType).append(" value) {\n");
                body.append("        this.instance.").append(field.name()).append(" = value;\n");
                body.append("    }\n\n");
            }
        }

        for (WrapperMethod method : model.methods()) {
            String simpleReturnType = registry.getSimpleName(method.returnTypeFqn());
            addImportIfNeeded(imports, method.returnTypeFqn());

            StringBuilder paramDef = new StringBuilder();
            StringBuilder paramCall = new StringBuilder();

            for (int i = 0; i < method.params().size(); i++) {
                WrapperParam param = method.params().get(i);
                String simpleParamType = registry.getSimpleName(param.typeFqn());
                addImportIfNeeded(imports, param.typeFqn());

                paramDef.append(simpleParamType).append(" ").append(param.name());
                paramCall.append(param.name());

                if (i < method.params().size() - 1) {
                    paramDef.append(", ");
                    paramCall.append(", ");
                }
            }

            body.append("    public ").append(simpleReturnType).append(" ").append(method.name()).append("(").append(paramDef).append(") {\n");
            body.append("        ");
            if (!simpleReturnType.equals("void")) body.append("return ");
            body.append("this.instance.").append(method.name()).append("(").append(paramCall).append(");\n");
            body.append("    }\n\n");
        }

        body.append("}\n");

        return assembleFile(model.wrapperPackage(), imports, body.toString());
    }

    public String generateEventsApi(List<EventCategory> categories) {
        StringBuilder body = new StringBuilder();
        Set<String> imports = new TreeSet<>();

        body.append("/** AUTO-GENERATED EVENTS API. DO NOT MODIFY. */\n");
        body.append("public class EventsApi {\n\n");

        // Instantiate categories
        for (EventCategory category : categories) {
            String className = category.categoryName().substring(0, 1).toUpperCase() + category.categoryName().substring(1) + "Category";
            body.append("    public final ").append(className).append(" ").append(category.categoryName()).append(" = new ").append(className).append("();\n");
            imports.add(category.originalTargetClass());
        }

        body.append("\n");

        // Define category inner classes
        for (EventCategory category : categories) {
            String className = category.categoryName().substring(0, 1).toUpperCase() + category.categoryName().substring(1) + "Category";
            String targetSimpleName = registry.getSimpleName(category.originalTargetClass());

            body.append("    public static class ").append(className).append(" {\n");

            for (EventMethod event : category.events()) {
                String targetFqn = category.originalTargetClass();
                String listenerType;

                if (event.listenerFqn().startsWith(targetFqn + ".")) listenerType = targetSimpleName + "." + event.listenerFqn().substring(targetFqn.length() + 1);
                else listenerType = event.listenerFqn();

                body.append("        public void ").append(event.name()).append("(").append(listenerType).append(" callback) {\n");
                body.append("            ").append(targetSimpleName).append(".").append(event.originalEventField()).append(".register(callback);\n");
                body.append("        }\n");
            }
            body.append("    }\n\n");
        }

        body.append("}\n");
        return assembleFile("it.lycoris.automate.script.api", imports, body.toString());
    }

    public String generateGlobalsRegistry(List<GlobalRegistryEntry> globals) {
        StringBuilder body = new StringBuilder();
        Set<String> imports = new TreeSet<>();
        imports.add("org.mozilla.javascript.Context");
        imports.add("org.mozilla.javascript.Scriptable");
        imports.add("org.mozilla.javascript.ScriptableObject");

        body.append("/** AUTO-GENERATED GLOBALS REGISTRY. DO NOT MODIFY. */\n");
        body.append("public class AutomateGlobalsRegistry {\n\n");
        body.append("    public static void registerAll(Scriptable sharedScope) {\n");

        for (GlobalRegistryEntry entry : globals) {
            imports.add(entry.originalFqn());
            String simpleName = registry.getSimpleName(entry.originalFqn());

            body.append("        ScriptableObject.putProperty(sharedScope, \"")
                    .append(entry.variableName())
                    .append("\", ")
                    .append(" Context.javaToJS(new ").append(simpleName).append("(), sharedScope)")
                    .append(");\n");
        }

        body.append("    }\n");
        body.append("}\n");

        return assembleFile("it.lycoris.automate.script.api", imports, body.toString());
    }

    private void addImportIfNeeded(Set<String> imports, String fqn) {
        String clean = registry.stripAnnotations(fqn).replaceAll("<.*>", "");
        if (!clean.startsWith("java.lang.") && clean.contains(".")) imports.add(clean);
    }

    private String assembleFile(String packageName, Set<String> imports, String body) {
        StringBuilder file = new StringBuilder();
        file.append("package ").append(packageName).append(";\n\n");
        for (String imp : imports) file.append("import ").append(imp).append(";\n");
        if (!imports.isEmpty()) file.append("\n");
        file.append(body);
        return file.toString();
    }
}