// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.voice;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import org.agmas.noellesroles.voice.client.BeepRobotVoiceClientReceiver;
public class BeepRobotVoicechatPlugin implements VoicechatPlugin {
    @Override public String getPluginId() { return "noellesroles_beep_robot_voice"; }
    @Override public void registerEvents(EventRegistration registration) {
        if (FabricLoader.getInstance().getEnvironmentType() != EnvType.CLIENT) { return; }
        BeepRobotVoiceClientReceiver.register(registration);
    }
}
