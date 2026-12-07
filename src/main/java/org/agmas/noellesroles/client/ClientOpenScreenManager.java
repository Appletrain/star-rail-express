// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import org.agmas.noellesroles.client.utils.OpenScreenManager;
import org.agmas.noellesroles.packet.OpenScreenPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.Context;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.ResourceLocation;
public class ClientOpenScreenManager {
    public static void openScreen(OpenScreenPayload payload, Context context) {
        Screen screen = null;
        ResourceLocation id = payload.id();
        if (screen != null) {
            final var finalScreen = screen;
            context.client().execute(() -> {
                context.client().setScreen(finalScreen);
            });
        }
    }
}
