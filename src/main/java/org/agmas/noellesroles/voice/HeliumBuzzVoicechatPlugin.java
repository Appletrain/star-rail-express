// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.voice;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import org.agmas.noellesroles.voice.client.HeliumBuzzClientReceiver;
public class HeliumBuzzVoicechatPlugin implements VoicechatPlugin {
    @Override public String getPluginId() { return "noellesroles_helium_buzz"; }
    @Override public void registerEvents(EventRegistration r) {
        if (FabricLoader.getInstance().getEnvironmentType() != EnvType.CLIENT) { return; }
        HeliumBuzzClientReceiver.register(r);
    }
}
