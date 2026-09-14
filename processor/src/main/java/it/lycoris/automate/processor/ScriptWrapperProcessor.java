package it.lycoris.automate.processor;

import it.lycoris.automate.processor.annotation.*;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.annotation.processing.SupportedSourceVersion;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.*;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.MirroredTypeException;
import javax.lang.model.type.TypeMirror;
import javax.tools.Diagnostic;
import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.Writer;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@SupportedAnnotationTypes({
        "it.lycoris.automate.processor.annotation.ScriptWrapper",
        "it.lycoris.automate.processor.annotation.ScriptGlobal",
        "it.lycoris.automate.processor.annotation.ExternalType",
        "it.lycoris.automate.processor.annotation.ExternalTypes",
        "it.lycoris.automate.processor.annotation.ScriptEvent",
        "it.lycoris.automate.processor.annotation.ScriptEvents"
})
@SupportedSourceVersion(SourceVersion.RELEASE_25)
public class ScriptWrapperProcessor extends AbstractProcessor {
    private static final Pattern FQN_PATTERN = Pattern.compile("([a-zA-Z_$][a-zA-Z\\d_$]*\\.)+[a-zA-Z_$][a-zA-Z\\d_$]*");
    private final Map<String, String> externalTypeMappings = new HashMap<>();
    private final StringBuilder externalTsDefinitions = new StringBuilder();
    private final List<GlobalRegistryEntry> globalEntries = new ArrayList<>();

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        if (annotations.isEmpty()) return false;

        StringBuilder tsInterfaces = new StringBuilder();
        StringBuilder tsGlobals = new StringBuilder();
        externalTypeMappings.clear();
        externalTsDefinitions.setLength(0);
        globalEntries.clear();

        collectExternalTypes(roundEnv);
        processScriptEvents(roundEnv, tsInterfaces, tsGlobals);
        tsInterfaces.append(externalTsDefinitions);

        // Process @ScriptGlobal (TS Only + Registry Accumulation)
        for (Element element : roundEnv.getElementsAnnotatedWith(ScriptGlobal.class)) {
            try {
                ScriptGlobal ann = element.getAnnotation(ScriptGlobal.class);
                if (ann != null) {
                    WrapperClass model = buildClassModel((TypeElement) element);

                    tsInterfaces.append(generateTsInterface(model));
                    tsGlobals.append("declare const ").append(ann.value()).append(": ").append(model.wrapperName).append(";\n");

                    globalEntries.add(new GlobalRegistryEntry(ann.value(), model.originalFqn));
                }
            } catch (Exception e) {
                processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, "Failed to process @ScriptGlobal: " + e.getMessage());
            }
        }

        // Process @ScriptWrapper (JAVA + MCP + TS)
        for (Element element : roundEnv.getElementsAnnotatedWith(ScriptWrapper.class)) {
            try {
                WrapperClass model = buildClassModel((TypeElement) element);

                saveJavaFile(model.wrapperPackage, model.wrapperName, generateJavaCode(model));
                saveJavaFile(model.wrapperPackage, model.wrapperName + "McpAdapter", generateMcpAdapterCode(model));

                tsInterfaces.append(generateTsInterface(model));
            } catch (Exception e) {
                processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, "Failed to generate script wrapper: " + e.getMessage());
            }
        }

        if (!globalEntries.isEmpty()) {
            try {
                saveJavaFile("it.lycoris.automate.script.api", "AutomateGlobalsRegistry", generateGlobalsRegistryCode());
            } catch (Exception e) {
                processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, "Failed to save AutomateGlobalsRegistry: " + e.getMessage());
            }
        }

        try {
            saveTsFile(tsInterfaces.toString(), tsGlobals.toString());
        } catch (Exception e) {
            processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, "Failed to save api.d.ts: " + e.getMessage());
        }

        return true;
    }

    /* ==== UTILS ==== */

    private String stripAnnotations(String typeString) {
        return typeString.replaceAll("@[\\w.]+(?:\\([^)]*\\))?\\s*", "");
    }

    /* ==== DYNAMIC EXTERNAL TYPES ==== */

    private void collectExternalTypes(RoundEnvironment roundEnv) {
        for (Element element : roundEnv.getElementsAnnotatedWith(ExternalType.class)) {
            ExternalType ann = element.getAnnotation(ExternalType.class);
            if (ann != null) processDynamicExternalType(ann);
        }

        for (Element element : roundEnv.getElementsAnnotatedWith(ExternalTypes.class)) {
            ExternalTypes ann = element.getAnnotation(ExternalTypes.class);

            if (ann != null) {
                for (ExternalType type : ann.value()) {
                    processDynamicExternalType(type);
                }
            }
        }
    }

    private void processDynamicExternalType(ExternalType ann) {
        // Extract Target Type via MirroredTypeException trick

        TypeMirror targetTypeMirror = null;
        try {
            ann.target();
        } catch (MirroredTypeException e) {
            targetTypeMirror = e.getTypeMirror();
        }

        TypeElement targetElement = (TypeElement) processingEnv.getTypeUtils().asElement(targetTypeMirror);
        if (targetElement == null) return;

        String tsName = targetElement.getSimpleName().toString();
        externalTypeMappings.put(targetElement.getQualifiedName().toString(), tsName);

        // Normalize Blacklist (remove all whitespaces)

        Set<String> blacklist = new HashSet<>();
        for (String ex : ann.exclude()) {
            blacklist.add(ex.replaceAll("\\s+", ""));
        }

        // Normalize Descriptions Map

        Map<String, String> descMap = new HashMap<>();
        for (String desc : ann.descriptions()) {
            String[] parts = desc.split(":", 2);

            if (parts.length == 2) descMap.put(parts[0].replaceAll("\\s+", ""), parts[1].trim());
        }

        // Generate TS Interface by inspecting the external class
        externalTsDefinitions.append("declare interface ").append(tsName).append(" {\n");

        for (Element enclosed : targetElement.getEnclosedElements()) {
            if (enclosed.getModifiers().contains(Modifier.STATIC)) continue;
            if (!enclosed.getModifiers().contains(Modifier.PUBLIC)) continue;
            if (enclosed.getKind() == ElementKind.CONSTRUCTOR) continue;

            String name = enclosed.getSimpleName().toString();
            String signature = getElementSignature(enclosed);

            // Filter out if exact signature or base name is blacklisted
            if (blacklist.contains(signature) || blacklist.contains(name)) continue;

            // Prioritize exact signature, fallback to base name
            String tsDescription = descMap.getOrDefault(signature, descMap.getOrDefault(name, ""));

            if (!tsDescription.isEmpty()) externalTsDefinitions.append("    /** ").append(tsDescription).append(" */\n");

            if (enclosed.getKind() == ElementKind.FIELD) {
                VariableElement field = (VariableElement) enclosed;
                boolean isFinal = enclosed.getModifiers().contains(Modifier.FINAL);

                String cleanType = stripAnnotations(field.asType().toString());

                externalTsDefinitions.append("    ");
                if (isFinal) externalTsDefinitions.append("readonly ");
                externalTsDefinitions.append(name)
                        .append(": ")
                        .append(javaToTsType(cleanType)).append(";\n");
            } else if (enclosed.getKind() == ElementKind.METHOD) {
                ExecutableElement method = (ExecutableElement) enclosed;
                externalTsDefinitions.append("    ").append(name).append("(");

                boolean first = true;
                for (VariableElement param : method.getParameters()) {
                    if (!first) externalTsDefinitions.append(", ");

                    String cleanParamType = stripAnnotations(param.asType().toString());

                    externalTsDefinitions.append(param.getSimpleName())
                            .append(": ")
                            .append(javaToTsType(cleanParamType));
                    first = false;
                }

                String cleanReturnType = stripAnnotations(method.getReturnType().toString());

                externalTsDefinitions.append("): ")
                        .append(javaToTsType(cleanReturnType))
                        .append(";\n");
            }
        }

        externalTsDefinitions.append("}\n\n");
    }

    private String getElementSignature(Element enclosed) {
        String name = enclosed.getSimpleName().toString();

        if (enclosed.getKind() == ElementKind.FIELD) {
            return name;
        } else if (enclosed.getKind() == ElementKind.METHOD) {
            ExecutableElement method = (ExecutableElement) enclosed;
            StringBuilder sig = new StringBuilder(name).append("(");

            boolean first = true;
            for (VariableElement param : method.getParameters()) {
                if (!first) sig.append(",");

                String fullType = stripAnnotations(param.asType().toString());
                String simpleType = fullType.substring(fullType.lastIndexOf('.') + 1);

                // Strip generics (e.g., List<String> -> List)

                int genericIdx = simpleType.indexOf('<');
                if (genericIdx != -1) simpleType = simpleType.substring(0, genericIdx);

                sig.append(simpleType);
                first = false;
            }

            sig.append(")");
            return sig.toString();
        }

        return name;
    }

    /* ==== WRAPPER DATA EXTRACTION ==== */

    /* === GLOBALS REGISTRY GENERATION === */

    private String generateGlobalsRegistryCode() {
        StringBuilder body = new StringBuilder();
        body.append("package it.lycoris.automate.script.api;\n\n");
        body.append("import org.mozilla.javascript.Context;\n");
        body.append("import org.mozilla.javascript.Scriptable;\n");
        body.append("import org.mozilla.javascript.ScriptableObject;\n\n");

        body.append("/** AUTO-GENERATED GLOBALS REGISTRY. DO NOT MODIFY. */\n");
        body.append("public class AutomateGlobalsRegistry {\n\n");
        body.append("    public static void registerAll(Scriptable sharedScope) {\n");

        for (GlobalRegistryEntry entry : globalEntries) {
            String objName = "obj" + entry.variableName.substring(0, 1).toUpperCase() + entry.variableName.substring(1);

            body.append("        Object ")
                    .append(objName)
                    .append(" = Context.javaToJS(new ")
                    .append(entry.originalFqn)
                    .append("(), sharedScope);\n");
            body.append("        ScriptableObject.putProperty(sharedScope, \"")
                    .append(entry.variableName)
                    .append("\", ")
                    .append(objName)
                    .append(");\n");
        }

        body.append("    }\n");
        body.append("}\n");

        return body.toString();
    }

    private WrapperClass buildClassModel(TypeElement clazz) throws Exception {
        String wrapperName = clazz.getSimpleName().toString();

        ScriptWrapper wrapperAnn = clazz.getAnnotation(ScriptWrapper.class);
        ScriptGlobal globalAnn = clazz.getAnnotation(ScriptGlobal.class);

        if (wrapperAnn == null && globalAnn == null) throw new Exception("Missing @ScriptWrapper or @ScriptGlobal");

        if (wrapperAnn != null) {
            wrapperName = wrapperAnn.value();
            if (wrapperName.isBlank()) wrapperName = clazz.getSimpleName() + "Api";
        }

        WrapperClass model = new WrapperClass(
                "it.lycoris.automate.script.api",
                wrapperName,
                clazz.getQualifiedName().toString(),
                clazz.getSimpleName().toString()
        );

        for (Element enclosed : clazz.getEnclosedElements()) {
            if (enclosed.getKind() == ElementKind.CONSTRUCTOR) continue;
            if (enclosed.getModifiers().contains(Modifier.STATIC)) continue;

            ScriptExposed exposedAnn = enclosed.getAnnotation(ScriptExposed.class);
            boolean isPublic = enclosed.getModifiers().contains(Modifier.PUBLIC);

            if (exposedAnn != null && !exposedAnn.exposed()) continue;
            if (!isPublic) continue;

            String tsDescription = exposedAnn != null ? exposedAnn.tsDescription() : "";

            if (enclosed.getKind() == ElementKind.FIELD) {
                VariableElement field = (VariableElement) enclosed;
                String cleanType = stripAnnotations(field.asType().toString());

                model.fields.add(new WrapperField(
                        field.getSimpleName().toString(),
                        cleanType,
                        tsDescription,
                        enclosed.getModifiers().contains(Modifier.FINAL)
                ));
            } else if (enclosed.getKind() == ElementKind.METHOD) {
                ExecutableElement method = (ExecutableElement) enclosed;
                List<WrapperParam> params = new ArrayList<>();

                for (VariableElement param : method.getParameters()) {
                    String cleanParamType = stripAnnotations(param.asType().toString());
                    params.add(new WrapperParam(param.getSimpleName().toString(), cleanParamType));
                }

                String cleanReturnType = stripAnnotations(method.getReturnType().toString());

                model.methods.add(new WrapperMethod(
                        method.getSimpleName().toString(),
                        cleanReturnType,
                        tsDescription,
                        params
                ));
            }
        }

        return model;
    }

    /* ==== JAVA CODE GENERATION ==== */

    private String generateJavaCode(WrapperClass model) {
        StringBuilder body = new StringBuilder();
        Set<String> imports = new TreeSet<>();

        imports.add(model.originalFqn);

        body.append("/** AUTO-GENERATED CLASS. DO NOT MODIFY. */\n");
        body.append("public class ").append(model.wrapperName).append(" {\n");
        body.append("    private final ").append(model.originalSimpleName).append(" instance;\n\n");

        body.append("    public ").append(model.wrapperName).append("(").append(model.originalSimpleName).append(" instance) {\n");
        body.append("        this.instance = instance;\n");
        body.append("    }\n\n");

        body.append("    public ").append(model.originalSimpleName).append(" getRawNpc() {\n");
        body.append("        return this.instance;\n");
        body.append("    }\n\n");

        // Fields

        for (WrapperField field : model.fields) {
            String simpleType = simplifyType(field.typeFqn, imports);
            String capitalizedName = field.name.substring(0, 1).toUpperCase() + field.name.substring(1);

            body.append("    public ").append(simpleType).append(" get").append(capitalizedName).append("() {\n");
            body.append("        return this.instance.").append(field.name).append(";\n");
            body.append("    }\n\n");

            if (!field.isFinal) {
                body.append("    public void set").append(capitalizedName).append("(").append(simpleType).append(" value) {\n");
                body.append("        this.instance.").append(field.name).append(" = value;\n");
                body.append("    }\n\n");
            }
        }

        // Methods

        for (WrapperMethod method : model.methods) {
            String simpleReturnType = simplifyType(method.returnTypeFqn, imports);

            StringBuilder paramDef = new StringBuilder();
            StringBuilder paramCall = new StringBuilder();

            for (int i = 0; i < method.params.size(); i++) {
                WrapperParam param = method.params.get(i);
                String simpleParamType = simplifyType(param.typeFqn, imports);

                paramDef.append(simpleParamType).append(" ").append(param.name);
                paramCall.append(param.name);

                if (i < method.params.size() - 1) {
                    paramDef.append(", ");
                    paramCall.append(", ");
                }
            }

            body.append("    public ").append(simpleReturnType).append(" ").append(method.name).append("(").append(paramDef).append(") {\n");
            body.append("        ");
            if (!simpleReturnType.equals("void")) body.append("return ");
            body.append("this.instance.").append(method.name).append("(").append(paramCall).append(");\n");
            body.append("    }\n\n");
        }

        body.append("}\n");

        StringBuilder file = new StringBuilder();
        file.append("package ").append(model.wrapperPackage).append(";\n\n");

        for (String imp : imports) {
            file.append("import ").append(imp).append(";\n");
        }

        if (!imports.isEmpty()) file.append("\n");

        file.append(body);
        return file.toString();
    }

    private String simplifyType(String fqn, Set<String> imports) {
        Matcher m = FQN_PATTERN.matcher(fqn);
        StringBuilder sb = new StringBuilder();

        while (m.find()) {
            String match = m.group();
            if (!match.startsWith("java.lang.")) imports.add(match);

            String simpleName = match.substring(match.lastIndexOf('.') + 1);
            m.appendReplacement(sb, simpleName);
        }

        m.appendTail(sb);
        return sb.toString();
    }

    /* ==== TYPESCRIPT CODE GENERATION ==== */

    private String generateTsInterface(WrapperClass model) {
        StringBuilder ts = new StringBuilder();

        ts.append("declare interface ").append(model.wrapperName).append(" {\n");

        for (WrapperField field : model.fields) {
            if (!field.tsDescription.isEmpty()) ts.append("    /** ").append(field.tsDescription).append(" */\n");
            ts.append("    ");
            if (field.isFinal) ts.append("readonly ");
            ts.append(field.name).append(": ").append(javaToTsType(field.typeFqn)).append(";\n");
        }

        for (WrapperMethod method : model.methods) {
            if (!method.tsDescription.isEmpty()) ts.append("    /**\n     * ").append(method.tsDescription).append("\n     */\n");
            ts.append("    ").append(method.name).append("(");

            for (int i = 0; i < method.params.size(); i++) {
                WrapperParam param = method.params.get(i);
                ts.append(param.name).append(": ").append(javaToTsType(param.typeFqn));
                if (i < method.params.size() - 1) ts.append(", ");
            }

            ts.append("): ").append(javaToTsType(method.returnTypeFqn)).append(";\n");
        }

        ts.append("}\n\n");
        return ts.toString();
    }

    private String javaToTsType(String fqnType) {
        if (externalTypeMappings.containsKey(fqnType)) return externalTypeMappings.get(fqnType);

        return switch (fqnType) {
            case "int", "double", "float", "long", "short", "byte" -> "number";
            case "boolean" -> "boolean";
            case "void" -> "void";
            case "java.lang.String" -> "string";
            default -> "any";
        };
    }

    /* ==== MCP ADAPTER CODE GENERATION ==== */
    private String generateMcpAdapterCode(WrapperClass model) {
        StringBuilder body = new StringBuilder();
        Set<String> imports = new TreeSet<>();

        imports.add("com.google.gson.Gson");
        imports.add("com.google.gson.JsonArray");
        imports.add("com.google.gson.JsonObject");
        imports.add(model.originalFqn);

        body.append("/** AUTO-GENERATED MCP ADAPTER. DO NOT MODIFY. */\n");
        body.append("public class ").append(model.wrapperName).append("McpAdapter {\n\n");

        body.append("    private static final Gson GSON = new Gson();\n\n");

        // Pre-compute unique tool names to handle method overloading (e.g., npc_lookAt, npc_lookAt_2)
        Map<String, Integer> methodCounts = new HashMap<>();
        Map<WrapperMethod, String> toolNames = new HashMap<>();

        for (WrapperMethod method : model.methods) {
            String baseName = "npc_" + method.name;
            int count = methodCounts.getOrDefault(baseName, 0) + 1;
            methodCounts.put(baseName, count);

            String uniqueName = count == 1 ? baseName : baseName + "_" + count;
            toolNames.put(method, uniqueName);
        }

        // Generate getTools()
        body.append("    /** Returns the JSON Schema definition for all supported MCP Tools. */\n");
        body.append("    public static JsonArray getTools() {\n");
        body.append("        JsonArray tools = new JsonArray();\n");

        for (WrapperMethod method : model.methods) {
            String uniqueToolName = toolNames.get(method);

            body.append("        {\n");
            body.append("            JsonObject tool = new JsonObject();\n");
            body.append("            tool.addProperty(\"name\", \"").append(uniqueToolName).append("\");\n");

            String safeDesc = method.tsDescription.isEmpty() ? "Executes " + method.name : method.tsDescription.replace("\"", "\\\"");
            body.append("            tool.addProperty(\"description\", \"").append(safeDesc).append("\");\n");

            body.append("            JsonObject schema = new JsonObject();\n");
            body.append("            schema.addProperty(\"type\", \"object\");\n");

            body.append("            JsonObject props = new JsonObject();\n");
            body.append("            JsonArray required = new JsonArray();\n");

            for (WrapperParam param : method.params) {
                String mcpType = javaToMcpJsonType(param.typeFqn);
                body.append("            JsonObject p_").append(param.name).append(" = new JsonObject();\n");
                body.append("            p_").append(param.name).append(".addProperty(\"type\", \"").append(mcpType).append("\");\n");
                body.append("            props.add(\"").append(param.name).append("\", p_").append(param.name).append(");\n");
                body.append("            required.add(\"").append(param.name).append("\");\n");
            }

            body.append("            schema.add(\"properties\", props);\n");
            body.append("            schema.add(\"required\", required);\n");
            body.append("            tool.add(\"inputSchema\", schema);\n");
            body.append("            tools.add(tool);\n");
            body.append("        }\n");
        }

        body.append("        return tools;\n");
        body.append("    }\n\n");

        // Generate execute()
        body.append("    /** Executes the tool matching the given name, parsing arguments from JSON using Gson. */\n");
        body.append("    public static Object execute(").append(model.wrapperName).append(" context, String toolName, JsonObject args) {\n");
        body.append("        switch (toolName) {\n");

        for (WrapperMethod method : model.methods) {
            String uniqueToolName = toolNames.get(method);
            body.append("            case \"").append(uniqueToolName).append("\": {\n");

            StringBuilder callParams = new StringBuilder();
            for (int i = 0; i < method.params.size(); i++) {
                WrapperParam param = method.params.get(i);

                String rawTypeFqn = param.typeFqn.replaceAll("<.*>", "");
                String simpleParamType = simplifyType(rawTypeFqn, imports);

                body.append("                if (!args.has(\"").append(param.name).append("\")) throw new IllegalArgumentException(\"Missing argument: ").append(param.name).append("\");\n");
                body.append("                ").append(simpleParamType).append(" p_").append(param.name).append(" = GSON.fromJson(args.get(\"").append(param.name).append("\"), ").append(simpleParamType).append(".class);\n");

                callParams.append("p_").append(param.name);
                if (i < method.params.size() - 1) callParams.append(", ");
            }

            body.append("                ");
            if (!method.returnTypeFqn.equals("void")) {
                body.append("Object result = context.").append(method.name).append("(").append(callParams).append(");\n");
                body.append("                return result != null ? GSON.toJsonTree(result) : \"Success\";\n");
            } else {
                body.append("context.").append(method.name).append("(").append(callParams).append(");\n");
                body.append("                return \"Success\";\n");
            }
            body.append("            }\n");
        }

        body.append("        }\n");
        body.append("        throw new IllegalArgumentException(\"Unknown MCP Tool: \" + toolName);\n");
        body.append("    }\n");
        body.append("}\n");

        StringBuilder file = new StringBuilder();
        file.append("package ").append(model.wrapperPackage).append(";\n\n");
        for (String imp : imports) file.append("import ").append(imp).append(";\n");
        if (!imports.isEmpty()) file.append("\n");
        file.append(body);

        return file.toString();
    }

    private String javaToMcpJsonType(String fqnType) {
        return switch (fqnType) {
            case "int", "double", "float", "long", "short", "byte" -> "number";
            case "boolean" -> "boolean";
            case "java.lang.String" -> "string";
            default -> "object";
        };
    }

    /* ==== FILE WRITING ==== */

    private void saveJavaFile(String pkg, String className, String content) throws Exception {
        try (Writer writer = processingEnv.getFiler().createSourceFile(pkg + "." + className).openWriter()) {
            writer.write(content);
        }
    }

    private void saveTsFile(String interfaces, String globals) throws Exception {
        File tsFile = new File("src/main/resources/api.d.ts");
        tsFile.getParentFile().mkdirs();

        try (PrintWriter writer = new PrintWriter(new FileWriter(tsFile))) {
            writer.print("// AUTO-GENERATED TYPESCRIPT DEFINITIONS. DO NOT MODIFY.\n\n");
            writer.print(interfaces);
            writer.print("\n");
            writer.print(globals);
        }
    }

    /* ==== SCRIPT EVENTS GENERATION ==== */

    private void processScriptEvents(RoundEnvironment roundEnv, StringBuilder tsInterfaces, StringBuilder tsGlobals) {
        List<TypeMirror> eventClasses = new ArrayList<>();

        for (Element element : roundEnv.getElementsAnnotatedWith(ScriptEvent.class)) {
            try {
                element.getAnnotation(ScriptEvent.class).value();
            } catch (MirroredTypeException e) {
                eventClasses.add(e.getTypeMirror());
            }
        }

        for (Element element : roundEnv.getElementsAnnotatedWith(ScriptEvents.class)) {
            ScriptEvents scriptEventsAnn = element.getAnnotation(ScriptEvents.class);
            if (scriptEventsAnn == null) continue;

            for (ScriptEvent ann : scriptEventsAnn.value()) {
                try {
                    ann.value();
                } catch (MirroredTypeException e) {
                    eventClasses.add(e.getTypeMirror());
                }
            }
        }

        if (eventClasses.isEmpty()) return;

        StringBuilder javaBody = new StringBuilder();
        javaBody.append("/** AUTO-GENERATED EVENTS API. DO NOT MODIFY. */\n");
        javaBody.append("public class AutomateEventsApi {\n\n");

        tsInterfaces.append("declare interface AutomateEventsApi {\n");

        Set<String> imports = new TreeSet<>();

        for (TypeMirror tm : eventClasses) {
            TypeElement classElement = (TypeElement) processingEnv.getTypeUtils().asElement(tm);
            if (classElement == null) continue;

            imports.add(classElement.getQualifiedName().toString());

            for (Element enclosed : classElement.getEnclosedElements()) {
                // Find all public static Event<?> fields
                if (enclosed.getKind() == ElementKind.FIELD && enclosed.getModifiers().contains(Modifier.STATIC)) {
                    String typeStr = enclosed.asType().toString();

                    if (typeStr.startsWith("net.fabricmc.fabric.api.event.Event<")) {
                        DeclaredType declaredType = (DeclaredType) enclosed.asType();
                        TypeMirror listenerType = declaredType.getTypeArguments().getFirst();
                        String listenerFqn = stripAnnotations(listenerType.toString());

                        String fieldName = enclosed.getSimpleName().toString(); // e.g. START_SERVER_TICK
                        String methodName = "on" + toCamelCase(fieldName); // e.g. onStartServerTick

                        // Java Generation

                        String simpleListener = simplifyType(listenerFqn, imports);
                        javaBody.append("    public void ").append(methodName).append("(").append(simpleListener).append(" callback) {\n");
                        javaBody.append("        ").append(classElement.getSimpleName()).append(".").append(fieldName).append(".register(callback);\n");
                        javaBody.append("    }\n\n");

                        // TypeScript Generation

                        String tsCallbackSig = "(...args: any[]) => void";
                        TypeElement listenerElement = (TypeElement) processingEnv.getTypeUtils().asElement(listenerType);

                        if (listenerElement != null) {
                            for (Element meth : listenerElement.getEnclosedElements()) {
                                if (meth.getKind() == ElementKind.METHOD && !meth.getModifiers().contains(Modifier.DEFAULT) && !meth.getModifiers().contains(Modifier.STATIC)) {
                                    ExecutableElement sam = (ExecutableElement) meth;
                                    StringBuilder sig = new StringBuilder("(");
                                    boolean first = true;

                                    for (VariableElement p : sam.getParameters()) {
                                        if (!first) sig.append(", ");
                                        sig.append(p.getSimpleName()).append(": ").append(javaToTsType(stripAnnotations(p.asType().toString())));
                                        first = false;
                                    }

                                    sig.append(") => ").append(javaToTsType(stripAnnotations(sam.getReturnType().toString())));
                                    tsCallbackSig = sig.toString();
                                    break;
                                }
                            }
                        }

                        tsInterfaces.append("    /** Listens to Fabric's ").append(fieldName).append(" */\n");
                        tsInterfaces.append("    ").append(methodName).append("(callback: ").append(tsCallbackSig).append("): void;\n");
                    }
                }
            }
        }

        javaBody.append("}\n");
        tsInterfaces.append("}\n\n");

        // Export the global variable for TS
        tsGlobals.append("declare const events: AutomateEventsApi;\n");

        // Save the Java File
        StringBuilder javaFile = new StringBuilder();
        javaFile.append("package it.lycoris.automate.script.api;\n\n");
        for (String imp : imports) javaFile.append("import ").append(imp).append(";\n");
        javaFile.append("\n").append(javaBody);

        try {
            saveJavaFile("it.lycoris.automate.script.api", "AutomateEventsApi", javaFile.toString());
        } catch (Exception e) {
            processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, "Failed to save AutomateEventsApi: " + e.getMessage());
        }

        globalEntries.add(new GlobalRegistryEntry("events", "it.lycoris.automate.script.api.AutomateEventsApi"));
    }

    private String toCamelCase(String snakeCase) {
        String[] parts = snakeCase.split("_");
        StringBuilder camelCase = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            camelCase.append(part.substring(0, 1).toUpperCase()).append(part.substring(1).toLowerCase());
        }
        return camelCase.toString();
    }

    /* ==== DATA MODELS ==== */

    private record WrapperClass(String wrapperPackage, String wrapperName, String originalFqn, String originalSimpleName, List<WrapperField> fields, List<WrapperMethod> methods) {
        public WrapperClass(String wrapperPackage, String wrapperName, String originalFqn, String originalSimpleName) {
            this(wrapperPackage, wrapperName, originalFqn, originalSimpleName, new ArrayList<>(), new ArrayList<>());
        }
    }

    private record WrapperField(String name, String typeFqn, String tsDescription, boolean isFinal) {
    }

    private record WrapperMethod(String name, String returnTypeFqn, String tsDescription, List<WrapperParam> params) {
    }

    private record WrapperParam(String name, String typeFqn) {
    }

    private record GlobalRegistryEntry(String variableName, String originalFqn) {
    }
}