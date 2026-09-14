package it.lycoris.automate.processor.parser;

import it.lycoris.automate.processor.ProcessorContext;
import it.lycoris.automate.processor.annotation.ExternalType;
import it.lycoris.automate.processor.annotation.ExternalTypes;
import it.lycoris.automate.processor.registry.TypeRegistry;

import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.element.*;
import javax.lang.model.type.MirroredTypeException;
import javax.lang.model.type.TypeMirror;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class ExternalParser {
    private final TypeRegistry registry;

    public ExternalParser(TypeRegistry registry) {
        if (registry == null) throw new IllegalArgumentException("TypeRegistry cannot be null");
        this.registry = registry;
    }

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

        String tsName = targetElement.getSimpleName().toString();
        registry.registerExternalType(targetElement.getQualifiedName().toString(), tsName);

        Set<String> blacklist = new HashSet<>();
        for (String ex : ann.exclude()) blacklist.add(ex.replaceAll("\\s+", ""));

        Map<String, String> descMap = new HashMap<>();
        for (String desc : ann.descriptions()) {
            String[] parts = desc.split(":", 2);
            if (parts.length == 2) descMap.put(parts[0].replaceAll("\\s+", ""), parts[1].trim());
        }

        tsDefinitions.append("declare interface ").append(tsName).append(" {\n");

        for (Element enclosed : targetElement.getEnclosedElements()) {
            if (enclosed.getModifiers().contains(Modifier.STATIC)) continue;
            if (!enclosed.getModifiers().contains(Modifier.PUBLIC)) continue;
            if (enclosed.getKind() == ElementKind.CONSTRUCTOR) continue;

            String name = enclosed.getSimpleName().toString();
            String signature = getSignature(enclosed);

            if (blacklist.contains(signature) || blacklist.contains(name)) continue;

            String tsDescription = descMap.getOrDefault(signature, descMap.getOrDefault(name, ""));

            // Try extracting native Javadoc if no custom description provided
            if (tsDescription.isEmpty()) {
                String doc = context.getElements().getDocComment(enclosed);
                if (doc != null && !doc.isBlank()) tsDescription = doc.trim();
            }

            if (!tsDescription.isEmpty()) tsDefinitions.append("    /** ").append(tsDescription).append(" */\n");

            if (enclosed.getKind() == ElementKind.FIELD) {
                VariableElement field = (VariableElement) enclosed;
                boolean isFinal = enclosed.getModifiers().contains(Modifier.FINAL);
                String cleanType = registry.stripAnnotations(field.asType().toString());

                tsDefinitions.append("    ");
                if (isFinal) tsDefinitions.append("readonly ");
                tsDefinitions.append(name).append(": ").append(registry.getTsType(cleanType)).append(";\n");

            } else if (enclosed.getKind() == ElementKind.METHOD) {
                ExecutableElement method = (ExecutableElement) enclosed;
                tsDefinitions.append("    ").append(name).append("(");

                boolean first = true;
                for (VariableElement param : method.getParameters()) {
                    if (!first) tsDefinitions.append(", ");
                    String cleanParamType = registry.stripAnnotations(param.asType().toString());
                    tsDefinitions.append(param.getSimpleName()).append(": ").append(registry.getTsType(cleanParamType));
                    first = false;
                }

                String cleanReturnType = registry.stripAnnotations(method.getReturnType().toString());
                tsDefinitions.append("): ").append(registry.getTsType(cleanReturnType)).append(";\n");
            }
        }

        tsDefinitions.append("}\n\n");
    }

    private String getSignature(Element enclosed) {
        String name = enclosed.getSimpleName().toString();
        if (enclosed.getKind() == ElementKind.FIELD) return name;

        if (enclosed.getKind() == ElementKind.METHOD) {
            ExecutableElement method = (ExecutableElement) enclosed;
            StringBuilder sig = new StringBuilder(name).append("(");
            boolean first = true;

            for (VariableElement param : method.getParameters()) {
                if (!first) sig.append(",");
                sig.append(registry.getSimpleName(param.asType().toString()));
                first = false;
            }

            sig.append(")");
            return sig.toString();
        }

        return name;
    }
}