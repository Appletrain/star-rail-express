// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import io.wifi.starrailexpress.api.RoleSkill.AnnounceInfo.AnnounceContext;
import io.wifi.starrailexpress.api.RoleSkill.AnnounceInfo.AnnounceType;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent.SkillState;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.event.OnRoleSkillUse;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import org.agmas.noellesroles.AbilityHandler;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.game.roles.killer.spellbreaker.SpellbreakerPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.role.ModRoles;
import org.jetbrains.annotations.Nullable;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Function;
public final class RoleSkill {
    public enum Phase {
        PRESS, HOLD, RELEASE
    }
    public record RoleSkillContext(ServerPlayer player,
            @Nullable UUID target,
            ResourceLocation skillId, Phase phase,
            boolean skillReady, Definition definition, SREAbilityPlayerComponent abilityCCA) {
        public RoleSkillContext(ServerPlayer player, @Nullable UUID target) {
            this(player, target, ResourceLocation.withDefaultNamespace("legacy"), Phase.PRESS, true, null,
                    SREAbilityPlayerComponent.KEY.get(player));
        }
        public void setSkillCooldown(int ticks) {
            if (definition == null)
                return;
            abilityCCA.setSkillCooldown(definition.id(), ticks);
        }
        public void addCharges(int charges) {
            if (definition == null)
                return;
            abilityCCA.addSkillCharges(definition, charges);
        }
        public SkillState skillState() {
            if (definition == null)
                return null;
            return abilityCCA.getSkillState(definition.id());
        }
    }
    @FunctionalInterface
    public interface Handler {
        boolean use(RoleSkillContext context);
    }
    public static class AnnounceInfo {
        public AnnounceType type;
        public Function<AnnounceContext, Component> suppilier = (ctx) -> {
            MutableComponent stateLabel;
            if (ctx.definition.toggleable() && !ctx.skillReady) {
                stateLabel = Component.translatable("message.sre.skill.toggled_off",
                        Component.translatable(ctx.definition.nameKey()));
            } else {
                if (ctx.target() != null && ctx.definition().withTarget()) {
                    stateLabel = Component.translatable("message.sre.skill.cast_with_target", ctx.target().getName(),
                            Component.translatable(ctx.definition.nameKey()), ctx.skillState.castCount);
                } else {
                    stateLabel = Component.translatable("message.sre.skill.cast",
                            Component.translatable(ctx.definition.nameKey()), ctx.skillState.castCount);
                }
            }
            return stateLabel.withStyle(ChatFormatting.AQUA);
        };
        public Consumer<AnnounceContext> consumer;
        public static enum AnnounceType {
            ANNOUNCE_TO_SELF, CUSTOM_CONSUMER, NONE
        }
        public static record AnnounceContext(ServerPlayer player, Definition definition, SkillState skillState,
                boolean skillReady, @Nullable ServerPlayer target) {
        }
        public Component getMessage(AnnounceContext context) { return suppilier.apply(context); }
        public static AnnounceInfo none() { return new AnnounceInfo(AnnounceType.NONE); }
        public static AnnounceInfo announceToSelf() { return new AnnounceInfo(AnnounceType.ANNOUNCE_TO_SELF); }
        public AnnounceInfo(AnnounceType type) { this.type = type; }
        public AnnounceInfo(AnnounceType type, Function<AnnounceContext, Component> suppilier) {
            this.type = type;
            this.suppilier = suppilier;
        }
        public void doAnnounce(ServerPlayer player, Definition definition, SkillState skillState, boolean skillReady,
                UUID targetUid) {
            if (type == AnnounceType.NONE)
                return;
            final var level = player.serverLevel();
            final var target = targetUid != null ? level.getServer().getPlayerList().getPlayer(targetUid) : null;
            final var ctx = new AnnounceContext(player, definition, skillState, skillReady, target);
            if (type == AnnounceType.CUSTOM_CONSUMER) {
                if (this.consumer != null) {
                    this.consumer.accept(ctx);
                } else { throw new IllegalArgumentException("No announcement consumer provided!"); }
            } else {
                if (suppilier == null) { throw new IllegalArgumentException("No announcement suppilier provided!"); }
                if (type == AnnounceType.ANNOUNCE_TO_SELF) { player.displayClientMessage(getMessage(ctx), true); }
            }
        }
    }
    public record Definition(ResourceLocation id, String nameKey, int cooldownTicks, int maxCharges, boolean continuous,
            int holdIntervalTicks, boolean noCastCCA, AnnounceInfo announceInfo, boolean toggleable, boolean shifted,
            boolean modeSwitch, boolean showOnHud, boolean withTarget, Handler handler) {
        public Definition {
            if (id == null || nameKey == null || handler == null) {
                throw new IllegalArgumentException("Skill id, name key and handler are required");
            }
            cooldownTicks = Math.max(0, cooldownTicks);
            holdIntervalTicks = Math.max(1, holdIntervalTicks);
            if (maxCharges == 0 || maxCharges < -1) {
                throw new IllegalArgumentException("maxCharges must be -1 or greater than 0");
            }
        }
        public static Builder builder(ResourceLocation id, String nameKey, Handler handler) {
            return new Builder(id, nameKey, handler);
        }
    }
    public static final class Builder {
        private final ResourceLocation id;
        private final String nameKey;
        private final Handler handler;
        private int cooldownTicks;
        private boolean noCastCCA = false;
        private boolean withTarget = false;
        private int maxCharges = -1;
        private boolean continuous;
        private int holdIntervalTicks = 1;
        private AnnounceInfo announceInfo = AnnounceInfo.none();
        private boolean toggleable;
        private boolean shifted;
        private boolean modeSwitch;
        private boolean showOnHud = false;
        private Builder(ResourceLocation id, String nameKey, Handler handler) {
            this.id = id;
            this.nameKey = nameKey;
            this.handler = handler;
        }
        public Builder withTarget(boolean flag) {
            withTarget = flag;
            return this;
        }
        public Builder withTarget() {
            withTarget = true;
            return this;
        }
        public Builder cooldownTicks(int ticks) {
            this.cooldownTicks = ticks;
            return this;
        }
        public Builder noCastCCA(boolean flag) {
            noCastCCA = flag;
            return this;
        }
        public Builder cooldownSeconds(int seconds) { return cooldownTicks(seconds * 20); }
        public Builder charges(int charges) {
            this.maxCharges = charges;
            return this;
        }
        public Builder continuous(int intervalTicks) {
            this.continuous = true;
            this.holdIntervalTicks = intervalTicks;
            return this;
        }
        public Builder customAnnounce(Function<AnnounceContext, Component> suppilier) {
            this.announceInfo.suppilier = suppilier;
            this.announceInfo.type = AnnounceType.ANNOUNCE_TO_SELF;
            return this;
        }
        public Builder customAnnounce(Consumer<AnnounceContext> consumer) {
            this.announceInfo.consumer = consumer;
            this.announceInfo.type = AnnounceType.CUSTOM_CONSUMER;
            return this;
        }
        public Builder announceInfo(AnnounceInfo announceInfo) {
            this.announceInfo = announceInfo;
            return this;
        }
        public Builder announcement(AnnounceType type) {
            this.announceInfo.type = type;
            return this;
        }
        public Builder noAnnouncement() {
            this.announceInfo.type = AnnounceType.NONE;
            return this;
        }
        public Builder announceToSelf() {
            this.announceInfo.type = AnnounceType.ANNOUNCE_TO_SELF;
            return this;
        }
        public Builder announceToSelf(boolean announce) {
            if (announce) {
                this.announceInfo.type = AnnounceType.ANNOUNCE_TO_SELF;
            } else { this.announceInfo.type = AnnounceType.NONE; }
            return this;
        }
        public Builder toggleable(boolean toggleable) {
            this.toggleable = toggleable;
            return this;
        }
        public Builder shifted(boolean shifted) {
            this.shifted = shifted;
            return this;
        }
        public Builder modeSwitch(boolean modeSwitch) {
            this.modeSwitch = modeSwitch;
            return this;
        }
        public Builder showOnHud(boolean showOnHud) {
            this.showOnHud = showOnHud;
            return this;
        }
        public Definition build() {
            return new Definition(id, nameKey, cooldownTicks, maxCharges, continuous,
                    holdIntervalTicks, noCastCCA, announceInfo, toggleable, shifted, modeSwitch, showOnHud, withTarget, handler);
        }
    }
    public record SkillEntry(ResourceLocation skillId, ResourceLocation roleId, String nameKey) {
    }
    private static final Map<ResourceLocation, Consumer<RoleSkillContext>> LEGACY_SKILLS = new HashMap<>();
    private static final Map<ResourceLocation, List<Definition>> UNIFIED_SKILLS = new HashMap<>();
    private static final Map<ResourceLocation, SkillEntry> SKILL_REGISTRY = new HashMap<>();
    private RoleSkill() {
    }
    public static Builder skill(ResourceLocation id, String nameKey, Handler handler) {
        return Definition.builder(id, nameKey, handler);
    }
    public static void register(ResourceLocation role, Definition... definitions) {
        if (role == null || definitions == null || definitions.length == 0) {
            throw new IllegalArgumentException("Role and at least one skill definition are required");
        }
        List<Definition> skills = new ArrayList<>();
        Collections.addAll(skills, definitions);
        validateUniqueIds(role, skills);
        SKILL_REGISTRY.values().removeIf(entry -> role.equals(entry.roleId()));
        UNIFIED_SKILLS.put(role, List.copyOf(skills));
        for (Definition def : definitions) { SKILL_REGISTRY.put(def.id(), new SkillEntry(def.id(), role, def.nameKey())); }
    }
    public static void register(SRERole role, Definition... definitions) { register(role.identifier(), definitions); }
    public static List<Definition> getDefinitions(ResourceLocation role) {
        return UNIFIED_SKILLS.getOrDefault(role, List.of());
    }
    public static List<Definition> getDefinitions(SRERole role) {
        return role == null ? List.of() : getDefinitions(role.identifier());
    }
    public static boolean hasUnifiedSkills(ResourceLocation role) { return role != null && !getDefinitions(role).isEmpty(); }
    public static boolean hasUnifiedSkills(SRERole role) { return role != null && hasUnifiedSkills(role.identifier()); }
    public static Optional<SkillEntry> getSkillEntry(ResourceLocation skillId) {
        return Optional.ofNullable(SKILL_REGISTRY.get(skillId));
    }
    public static Collection<SkillEntry> getAllSkills() { return SKILL_REGISTRY.values(); }
    public static boolean selectSkill(ServerPlayer player, int slot) {
        SRERole role = getRole(player);
        List<Definition> definitions = getSelectableDefinitions(role);
        if (definitions.isEmpty()) { return false; }
        int selected = Math.floorMod(slot, definitions.size());
        SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(player);
        ability.selectSkill(selected, definitions);
        player.displayClientMessage(Component.translatable("message.sre.skill.selected",
                Component.translatable(definitions.get(selected).nameKey())), true);
        return true;
    }
    public static List<Definition> getSelectableDefinitions(ResourceLocation role) {
        return getDefinitions(role).stream().filter(d -> !d.shifted()).toList();
    }
    public static List<Definition> getSelectableDefinitions(SRERole role) {
        return role == null ? List.of() : getSelectableDefinitions(role.identifier());
    }
    public static Optional<Definition> getModeSwitchDefinition(SRERole role) {
        return getDefinitions(role).stream().filter(Definition::modeSwitch).findFirst();
    }
    public static boolean blockForSpectator(ServerPlayer player) {
        return blockForSpectator(player, false);
    }
    public static boolean blockForSpectator(ServerPlayer player, boolean possessed) {
        if (player == null) { return true; }
        if (player.hasEffect(ModEffects.SKILL_FREEZED)) { return true; }
        if (!possessed && player.hasEffect(ModEffects.SKILL_BANED)) { return true; }
        if (player.hasEffect(ModEffects.TIME_STOP) && !TimeStopEffect.canMovePlayers.contains(player.getUUID())) {
            return true;
        }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning()) { return true; }
        if (!player.isSpectator()) { return false; }
        SRERole role = gameWorld.getRole(player);
        if (role != null && role.canUseSkillWhileSpectator()) { return false; }
        return true;
    }
    public static boolean beginUse(ServerPlayer player) { return beginUse(player, null, -1, Phase.PRESS, false); }
    public static boolean beginUseWithTarget(ServerPlayer player, UUID target) {
        return beginUse(player, target, -1, Phase.PRESS, false);
    }
    public static boolean beginUseShifted(ServerPlayer player) {
        return beginUse(player, null, -1, Phase.PRESS, player.isShiftKeyDown());
    }
    public static boolean beginUseShiftedWithTarget(ServerPlayer player, UUID target) {
        return beginUse(player, target, -1, Phase.PRESS, player.isShiftKeyDown());
    }
    public static boolean beginUse(ServerPlayer player, @Nullable UUID target, int requestedSlot, Phase phase) {
        return beginUse(player, target, requestedSlot, phase, false);
    }
    public static boolean beginUsePossessed(ServerPlayer player) {
        return beginUse(player, null, -1, Phase.PRESS, player.isShiftKeyDown(), true);
    }
    public static boolean beginUse(ServerPlayer player, @Nullable UUID target, int requestedSlot, Phase phase, boolean shifted) {
        return beginUse(player, target, requestedSlot, phase, shifted, false);
    }
    public static boolean beginUse(ServerPlayer player, @Nullable UUID target, int requestedSlot, Phase phase,
            boolean shifted, boolean possessed) {
        if (player == null) { return false; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
        if (gameWorld == null || !gameWorld.isRunning()) { return false; }
        SRERole role = gameWorld.getRole(player);
        if (role == null) { return false; }
        if (blockForSpectator(player, possessed)) { return false; }
        List<Definition> definitions = getDefinitions(role);
        if (!definitions.isEmpty()) {
            return useUnified(player, role, gameWorld, definitions, target, requestedSlot, phase, shifted, possessed);
        }
        if (phase != Phase.PRESS) { return false; }
        if (!gameWorld.isSkillAvailable) { return false; }
        if (!possessed && player.hasEffect(ModEffects.SAFE_TIME)) { return false; }
        if (SpellbreakerPlayerComponent.consumePendingSkillFail(player)) { return false; }
        if (!beforeUse(player, role)) { return false; }
        Consumer<RoleSkillContext> consumer = LEGACY_SKILLS.get(role.identifier());
        if (consumer != null) {
            consumer.accept(new RoleSkillContext(player, target));
        } else if (target != null && (role.identifier().equals(ModRoles.EXAMPLER_ID)
                || role.identifier().equals(ModRoles.IMITATOR_ID))) {
            AbilityHandler.handlerWithTarget(player, target, possessed);
        } else if (!RoleMethodDispatcher.callOnAbilityUse(player)) { AbilityHandler.handler(player, possessed); }
        afterUse(player, role);
        return true;
    }
    private static boolean useUnified(ServerPlayer player, SRERole role, SREGameWorldComponent gameWorld,
            List<Definition> definitions, @Nullable UUID target, int requestedSlot, Phase phase,
            boolean shifted, boolean possessed) {
        SREAbilityPlayerComponent ability = SREAbilityPlayerComponent.KEY.get(player);
        List<Definition> applicable = definitions.stream().filter(d -> d.shifted() == shifted).toList();
        if (applicable.isEmpty() && shifted) {
            applicable = definitions.stream().filter(d -> !d.shifted() && !d.modeSwitch()).toList();
        }
        if (applicable.isEmpty()) { return false; }
        int slot = requestedSlot < 0 ? ability.getSelectedSkill() : requestedSlot;
        slot = Math.floorMod(slot, applicable.size());
        Definition definition = applicable.get(slot);
        ability.ensureSkills(definitions);
        if (phase == Phase.HOLD && !definition.continuous()) { return false; }
        if (phase == Phase.HOLD && !ability.shouldRunHold(definition.id(), definition.holdIntervalTicks())) { return false; }
        if (phase == Phase.RELEASE) {
            ability.stopCasting(definition.id());
            return false;
        }
        if (!definition.modeSwitch()) {
            if (!gameWorld.isSkillAvailable) { return false; }
            if (!possessed && player.hasEffect(ModEffects.SAFE_TIME)) { return false; }
        }
        SkillState state = ability.getSkillState(definition.id());
        boolean skillReady = (definition.modeSwitch() || possessed)
                ? (state.cooldown <= 0 && (state.charges == -1 || state.charges > 0))
                : ability.canUseSkill(definition.id());
        if ((phase == Phase.PRESS || phase == Phase.HOLD) && !skillReady) {
            if (phase == Phase.HOLD || !definition.toggleable()) {
                if (phase == Phase.PRESS) {
                    ability.showUnavailableMessage(definition.id());
                }
                return false;
            }
        }
        if (phase == Phase.PRESS && !definition.modeSwitch() && skillReady
                && SpellbreakerPlayerComponent.consumePendingSkillFail(player)) {
            return false;
        }
        if (!beforeUse(player, role)) { return false; }
        boolean used = definition.handler().use(
                new RoleSkillContext(player, target, definition.id(), phase, skillReady, definition, ability));
        if (!used) { return false; }
        if (skillReady) {
            ability.markSkillUsed(definition);
        } else { ability.stopCasting(definition.id()); }
        definition.announceInfo().doAnnounce(player, definition, ability.getSkillState(definition.id()), skillReady, target);
        afterUse(player, role);
        return true;
    }
    public static boolean unregister(ResourceLocation role) {
        if (role == null) { return false; }
        boolean legacy = LEGACY_SKILLS.remove(role) != null;
        boolean unified = UNIFIED_SKILLS.remove(role) != null;
        boolean registry = SKILL_REGISTRY.values().removeIf(entry -> role.equals(entry.roleId()));
        return legacy || unified || registry;
    }
    public static boolean tryRegister(ResourceLocation role, Consumer<RoleSkillContext> handler) {
        if (role == null || handler == null || isRegistered(role)) { return false; }
        LEGACY_SKILLS.put(role, handler);
        return true;
    }
    public static void register(ResourceLocation role, Consumer<RoleSkillContext> handler) {
        if (!tryRegister(role, handler)) {
            throw new IllegalStateException("The handler of role '" + role + "' is already registered");
        }
    }
    public static void register(SRERole role, Consumer<RoleSkillContext> handler) { register(role.identifier(), handler); }
    public static boolean isRegistered(ResourceLocation role) {
        return role != null && (LEGACY_SKILLS.containsKey(role) || UNIFIED_SKILLS.containsKey(role));
    }
    public static boolean isRegistered(SRERole role) { return role != null && isRegistered(role.identifier()); }
    public static boolean beforeUse(ServerPlayer player, SRERole role) {
        return OnRoleSkillUse.BEFORE.invoker().onUse(player, role);
    }
    public static void afterUse(ServerPlayer player, SRERole role) {
        OnRoleSkillUse.AFTER.invoker().onUse(player, role);
    }
    private static SRERole getRole(ServerPlayer player) {
        return SREGameWorldComponent.KEY.get(player.level()).getRole(player);
    }
    private static void validateUniqueIds(ResourceLocation role, List<Definition> definitions) {
        long unique = definitions.stream().map(Definition::id).distinct().count();
        if (unique != definitions.size()) {
            throw new IllegalArgumentException("Duplicate skill id registered for role " + role);
        }
    }
}
