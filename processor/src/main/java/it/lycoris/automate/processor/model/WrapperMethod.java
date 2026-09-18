package it.lycoris.automate.processor.model;

import javax.lang.model.type.TypeMirror;
import java.util.List;

/**
 * Represents an exposed executable method within a {@code @ScriptWrapper} or {@code @ScriptGlobal} class.
 *
 * @param name          The exact name of the method in the original Java class.
 * @param returnType    The raw AST TypeMirror of the return type.
 * @param tsDescription The TSDoc documentation string.
 * @param params        The ordered list of method parameters required for execution.
 */
public record WrapperMethod(
        String name,
        TypeMirror returnType,
        String tsDescription,
        List<WrapperParam> params
) {
}
