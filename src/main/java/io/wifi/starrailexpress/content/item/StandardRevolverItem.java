// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.item;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import io.wifi.StarRailExpressID;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.particle.HandParticle;
import io.wifi.starrailexpress.client.render.TMMRenderLayers;
import io.wifi.starrailexpress.compat.CrosshairaddonsCompat;
import io.wifi.starrailexpress.event.AllowShootRevolverDrop;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.network.original.GunShootPayload;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import org.agmas.noellesroles.content.entity.RainbowHorseEntity;
import org.agmas.noellesroles.content.entity.CanyuesaHorseEntity;
import org.agmas.noellesroles.content.entity.SuperPigHorseEntity;
import org.jetbrains.annotations.NotNull;
public class StandardRevolverItem extends SkinableItem {
    public static final ResourceLocation ITEM_ID = ResourceLocation.fromNamespaceAndPath("starrailexpress", "standard_revolver");
    public StandardRevolverItem(Properties settings) { super(settings.durability(4)); }
    public static void registerEvents() {
        AllowShootRevolverDrop.EVENT.register((player, target) -> {
            if (player.getMainHandItem().is(TMMItems.STANDARD_REVOLVER)) { return TrueFalseResult.FALSE; }
            return TrueFalseResult.PASS;
        });
    }
    @Override public InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (user.getCooldowns().isOnCooldown(this)) { return InteractionResultHolder.fail(stack); }
        if (world.isClientSide) {
            final var gameComponent = SREClient.gameComponent;
            if (gameComponent != null) {
                final var role = gameComponent.getRole(user);
                if (role != null) {
                    if (!role.onUseGun(user)) { return InteractionResultHolder.fail(stack); }
                }
            }
            HitResult collision = getGunTarget(user);
            if (collision instanceof EntityHitResult entityHitResult) {
                Entity target = entityHitResult.getEntity();
                ClientPlayNetworking.send(new GunShootPayload(target.getId()));
                CrosshairaddonsCompat.arrowHit();
            } else { ClientPlayNetworking.send(new GunShootPayload(-1)); }
            user.setXRot(user.getXRot() - 4);
            spawnHandParticle();
        } else {
            SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(world);
            final var role = gameWorldComponent.getRole(user);
            if (role != null) {
                if (!role.onUseGun(user)) { return InteractionResultHolder.fail(stack); }
            }
        }
        return InteractionResultHolder.consume(stack);
    }
    @Environment(EnvType.CLIENT)
    public static void spawnHandParticle() {
        var shooter = net.minecraft.client.Minecraft.getInstance().player;
        if (shooter != null && io.wifi.starrailexpress.contract.client.ClientWeaponEffectEvents.FLASH
                .invoker().suppress(shooter)) return;
        HandParticle handParticle = new HandParticle().setTexture(StarRailExpressID.watheId("textures/particle/gunshot.png"))
                .setPos(0.1f, 0.275f, -0.2f).setMaxAge(3).setSize(0.5f).setVelocity(0f, 0f, 0f).setLight(15, 15)
                .setAlpha(1f, 0.1f).setRenderLayer(TMMRenderLayers::additive);
        SREClient.handParticleManager.spawn(handParticle);
    }
    public static HitResult getGunTarget(Player user) {
        HitResult result = ProjectileUtil.getHitResultOnViewVector(user, entity -> {
                    return entity instanceof Player player && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(player)
                            || entity instanceof PuppeteerBodyEntity
                            || entity instanceof org.agmas.noellesroles.content.entity.PigeonEntity
                            || entity instanceof RainbowHorseEntity || entity instanceof CanyuesaHorseEntity
                            || entity instanceof SuperPigHorseEntity;
                }, 20f);
        if (!(result instanceof net.minecraft.world.phys.EntityHitResult)) {
            HitResult undeadResult = ProjectileUtil.getHitResultOnViewVector(user,
                    entity -> entity instanceof org.agmas.noellesroles.content.entity.UndeadEntity && !entity.isRemoved(), 20f);
            if (undeadResult instanceof net.minecraft.world.phys.EntityHitResult) {
                result = undeadResult;
            } else {
                HitResult wireResult = ProjectileUtil.getHitResultOnViewVector(user,
                        entity -> entity instanceof org.agmas.noellesroles.content.entity.TripwireTrapEntity && !entity.isRemoved(), 20f);
                if (wireResult instanceof net.minecraft.world.phys.EntityHitResult) { result = wireResult; }
            }
        }
        return io.wifi.starrailexpress.util.WeaponRaycastUtils.includeExtraTargets(user, result, 20, false);
    }
    @Override public String getItemSkinType() { return "revolver"; }
}
