package it.lycoris.automate.npc.exception;

public class NpcSpawnException extends NpcException {
    public NpcSpawnException(String id) {
        super("Failed to spawn NPC with id: " + id);
    }
}
