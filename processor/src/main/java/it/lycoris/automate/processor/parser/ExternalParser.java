package it.lycoris.automate.processor.parser;

import it.lycoris.automate.processor.ProcessorContext;
import it.lycoris.automate.processor.model.ExternalTypeDefinition;
import it.lycoris.automate.processor.registry.TypeRegistry;
import it.lycoris.automate.processor.util.DocUtils;
import it.lycoris.automate.processor.util.TypeUtils;

import javax.lang.model.element.*;
import javax.lang.model.type.TypeMirror;
import java.util.*;

/**
 * Handles the generation of TypeScript definitions for native Java classes, both manual
 * (via JSON export definitions) and automatic (via the Auto-Queue mechanism).
 * <p>
 * Used in Phase 2 for explicit definitions (respecting blacklists and custom descriptions),
 * and in Phase 5 to resolve "Ghost Types" discovered by the Auto-Queue.
 */
public class ExternalParser {
    private final TypeRegistry registry;
    private final Map<String, Set<String>> blockedMembers = new HashMap<>();

    /**
     * Initializes the ExternalParser with a reference to the central TypeRegistry.
     *
     * @param registry The active TypeRegistry.
     */
    public ExternalParser(TypeRegistry registry) {
        if (registry == null) throw new IllegalArgumentException("TypeRegistry cannot be null");
        this.registry = registry;
    }

    /**
     * Returns the accumulated map of blocked members for security registry generation.
     *
     * @return A map where the key is the FQN of the class, and the value is the set of blocked member names.
     */
    public Map<String, Set<String>> getBlockedMembers() {
        return blockedMembers;
    }

    /**
     * Phase 2 Entrypoint: Processes JSON-based export definitions and routes their TypeScript
     * representations into the appropriate categorized output maps.
     *
     * @param definitions     The list of parsed export definitions from JSON files.
     * @param enumOutput      Map to collect generated enum type declarations, keyed by type name.
     * @param interfaceOutput Map to collect generated interface declarations, keyed by type name.
     * @param globalInterfaceOutput Map to collect generated global interface declarations, keyed by type name.
     */
    public void parseAndGenerateTs(List<ExternalTypeDefinition> definitions, Map<String, String> enumOutput, Map<String, String> interfaceOutput, Map<String, String> globalInterfaceOutput) {
        for (ExternalTypeDefinition def : definitions) {
            processDefinition(def, enumOutput, interfaceOutput, globalInterfaceOutput);
        }
    }

    /**
     * Evaluates a single JSON export definition, resolving the target class by FQN
     * and processing its whitelist, blacklist, and custom descriptions.
     *
     * @param def             The parsed export definition.
     * @param enumOutput      Map to collect generated enum type declarations.
     * @param interfaceOutput Map to collect generated interface declarations.
     * @param globalInterfaceOutput Map to collect generated global interface declarations.
     */
    private void processDefinition(ExternalTypeDefinition def, Map<String, String> enumOutput, Map<String, String> interfaceOutput, Map<String, String> globalInterfaceOutput) {
        ProcessorContext context = ProcessorContext.getInstance();

        TypeElement targetElement = context.getElements().getTypeElement(def.getTarget());
        if (targetElement == null) {
            context.logError("Export target type not found on classpath: '" + def.getTarget() + "'.");
            return;
        }

        boolean hasInclude = !def.getInclude().isEmpty();
        Set<String> whitelist = new HashSet<>();
        if (hasInclude) {
            for (String inc : def.getInclude()) whitelist.add(inc.replaceAll("\\s+", ""));
        }

        boolean hasExclude = !def.getExclude().isEmpty();
        Set<String> blacklist = new HashSet<>();
        if (hasExclude) {
            for (String ex : def.getExclude()) blacklist.add(ex.replaceAll("\\s+", ""));
        }

        Map<String, String> descMap = new HashMap<>(def.getDescriptions());

        String tsName = targetElement.getSimpleName().toString();
        String content = generateTsForElement(targetElement, tsName, whitelist, blacklist, hasInclude, hasExclude, descMap);
        
        boolean isGlobal = def.getGlobal() != null && !def.getGlobal().isBlank();
        routeOutput(targetElement, tsName, content, isGlobal, enumOutput, interfaceOutput, globalInterfaceOutput);
    }

    /**
     * Phase 5 Entrypoint: Generates TypeScript definitions for an Auto-Queued type.
     * <p>
     * Because this is an automated "Ghost Type", no blacklist or custom descriptions are applied.
     * The type is emitted as a shallow, one-level-deep representation of the native Java structure.
     *
     * @param targetElement   The AST element of the enqueued type.
     * @param enumOutput      Map to collect generated enum type declarations.
     * @param interfaceOutput Map to collect generated interface declarations.
     */
    public void generateAutoTs(TypeElement targetElement, Map<String, String> enumOutput, Map<String, String> interfaceOutput) {
        String tsName = targetElement.getSimpleName().toString();
        String content = generateTsForElement(targetElement, tsName, Collections.emptySet(), Collections.emptySet(), false, false, Collections.emptyMap());
        routeOutput(targetElement, tsName, content, false, enumOutput, interfaceOutput, null);
    }

    /**
     * Routes generated TypeScript content into the appropriate output map based on the element kind.
     *
     * @param targetElement   The AST element.
     * @param tsName          The TypeScript type name (used as the map key for sorting).
     * @param content         The generated TypeScript block.
     * @param enumOutput      Map for enum declarations.
     * @param interfaceOutput Map for interface declarations.
     * @param globalInterfaceOutput Map for global interface declarations.
     */
    private void routeOutput(TypeElement targetElement, String tsName, String content, boolean isGlobal, Map<String, String> enumOutput, Map<String, String> interfaceOutput, Map<String, String> globalInterfaceOutput) {
        if (targetElement.getKind() == ElementKind.ENUM) {
            enumOutput.put(tsName, content);
        } else if (isGlobal && globalInterfaceOutput != null) {
            globalInterfaceOutput.put(tsName, content);
        } else {
            interfaceOutput.put(tsName, content);
        }
    }

    /**
     * Core emission engine: Iterates through the members of a Java class and generates a TypeScript interface.
     * Also accumulates the effective blocked set for the security registry.
     *
     * @param targetElement The target Java class AST node.
     * @param tsName        The desired TypeScript interface name.
     * @param whitelist     A set of method/field signatures to explicitly include.
     * @param blacklist     A set of method/field signatures to explicitly ignore.
     * @param descMap       A map of custom TSDoc descriptions indexed by method/field signature.
     * @return The fully formed TypeScript block.
     */
    private String generateTsForElement(TypeElement targetElement, String tsName, Set<String> whitelist, Set<String> blacklist, boolean hasWhitelist, boolean hasBlacklist, Map<String, String> descMap) {
        StringBuilder tsDefinitions = new StringBuilder();
        boolean isEnum = targetElement.getKind() == ElementKind.ENUM;

        Set<String> activeBlacklist = new HashSet<>(blacklist);
        if (!hasWhitelist && targetElement.getKind() == ElementKind.RECORD) {
            activeBlacklist.add("hashCode()");
            activeBlacklist.add("equals(Object)");
            activeBlacklist.add("toString()");
            hasBlacklist = true;
        }

        String fqn = targetElement.getQualifiedName().toString();
        Set<String> classBlockedMembers = blockedMembers.computeIfAbsent(fqn, k -> new HashSet<>());

        // Class-level Javadoc
        String classDoc = DocUtils.extractJavadoc(targetElement);
        if (!classDoc.isEmpty()) DocUtils.appendTsDoc(tsDefinitions, "", classDoc);

        // Handle Enumerators: Emit a TypeScript Union Type (e.g., type Mode = "EASY" | "HARD";)
        if (isEnum) {
            List<String> enumConstants = new ArrayList<>();
            for (Element enclosed : targetElement.getEnclosedElements()) {
                if (enclosed.getKind() == ElementKind.ENUM_CONSTANT) {
                    enumConstants.add(enclosed.getSimpleName().toString());
                }
            }

            registry.registerEnum(targetElement.asType(), tsName, enumConstants);

            tsDefinitions.append("declare type ").append(tsName).append(" = ");
            if (enumConstants.isEmpty()) {
                tsDefinitions.append("string;\n\n");
            } else {
                for (int i = 0; i < enumConstants.size(); i++) {
                    tsDefinitions.append("\"").append(enumConstants.get(i)).append("\"");
                    if (i < enumConstants.size() - 1) tsDefinitions.append(" | ");
                }
                tsDefinitions.append(";\n\n");
            }
            return tsDefinitions.toString();
        }

        // Handle standard Classes/Interfaces
        registry.registerExternalType(targetElement.asType(), tsName);
        tsDefinitions.append("declare interface ").append(tsName).append(" {\n");

        for (Element enclosed : targetElement.getEnclosedElements()) {
            if (enclosed.getModifiers().contains(Modifier.STATIC) || !enclosed.getModifiers().contains(Modifier.PUBLIC) || enclosed.getKind() == ElementKind.CONSTRUCTOR) continue;

            String name = enclosed.getSimpleName().toString();
            String signature = getSignature(enclosed);

            if (hasWhitelist) {
                if (!whitelist.contains(signature) && !whitelist.contains(name)) {
                    classBlockedMembers.add(name);
                    continue;
                }
            } else if (hasBlacklist) {
                if (activeBlacklist.contains(signature) || activeBlacklist.contains(name)) {
                    classBlockedMembers.add(name);
                    continue;
                }
            }

            String tsDescription = descMap.getOrDefault(signature, descMap.getOrDefault(name, ""));

            if (tsDescription.isEmpty()) {
                tsDescription = DocUtils.extractJavadoc(enclosed);
            }

            DocUtils.appendTsDoc(tsDefinitions, "    ", tsDescription);

            if (enclosed.getKind() == ElementKind.FIELD) {
                boolean isFinal = enclosed.getModifiers().contains(Modifier.FINAL);
                TypeMirror fieldType = enclosed.asType();

                tsDefinitions.append("    ");
                if (isFinal) tsDefinitions.append("readonly ");
                tsDefinitions.append(name).append(": ").append(registry.getTsType(fieldType)).append(";\n");

            } else if (enclosed.getKind() == ElementKind.METHOD) {
                ExecutableElement method = (ExecutableElement) enclosed;
                tsDefinitions.append("    ").append(name).append("(");

                boolean first = true;
                java.util.Set<String> existingNames = new java.util.HashSet<>();
                for (VariableElement param : method.getParameters()) {
                    if (!first) tsDefinitions.append(", ");
                    TypeMirror paramType = param.asType();
                    String paramName = it.lycoris.automate.processor.util.NamingUtils.generateSemanticParamName(
                            paramType, param.getSimpleName().toString(), existingNames);
                    paramName = it.lycoris.automate.processor.util.NamingUtils.sanitizeTsIdentifier(paramName);
                    tsDefinitions.append(paramName).append(": ").append(registry.getTsType(paramType));
                    first = false;
                }

                TypeMirror returnType = method.getReturnType();
                tsDefinitions.append("): ").append(registry.getTsType(returnType)).append(";\n");
            }
        }

        tsDefinitions.append("}\n\n");
        return tsDefinitions.toString();
    }

    /**
     * Extracts a deterministic method signature (e.g., "getBlockState(BlockPos)") to allow
     * precise exclusion filtering.
     *
     * @param enclosed The AST member element.
     * @return The formatted signature string.
     */
    private String getSignature(Element enclosed) {
        String name = enclosed.getSimpleName().toString();
        if (enclosed.getKind() == ElementKind.FIELD) return name;

        if (enclosed.getKind() == ElementKind.METHOD) {
            ExecutableElement method = (ExecutableElement) enclosed;
            StringBuilder sig = new StringBuilder(name).append("(");
            boolean first = true;

            for (VariableElement param : method.getParameters()) {
                if (!first) sig.append(",");
                sig.append(TypeUtils.getSimpleName(param.asType()));
                first = false;
            }

            sig.append(")");
            return sig.toString();
        }
        return name;
    }
}