package it.lycoris.automate;

import com.mojang.brigadier.CommandDispatcher;
import io.wispforest.owo.config.Option;
import it.lycoris.automate.commands.AScriptCommand;
import it.lycoris.automate.commands.NpcCommand;
import it.lycoris.automate.config.AutomateConfig;
import it.lycoris.automate.npc.NpcManager;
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
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.TicketType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

public class Automate implements ModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger(Automate.class);
    public static final String MODID = "automate";
    public static final Path MOD_DIR = FabricLoader.getInstance().getGameDir().resolve("automate");
    public static final AutomateConfig CONFIG = AutomateConfig.createAndLoad();
    public static final TicketType NPC_TICKET = Registry.register(BuiltInRegistries.TICKET_TYPE, Identifier.fromNamespaceAndPath(MODID, "npc_ticket"), new TicketType(0l, 14));
    private static final NpcManager NPC_MANAGER = new NpcManager();
    private static MinecraftServer server = null;

    @Override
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
        ServerLifecycleEvents.SERVER_STARTED.register(_ -> NPC_MANAGER.load());
        ServerLifecycleEvents.SERVER_STOPPING.register(_ -> NPC_MANAGER.save());
        ServerLifecycleEvents.BEFORE_SAVE.register((_, _, _) -> NPC_MANAGER.save());
        ServerEntityEvents.ENTITY_LOAD.register((entity, _) -> NPC_MANAGER.onEntityLoad(entity));
        ServerTickEvents.END_LEVEL_TICK.register(NPC_MANAGER::onLevelTick);
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, damageSource, _) -> NPC_MANAGER.onAllowDeath(entity, damageSource));
    }

    public static MinecraftServer getServer() {
        if (server == null) throw new IllegalStateException("Server is not initialized yet");
        return server;
    }

    public static NpcManager getNpcManager() {
        return NPC_MANAGER;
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
}
