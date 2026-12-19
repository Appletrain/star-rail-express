package io.wifi.starrailexpress.mixin.compat;

import io.wifi.starrailexpress.contract.role.RoleBehaviorEvents;
import java.util.ArrayList;
import java.util.Collection;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Preserve the voice mod's channel filter. Only the distance test may be overridden. */
@Pseudo
@Mixin(targets = {
        "de.maxhenkel.voicechat.voice.server.ServerWorldUtils",
        "de.maxhenkel.voicechat.voice.server.ServerPlayerManager"
}, remap = false)
public abstract class VoiceRangeMixin {
    @Inject(method = "getPlayersInRange", at = @At("RETURN"), cancellable = true)
    private static void sre$includeRemoteListeners(ServerLevel level, Vec3 position, double range,
            Predicate<ServerPlayer> filter, CallbackInfoReturnable<Collection<ServerPlayer>> cir) {
        var original = cir.getReturnValue();
        if (original == null || level == null) return;
        ArrayList<ServerPlayer> extended = null;
        for (var player : level.players()) {
            if (!RoleBehaviorEvents.REMOTE_VOICE_LISTENER.invoker().matches(player)
                    || original.contains(player) || (filter != null && !filter.test(player))) continue;
            if (extended == null) extended = new ArrayList<>(original);
            extended.add(player);
        }
        if (extended != null) cir.setReturnValue(extended);
    }
}
