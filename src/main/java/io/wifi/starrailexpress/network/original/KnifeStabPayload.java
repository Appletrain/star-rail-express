// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.network.original;
import io.wifi.starrailexpress.contract.combat.ItemCooldownModifierApi;
import io.wifi.starrailexpress.internal.BuiltinRoleModuleHooks;
import io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.MeleeActionKind;
import io.wifi.starrailexpress.internal.ServerWeaponPipeline;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.KillerKnifeDurability;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
public record KnifeStabPayload(int target) implements CustomPacketPayload {
    public static final Type<KnifeStabPayload> ID = new Type<>(SRE.id("knifestab"));
    public static final StreamCodec<FriendlyByteBuf, KnifeStabPayload> CODEC = StreamCodec.composite(ByteBufCodecs.INT,
            KnifeStabPayload::target, KnifeStabPayload::new);
    @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    public static class Receiver implements ServerPlayNetworking.PlayPayloadHandler<KnifeStabPayload> {
        @Override public void receive(@NotNull KnifeStabPayload payload, ServerPlayNetworking.@NotNull Context context) {
            ServerPlayer player = context.player();
            ItemStack knife = player.getMainHandItem();
            if (knife.getItem() instanceof org.agmas.noellesroles.content.item.FakeKnifeItem) return;
            var candidate = player.serverLevel().getEntity(payload.target());
            if (candidate instanceof io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.KnifeTarget target) {
                if (!candidate.isRemoved() && candidate.distanceTo(player) <= 4.25 && player.hasLineOfSight(candidate)) target.stab(player);
                return;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(player)) return;
            if (player.hasEffect(org.agmas.noellesroles.init.ModEffects.SAFE_TIME)
                    || player.hasEffect(org.agmas.noellesroles.init.ModEffects.USED_BANED)) return;
            if (knife.getItem() instanceof org.agmas.noellesroles.content.item.NinjaKnifeItem) return;
            if (!(knife.getItem() instanceof io.wifi.starrailexpress.content.item.KnifeItem)
                    && !knife.is(TMMItems.KNIFE)
                    && !knife.is(io.wifi.starrailexpress.index.tag.TMMItemTags.KNIVES)) return;
            if (player.getCooldowns().isOnCooldown(knife.getItem()) || player.getCooldowns().isOnCooldown(TMMItems.KNIFE)) return;
            int base = GameConstants.ITEM_COOLDOWNS.getOrDefault(TMMItems.KNIFE, 600);
            if (candidate == null || candidate == player || candidate.distanceTo(player) > 4.25) return;
            var attack = ServerWeaponPipeline.melee(player, InteractionHand.MAIN_HAND, MeleeActionKind.KNIFE_STAB, candidate, base);
            if (attack == null || !(attack.resolvedTarget() instanceof ServerPlayer target) || target.level() != player.level()) return;
            if (target == player || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(target)) return;
            if (target.distanceTo(player) > 4.25) return;
            if (!io.wifi.starrailexpress.util.WeaponRaycastUtils.hasWeaponLineOfSight(
                    player.level(), player, target, 4.25D, false)) return;
            boolean durabilityKnife = KillerKnifeDurability.isDurabilityModeEnabled(player.level())
                    && KillerKnifeDurability.isMarkedKnife(knife);
            if (durabilityKnife && KillerKnifeDurability.isDepleted(knife)) {
                player.displayClientMessage(
                        Component.translatable("message.sre.knife.depleted").withStyle(ChatFormatting.DARK_RED), true);
                return;
            }
            SREGameWorldComponent game = SREGameWorldComponent.KEY.get(player.level());
            final var role = game.getRole(player);
            if (role != null) {
                if (!role.onUseKnifeHit(player, target)) { return; }
            }
            GameUtils.killPlayer(target, true, player, GameConstants.DeathReasons.KNIFE);
            target.playSound(TMMSounds.ITEM_KNIFE_STAB, 1.0f, 1.0f);
            if (durabilityKnife && KillerKnifeDurability.consumeOne(knife,player)) {
                player.displayClientMessage(
                        Component.translatable("message.sre.knife.broken").withStyle(ChatFormatting.DARK_RED), true);
            }
            if (attack.consumeWeaponStack() && !player.isCreative()) knife.shrink(1);
            player.swing(InteractionHand.MAIN_HAND);
            var cooldowns = player.getCooldowns();
            if (!player.isCreative() && !SREGameWorldComponent.KEY.get(player.level()).isRole(player, TMMRoles.LOOSE_END)
                    && !SREGameWorldComponent.KEY.get(player.level()).isRole(player, SpecialGameModeRoles.SUPER_LOOSE_END)) {
                BuiltinRoleModuleHooks.get().knifeCooldown(player, target, base);
                var item = ItemCooldownModifierApi.KNIFE_COOLDOWN_TARGET.invoker().resolve(player, knife, TMMItems.KNIFE);
                int resolvedCooldown = attack.resolvedCooldownTicks();
                cooldowns.addCooldown(item, resolvedCooldown);
                if (item == TMMItems.KNIFE && knife.is(org.agmas.noellesroles.init.ModItems.SP_KNIFE)) {
                    cooldowns.addCooldown(org.agmas.noellesroles.init.ModItems.SP_KNIFE, resolvedCooldown);
                }
                io.wifi.starrailexpress.api.WorldInteractionRules.knifeUsed(player, knife);
            }
        }
    }
}
