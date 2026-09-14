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
import java.util.List;
import java.util.Set;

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

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        if (annotations.isEmpty()) return false;

        ProcessorContext.init(processingEnv);

        typeRegistry.clear();
        globalEntries.clear();

        StringBuilder tsOutput = new StringBuilder();
        StringBuilder tsGlobals = new StringBuilder();

        // Init parsers
        ExternalParser extParser = new ExternalParser(typeRegistry);
        WrapperParser wrapperParser = new WrapperParser(typeRegistry);
        EventParser eventParser = new EventParser(typeRegistry);

        // Init generators
        JavaGenerator javaGen = new JavaGenerator(typeRegistry);
        McpGenerator mcpGen = new McpGenerator(typeRegistry);
        TsGenerator tsGen = new TsGenerator(typeRegistry);

        try {
            // External Types (Populate TypeRegistry)
            tsOutput.append(extParser.parseAndGenerateTs(roundEnv));

            // Fabric Events
            List<EventCategory> eventCategories = eventParser.parse(roundEnv);
            if (!eventCategories.isEmpty()) {
                saveFile("it.lycoris.automate.script.api", "EventsApi", javaGen.generateEventsApi(eventCategories));
                tsOutput.append(tsGen.generateEventsInterface(eventCategories));

                globalEntries.add(new GlobalRegistryEntry("events", "it.lycoris.automate.script.api.EventsApi"));
                tsGlobals.append("declare const events: EventsApi;\n");
            }

            // @ScriptGlobal (Only TS + Registry)
            for (Element element : roundEnv.getElementsAnnotatedWith(ScriptGlobal.class)) {
                ScriptGlobal ann = element.getAnnotation(ScriptGlobal.class);
                if (ann == null) continue;

                WrapperClass model = wrapperParser.parse((TypeElement) element);

                tsOutput.append(tsGen.generateWrapperInterface(model));
                globalEntries.add(new GlobalRegistryEntry(ann.value(), model.originalFqn()));
                tsGlobals.append("declare const ").append(ann.value()).append(": ").append(model.wrapperName()).append(";\n");
            }

            // @ScriptWrapper (Java Wrapper + MCP + TS) ===
            for (Element element : roundEnv.getElementsAnnotatedWith(ScriptWrapper.class)) {
                WrapperClass model = wrapperParser.parse((TypeElement) element);

                saveFile(model.wrapperPackage(), model.wrapperName(), javaGen.generateWrapper(model));
                saveFile(model.wrapperPackage(), model.wrapperName() + "McpAdapter", mcpGen.generateAdapter(model));

                tsOutput.append(tsGen.generateWrapperInterface(model));
            }

            // Saving Global Registry & TypeScript ===
            if (!globalEntries.isEmpty()) saveFile("it.lycoris.automate.script.api", "AutomateGlobalsRegistry", javaGen.generateGlobalsRegistry(globalEntries));
            saveTsFile(tsOutput.toString(), tsGlobals.toString());
        } catch (Exception e) {
            ProcessorContext.getInstance().logError("Fatal error during processing: " + e.getMessage());
            System.err.println("Fatal error during processing: " + e.getMessage());
        }

        return true;
    }

    private void saveFile(String pkg, String className, String content) throws Exception {
        try (Writer writer = processingEnv.getFiler().createSourceFile(pkg + "." + className).openWriter()) {
            writer.write(content);
        }
    }

    private void saveTsFile(String interfaces, String globals) throws Exception {
        File tsFile = new File("src/main/resources/api.d.ts");
        tsFile.getParentFile().mkdirs();

        try (PrintWriter writer = new PrintWriter(new FileWriter(tsFile))) {
            writer.print("// AUTO-GENERATED TYPESCRIPT DEFINITIONS. DO NOT MODIFY.\n\n");
            writer.print(interfaces);
            writer.print("\n");
            writer.print(globals);
        }
    }
}