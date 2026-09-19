package it.lycoris.automate.npc.exception;

public class NpcSpawnDuplicateUuidException extends NpcException {
    public NpcSpawnDuplicateUuidException(String id) {
        super("Failed to spawn NPC with id: " + id + " because an entity with the same UUID already exists in the world.");
    }
}
