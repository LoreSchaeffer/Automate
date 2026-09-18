package it.lycoris.automate.processor.loader;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import it.lycoris.automate.processor.ProcessorContext;
import it.lycoris.automate.processor.model.ExternalTypeDefinition;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Discovers and deserializes JSON export definition files from the configured exports directory.
 * <p>
 * Reads the directory path from the {@code automate.exports.dir} compiler option.
 * Each {@code *.json} file in that directory is parsed into an {@link ExternalTypeDefinition}.
 * <p>
 * Validation rules applied per file:
 * <ul>
 *     <li>The {@code target} field must be present and non-blank.</li>
 *     <li>The {@code include} and {@code exclude} lists are mutually exclusive.</li>
 * </ul>
 * Malformed files are reported as compiler errors and skipped.
 */
public class ExportLoader {
    private static final String OPTION_KEY = "automate.exports.dir";
    private final Gson gson = new Gson();

    /**
     * Loads all valid export definitions from the configured directory.
     * <p>
     * If the compiler option is missing or the directory does not exist, an empty list is returned
     * and a warning is emitted.
     *
     * @return A list of validated {@link ExternalTypeDefinition} instances.
     */
    public List<ExternalTypeDefinition> loadDefinitions() {
        ProcessorContext context = ProcessorContext.getInstance();
        String dirPath = context.getOptions().get(OPTION_KEY);

        if (dirPath == null || dirPath.isBlank()) {
            context.logWarning("Compiler option '" + OPTION_KEY + "' is not set. Skipping JSON export loading.");
            return Collections.emptyList();
        }

        Path exportsDir = Path.of(dirPath);
        if (!Files.isDirectory(exportsDir)) {
            context.logWarning("Exports directory does not exist: " + exportsDir + ". Skipping JSON export loading.");
            return Collections.emptyList();
        }

        List<ExternalTypeDefinition> definitions = new ArrayList<>();

        try (java.util.stream.Stream<Path> paths = Files.walk(exportsDir)) {
            paths.filter(Files::isRegularFile)
                 .filter(p -> p.toString().endsWith(".json"))
                 .filter(p -> !p.getFileName().toString().equalsIgnoreCase("events.json"))
                 .forEach(file -> {
                     ExternalTypeDefinition def = parseFile(file, context);
                     if (def != null) definitions.add(def);
                 });
        } catch (IOException e) {
            context.logError("Failed to read exports directory recursively: " + exportsDir + " — " + e.getMessage());
        }

        return definitions;
    }

    /**
     * Parses and validates a single JSON export file.
     *
     * @param file    The path to the JSON file.
     * @param context The processor context for error reporting.
     * @return A validated definition, or null if the file is invalid.
     */
    private ExternalTypeDefinition parseFile(Path file, ProcessorContext context) {
        String fileName = file.getFileName().toString();

        try (Reader reader = Files.newBufferedReader(file)) {
            ExternalTypeDefinition def = gson.fromJson(reader, ExternalTypeDefinition.class);

            if (def == null) {
                context.logError("Export file '" + fileName + "' is empty or contains invalid JSON.");
                return null;
            }

            if (def.getTarget() == null || def.getTarget().isBlank()) {
                context.logError("Export file '" + fileName + "' is missing required 'target' field.");
                return null;
            }

            if (!def.getInclude().isEmpty() && !def.getExclude().isEmpty()) {
                context.logError("Export file '" + fileName + "' cannot have both 'include' and 'exclude' populated simultaneously.");
                return null;
            }

            return def;
        } catch (JsonSyntaxException e) {
            context.logError("Export file '" + fileName + "' contains malformed JSON: " + e.getMessage());
            return null;
        } catch (IOException e) {
            context.logError("Failed to read export file '" + fileName + "': " + e.getMessage());
            return null;
        }
    }
}
