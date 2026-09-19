package it.lycoris.automate.config;

import io.wispforest.owo.config.annotation.Config;
import io.wispforest.owo.config.annotation.Modmenu;
import io.wispforest.owo.config.annotation.Nest;
import io.wispforest.owo.config.annotation.SectionHeader;
import it.lycoris.automate.Automate;

// Docs: https://docs.wispforest.io/owo/config/getting-started

@Config(name = Automate.MODID, wrapperName = "AutomateConfig")
@Modmenu(modId = Automate.MODID)
public class AutomateConfigModel {
    @SectionHeader("scriptSettings")
    public boolean scriptDataContextIsolation = true;

    @SectionHeader("npcSettings")

    @Nest
    public NpcSettings npcDefSettings = new NpcSettings();
    @Nest
    public NpcSettings npcSettings = new NpcSettings();

    public static class NpcSettings {
        public boolean canPickupItems = true;
        public boolean isCreative = false;
        public boolean chunkLoading = true;
        public boolean invisibleToMobs = true;
        public boolean showDeathMessage = true;
    }
}
