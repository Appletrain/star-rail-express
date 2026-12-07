// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui.screen.map_dev.modules;
import io.wifi.starrailexpress.client.gui.screen.map_dev.*;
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
  private static BlockPos pos1 = null;
  private static BlockPos pos2 = null;
  private EditBox pos1Field;
  private EditBox pos2Field;
  @Override public Component getTabTitle() { return Component.translatable("sre.map_helper.tab.areas"); }
  @Override public void init(LayoutContext layout, ModuleContext ctx, List<WidgetPlacement> placements) {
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
    pos1Field.setValue(formatPos(pos1));
    placements.add(new WidgetPlacement(pos1Field, y));
    int set1Y = y + inputHeight + smallGap;
    ModernButton setPos1Btn = ModernButton.builder(Component.translatable("sre.map_helper.area.set_pos1"), b -> {
          pos1 = blockPosFromContext(ctx);
          pos1Field.setValue(formatPos(pos1));
        }).bounds(leftX, set1Y, bw, btnHeight).accentBar(AccentSide.LEFT).build();
    placements.add(new WidgetPlacement(setPos1Btn, set1Y));
    pos2Field = new EditBox(Minecraft.getInstance().font, rightX, y, bw, inputHeight, Component.empty());
    pos2Field.setMaxLength(50);
    pos2Field.setValue(formatPos(pos2));
    placements.add(new WidgetPlacement(pos2Field, y));
    int set2Y = y + inputHeight + smallGap;
    ModernButton setPos2Btn = ModernButton.builder(Component.translatable("sre.map_helper.area.set_pos2"), b -> {
          pos2 = blockPosFromContext(ctx);
          pos2Field.setValue(formatPos(pos2));
        }).bounds(rightX, set2Y, bw, btnHeight).accentBar(AccentSide.RIGHT).build();
    placements.add(new WidgetPlacement(setPos2Btn, set2Y));
    int bindEndY = set1Y + btnHeight + smallGap + sectionGap;
    y = bindEndY;
    for (String cmd : AREA_KEYS) {
      Component areaName = Component.translatable("sre.area." + cmd);
      ModernButton applyBtn = ModernButton.builder(Component.translatable("sre.map_helper.area.apply", areaName),
          b -> applyArea(cmd, ctx)).bounds(leftX, y, fullWidth, btnHeight).accentBar(AccentSide.LEFT).build();
      placements.add(new WidgetPlacement(applyBtn, y));
      y += btnHeight + smallGap;
    }
    ctx.registerCloseHook(this::saveData);
  }
  private void saveData() {
    BlockPos p1 = parseBlockPos(pos1Field.getValue());
    BlockPos p2 = parseBlockPos(pos2Field.getValue());
    if (p1 != null)
      pos1 = p1;
    if (p2 != null)
      pos2 = p2;
  }
  private void applyArea(String cmd, ModuleContext ctx) {
    BlockPos p1 = parseBlockPos(pos1Field.getValue());
    BlockPos p2 = parseBlockPos(pos2Field.getValue());
    if (p1 == null)
      p1 = pos1;
    if (p2 == null)
      p2 = pos2;
    if (p1 != null && p2 != null) {
      pos1 = p1;
      pos2 = p2;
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
