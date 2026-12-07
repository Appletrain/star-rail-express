// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;
import io.wifi.starrailexpress.api.SRERole;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.packet.MafiaActionC2SPacket;
import org.agmas.noellesroles.role.ModRoles;
import io.wifi.starrailexpress.api.TMMRoles;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
public class GodfatherRecruitScreen extends Screen {
    private final List<SRERole> familyRoles = new ArrayList<>();
    public GodfatherRecruitScreen() { super(Component.translatable("screen.noellesroles.godfather.recruit")); }
    @Override protected void init() {
        super.init();
        familyRoles.clear();
        for (SRERole role : TMMRoles.ROLES.values()) {
            if (role.isMafiaTeam() && !role.identifier().equals(ModRoles.GODFATHER.identifier())) { familyRoles.add(role); }
        }
        familyRoles.sort(Comparator.comparing(r -> r.identifier().getPath()));
        int cx = width / 2;
        int midY = height / 2 - 50;
        int bw = 100, bh = 50, gap = 10;
        int rows = (familyRoles.size() + 1) / 2;
        for (int i = 0; i < familyRoles.size(); i++) {
            SRERole role = familyRoles.get(i);
            int col = i % 2;
            int row = i / 2;
            int x = cx + (col == 0 ? -bw - gap / 2 : gap / 2);
            int y = midY + row * (bh + gap);
            var id = role.identifier();
            addRenderableWidget(Button.builder(Component.translatable("announcement.star.role." + id.getNamespace() + "." + id.getPath()),
                    btn -> sendRecruit(id.toString())).pos(x, y).size(bw, bh).build());
        }
        int closeY = midY + rows * (bh + gap) + 10;
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), btn -> onClose())
                .pos(cx - 50, closeY).size(100, 20).build());
    }
    private void sendRecruit(String rolePath) {
        Minecraft client = Minecraft.getInstance();
        if (client.crosshairPickEntity instanceof Player target && client.player != null) {
            ClientPlayNetworking.send(new MafiaActionC2SPacket(MafiaActionC2SPacket.RECRUIT_ROLE, target.getUUID(), rolePath));
        }
        onClose();
    }
    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        g.drawCenteredString(font, title, width / 2, height / 2 - 80, 0xFFFFFF);
    }
}
