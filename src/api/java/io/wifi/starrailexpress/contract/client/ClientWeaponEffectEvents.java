package io.wifi.starrailexpress.contract.client;

import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

public final class ClientWeaponEffectEvents {
    private ClientWeaponEffectEvents() {}

    public interface MuzzleEffect { boolean handled(Player shooter, Vec3 origin); }

    public static final Event<MuzzleEffect> MUZZLE_EFFECT = EventFactory.createArrayBacked(
            MuzzleEffect.class, listeners -> (shooter, origin) -> {
                for (var listener : listeners) if (listener.handled(shooter, origin)) return true;
                return false;
            });

    public interface Shot { void fired(Player shooter); }
    public interface Flash { boolean suppress(Player shooter); }
    public interface Sound { SoundInstance replace(SoundInstance sound); }

    /** Includes local first-person shots even when no world muzzle position was recorded. */
    public static final Event<Shot> SHOT = EventFactory.createArrayBacked(Shot.class, listeners -> shooter -> {
        for (var listener : listeners) listener.fired(shooter);
    });
    public static final Event<Flash> FLASH = EventFactory.createArrayBacked(Flash.class, listeners -> shooter -> {
        for (var listener : listeners) if (listener.suppress(shooter)) return true;
        return false;
    });
    /** Return the input to pass, a replacement to take ownership, or null to silence. */
    public static final Event<Sound> SOUND = EventFactory.createArrayBacked(Sound.class, listeners -> sound -> {
        for (var listener : listeners) {
            var replacement = listener.replace(sound);
            if (replacement != sound) return replacement;
        }
        return sound;
    });
}
