package it.lycoris.automate.processor.util;

import it.lycoris.automate.processor.ProcessorContext;
import it.lycoris.automate.processor.annotation.ScriptExposed;

import javax.lang.model.element.Element;

/**
 * Centralized utility for Javadoc extraction, TSDoc formatting, and MCP string sanitization.
 * <p>
 * Extracts native Java documentation using the {@code Elements} API from the compiler, and processes
 * it into safe formats for TypeScript definition files ({@code .d.ts}) and Java string literals
 * (for the MCP JSON schemas).
 */
public final class DocUtils {

    private DocUtils() {
    }

    /**
     * Extracts the description for an element, preferring the explicit {@link ScriptExposed#tsDescription()}
     * annotation value, and falling back to the native Javadoc comment if none is provided.
     *
     * @param element    The AST element to extract documentation from.
     * @param exposedAnn The ScriptExposed annotation present on the element (may be null).
     * @return The description string, or an empty string if neither is found.
     */
    public static String extractDescription(Element element, ScriptExposed exposedAnn) {
        if (exposedAnn != null && !exposedAnn.tsDescription().isBlank()) return exposedAnn.tsDescription();
        return extractJavadoc(element);
    }

    /**
     * Extracts the raw Javadoc comment for an element directly from the compiler's {@code Elements} utility.
     *
     * @param element The AST element (class, method, or field).
     * @return The trimmed Javadoc string, or an empty string if no Javadoc exists.
     */
    public static String extractJavadoc(Element element) {
        String docComment = ProcessorContext.getInstance().getElements().getDocComment(element);
        if (docComment != null && !docComment.isBlank()) return docComment.trim();
        return "";
    }

    /**
     * Appends a multi-line TSDoc block to the given StringBuilder.
     * <p>
     * Gracefully handles null or blank descriptions by doing nothing. It ensures each line is prefixed
     * with an asterisk and respects the provided indentation level, producing clean {@code .d.ts} files.
     *
     * @param sb          The target StringBuilder representing the TypeScript file.
     * @param indent      The indentation prefix (e.g., "    " for methods).
     * @param description The description text (may contain newlines).
     */
    public static void appendTsDoc(StringBuilder sb, String indent, String description) {
        if (description == null || description.isBlank()) return;
        sb.append(indent).append("/**\n");

        for (String line : description.split("\\r?\\n")) {
            if (line.trim().isEmpty()) sb.append(indent).append(" *\n");
            else sb.append(indent).append(" * ").append(line.trim()).append("\n");
        }

        sb.append(indent).append(" */\n");
    }

    /**
     * Sanitizes a description string for safe injection into a generated Java string literal.
     * <p>
     * This is crucial for the {@code McpGenerator}, which embeds the descriptions directly into
     * generated Java code representing the JSON schema. Unescaped quotes or newlines would cause
     * syntax errors in the generated {@code McpAdapter} class.
     *
     * @param description The raw description string.
     * @return A sanitized string with escaped quotes and newlines, suitable for enclosing in {@code ""}.
     */
    public static String sanitizeForJavaString(String description) {
        if (description == null) return "";
        return description
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "");
    }
}
