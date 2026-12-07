// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.block_entity;
import com.mojang.math.Transformation;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.TMMSounds;
import io.wifi.starrailexpress.util.Scheduler;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.init.ModBlocks;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.minigame.DevilRouletteGame;
import org.jetbrains.annotations.NotNull;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import java.util.*;
public class DevilRouletteTableEntity extends BlockEntity {
    public static class TableTextDisplay extends Display.TextDisplay {
        public TableTextDisplay(EntityType<?> entityType, Level level) { super(entityType, level); }
    }
    public static class TableItemDisplay extends Display.ItemDisplay {
        public TableItemDisplay(EntityType<?> entityType, Level level) { super(entityType, level); }
    }
    public DevilRouletteTableEntity(BlockPos blockPos, BlockState blockState) {
        super(ModBlocks.DEVIL_ROULETTE_TABLE_ENTITY, blockPos, blockState);
        Direction facing = blockState.getValue(BlockStateProperties.HORIZONTAL_FACING);
        CENTER_POS = new Vec3(worldPosition.getX() + 0.5, worldPosition.getY() + 0.3, worldPosition.getZ() + 0.5);
        BlockPos centerSidePos = worldPosition.relative(facing.getClockWise());
        TIME_POS = new Vec3(centerSidePos.getX() + 0.5, centerSidePos.getY() + 0.2, centerSidePos.getZ() + 0.5);
        init();
        gameMode = DevilRouletteGame.GameMode.Lobby;
        winnerText = null;
        BlockPos posOffset = new BlockPos(0, -1, 0);
        for (int i = 2; i >= -2; i -= 4) {
            for (int j = -1; j < 1; ++j) {
                seatArea.add(worldPosition.offset(posOffset).relative(facing, i).relative(facing.getClockWise()));
                seatArea.add(worldPosition.offset(posOffset).relative(facing, i));
                seatArea.add(worldPosition.offset(posOffset).relative(facing, i).relative(facing.getCounterClockWise()));
            }
        }
        for (int i = 1; i >= -1; i -= 2) {
            for (int j = -1; j < 1; ++j) {
                playerOperateArea.add(worldPosition.relative(facing, i).relative(facing.getClockWise(), i));
                playerOperateArea.add(worldPosition.relative(facing, i));
                playerOperateArea.add(worldPosition.relative(facing, i).relative(facing.getCounterClockWise(), i));
            }
        }
    }
    public void init() {
        game = null;
        frontPlayerUUID = null;
        backPlayerUUID = null;
        gunStack = ItemStack.EMPTY;
        frontPlayerName = Component.empty();
        backPlayerName = Component.empty();
        shootSelfComponent = Component.translatable("noellesroles.game.devil_roulette.operate.shoot_self");
        shootOppositeComponent = Component.translatable("noellesroles.game.devil_roulette.operate.shoot_opposite");
        bulletComponent = Component.empty();
        isCollectFloatingText = true;
        curGunRotationY = 0;
        curAFKTick = 0;
        curAFKCount = 1;
        for (var floatingText : floatingTexts.values())
            floatingText.discard();
        floatingTexts.clear();
        for (var itemDisplay : itemDisplays.values())
            itemDisplay.discard();
        itemDisplays.clear();
        for (var display : tempSubDisplays) { display.discard(); }
        tempSubDisplays.clear();
        itemDisplays.clear();
    }
    public void reset() { init(); }
    @Override public void setRemoved() {
        super.setRemoved();
        reset();
        if (winnerText != null) { winnerText.discard(); }
    }
    public void serverTick(Level level, BlockPos pos, BlockState state) {
        if (frontPlayerUUID == null && backPlayerUUID == null) { return; }
        if (curLeftTickGap == LEFT_TICK_LONG_GAP ||
                (curLeftTickGap % LEFT_TICK_GAP == 0 && AFK_TICK - curAFKTick <= LEFT_TICK_LONG_GAP)) {
            addFloatingText(TIME_POS, Component.literal((AFK_TICK - curAFKTick) / 20 + " Second"), 20, MIDDLE_SCALE);
            if (curLeftTickGap >= LEFT_TICK_LONG_GAP)
                curLeftTickGap = 0;
        }
        ++curLeftTickGap;
        if (curAFKTick++ >= AFK_TICK) {
            if (isGameActive()) {
                processFireResult(game.fire(DevilRouletteGame.Target.self));
                curAFKTick = AFK_TICK - Math.max(20, AFK_TICK / Math.max(2, ++curAFKCount));
                if (gameMode == DevilRouletteGame.GameMode.Roulette && level != null) {
                    if (frontPlayerUUID != null && GameUtils.isPlayerEliminated(level.getPlayerByUUID(frontPlayerUUID))) {
                        processFireResult(game.forceGameOverByKillPlayer(backPlayerUUID));
                    } else if (backPlayerUUID != null && GameUtils.isPlayerEliminated(level.getPlayerByUUID(backPlayerUUID))) {
                        processFireResult(game.forceGameOverByKillPlayer(frontPlayerUUID));
                    }
                }
                tempSubDisplays.removeIf(display -> display == null || display.isRemoved());
            } else {
                removeFrontPlayer();
                removeBackPlayer();
                reset();
                curAFKTick = 0;
            }
        }
    }
    protected TableTextDisplay addFloatingTextInBlockPosCenter(BlockPos pos, Component text, int duration) {
        return addFloatingText(new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5), text, duration);
    }
    protected TableTextDisplay addFloatingText(Vec3 pos, Component text, int duration, Vec3 scale) {
        TableTextDisplay displayText = null;
        if (level != null) {
            if (floatingTexts.containsKey(text)) {
                displayText = floatingTexts.get(text);
            } else {
                displayText = new TableTextDisplay(EntityType.TEXT_DISPLAY, level);
                if (duration > 0) {
                    Scheduler.schedule(displayText::discard, duration);
                    if (isCollectFloatingText)
                        tempSubDisplays.add(displayText);
                } else if (isCollectFloatingText) { floatingTexts.put(text, displayText); }
                level.addFreshEntity(displayText);
            }
            displayText.setText(text);
            displayText.setPos(pos.x, pos.y, pos.z);
            Matrix4f matrix = new Matrix4f().scale((float) scale.x, (float) scale.y, (float) scale.z);
            displayText.setTransformation(new Transformation(matrix));
            displayText.setBillboardConstraints(Display.BillboardConstraints.CENTER);
        }
        return displayText;
    }
    protected TableTextDisplay addFloatingText(Vec3 pos, Component text, int duration) {
        return addFloatingText(pos, text, duration, NORMAL_SCALE);
    }
    protected void removeFloatingText(Component text) {
        if (floatingTexts.containsKey(text)) {
            floatingTexts.get(text).discard();
            floatingTexts.remove(text);
        }
    }
    protected TableTextDisplay replaceFloatingText(Component oldText, Component newText, int duration, Vec3 scale) {
        if (!floatingTexts.containsKey(oldText))
            return addFloatingText(CENTER_POS, newText, duration);
        var oldTextPos = floatingTexts.get(oldText).position();
        removeFloatingText(oldText);
        return addFloatingText(oldTextPos, newText, duration, scale);
    }
    public void clientTick() {
        if (game == null) { return; }
    }
    public void startGame() {
        if (winnerText != null) { winnerText.discard(); }
        RandomSource random = RandomSource.create();
        if (level != null)
            random = level.getRandom();
        game = new DevilRouletteGame(frontPlayerUUID, backPlayerUUID, random, level);
        if (gameMode != null)
            game.setGameMode(gameMode);
        game.init();
        if (!game.start()) { reset(); }
        removeFloatingText(Component.translatable("noellesroles.game.devil_roulette.wait_start"));
        updatePlayerHealthDisplay();
        if (level != null) {
            int operatorIdxOffset = 0;
            if (!game.canOperate(frontPlayerUUID)) { operatorIdxOffset = playerOperateArea.size() / 2; }
            offsetOperateText(operatorIdxOffset);
            TableItemDisplay gun = new TableItemDisplay(EntityType.ITEM_DISPLAY, level);
            gunStack = new ItemStack(TMMItems.REVOLVER);
            gun.setItemStack(gunStack);
            itemDisplays.put(gunStack, gun);
            gun.setPos(worldPosition.getX() + 0.5, worldPosition.getY() + 1.5, worldPosition.getZ() + 0.5);
            Direction facing = getFacing();
            curGunRotationY = switch (facing) {
                case NORTH -> 90f;
                case SOUTH -> -90f;
                case WEST -> 180f;
                default -> 0f;
            };
            float additionalYaw = 0;
            if (operatorIdxOffset != 0)
                additionalYaw = 180;
            updateGunRotation(additionalYaw);
            level.addFreshEntity(gun);
            level.playSound(null, worldPosition, TMMSounds.ITEM_DERRINGER_RELOAD, SoundSource.BLOCKS, 0.15625f, 1f);
            showBulletText();
        }
    }
    public void assignMatch(Player player1, Player player2) {
        reset();
        if (player1 == null || player2 == null)
            return;
        if (!player1.isAlive() || !player2.isAlive())
            return;
        addPlayer(player1, true);
        addPlayer(player2, false);
        startGame();
    }
    public ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (level.isClientSide)
            return ItemInteractionResult.SUCCESS;
        DevilRouletteGame.FireResult fireResult = null;
        int idxOffset = 0;
        if (!java.util.Objects.equals(player.getUUID(), frontPlayerUUID)) { idxOffset = playerOperateArea.size() / 2; }
        for (int i = 0; i < playerOperateArea.size() / 2 && i + idxOffset < playerOperateArea.size(); ++i) {
            if (playerOperateArea.get(i + idxOffset).equals(pos)) {
                switch (i) {
                    case 0 -> {
                        fireResult = game.fire(DevilRouletteGame.Target.self);
                        break;
                    }
                    case 1 -> {
                        boolean isNeedRemove = true;
                        Item item = stack.getItem();
                        if (item == ModItems.MAGNIFYING_GLASS) {
                            player.displayClientMessage(Component.translatable(
                                            game.getCurBullet() ? "noellesroles.game.devil_roulette.tip.is_real_bullet"
                                                    : "noellesroles.game.devil_roulette.tip.is_empty_bullet")
                                            .withStyle(game.getCurBullet() ? ChatFormatting.RED : ChatFormatting.AQUA), true);
                        } else if (item == ModItems.CHEWING) {
                            game.getCurrentPlayerData().addHealth(1);
                            updatePlayerHealthDisplay();
                        } else if (item == ModItems.CLIP) {
                            game.reloadBullet();
                            game.sendItemToPlayer(player);
                            afterReload();
                        } else if (item == ModItems.STEEL_BALL) {
                            game.addDamage(1);
                            showStrongBullet();
                        } else if (item == ModItems.REVERSING_CARD) {
                            game.reverseCurBullet();
                            player.displayClientMessage(Component.translatable(
                                            "noellesroles.game.devil_roulette.tip.reverse_bullet")
                                            .withStyle(ChatFormatting.AQUA), true);
                        } else if (item == ModItems.TELEPHONE) {
                            int idx = game.getRandomTrueBulletIdx();
                            player.displayClientMessage(Component.translatable(
                                            idx == -1 ? "noellesroles.game.devil_roulette.tip.no_real_bullet"
                                                    : "noellesroles.game.devil_roulette.tip.random_real_bullet", idx + 1)
                                            .withStyle(idx == -1 ? ChatFormatting.AQUA : ChatFormatting.RED), true);
                        } else
                            isNeedRemove = false;
                        if (isNeedRemove)
                            stack.shrink(1);
                        break;
                    }
                    case 2 -> {
                        fireResult = game.fire(DevilRouletteGame.Target.opposite);
                        break;
                    }
                }
                break;
            }
        }
        processFireResult(fireResult);
        resetTick();
        return ItemInteractionResult.SUCCESS;
    }
    protected void processFireResult(DevilRouletteGame.FireResult fireResult) {
        if (fireResult == null || level == null)
            return;
        int idxOffset = 0;
        if (fireResult.operatorUUID != frontPlayerUUID) { idxOffset = playerOperateArea.size() / 2; }
        updatePlayerHealthDisplay();
        if (fireResult.isTrueBullet) {
            level.playSound(null, worldPosition, TMMSounds.ITEM_REVOLVER_SHOOT, SoundSource.BLOCKS, 0.15625f, 1f);
        } else { level.playSound(null, worldPosition, TMMSounds.ITEM_REVOLVER_CLICK, SoundSource.BLOCKS, 0.15625f, 1f); }
        if (fireResult.isReload) { afterReload(); }
        if (fireResult.isSwitch) {
            idxOffset = (idxOffset + playerOperateArea.size() / 2) % playerOperateArea.size();
            if (floatingTexts.get(shootSelfComponent) != null && floatingTexts.get(shootOppositeComponent) != null) {
                offsetOperateText(idxOffset);
            }
            updateGunRotation(180);
        }
        if (!fireResult.isTargetAlive || game.isGameEnd()) {
            Player winner = null;
            winner = level.getPlayerByUUID(game.getWinner().getPlayerUUID());
            switch (gameMode) {
                case Roulette -> {
                    if (GameUtils.isGameStarted) {
                        if (level.getPlayerByUUID(frontPlayerUUID) != null && level.getPlayerByUUID(frontPlayerUUID) != winner) {
                            GameUtils.killPlayer(level.getPlayerByUUID(frontPlayerUUID), false,
                                    winner, SRE.id("gun_shot"), false);
                        }
                        if (level.getPlayerByUUID(backPlayerUUID) != null && level.getPlayerByUUID(backPlayerUUID) != winner) {
                            GameUtils.killPlayer(level.getPlayerByUUID(backPlayerUUID), false, winner, SRE.id("gun_shot"), false);
                        }
                    }
                    if (winner != null) {
                        SREPlayerShopComponent.KEY.get(winner).addToBalance(100);
                    }
                }
                default -> {
                    if (frontPlayerUUID != null) {
                        Player p1 = level.getPlayerByUUID(frontPlayerUUID);
                        if (p1 != null) DevilRouletteGame.clearRouletteItems(p1);
                    }
                    if (backPlayerUUID != null) {
                        Player p2 = level.getPlayerByUUID(backPlayerUUID);
                        if (p2 != null) DevilRouletteGame.clearRouletteItems(p2);
                    }
                }
            }
            if (winner != null) {
                isCollectFloatingText = false;
                winnerText = addFloatingText(CENTER_POS.add(0, 0.9, 0),
                        Component.translatable("noellesroles.game.devil_roulette.winner", winner.getName()).withStyle(ChatFormatting.GOLD),
                        100, NORMAL_SCALE);
                isCollectFloatingText = true;
                level.playSound(null, worldPosition, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 0.5f, 1f);
            }
            reset();
        }
    }
    protected void afterReload() {
        if (level != null) {
            level.playSound(null, worldPosition, TMMSounds.ITEM_DERRINGER_RELOAD, SoundSource.BLOCKS, 0.15625f, 1f);
        }
        showBulletText();
    }
    protected void showStrongBullet() {
        addFloatingText(CENTER_POS.add(0, 0.85, 0),
                Component.translatable("noellesroles.game.devil_roulette.strong_bullet").withStyle(ChatFormatting.RED), 40, MIDDLE_SCALE);
    }
    protected void showBulletText() {
        if (game == null) return;
        int total = game.getBulletList().size();
        int real = game.getTrueBulletNumber();
        bulletComponent = Component.translatable("noellesroles.game.devil_roulette.bullets", real, total - real);
        addFloatingText(CENTER_POS.add(0, 0.65, 0), bulletComponent, 80, MIDDLE_SCALE);
    }
    protected void offsetOperateText(int idxOffset) {
        if (playerOperateArea.size() < 6) return;
        removeFloatingText(shootSelfComponent);
        removeFloatingText(shootOppositeComponent);
        addFloatingTextInBlockPosCenter(playerOperateArea.get(idxOffset), shootSelfComponent, -1);
        addFloatingTextInBlockPosCenter(playerOperateArea.get(idxOffset + 2), shootOppositeComponent, -1);
    }
    protected void updateGunRotation(float additionalYaw) {
        TableItemDisplay gun = itemDisplays.get(gunStack);
        if (gun == null) return;
        curGunRotationY = (curGunRotationY + additionalYaw) % 360f;
        Quaternionf rot = new Quaternionf().rotateY((float) Math.toRadians(curGunRotationY)).rotateX((float) Math.toRadians(90f));
        gun.setTransformation(new Transformation(null, rot, new org.joml.Vector3f(0.6f, 0.6f, 0.6f), null));
    }
    protected void updatePlayerHealthDisplay() {
        if (game == null) return;
        BlockState state = getBlockState();
        Direction facing = state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                ? state.getValue(BlockStateProperties.HORIZONTAL_FACING) : Direction.NORTH;
        if (frontPlayerUUID != null) {
            BlockPos frontPos = worldPosition.relative(facing);
            Component nextFront = Component.literal(frontPlayerName.getString() + " ❤" + game.getHealth(frontPlayerUUID));
            frontPlayerName = replaceFloatingText(frontPlayerName, nextFront, -1, MIDDLE_SCALE) != null ? nextFront : frontPlayerName;
            if (floatingTexts.get(frontPlayerName) != null) {
                floatingTexts.get(frontPlayerName).setPos(frontPos.getX() + 0.5, frontPos.getY() + 0.2, frontPos.getZ() + 0.5);
            }
        }
        if (backPlayerUUID != null) {
            BlockPos backPos = worldPosition.relative(facing.getOpposite());
            Component nextBack = Component.literal(backPlayerName.getString() + " ❤" + game.getHealth(backPlayerUUID));
            backPlayerName = replaceFloatingText(backPlayerName, nextBack, -1, MIDDLE_SCALE) != null ? nextBack : backPlayerName;
            if (floatingTexts.get(backPlayerName) != null) {
                floatingTexts.get(backPlayerName).setPos(backPos.getX() + 0.5, backPos.getY() + 0.2, backPos.getZ() + 0.5);
            }
        }
    }
    public boolean checkCanStartGame() { return frontPlayerUUID != null && backPlayerUUID != null; }
    public boolean checkPlayerInRightSeat(Player player, boolean isFront) {
        return isFront ? Objects.equals(player.getUUID(), frontPlayerUUID) : Objects.equals(player.getUUID(), backPlayerUUID);
    }
    public boolean canPlayerOperate(Player player) { return game != null && game.canOperate(player.getUUID()); }
    public boolean addPlayer(Player player, boolean isFront) {
        BlockState state = getBlockState();
        if (isFront) {
            if (frontPlayerUUID != null || Objects.equals(backPlayerUUID, player.getUUID())) { return false; }
            frontPlayerUUID = player.getUUID();
            BlockPos frontPos = worldPosition.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING));
            frontPlayerName = player.getName();
            addFloatingText(new Vec3(frontPos.getX() + 0.5, frontPos.getY() + 0.2, frontPos.getZ() + 0.5),
                    frontPlayerName, -1, MIDDLE_SCALE);
        } else {
            if (backPlayerUUID != null || Objects.equals(frontPlayerUUID, player.getUUID())) { return false; }
            backPlayerUUID = player.getUUID();
            BlockPos backPos = worldPosition.relative(state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite());
            backPlayerName = player.getName();
            addFloatingText(new Vec3(backPos.getX() + 0.5, backPos.getY() + 0.2, backPos.getZ() + 0.5),
                    backPlayerName, -1, MIDDLE_SCALE);
        }
        if (checkCanStartGame()) {
            addFloatingText(CENTER_POS.add(0, 0.5, 0), Component.translatable("noellesroles.game.devil_roulette.wait_start"), -1, MIDDLE_SCALE);
        }
        return true;
    }
    protected void removeFrontPlayer() {
        if (frontPlayerName != null) { removeFloatingText(frontPlayerName); }
        frontPlayerUUID = null;
        frontPlayerName = Component.empty();
    }
    protected void removeBackPlayer() {
        if (backPlayerName != null) { removeFloatingText(backPlayerName); }
        backPlayerUUID = null;
        backPlayerName = Component.empty();
    }
    public boolean removePlayerIfSame(Player player, boolean isFront) {
        if (isFront) {
            if (frontPlayerUUID != null && frontPlayerUUID.equals(player.getUUID())) {
                removeFrontPlayer();
                return true;
            }
        } else {
            if (backPlayerUUID != null && backPlayerUUID.equals(player.getUUID())) {
                removeBackPlayer();
                return true;
            }
        }
        return false;
    }
    public void removeIfTextNull() { floatingTexts.values().removeIf(display -> display == null || !display.isAlive()); }
    public void convenePlayers() {
        if (level != null && frontPlayerUUID != null && backPlayerUUID != null) {
            Player player1 = level.getPlayerByUUID(frontPlayerUUID);
            Player player2 = level.getPlayerByUUID(backPlayerUUID);
            if (player1 != null)
                player1.teleportTo(CENTER_POS.x, CENTER_POS.y, CENTER_POS.z);
            if (player2 != null)
                player2.teleportTo(CENTER_POS.x, CENTER_POS.y, CENTER_POS.z);
        }
    }
    public int getTrueBulletNumber() {
        if (game != null) { return game.getTrueBulletNumber(); }
        return 0;
    }
    public boolean isGameActive() { return game != null && !game.isGameEnd(); }
    public boolean isSeatAvailable(BlockPos pos) { return seatArea.contains(pos); }
    public boolean isFrontSeat(BlockPos pos) { return seatArea.contains(pos) && seatArea.indexOf(pos) < seatArea.size() / 2; }
    public void resetTick() {
        curAFKTick = 0;
        curAFKCount = 1;
        curLeftTickGap = 0;
    }
    public void setGameMode(DevilRouletteGame.GameMode gameMode) { this.gameMode = gameMode; }
    public DevilRouletteGame.GameMode getGameMode() { return gameMode; }
    public Direction getFacing() {
        if (this.level == null)
            return Direction.NORTH;
        BlockState state = this.getBlockState();
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return state.getValue(BlockStateProperties.HORIZONTAL_FACING);
        }
        if (state.hasProperty(BlockStateProperties.FACING)) { return state.getValue(BlockStateProperties.FACING); }
        return Direction.NORTH;
    }
    public List<BlockPos> getSeatArea() { return seatArea; }
    public static final Vec3 MIDDLE_SCALE = new Vec3(0.5, 0.5, 0.5);
    public static final Vec3 NORMAL_SCALE = new Vec3(1, 1, 1);
    public static final int AFK_TICK = 20 * 30;
    public static final int LEFT_TICK_LONG_GAP = 100;
    public static final int LEFT_TICK_GAP = 20;
    public final Vec3 CENTER_POS;
    public final Vec3 TIME_POS;
    protected final Map<Component, TableTextDisplay> floatingTexts = new HashMap<>();
    protected final Map<ItemStack, TableItemDisplay> itemDisplays = new HashMap<>();
    protected final List<BlockPos> seatArea = new ArrayList<>();
    protected final List<BlockPos> playerOperateArea = new ArrayList<>();
    protected final List<Display> tempSubDisplays = new ArrayList<>();
    protected DevilRouletteGame game;
    protected DevilRouletteGame.GameMode gameMode;
    protected Component frontPlayerName;
    protected Component backPlayerName;
    protected Component shootSelfComponent;
    protected Component shootOppositeComponent;
    protected Component bulletComponent;
    protected TableTextDisplay winnerText;
    protected UUID frontPlayerUUID;
    protected UUID backPlayerUUID;
    protected ItemStack gunStack;
    protected boolean isCollectFloatingText;
    protected float curGunRotationY;
    protected int curLeftTickGap;
    protected int curAFKTick;
    protected int curAFKCount;
}
