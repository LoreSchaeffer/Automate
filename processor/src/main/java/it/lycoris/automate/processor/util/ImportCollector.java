package it.lycoris.automate.processor.util;

import java.util.Set;
import java.util.TreeSet;

/**
 * Aggregates, filters, and renders Java import statements for generated classes.
 * <p>
 * This utility acts as a stateful buffer during the generation of Java wrappers and MCP Adapters.
 * It deduplicates fully qualified names, ignores standard {@code java.lang.*} classes, and prevents
 * primitive types (which have no package) from being invalidly imported.
 */
public final class ImportCollector {
    private final Set<String> imports = new TreeSet<>();

    /**
     * Safely adds an import for a given fully qualified Java type name.
     * <p>
     * Explicitly filters out and ignores:
     * - Java primitive types (byte, short, int, long, float, double, boolean, char)
     * - The "void" keyword
     * - Types belonging to the default package (no dot in the FQN)
     * - Standard "java.lang.*" types
     *
     * @param fqn The fully qualified type string to potentially import.
     */
    public void add(String fqn) {
        if (fqn == null || fqn.isBlank()) return;

        // Filter out primitives and void
        switch (fqn) {
            case "byte":
            case "short":
            case "int":
            case "long":
            case "float":
            case "double":
            case "boolean":
            case "char":
            case "void":
                return;
        }

        // Filter out types without a package or belonging to java.lang
        if (!fqn.contains(".") || fqn.startsWith("java.lang.")) return;

        imports.add(fqn);
    }

    /**
     * Adds an import unconditionally without any filtering or stripping.
     * <p>
     * Used for explicitly injecting known dependencies into generated code (e.g., Rhino's
     * {@code org.mozilla.javascript.Context} or Gson's {@code com.google.gson.JsonObject}).
     *
     * @param fqn The exact fully qualified name to import.
     */
    public void addRaw(String fqn) {
        imports.add(fqn);
    }

    /**
     * Retrieves the backing set of collected imports.
     *
     * @return An ordered set of import strings.
     */
    public Set<String> getImports() {
        return imports;
    }

    /**
     * Renders the complete import block for injection into a generated Java source file.
     * <p>
     * Each entry is prefixed with {@code import } and suffixed with {@code ;\n}.
     * Includes a trailing newline separator if the block is non-empty.
     *
     * @return The formatted import block string.
     */
    public String render() {
        StringBuilder sb = new StringBuilder();
        for (String imp : imports) sb.append("import ").append(imp).append(";\n");
        if (!imports.isEmpty()) sb.append("\n");
        return sb.toString();
    }

    /**
     * Checks if any imports have been successfully collected.
     *
     * @return True if the import set is empty, false otherwise.
     */
    public boolean isEmpty() {
        return imports.isEmpty();
    }
}
