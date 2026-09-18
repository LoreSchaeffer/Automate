package it.lycoris.automate.config;

import io.wispforest.owo.config.annotation.Config;
import io.wispforest.owo.config.annotation.Modmenu;
import it.lycoris.automate.Automate;

@Config(name = Automate.MODID, wrapperName = "AutomateConfig")
@Modmenu(modId = Automate.MODID)
public class AutomateConfigModel {
    // Docs: https://docs.wispforest.io/owo/config/getting-started
    public int test = 10;
    public boolean toggle = false;
    public Choices choices = Choices.B_CHOICE;

    public enum Choices {
        A_CHOICE,
        B_CHOICE,
    }
}
