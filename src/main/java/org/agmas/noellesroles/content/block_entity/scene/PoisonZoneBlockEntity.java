// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.block_entity.scene;
import io.wifi.starrailexpress.cca.SREPlayerPoisonComponent;
import io.wifi.starrailexpress.index.TMMParticles;
import io.wifi.starrailexpress.rules.PoisonRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.agmas.noellesroles.scene.SceneEventManager;
import org.agmas.noellesroles.scene.SceneParticles;
import java.util.List;
public class PoisonZoneBlockEntity extends BlockEntity {
    public static final int DWELL_TICKS = 400;
    public static final int POISON_TICKS = 600;
    public static final int ZONE_ACCELERATION = 2;
    private static final String CHANNEL = "poison";
    public PoisonZoneBlockEntity(BlockPos pos, BlockState state) { super(ModSceneBlocks.POISON_ZONE_ENTITY, pos, state); }
    public static void serverTick(Level level, BlockPos pos, BlockState state, PoisonZoneBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) { return; }
        AABB box = SceneParticles.sceneRegion(pos);
        if (serverLevel.getGameTime() % 2 == 0) { SceneParticles.regionScatter(serverLevel, box, TMMParticles.POISON, 4); }
        List<Player> players = serverLevel.getEntitiesOfClass(Player.class, box,
                p -> p.isAlive() && !p.isCreative() && !p.isSpectator());
        for (Player player : players) {
            SREPlayerPoisonComponent poison = SREPlayerPoisonComponent.KEY.get(player);
            if (poison.getPoisonTicks() > 0) {
                poison.poisonTicks = PoisonRules.accelerate(poison.poisonTicks, ZONE_ACCELERATION, Integer.MAX_VALUE);
                poison.sync();
                if (serverLevel.getGameTime() % 10 == 0) {
                    SceneParticles.burst(serverLevel, player.position().add(0, 1, 0), TMMParticles.POISON, 6, 0.3, 0.02);
                }
                continue;
            }
            int dwell = SceneEventManager.reportDwell(serverLevel, player, CHANNEL);
            if (dwell >= DWELL_TICKS) {
                SceneParticles.burst(serverLevel, player.position().add(0, 1, 0), TMMParticles.POISON, 30, 0.5, 0.05);
                SceneEventManager.resetDwell(serverLevel, player, CHANNEL);
                poison.setPoisonTicks(POISON_TICKS, null);
            } else if (dwell % 20 == 0) {
                SceneParticles.burst(serverLevel, player.position().add(0, 1, 0), TMMParticles.POISON, 4, 0.3, 0.02);
            }
        }
    }
}
