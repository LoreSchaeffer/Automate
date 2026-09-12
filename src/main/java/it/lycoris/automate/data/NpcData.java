package it.lycoris.automate.data;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.UUID;

public record NpcData(
        String id,
        UUID uuid,
        String name,
        ResourceKey<Level> dimension,
        BlockPos pos,
        CompoundTag data
) {
}
