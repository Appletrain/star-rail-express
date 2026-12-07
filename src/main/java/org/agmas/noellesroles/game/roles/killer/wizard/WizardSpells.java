// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.wizard;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModItems;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
public final class WizardSpells {
    private WizardSpells() {
    }
    private static NoellesRolesConfig config() { return NoellesRolesConfig.HANDLER.instance(); }
    public static void castFireArrow(WizardPlayerComponent comp, ServerPlayer sp) {
        if (!(sp.level() instanceof ServerLevel level)) { return; }
        Vec3 start = sp.getEyePosition();
        Vec3 dir = sp.getViewVector(1.0f).normalize();
        double range = config().wizardFireArrowRange;
        int maxPierce = config().wizardFireArrowMaxPierce;
        double hitRadius = 1.0;
        double step = 0.25;
        Set<UUID> hit = new HashSet<>();
        Vec3 pos = start;
        for (double traveled = 0; traveled <= range; traveled += step) {
            pos = start.add(dir.scale(traveled));
            if (traveled % 1.0 < step) {
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.x, pos.y, pos.z, 1, 0.0, 0.0, 0.0, 0.0);
                level.sendParticles(ParticleTypes.SMOKE, pos.x, pos.y, pos.z, 1, 0.02, 0.02, 0.02, 0.0);
            }
            for (Player p : level.players()) {
                if (p == sp || hit.contains(p.getUUID()) || !GameUtils.isPlayerAliveAndSurvival(p)) { continue; }
                if (p.getBoundingBox().inflate(hitRadius - 0.5).contains(pos)
                        || p.position().add(0, p.getBbHeight() / 2, 0).distanceToSqr(pos) <= hitRadius * hitRadius) {
                    if (p instanceof ServerPlayer target) {
                        hit.add(p.getUUID());
                        level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, p.getX(), p.getY() + 1.0, p.getZ(),
                                6, 0.2, 0.4, 0.2, 0.01);
                        level.sendParticles(ParticleTypes.SMOKE, p.getX(), p.getY() + 1.0, p.getZ(), 4, 0.2, 0.4, 0.2, 0.0);
                        comp.onFireArrowHit(sp, target);
                    }
                }
            }
            if (hit.size() >= maxPierce) { break; }
            BlockPos bp = BlockPos.containing(pos);
            BlockState state = level.getBlockState(bp);
            if (!state.getCollisionShape(level, bp).isEmpty()) { break; }
        }
        level.playSound(null, sp.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 0.5f, 0.7f);
        level.sendParticles(ParticleTypes.SMOKE, pos.x, pos.y, pos.z, 8, 0.2, 0.2, 0.2, 0.02);
    }
    public static void castNineRingFireball(WizardPlayerComponent comp, ServerPlayer sp) {
        if (!(sp.level() instanceof ServerLevel level)) { return; }
        Vec3 start = sp.getEyePosition();
        Vec3 dir = sp.getViewVector(1.0f).normalize();
        double range = config().wizardFireballRange;
        double radius = config().wizardFireballRadius;
        double step = 0.5;
        Vec3 detonation = start.add(dir.scale(range));
        for (double traveled = 0; traveled <= range; traveled += step) {
            Vec3 pos = start.add(dir.scale(traveled));
            BlockPos bp = BlockPos.containing(pos);
            BlockState state = level.getBlockState(bp);
            if (!state.getCollisionShape(level, bp).isEmpty()) {
                detonation = traveled > 0 ? pos.subtract(dir.scale(step)) : pos;
                break;
            }
            level.sendParticles(ParticleTypes.FLAME, pos.x, pos.y, pos.z, 3, 0.1, 0.1, 0.1, 0.0);
            boolean found = false;
            for (Player p : level.players()) {
                if (p == sp || !GameUtils.isPlayerAliveAndSurvival(p)) { continue; }
                if (p.position().add(0, p.getBbHeight() / 2, 0).distanceToSqr(pos) <= 1.5 * 1.5) {
                    detonation = pos;
                    found = true;
                    break;
                }
            }
            if (found) { break; }
        }
        explode(level, detonation, radius, sp, comp);
    }
    private static void explode(ServerLevel level, Vec3 center, double radius, ServerPlayer caster, WizardPlayerComponent comp) {
        for (int ring = 1; ring <= 9; ring++) {
            double r = radius * ring / 9.0;
            int points = 8 + ring * 2;
            for (int i = 0; i < points; i++) {
                double angle = (Math.PI * 2 * i) / points;
                double x = center.x + Math.cos(angle) * r;
                double z = center.z + Math.sin(angle) * r;
                level.sendParticles(ParticleTypes.FLAME, x, center.y, z, 1, 0.0, 0.05, 0.0, 0.01);
            }
        }
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, center.x, center.y, center.z, 1, 0, 0, 0, 0);
        level.playSound(null, BlockPos.containing(center), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 4.0f, 0.9f);
        double r2 = radius * radius;
        int killed = 0;
        for (Player p : level.players()) {
            if (comp.fireballKills >= config().wizardFireballMaxKills) { break; }
            if (p == caster || !GameUtils.isPlayerAliveAndSurvival(p)) { continue; }
            Vec3 targetCenter = p.position().add(0, p.getBbHeight() / 2, 0);
            if (targetCenter.distanceToSqr(center) <= r2) {
                BlockHitResult los = level.clip(new ClipContext(
                        center, p.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
                if (los.getType() == HitResult.Type.BLOCK) { continue; }
                GameUtils.killPlayer(p, true, caster, Noellesroles.id("wizard_fireball"));
                if (!GameUtils.isPlayerAliveAndSurvival(p)) {
                    killed++;
                    comp.fireballKills++;
                }
            }
        }
        if (killed > 0) {
            comp.sync();
            comp.onKillWhileShielded();
            caster.getCooldowns().addCooldown(ModItems.WIZARD_STAFF,
                    io.wifi.starrailexpress.game.GameConstants.ITEM_COOLDOWNS.get(io.wifi.starrailexpress.index.TMMItems.KNIFE));
        }
    }
}
