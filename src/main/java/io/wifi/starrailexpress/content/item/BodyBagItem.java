// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.item;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.content.entity.SaltedFishBodyEntity;
import org.agmas.noellesroles.init.ModEffects;
public class BodyBagItem extends Item {
    public BodyBagItem(Properties settings) { super(settings); }
    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player user, LivingEntity entity, InteractionHand hand) {
        if (user == null || !GameUtils.isPlayerAliveAndSurvivalOrCreative(user)) { return InteractionResult.PASS; }
        if (user.getCooldowns().isOnCooldown(this)) { return InteractionResult.PASS; }
        if (!user.isCreative() && (user.hasEffect(ModEffects.SAFE_TIME)
                || user.hasEffect(ModEffects.USED_BANED)
                || (user.hasEffect(ModEffects.TIME_STOP)
                        && !TimeStopEffect.canMovePlayers.contains(user.getUUID())))) {
            return InteractionResult.PASS;
        }
        if (entity instanceof PlayerBodyEntity body) {
            if (body instanceof SaltedFishBodyEntity || body.isRemoved()) { return InteractionResult.PASS; }
            if (!user.level().isClientSide) {
                body.discard();
                user.level().playSound(null, body.getX(), body.getY() + .1f, body.getZ(), SoundEvents.BUNDLE_INSERT, SoundSource.PLAYERS, 0.5f, 1f + user.level().random.nextFloat() * .1f - .05f);
                if (!user.isCreative()) {
                    if (SRE.REPLAY_MANAGER != null) {
                        SRE.REPLAY_MANAGER.recordItemUse(user.getUUID(), BuiltInRegistries.ITEM.getKey(this));
                    }
                    user.getItemInHand(hand).shrink(1);
                    user.getCooldowns().addCooldown(TMMItems.BODY_BAG,
                            GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.BODY_BAG, 40));
                }
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }
}
