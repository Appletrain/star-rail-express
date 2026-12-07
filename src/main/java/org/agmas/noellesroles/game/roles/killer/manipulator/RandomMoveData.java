// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.manipulator;
import net.minecraft.world.phys.Vec3;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
public class RandomMoveData {
    public static final int MIN_MOVE_TICKS = 40;
    public static final int MAX_MOVE_TICKS = 120;
    public static final float MOVE_SPEED = 0.1f;
    public static final float TURN_CHANCE = 0.02f;
    public static final Map<UUID, RandomMoveData> randomMoveData = new ConcurrentHashMap<>();
    public static final Random random = new Random();
    public int moveTicksRemaining;
    public Vec3 moveDirection;
    public int currentMoveDuration;
    public RandomMoveData() { startNewMove(); }
    public void startNewMove() {
        currentMoveDuration = MIN_MOVE_TICKS + random.nextInt(MAX_MOVE_TICKS - MIN_MOVE_TICKS);
        moveTicksRemaining = currentMoveDuration;
        float angle = random.nextFloat() * (float) Math.PI * 2;
        moveDirection = new Vec3(Math.sin(angle) * MOVE_SPEED, 0, Math.cos(angle) * MOVE_SPEED);
    }
    public void tick() {
        moveTicksRemaining--;
        if (moveTicksRemaining <= 0) { startNewMove(); }
    }
    public boolean shouldTurn() { return random.nextFloat() < TURN_CHANCE; }
}
