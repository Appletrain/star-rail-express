// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.item;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.compat.CrosshairaddonsCompat;
import io.wifi.starrailexpress.content.item.KnifeItem;
import io.wifi.starrailexpress.index.SREDataComponentTypes;
import io.wifi.starrailexpress.network.original.KnifeStabPayload;
import io.wifi.starrailexpress.util.Scheduler;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.init.ModParticles;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.NotNull;
import java.util.Random;
public class StalkerKnifeItem extends KnifeItem {
    public StalkerKnifeItem(Properties settings) { super(settings); }
    @Override public void inventoryTick(ItemStack itemStack, Level level, Entity entity, int i, boolean b) {
        if (entity instanceof Player && level.isClientSide) {
            handleClientInventoryTick(itemStack, level, entity, i, b);
        }
        super.inventoryTick(itemStack, level, entity, i, b);
    }
    @Environment(EnvType.CLIENT)
    private static void handleClientInventoryTick(ItemStack itemStack, Level level, Entity entity, int i, boolean b) {
        SREClient.stalkerKnifeInventoryTick(itemStack, level, entity, i, b);
    }
    @Override public InteractionResult useOn(UseOnContext useOnContext) {
        if (useOnContext.getHand() == InteractionHand.OFF_HAND)
            return InteractionResult.PASS;
        return super.useOn(useOnContext);
    }
    @Override public void releaseUsing(ItemStack stack, Level world, LivingEntity user, int remainingUseTicks) {
        if (user.isSpectator()) { return; }
        Integer i = stack.get(SREDataComponentTypes.WEAPON_USED_TIME);
        if (i == null)
            return;
        if (remainingUseTicks >= this.getUseDuration(stack, user) - i.intValue() || !(user instanceof Player attacker)
                || !world.isClientSide)
            return;
        SREGameWorldComponent game = SREGameWorldComponent.KEY.get(world);
        final var role = game.getRole(attacker);
        if (role != null) {
            if (!role.onUseKnife(attacker)) { return; }
        }
        HitResult collision = getKnifeTarget(attacker);
        if (collision instanceof EntityHitResult entityHitResult) {
            Entity target = entityHitResult.getEntity();
            if (SRE.REPLAY_MANAGER != null) {
                SRE.REPLAY_MANAGER.recordItemUse(user.getUUID(), BuiltInRegistries.ITEM.getKey(this));
            }
            sendClientStabAndEffects(world, attacker, target);
        }
    }
    @Environment(EnvType.CLIENT)
    private void sendClientStabAndEffects(Level world, Player attacker, Entity target) {
        ClientPlayNetworking.send(new KnifeStabPayload(target.getId()));
        CrosshairaddonsCompat.onAttack(target);
        spawnHitEffects(world, attacker, target);
    }
    @Override public InteractionResultHolder<ItemStack> use(Level world, @NotNull Player user, InteractionHand hand) {
        if (hand == InteractionHand.OFF_HAND)
            return InteractionResultHolder.pass(user.getItemInHand(hand));
        StalkerPlayerComponent stalkerComp = StalkerPlayerComponent.KEY.getNullable(user);
        if (SREGameWorldComponent.KEY.get(world).isRole(user, ModRoles.STALKER)
                && stalkerComp != null && stalkerComp.phase == 3) {
            user.getMainHandItem().set(SREDataComponentTypes.WEAPON_USED_TIME, 3);
        } else {
            user.getMainHandItem().set(SREDataComponentTypes.WEAPON_USED_TIME, 10);
        }
        return super.use(world, user, hand);
    }
    @Override public String getItemSkinType() { return "knife"; }
    @Environment(EnvType.CLIENT)
    private void spawnHitEffects(Level world, Player attacker, Entity target) {
        if (!(world instanceof net.minecraft.client.multiplayer.ClientLevel clientWorld)) { return; }
        Random rand = new Random();
        Vec3 targetPos = target.getEyePosition();
        target.playSound(io.wifi.starrailexpress.index.TMMSounds.ITEM_KNIFE_STAB, 1.2f, 0.8f + rand.nextFloat() * 0.4f);
        spawnBloodSplash(clientWorld, targetPos, target);
        spawnRedParticleBurst(clientWorld, targetPos, rand);
        spawnShockwaveRing(clientWorld, targetPos, rand);
        spawnDustParticles(clientWorld, targetPos, rand);
    }
    @Override public UseAnim getUseAnimation(ItemStack stack) {
        Integer i = stack.get(SREDataComponentTypes.WEAPON_USED_TIME);
        if (i == null) {
            return UseAnim.SPEAR;
        } else if (i.intValue() == 3) {
            return UseAnim.BOW;
        } else
            return UseAnim.SPEAR;
    }
    @Environment(EnvType.CLIENT)
    private void spawnBloodSplash(net.minecraft.client.multiplayer.ClientLevel world, Vec3 pos, Entity target) {
        int bloodAmount = 5 + target.level().random.nextInt(8);
        for (int i = 0; i < bloodAmount; i++) {
            double angle = Math.random() * Math.PI * 2;
            double speed = 0.3 + Math.random() * 0.5;
            double upwardVel = 0.2 + Math.random() * 0.3;
            double velX = Math.cos(angle) * speed * (0.5 + Math.random());
            double velY = upwardVel;
            double velZ = Math.sin(angle) * speed * (0.5 + Math.random());
            world.addParticle(ModParticles.BLOOD_PARTICLE, true,
                    pos.x + (Math.random() - 0.5) * 0.5, pos.y + (Math.random() - 0.5) * 0.5, pos.z + (Math.random() - 0.5) * 0.5,
                    velX, velY, velZ);
        }
    }
    @Environment(EnvType.CLIENT)
    private void spawnRedParticleBurst(net.minecraft.client.multiplayer.ClientLevel world, Vec3 pos, Random rand) {
        int particleCount = 40;
        for (int i = 0; i < particleCount; i++) {
            double theta = rand.nextDouble() * Math.PI * 2;
            double phi = Math.acos(2 * rand.nextDouble() - 1);
            double speed = 0.2 + rand.nextDouble() * 0.6;
            double velX = Math.sin(phi) * Math.cos(theta) * speed;
            double velY = Math.cos(phi) * speed;
            double velZ = Math.sin(phi) * Math.sin(theta) * speed;
            world.addParticle(ParticleTypes.END_ROD, pos.x + (rand.nextDouble() - 0.5) * 0.3,
                    pos.y + (rand.nextDouble() - 0.5) * 0.3, pos.z + (rand.nextDouble() - 0.5) * 0.3,
                    velX * 0.5, velY * 0.5, velZ * 0.5);
        }
    }
    @Environment(EnvType.CLIENT)
    private void spawnShockwaveRing(net.minecraft.client.multiplayer.ClientLevel world, Vec3 pos, Random rand) {
        int ringParticles = 10;
        double ringRadius = 1;
        for (int ring = 0; ring < 2; ring++) {
            double yOffset = ring * 0.3;
            for (int i = 0; i < ringParticles; i++) {
                double angle = (2 * Math.PI * i) / ringParticles;
                double x = pos.x + Math.cos(angle) * ringRadius;
                double z = pos.z + Math.sin(angle) * ringRadius;
                world.addParticle(ParticleTypes.CLOUD, x, pos.y + yOffset, z, 0, 0.02, 0);
            }
            ringRadius += 0.3;
        }
    }
    @Environment(EnvType.CLIENT)
    private void spawnDustParticles(net.minecraft.client.multiplayer.ClientLevel world, Vec3 pos, Random rand) {
        int dustCount = 12;
        for (int i = 0; i < dustCount; i++) {
            double offsetX = (rand.nextDouble() - 0.5) * 0.6;
            double offsetY = (rand.nextDouble() - 0.5) * 0.6;
            double offsetZ = (rand.nextDouble() - 0.5) * 0.6;
            world.addParticle(ParticleTypes.SMOKE, pos.x + offsetX, pos.y + offsetY, pos.z + offsetZ, 0, 0.05, 0);
        }
    }
    public static void performDashOnHit(Level world, Player attacker, Entity target) {
        if (target == null)
            return;
        if (!world.isClientSide) {
            if (attacker instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                Vec3 toTarget = target.position().subtract(attacker.position()).normalize();
                Vec3 horizontalDash = new Vec3(toTarget.x, 0, toTarget.z).normalize();
                double dashDistance = 1.5;
                Vec3 dashVector = horizontalDash.scale(dashDistance);
                attacker.setDeltaMovement(dashVector.x, attacker.getDeltaMovement().y, dashVector.z);
                serverPlayer.connection
                        .send(new ClientboundSetEntityMotionPacket(serverPlayer.getId(), dashVector.scale(0.75f)));
                attacker.fallDistance = 0;
            }
        } else {
            Vec3 dashDir = target.position().subtract(attacker.position()).normalize();
            for (int i = 0; i < 8; i++) {
                double progress = (double) i / 8.0;
                world.addParticle(ParticleTypes.END_ROD, attacker.getX() + dashDir.x * progress * 0.8, attacker.getY() + 0.5,
                        attacker.getZ() + dashDir.z * progress * 0.8, 0, 0.02, 0);
            }
        }
    }
    public boolean tryDashAttack(Player player, ItemStack stack, Level world) {
        if (!(player instanceof ServerPlayer serverPlayer))
            return false;
        if (!player.onGround()) { return false; }
        player.swing(InteractionHand.MAIN_HAND);
        float xRot = player.getXRot();
        double forwardFactor = Math.abs(Math.cos(Math.toRadians(xRot)));
        double verticalFactor = -Math.sin(Math.toRadians(xRot));
        double dashSpeed = 2.5;
        dashSpeed *= (0.7 + 1 * 0.6);
        net.minecraft.world.phys.Vec3 lookVec = player.getViewVector(1.0f);
        net.minecraft.world.phys.Vec3 dashVector = new net.minecraft.world.phys.Vec3(lookVec.x * forwardFactor * dashSpeed,
                verticalFactor * dashSpeed * 0.8, lookVec.z * forwardFactor * dashSpeed);
        player.setDeltaMovement(dashVector);
        serverPlayer.connection.send(new ClientboundSetEntityMotionPacket(serverPlayer.getId(), dashVector.scale(0.75f)));
        Random rand = new Random();
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
                io.wifi.starrailexpress.index.TMMSounds.ITEM_KNIFE_PREPARE, SoundSource.PLAYERS, 1.0f,
                1.5f + rand.nextFloat() * 0.2f);
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
                io.wifi.starrailexpress.index.TMMSounds.ITEM_KNIFE_PREPARE, SoundSource.PLAYERS, 0.6f,
                1.7f + rand.nextFloat() * 0.3f);
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.WITHER_BREAK_BLOCK, SoundSource.AMBIENT, 0.8f, 0.9f + rand.nextFloat() * 0.2f);
        int trailCount = 30;
        @SuppressWarnings("unused")
        double speedFactor = dashVector.length();
        for (int i = 0; i < trailCount; i++) {
            double progress = (double) i / trailCount;
            double offsetX = (rand.nextDouble() - 0.5) * 0.3 * (1.0 - progress);
            double offsetY = (rand.nextDouble() - 0.5) * 0.3 * (1.0 - progress);
            double offsetZ = (rand.nextDouble() - 0.5) * 0.3 * (1.0 - progress);
            if (i % 3 == 0) {
                ((ServerLevel) world).sendParticles(ParticleTypes.END_ROD, player.getX() - dashVector.x * progress + offsetX,
                        player.getY() - dashVector.y * progress + player.getBbHeight() * 0.5 + offsetY,
                        player.getZ() - dashVector.z * progress + offsetZ, 1, 0, 0, 0, 0.1);
            } else if (i % 3 == 1) {
                ((ServerLevel) world).sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                        player.getX() - dashVector.x * progress + offsetX * 0.7,
                        player.getY() - dashVector.y * progress + player.getBbHeight() * 0.5 + offsetY * 0.7,
                        player.getZ() - dashVector.z * progress + offsetZ * 0.7, 1, 0, 0, 0, 0.05);
            } else {
                ((ServerLevel) world).sendParticles(ParticleTypes.GLOW, player.getX() - dashVector.x * progress + offsetX * 1.2,
                        player.getY() - dashVector.y * progress + player.getBbHeight() * 0.5 + offsetY * 1.2,
                        player.getZ() - dashVector.z * progress + offsetZ * 1.2, 1, 0, 0, 0, 0.08);
            }
        }
        int waveCount = 3;
        ServerLevel serverWorld = (ServerLevel) world;
        for (int wave = 0; wave < waveCount; wave++) {
            int delayTicks = (int) (wave * 0.1 * 20);
            double radius = 0.3 + wave * 0.4;
            Scheduler.schedule(() -> {
                if (player.isRemoved() || !player.isAlive() || player.level() != serverWorld) {
                    return;
                }
                int particleCount = 16;
                for (int i = 0; i < particleCount; i++) {
                    double angle = (2 * Math.PI * i) / particleCount;
                    double x = player.getX() + Math.cos(angle) * radius;
                    double z = player.getZ() + Math.sin(angle) * radius;
                    serverWorld.sendParticles(ParticleTypes.CLOUD, x, player.getY() + 0.1, z, 1, 0.02, 0.05, 0.02, 0.0);
                    serverWorld.sendParticles(ParticleTypes.CRIMSON_SPORE, x, player.getY() + 0.1, z, 1,
                            0.01, 0.02, 0.01, 0.0);
                }
                for (int i = 0; i < 8; i++) {
                    double offsetX = (serverWorld.random.nextDouble() - 0.5) * 0.6;
                    double offsetZ = (serverWorld.random.nextDouble() - 0.5) * 0.6;
                    serverWorld.sendParticles(ParticleTypes.SMOKE, player.getX() + offsetX, player.getY() + 0.2,
                            player.getZ() + offsetZ, 1, 0, 0.08, 0, 0.1);
                }
            }, delayTicks);
        }
        int spiralCount = 20;
        for (int i = 0; i < spiralCount; i++) {
            double angle = (2 * Math.PI * i) / spiralCount;
            double height = (double) i / spiralCount * 1.5;
            double radius = 0.4 * (1.0 - (double) i / spiralCount);
            double x = player.getX() + Math.cos(angle) * radius;
            double y = player.getY() + height;
            double z = player.getZ() + Math.sin(angle) * radius;
            ((ServerLevel) world).sendParticles(ParticleTypes.FLAME, x, y, z, 1, 0, 0.02, 0, 0.0);
            ((ServerLevel) world).sendParticles(ParticleTypes.GLOW_SQUID_INK, x, y, z, 1, 0, 0.01, 0, 0.0);
        }
        int groundTrailCount = 15;
        for (int i = 0; i < groundTrailCount; i++) {
            double progress = (double) i / groundTrailCount;
            double radius = 0.2 * (1.0 - progress);
            for (int j = 0; j < 8; j++) {
                double angle = (2 * Math.PI * j) / 8;
                double x = player.getX() - dashVector.x * progress + Math.cos(angle) * radius;
                double y = player.getY() + 0.1;
                double z = player.getZ() - dashVector.z * progress + Math.sin(angle) * radius;
                ((ServerLevel) world).sendParticles(ParticleTypes.CRIMSON_SPORE, x, y, z, 1, 0, 0.01, 0, 0.0);
            }
        }
        return true;
    }
}
