package io.wifi.starrailexpress.api.registry;

import io.wifi.starrailexpress.api.registry.ClientRoleController;
import io.wifi.starrailexpress.contract.client.ClientCameraCutRegistry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import com.mojang.blaze3d.audio.SoundBuffer;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Physical client input, equipment, and sound decisions. A false or null result keeps vanilla behavior. */
public interface ClientRoleController {
    enum KeyAction { DOWN, CLICK, MATCH, MOUSE }
    default boolean exclusive(KeyMapping key) { return false; }
    default boolean disjoint(KeyMapping first, KeyMapping second) { return false; }
    default boolean suppress(KeyMapping key, KeyAction action) { return false; }
    default boolean suppressRaw(int key) { return false; }
    default void movement(Input input) {}
    default boolean breakBlock(LocalPlayer player, BlockPos pos) { return false; }
    default boolean defer(Runnable action) { return false; }
    default boolean blocksItem(@org.jetbrains.annotations.Nullable InteractionHand hand) { return false; }
    default boolean hideHandItem(Player player) { return false; }
    default boolean renderItem(ItemStack stack, ItemDisplayContext context, boolean leftHand,
                               PoseStack poses, MultiBufferSource buffers, int light) { return false; }
    default boolean sound(ResourceLocation id, SoundSource source, float volume, float pitch, long seed) { return false; }
    default CompletableFuture<SoundBuffer> buffer(ResourceLocation id, ResourceProvider resources) { return null; }
    default void viewDistance(int chunks) {}

    /** A non-null shot takes control of the camera independently of optional cinematic effects. */
    default ClientCameraCutRegistry.Shot camera(Entity focused, float partialTick) { return null; }
    default boolean turn(double yaw, double pitch) { return false; }
    default boolean suppressBobbing() { return false; }
    default boolean hurtCamera(PoseStack poses) { return false; }
    default double fov(double current) { return current; }
    default void afterRender() {}
    default Integer outline(Entity entity) { return null; }
    default Boolean glow(Entity entity) { return null; }

    default boolean key(long window, int key, int scanCode, int action) { return false; }
    default boolean button(long window, int button, int action, int modifiers) { return false; }
    default boolean scroll(long window, double xOffset, double yOffset) { return false; }
    /** Optional replacement for the accumulated horizontal and vertical mouse deltas. */
    default double[] look(double x, double y) { return null; }
    default Boolean startAttack() { return null; }
    default boolean blockAttack() { return false; }
    /** Return null for vanilla use or a non-negative delay after handling the item. */
    default Integer useItemDelay() { return null; }
    default boolean blockScreen(@org.jetbrains.annotations.Nullable Screen screen) { return false; }

    @FunctionalInterface interface ArmRenderer { void render(PoseStack poses, HumanoidArm side, float equip); }
    default boolean renderHands(float partialTicks, PoseStack poses, MultiBufferSource.BufferSource buffers,
                                int light, ArmRenderer renderer) { return false; }
}
