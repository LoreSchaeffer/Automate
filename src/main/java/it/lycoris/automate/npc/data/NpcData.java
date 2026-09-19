package it.lycoris.automate.npc.data;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public record NpcData(
        String id,
        UUID uuid,
        Component name,
        ResourceKey<Level> dimension,
        Vec3 pos,
        CompoundTag data
) {
}
