package it.lycoris.automate.processor.parser;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import it.lycoris.automate.processor.ProcessorContext;
import it.lycoris.automate.processor.model.EventCategory;
import it.lycoris.automate.processor.model.EventDefinitions;
import it.lycoris.automate.processor.model.EventMethod;
import it.lycoris.automate.processor.registry.TypeRegistry;
import it.lycoris.automate.processor.util.DocUtils;
import it.lycoris.automate.processor.util.NamingUtils;

import javax.lang.model.element.*;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Extracts and models Fabric API Event classes.
 * <p>
 * Operates during Phase 3. Reads the events.json configuration file to determine which
 * classes contain public static {@code Event<?>} fields, and resolves the nested SAM
 * (Single Abstract Method) interface parameters to build a fully typed model for
 * TypeScript and Java code generation.
 */
public class EventParser {
    private final TypeRegistry registry;
    private final Gson gson = new Gson();
    private static final String OPTION_KEY = "automate.exports.dir";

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
     * Parses the configured events.json file and builds the event models.
     *
     * @return A categorized list of parsed event methods.
     */
    public List<EventCategory> parse() {
        ProcessorContext context = ProcessorContext.getInstance();
        String dirPath = context.getOptions().get(OPTION_KEY);

        if (dirPath == null || dirPath.isBlank()) {
            context.logWarning("Compiler option '" + OPTION_KEY + "' is not set. Skipping event parsing.");
            return new ArrayList<>();
        }

        Path eventsFile = Path.of(dirPath).resolve("events.json");
        if (!Files.isRegularFile(eventsFile)) {
            context.logWarning("Events configuration file not found: " + eventsFile + ". Skipping event parsing.");
            return new ArrayList<>();
        }

        EventDefinitions definitions;
        try (Reader reader = Files.newBufferedReader(eventsFile)) {
            definitions = gson.fromJson(reader, EventDefinitions.class);
            if (definitions == null || definitions.getEventClasses().isEmpty()) {
                context.logWarning("Events configuration file is empty or missing 'eventClasses'.");
                return new ArrayList<>();
            }
        } catch (JsonSyntaxException | IOException e) {
            context.logError("Failed to read events configuration: " + e.getMessage());
            return new ArrayList<>();
        }

        List<EventCategory> categories = new ArrayList<>();

        for (String classNameFqn : definitions.getEventClasses()) {
            TypeElement classElement = context.getElements().getTypeElement(classNameFqn);
            if (classElement == null) {
                context.logError("Event target class not found on classpath: '" + classNameFqn + "'.");
                continue;
            }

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

                                    for (VariableElement p : params) {
                                        if (!first) sig.append(", ");
                                        TypeMirror paramType = p.asType();

                                        String paramName = NamingUtils.generateSemanticParamName(paramType, p.getSimpleName().toString(), existingNames);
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