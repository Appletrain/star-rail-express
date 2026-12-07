// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.monokuma;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.joml.Vector3f;
import java.util.List;
public class YinYangSwordItem extends Item {
    public static final int CHARGE_TIME = 20;
    private static final double AOE_RANGE = 3.2;
    @SuppressWarnings("unused")
    private static final double DASH_DISTANCE = 6.0;
    public YinYangSwordItem(Item.Properties settings) { super(settings); }
    @Override public InteractionResultHolder<ItemStack> use(Level world, Player user, InteractionHand hand) {
        ItemStack stack = user.getItemInHand(hand);
        if (!(user instanceof ServerPlayer sp))
            return InteractionResultHolder.pass(stack);
        if (sp.isSpectator() || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sp))
            return InteractionResultHolder.pass(stack);
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.serverLevel());
        if (!gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.MONOKUMA))
            return InteractionResultHolder.pass(stack);
        if (sp.hasEffect(ModEffects.SAFE_TIME) || sp.hasEffect(ModEffects.USED_BANED))
            return InteractionResultHolder.pass(stack);
        if (sp.getCooldowns().isOnCooldown(ModItems.YINYANG_SWORD))
            return InteractionResultHolder.pass(stack);
        var comp = MonokumaPlayerComponent.KEY.getNullable(sp);
        if (comp != null && comp.phase == 2 && comp.aoeChargeTimer <= 0) {
            comp.aoeChargeTimer = CHARGE_TIME;
            comp.sync();
            user.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 254, true, false, true));
            world.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                    SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 0.5f);
            return InteractionResultHolder.consume(stack);
        }
        return InteractionResultHolder.pass(stack);
    }
    public static void spawnChargeParticles(ServerPlayer sp, int chargeTimer) {
        ServerLevel serverLevel = sp.serverLevel();
        float progress = 1.0f - ((float) chargeTimer / CHARGE_TIME);
        double radius = 0.65 + progress * 1.35;
        int particleCount = 4 + (int) (progress * 8.0f);
        double baseY = sp.getY() + 1.0 + progress * 0.35;
        for (int i = 0; i < particleCount; i++) {
            double angle = (serverLevel.random.nextDouble() * Math.PI * 2.0) + serverLevel.getGameTime() * 0.12;
            double spiral = radius * (0.55 + serverLevel.random.nextDouble() * 0.45);
            double px = sp.getX() + Math.cos(angle) * spiral;
            double py = baseY + (serverLevel.random.nextDouble() - 0.5) * 1.4;
            double pz = sp.getZ() + Math.sin(angle) * spiral;
            serverLevel.sendParticles(new DustParticleOptions(new Vector3f(0.02f, 0.02f, 0.02f), 1.0f + progress * 1.2f),
                    px, py, pz, 1, -Math.cos(angle) * 0.04, 0.02 + progress * 0.04, -Math.sin(angle) * 0.04, 0.0);
            serverLevel.sendParticles(new DustParticleOptions(new Vector3f(1.0f, 1.0f, 1.0f), 0.9f + progress),
                    px * 0.35 + sp.getX() * 0.65, py, pz * 0.35 + sp.getZ() * 0.65, 1, 0.0, 0.01 + progress * 0.03, 0.0, 0.0);
        }
        int flashCount = 1 + (int) (progress * 2.0f);
        serverLevel.sendParticles(ParticleTypes.END_ROD, sp.getX(), sp.getY() + 1.15, sp.getZ(), flashCount,
                0.18 + progress * 0.3, 0.28 + progress * 0.2, 0.18 + progress * 0.3, 0.01);
        if (chargeTimer == CHARGE_TIME / 2 || chargeTimer == 4) {
            serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS,
                    0.55f + progress * 0.25f, 0.7f + progress * 0.45f);
        }
    }
    @Override public void inventoryTick(ItemStack itemStack, Level level, Entity entity, int i, boolean bl) {
        if (level.isClientSide && entity instanceof Player player && !player.isSpectator()) {
            if (player.getMainHandItem().is(itemStack.getItem())) {
                if (!player.getCooldowns().isOnCooldown(ModItems.YINYANG_SWORD)) {
                    player.displayClientMessage(Component.translatable("message.noellesroles.yinyang_dash_tip",
                                    Component.keybind("key.drop").withStyle(ChatFormatting.GREEN),Component.keybind("key.use").withStyle(ChatFormatting.GREEN))
                            .withStyle(ChatFormatting.GOLD), true);
                }
            }
        }
    }
    public static void releaseAOE(ServerPlayer sp) {
        if (sp == null || sp.isSpectator() || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sp))
            return;
        ServerLevel serverLevel = sp.serverLevel();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
        if (!gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.MONOKUMA))
            return;
        var comp = MonokumaPlayerComponent.KEY.getNullable(sp);
        if (comp == null || comp.phase != 2)
            return;
        AABB aoe = sp.getBoundingBox().inflate(AOE_RANGE);
        List<Player> targets = serverLevel.getEntitiesOfClass(Player.class, aoe,
                p -> p != sp && GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(p));
        int count = 0;
        for (Player target : targets) {
            count++;
            if (count >= 5)
                break;
            GameUtils.killPlayer(target, true, sp, Noellesroles.id("yinyang_sword_aoe"));
        }
        spawnReleaseBurst(serverLevel, sp);
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.85f, 1.35f);
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.8f, 0.35f);
        performDashAfterCharge(serverLevel, sp);
        sp.getCooldowns().addCooldown(ModItems.YINYANG_SWORD, 60);
    }
    private static void performDashAfterCharge(ServerLevel serverLevel, ServerPlayer sp) {
        var comp = MonokumaPlayerComponent.KEY.getNullable(sp);
        if (comp != null && comp.phase == 2) {
            comp.dashAnimTimer = 8;
            comp.sync();
        }
        Vec3 lookVec = sp.getViewVector(1.0f);
        double dashSpeed = 1.75;
        Vec3 horizontalLook = new Vec3(lookVec.x, 0, lookVec.z);
        if (horizontalLook.lengthSqr() > 1.0E-4) {
            horizontalLook = horizontalLook.normalize();
        }
        Vec3 dashVector = horizontalLook.scale(dashSpeed);
        sp.setDeltaMovement(dashVector.x, sp.getDeltaMovement().y, dashVector.z);
        sp.hurtMarked = true;
        sp.fallDistance = 0;
        spawnDashTrail(serverLevel, sp, dashVector, true);
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 1.2f);
    }
    public static void performDashAttack(Player user) {
        if (!(user instanceof ServerPlayer sp))
            return;
        if (sp.isSpectator() || !GameUtils.isPlayerAliveAndSurvivalIgnoreShitSplit(sp))
            return;
        ServerLevel serverLevel = sp.serverLevel();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
        if (!gameWorld.isRunning() || !gameWorld.isRole(sp, ModRoles.MONOKUMA))
            return;
        if (sp.hasEffect(ModEffects.SAFE_TIME) || sp.hasEffect(ModEffects.USED_BANED))
            return;
        if (sp.getCooldowns().isOnCooldown(ModItems.YINYANG_SWORD))
            return;
        var comp = MonokumaPlayerComponent.KEY.getNullable(sp);
        if (comp == null || comp.phase != 2 || comp.aoeChargeTimer > 0)
            return;
        comp.dashAnimTimer = 8;
        comp.sync();
        Vec3 lookVec = sp.getViewVector(1.0f);
        double dashSpeed = 2.5;
        Vec3 horizontalLook = new Vec3(lookVec.x, 0, lookVec.z);
        if (horizontalLook.lengthSqr() > 1.0E-4) {
            horizontalLook = horizontalLook.normalize();
        }
        Vec3 dashVector = horizontalLook.scale(dashSpeed);
        sp.setDeltaMovement(dashVector.x, sp.getDeltaMovement().y, dashVector.z);
        sp.connection.send(new ClientboundSetEntityMotionPacket(sp.getId(), dashVector.scale(0.75f)));
        sp.fallDistance = 0;
        spawnDashTrail(serverLevel, sp, dashVector, false);
        serverLevel.playSound(null, sp.getX(), sp.getY(), sp.getZ(),
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 1.2f);
        sp.getCooldowns().addCooldown(ModItems.YINYANG_SWORD, 40);
    }
    private static void spawnReleaseBurst(ServerLevel serverLevel, ServerPlayer sp) {
        double centerX = sp.getX();
        double centerY = sp.getY() + 1.0;
        double centerZ = sp.getZ();
        serverLevel.sendParticles(ParticleTypes.FLASH, centerX, centerY, centerZ, 2, 0.0, 0.0, 0.0, 0.0);
        serverLevel.sendParticles(ParticleTypes.EXPLOSION, centerX, centerY, centerZ, 4, 0.5, 0.35, 0.5, 0.0);
        for (int ring = 0; ring < 3; ring++) {
            double radius = 1.4 + ring * 1.4;
            int points = 12 + ring * 6;
            double speed = 0.12 + ring * 0.04;
            for (int i = 0; i < points; i++) {
                double angle = (Math.PI * 2.0 * i) / points;
                double cos = Math.cos(angle);
                double sin = Math.sin(angle);
                double px = centerX + cos * radius;
                double pz = centerZ + sin * radius;
                serverLevel.sendParticles(new DustParticleOptions(new Vector3f(0.02f, 0.02f, 0.02f), 1.15f + ring * 0.2f),
                        px, centerY + ring * 0.08, pz, 1, cos * speed, 0.01, sin * speed, 0.0);
                serverLevel.sendParticles(new DustParticleOptions(new Vector3f(1.0f, 1.0f, 1.0f), 1.05f + ring * 0.18f),
                        centerX + cos * (radius * 0.82), centerY + 0.08 + ring * 0.08, centerZ + sin * (radius * 0.82),
                        1, cos * speed * 0.8, 0.02, sin * speed * 0.8, 0.0);
            }
        }
        serverLevel.sendParticles(ParticleTypes.END_ROD, centerX, centerY, centerZ, 6, 0.75, 0.5, 0.75, 0.08);
        for (int wave = 0; wave < 2; wave++) {
            double waveRadius = 2.0 + wave * 1.8;
            int wavePoints = 8;
            for (int i = 0; i < wavePoints; i++) {
                double angle = (Math.PI * 2.0 * i) / wavePoints + (wave * 0.3);
                double cos = Math.cos(angle);
                double sin = Math.sin(angle);
                double px = centerX + cos * waveRadius;
                double py = centerY + (wave - 0.5) * 0.35;
                double pz = centerZ + sin * waveRadius;
                serverLevel.sendParticles(new DustParticleOptions(new Vector3f(0.5f, 0.5f, 0.5f), 0.85f), px, py, pz,
                        1, cos * 0.15, 0.05, sin * 0.15, 0.0);
            }
        }
    }
    private static void spawnDashTrail(ServerLevel serverLevel, ServerPlayer sp, Vec3 dashVector, boolean empowered) {
        int trailCount = empowered ? 12 : 8;
        double sideSpread = empowered ? 0.42 : 0.28;
        for (int i = 0; i < trailCount; i++) {
            double progress = (double) i / trailCount;
            double offsetX = (sp.getRandom().nextDouble() - 0.5) * sideSpread;
            double offsetY = (sp.getRandom().nextDouble() - 0.5) * sideSpread;
            double offsetZ = (sp.getRandom().nextDouble() - 0.5) * sideSpread;
            serverLevel.sendParticles(new DustParticleOptions(new Vector3f(0.0f, 0.0f, 0.0f), empowered ? 1.3f : 1.0f),
                    sp.getX() - dashVector.x * progress + offsetX,
                    sp.getY() + sp.getBbHeight() * 0.5 - dashVector.y * progress + offsetY,
                    sp.getZ() - dashVector.z * progress + offsetZ, 1, 0, 0, 0, 0.05);
            serverLevel.sendParticles(new DustParticleOptions(new Vector3f(1.0f, 1.0f, 1.0f), empowered ? 1.25f : 1.0f),
                    sp.getX() - dashVector.x * progress + offsetX * 0.6,
                    sp.getY() + sp.getBbHeight() * 0.5 - dashVector.y * progress + offsetY * 0.6,
                    sp.getZ() - dashVector.z * progress + offsetZ * 0.6, 1, 0, 0, 0, 0.05);
        }
        if (empowered) {
            serverLevel.sendParticles(ParticleTypes.END_ROD, sp.getX(), sp.getY() + 1.1, sp.getZ(), 5, 0.35, 0.25, 0.35, 0.05);
        }
    }
}
