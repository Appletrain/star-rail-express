// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen.map_dev.modules;
import io.wifi.starrailexpress.client.gui.screen.map_dev.*;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import java.lang.ref.WeakReference;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.agmas.noellesroles.client.widget.custom_button.ModernButton;
import org.agmas.noellesroles.client.widget.custom_button.ModernButton.AccentSide;
import java.util.List;
public class AreasModule implements TabModule {
  private static final String[] AREA_KEYS = {
      "readyArea", "playArea", "sceneArea", "resetTemplateArea", "resetPasteArea"
  };
  // Keep both clicks across screen opens without retaining a disconnected world.
  private static Selection selection;
  private static final class Selection {
    final WeakReference<AreasWorldComponent> owner;
    final long revision;
    final String name;
    String first = "", second = "";
    Selection(AreasWorldComponent areas) {
      owner = new WeakReference<>(areas);
      revision = areas.getMapRevision();
      name = areas.mapName;
    }
    boolean matches(AreasWorldComponent areas) {
      return areas != null && owner.get() == areas && revision == areas.getMapRevision()
          && Objects.equals(name, areas.mapName);
    }
  }
  private EditBox pos1Field;
  private EditBox pos2Field;
  @Override public Component getTabTitle() { return Component.translatable("sre.map_helper.tab.areas"); }
  @Override public void init(LayoutContext layout, ModuleContext ctx, List<WidgetPlacement> placements) {
    var areas = SREClient.areaComponent;
    if (areas == null) return;
    if (selection == null || !selection.matches(areas)) selection = new Selection(areas);
    Selection current = selection;
    int gap = 10;
    int inputHeight = 20;
    int btnHeight = 22;
    int smallGap = 2;
    int sectionGap = 16;
    int bw = layout.columnWidth(2, gap);
    int leftX = layout.leftColumnX();
    int rightX = layout.rightColumnX(2, gap);
    int fullWidth = 2 * bw + gap;
    int y = 0;
    pos1Field = new EditBox(Minecraft.getInstance().font, leftX, y, bw, inputHeight, Component.empty());
    pos1Field.setMaxLength(50);
    pos1Field.setValue(current.first);
    pos1Field.setResponder(value -> current.first = value);
    placements.add(new WidgetPlacement(pos1Field, y));
    int set1Y = y + inputHeight + smallGap;
    ModernButton setPos1Btn = ModernButton.builder(Component.translatable("sre.map_helper.area.set_pos1"), b -> {
          pos1Field.setValue(formatPos(blockPosFromContext(ctx)));
        }).bounds(leftX, set1Y, bw, btnHeight).accentBar(AccentSide.LEFT).build();
    placements.add(new WidgetPlacement(setPos1Btn, set1Y));
    pos2Field = new EditBox(Minecraft.getInstance().font, rightX, y, bw, inputHeight, Component.empty());
    pos2Field.setMaxLength(50);
    pos2Field.setValue(current.second);
    pos2Field.setResponder(value -> current.second = value);
    placements.add(new WidgetPlacement(pos2Field, y));
    int set2Y = y + inputHeight + smallGap;
    ModernButton setPos2Btn = ModernButton.builder(Component.translatable("sre.map_helper.area.set_pos2"), b -> {
          pos2Field.setValue(formatPos(blockPosFromContext(ctx)));
        }).bounds(rightX, set2Y, bw, btnHeight).accentBar(AccentSide.RIGHT).build();
    placements.add(new WidgetPlacement(setPos2Btn, set2Y));
    int bindEndY = set1Y + btnHeight + smallGap + sectionGap;
    y = bindEndY;
    for (String cmd : AREA_KEYS) {
      Component areaName = Component.translatable("sre.area." + cmd);
      ModernButton applyBtn = ModernButton.builder(Component.translatable("sre.map_helper.area.apply", areaName),
          b -> { if (current.matches(SREClient.areaComponent)) applyArea(cmd, ctx); })
          .bounds(leftX, y, fullWidth, btnHeight).accentBar(AccentSide.LEFT).build();
      placements.add(new WidgetPlacement(applyBtn, y));
      y += btnHeight + smallGap;
    }
  }
  private void applyArea(String cmd, ModuleContext ctx) {
    BlockPos p1 = parseBlockPos(pos1Field.getValue());
    BlockPos p2 = parseBlockPos(pos2Field.getValue());
    if (p1 != null && p2 != null) {
      ctx.sendAndClose(String.format("sre:area_manager set %s min %d %d %d max %d %d %d", cmd, p1.getX(), p1.getY(), p1.getZ(),
          p2.getX(), p2.getY(), p2.getZ()));
    }
  }
  @Override public int getContentHeight() { return 62 + AREA_KEYS.length * 24; }
  private BlockPos blockPosFromContext(ModuleContext ctx) {
    return new BlockPos((int) Math.floor(ctx.ax()), (int) Math.floor(ctx.ay()), (int) Math.floor(ctx.az()));
  }
  private String formatPos(BlockPos pos) { return pos == null ? "" : pos.getX() + " " + pos.getY() + " " + pos.getZ(); }
  private BlockPos parseBlockPos(String input) {
    if (input == null || input.isBlank())
      return null;
    String[] parts = input.trim().split("\\s+");
    if (parts.length != 3)
      return null;
    try {
      int x = Integer.parseInt(parts[0]);
      int y = Integer.parseInt(parts[1]);
      int z = Integer.parseInt(parts[2]);
      return new BlockPos(x, y, z);
    } catch (NumberFormatException e) { return null; }
  }
}
