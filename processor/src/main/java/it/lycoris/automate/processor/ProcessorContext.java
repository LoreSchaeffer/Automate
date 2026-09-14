package it.lycoris.automate.processor;

import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.Diagnostic;

/**
 * Shared context for the annotation processor to avoid passing ProcessingEnvironment everywhere.
 */
public class ProcessorContext {
    private static ProcessorContext instance;
    private final ProcessingEnvironment env;

    private ProcessorContext(ProcessingEnvironment env) {
        this.env = env;
    }

    public static void init(ProcessingEnvironment env) {
        if (env == null) throw new IllegalArgumentException("ProcessingEnvironment cannot be null!");
        if (ProcessorContext.instance != null) throw new IllegalStateException("Already initialized!");

        instance = new ProcessorContext(env);
    }

    public static ProcessorContext getInstance() {
        if (instance == null) throw new IllegalStateException("ProcessorContext not initialized!");
        return instance;
    }

    public Elements getElements() {
        return env.getElementUtils();
    }

    public Types getTypes() {
        return env.getTypeUtils();
    }

    public Filer getFiler() {
        return env.getFiler();
    }

    public Messager getMessager() {
        return env.getMessager();
    }

    public void logError(String message) {
        getMessager().printMessage(Diagnostic.Kind.ERROR, message);
    }

    public void logWarning(String message) {
        getMessager().printMessage(Diagnostic.Kind.WARNING, message);
    }
}
