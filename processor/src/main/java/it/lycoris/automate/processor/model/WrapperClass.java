package it.lycoris.automate.processor.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Represents the comprehensive structural model of a Java class bound for the Rhino JavaScript engine.
 * <p>
 * Extracted by the {@code WrapperParser}, this model acts as the blueprint for generating:
 * <ul>
 *   <li>The secure Java wrapper class (blocking direct reflection via Rhino).</li>
 *   <li>The TypeScript interface (for IDE autocompletion).</li>
 *   <li>The MCP (Model Context Protocol) Adapter (for AI agent tool execution).</li>
 * </ul>
 *
 * @param wrapperPackage     The destination package for the generated Java wrapper and MCP adapter classes.
 * @param wrapperName        The simple name of the generated wrapper class (e.g., "BlockApi").
 * @param originalFqn        The fully qualified name of the underlying native Java class being wrapped.
 * @param originalSimpleName The simple name of the underlying native Java class.
 * @param fields             The collection of exposed fields parsed from the target class.
 * @param methods            The collection of exposed methods parsed from the target class.
 */
public record WrapperClass(
        String wrapperPackage,
        String wrapperName,
        String originalFqn,
        String originalSimpleName,
        List<WrapperField> fields,
        List<WrapperMethod> methods
) {
    /**
     * Convenience constructor initializing the field and method collections as empty ArrayLists.
     *
     * @param wrapperPackage     The destination package.
     * @param wrapperName        The generated wrapper name.
     * @param originalFqn        The fully qualified original class name.
     * @param originalSimpleName The simple original class name.
     */
    public WrapperClass(String wrapperPackage, String wrapperName, String originalFqn, String originalSimpleName) {
        this(wrapperPackage, wrapperName, originalFqn, originalSimpleName, new ArrayList<>(), new ArrayList<>());
    }
}
