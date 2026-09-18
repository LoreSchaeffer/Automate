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
     * Generates a secure Java wrapper class for a {@code @ScriptWrapper} annotated model.
     *
     * @param model The fully parsed wrapper model.
     * @return The complete Java source string.
     */
    public String generateWrapper(WrapperClass model) {
        ClassName originalClass = ClassName.bestGuess(model.originalFqn());

        TypeSpec.Builder classBuilder = TypeSpec.classBuilder(model.wrapperName())
                .addModifiers(Modifier.PUBLIC)
                .addJavadoc("AUTO-GENERATED CLASS. DO NOT MODIFY.\n")
                .addField(originalClass, "instance", Modifier.PRIVATE, Modifier.FINAL);

        MethodSpec constructor = MethodSpec.constructorBuilder()
                .addModifiers(Modifier.PUBLIC)
                .addParameter(originalClass, "instance")
                .addStatement("this.instance = instance")
                .build();
        classBuilder.addMethod(constructor);

        MethodSpec getRawInstance = MethodSpec.methodBuilder("getRawInstance")
                .returns(originalClass)
                .addStatement("return this.instance")
                .build(); // Package-private for security
        classBuilder.addMethod(getRawInstance);

        for (WrapperField field : model.fields()) {
            TypeName fieldType = TypeName.get(field.type());
            String capitalizedName = NamingUtils.capitalize(field.name());

            MethodSpec getter = MethodSpec.methodBuilder("get" + capitalizedName)
                    .addModifiers(Modifier.PUBLIC)
                    .returns(fieldType)
                    .addStatement("return this.instance.$L", field.name())
                    .build();
            classBuilder.addMethod(getter);

            if (!field.isFinal()) {
                MethodSpec setter = MethodSpec.methodBuilder("set" + capitalizedName)
                        .addModifiers(Modifier.PUBLIC)
                        .addParameter(fieldType, "value")
                        .addStatement("this.instance.$L = value", field.name())
                        .build();
                classBuilder.addMethod(setter);
            }
        }

        for (WrapperMethod method : model.methods()) {
            TypeName returnType = TypeName.get(method.returnType());
            MethodSpec.Builder methodBuilder = MethodSpec.methodBuilder(method.name())
                    .addModifiers(Modifier.PUBLIC)
                    .returns(returnType);

            StringBuilder paramCall = new StringBuilder();
            boolean first = true;
            for (WrapperParam param : method.params()) {
                TypeName paramType = TypeName.get(param.type());
                methodBuilder.addParameter(paramType, param.name());
                if (!first) paramCall.append(", ");
                paramCall.append(param.name());
                first = false;
            }

            if (returnType.equals(TypeName.VOID)) {
                methodBuilder.addStatement("this.instance.$L($L)", method.name(), paramCall.toString());
            } else {
                methodBuilder.addStatement("return this.instance.$L($L)", method.name(), paramCall.toString());
            }

            classBuilder.addMethod(methodBuilder.build());
        }

        JavaFile javaFile = JavaFile.builder(model.wrapperPackage(), classBuilder.build())
                .indent("    ")
                .build();

        return javaFile.toString();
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

        MethodSpec.Builder registerAllBuilder = MethodSpec.methodBuilder("registerAll")
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .addParameter(scriptableClass, "sharedScope");

        for (GlobalRegistryEntry entry : globals) {
            ClassName globalClass = ClassName.bestGuess(entry.originalFqn());
            registerAllBuilder.addStatement("$T.putProperty(sharedScope, $S, $T.javaToJS(new $T(), sharedScope))",
                    scriptableObjectClass, entry.variableName(), contextClass, globalClass);
        }

        TypeSpec registryClass = TypeSpec.classBuilder("AutomateGlobalsRegistry")
                .addModifiers(Modifier.PUBLIC)
                .addJavadoc("AUTO-GENERATED GLOBALS REGISTRY. DO NOT MODIFY.\n")
                .addMethod(registerAllBuilder.build())
                .build();

        JavaFile javaFile = JavaFile.builder("it.lycoris.automate.script.api", registryClass)
                .indent("    ")
                .build();

        return javaFile.toString();
    }
}