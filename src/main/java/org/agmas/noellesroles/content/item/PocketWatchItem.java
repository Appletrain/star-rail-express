// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.cca.SREGameTimeComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import java.util.List;
public class PocketWatchItem extends Item {
    public static final int COOLDOWN_TICKS = 1200;
    private static final String TAG_LAST_USE_TIME = "last_use_time";
    public PocketWatchItem(Properties properties) { super(properties); }
    @Override public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        ItemStack itemStack = player.getItemInHand(hand);
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(world);
        if (!gameWorld.isRunning()) { return InteractionResultHolder.pass(itemStack); }
        if (!GameUtils.isPlayerAliveAndSurvival(player)) { return InteractionResultHolder.pass(itemStack); }
        long currentTime = world.getGameTime();
        CustomData customData = itemStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = customData.copyTag();
        if (tag.contains(TAG_LAST_USE_TIME)) {
            long lastUseTime = tag.getLong(TAG_LAST_USE_TIME);
            long elapsed = currentTime - lastUseTime;
            if (elapsed >= 0 && elapsed < COOLDOWN_TICKS) {
                long cooldownRemaining = COOLDOWN_TICKS - elapsed;
                int cooldownSeconds = (int) ((cooldownRemaining + 19) / 20);
                if (!world.isClientSide) {
                    player.displayClientMessage(
                            Component.translatable("message.noellesroles.pocket_watch.on_cooldown", cooldownSeconds)
                                    .withStyle(ChatFormatting.YELLOW), true);
                    world.playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5F, 0.5F);
                }
                return InteractionResultHolder.success(itemStack);
            }
        }
        SREGameTimeComponent gameTime = SREGameTimeComponent.KEY.get(world);
        long gameTicks = gameTime.getTime();
        int gameSeconds = (int) (gameTicks / 20);
        int minutes = gameSeconds / 60;
        int seconds = gameSeconds % 60;
        if (!world.isClientSide) {
            player.displayClientMessage(Component.translatable("message.noellesroles.pocket_watch.show_time", minutes, seconds)
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), true);
            world.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 1.0F, 1.5F);
            tag.putLong(TAG_LAST_USE_TIME, currentTime);
            itemStack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        }
        return InteractionResultHolder.sidedSuccess(itemStack, world.isClientSide);
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag type) {
        tooltip.add(Component.translatable("item.noellesroles.pocket_watch.tooltip").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.noellesroles.pocket_watch.tooltip2").withStyle(ChatFormatting.GRAY));
        CustomData customData = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        CompoundTag tag = customData.copyTag();
        long cooldownRemaining = 0;
        if (tag.contains(TAG_LAST_USE_TIME) && FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) {
            long currentTime = getClientGameTime();
            if (currentTime >= 0) {
                long lastUseTime = tag.getLong(TAG_LAST_USE_TIME);
                long elapsed = currentTime - lastUseTime;
                if (elapsed >= 0 && elapsed < COOLDOWN_TICKS) {
                    cooldownRemaining = COOLDOWN_TICKS - elapsed;
                }
            }
        }
        if (cooldownRemaining > 0) {
            int cooldownSeconds = (int) ((cooldownRemaining + 19) / 20);
            tooltip.add(Component.translatable("item.noellesroles.pocket_watch.cooldown", cooldownSeconds)
                    .withStyle(ChatFormatting.RED));
        } else { tooltip.add(Component.translatable("item.noellesroles.pocket_watch.ready").withStyle(ChatFormatting.GREEN)); }
        super.appendHoverText(stack, context, tooltip, type);
    }
    @Environment(EnvType.CLIENT)
    private static long getClientGameTime() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null ? mc.level.getGameTime() : -1L;
    }
}
