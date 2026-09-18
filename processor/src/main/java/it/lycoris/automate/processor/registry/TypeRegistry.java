package it.lycoris.automate.processor.registry;

import it.lycoris.automate.processor.ProcessorContext;
import it.lycoris.automate.processor.util.TypeUtils;

import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeMirror;
import java.util.*;

/**
 * Manages TypeScript type resolution, enum extraction, and the Auto-Queue mechanism (Ghost Types).
 * <p>
 * This registry is heavily queried by parsers to translate AST TypeMirrors into TypeScript interfaces.
 * Uses robust AST resolution to cache types.
 */
public class TypeRegistry {
    private final Map<String, String> externalMappings = new HashMap<>();
    private final Map<String, List<String>> enumValues = new HashMap<>();
    private final Set<TypeElement> pendingAutoExports = new LinkedHashSet<>();
    private final Set<String> processedAutoExports = new HashSet<>();
    private boolean autoQueueEnabled = false;

    /**
     * Resets all internal state aggressively for GC.
     */
    public void clear() {
        externalMappings.clear();
        enumValues.clear();
        pendingAutoExports.clear();
        processedAutoExports.clear();
    }

    /**
     * Toggles the Auto-Queue mechanism.
     *
     * @param enabled True to enable auto-queueing of unknown types, false otherwise.
     */
    public void setAutoQueueEnabled(boolean enabled) {
        this.autoQueueEnabled = enabled;
    }

    /**
     * Retrieves the set of types currently pending for automatic TypeScript generation.
     *
     * @return A set of pending TypeElements.
     */
    public Set<TypeElement> getPendingAutoExports() {
        return pendingAutoExports;
    }

    /**
     * Marks a type as processed, removing it from the pending queue.
     *
     * @param type The TypeMirror that has been successfully exported.
     */
    public void markAsProcessed(TypeMirror type) {
        String fqn = TypeUtils.getFqn(type);
        pendingAutoExports.removeIf(e -> e.getQualifiedName().toString().equals(fqn));
        processedAutoExports.add(fqn);
    }

    /**
     * Manually registers a mapping between a native Java type and a custom TypeScript identifier.
     *
     * @param type   The source Java TypeMirror.
     * @param tsName The desired TypeScript type name.
     */
    public void registerExternalType(TypeMirror type, String tsName) {
        externalMappings.put(TypeUtils.getFqn(type), tsName);
    }

    /**
     * Registers a Java enum and its corresponding string constants for strict TypeScript/JSON validation.
     *
     * @param type      The source Java TypeMirror of the enum.
     * @param tsName    The custom TypeScript union name.
     * @param constants The list of enum string constants.
     */
    public void registerEnum(TypeMirror type, String tsName, List<String> constants) {
        String fqn = TypeUtils.getFqn(type);
        externalMappings.put(fqn, tsName);
        enumValues.put(fqn, constants);
    }

    /**
     * Checks whether a given Java type is a registered enum.
     *
     * @param type The TypeMirror to check.
     * @return True if it is a registered enum, false otherwise.
     */
    public boolean isEnum(TypeMirror type) {
        return enumValues.containsKey(TypeUtils.getFqn(type));
    }

    /**
     * Retrieves the string constants associated with a registered enum type.
     *
     * @param type The TypeMirror of the enum.
     * @return A list of enum constants, or null if not an enum.
     */
    public List<String> getEnumConstants(TypeMirror type) {
        return enumValues.get(TypeUtils.getFqn(type));
    }

    /**
     * Core resolution method: Translates an AST TypeMirror to its optimal TypeScript equivalent.
     *
     * @param type The raw TypeMirror.
     * @return The fully resolved TypeScript identifier.
     */
    public String getTsType(TypeMirror type) {
        if (type == null) return "any";

        // Resolve wildcards (e.g. ? extends Entity -> Entity)
        TypeMirror resolved = TypeUtils.resolveWildcard(type);

        String fqn = TypeUtils.getFqn(resolved);
        String arraySuffix = TypeUtils.getArraySuffix(resolved);

        if (externalMappings.containsKey(fqn)) {
            return externalMappings.get(fqn) + arraySuffix;
        }

        String primitive = switch (fqn) {
            case "int", "double", "float", "long", "short", "byte" -> "number";
            case "boolean" -> "boolean";
            case "void" -> "void";
            case "java.lang.String" -> "string";
            case "java.lang.Object" -> "any";
            default -> null;
        };

        if (primitive != null) return primitive + arraySuffix;
        if (fqn.startsWith("java.util.") || fqn.startsWith("java.lang.")) return "any" + arraySuffix;

        // Auto-queue unknown types for later TypeScript generation
        if (autoQueueEnabled && !processedAutoExports.contains(fqn)) {
            TypeMirror base = TypeUtils.getArrayComponentType(resolved);
            TypeMirror erased = TypeUtils.getErasedType(base);
            Element element = ProcessorContext.getInstance().getTypes().asElement(erased != null ? erased : base);
            if (element instanceof TypeElement typeElement) pendingAutoExports.add(typeElement);
        }

        return TypeUtils.getSimpleName(resolved) + arraySuffix;
    }
}
