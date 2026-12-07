// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.player.AbstractClientPlayer;
import org.jetbrains.annotations.Nullable;
import java.util.UUID;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
@Environment(EnvType.CLIENT)
public interface OnResolveDisplayedSkinOwner {
    Event<OnResolveDisplayedSkinOwner> EVENT = createArrayBacked(OnResolveDisplayedSkinOwner.class, listeners -> player -> {
                for (OnResolveDisplayedSkinOwner listener : listeners) {
                    UUID result = listener.resolveDisplayedOwner(player);
                    if (result != null && !result.equals(player.getUUID())) { return result; }
                }
                return null;
            });
    @Nullable
    UUID resolveDisplayedOwner(AbstractClientPlayer player);
}
