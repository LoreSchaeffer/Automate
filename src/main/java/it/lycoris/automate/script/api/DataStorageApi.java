package it.lycoris.automate.script.api;

import it.lycoris.automate.Automate;

import java.nio.file.Files;
import java.nio.file.Path;

public class DataStorageApi {
    private static final Path DATA_DIR = Automate.MOD_DIR.resolve("data");

    static {
        if (!Files.exists(DATA_DIR)) {
            try {
                Files.createDirectories(DATA_DIR);
            } catch (Exception e) {
                Automate.LOG.error("Failed to create data directory: {}", e.getMessage(), e);
            }
        }
    }
}
