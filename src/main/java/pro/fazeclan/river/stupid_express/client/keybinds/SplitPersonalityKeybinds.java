// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.client.keybinds;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnOpenInventory;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.lwjgl.glfw.GLFW;
import pro.fazeclan.river.stupid_express.client.network.SplitPersonalityClientPackets;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
public class SplitPersonalityKeybinds {
    public static final KeyMapping SWITCH_PERSONALITY_KEY = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                    "key.stupid_express.switch_personality", GLFW.GLFW_KEY_EQUAL, "category.stupid_express"));
    public static void registerKeyPressCallbacks() {
        OnOpenInventory.EVENT.register((player, screen) -> {
            if (player.isCreative())
                return false;
            if (screen instanceof InventoryScreen) {
                var component = SplitPersonalityComponent.KEY.getNullable(player);
                if (component != null) {
                    if (component != null && component.getMainPersonality() != null && component.getSecondPersonality() != null
                            && !component.isDeath()) { return true; }
                }
            }
            return false;
        });
    }
    public static void handleSwitchPersonalityKey(LocalPlayer player) {
        if (player == null)
            return;
        var modifierComp = WorldModifierComponent.KEY.getNullable(player.level());
        if (modifierComp == null || !modifierComp.isModifier(player, SEModifiers.SPLIT_PERSONALITY))
            return;
        var gameWorld = SREGameWorldComponent.KEY.getNullable(player.level());
        if (gameWorld == null || !gameWorld.isSkillAvailable) {
            player.displayClientMessage(Component.translatable("hud.stupid_express.split_personality.not_available")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        var component = SplitPersonalityComponent.KEY.getNullable(player);
        if (component == null) {
            player.displayClientMessage(Component.translatable("hud.stupid_express.split_personality.notinit")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        if (component.getMainPersonality() == null) {
            player.displayClientMessage(Component.translatable("hud.stupid_express.split_personality.notinit")
                    .withStyle(ChatFormatting.RED), true);
            return;
        }
        if (component.isDeath()) {
            player.displayClientMessage(
                    Component.translatable("hud.stupid_express.split_personality.dead").withStyle(ChatFormatting.RED), true);
            return;
        }
        SplitPersonalityClientPackets.sendSwitchPacket();
        player.displayClientMessage(Component.translatable("hud.stupid_express.split_personality.changing")
                .withStyle(ChatFormatting.YELLOW), true);
    }
}
