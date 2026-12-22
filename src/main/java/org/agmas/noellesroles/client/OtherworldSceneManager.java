// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;
@Environment(EnvType.CLIENT)
public class OtherworldSceneManager {
    public static final OtherworldSceneManager INSTANCE = new OtherworldSceneManager();
    private final Map<BlockPos, BlockState> originalBlocks = new LinkedHashMap<>();
    private int currentRadius = 0;
    private static final int MAX_RADIUS = 80;
    private static final int EXPAND_PER_TICK = 4;
    private static final int START_REPLACE_BUDGET = 96;
    private static final int NORMAL_REPLACE_BUDGET = 220;
    private static final int EXPAND_INTERVAL = 2;
    private static final float REPLACE_CHANCE = 0.75f;
    private static final int PULSE_INTERVAL = 30;
    private boolean active = false;
    private int tickCounter = 0;
    private int pulseTimer = 0;
    private int ringOffset = 0;
    private BlockPos lastPlayerPos = null;
    private boolean restoring = false;
    private final List<Map.Entry<BlockPos, BlockState>> restoreQueue = new ArrayList<>();
    private int restoreIndex = 0;
    private final Random random = new Random();
    private static final BlockState[] OTHERWORLD_BLOCKS = {
        Blocks.SOUL_SOIL.defaultBlockState(), Blocks.BLACKSTONE.defaultBlockState(), Blocks.GILDED_BLACKSTONE.defaultBlockState(),
        Blocks.DEEPSLATE.defaultBlockState(), Blocks.CRYING_OBSIDIAN.defaultBlockState(), Blocks.SCULK.defaultBlockState(),
        Blocks.BASALT.defaultBlockState(), Blocks.POLISHED_BLACKSTONE.defaultBlockState(),
        Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState(), Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState(),
        Blocks.DEEPSLATE_BRICKS.defaultBlockState(), Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState(),
        Blocks.NETHER_BRICKS.defaultBlockState(), Blocks.RED_NETHER_BRICKS.defaultBlockState(), Blocks.TUFF.defaultBlockState(),
    };
    private static final BlockState[] RARE_OTHERWORLD_BLOCKS = {
        Blocks.SCULK_CATALYST.defaultBlockState(), Blocks.SHROOMLIGHT.defaultBlockState(),
        Blocks.JACK_O_LANTERN.defaultBlockState(), Blocks.REDSTONE_BLOCK.defaultBlockState(),
        Blocks.MAGMA_BLOCK.defaultBlockState(),
    };
    public void activate() {
        if (active) return;
        active = true;
        restoring = false;
        currentRadius = 0;
        ringOffset = 0;
        tickCounter = 0;
        pulseTimer = 0;
        restoreQueue.clear();
        restoreIndex = 0;
    }
    public void deactivate() {
        if (!active) return;
        active = false;
        startRestoration();
    }
    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (active) {
            tickActive(mc);
        } else if (restoring) { tickRestore(mc); }
    }
    private void tickActive(Minecraft mc) {
        tickCounter++;
        pulseTimer++;
        BlockPos playerPos = mc.player.blockPosition();
        lastPlayerPos = playerPos;
        int expandStep = EXPAND_PER_TICK;
        int replaceBudget = tickCounter <= 40 ? START_REPLACE_BUDGET : NORMAL_REPLACE_BUDGET;
        if (tickCounter % EXPAND_INTERVAL == 0 && currentRadius < MAX_RADIUS) {
            int fromRadius = Math.max(0, currentRadius - ringOffset);
            int toRadius = Math.min(MAX_RADIUS, currentRadius + expandStep - ringOffset);
            expandToRadius(mc.level, playerPos, fromRadius, toRadius, replaceBudget);
            currentRadius += expandStep;
            if (tickCounter > 20) { ringOffset = Math.min(24, ringOffset + 1); }
        }
        if (pulseTimer >= PULSE_INTERVAL) {
            pulseTimer = 0;
            pulseExistingBlocks(mc.level);
        }
    }
    private void expandToRadius(ClientLevel level, BlockPos center, int fromRadius, int toRadius, int replaceBudget) {
        if (replaceBudget <= 0) return;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int replaced = 0;
        for (int r = fromRadius; r < toRadius; r++) {
            for (int x = -r; x <= r; x++) {
                for (int y = -3; y <= 10; y++) {
                    // Interior X columns have just two points on the perimeter.
                    int step = Math.abs(x) == r ? 1 : 2 * r;
                    for (int z = -r; z <= r; z += step) {
                        if (replaced >= replaceBudget) return;
                        BlockPos pos = cursor.setWithOffset(center, x, y, z);
                        if (originalBlocks.containsKey(pos)) continue;
                        BlockState state = level.getBlockState(pos);
                        if (state.isAir()) continue;
                        if (!state.getFluidState().isEmpty()) continue;
                        if (!state.isSolidRender(level, pos)) continue;
                        if (random.nextFloat() >= REPLACE_CHANCE) continue;
                        pos = pos.immutable();
                        originalBlocks.put(pos, state);
                        BlockState replacement;
                        if (random.nextFloat() < 0.12f) {
                            replacement = RARE_OTHERWORLD_BLOCKS[random.nextInt(RARE_OTHERWORLD_BLOCKS.length)];
                        } else { replacement = OTHERWORLD_BLOCKS[random.nextInt(OTHERWORLD_BLOCKS.length)]; }
                        level.setBlock(pos, replacement, 3);
                        replaced++;
                        if (random.nextFloat() < 0.3f) {
                            double px = pos.getX() + 0.5;
                            double py = pos.getY() + 0.5;
                            double pz = pos.getZ() + 0.5;
                            level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, px, py, pz, 0, 0.05, 0);
                            if (random.nextFloat() < 0.2f) {
                                level.addParticle(ParticleTypes.SCULK_CHARGE_POP, px, py + 0.3, pz, 0, 0.02, 0);
                            }
                        }
                    }
                }
            }
        }
    }
    private void pulseExistingBlocks(ClientLevel level) {
        List<BlockPos> positions = new ArrayList<>(originalBlocks.keySet());
        int pulseCount = Math.min(positions.size() / 3, 80);
        for (int i = 0; i < pulseCount; i++) {
            BlockPos pos = positions.get(random.nextInt(positions.size()));
            if (!level.isLoaded(pos)) continue;
            BlockState replacement;
            if (random.nextFloat() < 0.08f) {
                replacement = RARE_OTHERWORLD_BLOCKS[random.nextInt(RARE_OTHERWORLD_BLOCKS.length)];
            } else { replacement = OTHERWORLD_BLOCKS[random.nextInt(OTHERWORLD_BLOCKS.length)]; }
            level.setBlock(pos, replacement, 3);
            if (random.nextFloat() < 0.15f) {
                double px = pos.getX() + 0.5;
                double py = pos.getY() + 1.0;
                double pz = pos.getZ() + 0.5;
                level.addParticle(ParticleTypes.SOUL, px, py, pz,
                        (random.nextDouble() - 0.5) * 0.1, 0.05, (random.nextDouble() - 0.5) * 0.1);
            }
        }
    }
    private void startRestoration() {
        restoring = true;
        restoreQueue.clear();
        restoreQueue.addAll(originalBlocks.entrySet());
        if (lastPlayerPos != null) {
            BlockPos center = lastPlayerPos;
            restoreQueue.sort((a, b) -> {
                double distA = a.getKey().distSqr(center);
                double distB = b.getKey().distSqr(center);
                return Double.compare(distB, distA);
            });
        }
        restoreIndex = 0;
    }
    private void tickRestore(Minecraft mc) {
        if (restoreIndex >= restoreQueue.size()) {
            restoring = false;
            originalBlocks.clear();
            restoreQueue.clear();
            currentRadius = 0;
            return;
        }
        ClientLevel level = mc.level;
        if (level == null) {
            restoring = false;
            originalBlocks.clear();
            return;
        }
        int batchSize = Math.min(30, restoreQueue.size() - restoreIndex);
        for (int i = 0; i < batchSize; i++) {
            var entry = restoreQueue.get(restoreIndex + i);
            BlockPos pos = entry.getKey();
            BlockState original = entry.getValue();
            if (level.isLoaded(pos)) {
                level.setBlock(pos, original, 3);
                if (random.nextFloat() < 0.15f) {
                    double px = pos.getX() + 0.5;
                    double py = pos.getY() + 0.5;
                    double pz = pos.getZ() + 0.5;
                    level.addParticle(ParticleTypes.END_ROD, px, py, pz, 0, 0.05, 0);
                }
            }
        }
        restoreIndex += batchSize;
    }
    public void forceRestore() {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.level != null) {
            for (var entry : originalBlocks.entrySet()) {
                if (mc.level.isLoaded(entry.getKey())) { mc.level.setBlock(entry.getKey(), entry.getValue(), 3); }
            }
        }
        originalBlocks.clear();
        restoreQueue.clear();
        restoring = false;
        active = false;
        currentRadius = 0;
        restoreIndex = 0;
        tickCounter = 0;
        pulseTimer = 0;
        ringOffset = 0;
        lastPlayerPos = null;
    }
    public void reset() { forceRestore(); }
    public boolean isActive() { return active; }
    public boolean isRestoring() { return restoring; }
}
