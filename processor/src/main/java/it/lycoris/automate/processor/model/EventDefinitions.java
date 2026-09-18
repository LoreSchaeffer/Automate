package it.lycoris.automate.processor.model;

import java.util.Collections;
import java.util.List;

/**
 * Represents the configuration for Event class parsing, loaded from events.json.
 */
public class EventDefinitions {
    private List<String> eventClasses;

    public List<String> getEventClasses() {
        return eventClasses != null ? eventClasses : Collections.emptyList();
    }
}
