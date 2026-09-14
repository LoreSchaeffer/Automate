package it.lycoris.automate.processor.model;

import java.util.List;

public record WrapperMethod(
        String name,
        String returnTypeFqn,
        String tsDescription,
        List<WrapperParam> params
) {
}
