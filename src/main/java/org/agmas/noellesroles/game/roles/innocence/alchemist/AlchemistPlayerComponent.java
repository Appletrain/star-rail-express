// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.alchemist;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
public class AlchemistPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<AlchemistPlayerComponent> KEY = io.wifi.starrailexpress.api.SparseRoleSlotKey.getOrCreate(
            ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "alchemist"), AlchemistPlayerComponent.class, AlchemistPlayerComponent::new);
    public static final int MATERIAL_GATHER_INTERVAL = 20 * 20;
    public static final int MATERIALS_PER_GATHER = 1;
    public static final int MATERIALS_TO_CRAFT = 1;
    public static final int MAX_CRAFT_COUNT = 2;
    public static final int POTION_ADRENALINE = 0;
    public static final int POTION_ANTIBIOTIC = 1;
    public static final int POTION_HEDINGHONG = 2;
    public static final int POTION_DOGSKIN_PLASTER = 3;
    public static final int POTION_COUNT = 4;
    private final Player player;
    private int materialGatherTimer = MATERIAL_GATHER_INTERVAL;
    private int currentPotionIndex = POTION_ADRENALINE;
    private final int[] potionCraftCounts = new int[POTION_COUNT];
    public AlchemistPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return player == this.player; }
    @Override public void readFromSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (!tag.contains("MaterialGatherTimer")) {
            this.clear();
            return;
        }
        this.materialGatherTimer = tag.getInt("MaterialGatherTimer");
        int idx = tag.getInt("CurrentPotionIndex");
        this.currentPotionIndex = (idx >= 0 && idx < POTION_COUNT) ? idx : POTION_ADRENALINE;
        for (int i = 0; i < POTION_COUNT; i++) {
            this.potionCraftCounts[i] = Math.max(0, tag.getInt("PotionCraftCount_" + i));
        }
    }
    @Override public void writeToSyncNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
        var gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level());
        if (!gameWorldComponent.isRunning()) { return; }
        if (!gameWorldComponent.isRole(this.player, ModRoles.ALCHEMIST)) { return; }
        tag.putInt("MaterialGatherTimer", this.materialGatherTimer);
        tag.putInt("CurrentPotionIndex", this.currentPotionIndex);
        for (int i = 0; i < POTION_COUNT; i++) { tag.putInt("PotionCraftCount_" + i, this.potionCraftCounts[i]); }
    }
    @Override public void init() {
        this.materialGatherTimer = MATERIAL_GATHER_INTERVAL;
        this.currentPotionIndex = POTION_ADRENALINE;
        for (int i = 0; i < POTION_COUNT; i++) { this.potionCraftCounts[i] = 0; }
        sync();
    }
    @Override public void clear() { this.init(); }
    @Override public void serverTick() {
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorldComponent == null || !gameWorldComponent.isRunning())
            return;
        if (!gameWorldComponent.isRole(player, ModRoles.ALCHEMIST))
            return;
        if (!GameUtils.isPlayerAliveAndSurvival(player))
            return;
        {
            if (player.isShiftKeyDown()) {
                if (materialGatherTimer > 0) {
                    if (materialGatherTimer % 200 == 0) { sync(); }
                    materialGatherTimer--;
                    if (materialGatherTimer == 0) {
                        gatherMaterials();
                        materialGatherTimer = MATERIAL_GATHER_INTERVAL;
                        sync();
                    }
                }
            } else {
                if (materialGatherTimer != MATERIAL_GATHER_INTERVAL) {
                    materialGatherTimer = MATERIAL_GATHER_INTERVAL;
                    sync();
                }
            }
        }
    }
    private void gatherMaterials() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return;
        ItemStack materials = new ItemStack(ModItems.ALCHEMY_MATERIAL, MATERIALS_PER_GATHER);
        RoleUtils.giveOrDropItem(serverPlayer, materials);
        serverPlayer.displayClientMessage(
                Component.translatable("message.noellesroles.alchemist.material_gathered", MATERIALS_PER_GATHER)
                        .withStyle(ChatFormatting.GREEN), true);
        serverPlayer.level().playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 0.8F, 1.0F);
    }
    public void switchPotion() { trySwitchPotion(); }
    public boolean trySwitchPotion() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return false;
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                || !gameWorldComponent.isRole(serverPlayer, ModRoles.ALCHEMIST)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        currentPotionIndex = (Math.floorMod(currentPotionIndex, POTION_COUNT) + 1) % POTION_COUNT;
        Component potionName = getPotionName(currentPotionIndex);
        serverPlayer.displayClientMessage(
                Component.translatable("message.noellesroles.alchemist.potion_selected", potionName)
                        .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        sync();
        return true;
    }
    public void craftPotion() { tryCraftPotion(); }
    public boolean tryCraftPotion() {
        if (!(player instanceof ServerPlayer serverPlayer))
            return false;
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(serverPlayer.level());
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                || !gameWorldComponent.isRole(serverPlayer, ModRoles.ALCHEMIST)
                || !GameUtils.isPlayerAliveAndSurvival(serverPlayer)) {
            return false;
        }
        if (currentPotionIndex < 0 || currentPotionIndex >= POTION_COUNT) {
            currentPotionIndex = POTION_ADRENALINE;
        }
        if (potionCraftCounts[currentPotionIndex] >= MAX_CRAFT_COUNT) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.alchemist.max_craft_reached")
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        int materialCount = countMaterials();
        if (materialCount < MATERIALS_TO_CRAFT) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.alchemist.insufficient_materials", MATERIALS_TO_CRAFT)
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        int goldCost = getPotionCost(currentPotionIndex);
        SREPlayerShopComponent shopComponent = SREPlayerShopComponent.KEY.get(player);
        if (shopComponent.balance < goldCost) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.alchemist.insufficient_gold", goldCost)
                            .withStyle(ChatFormatting.RED), true);
            return false;
        }
        ItemStack potion = getPotionItemStack(currentPotionIndex);
        if (potion.isEmpty()) {
            return false;
        }
        removeMaterials(MATERIALS_TO_CRAFT);
        shopComponent.mutateBalance(-goldCost, LedgerCategory.ROLE_SKILL_COST,
                org.agmas.noellesroles.Noellesroles.id("skill"), null);
        RoleUtils.giveOrDropItem(serverPlayer, potion);
        potionCraftCounts[currentPotionIndex]++;
        Component potionName = getPotionName(currentPotionIndex);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.alchemist.potion_crafted", potionName)
                        .withStyle(ChatFormatting.GOLD), true);
        serverPlayer.level().playSound(null, serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ(),
                SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 1.2F, 1.0F);
        sync();
        return true;
    }
    public int getCurrentPotionIndex() { return currentPotionIndex; }
    public int getMaterialGatherRemainingSeconds() { return (materialGatherTimer + 19) / 20; }
    public int getPotionCraftCount(int potionIndex) {
        if (potionIndex < 0 || potionIndex >= POTION_COUNT) { return 0; }
        return potionCraftCounts[potionIndex];
    }
    public int getCurrentPotionCraftCount() {
        return getPotionCraftCount(currentPotionIndex);
    }
    private int countMaterials() {
        int count = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(ModItems.ALCHEMY_MATERIAL)) { count += stack.getCount(); }
        }
        return count;
    }
    private void removeMaterials(int amount) {
        int remaining = amount;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(ModItems.ALCHEMY_MATERIAL) && remaining > 0) {
                int stackCount = stack.getCount();
                if (stackCount <= remaining) {
                    remaining -= stackCount;
                    stack.setCount(0);
                } else {
                    stack.shrink(remaining);
                    remaining = 0;
                }
            }
        }
    }
    private Component getPotionName(int potionIndex) {
        return switch (potionIndex) {
            case POTION_ADRENALINE -> Component.translatable("potion.noellesroles.adrenaline");
            case POTION_ANTIBIOTIC -> Component.translatable("potion.noellesroles.antibiotic");
            case POTION_HEDINGHONG -> Component.translatable("potion.noellesroles.hedinghong");
            case POTION_DOGSKIN_PLASTER -> Component.translatable("potion.noellesroles.dogskin_plaster");
            default -> Component.translatable("potion.noellesroles.unknown");
        };
    }
    public static int getPotionCost(int potionIndex) {
        return switch (potionIndex) {
            case POTION_ADRENALINE, POTION_ANTIBIOTIC -> 100;
            case POTION_HEDINGHONG -> 200;
            case POTION_DOGSKIN_PLASTER -> 150;
            default -> 0;
        };
    }
    public static String getPotionKey(int potionIndex) {
        return switch (potionIndex) {
            case AlchemistPlayerComponent.POTION_ADRENALINE -> "adrenaline";
            case AlchemistPlayerComponent.POTION_ANTIBIOTIC -> "antibiotic";
            case AlchemistPlayerComponent.POTION_HEDINGHONG -> "hedinghong";
            case AlchemistPlayerComponent.POTION_DOGSKIN_PLASTER -> "dogskin_plaster";
            default -> "unknown";
        };
    }
    public static ItemStack getPotionItemStack(int potionIndex) {
        return switch (potionIndex) {
            case POTION_ADRENALINE -> new ItemStack(ModItems.ADRENALINE);
            case POTION_ANTIBIOTIC -> new ItemStack(ModItems.ANTIBIOTIC);
            case POTION_HEDINGHONG -> new ItemStack(ModItems.HEDINGHONG);
            case POTION_DOGSKIN_PLASTER -> new ItemStack(ModItems.DOGSKIN_PLASTER);
            default -> ItemStack.EMPTY;
        };
    }
    private void sync() {
        if (!player.level().isClientSide) { KEY.sync(player); }
    }
    @Override public void clientTick() {
        SREGameWorldComponent gameWorldComponent = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorldComponent == null || !gameWorldComponent.isRunning()
                || !gameWorldComponent.isRole(player, ModRoles.ALCHEMIST)
                || !GameUtils.isPlayerAliveAndSurvival(player))
            return;
        {
            if (player.isShiftKeyDown()) {
                if (materialGatherTimer > 1) { materialGatherTimer--; }
            } else { materialGatherTimer = MATERIAL_GATHER_INTERVAL; }
        }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
}
