package it.lycoris.automate.npc;

import com.google.common.base.Preconditions;
import it.lycoris.automate.Automate;
import it.lycoris.automate.npc.data.NpcData;
import it.lycoris.automate.npc.data.NpcSavedData;
import it.lycoris.automate.mixin.MobAccessor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static it.lycoris.automate.Automate.NPC_TICKET;
import static it.lycoris.automate.Automate.getServer;

public class NpcManager {
    private static final Logger LOG = LoggerFactory.getLogger(NpcManager.class);
    private static final Map<UUID, Npc> ACTIVE_NPCS = new ConcurrentHashMap<>();

    public NpcManager() {
        Automate.registerConfigObserver(Automate.CONFIG.keys.npcSettings_canPickupItems, Boolean.class, newValue -> {
            if (!newValue) this.getNpcs().forEach(npc -> npc.setCanPickupItems(false));
        });

        Automate.registerConfigObserver(Automate.CONFIG.keys.npcSettings_isCreative, Boolean.class, newValue -> {
            if (!newValue) this.getNpcs().forEach(npc -> npc.setCreative(false));
        });

        Automate.registerConfigObserver(Automate.CONFIG.keys.npcSettings_chunkLoading, Boolean.class, newValue -> {
            if (!newValue) this.getNpcs().forEach(npc -> npc.setChunkLoading(false));
        });

        Automate.registerConfigObserver(Automate.CONFIG.keys.npcSettings_invisibleToMobs, Boolean.class, newValue -> {
            if (!newValue) this.getNpcs().forEach(npc -> npc.setInvisibleToMobs(false));
        });

        Automate.registerConfigObserver(Automate.CONFIG.keys.npcSettings_showDeathMessage, Boolean.class, newValue -> {
            if (!newValue) this.getNpcs().forEach(npc -> npc.setShowDeathMessage(false));
        });
    }

    public void load() {
        NpcSavedData savedData = NpcSavedData.get();
        MinecraftServer server = Automate.getServer();

        savedData.getNpcs()
                .values()
                .forEach(data -> {
                    if (data.data().getBoolean("chunkLoading").orElse(false)) {
                        ServerLevel level = server.getLevel(data.dimension());
                        if (level != null) loadChunks(level, data.pos());
                    }
                });
    }

    public void save() {
        ACTIVE_NPCS.values().forEach(this::markDirty);
    }

    public void onEntityLoad(Entity entity) {
        if (entity instanceof Mannequin mannequin) {
            NpcSavedData.get()
                    .findByUuid(mannequin.getUUID())
                    .ifPresent(data -> {
                        Npc existingNpc = ACTIVE_NPCS.get(mannequin.getUUID());

                        if (existingNpc != null) {
                            existingNpc.setEntity(mannequin);
                        } else {
                            Npc npc = new Npc(data, mannequin);
                            ACTIVE_NPCS.put(npc.getUUID(), npc);
                        }
                    });
        }

        // Treat NPC like players as target for hostile mobs
        if (entity instanceof Mob mob && entity instanceof Enemy && !(entity instanceof NeutralMob)) {
            ((MobAccessor) mob).getTargetSelector().addGoal(2, new NearestAttackableTargetGoal<>(
                    mob,
                    Mannequin.class,
                    10,
                    true,
                    false,
                    (target, _) -> {
                        Npc npc = ACTIVE_NPCS.get(target.getUUID());
                        return npc != null && !npc.isInvisibleToMobs() && !npc.isCreative();
                    }
            ));
        }
    }

    @SuppressWarnings("resource")
    public void onLevelTick(ServerLevel level) {
        ACTIVE_NPCS.values().forEach(npc -> {
            if (npc.level() != level) return;

            try {
                npc.tick();
            } catch (Exception e) {
                LOG.warn("Error occurred during NPC '{}' tick: {}", npc.data().id(), e.getMessage(), e);
            }
        });
    }

    public boolean onAllowDeath(Entity entity, DamageSource damageSource) {
        if (entity.getType().equals(EntityTypes.MANNEQUIN)) {
            Npc npc = ACTIVE_NPCS.get(entity.getUUID());
            if (npc != null) npc.onDeath(damageSource);
        }

        return true;
    }

    public Collection<Npc> getNpcs() {
        return ACTIVE_NPCS.values();
    }

    public List<String> getNpcIds() {
        return ACTIVE_NPCS.values().stream()
                .map(npc -> npc.data().id())
                .toList();
    }

    public Optional<Npc> getNpc(UUID uuid) {
        return Optional.ofNullable(ACTIVE_NPCS.get(uuid));
    }

    public Optional<Npc> getNpcById(String id) {
        return ACTIVE_NPCS.values().stream()
                .filter(npc -> npc.data().id().equals(id))
                .findFirst();
    }

    public boolean exists(String id) {
        return NpcSavedData.get().containsNpc(id);
    }

    public boolean exists(UUID uuid) {
        return ACTIVE_NPCS.containsKey(uuid);
    }

    @SuppressWarnings("resource")
    public void markDirty(Npc npc) {
        CompoundTag tag = new CompoundTag();
        npc.save(tag);

        NpcData current = npc.data();
        NpcData updated = new NpcData(
                current.id(),
                current.uuid(),
                current.name(),
                npc.level().dimension(),
                npc.getPosition(),
                tag
        );

        NpcSavedData.get().put(updated);
    }

    /* ==== CHUNK LOADING ==== */

    public void loadChunks(@NotNull ServerLevel level, @NotNull Vec3 pos) {
        Preconditions.checkNotNull(level, "level");
        Preconditions.checkNotNull(pos, "pos");

        loadChunks(level, new ChunkPos(((int) pos.x()) >> 4, ((int) pos.z()) >> 4));
    }

    public void loadChunks(@NotNull ServerLevel level, @NotNull ChunkPos chunkPos) {
        Preconditions.checkNotNull(level, "level");
        Preconditions.checkNotNull(chunkPos, "chunkPos");

        int loadDistance = getServer().getPlayerList().getSimulationDistance();
        level.getChunkSource().addTicketWithRadius(NPC_TICKET, chunkPos, loadDistance);
    }

    public void unloadChunks(@NotNull ServerLevel level, @NotNull ChunkPos chunkPos) {
        Preconditions.checkNotNull(level, "level");
        Preconditions.checkNotNull(chunkPos, "chunkPos");

        int loadDistance = getServer().getPlayerList().getSimulationDistance();
        level.getChunkSource().removeTicketWithRadius(NPC_TICKET, chunkPos, loadDistance);
    }

    /* ==== NPC LIFECYCLE ==== */

    public void registerNpc(@NotNull Npc npc) {
        Preconditions.checkNotNull(npc, "npc");

        ACTIVE_NPCS.put(npc.getUUID(), npc);
        markDirty(npc);
    }

    public void destroyNpc(@NotNull String id) {
        Preconditions.checkNotNull(id, "id");

        NpcSavedData savedData = NpcSavedData.get();
        NpcData npcData = savedData.getNpc(id).orElse(null);
        if (npcData == null) return;

        Npc activeNpc = removeNpc(npcData.uuid());

        ServerLevel level = getServer().getLevel(npcData.dimension());
        if (level != null) {
            if (activeNpc != null && activeNpc.entity() != null && !activeNpc.entity().isRemoved()) {
                activeNpc.entity().discard();
            } else {
                int chunkX = ((int) npcData.pos().x()) >> 4;
                int chunkZ = ((int) npcData.pos().z()) >> 4;
                level.getChunk(chunkX, chunkZ, ChunkStatus.FULL, true);

                Entity entity = level.getEntity(npcData.uuid());
                if (entity != null) entity.discard();
            }
        }

        savedData.remove(id);
    }

    @SuppressWarnings("resource")
    private Npc removeNpc(UUID uuid) {
        Npc npc = ACTIVE_NPCS.remove(uuid);

        if (npc != null && npc.isChunkLoading() && npc.level() != null) {
            unloadChunks(npc.level(), npc.entity().chunkPosition());
            npc.setChunkLoading(false);
        }

        return npc;
    }
}
