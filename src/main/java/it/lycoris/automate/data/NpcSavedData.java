package it.lycoris.automate.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.lycoris.automate.Automate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class NpcSavedData extends SavedData {
    private static final Codec<NpcData> NPC_ENTRY_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(NpcData::id),
            UUIDUtil.CODEC.fieldOf("uuid").forGetter(NpcData::uuid),
            Codec.STRING.fieldOf("name").forGetter(NpcData::name),
            Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(NpcData::dimension),
            BlockPos.CODEC.fieldOf("pos").forGetter(NpcData::pos),
            CompoundTag.CODEC.optionalFieldOf("npcData", new CompoundTag()).forGetter(NpcData::data)
    ).apply(instance, NpcData::new));
    private static final Codec<NpcSavedData> CODEC = NPC_ENTRY_CODEC.listOf().xmap(
            entries -> {
                NpcSavedData data = new NpcSavedData();

                for (NpcData entry : entries) {
                    data.npcs.put(entry.id(), entry);
                }

                return data;
            },
            data -> List.copyOf(data.npcs.values())
    );
    private static final SavedDataType<NpcSavedData> TYPE = new SavedDataType<>(
            Identifier.fromNamespaceAndPath("automate", "npcs"),
            NpcSavedData::new,
            CODEC,
            DataFixTypes.LEVEL
    );

    private final Map<String, NpcData> npcs = new ConcurrentHashMap<>();

    private NpcSavedData() {
    }

    @SuppressWarnings("resource")
    public static NpcSavedData get() {
        return Automate.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public void addNpc(NpcData npcData) {
        npcs.put(npcData.id(), npcData);
        setDirty();
    }

    public void updateNpcData(String id, CompoundTag newData) {
        NpcData old = npcs.get(id);
        if (old == null) return;

        npcs.put(id, new NpcData(old.id(), old.uuid(), old.name(), old.dimension(), old.pos(), newData));
        setDirty();
    }

    public void removeNpc(String id) {
        npcs.remove(id);
        setDirty();
    }

    public void removeNpcByUUID(UUID uuid) {
        npcs.values().removeIf(entry -> entry.uuid().equals(uuid));
        setDirty();
    }

    public Optional<NpcData> getNpc(String id) {
        return Optional.ofNullable(npcs.get(id));
    }

    public Optional<NpcData> getNpcByUUID(UUID uuid) {
        return npcs.values().stream()
                .filter(entry -> entry.uuid().equals(uuid))
                .findFirst();
    }

    public boolean containsNpc(String id) {
        return npcs.containsKey(id);
    }

    public boolean containsNpcByUUID(UUID uuid) {
        return npcs.values().stream().anyMatch(entry -> entry.uuid().equals(uuid));
    }

    public Map<String, NpcData> getNpcs() {
        return Collections.unmodifiableMap(npcs);
    }
}
