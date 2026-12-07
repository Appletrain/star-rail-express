// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.block_entity.scene;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.agmas.noellesroles.content.block.scene.RollingLogTriggerPlateBlock;
import org.agmas.noellesroles.init.ModSceneBlocks;
import org.agmas.noellesroles.scene.SceneEventManager;
import java.util.List;
public class RollingLogTriggerPlateEntity extends BlockEntity {
    public static final int STEP_COOLDOWN = 40;
    public static final int SABOTAGE_INTERVAL = 100;
    private long lastTrigger = 0L;
    public RollingLogTriggerPlateEntity(BlockPos pos, BlockState state) {
        super(ModSceneBlocks.ROLLING_LOG_TRIGGER_ENTITY, pos, state);
    }
    public boolean tryTrigger(ServerLevel level) {
        long now = level.getGameTime();
        if (now - lastTrigger < STEP_COOLDOWN) { return false; }
        lastTrigger = now;
        return true;
    }
    public static void serverTick(Level level, BlockPos pos, BlockState state, RollingLogTriggerPlateEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) { return; }
        long now = serverLevel.getGameTime();
        if (now - be.lastTrigger >= STEP_COOLDOWN && now % 10 == 0) {
            List<Player> playersOnPlate = serverLevel.getEntitiesOfClass(Player.class,
                    new AABB(pos).expandTowards(0, 1, 0).inflate(0.2), p -> p.isAlive() && !p.isSpectator());
            if (!playersOnPlate.isEmpty() && be.tryTrigger(serverLevel)) {
                RollingLogTriggerPlateBlock.spawnLog(serverLevel, pos, state.getValue(RollingLogTriggerPlateBlock.FACING));
            }
        }
        if (SceneEventManager.isSabotageActive(serverLevel) && now % SABOTAGE_INTERVAL == 0) {
            RollingLogTriggerPlateBlock.spawnLog(serverLevel, pos, state.getValue(RollingLogTriggerPlateBlock.FACING));
        }
    }
}
