package it.lycoris.automate.processor.registry;

import java.util.HashMap;
import java.util.Map;

/**
 * Manages TypeScript type mappings and cleans up Java type strings.
 */
public class TypeRegistry {
    private final Map<String, String> externalMappings = new HashMap<>();

    public void clear() {
        externalMappings.clear();
    }

    public void registerExternalType(String javaFqn, String tsName) {
        externalMappings.put(javaFqn, tsName);
    }

    public boolean isRegistered(String javaFqn) {
        return externalMappings.containsKey(javaFqn);
    }

    /**
     * Converts a Java type string to a TypeScript type.
     */
    public String getTsType(String javaType) {
        String cleanType = stripAnnotations(javaType);

        // Strip generics for mapping lookup (e.g., List<String> -> List)
        String baseType = cleanType.replaceAll("<.*>", "");

        if (externalMappings.containsKey(baseType)) return externalMappings.get(baseType);

        return switch (baseType) {
            case "int", "double", "float", "long", "short", "byte" -> "number";
            case "boolean" -> "boolean";
            case "void" -> "void";
            case "java.lang.String" -> "string";
            default -> "any";
        };
    }

    /**
     * Removes Type-Use annotations (like @NotNull or @Nullable) from TypeMirror string representations.
     */
    public String stripAnnotations(String typeString) {
        return typeString.replaceAll("@[\\w.]+(?:\\([^)]*\\))?\\s*", "");
    }

    /**
     * Extracts the simple class name from a fully qualified name, ignoring generics.
     */
    public String getSimpleName(String fqn) {
        String cleanType = stripAnnotations(fqn);
        int genericIdx = cleanType.indexOf('<');
        if (genericIdx != -1) cleanType = cleanType.substring(0, genericIdx);

        return cleanType.substring(cleanType.lastIndexOf('.') + 1);
    }
}
