package it.lycoris.automate.processor.parser;

import it.lycoris.automate.processor.ProcessorContext;
import it.lycoris.automate.processor.annotation.ScriptEvent;
import it.lycoris.automate.processor.annotation.ScriptEvents;
import it.lycoris.automate.processor.model.EventCategory;
import it.lycoris.automate.processor.model.EventMethod;
import it.lycoris.automate.processor.registry.TypeRegistry;

import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.element.*;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.MirroredTypeException;
import javax.lang.model.type.TypeMirror;
import java.util.ArrayList;
import java.util.List;

public class EventParser {
    private final TypeRegistry registry;

    public EventParser(TypeRegistry registry) {
        if (registry == null) throw new IllegalArgumentException("TypeRegistry cannot be null");
        this.registry = registry;
    }

    public List<EventCategory> parse(RoundEnvironment roundEnv) {
        List<TypeMirror> eventClasses = new ArrayList<>();

        for (Element element : roundEnv.getElementsAnnotatedWith(ScriptEvent.class)) {
            ScriptEvent ann = element.getAnnotation(ScriptEvent.class);
            if (ann == null) continue;

            try {
                ann.value();
            } catch (MirroredTypeException e) {
                eventClasses.add(e.getTypeMirror());
            }
        }

        for (Element element : roundEnv.getElementsAnnotatedWith(ScriptEvents.class)) {
            ScriptEvents scriptEventsAnn = element.getAnnotation(ScriptEvents.class);
            if (scriptEventsAnn == null) continue;

            for (ScriptEvent ann : scriptEventsAnn.value()) {
                try {
                    ann.value();
                } catch (MirroredTypeException e) {
                    eventClasses.add(e.getTypeMirror());
                }
            }
        }

        List<EventCategory> categories = new ArrayList<>();
        ProcessorContext context = ProcessorContext.getInstance();

        for (TypeMirror tm : eventClasses) {
            TypeElement classElement = (TypeElement) context.getTypes().asElement(tm);
            if (classElement == null) continue;

            // Generate Category Name (e.g., ServerTickEvents -> serverTickEvents)
            String categoryClassName = classElement.getSimpleName().toString();
            String categoryName = categoryClassName.substring(0, 1).toLowerCase() + categoryClassName.substring(1);

            List<EventMethod> methods = new ArrayList<>();

            for (Element enclosed : classElement.getEnclosedElements()) {
                // Find public static Event<?> fields
                if (enclosed.getKind() == ElementKind.FIELD && enclosed.getModifiers().contains(Modifier.STATIC)) {
                    String typeStr = enclosed.asType().toString();

                    if (typeStr.startsWith("net.fabricmc.fabric.api.event.Event<")) {
                        DeclaredType declaredType = (DeclaredType) enclosed.asType();
                        TypeMirror listenerType = declaredType.getTypeArguments().getFirst();
                        String listenerFqn = registry.stripAnnotations(listenerType.toString());

                        String fieldName = enclosed.getSimpleName().toString();
                        String methodName = "on" + toCamelCase(fieldName);

                        // Try to get Javadoc from the Event Field
                        String tsDescription = extractDescription(enclosed);

                        // Extract actual parameter types and names from the SAM Interface
                        String tsSignature = "(...args: any[]) => void";
                        TypeElement listenerElement = (TypeElement) context.getTypes().asElement(listenerType);

                        if (listenerElement != null) {
                            for (Element meth : listenerElement.getEnclosedElements()) {
                                if (meth.getKind() == ElementKind.METHOD && !meth.getModifiers().contains(Modifier.DEFAULT) && !meth.getModifiers().contains(Modifier.STATIC)) {
                                    ExecutableElement sam = (ExecutableElement) meth;
                                    StringBuilder sig = new StringBuilder("(");
                                    boolean first = true;

                                    for (VariableElement p : sam.getParameters()) {
                                        if (!first) sig.append(", ");
                                        String paramName = p.getSimpleName().toString();

                                        // Avoid JS reserved keywords (fallback)
                                        if (paramName.equals("function")) paramName = "func";

                                        String cleanParamType = registry.stripAnnotations(p.asType().toString());

                                        // Ask the registry to translate the Java type to TS
                                        sig.append(paramName).append(": ").append(registry.getTsType(cleanParamType));
                                        first = false;
                                    }

                                    String cleanReturnType = registry.stripAnnotations(sam.getReturnType().toString());
                                    sig.append(") => ").append(registry.getTsType(cleanReturnType));
                                    tsSignature = sig.toString();

                                    // If field has no javadoc, try to get it from the Method itself
                                    if (tsDescription.isBlank()) tsDescription = extractDescription(meth);

                                    break;
                                }
                            }
                        }

                        methods.add(new EventMethod(methodName, listenerFqn, fieldName, tsSignature, tsDescription));
                    }
                }
            }

            if (!methods.isEmpty()) categories.add(new EventCategory(categoryName, classElement.getQualifiedName().toString(), methods));
        }

        return categories;
    }

    private String extractDescription(Element element) {
        String docComment = ProcessorContext.getInstance().getElements().getDocComment(element);
        if (docComment != null && !docComment.isBlank()) return docComment.trim();
        return "";
    }

    private String toCamelCase(String snakeCase) {
        String[] parts = snakeCase.split("_");
        StringBuilder camelCase = new StringBuilder();

        for (String part : parts) {
            if (part.isEmpty()) continue;
            camelCase.append(part.substring(0, 1).toUpperCase()).append(part.substring(1).toLowerCase());
        }

        return camelCase.toString();
    }
}