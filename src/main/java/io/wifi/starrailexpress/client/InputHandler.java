// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;
import io.wifi.starrailexpress.client.gui.ScopeOverlayRenderer;
import io.wifi.starrailexpress.client.gui.screen.CommandMacroScreen;
import io.wifi.starrailexpress.client.util.ClientKeyEdgeGuard;
import io.wifi.starrailexpress.content.item.SniperRifleItem;
import io.wifi.starrailexpress.content.vote.client.ClientVoteCache;
import io.wifi.starrailexpress.content.vote.client.VoteScreen;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.network.RequestOpenClueArchivePayload;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
public class InputHandler {
    public static KeyMapping openVotingScreenKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.open_voting_screen", GLFW.GLFW_KEY_M, "category.starrailexpress.general"));
    public static KeyMapping openCommandMacroScreenKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.open_command_macro_screen", GLFW.GLFW_KEY_UNKNOWN, "category.starrailexpress.general"));
    public static KeyMapping openClueArchiveKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.open_clue_archive", GLFW.GLFW_KEY_J, "category.starrailexpress.general"));
    public static KeyMapping reloadSniperKeybind = KeyBindingHelper.registerKeyBinding(new KeyMapping(
            "key.starrailexpress.sniper_reload", GLFW.GLFW_KEY_R, "category.starrailexpress.general"));
    private static final ClientKeyEdgeGuard.KeyLatch OPEN_VOTING_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    private static final ClientKeyEdgeGuard.KeyLatch OPEN_CLUE_ARCHIVE_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    private static final ClientKeyEdgeGuard.KeyLatch OPEN_COMMAND_MACRO_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    public static void initialize() { ClientTickEvents.END_CLIENT_TICK.register(InputHandler::onClientTick); }
    public static KeyMapping getOpenVotingScreenKeybind() { return openVotingScreenKeybind; }
    public static KeyMapping getOpenClueArchiveKeybind() { return openClueArchiveKeybind; }
    public static KeyMapping getReloadSniperKeybind() { return reloadSniperKeybind; }
    private static void onClientTick(Minecraft client) {
        if (client == null) return;
        if (client.player != null && client.player.getMainHandItem().is(TMMItems.SNIPER_RIFLE)) {
            ScopeOverlayRenderer.setInScopeView(SniperRifleItem.hasScopeAttached(client.player.getMainHandItem()) && client.options.keyUse.isDown());
        } else { ScopeOverlayRenderer.setInScopeView(false); }
        if (client.level == null) {
            OPEN_VOTING_KEY_LATCH.reset();
            OPEN_CLUE_ARCHIVE_KEY_LATCH.reset();
            OPEN_COMMAND_MACRO_KEY_LATCH.reset();
            return;
        }
        if (OPEN_VOTING_KEY_LATCH.consumeRisingEdge(client, openVotingScreenKeybind)) {
            if (client.screen instanceof VoteScreen) {
                client.setScreen(null);
            } else if (ClientVoteCache.canReOpen()) { client.setScreen(new VoteScreen()); }
        }
        if (OPEN_CLUE_ARCHIVE_KEY_LATCH.consumeRisingEdge(client, openClueArchiveKeybind) && client.screen == null && client.player != null) {
            ClientPlayNetworking.send(RequestOpenClueArchivePayload.INSTANCE);
        }
        if (OPEN_COMMAND_MACRO_KEY_LATCH.consumeRisingEdge(client, openCommandMacroScreenKeybind) && client.screen == null) {
            client.setScreen(new CommandMacroScreen());
        }
        if (reloadSniperKeybind.consumeClick() && client.screen == null && client.player != null) {
            SniperRifleItem.tryReloadFromKeybind(client.player);
        }
    }
}
