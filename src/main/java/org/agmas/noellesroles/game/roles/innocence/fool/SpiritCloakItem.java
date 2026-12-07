// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.fool;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
public class SpiritCloakItem extends Item {
    public static final int INVULNERABLE_DURATION = 5 * 20;
    public static final int COOLDOWN_DURATION = 90 * 20;
    public SpiritCloakItem(Properties settings) { super(settings); }
    @Override public @NotNull InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user,
            @NotNull InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!world.isClientSide) {
            if (!(user instanceof ServerPlayer serverPlayer)) { return InteractionResultHolder.fail(stack); }
            SREGameWorldComponent gameComponent = SREGameWorldComponent.KEY.get(world);
            if (gameComponent == null || !gameComponent.isRunning()
                    || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)
                    || !gameComponent.isRole(serverPlayer, ModRoles.THE_FOOL)) {
                return InteractionResultHolder.fail(stack);
            }
            FoolPlayerComponent comp = FoolPlayerComponent.KEY.get(serverPlayer);
            long currentTick = world.getGameTime();
            if (currentTick < comp.cloakCooldownEndTick) {
                long remaining = (comp.cloakCooldownEndTick - currentTick) / 20;
                serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.fool.cloak_cooldown", remaining)
                                .withStyle(ChatFormatting.RED), true);
                return InteractionResultHolder.fail(stack);
            }
            comp.cloakActive = true;
            comp.cloakEndTick = currentTick + INVULNERABLE_DURATION;
            comp.cloakCooldownEndTick = currentTick + COOLDOWN_DURATION;
            serverPlayer.addEffect(new MobEffectInstance(ModEffects.INVINCIBLE, INVULNERABLE_DURATION, 254, false, false, false));
            serverPlayer.addEffect(new MobEffectInstance(ModEffects.SAFE_TIME, INVULNERABLE_DURATION, 254, false, false, false));
            serverPlayer.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY,
                    INVULNERABLE_DURATION, 254, false, false, false));
            comp.sync();
            stack.shrink(1);
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.fool.cloak_activated")
                            .withStyle(ChatFormatting.AQUA), true);
            return InteractionResultHolder.consume(stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, world.isClientSide);
    }
}
