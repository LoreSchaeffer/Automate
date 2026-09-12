package it.lycoris.automate;

import com.google.common.base.Preconditions;
import com.mojang.brigadier.CommandDispatcher;
import it.lycoris.automate.commands.AScriptCommand;
import it.lycoris.automate.commands.NpcCommand;
import it.lycoris.automate.data.NpcSavedData;
import it.lycoris.automate.npc.Npc;
import it.lycoris.automate.script.ScriptManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.Mannequin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class Automate implements ModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger(Automate.class);
    private static MinecraftServer server = null;
    private static final Map<UUID, Npc> ACTIVE_NPCS = new ConcurrentHashMap<>();

    @Override
    @SuppressWarnings("resource")
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, ctx, _) -> registerCommands(dispatcher, ctx));

        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            Automate.server = server;
            ScriptManager.init();
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(_ -> saveActiveNpcs());
        ServerLifecycleEvents.BEFORE_SAVE.register((_, _, _) -> saveActiveNpcs());

        ServerEntityEvents.ENTITY_LOAD.register((entity, _) -> {
            if (!(entity instanceof Mannequin mannequin)) return;

            NpcSavedData.get().getNpcByUUID(mannequin.getUUID()).ifPresent(data -> {
                Npc existingNpc = ACTIVE_NPCS.get(mannequin.getUUID());
                if (existingNpc != null) {
                    existingNpc.setEntity(mannequin);
                } else {
                    Npc npc = new Npc(data, mannequin);
                    ACTIVE_NPCS.put(npc.getUUID(), npc);
                }
            });
        });

        ServerTickEvents.END_SERVER_TICK.register(_ -> ScriptManager.onServerTick());

        ServerTickEvents.END_LEVEL_TICK.register(level -> ACTIVE_NPCS.values().forEach(npc -> {
            if (npc.level() != level) return;

            try {
                npc.tick();
            } catch (Exception e) {
                LOG.error("Error occurred during NPC '{}' tick: {}", npc.data().id(), e.getMessage(), e);
            }
        }));

        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, damageSource, _) -> {
            if (entity.getType().equals(EntityTypes.MANNEQUIN)) {
                Npc npc = ACTIVE_NPCS.get(entity.getUUID());
                if (npc != null) npc.onDeath(damageSource);
            }

            return true;
        });
    }

    public static MinecraftServer getServer() {
        if (server == null) throw new IllegalStateException("Server is not initialized yet");
        return server;
    }

    public static void registerNpc(@NotNull Npc npc) {
        Preconditions.checkNotNull(npc, "npc");
        ACTIVE_NPCS.put(npc.getUUID(), npc);
    }

    public static Collection<Npc> getNpcs() {
        return ACTIVE_NPCS.values();
    }

    public static @Nullable Npc getNpc(UUID uuid) {
        return ACTIVE_NPCS.get(uuid);
    }

    public static Npc removeNpc(UUID uuid) {
        return ACTIVE_NPCS.remove(uuid);
    }

    public static void broadcastSystemMessage(Component component) {
        server.getPlayerList().broadcastSystemMessage(component, false);
    }

    private void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext ctx) {
        NpcCommand.register(dispatcher, ctx);
        AScriptCommand.register(dispatcher, ctx);
    }

    private void saveActiveNpcs() {
        NpcSavedData savedData = NpcSavedData.get();
        ACTIVE_NPCS.values().forEach(npc -> {
            CompoundTag tag = new CompoundTag();
            npc.save(tag);
            savedData.updateNpcData(npc.data().id(), tag);
        });
    }
}
