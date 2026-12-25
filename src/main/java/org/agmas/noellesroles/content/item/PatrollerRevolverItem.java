// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import io.wifi.StarRailExpressID;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.particle.HandParticle;
import io.wifi.starrailexpress.client.render.TMMRenderLayers;
import io.wifi.starrailexpress.compat.CrosshairaddonsCompat;
import io.wifi.starrailexpress.content.item.SkinableItem;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.original.GunShootPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.NotNull;
public class PatrollerRevolverItem extends SkinableItem {
    public PatrollerRevolverItem(Item.Properties settings) { super(settings.durability(4)); }
    public InteractionResultHolder<ItemStack> use(@NotNull Level world, @NotNull Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (user.getCooldowns().isOnCooldown(this)) { return InteractionResultHolder.fail(stack); }
        if (world.isClientSide) {
            return handleClientUse(user, stack);
        } else {
            SREGameWorldComponent gameComponent = (SREGameWorldComponent) SREGameWorldComponent.KEY.get(world);
            SRERole role = gameComponent.getRole(user);
            if (role != null && !role.onUseGun(user)) { return InteractionResultHolder.fail(stack); }
        }
        return InteractionResultHolder.consume(stack);
    }
    @Environment(EnvType.CLIENT)
    private static InteractionResultHolder<ItemStack> handleClientUse(Player user, ItemStack stack) {
        SREGameWorldComponent gameComponent = SREClient.gameComponent;
        if (gameComponent != null) {
            SRERole role = gameComponent.getRole(user);
            if (role != null && !role.onUseGun(user)) { return InteractionResultHolder.fail(stack); }
        }
        HitResult collision = getGunTarget(user);
        if (collision instanceof EntityHitResult entityHitResult) {
            Entity target = entityHitResult.getEntity();
            ClientPlayNetworking.send(new GunShootPayload(target.getId()));
            CrosshairaddonsCompat.arrowHit();
        } else { ClientPlayNetworking.send(new GunShootPayload(-1)); }
        user.setXRot(user.getXRot() - 4.0F);
        spawnHandParticle();
        return InteractionResultHolder.consume(stack);
    }
    @Environment(EnvType.CLIENT)
    public static void spawnHandParticle() {
        HandParticle handParticle = (new HandParticle()).setTexture(StarRailExpressID.watheId("textures/particle/gunshot.png"))
                .setPos(0.1F, 0.275F, -0.2F).setMaxAge(3.0F).setSize(0.5F).setVelocity(0.0F, 0.0F, 0.0F)
                .setLight(15, 15).setAlpha(new float[] { 1.0F, 0.1F }).setRenderLayer(TMMRenderLayers::additive);
        SREClient.handParticleManager.spawn(handParticle);
    }
    public static HitResult getGunTarget(Player user) {
        HitResult hit = ProjectileUtil.getHitResultOnViewVector(user, (entity) -> {
            if (io.wifi.starrailexpress.contract.combat.WeaponUsePredicates.EXTRA_TARGET.invoker().accepts(entity)) return true;
            if (entity instanceof Player player) { return GameUtils.isPlayerAliveAndSurvival(player); }
            return false;
        }, 15.0);
        if (!(hit instanceof EntityHitResult)) {
            HitResult undead = ProjectileUtil.getHitResultOnViewVector(user,
                    entity -> entity instanceof org.agmas.noellesroles.content.entity.UndeadEntity && !entity.isRemoved(), 15.0);
            if (undead instanceof EntityHitResult) { hit = undead; }
        }
        return hit;
    }
    @Override public String getItemSkinType() { return "revolver"; }
}
