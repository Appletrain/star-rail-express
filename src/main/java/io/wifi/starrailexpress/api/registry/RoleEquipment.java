package io.wifi.starrailexpress.api.registry;

import io.wifi.starrailexpress.contract.role.RoleBehaviorEvents;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import io.wifi.starrailexpress.index.tag.TMMItemTags;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

/** Compiled rule selection. Bound items retain their restrictions even after their owner changes roles. */
public final class RoleEquipment {
    private static final Map<ResourceLocation, InventoryRules> RULES = new LinkedHashMap<>();
    private static List<InventoryRules> all = List.of();

    private RoleEquipment() {}

    static boolean hasRules(ResourceLocation id) { return RULES.containsKey(id); }

    static Runnable checkpoint() {
        var before = new LinkedHashMap<>(RULES);
        return () -> {
            RULES.clear();
            RULES.putAll(before);
            all = List.copyOf(RULES.values());
        };
    }

    static void register(ResourceLocation id, InventoryRules rules) {
        RULES.put(id, rules);
        all = List.copyOf(RULES.values());
    }

    public static List<InventoryRules> rules() { return all; }

    private static InventoryRules slotHandler(Player player) {
        var policy = RoleInteractionHooks.components(player).get(RoleComponents.CONTAINER);
        return policy == null || policy.customSlotHandler() == null ? null : RULES.get(policy.customSlotHandler());
    }

    public static RoleComponents.Movement movement(Player player) {
        return RoleInteractionHooks.components(player).get(RoleComponents.MOVEMENT);
    }

    public static boolean allowSprint(Player player) {
        var movement = movement(player);
        return movement == null || movement.allowSprint();
    }

    public static boolean inputFrozen(Player player) {
        if (player == null || !RoleBehaviorEvents.INPUT_FROZEN.invoker().matches(player)) return false;
        var movement = movement(player);
        return movement == null || movement.respectDynamicFreezeFlag();
    }

    public static boolean bodyLocked(ServerPlayer player) {
        return RoleBehaviorEvents.LOCK_BODY.invoker().matches(player) || inputFrozen(player);
    }

    public static boolean canBreakDoors(Player player) {
        var rule = RoleInteractionHooks.components(player).get(RoleComponents.COMBAT);
        return rule != null && rule.canBreakLockedDoors();
    }

    private static boolean restricted(RoleComponents.Container policy, ItemStack stack) {
        for (var id : policy.restrictedItemTags()) {
            if (stack.is(TagKey.create(Registries.ITEM, id))) return true;
        }
        return false;
    }

    private static boolean weapon(ItemStack stack) {
        return stack.is(TMMItemTags.GUNS) || stack.is(TMMItemTags.KNIVES) || stack.is(TMMItemTags.BOWS);
    }

    private static boolean full(Player player, int limit, ItemStack stack, int replaced) {
        if (limit < 0 || !weapon(stack)) return false;
        int weapons = 0;
        for (int i = 0; i < 9; ++i) {
            if (i != replaced && weapon(player.getInventory().getItem(i))) weapons++;
        }
        return weapons >= limit;
    }

    public static boolean blocked(Player player, ItemStack stack, int slot) {
        var policy = RoleInteractionHooks.components(player).get(RoleComponents.CONTAINER);
        if (policy == null || stack.isEmpty()) return false;
        return restricted(policy, stack) || slot >= 0 && slot < 9 && full(player, policy.maxHotbarWeapons(), stack, slot);
    }

    public static int insertionLimit(Player player, ItemStack stack, int slot) {
        if (blocked(player, stack, slot)) return 0;
        var handler = slotHandler(player);
        int room = stack.getCount();
        for (int i = 0; i < all.size(); i++) {
            var rule = all.get(i);
            if (rule == handler || rule.protectsItem(stack)) room = Math.min(room, rule.capacity(player, stack));
        }
        return room;
    }

    /** Keep vanilla auto-selection unless the next new weapon would exceed the hotbar limit. */
    public static int autoSlot(Inventory inventory, ItemStack stack) {
        var policy = RoleInteractionHooks.components(inventory.player).get(RoleComponents.CONTAINER);
        if (policy == null || !full(inventory.player, policy.maxHotbarWeapons(), stack, -1)) return -1;
        if (inventory.getSlotWithRemainingSpace(stack) >= 0) return -1;
        for (int i = 9; i < inventory.items.size(); i++) if (inventory.getItem(i).isEmpty()) return i;
        return NO_SPACE;
    }

    public static final int NO_SPACE = -2;

    public static boolean blockClick(AbstractContainerMenu menu, Player player, int slotId, int button, ClickType type) {
        var handler = slotHandler(player);
        var slot = slotId < 0 || slotId >= menu.slots.size() ? null : menu.slots.get(slotId);
        boolean swap = type == ClickType.SWAP && (button >= 0 && button < 9 || button == 40);
        for (int i = 0; i < all.size(); i++) {
            var rule = all.get(i);
            if (rule != handler && !rule.protectsItem(menu.getCarried())
                    && (slot == null || !rule.protectsItem(slot.getItem()))
                    && (!swap || !rule.protectsItem(player.getInventory().getItem(button)))) continue;
            if (rule.beforeClick(menu, player, slotId, button, type)) return true;
        }
        if (slot == null) return false;
        boolean own = slot.container == player.getInventory();
        if (swap) {
            int destination = slot.getContainerSlot();
            if (own && destination >= 0 && destination < 9 && button < 9) return false;
            return blocked(player, slot.getItem(), button)
                    || own && blocked(player, player.getInventory().getItem(button), destination);
        }
        if (!own) return type == ClickType.QUICK_MOVE && blocked(player, slot.getItem(), -1);
        return (type == ClickType.PICKUP || type == ClickType.QUICK_CRAFT)
                && blocked(player, menu.getCarried(), slot.getContainerSlot());
    }

    public static boolean blockDrop(ServerPlayer player, ItemStack stack, boolean selected, boolean random, boolean retain) {
        var handler = slotHandler(player);
        for (int i = 0; i < all.size(); i++) {
            var rule = all.get(i);
            if ((rule == handler || rule.protectsItem(stack)) && rule.blockDrop(player, stack, selected, random, retain)) return true;
        }
        return false;
    }

    public static boolean preventAttack(ServerPlayer player, ServerboundInteractPacket packet) {
        if (!(packet.getTarget(player.serverLevel()) instanceof Player target)
                || !RoleBehaviorEvents.IMMUNE_TO_MELEE.invoker().matches(target)) return false;
        var test = new AttackTest();
        packet.dispatch(test);
        return test.attack;
    }

    public static boolean preventInteractOrAttack(ServerPlayer player, ServerboundInteractPacket packet) {
        var target = packet.getTarget(player.serverLevel());
        if (target == null) return false;
        var decision = new InteractDecision(player, target);
        packet.dispatch(decision);
        return decision.blocked;
    }

    private static final class AttackTest implements ServerboundInteractPacket.Handler {
        private boolean attack;
        @Override public void onInteraction(InteractionHand hand) {}
        @Override public void onInteraction(InteractionHand hand, Vec3 location) {}
        @Override public void onAttack() { attack = true; }
    }

    private static final class InteractDecision implements ServerboundInteractPacket.Handler {
        private final ServerPlayer player;
        private final net.minecraft.world.entity.Entity target;
        private boolean blocked;

        private InteractDecision(ServerPlayer player, net.minecraft.world.entity.Entity target) {
            this.player = player;
            this.target = target;
        }

        @Override public void onInteraction(InteractionHand hand) {
            if (!io.wifi.starrailexpress.contract.match.PlayerRuleEvents.ALLOW_INTERACT_ENTITY.invoker().allow(player, target, hand)) {
                blocked = true;
            }
        }

        @Override public void onInteraction(InteractionHand hand, Vec3 location) {
            onInteraction(hand);
        }

        @Override public void onAttack() {
            if (!io.wifi.starrailexpress.contract.match.PlayerRuleEvents.ALLOW_ATTACK_ENTITY.invoker().allow(player, target)) {
                blocked = true;
            }
        }
    }
}
