package it.lycoris.automate.mixin;

import it.lycoris.automate.Automate;
import it.lycoris.automate.npc.Npc;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityMixin {

    @Inject(method = "getDimensionChangingDelay", at = @At("HEAD"), cancellable = true)
    @SuppressWarnings("resource")
    private void automate$getNpcDimensionChangingDelay(CallbackInfoReturnable<Integer> cir) {
        if ((Object) this instanceof Mannequin mannequin) {
            Npc npc = Automate.getNpcManager().getNpc(mannequin.getUUID()).orElse(null);

            if (npc != null) {
                Level level = npc.level();

                int delay;

                if (level instanceof ServerLevel serverLevel) {
                    if (npc.isCreative()) delay = serverLevel.getGameRules().get(GameRules.PLAYERS_NETHER_PORTAL_CREATIVE_DELAY);
                    else delay = serverLevel.getGameRules().get(GameRules.PLAYERS_NETHER_PORTAL_DEFAULT_DELAY);
                } else {
                    delay = npc.isCreative() ? 1 : 80;
                }

                cir.setReturnValue(Math.max(1, delay));
            }
        }
    }
}
