package it.lycoris.automate.script.api;

import it.lycoris.automate.Automate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;

public class DataStorageApi {
    private static final Logger LOG = LoggerFactory.getLogger(DataStorageApi.class);
    private static final Path DATA_DIR = Automate.MOD_DIR.resolve("data");
    private final String scriptId;
    private final Path scriptDataDir;

    public DataStorageApi(String scriptId) {
        this.scriptId = scriptId;
        this.scriptDataDir = DATA_DIR.resolve(scriptId);

        if (!Files.exists(scriptDataDir)) {
            try {
                Files.createDirectories(scriptDataDir);
            } catch (Exception e) {
                LOG.error("Failed to create data directory for script '{}': {}", scriptId, e.getMessage(), e);
            }
        }
    }

    public String getScriptId() {
        return scriptId;
    }
}
