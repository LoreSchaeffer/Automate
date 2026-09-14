package it.lycoris.automate.processor.model;

import java.util.List;

public record EventCategory(
        String categoryName,
        String originalTargetClass,
        List<EventMethod> events
) {
}
