package it.lycoris.automate.processor;

import it.lycoris.automate.processor.annotation.ScriptGlobal;
import it.lycoris.automate.processor.annotation.ScriptWrapper;
import it.lycoris.automate.processor.generator.JavaGenerator;
import it.lycoris.automate.processor.generator.McpGenerator;
import it.lycoris.automate.processor.generator.TsGenerator;
import it.lycoris.automate.processor.model.EventCategory;
import it.lycoris.automate.processor.model.GlobalRegistryEntry;
import it.lycoris.automate.processor.model.WrapperClass;
import it.lycoris.automate.processor.parser.EventParser;
import it.lycoris.automate.processor.parser.ExternalParser;
import it.lycoris.automate.processor.parser.WrapperParser;
import it.lycoris.automate.processor.registry.TypeRegistry;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.annotation.processing.SupportedSourceVersion;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The central Annotation Processor (APT) for the Automate framework.
 * <p>
 * This processor bridges native Fabric mod logic with the Rhino JavaScript engine and MCP AI context.
 * It analyzes the AST (Abstract Syntax Tree) to dynamically generate secure Java proxies,
 * strictly-typed TypeScript definitions ({@code .d.ts}), and LLM-compatible JSON schemas.
 * <p>
 * Execution is broken down into a strict 8-phase pipeline to ensure deterministic type resolution
 * and correct functioning of the "Auto-Queue" (Ghost Type generation mechanism).
 */
@SupportedAnnotationTypes({
        "it.lycoris.automate.processor.annotation.ScriptWrapper",
        "it.lycoris.automate.processor.annotation.ScriptGlobal",
        "it.lycoris.automate.processor.annotation.ExternalType",
        "it.lycoris.automate.processor.annotation.ExternalTypes",
        "it.lycoris.automate.processor.annotation.ScriptEvent",
        "it.lycoris.automate.processor.annotation.ScriptEvents"
})
@SupportedSourceVersion(SourceVersion.RELEASE_25)
public class AutomateProcessor extends AbstractProcessor {
    private final TypeRegistry typeRegistry = new TypeRegistry();
    private final List<GlobalRegistryEntry> globalEntries = new ArrayList<>();

    /**
     * The core annotation processing method invoked by the Java compiler.
     *
     * @param annotations The set of annotations being processed in this round.
     * @param roundEnv    The round environment providing AST elements.
     * @return True if annotations are claimed, false otherwise.
     */
    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        if (annotations.isEmpty()) return false;

        // Phase 1: Context & State Initialization
        // Must unconditionally re-init the context to prevent stale data during incremental builds.
        ProcessorContext.init(processingEnv);

        typeRegistry.clear();
        globalEntries.clear();

        StringBuilder tsOutput = new StringBuilder();
        StringBuilder tsGlobals = new StringBuilder();

        // Init parsers
        ExternalParser extParser = new ExternalParser(typeRegistry);
        WrapperParser wrapperParser = new WrapperParser();
        EventParser eventParser = new EventParser(typeRegistry);

        // Init generators
        JavaGenerator javaGen = new JavaGenerator();
        McpGenerator mcpGen = new McpGenerator(typeRegistry);
        TsGenerator tsGen = new TsGenerator(typeRegistry);

        try {
            /* ==== Phase 2: Manual External Types ==== */
            // Process explicit @ExternalType declarations. The Auto-Queue is DISABLED here.
            // This guarantees that explicit mappings take absolute precedence over automated ones.
            tsOutput.append(extParser.parseAndGenerateTs(roundEnv));

            // Pre-register all ScriptGlobal and ScriptWrapper types into the registry.
            // If they are used as parameter types elsewhere, they will resolve correctly without triggering the Auto-Queue.
            for (Element element : roundEnv.getElementsAnnotatedWith(ScriptGlobal.class)) {
                ScriptGlobal ann = element.getAnnotation(ScriptGlobal.class);
                if (ann != null) typeRegistry.registerExternalType(((TypeElement) element).asType(), element.getSimpleName().toString());
            }

            for (Element element : roundEnv.getElementsAnnotatedWith(ScriptWrapper.class)) {
                ScriptWrapper ann = element.getAnnotation(ScriptWrapper.class);
                String name = (ann != null && !ann.value().isBlank()) ? ann.value() : element.getSimpleName() + "Api";
                typeRegistry.registerExternalType(((TypeElement) element).asType(), name);
            }

            /* ==== Phase 4: Enable Auto-Queue ==== */
            // From this point forward, any UNKNOWN Java type encountered by the parsers 
            // will be captured by the TypeRegistry for automatic TypeScript export.
            typeRegistry.setAutoQueueEnabled(true);

            /* ==== Phase 3 (Repositioned): Fabric Events ==== */
            // Parses SAM interfaces. Because Auto-Queue is enabled, Minecraft/Fabric types 
            // (like MinecraftServer or ServerPlayerEntity) used in event callbacks are automatically queued.
            List<EventCategory> eventCategories = eventParser.parse(roundEnv);
            if (!eventCategories.isEmpty()) {
                saveFile("it.lycoris.automate.script.api", "EventsApi", javaGen.generateEventsApi(eventCategories));
                tsOutput.append(tsGen.generateEventsInterface(eventCategories));

                globalEntries.add(new GlobalRegistryEntry("Events", "it.lycoris.automate.script.api.EventsApi"));
                tsGlobals.append("declare const Events: EventsApi;\n");
            }

            /* ==== Phase 5: Core Generation (@ScriptGlobal and @ScriptWrapper) ==== */
            // Parses the public APIs. Any unrecognized parameter or return types are enrolled in the Auto-Queue.
            for (Element element : roundEnv.getElementsAnnotatedWith(ScriptGlobal.class)) {
                ScriptGlobal ann = element.getAnnotation(ScriptGlobal.class);
                if (ann == null) continue;

                WrapperClass model = wrapperParser.parse((TypeElement) element);

                tsOutput.append(tsGen.generateWrapperInterface(model));
                globalEntries.add(new GlobalRegistryEntry(ann.value(), model.originalFqn()));
                tsGlobals.append("declare const ").append(ann.value()).append(": ").append(model.wrapperName()).append(";\n");
            }

            for (Element element : roundEnv.getElementsAnnotatedWith(ScriptWrapper.class)) {
                WrapperClass model = wrapperParser.parse((TypeElement) element);

                saveFile(model.wrapperPackage(), model.wrapperName(), javaGen.generateWrapper(model));
                saveFile(model.wrapperPackage(), model.wrapperName() + "McpAdapter", mcpGen.generateAdapter(model));

                tsOutput.append(tsGen.generateWrapperInterface(model));
            }

            /* ==== Phase 6: Disable Auto-Queue ==== */
            // Halts discovery. We only perform a one-level-deep Auto-Export.
            // If we didn't disable this, generating the Ghost Types in Phase 7 would discover *their* 
            // return types, recursively exporting the entire Minecraft codebase.
            typeRegistry.setAutoQueueEnabled(false);

            /* ==== Phase 7: Flush Auto-Queue (Ghost Types) ==== */
            // Iterates through all captured unknown types and generates shallow, structural TypeScript interfaces for them.
            Set<TypeElement> pending = new LinkedHashSet<>(typeRegistry.getPendingAutoExports());
            for (TypeElement autoElement : pending) {
                tsOutput.append(extParser.generateAutoTs(autoElement));
                typeRegistry.markAsProcessed(autoElement.asType());
            }

            /* ==== Phase 8: Final File Output ==== */
            if (!globalEntries.isEmpty()) saveFile("it.lycoris.automate.script.api", "AutomateGlobalsRegistry", javaGen.generateGlobalsRegistry(globalEntries));
            saveTsFile(tsOutput.toString(), tsGlobals.toString());
        } catch (Exception e) {
            ProcessorContext.getInstance().logError("Fatal error during processing: " + e.getMessage());
            System.err.println("Fatal error during processing: " + e.getMessage());
        }

        return true;
    }

    /**
     * Emits a raw string payload into a new Java source file via the Filer API.
     *
     * @param pkg       The target package name.
     * @param className The target class name.
     * @param content   The fully formatted Java source code.
     * @throws Exception If file creation fails.
     */
    private void saveFile(String pkg, String className, String content) throws Exception {
        try (Writer writer = processingEnv.getFiler().createSourceFile(pkg + "." + className).openWriter()) {
            writer.write(content);
        }
    }

    /**
     * Emits the consolidated TypeScript definitions to the resources directory.
     *
     * @param interfaces The generated {@code declare interface} blocks.
     * @param globals    The generated {@code declare const} blocks.
     * @throws Exception If file I/O fails.
     */
    private void saveTsFile(String interfaces, String globals) throws Exception {
        File tsFile = new File("src/main/resources/api.d.ts");
        tsFile.getParentFile().mkdirs();

        try (PrintWriter writer = new PrintWriter(new FileWriter(tsFile))) {
            writer.print("// AUTO-GENERATED TYPESCRIPT DEFINITIONS. DO NOT MODIFY.\n");
            writer.print("// @ts-nocheck\n\n");
            writer.print(interfaces);
            writer.print("\n");
            writer.print(globals);
        }
    }
}