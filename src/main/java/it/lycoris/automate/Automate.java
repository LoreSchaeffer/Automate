package it.lycoris.automate;

import com.google.common.base.Preconditions;
import com.mojang.brigadier.CommandDispatcher;
import io.wispforest.owo.config.Option;
import it.lycoris.automate.commands.AScriptCommand;
import it.lycoris.automate.commands.NpcCommand;
import it.lycoris.automate.config.AutomateConfig;
import it.lycoris.automate.data.NpcSavedData;
import it.lycoris.automate.mixin.MobAccessor;
import it.lycoris.automate.npc.Npc;
import it.lycoris.automate.script.ScriptManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public class Automate implements ModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger(Automate.class);
    public static final String MODID = "automate";
    public static final Path MOD_DIR = FabricLoader.getInstance().getGameDir().resolve("automate");
    public static final AutomateConfig CONFIG = AutomateConfig.createAndLoad();
    public static final TicketType NPC_TICKET = Registry.register(BuiltInRegistries.TICKET_TYPE, Identifier.fromNamespaceAndPath(MODID, "npc_ticket"), new TicketType(0l, 14));
    private static MinecraftServer server = null;
    private static final Map<UUID, Npc> ACTIVE_NPCS = new ConcurrentHashMap<>();

    @Override
    @SuppressWarnings("resource")
    public void onInitialize() {
        if (!Files.exists(MOD_DIR)) {
            try {
                Files.createDirectories(MOD_DIR);
            } catch (Exception e) {
                throw new RuntimeException("Failed to create Automate mod directory: " + MOD_DIR, e);
            }
        }

        CommandRegistrationCallback.EVENT.register((dispatcher, ctx, _) -> registerCommands(dispatcher, ctx));

        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            Automate.server = server;
            ScriptManager.init();
        });
        ServerLifecycleEvents.SERVER_STARTED.register(_ -> loadActiveNpcs());
        ServerLifecycleEvents.SERVER_STOPPING.register(_ -> saveActiveNpcs());
        ServerLifecycleEvents.BEFORE_SAVE.register((_, _, _) -> saveActiveNpcs());

        ServerEntityEvents.ENTITY_LOAD.register((entity, _) -> {
            if (entity instanceof Mannequin mannequin) {
                NpcSavedData.get().getNpcByUUID(mannequin.getUUID()).ifPresent(data -> {
                    Npc existingNpc = ACTIVE_NPCS.get(mannequin.getUUID());
                    if (existingNpc != null) {
                        existingNpc.setEntity(mannequin);
                    } else {
                        Npc npc = new Npc(data, mannequin);
                        ACTIVE_NPCS.put(npc.getUUID(), npc);
                    }
                });
            }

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
        });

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

    @SuppressWarnings("resource")
    public static Npc removeNpc(UUID uuid) {
        Npc npc = ACTIVE_NPCS.remove(uuid);

        if (npc != null && npc.isChunkLoading() && npc.level() != null) {
            ChunkPos pos = npc.entity().chunkPosition();
            int loadDistance = server.getPlayerList().getSimulationDistance();

            npc.level().getChunkSource().removeTicketWithRadius(NPC_TICKET, pos, loadDistance);
            npc.setChunkLoading(false);
        }

        return npc;
    }

    public static void broadcastSystemMessage(Component component) {
        server.getPlayerList().broadcastSystemMessage(component, false);
    }

    public static <T> void registerConfigObserver(Option.Key key, Class<T> type, Consumer<T> observer) {
        Option<T> option = CONFIG.optionForKey(key);
        if (option == null) throw new IllegalStateException("Option for key '" + key + "' is invalid");
        if (!type.isAssignableFrom(option.value().getClass())) throw new IllegalStateException("Option for key '" + key + "' is not of type " + type.getName());
        option.observe(observer);
    }

    private void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext ctx) {
        NpcCommand.register(dispatcher, ctx);
        AScriptCommand.register(dispatcher, ctx);
    }

    private void loadActiveNpcs() {
        NpcSavedData savedData = NpcSavedData.get();

        savedData.getNpcs().values().forEach(data -> {
            if (data.data().getBoolean("chunkLoading").orElse(false)) {
                ServerLevel level = server.getLevel(data.dimension());

                if (level != null) {
                    ChunkPos pos = new ChunkPos(data.pos().getX() >> 4, data.pos().getZ() >> 4);
                    int loadDistance = server.getPlayerList().getSimulationDistance();
                    level.getChunkSource().addTicketWithRadius(NPC_TICKET, pos, loadDistance);
                }
            }
        });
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
