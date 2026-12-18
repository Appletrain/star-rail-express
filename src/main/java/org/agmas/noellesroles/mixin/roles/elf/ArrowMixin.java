// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.mixin.roles.elf;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import org.agmas.noellesroles.init.HSRConstants;
import net.minecraft.world.item.alchemy.Potions;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.SpectralArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.agmas.noellesroles.game.roles.neutral.cupid.CupidPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.List;
@Mixin(AbstractArrow.class)
public class ArrowMixin {
    @Inject(method = "onHitEntity", at = @At("HEAD"), cancellable = true)
    private void noellesroles$onHitEntity(EntityHitResult entityHitResult, CallbackInfo ci) {
        if (SRE.isLobby)
            return;
        AbstractArrow arrow = (AbstractArrow) (Object) this;
        if (arrow.level().isClientSide() || arrow.isRemoved())
            return;
        if (entityHitResult.getEntity() instanceof PlayerBodyEntity) {
            arrow.discard();
            ci.cancel();
            return;
        }
        if (entityHitResult.getEntity() instanceof ServerPlayer player) {
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(player.serverLevel());
            if (gameWorld == null || !gameWorld.isRunning()) {
                arrow.discard();
                ci.cancel();
                return;
            }
            if (!GameUtils.isPlayerAliveAndSurvival(player) || player.hasEffect(ModEffects.SAFE_TIME)) {
                arrow.discard();
                ci.cancel();
                return;
            }
            if (arrow.getOwner() != null && arrow.getOwner().getUUID().equals(player.getUUID())) {
                arrow.discard();
                ci.cancel();
                return;
            }
            if (arrow instanceof SpectralArrow) {
                player.addEffect(new MobEffectInstance(MobEffects.GLOWING, 20 * 20, 0, false, false, true));
                arrow.discard();
                ci.cancel();
                return;
            }
            if (arrow instanceof Arrow) {
                ItemStack pickupItem = arrow.getPickupItemStackOrigin();
                PotionContents potionContents = pickupItem.get(DataComponents.POTION_CONTENTS);
                if (potionContents != null) {
                    for (MobEffectInstance instance : potionContents.getAllEffects()) {
                        if (instance.is(MobEffects.HARM)) {
                            ServerPlayer shooter = arrow.getOwner() instanceof ServerPlayer sp ? sp : null;
                            if (shooter == null || (GameUtils.isPlayerAliveAndSurvivalOrCreative(shooter)
                                    && !shooter.hasEffect(ModEffects.SAFE_TIME)
                                    && !shooter.hasEffect(ModEffects.USED_BANED))) {
                                GameUtils.killPlayer(player, true, shooter, SRE.id("arrow"));
                            }
                            arrow.discard();
                            ci.cancel();
                            return;
                        }
                    }
                }
                if (arrow.getOwner() instanceof ServerPlayer serverPlayer) {
                    if (!GameUtils.isPlayerAliveAndSurvivalOrCreative(serverPlayer)
                            || serverPlayer.hasEffect(ModEffects.SAFE_TIME)
                            || serverPlayer.hasEffect(ModEffects.USED_BANED)) {
                        arrow.discard();
                        ci.cancel();
                        return;
                    }
                    if (CupidPlayerComponent.handleArrowHit((Arrow) arrow, serverPlayer, player)) {
                        ci.cancel();
                        return;
                    }
                    if (gameWorld.isRole(serverPlayer, ModRoles.ELF)) {
                        if (potionContents != null && potionContents.potion().filter(Potions.POISON::equals).isPresent()) {
                            var poison = SREPlayerPoisonComponent.KEY.get(player);
                            if (poison.poisonTicks <= 0 || poison.fakePoison) {
                                poison.setPoisonTicks(HSRConstants.toxinPoisonTime, serverPlayer.getUUID());
                            }
                        } else {
                            GameUtils.killPlayer(player, true, serverPlayer, SRE.id("arrow"));
                        }
                        arrow.discard();
                        ci.cancel();
                        return;
                    }
                    if (gameWorld.isRole(serverPlayer, ModRoles.HUNTER)) {
                        GameUtils.killPlayer(player, true, serverPlayer, SRE.id("arrow"));
                        var hunterComp = org.agmas.noellesroles.component.ModComponents.HUNTER.getNullable(serverPlayer);
                        if (hunterComp != null) {
                            hunterComp.onKill();
                        }
                        arrow.discard();
                        ci.cancel();
                        return;
                    }
                    if (io.wifi.starrailexpress.contract.combat.WeaponCombatEvents.ARROW_HIT.invoker()
                            .handle(serverPlayer, player, (Arrow) arrow)) {
                        arrow.discard();
                        ci.cancel();
                        return;
                    }
                }
            }
        }
    }
    @Inject(method = "onHitBlock", at = @At("TAIL"))
    private void noellesroles$onHitBlock(BlockHitResult blockHitResult, CallbackInfo ci) {
        if (SRE.isLobby)
            return;
        AbstractArrow arrow = (AbstractArrow) (Object) this;
        if (arrow.level().isClientSide() || arrow.isRemoved())
            return;
        if (arrow instanceof SpectralArrow arrow1) {
            if (arrow.getOwner() instanceof ServerPlayer serverPlayer
                    && serverPlayer.serverLevel() == arrow.level()) {
                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(serverPlayer.serverLevel());
                if (gameWorld != null && gameWorld.isRunning() && gameWorld.isRole(serverPlayer, ModRoles.ELF)) {
                    BlockPos hitPos = blockHitResult.getBlockPos();
                    List<ServerPlayer> nearbyPlayers = serverPlayer.serverLevel().getEntitiesOfClass(ServerPlayer.class,
                            new AABB(hitPos).inflate(8), GameUtils::isPlayerAliveAndSurvival);
                    serverPlayer.sendSystemMessage(Component.translatable("message.arrow.near_by_players", nearbyPlayers.size())
                                    .withStyle(ChatFormatting.GREEN), true);
                    arrow1.discard();
                }
            }
        } else { arrow.discard(); }
    }
}
