package it.lycoris.automate.script.api;

import it.lycoris.automate.Automate;
import it.lycoris.automate.npc.Npc;

public class ScriptApi {
    public NpcApi getNpc(String id) {
        for (Npc npc : Automate.getNpcs()) {
            if (npc.data().id().equalsIgnoreCase(id)) return new NpcApi(npc);
        }

        return null;
    }

    public NpcApi[] getNpcs() {
        return Automate.getNpcs()
                .stream()
                .map(NpcApi::new)
                .toArray(NpcApi[]::new);
    }

    public String[] getNpcIds() {
        return Automate.getNpcs()
                .stream()
                .map(Npc::getId)
                .toArray(String[]::new);
    }
}
