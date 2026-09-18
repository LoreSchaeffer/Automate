package it.lycoris.automate.processor.parser;

import it.lycoris.automate.processor.ProcessorContext;
import it.lycoris.automate.processor.annotation.ExternalType;
import it.lycoris.automate.processor.annotation.ExternalTypes;
import it.lycoris.automate.processor.registry.TypeRegistry;
import it.lycoris.automate.processor.util.DocUtils;
import it.lycoris.automate.processor.util.TypeUtils;

import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.element.*;
import javax.lang.model.type.MirroredTypeException;
import javax.lang.model.type.TypeMirror;
import java.util.*;

/**
 * Handles the generation of TypeScript definitions for native Java classes, both manual
 * (via {@code @ExternalType}) and automatic (via the Auto-Queue mechanism).
 * <p>
 * Used in Phase 2 for explicit definitions (respecting blacklists and custom descriptions),
 * and in Phase 7 to resolve "Ghost Types" discovered by the Auto-Queue.
 */
public class ExternalParser {
    private final TypeRegistry registry;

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
     * Phase 2 Entrypoint: Scans for explicit {@code @ExternalType} annotations and generates their TypeScript representations.
     *
     * @param roundEnv The AST round environment.
     * @return The concatenated TypeScript interface block.
     */
    public String parseAndGenerateTs(RoundEnvironment roundEnv) {
        StringBuilder tsDefinitions = new StringBuilder();

        for (Element element : roundEnv.getElementsAnnotatedWith(ExternalType.class)) {
            ExternalType ann = element.getAnnotation(ExternalType.class);
            if (ann != null) processExternalType(ann, tsDefinitions);
        }

        for (Element element : roundEnv.getElementsAnnotatedWith(ExternalTypes.class)) {
            ExternalTypes ann = element.getAnnotation(ExternalTypes.class);
            if (ann == null) continue;

            for (ExternalType type : ann.value()) {
                processExternalType(type, tsDefinitions);
            }
        }

        return tsDefinitions.toString();
    }

    /**
     * Evaluates a single manual {@code @ExternalType} annotation, resolving the target class
     * and processing its explicit blacklist ({@code exclude}) and custom docs ({@code descriptions}).
     *
     * @param ann           The annotation instance.
     * @param tsDefinitions The string builder to append the result to.
     */
    private void processExternalType(ExternalType ann, StringBuilder tsDefinitions) {
        ProcessorContext context = ProcessorContext.getInstance();
        TypeMirror targetTypeMirror = null;

        try {
            ann.target();
        } catch (MirroredTypeException e) {
            targetTypeMirror = e.getTypeMirror();
        }

        TypeElement targetElement = (TypeElement) context.getTypes().asElement(targetTypeMirror);
        if (targetElement == null) return;

        String[] includes = ann.include();
        String[] excludes = ann.exclude();

        if (includes.length > 0 && excludes.length > 0) {
            context.logError("@ExternalType cannot have both 'include' and 'exclude' populated simultaneously.", targetElement);
            return;
        }

        Set<String> whitelist = new HashSet<>();
        for (String inc : includes) whitelist.add(inc.replaceAll("\\s+", ""));

        Set<String> blacklist = new HashSet<>();
        for (String ex : excludes) blacklist.add(ex.replaceAll("\\s+", ""));

        Map<String, String> descMap = new HashMap<>();
        for (String desc : ann.descriptions()) {
            String[] parts = desc.split(":", 2);
            if (parts.length == 2) descMap.put(parts[0].replaceAll("\\s+", ""), parts[1].trim());
        }

        tsDefinitions.append(generateTsForElement(targetElement, targetElement.getSimpleName().toString(), whitelist, blacklist, descMap));
    }

    /**
     * Phase 7 Entrypoint: Generates TypeScript definitions for an Auto-Queued type.
     * <p>
     * Because this is an automated "Ghost Type", no blacklist or custom descriptions are applied.
     * The type is emitted as a shallow, one-level-deep representation of the native Java structure.
     *
     * @param targetElement The AST element of the enqueued type.
     * @return The generated TypeScript definition string.
     */
    public String generateAutoTs(TypeElement targetElement) {
        return generateTsForElement(targetElement, targetElement.getSimpleName().toString(), Collections.emptySet(), Collections.emptySet(), Collections.emptyMap());
    }

    /**
     * Core emission engine: Iterates through the members of a Java class and generates a TypeScript interface.
     *
     * @param targetElement The target Java class AST node.
     * @param tsName        The desired TypeScript interface name.
     * @param whitelist     A set of method/field signatures to explicitly include.
     * @param blacklist     A set of method/field signatures to explicitly ignore.
     * @param descMap       A map of custom TSDoc descriptions indexed by method/field signature.
     * @return The fully formed TypeScript block.
     */
    private String generateTsForElement(TypeElement targetElement, String tsName, Set<String> whitelist, Set<String> blacklist, Map<String, String> descMap) {
        StringBuilder tsDefinitions = new StringBuilder();
        boolean isEnum = targetElement.getKind() == ElementKind.ENUM;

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

            if (!whitelist.isEmpty() && !whitelist.contains(signature) && !whitelist.contains(name)) continue;
            if (blacklist.contains(signature) || blacklist.contains(name)) continue;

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