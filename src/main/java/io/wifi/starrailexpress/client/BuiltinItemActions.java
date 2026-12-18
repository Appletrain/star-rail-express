// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client;

import io.wifi.starrailexpress.client.gui.screen.AdminDrawingBoardScreen;
import io.wifi.starrailexpress.client.gui.screen.DrawingBoardScreen;
import io.wifi.starrailexpress.client.gui.screen.ingame.NoteScreen;
import io.wifi.starrailexpress.content.ClientItemActions;
import io.wifi.starrailexpress.content.block_entity.PlateTrayBlockEntity;
import io.wifi.starrailexpress.content.item.AdminDrawingBoardItem;
import io.wifi.starrailexpress.event.CanSeePoison;
import io.wifi.starrailexpress.index.TMMParticles;
import io.wifi.starrailexpress.internal.BuiltinRoleClientHooks;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

final class BuiltinItemActions implements ClientItemActions {
    @Override
    public void openDrawingBoard(ItemStack stack) {
        Minecraft client = Minecraft.getInstance();
        client.execute(() -> client.setScreen(stack.getItem() instanceof AdminDrawingBoardItem
                ? new AdminDrawingBoardScreen(stack) : new DrawingBoardScreen(stack)));
    }

    @Override
    public void openNote() {
        Minecraft client = Minecraft.getInstance();
        client.execute(() -> client.setScreen(new NoteScreen()));
    }

    @Override
    public void tickTray(Level level, BlockPos pos, PlateTrayBlockEntity tray) {
        if (BuiltinRoleClientHooks.get().showTrayParticles(level, pos, tray)) return;
        if ((!SREClient.isKiller() && !CanSeePoison.EVENT.invoker().visible(Minecraft.getInstance().player))
                || tray.getPoisoner() == null || tray.getArmorer() == null
                || level.getRandom().nextIntBetweenInclusive(0, 20) < 17) return;
        level.addParticle(ParticleTypes.EFFECT, pos.getX() + 0.5f, pos.getY(), pos.getZ() + 0.5f, 0f, 0.05f, 0f);
        level.addParticle(TMMParticles.POISON, pos.getX() + 0.5f, pos.getY(), pos.getZ() + 0.5f, 0f, 0.05f, 0f);
    }
}
