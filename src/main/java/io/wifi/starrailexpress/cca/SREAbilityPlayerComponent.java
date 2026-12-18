// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.cca;
import io.wifi.starrailexpress.game.ProductionBalance;
import io.wifi.starrailexpress.contract.match.RoleBalancePreset.Role;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.RoleMethodDispatcher;
import io.wifi.starrailexpress.api.RolePassive;
import io.wifi.starrailexpress.api.RoleSkill;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.init.ModEffects;
import org.jetbrains.annotations.NotNull;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
public class SREAbilityPlayerComponent
        implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer sp) { return sp == this.player; }
    public static final ComponentKey<SREAbilityPlayerComponent> KEY = ModComponents.ABILITY;
    private final Player player;
    public int cooldown = 100;
    public int duration = 0;
    public int charges = -1;
    public int maxCharges = -1;
    public UUID targetUUID = null;
    public int status = -1;
    private final Map<ResourceLocation, SkillState> skillStates = new HashMap<>();
    private int selectedSkill;
    private ResourceLocation castingSkill;
    private long lastHoldTick = Long.MIN_VALUE;
    public static final class SkillState {
        public int cooldown;
        public int charges = -1;
        public int maxCharges = -1;
        public int castCount;
    }
    public SREAbilityPlayerComponent(Player player) { this.player = player; }
    @Override public void init() { init(true); }
    public void init(boolean sync) {
        int initialStatus = ProductionBalance.assigned(player, Role.EXAMPLER) ? 0 : -1;
        boolean dirty = this.targetUUID != null || this.duration != 0 || this.cooldown != 0
                || this.charges != -1 || this.maxCharges != -1 || this.status != initialStatus
                || !this.skillStates.isEmpty() || this.selectedSkill != 0 || this.castingSkill != null;
        this.targetUUID = null;
        this.duration = 0;
        this.cooldown = 0;
        this.charges = -1;
        this.maxCharges = -1;
        this.status = initialStatus;
        this.skillStates.clear();
        this.selectedSkill = 0;
        this.castingSkill = null;
        this.lastHoldTick = Long.MIN_VALUE;
        if (sync && dirty)
            this.sync();
    }
    @Override public void clear() { this.init(); }
    public void setDuration(int ticks) {
        this.duration = ticks;
        this.sync();
    }
    public void setCooldown(int ticks) {
        this.cooldown = ticks;
        this.sync();
    }
    public void setCharges(int charges) {
        this.charges = charges;
        this.maxCharges = charges;
        this.sync();
    }
    public boolean useAbility() {
        if (cooldown > 0) { return false; }
        if (charges == 0) { return false; }
        if (charges > 0) { charges--; }
        sync();
        return true;
    }
    public boolean canUseAbility() {
        return cooldown <= 0 && (charges == -1 || charges > 0) && !this.player.hasEffect(ModEffects.SAFE_TIME);
    }
    public int getCooldown() { return this.cooldown; }
    public boolean hasDuration() { return this.duration > 0; }
    public boolean hasCooldown() { return this.cooldown > 0; }
    public int getSelectedSkill() { return selectedSkill; }
    public ResourceLocation getCastingSkill() { return castingSkill; }
    public SkillState getSkillState(ResourceLocation skillId) {
        return skillStates.computeIfAbsent(skillId, ignored -> new SkillState());
    }
    public void ensureSkills(List<RoleSkill.Definition> definitions) {
        for (RoleSkill.Definition definition : definitions) {
            SkillState state = getSkillState(definition.id());
            if (state.maxCharges == -1 && definition.maxCharges() > 0) {
                state.maxCharges = definition.maxCharges();
                state.charges = definition.maxCharges();
            }
        }
        if (!definitions.isEmpty()) {
            selectedSkill = Math.floorMod(selectedSkill, definitions.size());
            mirrorSelectedSkill(definitions);
        }
    }
    public void selectSkill(int slot, List<RoleSkill.Definition> definitions) {
        if (definitions.isEmpty()) {
            selectedSkill = 0;
            return;
        }
        selectedSkill = Math.floorMod(slot, definitions.size());
        ensureSkills(definitions);
        sync();
    }
    public boolean canUseSkill(ResourceLocation skillId) {
        SkillState state = getSkillState(skillId);
        return state.cooldown <= 0 && (state.charges == -1 || state.charges > 0) && !player.hasEffect(ModEffects.SAFE_TIME);
    }
    public void showUnavailableMessage(ResourceLocation skillId) {
        SkillState state = getSkillState(skillId);
        if (state.cooldown > 0) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    "message.sre.skill.cooldown", String.format("%.1f", state.cooldown / 20.0F)), true);
        } else if (state.charges == 0) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.sre.skill.no_charges"), true);
        }
    }
    public void addSkillCharges(RoleSkill.Definition definition, int count) {
        if (definition == null) { return; }
        SkillState state = getSkillState(definition.id());
        if (state.maxCharges == -1 && definition.maxCharges() > 0) {
            state.maxCharges = definition.maxCharges();
            state.charges = definition.maxCharges();
        }
        if (state.maxCharges > 0) {
            long next = (long) state.charges + count;
            state.charges = (int) Math.max(0L, Math.min(state.maxCharges, next));
        }
        if (!definition.noCastCCA()) {
            charges = state.charges;
            maxCharges = state.maxCharges;
        }
        sync();
    }
    public void markSkillUsed(RoleSkill.Definition definition) {
        SkillState state = getSkillState(definition.id());
        state.cooldown = definition.cooldownTicks();
        if (state.maxCharges == -1 && definition.maxCharges() > 0) {
            state.maxCharges = definition.maxCharges();
            state.charges = definition.maxCharges();
        }
        if (state.charges > 0) { state.charges--; }
        state.castCount++;
        castingSkill = definition.continuous() ? definition.id() : null;
        if (!definition.noCastCCA()) {
            cooldown = state.cooldown;
            charges = state.charges;
            maxCharges = state.maxCharges;
        }
        sync();
    }
    public int getCastCount(ResourceLocation skillId) { return getSkillState(skillId).castCount; }
    public void setSkillCooldown(ResourceLocation skillId, int ticks) {
        getSkillState(skillId).cooldown = Math.max(0, ticks);
        sync();
    }
    public boolean shouldRunHold(ResourceLocation skillId, int intervalTicks) {
        if (!skillId.equals(castingSkill)) { return false; }
        long now = player.level().getGameTime();
        if (lastHoldTick != Long.MIN_VALUE && now - lastHoldTick < intervalTicks) { return false; }
        lastHoldTick = now;
        return true;
    }
    public void stopCasting(ResourceLocation skillId) {
        if (skillId.equals(castingSkill)) {
            castingSkill = null;
            lastHoldTick = Long.MIN_VALUE;
            sync();
        }
    }
    public SkillState getSelectedSkillState(List<RoleSkill.Definition> definitions) {
        if (definitions == null || definitions.isEmpty()) { return null; }
        var definition = definitions.get(Math.floorMod(selectedSkill, definitions.size()));
        if (definition.noCastCCA()) { return null; }
        return getSkillState(definition.id());
    }
    private void mirrorSelectedSkill(List<RoleSkill.Definition> definitions) {
        if (definitions == null || definitions.isEmpty()) { return; }
        var definition = definitions.get(Math.floorMod(selectedSkill, definitions.size()));
        if (definition.noCastCCA()) { return; }
        SkillState state = getSkillState(definition.id());
        cooldown = state.cooldown;
        charges = state.charges;
        maxCharges = state.maxCharges;
    }
    public void resetAllCooldowns() {
        this.cooldown = 0;
        for (SkillState state : skillStates.values()) { state.cooldown = 0; }
        this.sync();
    }
    public float getCooldownSeconds() { return cooldown / 20.0f; }
    public void sync() { ModComponents.ABILITY.sync(this.player); }
    @Override public void serverTick() {
        boolean unifiedStateChanged = false;
        boolean shouldSync = false;
        if (this.cooldown > 0) {
            this.cooldown--;
            if (this.cooldown % 400 == 0 || this.cooldown == 0) { shouldSync = true; }
        }
        if (this.duration > 0) {
            this.duration--;
            if (this.duration % 400 == 0 || this.duration == 0) { shouldSync = true; }
        }
        var gameWorldComponent = io.wifi.starrailexpress.util.CollisionRuntimeCache.getGameWorld(player);
        if (gameWorldComponent == null) { gameWorldComponent = SREGameWorldComponent.KEY.get(player.level()); }
        var role = gameWorldComponent.getRole(player);
        if (!skillStates.isEmpty()) {
            boolean hasZeroCooldown = false;
            for (SkillState state : skillStates.values()) {
                if (state.cooldown > 0) {
                    state.cooldown--;
                    unifiedStateChanged = true;
                    if (state.cooldown == 0) { hasZeroCooldown = true; }
                }
            }
            List<RoleSkill.Definition> definitions = RoleSkill.getSelectableDefinitions(role);
            mirrorSelectedSkill(definitions);
            if (unifiedStateChanged && (player.level().getGameTime() % 400 == 0 || hasZeroCooldown)) { shouldSync = true; }
        }
        if (player instanceof ServerPlayer serverPlayer && gameWorldComponent.isRunning()) {
            RoleMethodDispatcher.callServerTick(serverPlayer, gameWorldComponent);
            var worldModifierComponent = io.wifi.starrailexpress.util.CollisionRuntimeCache.getWorldModifiers(player);
            if (worldModifierComponent == null) { worldModifierComponent = WorldModifierComponent.KEY.get(player.level()); }
            var modifiers = worldModifierComponent.getModifiers().get(player.getUUID());
            if (modifiers != null && !modifiers.isEmpty()) {
                for (SREModifier mo : modifiers) { mo.serverGameTickEvent(serverPlayer); }
            }
            RolePassive.tick(serverPlayer, role);
        }
        if (shouldSync) { sync(); }
    }
    @Override public void clientTick() {
        if (this.cooldown > 1)
            this.cooldown--;
        if (this.duration > 1) { this.duration--; }
        for (SkillState state : skillStates.values()) {
            if (state.cooldown > 1) { state.cooldown--; }
        }
        var gameWorldComponent = io.wifi.starrailexpress.util.CollisionRuntimeCache.getGameWorld(this.player);
        if (gameWorldComponent == null) { gameWorldComponent = SREGameWorldComponent.KEY.get(this.player.level()); }
        var role = gameWorldComponent.getRole(player);
        List<RoleSkill.Definition> definitions = RoleSkill.getSelectableDefinitions(role);
        if (!definitions.isEmpty()) { mirrorSelectedSkill(definitions); }
        if (gameWorldComponent.isRunning()) {
            io.wifi.starrailexpress.api.RoleMethodDispatcher.callClientTick(this.player);
            var worldModifierComponent = io.wifi.starrailexpress.util.CollisionRuntimeCache.getWorldModifiers(this.player);
            if (worldModifierComponent == null) { worldModifierComponent = WorldModifierComponent.KEY.get(this.player.level()); }
            var modifiers = worldModifierComponent.getModifiers().get(this.player.getUUID());
            if (modifiers != null && !modifiers.isEmpty()) {
                for (var mo : modifiers) { mo.clientGameTickEvent(player); }
            }
        }
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (targetUUID != null) { tag.putUUID("targetUUID", targetUUID); }
        if (duration > 0) { tag.putInt("duration", duration); }
        tag.putInt("cooldown", this.cooldown);
        tag.putInt("charges", this.charges);
        tag.putInt("maxCharges", this.maxCharges);
        tag.putInt("status", this.status);
        tag.putInt("selectedSkill", this.selectedSkill);
        if (this.castingSkill != null) { tag.putString("castingSkill", this.castingSkill.toString()); }
        CompoundTag statesTag = new CompoundTag();
        for (Map.Entry<ResourceLocation, SkillState> entry : skillStates.entrySet()) {
            CompoundTag stateTag = new CompoundTag();
            stateTag.putInt("cooldown", entry.getValue().cooldown);
            stateTag.putInt("charges", entry.getValue().charges);
            stateTag.putInt("maxCharges", entry.getValue().maxCharges);
            stateTag.putInt("castCount", entry.getValue().castCount);
            statesTag.put(entry.getKey().toString(), stateTag);
        }
        tag.put("skillStates", statesTag);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        if (tag.hasUUID("targetUUID")) { targetUUID = tag.getUUID("targetUUID"); } else { targetUUID = null; }
        this.duration = tag.contains("duration") ? tag.getInt("duration") : 0;
        this.cooldown = tag.contains("cooldown") ? tag.getInt("cooldown") : 0;
        this.charges = tag.contains("charges") ? tag.getInt("charges") : -1;
        this.maxCharges = tag.contains("maxCharges") ? tag.getInt("maxCharges") : -1;
        this.status = tag.contains("status") ? tag.getInt("status") : -1;
        this.selectedSkill = tag.contains("selectedSkill") ? tag.getInt("selectedSkill") : 0;
        this.castingSkill = tag.contains("castingSkill")
                ? ResourceLocation.tryParse(tag.getString("castingSkill"))
                : null;
        this.skillStates.clear();
        if (tag.contains("skillStates")) {
            CompoundTag statesTag = tag.getCompound("skillStates");
            for (String key : statesTag.getAllKeys()) {
                ResourceLocation id = ResourceLocation.tryParse(key);
                if (id == null) { continue; }
                CompoundTag stateTag = statesTag.getCompound(key);
                SkillState state = new SkillState();
                state.cooldown = stateTag.getInt("cooldown");
                state.charges = stateTag.contains("charges") ? stateTag.getInt("charges") : -1;
                state.maxCharges = stateTag.contains("maxCharges") ? stateTag.getInt("maxCharges") : -1;
                state.castCount = stateTag.getInt("castCount");
                this.skillStates.put(id, state);
            }
        }
    }
    public String getCooldownStr() { return String.format("%.1f", getCooldownSeconds()); }
    public void clearTarget() {
        this.targetUUID = null;
        sync();
    }
    public void setTarget(Player target) {
        if (target != null)
            this.targetUUID = target.getUUID();
        else
            this.targetUUID = null;
        sync();
    }
    public void setTarget(UUID target) {
        this.targetUUID = target;
        sync();
    }
}
