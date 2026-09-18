package it.lycoris.automate.processor;

import it.lycoris.automate.processor.generator.JavaGenerator;
import it.lycoris.automate.processor.generator.SecurityRegistryGenerator;
import it.lycoris.automate.processor.generator.TsGenerator;
import it.lycoris.automate.processor.loader.ExportLoader;
import it.lycoris.automate.processor.model.EventCategory;
import it.lycoris.automate.processor.model.ExternalTypeDefinition;
import it.lycoris.automate.processor.model.GlobalRegistryEntry;
import it.lycoris.automate.processor.parser.EventParser;
import it.lycoris.automate.processor.parser.ExternalParser;
import it.lycoris.automate.processor.registry.TypeRegistry;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.annotation.processing.SupportedOptions;
import javax.annotation.processing.SupportedSourceVersion;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;
import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

/**
 * The central Annotation Processor (APT) for the Automate framework.
 * <p>
 * This processor bridges native Fabric mod logic with the Rhino JavaScript engine and MCP AI context.
 * It analyzes JSON configurations to dynamically generate secure Java proxies, strictly-typed
 * TypeScript definitions ({@code .d.ts}), and the runtime security registry.
 * <p>
 * Execution is broken down into a strict pipeline to ensure deterministic type resolution
 * and correct functioning of the "Auto-Queue" (Ghost Type generation mechanism).
 */
@SupportedAnnotationTypes("*")
@SupportedOptions("automate.exports.dir")
@SupportedSourceVersion(SourceVersion.RELEASE_25)
public class AutomateProcessor extends AbstractProcessor {
    private final TypeRegistry typeRegistry = new TypeRegistry();
    private final List<GlobalRegistryEntry> globalEntries = new ArrayList<>();
    private boolean processed = false;

    /**
     * The core annotation processing method invoked by the Java compiler.
     *
     * @param annotations The set of annotations being processed in this round.
     * @param roundEnv    The round environment providing AST elements.
     * @return True if annotations are claimed, false otherwise.
     */
    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        if (processed || roundEnv.processingOver()) return false;
        processed = true;

        // Phase 1: Context & State Initialization
        ProcessorContext.init(processingEnv);

        typeRegistry.clear();
        globalEntries.clear();

        // Categorized output collectors for deterministic, sorted TypeScript emission.
        TreeMap<String, String> tsGlobalInterfaces = new TreeMap<>(); // Global interfaces (shared and not shared)
        TreeMap<String, String> tsEnums = new TreeMap<>();         // Enum type declarations
        TreeMap<String, String> tsExternalTypes = new TreeMap<>(); // External type interfaces (manual + ghost)
        TreeMap<String, String> tsConsts = new TreeMap<>();        // declare const globals

        // Init parsers & loaders
        ExternalParser extParser = new ExternalParser(typeRegistry);
        EventParser eventParser = new EventParser(typeRegistry);
        ExportLoader exportLoader = new ExportLoader();

        // Init generators
        JavaGenerator javaGen = new JavaGenerator();
        TsGenerator tsGen = new TsGenerator(typeRegistry);
        SecurityRegistryGenerator securityGen = new SecurityRegistryGenerator();

        try {
            /* ==== Phase 2: Manual External Types (JSON-driven) ==== */
            // Load export definitions from JSON files. The Auto-Queue is DISABLED here.
            List<ExternalTypeDefinition> exportDefinitions = exportLoader.loadDefinitions();
            extParser.parseAndGenerateTs(exportDefinitions, tsEnums, tsExternalTypes, tsGlobalInterfaces);

            // Register global entries from JSON
            for (ExternalTypeDefinition def : exportDefinitions) {
                if (def.getGlobal() != null && !def.getGlobal().isBlank()) {
                    TypeElement targetElement = processingEnv.getElementUtils().getTypeElement(def.getTarget());
                    if (targetElement != null) {
                        String tsName = targetElement.getSimpleName().toString();
                        globalEntries.add(new GlobalRegistryEntry(def.getGlobal(), def.getTarget(), def.isShared()));
                        tsConsts.put(def.getGlobal(), "declare const " + def.getGlobal() + ": " + tsName + ";\n");
                    }
                }
            }

            /* ==== Phase 3: Enable Auto-Queue ==== */
            // From this point forward, any UNKNOWN Java type encountered by the parsers 
            // will be captured by the TypeRegistry for automatic TypeScript export.
            typeRegistry.setAutoQueueEnabled(true);

            /* ==== Phase 4: Fabric Events ==== */
            // Parses SAM interfaces based on events.json.
            List<EventCategory> eventCategories = eventParser.parse();
            if (!eventCategories.isEmpty()) {
                saveFile("it.lycoris.automate.script.api", "EventsApi", javaGen.generateEventsApi(eventCategories));
                tsGlobalInterfaces.put("EventsApi", tsGen.generateEventsInterface(eventCategories));

                globalEntries.add(new GlobalRegistryEntry("Events", "it.lycoris.automate.script.api.EventsApi", true));
                tsConsts.put("Events", "declare const Events: EventsApi;\n");
            }

            /* ==== Phase 5: Disable Auto-Queue ==== */
            // Halts discovery. We only perform a one-level-deep Auto-Export.
            typeRegistry.setAutoQueueEnabled(false);

            /* ==== Phase 6: Flush Auto-Queue (Ghost Types) ==== */
            // Iterates through all captured unknown types and generates shallow, structural TypeScript interfaces for them.
            Set<TypeElement> pending = new LinkedHashSet<>(typeRegistry.getPendingAutoExports());
            for (TypeElement autoElement : pending) {
                extParser.generateAutoTs(autoElement, tsEnums, tsExternalTypes);
                typeRegistry.markAsProcessed(autoElement.asType());
            }

            /* ==== Phase 7: Generate Security Registry ==== */
            saveFile("it.lycoris.automate.script.api", "AutomateSecurityRegistry", securityGen.generateSecurityRegistry(extParser.getBlockedMembers()));

            /* ==== Phase 8: Final File Output ==== */
            // Assemble TypeScript in deterministic order
            StringBuilder tsOutput = new StringBuilder();
            for (String block : tsGlobalInterfaces.values()) tsOutput.append(block);
            for (String block : tsEnums.values()) tsOutput.append(block);
            for (String block : tsExternalTypes.values()) tsOutput.append(block);

            if (!globalEntries.isEmpty()) {
                saveFile("it.lycoris.automate.script.api", "AutomateGlobalsRegistry", javaGen.generateGlobalsRegistry(globalEntries));
            }
            
            StringBuilder finalConsts = new StringBuilder();
            for (String block : tsConsts.values()) finalConsts.append(block);
            
            saveTsFile(tsOutput.toString(), finalConsts.toString());
        } catch (Exception e) {
            ProcessorContext.getInstance().logError("Fatal error during processing: " + e.getMessage());
            System.err.println("Fatal error during processing: " + e.getMessage());
        }

        return false;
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