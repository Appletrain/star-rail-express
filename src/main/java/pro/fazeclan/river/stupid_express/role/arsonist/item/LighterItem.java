// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.role.arsonist.item;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEEffects;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.role.arsonist.cca.DousedPlayerComponent;
public class LighterItem extends Item {
    public LighterItem(Properties properties) { super(properties); }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand interactionHand) {
        ItemStack stack = player.getItemInHand(interactionHand);
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResultHolder.pass(stack);
        }
        if (!GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return InteractionResultHolder.pass(stack);
        }
        SREGameWorldComponent gwc = SREGameWorldComponent.KEY.getNullable(serverLevel);
        if (gwc == null || !gwc.isRunning() || !gwc.isRole(serverPlayer, SERoles.ARSONIST)) {
            return InteractionResultHolder.pass(stack);
        }
        if (!gwc.isSkillAvailable) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.stupid_express.generic.skill_not_available").withStyle(ChatFormatting.RED),
                    true);
            return InteractionResultHolder.pass(stack);
        }
        if (serverPlayer.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.pass(stack);
        }
        if (serverPlayer.getCooldowns().isOnCooldown(Items.COMMAND_BLOCK_MINECART)) {
            serverPlayer.displayClientMessage(Component.translatable("item.stupid_express.lighter.unable_cooldown"), true);
            return InteractionResultHolder.pass(stack);
        }
        var alivePlayers = serverLevel.getPlayers(GameUtils::isPlayerAliveAndSurvival);
        var dousedCountComponent = DousedPlayerComponent.KEY.getNullable(serverPlayer);
        long aliveDousedCount = alivePlayers.stream().filter(p -> {
            DousedPlayerComponent dc = DousedPlayerComponent.KEY.getNullable(p);
            return dc != null && dc.getDoused();
        }).count();
        if (dousedCountComponent != null && dousedCountComponent.dousedCount != (int) aliveDousedCount) {
            dousedCountComponent.dousedCount = (int) aliveDousedCount;
            dousedCountComponent.sync();
        }
        int requiredDoused = Math.max(1, (int) (alivePlayers.size() * 0.3));
        if (aliveDousedCount >= requiredDoused) {
            int burnTicks = Math.max(20, StupidExpress.CONFIG.rolesSection.arsonistSection.burnDurationSeconds * 20);
            for (ServerPlayer target : alivePlayers) {
                DousedPlayerComponent targetDoused = DousedPlayerComponent.KEY.getNullable(target);
                if (targetDoused == null) { continue; }
                boolean wasDoused = targetDoused.getDoused();
                targetDoused.reset();
                if (wasDoused) {
                    targetDoused.setBurningKiller(serverPlayer.getUUID());
                    target.addEffect(new MobEffectInstance(SEEffects.BURNING, burnTicks, 0, false, true, true));
                    target.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, burnTicks + 20, 0, false, false, false));
                    target.setRemainingFireTicks(40);
                }
            }
            if (dousedCountComponent != null) {
                dousedCountComponent.dousedCount = 0;
                dousedCountComponent.sync();
            }
            serverPlayer.playNotifySound(SoundEvents.FLINTANDSTEEL_USE, SoundSource.PLAYERS, 1.0f, 1.0f);
            serverPlayer.displayClientMessage(Component.translatable("item.stupid_express.lighter.used"), true);
            serverPlayer.playNotifySound(SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 1f, 1f);
        } else {
            serverPlayer.playNotifySound(SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1.0f, 1.0f);
            GameUtils.killPlayer(serverPlayer, true, null, StupidExpress.id("failed_ignite"));
        }
        serverPlayer.getCooldowns().addCooldown(Items.COMMAND_BLOCK_MINECART, 20 * 20);
        return InteractionResultHolder.pass(stack);
    }
}
