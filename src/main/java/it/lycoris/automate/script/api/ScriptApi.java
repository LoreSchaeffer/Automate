package it.lycoris.automate.script.api;

import it.lycoris.automate.Automate;
import it.lycoris.automate.npc.Npc;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ScriptApi {
    private static final Logger LOG = LoggerFactory.getLogger(ScriptApi.class);

    public NpcScriptContext getNpc(String id) {
        for (Npc npc : Automate.getNpcs()) {
            if (npc.data().id().equalsIgnoreCase(id)) return new NpcScriptContext(npc);
        }

        return null;
    }

    public NpcScriptContext[] getNpcs() {
        return Automate.getNpcs()
                .stream()
                .map(NpcScriptContext::new)
                .toArray(NpcScriptContext[]::new);
    }

    public String[] getNpcIds() {
        return Automate.getNpcs()
                .stream()
                .map(Npc::getId)
                .toArray(String[]::new);
    }

    public void broadcast(String message) {
        Automate.broadcastSystemMessage(Component.literal(message));
    }

    public void log(String message) {
        LOG.info(message);
    }
}
