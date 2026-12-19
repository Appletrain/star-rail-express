package io.wifi.starrailexpress.api.registry;

import io.wifi.starrailexpress.api.*;
import io.wifi.starrailexpress.api.role.RoleVoiceService;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.contract.combat.ItemCooldownModifierApi;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import java.util.*;
import java.util.function.Consumer;

record RoleActions(ServerPlayer player, ResourceLocation roleId, RoleSkill.RoleSkillContext input)
        implements RoleActionContext {
    @Override public ServerLevel level() { return player.serverLevel(); }
    @Override public Optional<UUID> target() { return Optional.ofNullable(input == null ? null : input.target()); }
    @Override public DataComponentMap roleComponents() { return RolePacks.components(roleId); }
    private void check() {
        var role = RoleMethodDispatcher.getCurrentRole(player);
        if (!level().getServer().isSameThread() || role == null || !role.identifier().equals(roleId))
            throw new IllegalStateException("Stale role action " + roleId);
    }
    private SparseRoleSlotKey<?> slot(ResourceLocation id, Class<?> type) {
        var def = RolePacks.definition(roleId);
        var key = SparseRoleSlotKey.byId(id);
        if (key == null || key.getComponentClass() != type || def == null || !def.stateSlot().filter(id::equals).isPresent())
            throw new IllegalArgumentException("Undeclared state_slot " + id);
        return key;
    }
    @Override public <C> Optional<C> peekState(ResourceLocation id, Class<C> type) {
        return Optional.ofNullable(type.cast(slot(id, type).getNullable(player)));
    }
    @Override public <C> void editState(ResourceLocation id, Class<C> type, Consumer<C> change) {
        check();
        var key = slot(id, type);
        change.accept(type.cast(key.getOrCreate(player)));
        key.sync(player);
    }
    @Override public RoleChangeOutcome requestRoleChange(ServerPlayer target, ResourceLocation id, String reason) {
        check();
        if (target.level() != level() || TMMRoles.getRole(id) == null || io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi.isBlocked(player, target.getUUID(), roleId))
            return RoleChangeOutcome.INVALID_TARGET_OR_ROUND_STATE;
        return RoleChanges.request(target, id, reason);
    }
    @Override public boolean trySpendCoins(int amount, String reason) {
        check();
        var wallet = SREPlayerShopComponent.KEY.get(player);
        if (amount <= 0 || reason.isBlank() || wallet.balance < amount) return false;
        wallet.award(-amount, LedgerCategory.ROLE_SKILL_COST);
        return true;
    }
    @Override public void grantCoins(int amount, String reason) {
        check();
        var wallet = SREPlayerShopComponent.KEY.get(player);
        if (amount <= 0 || reason.isBlank() || (long)wallet.balance + amount > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Invalid role grant");
        wallet.award(amount, LedgerCategory.MODIFIER_EFFECT);
    }
    @Override public int remainingCooldownTicks(Item item) { return ItemCooldownModifierApi.remainingTicks(player, item); }
    @Override public void applyCooldownWithRoleRules(Item item, int ticks) {
        check();
        if (ticks < 0) throw new IllegalArgumentException("Negative cooldown");
        player.getCooldowns().addCooldown(item, ticks);
    }
    @Override public Optional<VoiceChannelBridge> voiceBridge() {
        check();
        var rule = roleComponents().get(RoleComponents.AUDIO);
        if (rule == null || !"ISOLATED".equals(rule.voiceChannelPolicy()) || !RoleVoiceService.available())
            return Optional.empty();
        return Optional.of(new VoiceChannelBridge() {
            @Override public void joinIsolatedChannel(ResourceLocation key, boolean muteSpectators) {
                check();
                if (!roleId.getNamespace().equals(key.getNamespace()))
                    throw new IllegalArgumentException("Foreign role channel " + key);
                RoleVoiceService.joinIsolated(player.getUUID(), key, muteSpectators);
            }

            @Override public void leaveIsolatedChannel() {
                check();
                RoleVoiceService.leaveIsolated(player.getUUID());
            }
        });
    }
}
