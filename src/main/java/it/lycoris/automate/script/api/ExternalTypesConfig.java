package it.lycoris.automate.script.api;

import it.lycoris.automate.processor.annotation.ExternalType;
import it.lycoris.automate.processor.annotation.ExternalTypes;
import net.minecraft.core.BlockPos;

@ExternalTypes({
        @ExternalType(target = BlockPos.class)
})
public class ExternalTypesConfig {
}
