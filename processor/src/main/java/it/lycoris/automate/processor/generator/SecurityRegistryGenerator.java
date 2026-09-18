package it.lycoris.automate.processor.generator;

import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.CodeBlock;
import com.squareup.javapoet.FieldSpec;
import com.squareup.javapoet.JavaFile;
import com.squareup.javapoet.MethodSpec;
import com.squareup.javapoet.ParameterizedTypeName;
import com.squareup.javapoet.TypeSpec;

import javax.lang.model.element.Modifier;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Handles the generation of the AutomateSecurityRegistry.
 * <p>
 * This class is generated at compile-time and used at runtime by the SecureWrapFactory
 * to enforce JavaScript execution security. It maintains a blocked-members list for each
 * exported type based on the JSON configuration's whitelist/blacklist.
 */
public class SecurityRegistryGenerator {

    /**
     * Initializes the SecurityRegistryGenerator.
     */
    public SecurityRegistryGenerator() {
    }

    /**
     * Generates the AutomateSecurityRegistry Java class.
     *
     * @param blockedMembers The map of class FQNs to their blocked member names.
     * @return The complete Java source string.
     */
    public String generateSecurityRegistry(Map<String, Set<String>> blockedMembers) {
        ClassName mapClass = ClassName.get(Map.class);
        ClassName setClass = ClassName.get(Set.class);
        ClassName stringClass = ClassName.get(String.class);
        ClassName hashMapClass = ClassName.get(HashMap.class);

        ParameterizedTypeName mapType = ParameterizedTypeName.get(mapClass, stringClass, ParameterizedTypeName.get(setClass, stringClass));

        FieldSpec blockedMembersField = FieldSpec.builder(mapType, "BLOCKED_MEMBERS")
                .addModifiers(Modifier.PRIVATE, Modifier.STATIC, Modifier.FINAL)
                .initializer("new $T<>()", hashMapClass)
                .build();

        CodeBlock.Builder staticBlock = CodeBlock.builder();
        for (Map.Entry<String, Set<String>> entry : blockedMembers.entrySet()) {
            if (entry.getValue().isEmpty()) continue;

            staticBlock.add("BLOCKED_MEMBERS.put($S, $T.of(", entry.getKey(), setClass);
            boolean first = true;
            for (String member : entry.getValue()) {
                if (!first) staticBlock.add(", ");
                staticBlock.add("$S", member);
                first = false;
            }
            staticBlock.add("));\n");
        }

        MethodSpec isBlockedMethod = MethodSpec.methodBuilder("isBlocked")
                .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
                .returns(boolean.class)
                .addParameter(String.class, "className")
                .addParameter(String.class, "memberName")
                .addStatement("$T<$T> blocked = BLOCKED_MEMBERS.get(className)", setClass, stringClass)
                .addStatement("return blocked != null && blocked.contains(memberName)")
                .build();

        TypeSpec registryClass = TypeSpec.classBuilder("AutomateSecurityRegistry")
                .addModifiers(Modifier.PUBLIC)
                .addJavadoc("AUTO-GENERATED SECURITY REGISTRY. DO NOT MODIFY.\n")
                .addField(blockedMembersField)
                .addStaticBlock(staticBlock.build())
                .addMethod(isBlockedMethod)
                .build();

        JavaFile javaFile = JavaFile.builder("it.lycoris.automate.script.api", registryClass)
                .indent("    ")
                .build();

        return javaFile.toString();
    }
}
