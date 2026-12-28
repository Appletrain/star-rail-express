package io.wifi.starrailexpress.api.registry;

import com.mojang.blaze3d.audio.SoundBuffer;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.contract.client.ClientCameraCutRegistry;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceProvider;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Physical client input, equipment, rendering, and sound decisions.
 * A {@code false} or {@code null} result preserves vanilla behavior and lets later controllers run.
 *
 * <p><b>Input callback semantics:</b>
 * <ul>
 *   <li>{@link #key(long, int, int, int)} runs at the head of {@code KeyboardHandler#keyPress} (even while a
 *       {@link Screen} is open). Returning {@code true} short-circuits subsequent controllers and skips the
 *       entire vanilla key handling pipeline. Returning {@code false} lets vanilla processing continue.</li>
 *   <li>{@link #button(long, int, int, int)} runs at the head of {@code MouseHandler#onPress} (even while a
 *       {@link Screen} is open). Returning {@code true} short-circuits subsequent controllers and skips the
 *       entire vanilla mouse button handling pipeline.</li>
 *   <li>{@link #blockScreen(Screen)} runs at the head of {@code Minecraft#setScreen(Screen)}. Note that
 *       {@code screen} is {@code null} when closing the current screen; return {@code false} for {@code null}
 *       unless you intentionally want to prevent closing a screen.</li>
 * </ul>
 *
 * <p>When matching a {@link KeyMapping} inside {@link #key} or {@link #button}, prefer
 * {@link #matchesBoundKey(KeyMapping, int, int)} and {@link #matchesBoundMouse(KeyMapping, int)}:
 * vanilla {@code KeyMapping#matches} and {@code matchesMouse} are gated by {@link #suppress(KeyMapping, KeyAction)}
 * and built-in key restrictions.
 */
public interface ClientRoleController {
    /** GLFW press action constant ({@code GLFW_PRESS == 1}) usable without forcing LWJGL initialization. */
    int ACTION_PRESS = 1;
    /** GLFW release action constant ({@code GLFW_RELEASE == 0}) usable without forcing LWJGL initialization. */
    int ACTION_RELEASE = 0;
    /** GLFW repeat action constant ({@code GLFW_REPEAT == 2}) usable without forcing LWJGL initialization. */
    int ACTION_REPEAT = 2;

    enum KeyAction { DOWN, CLICK, MATCH, MOUSE }
    default boolean exclusive(KeyMapping key) { return false; }
    default boolean disjoint(KeyMapping first, KeyMapping second) { return false; }
    default boolean suppress(KeyMapping key, KeyAction action) { return false; }
    default boolean suppressRaw(int key) { return false; }
    default void movement(Input input) {}
    default boolean breakBlock(LocalPlayer player, BlockPos pos) { return false; }
    default boolean defer(Runnable action) { return false; }
    default boolean blocksItem(@Nullable InteractionHand hand) { return false; }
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

    /**
     * Raw keyboard hook at {@code KeyboardHandler#keyPress} entry (invoked even when a screen is open).
     * Returning {@code true} consumes the event and skips all remaining controllers and vanilla key handling.
     */
    default boolean key(long window, int key, int scanCode, int action) { return false; }

    /**
     * Raw mouse button hook at {@code MouseHandler#onPress} entry (invoked even when a screen is open).
     * Returning {@code true} consumes the event and skips all remaining controllers and vanilla button handling.
     */
    default boolean button(long window, int button, int action, int modifiers) { return false; }

    /**
     * Raw mouse scroll hook at {@code MouseHandler#onScroll} entry.
     * Returning {@code true} cancels the scroll event.
     */
    default boolean scroll(long window, double xOffset, double yOffset) { return false; }

    /** Optional replacement for the accumulated horizontal and vertical mouse deltas. */
    default double[] look(double x, double y) { return null; }
    default Boolean startAttack() { return null; }
    default boolean blockAttack() { return false; }
    /** Return null for vanilla use or a non-negative delay after handling the item. */
    default Integer useItemDelay() { return null; }

    /**
     * Screen transition gate at {@code Minecraft#setScreen(Screen)} entry.
     * {@code screen} is {@code null} when closing the currently open screen.
     * Returning {@code true} cancels the transition and short-circuits later controllers and {@code RoleViewEvents.BLOCK_SCREEN}.
     */
    default boolean blockScreen(@Nullable Screen screen) { return false; }

    @FunctionalInterface interface ArmRenderer { void render(PoseStack poses, HumanoidArm side, float equip); }
    default boolean renderHands(float partialTicks, PoseStack poses, MultiBufferSource.BufferSource buffers,
                                int light, ArmRenderer renderer) { return false; }

    /**
     * Returns the physical {@link InputConstants.Key} currently bound to {@code mapping}, or
     * {@link InputConstants#UNKNOWN} when {@code mapping} is null or unbound.
     */
    static InputConstants.Key boundKey(@Nullable KeyMapping mapping) {
        if (mapping == null || mapping.isUnbound()) return InputConstants.UNKNOWN;
        return KeyBindingHelper.getBoundKeyOf(mapping);
    }

    /**
     * Tests whether a raw GLFW keyboard event ({@code key}, {@code scanCode}) matches the physical keyboard key
     * currently bound to {@code mapping}, bypassing {@link #suppress(KeyMapping, KeyAction)} and built-in key locks.
     * Returns {@code false} if {@code mapping} is null, unbound, or bound to a mouse button.
     */
    static boolean matchesBoundKey(@Nullable KeyMapping mapping, int key, int scanCode) {
        InputConstants.Key bound = boundKey(mapping);
        if (bound == InputConstants.UNKNOWN || bound.getType() == InputConstants.Type.MOUSE) {
            return false;
        }
        return bound.equals(InputConstants.getKey(key, scanCode));
    }

    /**
     * Tests whether a raw GLFW mouse button event ({@code button}) matches the mouse button currently bound
     * to {@code mapping}, bypassing {@link #suppress(KeyMapping, KeyAction)} and built-in key locks.
     * Returns {@code false} if {@code mapping} is null, unbound, or bound to a keyboard key.
     */
    static boolean matchesBoundMouse(@Nullable KeyMapping mapping, int button) {
        InputConstants.Key bound = boundKey(mapping);
        return bound.getType() == InputConstants.Type.MOUSE && bound.getValue() == button;
    }

    /**
     * Convenience helper for {@link #key(long, int, int, int)}: returns {@code true} on the initial press edge
     * ({@code action == ACTION_PRESS}) of the physical key bound to {@code mapping}.
     */
    static boolean isBoundKeyPressed(@Nullable KeyMapping mapping, int key, int scanCode, int action) {
        return action == ACTION_PRESS && matchesBoundKey(mapping, key, scanCode);
    }

    /**
     * Convenience helper for {@link #button(long, int, int, int)}: returns {@code true} on the initial press edge
     * ({@code action == ACTION_PRESS}) of the mouse button bound to {@code mapping}.
     */
    static boolean isBoundMousePressed(@Nullable KeyMapping mapping, int button, int action) {
        return action == ACTION_PRESS && matchesBoundMouse(mapping, button);
    }
}
