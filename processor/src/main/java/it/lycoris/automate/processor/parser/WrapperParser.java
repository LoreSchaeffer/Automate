package it.lycoris.automate.processor.parser;

import it.lycoris.automate.processor.annotation.ScriptExposed;
import it.lycoris.automate.processor.annotation.ScriptWrapper;
import it.lycoris.automate.processor.model.WrapperClass;
import it.lycoris.automate.processor.model.WrapperField;
import it.lycoris.automate.processor.model.WrapperMethod;
import it.lycoris.automate.processor.model.WrapperParam;
import it.lycoris.automate.processor.util.DocUtils;
import it.lycoris.automate.processor.util.TypeUtils;

import javax.lang.model.element.*;
import javax.lang.model.type.TypeMirror;
import java.util.ArrayList;
import java.util.List;

/**
 * Extracts and models {@code @ScriptWrapper} and {@code @ScriptGlobal} annotated classes.
 * <p>
 * Processed during Phase 5. The parser scans the target class for public members, respects
 * the {@code @ScriptExposed} filtering rules, and builds the comprehensive {@code WrapperClass}
 * model that drives Java, TypeScript, and MCP generation.
 */
public class WrapperParser {
    /**
     * Initializes the WrapperParser.
     */
    public WrapperParser() {
    }

    /**
     * Evaluates a class AST element and builds its corresponding Wrapper model.
     * <p>
     * Iterates through all declared members, silently skipping non-public, static, or constructor
     * elements. Evaluates {@code @ScriptExposed(exposed = false)} to explicitly drop members.
     * Extracts parameters and documentation to fully map the object graph.
     *
     * @param clazz The AST element representing the annotated Java class.
     * @return The complete structural model of the wrapper.
     */
    public WrapperClass parse(TypeElement clazz) {
        String wrapperName = clazz.getSimpleName().toString();
        ScriptWrapper wrapperAnn = clazz.getAnnotation(ScriptWrapper.class);

        // Compute the final wrapper name, defaulting to "ClassNameApi" if not explicitly specified.
        if (wrapperAnn != null) {
            wrapperName = wrapperAnn.value();
            if (wrapperName.isBlank()) wrapperName = clazz.getSimpleName() + "Api";
        }

        WrapperClass model = new WrapperClass(
                "it.lycoris.automate.script.api",
                wrapperName,
                clazz.getQualifiedName().toString(),
                clazz.getSimpleName().toString()
        );

        for (Element enclosed : clazz.getEnclosedElements()) {
            if (enclosed.getKind() == ElementKind.CONSTRUCTOR || enclosed.getModifiers().contains(Modifier.STATIC)) {
                continue;
            }

            ScriptExposed exposedAnn = enclosed.getAnnotation(ScriptExposed.class);
            boolean isPublic = enclosed.getModifiers().contains(Modifier.PUBLIC);

            // Respect explicit blacklist and ignore non-public members
            if (exposedAnn != null && !exposedAnn.exposed()) continue;
            if (!isPublic) continue;

            // Extract Javadoc or custom description via centralized utility
            String tsDescription = DocUtils.extractDescription(enclosed, exposedAnn);

            if (enclosed.getKind() == ElementKind.FIELD) {
                VariableElement field = (VariableElement) enclosed;
                TypeMirror fieldType = field.asType();

                model.fields().add(new WrapperField(
                        field.getSimpleName().toString(),
                        fieldType,
                        tsDescription,
                        enclosed.getModifiers().contains(Modifier.FINAL)
                ));
            } else if (enclosed.getKind() == ElementKind.METHOD) {
                ExecutableElement method = (ExecutableElement) enclosed;
                List<WrapperParam> params = new ArrayList<>();
                java.util.Set<String> existingNames = new java.util.HashSet<>();

                for (VariableElement param : method.getParameters()) {
                    TypeMirror paramType = param.asType();
                    String paramName = it.lycoris.automate.processor.util.NamingUtils.generateSemanticParamName(
                            paramType, param.getSimpleName().toString(), existingNames);
                    params.add(new WrapperParam(paramName, paramType));
                }

                TypeMirror returnType = method.getReturnType();
                model.methods().add(new WrapperMethod(
                        method.getSimpleName().toString(),
                        returnType,
                        tsDescription,
                        params
                ));
            }
        }

        return model;
    }
}
