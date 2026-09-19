package it.lycoris.automate.script.api;

import it.lycoris.automate.Automate;
import it.lycoris.automate.npc.Npc;
import it.lycoris.automate.npc.NpcManager;

import java.util.UUID;

/**
 * API for managing and interacting with Non-Player Characters (NPCs).
 * Provides methods to retrieve, create, and destroy NPCs.
 */
public class NpcApi {
    private final NpcManager manager;

    public NpcApi() {
        this.manager = Automate.getNpcManager();
    }

    /**
     * Gets an array of all currently loaded NPCs.
     *
     * @return An array of all NPCs.
     */
    public Npc[] getNpcs() {
        return manager.getNpcs().toArray(new Npc[0]);
    }

    /**
     * Gets an array of all currently loaded NPC string identifiers.
     *
     * @return An array of NPC IDs.
     */
    public String[] getNpcIds() {
        return manager.getNpcIds().toArray(new String[0]);
    }

    /**
     * Retrieves an NPC by its unique UUID.
     *
     * @param uuid The UUID of the NPC to find.
     * @return The NPC if found, null otherwise.
     */
    public Npc getNpcByUuid(UUID uuid) {
        return manager.getNpc(uuid).orElse(null);
    }

    /**
     * Retrieves an NPC by its string identifier.
     *
     * @param id The string ID of the NPC.
     * @return The NPC if found, null otherwise.
     */
    public Npc getNpcById(String id) {
        return manager.getNpcById(id).orElse(null);
    }

    /**
     * Checks if an NPC exists by its UUID.
     *
     * @param uuid The UUID to check.
     * @return true if the NPC exists, false otherwise.
     */
    public boolean npcExistsByUuid(UUID uuid) {
        return manager.exists(uuid);
    }

    /**
     * Checks if an NPC exists by its string identifier.
     *
     * @param id The string ID to check.
     * @return true if the NPC exists, false otherwise.
     */
    public boolean npcExistsById(String id) {
        return manager.exists(id);
    }

    /**
     * Creates a new NPC from the provided builder.
     *
     * @param builder The configured NPC builder.
     * @return The created NPC.
     */
    public Npc createNpc(Npc.Builder builder) {
        return builder.build();
    }

    /**
     * Destroys an NPC by its string identifier, removing it from the world.
     *
     * @param id The string ID of the NPC to destroy.
     */
    public void destroyNpc(String id) {
        manager.destroyNpc(id);
    }
}
