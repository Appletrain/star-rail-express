// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.blood;
import io.wifi.starrailexpress.content.entity.GrenadeEntity;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.index.TMMItems;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.client.blood.particle.BloodParticle;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.init.ModParticles;
import java.util.LinkedHashSet;
import java.util.SequencedSet;
@Environment(EnvType.CLIENT)
public class BloodMain {
    private boolean grenadeThisTick = false;
    public volatile boolean enabled = false;
    private SequencedSet<Boolean> hasGrenade = new LinkedHashSet<>();
    public void init() {
        ParticleFactoryRegistry.getInstance().register(ModParticles.BLOOD_PARTICLE, BloodParticle.Factory::new);
        BloodItems.addItem(TMMItems.REVOLVER, 3.0, 1.0, 5, 7, new Vec3(0.5, 0.5, 0.5));
        BloodItems.addItem(ModItems.PATROLLER_REVOLVER, 3.0, 1.0, 5, 7, new Vec3(0.5, 0.5, 0.5));
        BloodItems.addItem(ModItems.BANDIT_REVOLVER, 3.0, 1.0, 5, 7, new Vec3(0.5, 0.5, 0.5));
        BloodItems.addItem(TMMItems.DERRINGER, 3.0, 1.0, 5, 7, new Vec3(0.5, 0.5, 0.5));
        BloodItems.addItem(TMMItems.BAT, 0.5, 0.7, 5, 7, new Vec3(0.8, 0.8, 0.8));
        BloodItems.addItem(TMMItems.KNIFE, 1.0, 0.3, 5, 7, new Vec3(0.3, 0.3, 0.3));
        ClientTickEvents.END_CLIENT_TICK.register((client) -> {
            if (client.level != null) {
                if (this.enabled)
                    this.detectBloodSpawn(client.level);
            }
        });
    }
    private void detectBloodSpawn(ClientLevel world) {
        boolean isThereBodys = false;
        this.grenadeThisTick = false;
        var var3 = world.entitiesForRendering().iterator();
        while (true) {
            Entity entity;
            do {
                do {
                    if (!var3.hasNext()) {
                        if (this.grenadeThisTick) {
                            this.hasGrenade.add(true);
                        } else { this.hasGrenade.add(false); }
                        if (this.hasGrenade.size() > 2) { this.hasGrenade.removeLast(); }
                        if (!isThereBodys) { BloodParticle.clearParticles(); }
                        return;
                    }
                    entity = (Entity) var3.next();
                    if (entity instanceof GrenadeEntity) { this.grenadeThisTick = true; }
                } while (!(entity instanceof PlayerBodyEntity));
                isThereBodys = true;
            } while (entity.tickCount != 1);
            double closest = Double.MIN_VALUE;
            Player closestPlayer = null;
            var var8 = world.players().iterator();
            while (var8.hasNext()) {
                Player potentialKiller = (Player) var8.next();
                if (BloodItems.getItems().contains(potentialKiller.getInventory().getSelected().getItem())
                        && (double) potentialKiller.distanceTo(entity) > closest) { closestPlayer = potentialKiller; }
            }
            if (closestPlayer != null) {
                this.OnBloodSpawn(world, (PlayerBodyEntity) entity, closestPlayer,
                        closestPlayer.getInventory().getSelected().getItem());
            } else {
                this.OnBloodSpawn(world, (PlayerBodyEntity) entity, world.getNearestPlayer(entity, 1000.0), TMMItems.GRENADE);
            }
        }
    }
    private void OnBloodSpawn(ClientLevel world, PlayerBodyEntity victim, Player killer, Item weapon) {
        Vec3 pos = victim.getEyePosition();
        Vec3 rot = victim.getLookAngle();
        Vec3 pos2 = null;
        Vec3 rot2 = null;
        pos2 = pos.add(-rot.x, 0.8999999761581421, -rot.z);
        BloodRaycastUtils.RaycastResult raycast = BloodRaycastUtils.raycastToPlayerBox(killer, pos2);
        if (raycast != null) {
            pos2 = raycast.hitPosition;
            rot2 = raycast.normal;
            var strange_var = BloodItems.getBloods().iterator();
            while (strange_var.hasNext()) {
                BloodItems.ItemBlood blood = (BloodItems.ItemBlood) strange_var.next();
                if (this.hasGrenade.contains(true)) {
                    this.spawnRandomBlood(world, pos2, 5, 25, 50, new Vec3(0.8, 2.0, 0.8));
                    this.hasGrenade.clear();
                } else if (weapon.equals(blood.item)) {
                    this.spawnDirectionalBlood(world, pos2, rot2, blood.st, blood.dt, blood.minBlood, blood.maxBlood, blood.area);
                    this.spawnBloodCloud(world, pos2, blood.minBlood, blood.maxBlood, blood.area);
                }
            }
        }
    }
    public void spawnBloodCloud(ClientLevel world, Vec3 pos, int minBlood, int maxBlood, Vec3 area) {
        maxBlood /= 2;
        minBlood /= 2;
        RandomSource rand = RandomSource.create();
        int bloodAmount = rand.nextInt(maxBlood + 1 - minBlood) + minBlood;
        for (int i = 1; i <= bloodAmount; ++i) {
            double posX = pos.x + (area.x * (double) rand.nextFloat() - area.x / 2.0);
            double posY = pos.y + (area.y * (double) rand.nextFloat() - area.y / 2.0);
            double posZ = pos.z + (area.z * (double) rand.nextFloat() - area.z / 2.0);
            double velX = 0.0;
            double velY = 0.0;
            double velZ = 0.0;
            world.addParticle(ModParticles.BLOOD_PARTICLE, true, posX, posY, posZ, velX, velY, velZ);
        }
    }
    public void spawnDirectionalBlood(ClientLevel world, Vec3 pos, Vec3 rot, double strength, double directiveness,
            int minBlood, int maxBlood, Vec3 area) {
        RandomSource rand = RandomSource.create();
        int bloodAmount = rand.nextInt(maxBlood + 1 - minBlood) + minBlood;
        for (int i = 1; i <= bloodAmount; ++i) {
            double posX = pos.x + (area.x * (double) rand.nextFloat() - area.x / 2.0);
            double posY = pos.y + (area.y * (double) rand.nextFloat() - area.y / 2.0);
            double posZ = pos.z + (area.z * (double) rand.nextFloat() - area.z / 2.0);
            double velX = (rot.x + (directiveness * (double) rand.nextFloat() - directiveness / 2.0))
                    * (strength / 10.0);
            double velY = (rot.y + (directiveness * (double) rand.nextFloat() - directiveness / 2.0))
                    * (strength / 10.0);
            double velZ = (rot.z + (directiveness * (double) rand.nextFloat() - directiveness / 2.0))
                    * (strength / 10.0);
            world.addParticle(ModParticles.BLOOD_PARTICLE, true, posX, posY, posZ, velX, velY, velZ);
        }
    }
    public void spawnRandomBlood(ClientLevel world, Vec3 pos, int strength, int minBlood, int maxBlood, Vec3 area) {
        RandomSource rand = RandomSource.create();
        int bloodAmount = rand.nextInt(maxBlood + 1 - minBlood) + minBlood;
        for (int i = 1; i <= bloodAmount; ++i) {
            double posX = pos.x + (area.x * (double) rand.nextFloat() - area.x / 2.0);
            double posY = pos.y + (area.y * (double) rand.nextFloat() - area.y / 2.0);
            double posZ = pos.z + (area.z * (double) rand.nextFloat() - area.z / 2.0);
            double velX = (double) ((rand.nextFloat() * 2.0F - 1.0F) / 10.0F * (float) strength);
            double velY = (double) ((rand.nextFloat() * 2.0F - 1.0F) / 10.0F * (float) strength);
            double velZ = (double) ((rand.nextFloat() * 2.0F - 1.0F) / 10.0F * (float) strength);
            world.addParticle(ModParticles.BLOOD_PARTICLE, true, posX, posY, posZ, velX, velY, velZ);
        }
    }
}
