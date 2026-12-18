package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.api.AreasSettings;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.client.gui.screen.map_dev.MapBuildHelperScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Exercise vanilla input dispatch and the actual map tool widgets without sending edits to the world. */
final class MapHelperClientTest extends MapBuildHelperScreen {
    private String sent;

    private MapHelperClientTest(Minecraft client) {
        super(new BlockPos(11, 22, 33));
        init(client, 480, 240);
    }

    @Override public void sendOnly(String command) { sent = command; }

    private Button button(String key) {
        var text = Component.translatable("sre.map_helper." + key).getString();
        return children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> b.getMessage().getString().equals(text)).findFirst().orElseThrow();
    }

    private List<EditBox> fields() {
        return children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).skip(3).toList();
    }

    private void click(String key) {
        Button b = button(key);
        int x = b.getX() + 4, y = b.getY() + 4;
        check(mouseClicked(x, y, 0), "Button unreachable: " + key);
        mouseReleased(x, y, 0);
    }

    static void run(Minecraft client) {
        var saved = SREClient.areaComponent;
        try {
            var areas = new AreasWorldComponent(client.level);
            areas.mapName = "test";
            SREClient.areaComponent = areas;
            var screen = new MapHelperClientTest(client);
            screen.click("tab.map");
            var save = screen.button("save_as_new");
            screen.mouseScrolled(240, 165, 0, -2);
            check(!screen.mouseClicked(save.getX() + 4, save.getY() + 3, 0) && screen.sent == null,
                    "Clipped part of save button accepted a click");
            screen.mouseScrolled(240, 165, 0, -50);
            check(!save.visible && !screen.mouseClicked(save.getX() + 4, save.getY() + 4, 0), "Hidden save clickable");
            screen.fields().getFirst().setValue("pending_save_as");
            screen.fields().getLast().setValue("minecraft:bread,2");
            screen.click("set_initial_items");
            check("sre:area_manager set initialItems [\"minecraft:bread;2\"]".equals(screen.sent), "Invalid item command");
            areas.areasSettings = new AreasSettings();
            areas.areasSettings.initialItems.add("minecraft:bread;2");
            screen.tick();
            check(screen.fields().getFirst().getValue().equals("pending_save_as")
                    && screen.fields().getLast().getValue().equals("minecraft:bread;2"), "Sync replaced save target");
            screen.fields().getLast().setValue("minecraft:bread,0");
            check(!screen.button("set_initial_items").active, "Invalid count accepted");
            screen.click("tab.rooms");
            check(screen.fields().stream().allMatch(f -> f.getValue().equals("1")), "Invalid room defaults");
            areas.setRoomCount(3);
            screen.tick();
            check(screen.fields().getFirst().getValue().equals("3"), "Old room count");
            screen.click("tab.all");
            areas.areasSettings = new AreasSettings();
            areas.areasSettings.meetingDiscussSeconds = 73;
            screen.tick();
            check(screen.fields().stream().anyMatch(f -> f.getValue().equals("73")), "Stale settings after replacement");
            screen.click("tab.meeting");
            check(screen.fields().getFirst().getValue().equals("73"), "Stale meeting tab");
            screen.click("tab.areas");
            screen.click("area.set_pos1");
            var reopened = new MapHelperClientTest(client);
            reopened.click("tab.areas");
            check(reopened.fields().getFirst().getValue().equals("11 23 33"), "First corner lost on reopen");
            areas.copyMapFrom(new AreasWorldComponent(client.level));
            areas.mapName = "test";
            reopened.tick();
            check(reopened.fields().getFirst().getValue().isEmpty(), "Selection survived same-name reload");
            reopened.click("area.set_pos2");
            areas.mapName = "other";
            reopened.tick();
            check(reopened.fields().getLast().getValue().isEmpty(), "Selection crossed maps");
        } finally {
            SREClient.areaComponent = saved;
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
