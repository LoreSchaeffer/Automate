package it.lycoris.automate.processor.generator;

import it.lycoris.automate.processor.model.WrapperClass;
import it.lycoris.automate.processor.model.WrapperMethod;
import it.lycoris.automate.processor.model.WrapperParam;
import it.lycoris.automate.processor.registry.TypeRegistry;
import it.lycoris.automate.processor.util.DocUtils;
import it.lycoris.automate.processor.util.ImportCollector;
import it.lycoris.automate.processor.util.TypeUtils;

import javax.lang.model.type.TypeMirror;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Handles the generation of the MCP (Model Context Protocol) Adapter classes.
 * <p>
 * For every {@code @ScriptWrapper}, this generator emits an adapter class that acts as a bridge
 * between an AI Agent's LLM outputs (JSON) and the native Java proxy execution.
 */
public class McpGenerator {
    private final TypeRegistry registry;

    /**
     * Initializes the McpGenerator.
     *
     * @param registry The active TypeRegistry.
     */
    public McpGenerator(TypeRegistry registry) {
        if (registry == null) throw new IllegalArgumentException("TypeRegistry cannot be null");
        this.registry = registry;
    }

    /**
     * Generates the complete MCP Adapter class for a given wrapper model.
     *
     * @param model The fully parsed wrapper model.
     * @return The complete Java source string.
     */
    public String generateAdapter(WrapperClass model) {
        StringBuilder body = new StringBuilder();
        ImportCollector imports = new ImportCollector();

        imports.addRaw("com.google.gson.Gson");
        imports.addRaw("com.google.gson.JsonArray");
        imports.addRaw("com.google.gson.JsonObject");
        imports.addRaw(model.originalFqn());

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
            String safeDesc = DocUtils.sanitizeForJavaString(rawDesc);

            body.append("            tool.addProperty(\"description\", \"").append(safeDesc).append("\");\n");

            body.append("            JsonObject schema = new JsonObject();\n");
            body.append("            schema.addProperty(\"type\", \"object\");\n");
            body.append("            JsonObject props = new JsonObject();\n");
            body.append("            JsonArray required = new JsonArray();\n");

            for (WrapperParam param : method.params()) {
                body.append("            JsonObject p_").append(param.name()).append(" = new JsonObject();\n");

                if (registry.isEnum(param.type())) {
                    body.append("            p_").append(param.name()).append(".addProperty(\"type\", \"string\");\n");
                    body.append("            JsonArray enumArray_").append(param.name()).append(" = new JsonArray();\n");

                    List<String> constants = registry.getEnumConstants(param.type());
                    if (constants != null) {
                        for (String constant : constants) {
                            body.append("            enumArray_").append(param.name()).append(".add(\"").append(constant).append("\");\n");
                        }
                    }
                    body.append("            p_").append(param.name()).append(".add(\"enum\", enumArray_").append(param.name()).append(");\n");
                } else {
                    String mcpType = javaToMcpJsonType(param.type());
                    body.append("            p_").append(param.name()).append(".addProperty(\"type\", \"").append(mcpType).append("\");\n");
                }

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

                String fqn = TypeUtils.getFqn(param.type());
                imports.add(fqn);
                String simpleParamType = TypeUtils.getSimpleName(param.type()) + TypeUtils.getArraySuffix(param.type());

                body.append("                if (!args.has(\"").append(param.name()).append("\")) throw new IllegalArgumentException(\"Missing argument: ").append(param.name()).append("\");\n");
                body.append("                ").append(simpleParamType).append(" p_").append(param.name()).append(" = GSON.fromJson(args.get(\"").append(param.name()).append("\"), ").append(simpleParamType).append(".class);\n");

                callParams.append("p_").append(param.name());
                if (i < method.params().size() - 1) callParams.append(", ");
            }

            body.append("                ");
            if (!TypeUtils.getFqn(method.returnType()).equals("void")) {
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

        return "package " + model.wrapperPackage() + ";\n\n" +
                imports.render() +
                body;
    }

    /**
     * Maps an AST TypeMirror to a fundamental JSON schema data type.
     *
     * @param typeMirror The AST TypeMirror.
     * @return The corresponding JSON schema type string ("number", "boolean", "string", "array", or "object").
     */
    private String javaToMcpJsonType(TypeMirror typeMirror) {
        if (TypeUtils.getArrayDimensions(typeMirror) > 0) return "array";

        String baseFqn = TypeUtils.getFqn(typeMirror);
        return switch (baseFqn) {
            case "int", "double", "float", "long", "short", "byte" -> "number";
            case "boolean" -> "boolean";
            case "java.lang.String" -> "string";
            default -> "object";
        };
    }
}