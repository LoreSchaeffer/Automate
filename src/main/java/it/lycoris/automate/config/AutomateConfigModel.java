package it.lycoris.automate.config;

import io.wispforest.owo.config.annotation.Config;
import io.wispforest.owo.config.annotation.Modmenu;
import it.lycoris.automate.Automate;

@Config(name = Automate.MODID, wrapperName = "AutomateConfig")
@Modmenu(modId = Automate.MODID)
public class AutomateConfigModel {
    // Docs: https://docs.wispforest.io/owo/config/getting-started

    public boolean scriptDataContextIsolation = true;
}
