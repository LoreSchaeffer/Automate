package it.lycoris.automate.processor.parser;

import it.lycoris.automate.processor.ProcessorContext;
import it.lycoris.automate.processor.annotation.ScriptExposed;
import it.lycoris.automate.processor.annotation.ScriptWrapper;
import it.lycoris.automate.processor.model.WrapperClass;
import it.lycoris.automate.processor.model.WrapperField;
import it.lycoris.automate.processor.model.WrapperMethod;
import it.lycoris.automate.processor.model.WrapperParam;
import it.lycoris.automate.processor.registry.TypeRegistry;

import javax.lang.model.element.*;
import java.util.ArrayList;
import java.util.List;

public class WrapperParser {
    private final TypeRegistry registry;

    public WrapperParser(TypeRegistry registry) {
        if (registry == null) throw new IllegalArgumentException("TypeRegistry cannot be null");
        this.registry = registry;
    }

    public WrapperClass parse(TypeElement clazz) throws Exception {
        String wrapperName = clazz.getSimpleName().toString();
        ScriptWrapper wrapperAnn = clazz.getAnnotation(ScriptWrapper.class);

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

            if (exposedAnn != null && !exposedAnn.exposed()) continue;
            if (!isPublic) continue;

            // Extract Javadoc or custom description
            String tsDescription = extractDescription(enclosed, exposedAnn);

            if (enclosed.getKind() == ElementKind.FIELD) {
                VariableElement field = (VariableElement) enclosed;
                String cleanType = registry.stripAnnotations(field.asType().toString());

                model.fields().add(new WrapperField(
                        field.getSimpleName().toString(),
                        cleanType,
                        tsDescription,
                        enclosed.getModifiers().contains(Modifier.FINAL)
                ));
            } else if (enclosed.getKind() == ElementKind.METHOD) {
                ExecutableElement method = (ExecutableElement) enclosed;
                List<WrapperParam> params = new ArrayList<>();

                for (VariableElement param : method.getParameters()) {
                    String cleanParamType = registry.stripAnnotations(param.asType().toString());
                    params.add(new WrapperParam(param.getSimpleName().toString(), cleanParamType));
                }

                String cleanReturnType = registry.stripAnnotations(method.getReturnType().toString());
                model.methods().add(new WrapperMethod(
                        method.getSimpleName().toString(),
                        cleanReturnType,
                        tsDescription,
                        params
                ));
            }
        }

        return model;
    }

    private String extractDescription(Element element, ScriptExposed exposedAnn) {
        if (exposedAnn != null && !exposedAnn.tsDescription().isBlank()) return exposedAnn.tsDescription();

        String docComment = ProcessorContext.getInstance().getElements().getDocComment(element);
        if (docComment != null && !docComment.isBlank()) return docComment.trim();

        return "";
    }
}
