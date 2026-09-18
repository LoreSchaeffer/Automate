package it.lycoris.automate.processor.generator;

import com.squareup.javapoet.*;
import it.lycoris.automate.processor.model.*;
import it.lycoris.automate.processor.util.NamingUtils;

import javax.lang.model.element.Modifier;
import java.util.List;

/**
 * Handles the generation of Java source files using JavaPoet, primarily producing
 * the secure proxies that bridge the Rhino scripting engine to the native codebase.
 */
public class JavaGenerator {
    /**
     * Initializes the JavaGenerator.
     */
    public JavaGenerator() {
    }

    /**
     * Generates the {@code EventsApi} Java class for scripting callbacks.
     *
     * @param categories The parsed and categorized Fabric events.
     * @return The complete Java source string.
     */
    public String generateEventsApi(List<EventCategory> categories) {
        TypeSpec.Builder eventsApiBuilder = TypeSpec.classBuilder("EventsApi")
                .addModifiers(Modifier.PUBLIC)
                .addJavadoc("AUTO-GENERATED EVENTS API. DO NOT MODIFY.\n");

        for (EventCategory category : categories) {
            String className = NamingUtils.capitalize(category.categoryName()) + "Category";
            ClassName categoryClass = ClassName.get("it.lycoris.automate.script.api.EventsApi", className);

            eventsApiBuilder.addField(FieldSpec.builder(categoryClass, category.categoryName())
                    .addModifiers(Modifier.PUBLIC, Modifier.FINAL)
                    .initializer("new $T()", categoryClass)
                    .build());

            TypeSpec.Builder categoryClassBuilder = TypeSpec.classBuilder(className)
                    .addModifiers(Modifier.PUBLIC, Modifier.STATIC);

            ClassName targetClass = ClassName.bestGuess(category.originalTargetClass());

            for (EventMethod event : category.events()) {
                TypeName listenerType = TypeName.get(event.listenerType());

                MethodSpec registerMethod = MethodSpec.methodBuilder(event.name())
                        .addModifiers(Modifier.PUBLIC)
                        .addParameter(listenerType, "callback")
                        .addStatement("$T.$L.register(callback)", targetClass, event.originalEventField())
                        .build();

                categoryClassBuilder.addMethod(registerMethod);
            }

            eventsApiBuilder.addType(categoryClassBuilder.build());
        }

        JavaFile javaFile = JavaFile.builder("it.lycoris.automate.script.api", eventsApiBuilder.build())
                .indent("    ")
                .build();

        return javaFile.toString();
    }

    /**
     * Generates the {@code AutomateGlobalsRegistry} class for Rhino binding.
     *
     * @param globals The collected list of script global configurations.
     * @return The complete Java source string.
     */
    public String generateGlobalsRegistry(List<GlobalRegistryEntry> globals) {
        ClassName contextClass = ClassName.get("org.mozilla.javascript", "Context");
        ClassName scriptableClass = ClassName.get("org.mozilla.javascript", "Scriptable");
        ClassName scriptableObjectClass = ClassName.get("org.mozilla.javascript", "ScriptableObject");

        MethodSpec.Builder registerSharedBuilder = MethodSpec.methodBuilder("registerShared")
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .addParameter(scriptableClass, "sharedScope");

        MethodSpec.Builder registerLocalBuilder = MethodSpec.methodBuilder("registerLocal")
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .addParameter(scriptableClass, "scriptScope")
                .addParameter(String.class, "scriptId");

        for (GlobalRegistryEntry entry : globals) {
            ClassName globalClass = ClassName.bestGuess(entry.originalFqn());
            if (entry.shared()) {
                registerSharedBuilder.addStatement("$T.putProperty(sharedScope, $S, $T.javaToJS(new $T(), sharedScope))",
                        scriptableObjectClass, entry.variableName(), contextClass, globalClass);
            } else {
                registerLocalBuilder.addStatement("$T.putProperty(scriptScope, $S, $T.javaToJS(new $T(scriptId), scriptScope))",
                        scriptableObjectClass, entry.variableName(), contextClass, globalClass);
            }
        }

        TypeSpec registryClass = TypeSpec.classBuilder("AutomateGlobalsRegistry")
                .addModifiers(Modifier.PUBLIC)
                .addJavadoc("AUTO-GENERATED GLOBALS REGISTRY. DO NOT MODIFY.\n")
                .addMethod(registerSharedBuilder.build())
                .addMethod(registerLocalBuilder.build())
                .build();

        JavaFile javaFile = JavaFile.builder("it.lycoris.automate.script.api", registryClass)
                .indent("    ")
                .build();

        return javaFile.toString();
    }
}