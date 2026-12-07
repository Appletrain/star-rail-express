// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.utils;
import io.wifi.starrailexpress.content.entity.GrenadeEntity;
import io.wifi.starrailexpress.content.entity.NoteEntity;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.OnGameEnd;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.entity.vehicle.Boat;
import org.agmas.harpymodloader.events.GameInitializeEvent;
import org.agmas.noellesroles.content.block_entity.DevilRouletteTableEntity;
import org.agmas.noellesroles.content.entity.*;
import org.agmas.noellesroles.game.roles.innocence.cake_maker.CakeMakerComponent;
import org.agmas.noellesroles.game.roles.neutral.cuckoo.CuckooEggData;
import pro.fazeclan.river.stupid_express.role.necromancer.cca.NecromancerComponent;
public class EntityClearUtils {
    public static void registerResetEvent() {
        GameInitializeEvent.EVENT.register((serverLevel, gameWorldComponent, players) -> {
            LockEntityManager.getInstance().resetLockEntities();
            clearCuckooEggs(serverLevel);
            CuckooEggData.reset();
        });
        OnGameEnd.EVENT.register((world, gameWorldComponent) -> {
            var component = NecromancerComponent.KEY.get(world);
            component.reset();
            LockEntityManager.getInstance().resetLockEntities();
            clearCuckooEggs(world);
            CuckooEggData.reset();
            CakeMakerComponent.removeAllSmokerEntities(world);
            CakeMakerComponent.removeAllCakeEntities(world);
        });
    }
    public static boolean shouldClearOnReset(Entity entity) {
        if (entity instanceof Boat bt) {
            if (bt.getTags() != null) {
                if (bt.getTags().contains("sre.dream")) { return true; }
            }
        }
        if (entity instanceof LockEntity || entity instanceof Pig || entity instanceof CanyuesaHorseEntity ||
                entity instanceof SuperPigHorseEntity || entity instanceof MummyEntity || entity instanceof GrenadeEntity ||
                entity instanceof SmokeGrenadeEntity || entity instanceof ThrowingKnifeEntity ||
                entity instanceof ChlorineBombEntity || entity instanceof PurifyBombEntity ||
                entity instanceof PoisonGasTankEntity || entity instanceof PoisonGasCloudEntity ||
                entity instanceof MudTrapEntity || entity instanceof TrapperNetEntity || entity instanceof TripwireTrapEntity ||
                entity instanceof PuppeteerBodyEntity || entity instanceof FlashGrenadeEntity || entity instanceof FlareEntity ||
                entity instanceof DecoyGrenadeEntity || entity instanceof SilenceTotemEntity || entity instanceof ThrownTrident ||
                entity instanceof AreaEffectCloud || entity instanceof ItemEntity || entity instanceof PlayerBodyEntity ||
                entity instanceof WheelchairEntity || entity instanceof RainbowHorseEntity ||
                entity instanceof KuiXiPuppetEntity || entity instanceof NoteEntity ||
                entity instanceof DevilRouletteTableEntity.TableTextDisplay ||
                entity instanceof DevilRouletteTableEntity.TableItemDisplay ||
                (entity instanceof net.minecraft.world.entity.Display.BlockDisplay bd
                        && (bd.getTags().contains(CakeMakerComponent.SMOKER_ENTITY_TAG)
                                || bd.getTags().contains(CakeMakerComponent.CAKE_ENTITY_TAG)))
                || (entity instanceof net.minecraft.world.entity.Interaction inter
                        && (inter.getTags().contains(CakeMakerComponent.SMOKER_ENTITY_TAG)
                                || inter.getTags().contains(CakeMakerComponent.CAKE_ENTITY_TAG)))) { return true; }
        if (entity instanceof io.github.mortuusars.exposure.world.entity.PhotographFrameEntity
                && entity instanceof org.agmas.noellesroles.game.roles.innocence.photographer.SrePhotographerFrame frame
                && frame.sre$isPhotographerPlaced())
            return true;
        return false;
    }
    public static void clearAllEntities(ServerLevel world) {
        try {
            java.util.List<net.minecraft.world.entity.Entity> entitiesToRemove = new java.util.ArrayList<>();
            world.getAllEntities().forEach((entity) -> {
                if (shouldClearOnReset(entity)) { entitiesToRemove.add(entity); }
            });
            for (net.minecraft.world.entity.Entity entity : entitiesToRemove) {
                if (!entity.isRemoved()) { entity.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED); }
            }
        } catch (Exception ignored) {
        }
    }
    private static void clearCuckooEggs(ServerLevel world) {
        try {
            java.util.List<net.minecraft.world.entity.Entity> eggsToRemove = new java.util.ArrayList<>();
            world.getAllEntities().forEach((entity) -> {
                if (isCuckooEggDisplayEntity(entity)) { eggsToRemove.add(entity); }
            });
            for (net.minecraft.world.entity.Entity egg : eggsToRemove) {
                if (!egg.isRemoved()) { egg.remove(net.minecraft.world.entity.Entity.RemovalReason.DISCARDED); }
            }
        } catch (Exception ignored) {
        }
    }
    private static boolean isCuckooEggDisplayEntity(net.minecraft.world.entity.Entity entity) {
        if (!(entity instanceof net.minecraft.world.entity.Display.BlockDisplay blockDisplay)) { return false; }
        return CuckooEggData.isCuckooEgg(entity)
                || blockDisplay.getBlockState().is(net.minecraft.world.level.block.Blocks.SNIFFER_EGG);
    }
}
