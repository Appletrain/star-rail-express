// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.minigame;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.agmas.noellesroles.init.ModItems;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
public class DevilRouletteGame {
    public static final List<Item> ROULETTE_ITEMS = List.of(ModItems.MAGNIFYING_GLASS, ModItems.CHEWING, ModItems.CLIP,
            ModItems.STEEL_BALL, ModItems.REVERSING_CARD, ModItems.TELEPHONE
    );
    public static final List<Supplier<ItemStack>> rouletteItems = new ArrayList<>();
    public static final GamePlayerData NONE_PLAYER = new GamePlayerData(UUID.randomUUID());
    public static final int START_ITEM_NUMBER = 3;
    public static final int MAX_HEALTH = 5;
    public static final int RELOAD_ITEM_NUMBER = 1;
    public static final int GUN_BULLET_SLOT_NUMBER = 6;
    static {
        rouletteItems.add(ModItems.MAGNIFYING_GLASS::getDefaultInstance);
        rouletteItems.add(ModItems.CHEWING::getDefaultInstance);
        rouletteItems.add(ModItems.CLIP::getDefaultInstance);
        rouletteItems.add(ModItems.STEEL_BALL::getDefaultInstance);
        rouletteItems.add(ModItems.REVERSING_CARD::getDefaultInstance);
        rouletteItems.add(ModItems.TELEPHONE::getDefaultInstance);
    }
    public enum GameMode {
        Lobby, Roulette,
    }
    public enum Target {
        self, opposite,
    }
    public static class FireResult {
        public boolean isTrueBullet = false;
        public boolean isReload = false;
        public boolean isTargetAlive = true;
        public boolean isSwitch = false;
        public UUID operatorUUID = NONE_PLAYER.playerUUID;
    }
    public static class GamePlayerData {
        GamePlayerData(UUID playerUUID) { this.playerUUID = playerUUID; }
        public int getHealth() { return health; }
        public UUID getPlayerUUID() { return playerUUID; }
        public void addHealth(int health) {
            this.health += health;
            if(this.health > MAX_HEALTH)
                this.health = MAX_HEALTH;
            else if (this.health < 0)
                this.health = 0;
        }
        protected UUID playerUUID;
        protected int health = MAX_HEALTH;
    }
    public DevilRouletteGame(UUID player1ID, UUID player2ID, RandomSource random, Level level) {
        playerDataList = new ArrayList<>();
        playerDataList.add(new GamePlayerData(player1ID));
        playerDataList.add(new GamePlayerData(player2ID));
        currentPlayerData = playerDataList.getFirst();
        this.random = random;
        this.level = level;
    }
    public void init() {
        damage = 1;
        curListIdx = 0;
        bulletList.clear();
    }
    public boolean start() {
        List<Player> players = new ArrayList<>();
        for (var playerData : playerDataList) {
            if (playerData.getPlayerUUID() == null || level.getPlayerByUUID(playerData.getPlayerUUID()) == null)
            {
                return false;
            }
            players.add(level.getPlayerByUUID(playerData.getPlayerUUID()));
        }
        if (playerDataList.isEmpty()) return false;
        currentPlayerData = playerDataList.get(random.nextInt(playerDataList.size()));
        switch (gameMode) {
            case Roulette -> { break; }
            default -> {
                for (var player : players) {
                    clearRouletteItems(player);
                    for (int i = 0; i < START_ITEM_NUMBER; ++i) {
                        if (!rouletteItems.isEmpty()) { player.addItem(getRandomItem()); }
                    }
                }
                break;
            }
        }
        reloadBullet();
        return true;
    }
    public static void clearRouletteItems(Player player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); ++i) {
            ItemStack stack = player.getInventory().getItem(i);
            if (ROULETTE_ITEMS.contains(stack.getItem())) { player.getInventory().setItem(i, ItemStack.EMPTY); }
        }
    }
    public void reloadBullet() {
        bulletList.clear();
        List<Boolean> newBulletList = new ArrayList<>();
        int maxBullets = (GUN_BULLET_SLOT_NUMBER * 2 + 2) / 3;
        trueBulletNumber = random.nextInt(1, Math.max(maxBullets + 1, 2));
        for (int i = 0; i < GUN_BULLET_SLOT_NUMBER; ++i) { newBulletList.add(i < trueBulletNumber); }
        Collections.shuffle(newBulletList);
        bulletList.addAll(newBulletList);
        curListIdx = 0;
    }
    public boolean sendItemsAfterRound() {
        List<Player> players = new ArrayList<>();
        for (var playerData : playerDataList) {
            if (level.getPlayerByUUID(playerData.getPlayerUUID()) == null)
            {
                return false;
            }
            players.add(level.getPlayerByUUID(playerData.getPlayerUUID()));
        }
        switch (gameMode) {
            case Roulette -> {
                for (var player : players) {
                    for (int i = 0; i < 1; ++i)
                        player.addItem(getRandomItem());
                }
                break;
            }
            default -> {
                for (var player : players) {
                    for (int i = 0; i < RELOAD_ITEM_NUMBER; ++i)
                        player.addItem(getRandomItem());
                }
                break;
            }
        }
        return true;
    }
    public void sendItemToPlayer(Player player) { player.addItem(getRandomItem()); }
    public FireResult fire(Target target) {
        FireResult result = new FireResult();
        result.operatorUUID = currentPlayerData.playerUUID;
        GamePlayerData targetPlayerData = playerDataList.get(indexOfResult(currentPlayerData.playerUUID, target));
        Boolean resultBullet = bulletList.get(curListIdx++);
        result.isTrueBullet = Boolean.TRUE.equals(resultBullet);
        if(Boolean.TRUE.equals(resultBullet)) {
            targetPlayerData.health -= damage;
            if (targetPlayerData.health <= 0) {
                result.isTargetAlive = false;
                isGameEnd = true;
                for (GamePlayerData playerData : playerDataList) {
                    if (playerData.health > 0)
                        winner = playerData;
                }
            }
        }
        if (curListIdx >= bulletList.size()) {
            reloadBullet();
            if (!sendItemsAfterRound()) {
                List<UUID> players = getAlivePlayers();
                if (players.size() > 1) {
                    removeUnAlivePlayers();
                    if (playerDataList.size() <= 1) {
                        winner = playerDataList.size() == 1 ? playerDataList.getFirst() : NONE_PLAYER;
                    } else if (!playerDataList.contains(targetPlayerData)) {
                        if (!playerDataList.contains(currentPlayerData)) {
                            currentPlayerData = playerDataList.get(random.nextInt(playerDataList.size()));
                        } else { targetPlayerData = currentPlayerData; }
                    }
                    sendItemsAfterRound();
                } else {
                    if (players.size() == 1) { winner = getPlayerData(players.getFirst()); }
                    else { winner = NONE_PLAYER; }
                    isGameEnd = true;
                }
            }
            result.isReload = true;
        }
        if (currentPlayerData != targetPlayerData) {
            currentPlayerData = targetPlayerData;
            result.isSwitch = true;
        }
        damage = 1;
        return result;
    }
    public FireResult forceGameOverByKillPlayer(UUID playerID) {
        FireResult result = new FireResult();
        result.isTrueBullet = true;
        result.isTargetAlive = false;
        result.operatorUUID = playerID;
        for (GamePlayerData playerData : playerDataList)
            if (playerData.getPlayerUUID() == playerID) {
                playerData.health = 0;
                winner = playerData;
            }
        isGameEnd = true;
        return result;
    }
    public int checkUnAlivePlayer() {
        for (int i = 0; i < playerDataList.size(); ++i) {
            if (level.getPlayerByUUID(playerDataList.get(i).playerUUID) == null)
                return i;
        }
        return -1;
    }
    public List<UUID> getAlivePlayers() {
        List<UUID> alivePlayer = new ArrayList<>();
        for (GamePlayerData gamePlayerData : playerDataList) {
            if (level.getPlayerByUUID(gamePlayerData.playerUUID) != null)
                alivePlayer.add(gamePlayerData.playerUUID);
        }
        return alivePlayer;
    }
    public void removeUnAlivePlayers() {
        playerDataList.removeIf(gamePlayerData -> level.getPlayerByUUID(gamePlayerData.playerUUID) == null);
    }
    public boolean canOperate(UUID playerID) { return playerID == currentPlayerData.playerUUID; }
    public int indexOfResult(UUID playerID, Target target) {
        if (playerDataList.getFirst().playerUUID ==  playerID) { return target == Target.self ? 0 : 1; }
        return target == Target.self ? 1 : 0;
    }
    public boolean isGameEnd() { return isGameEnd; }
    public int getHealth(UUID playerID) {
        for (GamePlayerData playerData : playerDataList)
            if (java.util.Objects.equals(playerData.playerUUID, playerID))
                return playerData.health;
        return 0;
    }
    public GamePlayerData getPlayerData(UUID playerID) {
        for (GamePlayerData playerData : playerDataList)
            if (java.util.Objects.equals(playerData.playerUUID, playerID))
                return playerData;
        return NONE_PLAYER;
    }
    public ItemStack getRandomItem() { return rouletteItems.isEmpty() ? ItemStack.EMPTY : rouletteItems.get(random.nextInt(rouletteItems.size())).get(); }
    public int getTrueBulletNumber() { return trueBulletNumber; }
    public List<Boolean> getBulletList() { return bulletList; }
    public GamePlayerData getWinner() { return winner; }
    public GamePlayerData getCurrentPlayerData() { return currentPlayerData; }
    public int getCurListIdx() { return curListIdx; }
    public boolean getCurBullet() { return bulletList.get(curListIdx); }
    public void setCurBullet(boolean isTrueBullet){ bulletList.set(curListIdx, isTrueBullet); }
    public void reverseCurBullet() { bulletList.set(curListIdx, !bulletList.get(curListIdx)); }
    public int getDamage() { return damage; }
    public void setDamage(int damage) { this.damage = damage; }
    public void addDamage(int damage) { this.damage += damage; }
    public int getRandomTrueBulletIdx() {
        List<Integer> lastTrueBulletIdxList = new ArrayList<>();
        for (int i = curListIdx; i < bulletList.size(); ++i) {
            if (bulletList.get(i)) { lastTrueBulletIdxList.add(i); }
        }
        if (lastTrueBulletIdxList.isEmpty())
            return -1;
        return lastTrueBulletIdxList.get(random.nextInt(lastTrueBulletIdxList.size()));
    }
    public void setRandom(RandomSource random) { this.random = random; }
    public void setLevel(Level level) { this.level = level; }
    public Level getLevel() { return level; }
    public void setGameMode(GameMode gameMode) { this.gameMode = gameMode; }
    protected List<GamePlayerData> playerDataList;
    protected List<Boolean> bulletList = new ArrayList<>();
    protected Level level;
    protected RandomSource random;
    protected GamePlayerData currentPlayerData = NONE_PLAYER;
    protected GamePlayerData winner = null;
    protected GameMode gameMode = GameMode.Lobby;
    protected boolean isGameEnd = false;
    protected int trueBulletNumber = 0;
    protected int curListIdx = 0;
    protected int damage = 1;
}
