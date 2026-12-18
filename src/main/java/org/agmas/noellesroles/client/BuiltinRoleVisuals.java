// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.content.entity.SaltedFishBodyEntity;
import org.agmas.noellesroles.game.roles.innocence.salted_fish.SaltedFishPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.game.roles.special.better_vigilante.BetterVigilantePlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.role.TraitorAndModifiers;

import java.util.Random;

public final class BuiltinRoleVisuals {
    private static final Random RANDOM = new Random();
    private BuiltinRoleVisuals() {}

    public static boolean saltedFishRotation(PlayerBodyEntity body, PoseStack pose, float yaw, float delta) {
        if (!(body instanceof SaltedFishBodyEntity) || body.getPlayerUuid() == null) return false;
        var level = Minecraft.getInstance().level;
        if (level == null) return false;
        Player owner = level.getPlayerByUUID(body.getPlayerUuid());
        var component = owner == null ? null : SaltedFishPlayerComponent.KEY.getNullable(owner);
        if (component == null || !component.isActive()) return false;
        pose.mulPose(Axis.YP.rotationDegrees(90.0f - yaw));
        pose.translate(1.0f, 0.2f + component.getRenderBounce(delta), 0.0f);
        pose.mulPose(Axis.ZP.rotationDegrees(90.0f));
        pose.mulPose(Axis.XP.rotationDegrees(component.getRenderRoll(delta)));
        pose.mulPose(Axis.YP.rotationDegrees(90.0f));
        return true;
    }

    public static SRERole disguisedMood() {
        Player player = Minecraft.getInstance().player;
        if (player == null) return null;
        var game = SREGameWorldComponent.KEY.get(player.level());
        if (game.isRole(player, ModRoles.GLITCH_ROBOT)) return ModRoles.GLITCH_ROBOT;
        if (game.isRole(player, ModRoles.JESTER) || game.isRole(player, ModRoles.MONOKUMA)) return ModRoles.JESTER;
        return null;
    }

    /** A null result delegates to the normal instinct policy. */
    public static Boolean instinctOverride(Player player) {
        if (org.agmas.noellesroles.client.scene.SceneFogClient.isLocalPlayerInFog()
                || PelicanManager.isStashed(player) || player.hasEffect(ModEffects.EERIE_DOMAIN)) return false;
        if (SREGameWorldComponent.KEY.get(player.level()).isRole(player, ModRoles.BETTER_VIGILANTE)) {
            var state = BetterVigilantePlayerComponent.KEY.getNullable(player);
            if (state != null && state.lastStandActivated) return true;
        }
        return null;
    }

    public static Component taskText(Component original) {
        var player = Minecraft.getInstance().player;
        if (player == null) return original;
        var modifiers = WorldModifierComponent.KEY.getNullable(player.level());
        if (modifiers == null || !modifiers.isModifier(player.getUUID(), TraitorAndModifiers.MANIC)) return original;
        String chars = "!@#$%^&*()_+-=[]{}|;':\",./<>?`~ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
        StringBuilder glitched = new StringBuilder();
        String text = original.getString();
        for (int i = 0; i < text.length(); i++) {
            if (RANDOM.nextFloat() < 0.5f) {
                glitched.append(chars.charAt(RANDOM.nextInt(chars.length())));
            } else { glitched.append(text.charAt(i)); }
        }
        return Component.literal(glitched.toString()).withStyle(style ->
            style.withColor(0xFF4444));
    }
}
