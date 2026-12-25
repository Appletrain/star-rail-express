// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.neutral.thief;
import io.wifi.starrailexpress.contract.match.PlayerRuleEvents;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.CoinOperationApi;
import io.wifi.starrailexpress.api.CoinOperationApi.Operation;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.game.roles.neutral.pelican.PelicanManager;
import org.agmas.noellesroles.init.FunnyItems;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import pro.fazeclan.river.stupid_express.constants.SEItems;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
public class ThiefPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public int honorCost = 0;
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<ThiefPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "thief"), ThiefPlayerComponent.class, ThiefPlayerComponent::new);
    public static final int ABILITY_COOLDOWN = 30 * 20;
    public static final int STEAL_MONEY_AMOUNT = 100;
    public static final int HONOR_COST_PER_PLAYER = 55;
    public static final int MODE_STEAL_MONEY = 0;
    public static final int MODE_STEAL_ITEM = 1;
    public static final int MODE_SELL_ITEM = 2;
    public static final int NOTIFICATION_DELAY = 10 * 20;
    private static final double LOOK_DOT_THRESHOLD = 0.85D;
    private static final Set<Item> STEALABLE_AND_SELLABLE_ITEMS = Set.of(
            TMMItems.KNIFE, TMMItems.BAT, TMMItems.GRENADE, TMMItems.STICKY_GRENADE, TMMItems.TIMED_GRENADE,
            TMMItems.FIRECRACKER, TMMItems.NUNCHUCK, TMMItems.SCORPION, TMMItems.POISON_VIAL,
            TMMItems.CROWBAR, TMMItems.LOCKPICK, TMMItems.BODY_BAG, TMMItems.NOTE, TMMItems.LETTER,
            TMMItems.ADMISSION_TICKET, TMMItems.MAGNUM_BULLET, TMMItems.DEFENSE_VIAL, TMMItems.WEAK_DEFENSE_VIAL,
            TMMItems.KEY, TMMItems.IRON_DOOR_KEY, TMMItems.DISGUISE_1, TMMItems.DISGUISE_2, TMMItems.DISGUISE_3,
            TMMItems.SCOPE, TMMItems.OLD_FASHIONED, TMMItems.MOJITO, TMMItems.MARTINI, TMMItems.COSMOPOLITAN,
            TMMItems.CHAMPAGNE, TMMItems.EMOJI_HELMET, TMMItems.DRAWING_BOARD, TMMItems.BLACKOUT,
            TMMItems.MONITOR_BROKEN, TMMItems.PSYCHO_MODE,
            ModItems.BANDIT_REVOLVER, ModItems.ONCE_REVOLVER, ModItems.SHORT_SHOTGUN, ModItems.ZERO_ONE_FIVE_GUN,
            ModItems.EXECUTIONER_GUN, ModItems.BOMB, ModItems.C4, ModItems.C4_DETONATOR, ModItems.HANDCUFFS,
            ModItems.TOXIN, ModItems.ANTIDOTE, ModItems.BOXING_GLOVE, ModItems.DEFIBRILLATOR,
            ModItems.DELUSION_VIAL, ModItems.ANTIDOTE_REAGENT, ModItems.CONSPIRACY_PAGE, ModItems.BLANK_CARTRIDGE,
            ModItems.SMOKE_GRENADE, ModItems.INCENDIARY_GRENADE, ModItems.SLIME_GRENADE, ModItems.WALL_BREAK_GRENADE,
            ModItems.SCREWDRIVER, ModItems.REINFORCEMENT, ModItems.ALARM_TRAP, ModItems.LOCK_ITEM,
            ModItems.DELIVERY_BOX, ModItems.NEWSPAPER, ModItems.HALLUCINATION_BOTTLE, ModItems.NIGHT_VISION_GLASSES,
            ModItems.WHEELCHAIR, ModItems.CHLORINE_BOMB, ModItems.PURIFY_BOMB, ModItems.FLASH_GRENADE,
            ModItems.DECOY_GRENADE, ModItems.POISON_GAS_TANK, ModItems.MASTER_KEY, ModItems.MASTER_KEY_P,
            ModItems.BLOOD_BOTTLE, ModItems.GIANT_NOTE, ModItems.PILL, ModItems.BUCKET_OF_H2SO4,
            ModItems.NINJA_KNIFE, ModItems.NINJA_SHURIKEN, ModItems.BENEVOLENCE_SWORD, ModItems.DIVING_HELMET,
            ModItems.DIVING_BOOTS, ModItems.JETPACK, ModItems.TOILET_POISON,
            ModItems.RIOT_SHIELD, ModItems.BATON, ModItems.BONE_STAFF, ModItems.GROSELL_TRAVELOG,
            ModItems.RADIO, ModItems.MONITORING_TERMINAL, ModItems.POCKET_WATCH, ModItems.ADRENALINE,
            ModItems.ANTIBIOTIC, ModItems.HEDINGHONG, ModItems.DOGSKIN_PLASTER, ModItems.ALCHEMIST_BUFF_POTION,
            ModItems.FIRE_AXE, ModItems.THROWING_KNIFE, ModItems.THROWING_AXE, ModItems.REIMU_GOHEI,
            ModItems.MINI_BAGUALU, ModItems.ROPE, ModItems.CAMERA_SHEARS, ModItems.EXTINGUISHER,
            ModItems.PASSBOOK, ModItems.ALCHEMY_MATERIAL, ModItems.SIGNATURE_PAPER, ModItems.LIFE_AND_DEATH_SHAPE,
            ModItems.SIGNED_PAPER, ModItems.MERCENARY_CONTRACT, ModItems.HONORED_NOTE, ModItems.SPIRIT_CLOAK,
            ModItems.PLIERS, ModItems.NOELL_ARTISAN_KEY, ModItems.NOELL_KEY_BLANK, ModItems.NOELL_PAPERCLIP,
            ModItems.FLARE, ModItems.CATALYST, ModItems.COOKED_FOOD, ModItems.A_BOTTLE_OF_WATER,
            ModItems.LINGSHI, ModItems.FOOD_STUFF, ModItems.CAKE_INGREDIENTS, ModItems.CAKE_EGG,
            ModItems.CAKE_MILK_BUCKET, ModItems.PAN, ModItems.SINGER_MUSIC_DISC,
            ModItems.FAKE_KNIFE, ModItems.SP_KNIFE, ModItems.STALKER_KNIFE, ModItems.STALKER_KNIFE_OFFHAND,
            ModItems.FAKE_REVOLVER, ModItems.FAKE_BAT, ModItems.YINYANG_SWORD, ModItems.FAKE_PSYCHO_MODE,
            ModItems.FAKE_GRENADE, ModItems.FAKE_LOCKPICK, ModItems.INFERIOR_LOCKPICK, ModItems.FAKE_CROWBAR,
            ModItems.FAKE_BODY_BAG, ModItems.SILENCE_TOTEM, ModItems.SPELLBREAKER_POTION, ModItems.TIME_STOP_CLOCK,
            ModItems.DANMUKU, ModItems.MINT_CANDIES, ModItems.SHILIJIA, ModItems.PREDECESSOR_HORSE_ARMOR,
            ModItems.WREATH, ModItems.CHOCOLATE, ModItems.CALMING_TEA, ModItems.LEON_BLUE_HERB,
            ModItems.LEON_RED_HERB, ModItems.ENERGIZING_COFFEE, ModItems.TALISMAN, ModItems.DEALER_PACKAGE,
            ModItems.WIZARD_STAFF, ModItems.WIZARD_POTION, ModItems.CRYSTAL_BALL,
            ModItems.DREAM_AXE, ModItems.DREAM_DIAMOND_SWORD, ModItems.DREAM_MACE, ModItems.DREAM_MASK,
            ModItems.DREAM_PICKAXE, ModItems.DREAM_BOAT, ModItems.DREAM_BLACKOUT, ModItems.DREAM_WINE,
            ModItems.TRAPPER_NET_GUN, ModItems.YOULU_ANCHOR, ModItems.YOULU_SMOKE,
            ModItems.LIGHTUP, ModItems.MONITOR_RECOVERY,
            ModItems.BULLET, ModItems.MAGNET, ModItems.TRANSPORT_PACKAGE, ModItems.SCARLET_PERCEPTION_SWORD,
            ModItems.TAOMUDING,
            SEItems.JERRY_CAN, SEItems.LIGHTER,
            FunnyItems.HOT_POTATO, FunnyItems.BOWEN_BADGE, FunnyItems.SHISIYE, FunnyItems.SUIKA_GOURD,
            FunnyItems.SUIKA_PILL, FunnyItems.PROBLEM_SET, FunnyItems.RAINBOW_HORSESHOE,
            FunnyItems.CANYUESA_HORSESHOE, FunnyItems.SUPER_PIG_HORSESHOE
    );
    private final Player player;
    public int cooldown = 0;
    public int currentMode = MODE_STEAL_MONEY;
    public boolean isInSelectionMode = false;
    public List<PendingNotification> pendingNotifications = new ArrayList<>();
    public static class PendingNotification {
        public UUID targetUuid;
        public String messageKey;
        public Object[] messageArgs;
        public int delayTicks;
        public PendingNotification(UUID targetUuid, String messageKey, Object[] messageArgs, int delayTicks) {
            this.targetUuid = targetUuid;
            this.messageKey = messageKey;
            this.messageArgs = messageArgs;
            this.delayTicks = delayTicks;
        }
    }
    public ThiefPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public void init() {
        this.honorCost = 0;
        this.cooldown = ABILITY_COOLDOWN;
        this.currentMode = MODE_STEAL_MONEY;
        this.isInSelectionMode = false;
        this.pendingNotifications.clear();
        this.sync();
    }
    @Override public void clear() {
        this.init();
    }
    public void updateHonorCost(int allPlayer) {
        this.honorCost = getHonorCost(allPlayer);
        sync();
    }
    public void toggleMode() {
        if (this.currentMode == MODE_STEAL_MONEY) {
            this.currentMode = MODE_STEAL_ITEM;
        } else if (this.currentMode == MODE_STEAL_ITEM) {
            this.currentMode = MODE_SELL_ITEM;
        } else { this.currentMode = MODE_STEAL_MONEY; }
        if (player instanceof ServerPlayer serverPlayer) {
            Component message;
            if (this.currentMode == MODE_STEAL_MONEY) {
                message = Component.translatable("message.noellesroles.thief.mode.money").withStyle(ChatFormatting.GOLD);
            } else if (this.currentMode == MODE_STEAL_ITEM) {
                message = Component.translatable("message.noellesroles.thief.mode.item").withStyle(ChatFormatting.AQUA);
            } else { message = Component.translatable("message.noellesroles.thief.mode.sell").withStyle(ChatFormatting.GREEN); }
            serverPlayer.displayClientMessage(message, true);
        }
        this.sync();
    }
    public boolean useAbility() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRunning() || !gameWorld.isSkillAvailable || !gameWorld.isRole(serverPlayer, ModRoles.THIEF)) {
            return false;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(serverPlayer)
                || serverPlayer.hasEffect(ModEffects.SAFE_TIME)
                || serverPlayer.hasEffect(ModEffects.SKILL_BANED)
                || serverPlayer.hasEffect(ModEffects.SKILL_FREEZED)) {
            return false;
        }
        if (this.currentMode == MODE_SELL_ITEM) {
            boolean sold = sellItem();
            if (sold) { ConfigWorldComponent.onPlayerUsedSkill(serverPlayer); }
            return sold;
        }
        if (this.cooldown > 0) { return false; }
        Player target = getLookedAtPlayer();
        if (target == null) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.thief.no_target")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        boolean used = this.currentMode == MODE_STEAL_MONEY ? stealMoney(target) : stealItem(target);
        if (used) { ConfigWorldComponent.onPlayerUsedSkill(serverPlayer); }
        return used;
    }
    private boolean stealMoney(Player target) {
        if (!(player instanceof ServerPlayer serverPlayer) || !(target instanceof ServerPlayer targetPlayer)) { return false; }
        if (!GameUtils.isPlayerAliveAndSurvival(target) || PelicanManager.isStashed(target)) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.thief.target_eliminated")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (CoinOperationApi.isBlocked(Operation.THEFT, targetPlayer, serverPlayer)) return true;
        SREPlayerShopComponent targetShop = SREPlayerShopComponent.KEY.get(target);
        int targetBalance = targetShop.balance;
        int stealAmount = Math.max(STEAL_MONEY_AMOUNT, targetBalance * 40 / 100);
        if (targetBalance < STEAL_MONEY_AMOUNT) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.thief.not_enough_money",
                            target.getName()).withStyle(ChatFormatting.RED), true);
            return false;
        }
        stealAmount = -targetShop.mutateBalance(-stealAmount, LedgerCategory.THEFT_OR_ROBBERY,
                org.agmas.noellesroles.Noellesroles.id("thief"), serverPlayer);
        if (stealAmount <= 0) return false;
        SREPlayerShopComponent thiefShop = SREPlayerShopComponent.KEY.get(player);
        thiefShop.mutateBalance(stealAmount, LedgerCategory.THEFT_OR_ROBBERY,
                org.agmas.noellesroles.Noellesroles.id("thief"), targetPlayer);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.thief.stole_money", target.getName(),
                        stealAmount).withStyle(ChatFormatting.GOLD), true);
        pendingNotifications.add(new PendingNotification(targetPlayer.getUUID(), "message.noellesroles.thief.money_stolen",
                new Object[] { stealAmount }, NOTIFICATION_DELAY));
        this.cooldown = ABILITY_COOLDOWN;
        this.sync();
        return true;
    }
    public static class StolenableItemInfo {
        public int slot;
        public ItemStack itemStack;
        public StolenableItemInfo(int slot, ItemStack itemStack) {
            this.slot = slot;
            this.itemStack = itemStack;
        }
    }
    private boolean stealItem(Player target) {
        if (!(player instanceof ServerPlayer serverPlayer) || !(target instanceof ServerPlayer targetPlayer)) { return false; }
        if (!GameUtils.isPlayerAliveAndSurvival(target) || PelicanManager.isStashed(target)) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.thief.target_eliminated")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        var gameWorldComponent = SREGameWorldComponent.KEY.get(target.level());
        ArrayList<StolenableItemInfo> arr = new ArrayList<>();
        for (int i = 0; i < target.getInventory().items.size(); i++) {
            ItemStack stack = target.getInventory().items.get(i);
            if (!stack.isEmpty() && canStealItem(stack, target, gameWorldComponent)) {
                arr.add(new StolenableItemInfo(i, stack));
            }
        }
        if (arr.isEmpty()) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.thief.no_stealable_items",
                            target.getName()).withStyle(ChatFormatting.YELLOW), true);
            return false;
        }
        ArrayList<StolenableItemInfo> nonKeyItems = new ArrayList<>();
        ArrayList<StolenableItemInfo> keyItems = new ArrayList<>();
        for (StolenableItemInfo info : arr) {
            if (info.itemStack.is(TMMItems.KEY)) {
                keyItems.add(info);
            } else { nonKeyItems.add(info); }
        }
        StolenableItemInfo stoleninfo;
        if (!nonKeyItems.isEmpty()) {
            Collections.shuffle(nonKeyItems);
            stoleninfo = nonKeyItems.getFirst();
        } else {
            Collections.shuffle(keyItems);
            stoleninfo = keyItems.getFirst();
        }
        if (stoleninfo.slot < 0 || stoleninfo.itemStack.isEmpty()) { return false; }
        Component itemName = stoleninfo.itemStack.getDisplayName().copy();
        boolean isBat = stoleninfo.itemStack.is(TMMItems.BAT);
        if (isBat) {
            target.getInventory().items.set(stoleninfo.slot, ItemStack.EMPTY);
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.thief.stole_item_failed",
                            target.getName(), itemName).withStyle(ChatFormatting.AQUA), true);
            pendingNotifications.add(new PendingNotification(targetPlayer.getUUID(), "message.noellesroles.thief.item_stolen",
                    new Object[] { itemName }, NOTIFICATION_DELAY));
            this.cooldown = ABILITY_COOLDOWN;
            this.sync();
            return true;
        }
        ItemStack transferred = stoleninfo.itemStack.copy();
        PlayerRuleEvents.PREPARE_STOLEN_STACK.invoker().prepare(transferred);
        boolean canAdd = RoleUtils.insertStackInFreeSlot(serverPlayer, transferred);
        if (!canAdd) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.thief.inventory_full")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        target.getInventory().items.set(stoleninfo.slot, ItemStack.EMPTY);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.thief.stole_item", target.getName(),
                        itemName).withStyle(ChatFormatting.AQUA), true);
        pendingNotifications.add(new PendingNotification(targetPlayer.getUUID(), "message.noellesroles.thief.item_stolen",
                new Object[] { itemName }, NOTIFICATION_DELAY));
        this.cooldown = ABILITY_COOLDOWN;
        this.sync();
        return true;
    }
    private boolean canStealItem(ItemStack stack, Player target, SREGameWorldComponent gameWorldComponent) {
        if (stack.isEmpty() || stack.is(Items.GOLD_INGOT) || !PlayerRuleEvents.ALLOW_THEFT.invoker().allow(stack))
            return false;
        if (io.wifi.starrailexpress.game.modes.SREGamblerGameMode.isStarterRevolver(stack))
            return false;
        if (stack.is(ModItems.BANDIT_REVOLVER) || stack.is(ModItems.ONCE_REVOLVER))
            return true;
        if (stack.is(TMMItemTags.GUNS))
            return gameWorldComponent.isKillerTeam(target);
        return STEALABLE_AND_SELLABLE_ITEMS.contains(stack.getItem());
    }
    private boolean sellItem() {
        if (!(player instanceof ServerPlayer serverPlayer)) { return false; }
        ItemStack heldItem = player.getMainHandItem();
        if (heldItem.isEmpty()) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.thief.no_item_to_sell")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!canSellItem(heldItem, gameWorld)) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.thief.cannot_sell_item")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        Component itemName = heldItem.getDisplayName().copy();
        heldItem.shrink(1);
        SREPlayerShopComponent thiefShop = SREPlayerShopComponent.KEY.get(player);
        thiefShop.mutateBalance(50, LedgerCategory.ROLE_PASSIVE_INCOME,
                org.agmas.noellesroles.Noellesroles.id("thief_sale"), null);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.thief.item_sold", itemName, 50)
                        .withStyle(ChatFormatting.GREEN), true);
        return true;
    }
    private boolean canSellItem(ItemStack stack, SREGameWorldComponent gameWorldComponent) {
        if (stack.isEmpty() || stack.is(Items.GOLD_INGOT))
            return false;
        if (stack.is(TMMItemTags.GUNS))
            return true;
        return STEALABLE_AND_SELLABLE_ITEMS.contains(stack.getItem());
    }
    private Player getLookedAtPlayer() {
        double maxDistance = 4.0;
        Vec3 eyePos = player.getEyePosition();
        Vec3 lookVec = player.getLookAngle().normalize();
        Player closestPlayer = null;
        double bestScore = -1.0D;
        for (Player otherPlayer : player.level().players()) {
            if (otherPlayer == player || !GameUtils.isPlayerAliveAndSurvival(otherPlayer)
                    || PelicanManager.isStashed(otherPlayer))
                continue;
            double distance = player.distanceTo(otherPlayer);
            if (distance > maxDistance || !player.hasLineOfSight(otherPlayer))
                continue;
            Vec3 toTarget = otherPlayer.getBoundingBox().getCenter().subtract(eyePos);
            double lenSqr = toTarget.lengthSqr();
            if (lenSqr < 1.0E-6D)
                continue;
            double dot = lookVec.dot(toTarget.scale(1.0D / Math.sqrt(lenSqr)));
            if (dot < LOOK_DOT_THRESHOLD)
                continue;
            if (dot > bestScore) {
                bestScore = dot;
                closestPlayer = otherPlayer;
            }
        }
        return closestPlayer;
    }
    public void handleKilledVictim(Player victim) {
        if (!(player instanceof ServerPlayer serverPlayer)) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (!gameWorld.isRole(player, ModRoles.THIEF)) { return; }
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.thief.kill_reward",
                        ModRoles.THIEF.getKillCoinExtraAwards()).withStyle(ChatFormatting.GOLD), true);
    }
    public static boolean checkThiefVictory(ServerLevel serverLevel) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(serverLevel);
        if (!gameWorld.isRunning()) { return false; }
        for (ServerPlayer thief : serverLevel.players()) {
            if (!gameWorld.isRole(thief, ModRoles.THIEF)
                    || !GameUtils.isPlayerAliveAndSurvival(thief)
                    || PelicanManager.isStashed(thief)) {
                continue;
            }
            ItemStack heldItem = thief.getMainHandItem();
            if (!heldItem.is(Items.GOLD_INGOT) || !thief.isSleeping()) { continue; }
            RoleUtils.customWinnerWin(serverLevel, GameUtils.WinStatus.CUSTOM,
                    ModRoles.THIEF.identifier().toString(), OptionalInt.of(ModRoles.THIEF.color()));
            return true;
        }
        return false;
    }
    public static int getHonorCost(int totalPlayers) { return totalPlayers * HONOR_COST_PER_PLAYER; }
    @Override public void serverTick() {
        var gwc = SREGameWorldComponent.KEY.get(player.level());
        if (!gwc.isRunning() || !gwc.isRole(player, ModRoles.THIEF) || !GameUtils.isPlayerAliveAndSurvival(player))
            return;
        if (player.hasEffect(ModEffects.SAFE_TIME))
            return;
        if (this.cooldown > 0) {
            this.cooldown--;
            if (this.cooldown % 60 == 0 || this.cooldown == 0) { this.sync(); }
        }
        if (!pendingNotifications.isEmpty() && player.level() instanceof ServerLevel serverLevel) {
            Iterator<PendingNotification> iterator = pendingNotifications.iterator();
            while (iterator.hasNext()) {
                PendingNotification notification = iterator.next();
                notification.delayTicks--;
                if (notification.delayTicks <= 0) {
                    ServerPlayer target = serverLevel.getServer().getPlayerList().getPlayer(notification.targetUuid);
                    if (target != null && GameUtils.isPlayerAliveAndSurvival(target)
                            && !PelicanManager.isStashed(target)) {
                        target.displayClientMessage(
                                Component.translatable(notification.messageKey, notification.messageArgs)
                                        .withStyle(ChatFormatting.RED), true);
                    }
                    iterator.remove();
                }
            }
        }
        if (this.honorCost >= 100 && player.level().getGameTime() % 20 == 0) {
            var psc = SREPlayerShopComponent.KEY.get(player);
            if (psc.balance >= this.honorCost) {
                if (RoleUtils.insertStackInFreeSlot(player, Items.GOLD_INGOT.getDefaultInstance())) {
                    psc.award(-honorCost, LedgerCategory.MODIFIER_EFFECT);
                    psc.sync();
                    player.displayClientMessage(
                            Component.translatable("message.thief.honor_got").withStyle(ChatFormatting.GOLD), true);
                }
            }
        }
    }
    public void clientTick() {
        if (player.hasEffect(ModEffects.SAFE_TIME))
            return;
        if (this.cooldown > 0) { this.cooldown--; }
    }
    public void sync() {
        if (player != null && !player.level().isClientSide()) {
            KEY.sync(this.player);
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registryLookup) {
        tag.putInt("Cooldown", this.cooldown);
        tag.putInt("CurrentMode", this.currentMode);
        tag.putBoolean("IsInSelectionMode", this.isInSelectionMode);
        tag.putInt("honorCost", honorCost);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, @NotNull HolderLookup.Provider registryLookup) {
        honorCost = tag.contains("honorCost") ? tag.getInt("honorCost") : 0;
        this.cooldown = tag.getInt("Cooldown");
        this.currentMode = tag.getInt("CurrentMode");
        this.isInSelectionMode = tag.getBoolean("IsInSelectionMode");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
