package it.lycoris.automate.processor.model;

import java.util.List;

/**
 * Represents a logical grouping of Fabric events extracted during the Annotation Processing phase.
 * <p>
 * During Phase 3, the {@code EventParser} scans classes annotated with {@code @ScriptEvent}
 * (e.g., {@code ServerTickEvents}) and groups the parsed SAM interfaces (Single Abstract Method)
 * into instances of this record. This model is subsequently used by the {@code JavaGenerator}
 * to emit the Java {@code EventsApi} adapter, and by the {@code TsGenerator} to emit the
 * TypeScript {@code EventsApi} interface.
 *
 * @param categoryName        The camelCase name of the category (e.g., "serverTickEvents").
 *                            This dictates the property name in the global {@code Events} JavaScript object.
 * @param originalTargetClass The fully qualified name of the Fabric event class
 *                            (e.g., "net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents").
 * @param events              The list of discrete event methods (e.g., {@code onStartTick}) contained within this category.
 */
public record EventCategory(
        String categoryName,
        String originalTargetClass,
        List<EventMethod> events
) {
}
