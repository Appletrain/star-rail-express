package io.wifi.starrailexpress.api.role;

import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.content.block.LockableButtonBlock;
import io.wifi.starrailexpress.content.block_entity.LockableButtonBlockEntity;
import io.wifi.starrailexpress.content.entity.GrenadeEntity;
import io.wifi.starrailexpress.content.entity.StickyGrenadeEntity;
import io.wifi.starrailexpress.content.item.KeyItem;
import io.wifi.starrailexpress.content.item.NoteItem;
import io.wifi.starrailexpress.contract.combat.ThrownItem;
import io.wifi.starrailexpress.index.TMMEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.content.entity.*;
import org.agmas.noellesroles.init.HSRConstants;
import org.agmas.noellesroles.init.ModEntities;
import org.jetbrains.annotations.Nullable;

/** Native effects for role skills. Never debits a player, spawns an entity or starts a cooldown. */
public final class RoleItemActions {
    private RoleItemActions() {}

    public static Projectile projectile(ServerLevel level, ThrownItem kind) {
        return switch (kind) {
            case GRENADE -> new GrenadeEntity(TMMEntities.GRENADE, level);
            case STICKY -> new StickyGrenadeEntity(TMMEntities.STICKY_GRENADE, level);
            case INCENDIARY -> new IncendiaryGrenadeEntity(ModEntities.INCENDIARY_GRENADE, level);
            case WALL_BREAK -> new WallBreakGrenadeEntity(ModEntities.WALL_BREAK_GRENADE, level);
            case CHLORINE -> new ChlorineBombEntity(ModEntities.CHLORINE_BOMB, level);
            case GAS_TANK -> new PoisonGasTankEntity(ModEntities.POISON_GAS_TANK_ENTITY, level);
            case FLASH -> new FlashGrenadeEntity(ModEntities.FLASH_GRENADE, level);
            case SLIME -> new SlimeGrenadeEntity(ModEntities.SLIME_GRENADE, level);
            case PURIFY -> new PurifyBombEntity(ModEntities.PURIFY_BOMB, level);
            case SMOKE -> new SmokeGrenadeEntity(ModEntities.SMOKE_GRENADE, level);
            case FLARE -> new FlareEntity(ModEntities.FLARE, level);
            case DECOY -> new DecoyGrenadeEntity(ModEntities.DECOY_GRENADE, level);
        };
    }

    public static @Nullable Entity firecracker(ServerLevel level) { return TMMEntities.FIRECRACKER.create(level); }

    public static void toxin(ServerPlayer victim, ServerPlayer operator) {
        SREPlayerPoisonComponent.KEY.get(victim).setPoisonTicks(HSRConstants.toxinPoisonTime, operator.getUUID());
    }

    public static void hallucination(ServerLevel level, Vec3 position, double radius, int duration, int interval,
                                     ServerPlayer owner) {
        HallucinationAreaManager.createHallucinationArea(level, position, radius, duration, interval, owner);
    }

    public static boolean lockableButton(BlockState state) { return state.getBlock() instanceof LockableButtonBlock; }

    public static boolean unjamButton(ServerLevel level, BlockPos position) {
        if (!lockableButton(level.getBlockState(position))
                || !(level.getBlockEntity(position) instanceof LockableButtonBlockEntity button)) return false;
        button.setJammed(0);
        return true;
    }

    public static boolean isKeyOrNote(Item item) { return item instanceof KeyItem || item instanceof NoteItem; }
}
