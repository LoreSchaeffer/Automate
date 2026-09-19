package it.lycoris.automate.npc.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.lycoris.automate.Automate;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class NpcSavedData extends SavedData {
    private static final Codec<NpcData> NPC_ENTRY_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("id").forGetter(NpcData::id),
            UUIDUtil.CODEC.fieldOf("uuid").forGetter(NpcData::uuid),
            ComponentSerialization.CODEC.fieldOf("name").forGetter(NpcData::name),
            Level.RESOURCE_KEY_CODEC.fieldOf("dimension").forGetter(NpcData::dimension),
            Vec3.CODEC.fieldOf("pos").forGetter(NpcData::pos),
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

    public Map<String, NpcData> getNpcs() {
        return this.npcs;
    }

    public void put(NpcData data) {
        this.npcs.put(data.id(), data);
        this.setDirty();
    }

    public void remove(String id) {
        this.npcs.remove(id);
        this.setDirty();
    }

    public boolean containsNpc(String id) {
        return this.npcs.containsKey(id);
    }

    public Optional<NpcData> getNpc(String id) {
        return Optional.ofNullable(this.npcs.get(id));
    }

    public Optional<NpcData> findByUuid(UUID uuid) {
        return this.npcs.values().stream()
                .filter(data -> data.uuid().equals(uuid))
                .findFirst();
    }
}
