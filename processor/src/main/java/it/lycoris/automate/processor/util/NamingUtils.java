package it.lycoris.automate.processor.util;

import javax.lang.model.type.TypeMirror;
import java.util.Set;

/**
 * Centralized utility for string casing and naming conventions used across code generators.
 * <p>
 * Ensures that generated Java classes, TypeScript properties, and MCP tools adhere to
 * consistent capitalization rules, regardless of the casing in the original Java source.
 */
public final class NamingUtils {

    private NamingUtils() {
    }

    /**
     * Capitalizes the first character of a string.
     * <p>
     * E.g., {@code "server"} becomes {@code "Server"}. Used primarily for constructing getter/setter
     * method names (e.g., "get" + "Server") and inner class names for Event Categories.
     *
     * @param input The raw string.
     * @return The capitalized string, or the original string if null/empty.
     */
    public static String capitalize(String input) {
        if (input == null || input.isEmpty()) return input;
        return input.substring(0, 1).toUpperCase() + input.substring(1);
    }

    /**
     * Converts a {@code UPPER_SNAKE_CASE} or {@code lower_snake_case} string to PascalCase.
     * <p>
     * Each segment separated by an underscore is capitalized, and the rest is lowercased.
     * E.g., {@code "START_TICK"} becomes {@code "StartTick"}.
     * This is essential for mapping Fabric's static event fields (which are upper snake case)
     * to clean camelCase / PascalCase method names in TypeScript (e.g., "onStartTick").
     *
     * @param snakeCase The snake_case string.
     * @return The resulting PascalCase string.
     */
    public static String toCamelCase(String snakeCase) {
        if (snakeCase == null || snakeCase.isEmpty()) return snakeCase;
        String[] parts = snakeCase.split("_");
        StringBuilder camelCase = new StringBuilder();

        for (String part : parts) {
            if (part.isEmpty()) continue;
            camelCase.append(part.substring(0, 1).toUpperCase()).append(part.substring(1).toLowerCase());
        }

        return camelCase.toString();
    }

    /**
     * Derives a semantic parameter name when the original name is erased (e.g., "arg0").
     *
     * @param type          The AST TypeMirror of the parameter.
     * @param originalName  The original parameter name extracted by the compiler.
     * @param existingNames A set of currently assigned names to prevent collisions.
     * @return A smart, non-colliding semantic name.
     */
    public static String generateSemanticParamName(TypeMirror type, String originalName, Set<String> existingNames) {
        if (!originalName.matches("^arg\\d+$")) return ensureUnique(originalName, existingNames);

        String fqn = TypeUtils.getFqn(type);
        String baseName;

        switch (fqn) {
            case "boolean":
                baseName = "bool";
                break;
            case "int":
                baseName = "amount";
                break;
            case "java.lang.String":
                baseName = "text";
                break;
            case "long":
                baseName = "id";
                break;
            case "float":
            case "double":
                baseName = "value";
                break;
            case "byte":
            case "short":
                baseName = "data";
                break;
            case "java.lang.Object":
                baseName = "obj";
                break;
            default:
                String simpleName = TypeUtils.getSimpleName(type);
                if (simpleName == null || simpleName.isEmpty()) baseName = "param";
                else baseName = simpleName.substring(0, 1).toLowerCase() + simpleName.substring(1);
                break;
        }

        return ensureUnique(baseName, existingNames);
    }

    private static String ensureUnique(String baseName, Set<String> existingNames) {
        String name = baseName;
        int counter = 1;
        while (existingNames.contains(name)) {
            name = baseName + counter;
            counter++;
        }
        existingNames.add(name);
        return name;
    }

    /**
     * Sanitizes a parameter name to ensure it doesn't conflict with TypeScript/JavaScript reserved keywords.
     *
     * @param name The original parameter name.
     * @return A safe identifier string.
     */
    public static String sanitizeTsIdentifier(String name) {
        if (name == null || name.isEmpty()) return name;

        return switch (name) {
            case "function" -> "func";
            case "class" -> "clazz";
            case "default" -> "defaultVal";
            case "var", "let", "const", "await", "yield", "catch", "delete", "in", "instanceof", "new", "return", "switch", "this", "throw", "try", "typeof", "void", "with" -> name + "_";
            default -> name;
        };
    }
}
