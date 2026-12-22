// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.client.gui.widget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import pro.fazeclan.river.stupid_express.client.network.SplitPersonalityClientPackets;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent.ChoiceType;
public class SplitPersonalityChoiceWidget {
    public static final int BUTTON_WIDTH = 100;
    public static final int BUTTON_HEIGHT = 20;
    private Button betrayButton;
    private Button sacrificeButton;
    public final Player player;
    private final SplitPersonalityComponent component;
    public SplitPersonalityChoiceWidget(Player player) {
        this.player = player;
        this.component = player != null ? SplitPersonalityComponent.KEY.getNullable(player) : null;
    }
    public static ChoiceType getOwnChoice(@Nullable SplitPersonalityComponent component) {
        if (component == null) { return ChoiceType.NONE; }
        ChoiceType raw = component.isMainPersonality()
                ? component.getMainPersonalityChoice()
                : component.getSecondPersonalityChoice();
        return raw == null ? ChoiceType.NONE : raw;
    }
    public Button createSacrificeButton(int x, int y) {
        return createSacrificeButton(x, y, BUTTON_WIDTH, BUTTON_HEIGHT);
    }
    public Button createSacrificeButton(int x, int y, int width, int height) {
        var btn = Button.builder(Component.translatable("hud.stupid_express.split_personality.sacrifice"),
                button -> submitChoice(ChoiceType.SACRIFICE))
                .bounds(x, y, width, height).build();
        btn.active = getOwnChoice(component) != ChoiceType.SACRIFICE;
        this.sacrificeButton = btn;
        return btn;
    }
    public Button createBetrayButton(int x, int y) {
        return createBetrayButton(x, y, BUTTON_WIDTH, BUTTON_HEIGHT);
    }
    public Button createBetrayButton(int x, int y, int width, int height) {
        var btn = Button.builder(Component.translatable("hud.stupid_express.split_personality.betray"),
                button -> submitChoice(ChoiceType.BETRAY))
                .bounds(x, y, width, height).build();
        btn.active = getOwnChoice(component) != ChoiceType.BETRAY;
        this.betrayButton = btn;
        return btn;
    }
    private void submitChoice(ChoiceType choice) {
        int choiceValue = (choice == ChoiceType.SACRIFICE ? 0 : 1);
        SplitPersonalityClientPackets.sendChoicePacket(choiceValue);
    }
    public SplitPersonalityComponent getComponent() { return component; }
}
