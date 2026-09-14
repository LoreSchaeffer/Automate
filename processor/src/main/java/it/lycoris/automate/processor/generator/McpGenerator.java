package it.lycoris.automate.processor.generator;

import it.lycoris.automate.processor.model.WrapperClass;
import it.lycoris.automate.processor.model.WrapperMethod;
import it.lycoris.automate.processor.model.WrapperParam;
import it.lycoris.automate.processor.registry.TypeRegistry;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public class McpGenerator {
    private final TypeRegistry registry;

    public McpGenerator(TypeRegistry registry) {
        if (registry == null) throw new IllegalArgumentException("TypeRegistry cannot be null");
        this.registry = registry;
    }

    public String generateAdapter(WrapperClass model) {
        StringBuilder body = new StringBuilder();
        Set<String> imports = new TreeSet<>();

        imports.add("com.google.gson.Gson");
        imports.add("com.google.gson.JsonArray");
        imports.add("com.google.gson.JsonObject");
        imports.add(model.originalFqn());

        body.append("/** AUTO-GENERATED MCP ADAPTER. DO NOT MODIFY. */\n");
        body.append("public class ").append(model.wrapperName()).append("McpAdapter {\n\n");
        body.append("    private static final Gson GSON = new Gson();\n\n");

        Map<String, Integer> methodCounts = new HashMap<>();
        Map<WrapperMethod, String> toolNames = new HashMap<>();

        for (WrapperMethod method : model.methods()) {
            String baseName = model.wrapperName().toLowerCase().replace("api", "") + "_" + method.name();
            int count = methodCounts.getOrDefault(baseName, 0) + 1;
            methodCounts.put(baseName, count);
            toolNames.put(method, count == 1 ? baseName : baseName + "_" + count);
        }

        // generate getTools()
        body.append("    /** Returns the JSON Schema definition for all supported MCP Tools. */\n");
        body.append("    public static JsonArray getTools() {\n");
        body.append("        JsonArray tools = new JsonArray();\n");

        for (WrapperMethod method : model.methods()) {
            String uniqueToolName = toolNames.get(method);

            body.append("        {\n");
            body.append("            JsonObject tool = new JsonObject();\n");
            body.append("            tool.addProperty(\"name\", \"").append(uniqueToolName).append("\");\n");

            String rawDesc = method.tsDescription().isEmpty() ? "Executes " + method.name() : method.tsDescription();
            String safeDesc = rawDesc
                    .replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\n", "\\n")
                    .replace("\r", "");

            body.append("            tool.addProperty(\"description\", \"").append(safeDesc).append("\");\n");

            body.append("            JsonObject schema = new JsonObject();\n");
            body.append("            schema.addProperty(\"type\", \"object\");\n");
            body.append("            JsonObject props = new JsonObject();\n");
            body.append("            JsonArray required = new JsonArray();\n");

            for (WrapperParam param : method.params()) {
                String mcpType = javaToMcpJsonType(param.typeFqn());
                body.append("            JsonObject p_").append(param.name()).append(" = new JsonObject();\n");
                body.append("            p_").append(param.name()).append(".addProperty(\"type\", \"").append(mcpType).append("\");\n");
                body.append("            props.add(\"").append(param.name()).append("\", p_").append(param.name()).append(");\n");
                body.append("            required.add(\"").append(param.name()).append("\");\n");
            }

            body.append("            schema.add(\"properties\", props);\n");
            body.append("            schema.add(\"required\", required);\n");
            body.append("            tool.add(\"inputSchema\", schema);\n");
            body.append("            tools.add(tool);\n");
            body.append("        }\n");
        }
        body.append("        return tools;\n");
        body.append("    }\n\n");

        // generate execute()
        body.append("    /** Executes the tool matching the given name, parsing arguments from JSON using Gson. */\n");
        body.append("    public static Object execute(").append(model.wrapperName()).append(" context, String toolName, JsonObject args) {\n");
        body.append("        switch (toolName) {\n");

        for (WrapperMethod method : model.methods()) {
            String uniqueToolName = toolNames.get(method);
            body.append("            case \"").append(uniqueToolName).append("\": {\n");

            StringBuilder callParams = new StringBuilder();
            for (int i = 0; i < method.params().size(); i++) {
                WrapperParam param = method.params().get(i);
                String simpleParamType = registry.getSimpleName(param.typeFqn());
                addImportIfNeeded(imports, param.typeFqn());

                body.append("                if (!args.has(\"").append(param.name()).append("\")) throw new IllegalArgumentException(\"Missing argument: ").append(param.name()).append("\");\n");
                body.append("                ").append(simpleParamType).append(" p_").append(param.name()).append(" = GSON.fromJson(args.get(\"").append(param.name()).append("\"), ").append(simpleParamType).append(".class);\n");

                callParams.append("p_").append(param.name());
                if (i < method.params().size() - 1) callParams.append(", ");
            }

            body.append("                ");
            if (!method.returnTypeFqn().equals("void")) {
                body.append("Object result = context.").append(method.name()).append("(").append(callParams).append(");\n");
                body.append("                return result != null ? GSON.toJsonTree(result) : \"Success\";\n");
            } else {
                body.append("context.").append(method.name()).append("(").append(callParams).append(");\n");
                body.append("                return \"Success\";\n");
            }
            body.append("            }\n");
        }

        body.append("        }\n");
        body.append("        throw new IllegalArgumentException(\"Unknown MCP Tool: \" + toolName);\n");
        body.append("    }\n");
        body.append("}\n");

        StringBuilder file = new StringBuilder();
        file.append("package ").append(model.wrapperPackage()).append(";\n\n");
        for (String imp : imports) file.append("import ").append(imp).append(";\n");
        if (!imports.isEmpty()) file.append("\n");
        file.append(body);

        return file.toString();
    }

    private void addImportIfNeeded(Set<String> imports, String fqn) {
        String clean = registry.stripAnnotations(fqn).replaceAll("<.*>", "");
        if (!clean.startsWith("java.lang.") && clean.contains(".")) {
            imports.add(clean);
        }
    }

    private String javaToMcpJsonType(String fqnType) {
        String clean = registry.stripAnnotations(fqnType).replaceAll("<.*>", "");
        return switch (clean) {
            case "int", "double", "float", "long", "short", "byte" -> "number";
            case "boolean" -> "boolean";
            case "java.lang.String" -> "string";
            default -> "object";
        };
    }
}