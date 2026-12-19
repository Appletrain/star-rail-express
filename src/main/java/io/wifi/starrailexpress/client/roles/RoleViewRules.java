// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.roles;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.api.registry.RoleAssets;
import net.minecraft.client.Camera;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Physical client callbacks. Nothing touches the Minecraft client until its bootstrap runs. */
public interface RoleViewRules {
    static RoleViewRules get() { return BuiltinClientBootstrap.rules(); }

    default boolean hidden(Player target, Player viewer, boolean original) { return original; }
    default Integer outlineColor(Entity self) { return null; }
    default float movementYaw(Entity self, float original) { return original; }
    default Vec3 movement(Entity self, Vec3 relative) { return relative; }
    default boolean sprint(LocalPlayer player, boolean starting, boolean original) { return original; }
    default boolean throwItem(LocalPlayer player) { return false; }
    default boolean frozen() { return false; }
    default boolean blockMouse(boolean scrolling) { return false; }
    default boolean mouseMove(double x, double y) { return false; }
    default void renderPost(float partialTick) { }
    default void resize(int width, int height) { }
    default boolean hideModel(LivingEntity target) { return false; }
    default boolean hideName(LivingEntity target) { return false; }
    default boolean blockSound(SoundInstance sound) { return false; }
    default Vec3 listener() { return null; }
    default void played(SoundInstance sound) { }
    default boolean hideUpdate(BlockPos pos) { return false; }
    default boolean drawPlayer(AbstractClientPlayer player, float yaw, float partialTick, PoseStack poses,
            MultiBufferSource buffers, int light) { return false; }
    default ResourceLocation texture(AbstractClientPlayer player) { return null; }
    default ResourceLocation handTexture(ResourceLocation original) { return original; }
    default PlayerSkin handSkin(AbstractClientPlayer player) { return null; }
    default boolean hideHelmet(Player player) { return false; }
    default int labelColor(Entity entity, int color) { return color; }
    default ResourceLocation cape(AbstractClientPlayer player, ResourceLocation original) { return original; }
    default PlayerSkin skin(AbstractClientPlayer player, PlayerSkin original) { return original; }
    default void interact(Player player, Entity target, InteractionHand interactionHand) { }
    default boolean renderSelf(Camera camera) { return false; }
    default RoleAssets.Fog fog() { return null; }
    default void overlay(GuiGraphics guiGraphics) { }
    default boolean renderItem(ItemRenderer itemRenderer, ItemEntity entity, float tickDelta, PoseStack matrices,
            MultiBufferSource vertexConsumers, int light) { return false; }
    default boolean blockSpectator() { return false; }
}
