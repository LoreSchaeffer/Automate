package it.lycoris.automate.processor.model;

import java.util.ArrayList;
import java.util.List;

public record WrapperClass(
        String wrapperPackage,
        String wrapperName,
        String originalFqn,
        String originalSimpleName,
        List<WrapperField> fields,
        List<WrapperMethod> methods
) {
    public WrapperClass(String wrapperPackage, String wrapperName, String originalFqn, String originalSimpleName) {
        this(wrapperPackage, wrapperName, originalFqn, originalSimpleName, new ArrayList<>(), new ArrayList<>());
    }
}
