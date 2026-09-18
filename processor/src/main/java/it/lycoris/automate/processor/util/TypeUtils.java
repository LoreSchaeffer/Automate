package it.lycoris.automate.processor.util;

import it.lycoris.automate.processor.ProcessorContext;

import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.WildcardType;

/**
 * Centralized utility for AST-based Java type manipulation during Annotation Processing.
 * <p>
 * This class uses the compiler's {@code Types} and {@code Elements} APIs to resolve
 * generics, wildcards, and arrays natively, avoiding brittle string/regex manipulation.
 */
public final class TypeUtils {

    private TypeUtils() {
    }

    /**
     * Erases generic type parameters using the compiler's Type utility.
     *
     * @param typeMirror The raw TypeMirror.
     * @return The erased TypeMirror.
     */
    public static TypeMirror getErasedType(TypeMirror typeMirror) {
        if (typeMirror == null) return null;
        return ProcessorContext.getInstance().getTypes().erasure(typeMirror);
    }

    /**
     * Resolves wildcards to their upper bound (e.g., "? extends Entity" becomes "Entity").
     *
     * @param typeMirror The TypeMirror to resolve.
     * @return The bound TypeMirror, or the original if not a wildcard.
     */
    public static TypeMirror resolveWildcard(TypeMirror typeMirror) {
        if (typeMirror != null && typeMirror.getKind() == TypeKind.WILDCARD) {
            WildcardType wildcard = (WildcardType) typeMirror;
            if (wildcard.getExtendsBound() != null) {
                return wildcard.getExtendsBound();
            }
        }
        return typeMirror;
    }

    /**
     * Unwraps all array dimensions to find the base scalar type.
     *
     * @param typeMirror The TypeMirror.
     * @return The base component TypeMirror.
     */
    public static TypeMirror getArrayComponentType(TypeMirror typeMirror) {
        TypeMirror current = typeMirror;
        while (current != null && current.getKind() == TypeKind.ARRAY) {
            current = ((ArrayType) current).getComponentType();
        }
        return current;
    }

    /**
     * Counts the number of array dimensions.
     *
     * @param typeMirror The TypeMirror.
     * @return The dimension count.
     */
    public static int getArrayDimensions(TypeMirror typeMirror) {
        int count = 0;
        TypeMirror current = typeMirror;
        while (current != null && current.getKind() == TypeKind.ARRAY) {
            count++;
            current = ((ArrayType) current).getComponentType();
        }
        return count;
    }

    /**
     * Gets the fully qualified name (FQN) of a TypeMirror, completely erasing generics and array dimensions.
     *
     * @param typeMirror The TypeMirror.
     * @return The fully qualified string name.
     */
    public static String getFqn(TypeMirror typeMirror) {
        if (typeMirror == null) return "";
        TypeMirror base = getArrayComponentType(typeMirror);
        TypeMirror erased = getErasedType(base);
        return erased != null ? erased.toString() : base.toString();
    }

    /**
     * Extracts the simple class name from a TypeMirror.
     *
     * @param typeMirror The TypeMirror.
     * @return The simple class name.
     */
    public static String getSimpleName(TypeMirror typeMirror) {
        TypeMirror base = getArrayComponentType(typeMirror);
        TypeMirror erased = getErasedType(base);
        Element element = ProcessorContext.getInstance().getTypes().asElement(erased != null ? erased : base);
        if (element != null) {
            return element.getSimpleName().toString();
        }

        // Fallback for primitives
        return base.toString();
    }

    /**
     * Constructs the array suffix (e.g., "[][]") for a given type.
     *
     * @param typeMirror The TypeMirror.
     * @return The array suffix string.
     */
    public static String getArraySuffix(TypeMirror typeMirror) {
        int dims = getArrayDimensions(typeMirror);
        return "[]".repeat(Math.max(0, dims));
    }
}
