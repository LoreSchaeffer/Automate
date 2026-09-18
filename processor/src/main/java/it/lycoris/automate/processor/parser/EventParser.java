package it.lycoris.automate.processor.parser;

import it.lycoris.automate.processor.ProcessorContext;
import it.lycoris.automate.processor.annotation.ScriptEvent;
import it.lycoris.automate.processor.annotation.ScriptEvents;
import it.lycoris.automate.processor.model.EventCategory;
import it.lycoris.automate.processor.model.EventMethod;
import it.lycoris.automate.processor.registry.TypeRegistry;
import it.lycoris.automate.processor.util.DocUtils;
import it.lycoris.automate.processor.util.NamingUtils;
import it.lycoris.automate.processor.util.TypeUtils;

import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.element.*;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.MirroredTypeException;
import javax.lang.model.type.TypeMirror;
import java.util.ArrayList;
import java.util.List;

/**
 * Extracts and models Fabric API Event classes.
 * <p>
 * Operates during Phase 3 (repositioned to run while Auto-Queue is active).
 * Iterates through classes annotated with {@code @ScriptEvent}, inspects their public static
 * {@code Event<?>} fields, and resolves the nested SAM (Single Abstract Method) interface
 * parameters to build a fully typed model for TypeScript and Java code generation.
 */
public class EventParser {
    private final TypeRegistry registry;

    /**
     * Initializes the EventParser with a reference to the central TypeRegistry.
     *
     * @param registry The active TypeRegistry.
     */
    public EventParser(TypeRegistry registry) {
        if (registry == null) throw new IllegalArgumentException("TypeRegistry cannot be null");
        this.registry = registry;
    }

    /**
     * Parses the current compilation round for {@code @ScriptEvent} annotations and builds the event models.
     *
     * @param roundEnv The AST round environment.
     * @return A categorized list of parsed event methods.
     */
    public List<EventCategory> parse(RoundEnvironment roundEnv) {
        java.util.Map<String, TypeMirror> eventTypeMap = new java.util.LinkedHashMap<>();
        java.util.Map<String, java.util.Map<String, String[]>> eventOverrides = new java.util.HashMap<>();
        // Safely extract Class<?> references from the annotations, deferring to TypeMirrors
        for (Element element : roundEnv.getElementsAnnotatedWith(ScriptEvent.class)) {
            ScriptEvent ann = element.getAnnotation(ScriptEvent.class);
            if (ann == null) continue;

            try {
                ann.value();
            } catch (MirroredTypeException e) {
                TypeMirror tm = e.getTypeMirror();
                String fqn = TypeUtils.getFqn(tm);
                eventTypeMap.put(fqn, tm);
                java.util.Map<String, String[]> overrides = new java.util.HashMap<>();
                for (String override : ann.paramNames()) {
                    String[] parts = override.split(":");
                    if (parts.length == 2) {
                        overrides.put(parts[0].trim(), parts[1].split(","));
                    }
                }
                eventOverrides.put(fqn, overrides);
            }
        }

        for (Element element : roundEnv.getElementsAnnotatedWith(ScriptEvents.class)) {
            ScriptEvents scriptEventsAnn = element.getAnnotation(ScriptEvents.class);
            if (scriptEventsAnn == null) continue;

            for (ScriptEvent ann : scriptEventsAnn.value()) {
                try {
                    ann.value();
                } catch (MirroredTypeException e) {
                    TypeMirror tm = e.getTypeMirror();
                    String fqn = TypeUtils.getFqn(tm);
                    eventTypeMap.put(fqn, tm);
                    java.util.Map<String, String[]> overrides = new java.util.HashMap<>();
                    for (String override : ann.paramNames()) {
                        String[] parts = override.split(":");
                        if (parts.length == 2) {
                            overrides.put(parts[0].trim(), parts[1].split(","));
                        }
                    }
                    eventOverrides.put(fqn, overrides);
                }
            }
        }

        List<EventCategory> categories = new ArrayList<>();
        ProcessorContext context = ProcessorContext.getInstance();

        for (TypeMirror tm : eventTypeMap.values()) {
            java.util.Map<String, String[]> currentOverrides = eventOverrides.get(TypeUtils.getFqn(tm));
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

                        String fieldName = enclosed.getSimpleName().toString();
                        String methodName = "on" + NamingUtils.toCamelCase(fieldName);

                        // Try to get Javadoc from the Event Field
                        String tsDescription = DocUtils.extractJavadoc(enclosed);

                        // Extract actual parameter types and names from the SAM Interface
                        String tsSignature = "(...args: any[]) => void";
                        TypeElement listenerElement = (TypeElement) context.getTypes().asElement(listenerType);

                        if (listenerElement != null) {
                            boolean foundSam = false;
                            for (Element meth : listenerElement.getEnclosedElements()) {
                                // Locate the single abstract method in the listener interface
                                if (meth.getKind() == ElementKind.METHOD && !meth.getModifiers().contains(Modifier.DEFAULT) && !meth.getModifiers().contains(Modifier.STATIC)) {
                                    ExecutableElement sam = (ExecutableElement) meth;
                                    StringBuilder sig = new StringBuilder("(");
                                    boolean first = true;
                                    java.util.Set<String> existingNames = new java.util.HashSet<>();

                                    java.util.List<? extends VariableElement> params = sam.getParameters();
                                    String[] manualParams = currentOverrides != null ? currentOverrides.get(methodName) : null;
                                    boolean hasValidOverride = manualParams != null && manualParams.length == params.size();

                                    for (int i = 0; i < params.size(); i++) {
                                        VariableElement p = params.get(i);
                                        if (!first) sig.append(", ");
                                        TypeMirror paramType = p.asType();

                                        String paramName;
                                        if (hasValidOverride) {
                                            paramName = manualParams[i].trim();
                                        } else {
                                            paramName = NamingUtils.generateSemanticParamName(paramType, p.getSimpleName().toString(), existingNames);
                                        }

                                        paramName = NamingUtils.sanitizeTsIdentifier(paramName);

                                        // Ask the registry to translate the Java type to TS
                                        sig.append(paramName).append(": ").append(registry.getTsType(paramType));
                                        first = false;
                                    }

                                    TypeMirror returnType = sam.getReturnType();
                                    sig.append(") => ").append(registry.getTsType(returnType));
                                    tsSignature = sig.toString();

                                    // If field has no javadoc, try to get it from the Method itself
                                    if (tsDescription.isBlank()) tsDescription = DocUtils.extractJavadoc(meth);

                                    foundSam = true;
                                    break;
                                }
                            }
                            if (!foundSam) context.logError("Event listener interface does not contain a single abstract method (SAM)", enclosed);
                        }

                        methods.add(new EventMethod(methodName, listenerType, fieldName, tsSignature, tsDescription));
                    }
                }
            }

            if (!methods.isEmpty()) categories.add(new EventCategory(categoryName, classElement.getQualifiedName().toString(), methods));
        }

        return categories;
    }
}