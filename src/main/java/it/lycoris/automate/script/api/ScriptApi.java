package it.lycoris.automate.script.api;

import it.lycoris.automate.Automate;
import it.lycoris.automate.npc.Npc;
import it.lycoris.automate.processor.annotation.ExternalType;
import it.lycoris.automate.processor.annotation.ExternalTypes;
import it.lycoris.automate.processor.annotation.ScriptGlobal;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@ScriptGlobal("api")
@ExternalTypes({
        @ExternalType(target = BlockPos.class)
})
public class ScriptApi {
    private static final Logger LOG = LoggerFactory.getLogger(ScriptApi.class);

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

    public void broadcast(String message) {
        Automate.broadcastSystemMessage(Component.literal(message));
    }

    public void log(String message) {
        LOG.info(message);
    }
}
