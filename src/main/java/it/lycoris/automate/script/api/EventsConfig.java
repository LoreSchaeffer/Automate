package it.lycoris.automate.script.api;

import it.lycoris.automate.processor.annotation.ScriptEvent;
import it.lycoris.automate.processor.annotation.ScriptEvents;
import net.fabricmc.fabric.api.entity.event.v1.*;
import net.fabricmc.fabric.api.entity.event.v1.effect.ServerMobEffectEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.PlayerPickItemEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageDecoratorEvent;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.*;

@ScriptEvents({
        // Fabric Lifecycle Events
        @ScriptEvent(ServerBlockEntityEvents.class),
        @ScriptEvent(ServerChunkEvents.class),
        @ScriptEvent(CommonLifecycleEvents.class),
        @ScriptEvent(ServerEntityEvents.class),
        @ScriptEvent(ServerLevelEvents.class),
        @ScriptEvent(ServerLifecycleEvents.class),
        @ScriptEvent(ServerTickEvents.class),

        // Fabric Entity Events
        @ScriptEvent(ServerMobEffectEvents.class),
        @ScriptEvent(EntityElytraEvents.class),
        @ScriptEvent(EntitySleepEvents.class),
        @ScriptEvent(ServerEntityCombatEvents.class),
        @ScriptEvent(ServerEntityLevelChangeEvents.class),
        @ScriptEvent(ServerLivingEntityEvents.class),
        @ScriptEvent(ServerPlayerEvents.class),

        // Fabric Interaction Events
        @ScriptEvent(PlayerBlockBreakEvents.class),
        @ScriptEvent(PlayerPickItemEvents.class),

        // Fabric Networking Events
        @ScriptEvent(ClientboundConfigurationChannelEvents.class),
        @ScriptEvent(ClientboundPlayChannelEvents.class),
        @ScriptEvent(EntityTrackingEvents.class),
        @ScriptEvent(ServerConfigurationConnectionEvents.class),
        @ScriptEvent(ServerLoginConnectionEvents.class),
        @ScriptEvent(ServerPlayConnectionEvents.class),

        // Fabric Message Events
        @ScriptEvent(ServerMessageDecoratorEvent.class),
        @ScriptEvent(ServerMessageEvents.class)
})
public class EventsConfig {
}
