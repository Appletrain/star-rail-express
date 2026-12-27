// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.hud;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.PlayerBodyEntityComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.gui.RoleNameRenderer;
import io.wifi.starrailexpress.client.gui.TrainHudChrome;
import io.wifi.starrailexpress.content.block_entity.DoorBlockEntity;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.client.OnRenderRoleName;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.forensic.ForensicCategory;
import io.wifi.utils.client.betterrender.FakeGuiGraphics;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;

import java.util.ArrayList;
import java.util.List;

/**
 * Forensic door tamper &amp; corpse evidence crosshair HUD.
 *
 * <p>Renders at {@code 1.0f} integer-pixel scale inside compact {@link TrainHudChrome}
 * Midnight-Morocco &amp; Antique-Brass plaques (zero {@code 0.6f} fractional scaling).</p>
 */
public class ForensicHud {
    private static final String[] DIR_KEYS = {
            "forensic.dir.s", "forensic.dir.sw", "forensic.dir.w", "forensic.dir.nw",
            "forensic.dir.n", "forensic.dir.ne", "forensic.dir.e", "forensic.dir.se"
    };

    private record EvidenceLine(Component text, int color) {
    }

    public static void registerEvents() {
        OnRenderRoleName.RENDER_END.register((player, range, ctx, tickCounter, font) ->
                renderDoor(font, player, ctx, tickCounter));
    }

    public static void renderDoor(Font renderer, Player player, FakeGuiGraphics context, DeltaTracker tickCounter) {
        SREConfig cfg = SREConfig.instance();
        if (cfg == null || !cfg.enableForensicEvidence || !cfg.forensicDoorMark) {
            return;
        }
        if (!SREClient.isPlayerAliveAndInSurvival()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.hitResult instanceof BlockHitResult bhr)) {
            return;
        }
        BlockPos pos = bhr.getBlockPos();
        BlockEntity be = mc.level.getBlockEntity(pos);
        if (!(be instanceof DoorBlockEntity)) {
            be = mc.level.getBlockEntity(pos.below());
        }
        if (!(be instanceof DoorBlockEntity door)) {
            return;
        }
        long tamperedTime = door.getTamperedTime();
        if (tamperedTime < 0) {
            return;
        }
        int seconds = (int) Math.max(0, (mc.level.getGameTime() - tamperedTime) / 20);
        String toolKey = door.getTamperedTool() == 1 ? "forensic.door.crowbar" : "forensic.door.lockpick";
        Component line = Component.translatable("forensic.door.tampered", Component.translatable(toolKey), seconds);

        int centerX = context.guiWidth() / 2;
        int topY = RoleNameRenderer.resolveCrosshairTagTopY(context.guiHeight());
        TrainHudChrome.drawCenteredMicroTag(
                context, renderer, centerX, topY, line,
                TrainHudChrome.STATE_WARN, TrainHudChrome.activeBrass());
    }

    public static void renderCorpse(
            Font renderer,
            Player player,
            PlayerBodyEntity targetBody,
            FakeGuiGraphics context,
            DeltaTracker tickCounter) {
        renderCorpseAndReturnNextY(
                renderer, player, targetBody, context, tickCounter,
                RoleNameRenderer.resolveCrosshairTagTopY(context.guiHeight()));
    }

    static int renderCorpseAndReturnNextY(
            Font renderer,
            Player player,
            PlayerBodyEntity body,
            FakeGuiGraphics context,
            DeltaTracker tickCounter,
            int startY) {
        SREConfig cfg = SREConfig.instance();
        if (cfg == null || !cfg.enableForensicEvidence) {
            return startY;
        }
        if (!cfg.forensicShowWeaponCategory && !cfg.forensicShowCorpseFacing) {
            return startY;
        }
        if (!SREClient.isPlayerAliveAndInSurvival()) {
            return startY;
        }
        SRERole selfrole = SREClient.getCachedPlayerRole();
        boolean isKiller = selfrole != null && selfrole.canUseKiller();
        if (!isKiller && !player.isShiftKeyDown()) {
            return startY;
        }
        if (selfrole != null && selfrole.canSeeBodyDeathReason(SREClient.cached_player)) {
            return startY;
        }
        PlayerBodyEntityComponent comp = PlayerBodyEntityComponent.KEY.get(body);
        if (comp == null) {
            return startY;
        }

        int centerX = context.guiWidth() / 2;
        if (comp.vultured) {
            Component destroyed = Component.translatable("forensic.corpse.destroyed");
            return TrainHudChrome.drawCenteredMicroTag(
                    context, renderer, centerX, startY, destroyed,
                    TrainHudChrome.TEXT_MUTED, TrainHudChrome.activeBrassDark());
        }

        List<EvidenceLine> lines = new ArrayList<>(4);
        if (cfg.forensicShowDragMark) {
            var clientLevel = Minecraft.getInstance().level;
            if (clientLevel != null) {
                SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(clientLevel);
                if (gw != null && gw.wasCorpseDragged(body.getPlayerUuid())) {
                    lines.add(new EvidenceLine(
                            Component.translatable("forensic.corpse.dragged"),
                            TrainHudChrome.STATE_WARN));
                }
            }
        }
        if (cfg.forensicShowWeaponCategory) {
            String reasonStr = body.getDeathReason();
            ResourceLocation reason = (reasonStr == null || reasonStr.isBlank())
                    ? GameConstants.DeathReasons.GENERIC
                    : ResourceLocation.tryParse(reasonStr);
            ForensicCategory category = comp.getForensicCategory() != null ? comp.getForensicCategory() : ForensicCategory.fromDeathReason(reason);
            lines.add(new EvidenceLine(
                    Component.translatable("forensic.corpse.cause", Component.translatable(category.langKey)),
                    TrainHudChrome.TEXT_PRIMARY));
        }
        if (cfg.forensicShowCorpseFacing) {
            float yaw = body.getYRot();
            int idx = Mth.floor(((yaw % 360.0F + 360.0F) % 360.0F + 22.5F) / 45.0F) & 7;
            Component dir = Component.translatable(DIR_KEYS[idx]);
            lines.add(new EvidenceLine(
                    Component.translatable("forensic.corpse.facing", dir),
                    TrainHudChrome.TEXT_SECONDARY));
        }
        if (cfg.forensicShowDeathOrder) {
            int rank = 1;
            int total = 0;
            var level = Minecraft.getInstance().level;
            if (level != null) {
                for (Entity e : level.entitiesForRendering()) {
                    if (e instanceof PlayerBodyEntity pb) {
                        total++;
                        if (pb != body && pb.tickCount > body.tickCount) {
                            rank++;
                        }
                    }
                }
            }
            if (total > 1) {
                lines.add(new EvidenceLine(
                        Component.translatable("forensic.corpse.order", rank, total),
                        TrainHudChrome.TEXT_SECONDARY));
            }
        }

        if (lines.isEmpty()) {
            return startY;
        }

        int maxW = 0;
        for (EvidenceLine line : lines) {
            maxW = Math.max(maxW, renderer.width(line.text()));
        }
        int padX = 6;
        int padY = 3;
        int lineStep = renderer.lineHeight + 2;
        int plaqueW = Math.max(40, maxW + padX * 2);
        int plaqueH = padY * 2 + lines.size() * renderer.lineHeight + (lines.size() - 1) * 2;
        int plaqueX = centerX - plaqueW / 2;

        TrainHudChrome.drawChamferPlaque(
                context, plaqueX, startY, plaqueW, plaqueH,
                TrainHudChrome.activeSurfaceTop(),
                TrainHudChrome.activeSurfaceBottom(),
                TrainHudChrome.activeBrassDim(),
                TrainHudChrome.activeBrass());

        int cy = startY + padY;
        for (EvidenceLine line : lines) {
            int lw = renderer.width(line.text());
            TrainHudChrome.drawSafeString(context, renderer, line.text(), centerX - lw / 2, cy, line.color(), true);
            cy += lineStep;
        }
        return startY + plaqueH + 2;
    }
}
