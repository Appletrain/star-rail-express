package io.wifi.starrailexpress.internal;

import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.content.entity.NoteEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.jetbrains.annotations.Nullable;

/** Optional internal extension points for the bundled role module. */
public interface BuiltinRoleModuleHooks {
    final class Holder {
        private Holder() {}
        private static volatile BuiltinRoleModuleHooks hooks = new BuiltinRoleModuleHooks() {};
    }
    static BuiltinRoleModuleHooks get() { return Holder.hooks; }
    static void install(BuiltinRoleModuleHooks hooks) { Holder.hooks = java.util.Objects.requireNonNull(hooks); }

    default void convertCoins(Player player, int amount) {}
    default boolean safeTime(Player player) { return false; }
    default boolean shopBanned(Player player) { return false; }
    default boolean canBuy(Player player) { return true; }
    default boolean isInstantSkill(Item item) { return false; }
    default boolean sharesShopCooldownAcrossAllOffers(Player player) { return false; }
    default boolean sharesShopCooldown(Player player, Item item) { return sharesShopCooldownAcrossAllOffers(player); }
    default int minimumSharedShopCooldownTicks(Player player, ItemStack purchased) { return 0; }
    default int dedicatedCooldown(Item item) { return -1; }
    default int itemCooldown(Item item) { return 0; }
    default void monitorSound(Player player) {}
    default void psychoStarted(Player player) {}
    default void refreshTask(SREPlayerTaskComponent task) {}
    default boolean combatBlocked(Player player) { return false; }
    default boolean sheriff(ItemStack stack) { return false; }
    default boolean fakeRevolver(ItemStack stack) { return false; }
    default boolean loaded(ItemStack stack) { return true; }
    default void consumeRound(ItemStack stack) {}
    default boolean onceRevolver(ItemStack stack) { return false; }
    default boolean gamblerModeStarter(ItemStack stack) { return false; }
    default boolean allowGamblerModeStarterShot(ServerPlayer player, ItemStack stack) { return true; }
    default boolean executioner(ItemStack stack) { return false; }
    default boolean clearBandit(Player player) { return false; }
    default boolean trainingTarget(ServerLevel level, BlockPos pos) { return false; }
    default void hitTrainingTarget(ServerLevel level, BlockPos pos) {}
    default void knifeCooldown(ServerPlayer player, Entity target, int baseCooldown) {}
    /** Null continues normal prying. PASS and FAIL must stop before the door is blasted. */
    default @Nullable InteractionResult beforeCrowbarUse(UseOnContext context) { return null; }
    default boolean delusionVial(ItemStack held) { return false; }
    default int platterTakeLimit(Player player) { return 1; }
    default @Nullable String attachedPlayerId(NoteEntity note) { return null; }
}
