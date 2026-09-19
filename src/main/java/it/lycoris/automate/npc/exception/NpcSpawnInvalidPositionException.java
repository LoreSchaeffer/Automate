package it.lycoris.automate.npc.exception;

import net.minecraft.world.phys.Vec3;

public class NpcSpawnInvalidPositionException extends NpcException {
    public NpcSpawnInvalidPositionException(String id, Vec3 pos) {
        super("NPC with id '" + id + "' cannot be spawned at position " + pos);
    }
}
