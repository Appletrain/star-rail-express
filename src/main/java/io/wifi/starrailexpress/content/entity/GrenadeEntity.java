// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.entity;
import io.wifi.starrailexpress.api.WorldInteractionRules;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.contract.combat.ProjectileImpactEvents;
import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.content.entity.no_water_influenced.NoHeavyWaterInfluencedThrowableItemProjectile;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMEntities;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMParticles;
import io.wifi.starrailexpress.index.TMMSounds;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.entity.PuppeteerBodyEntity;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
public class GrenadeEntity extends NoHeavyWaterInfluencedThrowableItemProjectile {
    private static final float EXPLOSION_RADIUS = 4f;
    public static final double MIN_VISIBILITY_THRESHOLD = 0.15;
    public GrenadeEntity(EntityType<?> ignored, Level world) { super(TMMEntities.GRENADE, world); }
    @Override protected Item getDefaultItem() { return TMMItems.GRENADE; }
    @Override protected void onHit(HitResult hitResult) {
        ProjectileImpactEvents.GRENADE_EXPLODE.invoker().explode(this, hitResult.getLocation());
        super.onHit(hitResult);
        if (this.level() instanceof ServerLevel world) {
            world.playSound(null, this.blockPosition(), TMMSounds.ITEM_GRENADE_EXPLODE, SoundSource.PLAYERS, 5f,
                    1f + this.getRandom().nextFloat() * .1f - .05f);
            if (!ProjectileImpactEvents.REPLACE_GRENADE_BURST.invoker().replace(this)) {
                world.sendParticles(TMMParticles.BIG_EXPLOSION, this.getX(), this.getY() + .1f, this.getZ(), 1, 0, 0, 0, 0);
                world.sendParticles(ParticleTypes.SMOKE, this.getX(), this.getY() + .1f, this.getZ(), 100, 0, 0, 0, .2f);
                world.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, this.getDefaultItem().getDefaultInstance()),
                        this.getX(), this.getY() + .1f, this.getZ(), 100, 0, 0, 0, 1f);
            }
            Vec3 explosionPos = this.position();
            var hitted_players = new HashSet<Entity>();
            double[] yOffsets = {0.0, 0.5, -0.5, 1.0, -1.0};
            for (double yOff : yOffsets) {
                hitted_players.addAll(getPlayersAffectedByExplosion(world,
                        explosionPos.x, explosionPos.y + yOff, explosionPos.z, EXPLOSION_RADIUS));
            }
            boolean meatballInRange = false;
            boolean hasInnocentInRange = false;
            for (var entity : hitted_players) {
                if (entity instanceof Player player) {
                    var gameWorld = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(player.level());
                    if (gameWorld.isRole(player, org.agmas.noellesroles.role.ModRoles.MEATBALL)) {
                        meatballInRange = true;
                    } else if (gameWorld.isInnocent(player)) { hasInnocentInRange = true; }
                }
            }
            Player attacker = this.getOwner() instanceof Player playerEntity ? playerEntity : null;
            SREPlayerShopComponent killerShop = attacker != null
                    ? SREPlayerShopComponent.KEY.get(attacker) : null;
            int balanceBefore = killerShop != null ? killerShop.balance : 0;
            int MAX_KILL_PLAYER_COUNT = SREConfig.instance().grenadeMaxHurtPlayers;
            int count = 0;
            for (var entity : hitted_players) {
                if (entity instanceof Player player) {
                    if (meatballInRange && hasInnocentInRange) {
                        var gameWorld = io.wifi.starrailexpress.cca.SREGameWorldComponent.KEY.get(player.level());
                        if (gameWorld.isRole(player, org.agmas.noellesroles.role.ModRoles.MEATBALL)) {
                            if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
                                sp.displayClientMessage(net.minecraft.network.chat.Component
                                                .translatable("message.noellesroles.meatball.protected")
                                                .withStyle(net.minecraft.ChatFormatting.GREEN), true);
                            }
                            continue;
                        }
                    }
                    GameUtils.killPlayer(player, true, attacker, GameConstants.DeathReasons.GRENADE);
                }
                if (entity instanceof PuppeteerBodyEntity puppeteerBodyEntity) {
                    puppeteerBodyEntity.playerHurt(attacker, GameConstants.DeathReasons.GRENADE);
                }
                count++;
                if (count >= MAX_KILL_PLAYER_COUNT)
                    break;
            }
            if (killerShop != null) {
                int moneyEarned = killerShop.balance - balanceBefore;
                int grenadePerKill = SREConfig.instance().grenadeMoneyPerKill;
                int maxReward = SREConfig.instance().grenadeMaxMoneyReward;
                int targetReward = count * grenadePerKill;
                if (maxReward > 0 && targetReward > maxReward) { targetReward = maxReward; }
                int adjustment = targetReward - moneyEarned;
                if (adjustment != 0) { killerShop.award(adjustment, LedgerCategory.KILL_BOUNTY); }
            }
            this.discard();
        }
    }
    public static ArrayList<Entity> getPlayersAffectedByExplosion(Level level, double x, double y, double z, float radius) {
        float diameter = radius;
        int minX = Mth.floor(x - diameter - 1.0F);
        int maxX = Mth.floor(x + diameter + 1.0F);
        int minY = Mth.floor(y - diameter - 1.0F);
        int maxY = Mth.floor(y + diameter + 1.0F);
        int minZ = Mth.floor(z - diameter - 1.0F);
        int maxZ = Mth.floor(z + diameter + 1.0F);
        List<Entity> candidates = level.getEntities(null, new AABB(minX, minY, minZ, maxX, maxY, maxZ));
        Vec3 center = new Vec3(x, y, z);
        ArrayList<Entity> affected = new ArrayList<>();
        for (Entity entity : candidates) {
            if (entity instanceof Player player) {
                if (!GameUtils.isPlayerAliveAndSurvival(player))
                    continue;
                double distance = Math.sqrt(entity.distanceToSqr(center));
                double v = distance / diameter;
                if (v > 1.0)
                    continue;
                double visibility = computeSpatialVisibility(level, center, entity);
                if (visibility < MIN_VISIBILITY_THRESHOLD)
                    continue;
                affected.add(player);
            }
            if (entity instanceof PuppeteerBodyEntity puppeteerBodyEntity) {
                var owner = WorldInteractionRules.blastOwner(puppeteerBodyEntity, puppeteerBodyEntity.getOwner());
                if (owner != null) {
                    Player player = owner;
                    if (!GameUtils.isPlayerAliveAndSurvival(player))
                        continue;
                    double distance = Math.sqrt(puppeteerBodyEntity.distanceToSqr(center));
                    double v = distance / diameter;
                    if (v > 1.0)
                        continue;
                    double visibility = computeSpatialVisibility(level, center, puppeteerBodyEntity);
                    if (visibility < MIN_VISIBILITY_THRESHOLD)
                        continue;
                    affected.add(puppeteerBodyEntity);
                }
            }
        }
        affected.sort((a, b) -> {
            double da = a.distanceToSqr(x, y, z);
            double db = b.distanceToSqr(x, y, z);
            return Double.compare(da, db);
        });
        return affected;
    }
    public static double computeSpatialVisibility(Level level, Vec3 center, Entity entity) {
        List<Vec3> samplePoints = generateSpatialSamplePoints(entity);
        int visible = 0;
        int total = samplePoints.size();
        for (Vec3 point : samplePoints) {
            if (isLineOfSightClear(level, center, point, entity)) { visible++; }
        }
        return (double) visible / (double) total;
    }
    private static List<Vec3> generateSpatialSamplePoints(Entity entity) {
        AABB bb = entity.getBoundingBox();
        List<Vec3> points = new ArrayList<>(32);
        double minX = bb.minX, minY = bb.minY, minZ = bb.minZ;
        double maxX = bb.maxX, maxY = bb.maxY, maxZ = bb.maxZ;
        double midX = (minX + maxX) * 0.5;
        double midY = (minY + maxY) * 0.5;
        double midZ = (minZ + maxZ) * 0.5;
        points.add(new Vec3(minX, minY, minZ));
        points.add(new Vec3(minX, minY, maxZ));
        points.add(new Vec3(minX, maxY, minZ));
        points.add(new Vec3(minX, maxY, maxZ));
        points.add(new Vec3(maxX, minY, minZ));
        points.add(new Vec3(maxX, minY, maxZ));
        points.add(new Vec3(maxX, maxY, minZ));
        points.add(new Vec3(maxX, maxY, maxZ));
        points.add(new Vec3(midX, midY, midZ));
        points.add(new Vec3(midX, minY, midZ));
        points.add(new Vec3(midX, maxY, midZ));
        points.add(new Vec3(minX, midY, midZ));
        points.add(new Vec3(maxX, midY, midZ));
        points.add(new Vec3(midX, midY, minZ));
        points.add(new Vec3(midX, midY, maxZ));
        if (entity instanceof LivingEntity living) { points.add(living.getEyePosition()); }
        points.add(new Vec3(minX, midY, minZ));
        points.add(new Vec3(minX, midY, maxZ));
        points.add(new Vec3(maxX, midY, minZ));
        points.add(new Vec3(maxX, midY, maxZ));
        points.add(new Vec3(minX, minY, midZ));
        points.add(new Vec3(minX, maxY, midZ));
        points.add(new Vec3(maxX, minY, midZ));
        points.add(new Vec3(maxX, maxY, midZ));
        points.add(new Vec3(midX, minY, minZ));
        points.add(new Vec3(midX, minY, maxZ));
        points.add(new Vec3(midX, maxY, minZ));
        points.add(new Vec3(midX, maxY, maxZ));
        return points;
    }
    private static boolean isLineOfSightClear(Level level, Vec3 from, Vec3 to, Entity context) {
        ClipContext ctx = new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, context);
        BlockHitResult hit = level.clip(ctx);
        if (hit.getType() == HitResult.Type.MISS) { return true; }
        double hitDistSq = hit.getLocation().distanceToSqr(from);
        double targetDistSq = to.distanceToSqr(from);
        return hitDistSq + 0.01 >= targetDistSq;
    }
    public static boolean hasExplosionLineOfSight(Level level, Vec3 blastCenter, Entity entity) {
        Vec3 center = blastCenter.add(0.0D, 0.35D, 0.0D);
        Vec3 eye = entity instanceof LivingEntity le
                ? le.getEyePosition()
                : entity.position().add(0.0D, entity.getBbHeight() * 0.85D, 0.0D);
        Vec3 body = entity.position().add(0.0D, entity.getBbHeight() * 0.5D, 0.0D);
        return isLineOfSightClear(level, center, eye, entity) || isLineOfSightClear(level, center, body, entity);
    }
}
