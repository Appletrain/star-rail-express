// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.data.RoleData;
import io.wifi.starrailexpress.api.registry.RolePacks;
import io.wifi.starrailexpress.api.data.RoleDataContext;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREPlayerTaskComponent;
import io.wifi.starrailexpress.client.gui.screen.ingame.LimitedInventoryScreen;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.content.gui.PlayerBodyEntityContainer;
import io.wifi.starrailexpress.index.TMMItems;
import io.wifi.starrailexpress.util.ShopEntry;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.NonNullList;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.agmas.harpymodloader.SREDisableManager;
import org.agmas.harpymodloader.modded_murder.PlayerRoleWeightManager;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.config.SpawnInfoConfig.SpawnInfo;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.ladysnake.cca.api.v3.component.ComponentKey;
import java.awt.Color;
import java.util.*;
import java.util.function.*;
public abstract class SRERole extends SREAbstractInfoClass
        implements io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi.NativeRole {
    public final boolean isInCatalog() { return TMMRoles.getRole(identifier()) == this; }
    protected final Random random = new Random();
    protected ResourceLocation identifier;
    protected boolean canSetSpawnInfoInConfig = true;
    protected boolean canSeeCoin = true;
    protected boolean canSeeBodyItems = false;
    protected boolean canGetBodyItems = false;
    protected boolean canBeRandomed = true;
    protected boolean canSeeBodyDeathReason = false;
    protected boolean canSeeBodyRoleInfo = false;
    protected boolean canUseInstinct = false;
    protected boolean instinctNightVision = false;
    protected boolean canIgnoreBlackout = false;
    protected boolean canBePoisoned = true;
    protected boolean canUseSkillWhileSpectator = false;
    protected boolean mafiaTeam = false;
    protected boolean environmentalImmunity = false;
    protected boolean canKillWithBowAndCrossbow = false;
    protected boolean cannotKnifeLeftClick = false;
    protected boolean canKillWithTrident = false;
    protected boolean canUseSpVanillaWeapon = false;
    protected boolean canBeXiaonao = false;
    protected boolean canXiaonao = false;
    protected Function<RoleDataContext, RoleData> roleDataFunc = null;
    public Function<RoleDataContext, RoleData> getRoleDataFunc() { return this.roleDataFunc; }
    public SRERole setRoleData(Function<RoleDataContext, RoleData> newFunc) {
        this.roleDataFunc = newFunc;
        return this;
    }
    protected int killCoin = 0;
    protected boolean canEarnKillerCoinAwardsFromKills;
    private boolean canEarnKillerCoinAwardsFromKillsOverride = false;
    private boolean canBeXiaonaoOverride = false;
    private boolean canXiaonaoOverride = false;
    private static final Map<UUID, Map<ResourceLocation, Integer>> taskRewardCounts = new HashMap<>();
    private static final Map<UUID, Set<ResourceLocation>> taskRewardTriggered = new HashMap<>();
    public static void resetStatic() {
        taskRewardCounts.clear();
        taskRewardTriggered.clear();
        for (SRERole r : TMMRoles.ROLES.values()) { r.resetVariables(); }
    }
    public void resetVariables() {
    }
    private static int getTaskCount(UUID playerUuid, ResourceLocation roleId) {
        return taskRewardCounts.getOrDefault(playerUuid, Map.of()).getOrDefault(roleId, 0);
    }
    private static boolean hasTaskRewardTriggered(UUID playerUuid, ResourceLocation roleId, int triggerIdx) {
        var set = taskRewardTriggered.getOrDefault(playerUuid, Set.of());
        return set.contains(ResourceLocation.fromNamespaceAndPath(roleId.getNamespace(), roleId.getPath() + "_" + triggerIdx));
    }
    private static void markTaskRewardTriggered(UUID playerUuid, ResourceLocation roleId, int triggerIdx) {
        taskRewardTriggered.computeIfAbsent(playerUuid, k -> new HashSet<>())
                .add(ResourceLocation.fromNamespaceAndPath(roleId.getNamespace(), roleId.getPath() + "_" + triggerIdx));
    }
    public static void clearTaskRewardTracking(UUID playerUuid) {
        taskRewardCounts.remove(playerUuid);
        taskRewardTriggered.remove(playerUuid);
    }
    @NotNull
    protected InstinctType toggledOffInstinctType = InstinctType.DEFAULT;
    @NotNull
    protected InstinctType toggledOnInstinctType = InstinctType.DEFAULT;
    @NotNull
    protected InstinctType toggledOffBeSeenInstinctType = InstinctType.DEFAULT;
    @NotNull
    protected InstinctType toggledOnBeSeenInstinctType = InstinctType.DEFAULT;
    public int defaultMaxCount = 1;
    public SpawnInfo spawnInfo = new SpawnInfo();
    public int defaultEnableChance = -1;
    public int defaultEnableNeedPlayerCount = -1;
    public int defaultEnableMaxPlayerCount = -1;
    protected SpecialMapRoleMap specialMapRole = SpecialMapRoleMap.ALL;
    protected boolean specialVigilante = false;
    protected boolean refreshableSpecialVigilante = false;
    protected int refreshableSpecialVigilanteChance = -1;
    protected int occupiedRoleCount = 1;
    public BiConsumer<ServerPlayer, SREGameWorldComponent> serverTickEvent = null;
    public BiConsumer<Player, SREGameWorldComponent> clientTickEvent = null;
    public ArrayList<SRERole> occupationRoles = new ArrayList<>();
    public HashSet<SRERole> occupationedRoles = new HashSet<>();
    public HashSet<SRERole> opposingRoles = new HashSet<>();
    public SRERole clearOccupationRole() {
        for (var i : new ArrayList<>(occupationRoles)) { removeOccupationRole(i); }
        return this;
    }
    public SRERole removeOccupationRole(SRERole... role) {
        for (var i : role) {
            if (i == null) continue;
            this.occupationRoles.remove(i);
            i.occupationedRoles.remove(this);
        }
        return this;
    }
    public boolean isOccupationRole(SRERole... role) {
        for (var i : role) {
            if (!this.occupationRoles.contains(i))
                return false;
        }
        return true;
    }
    public SRERole addOccupationRoleOnce(SRERole... role) {
        for (var i : role) {
            this.occupationRoles.add(i);
            i.occupationedRoles.add(this);
        }
        occupationRoles = new ArrayList<>(new LinkedHashSet<>(occupationRoles));
        return this;
    }
    public SRERole addOccupationRole(SRERole... role) {
        for (var i : role) {
            this.occupationRoles.add(i);
            i.occupationedRoles.add(this);
        }
        return this;
    }
    public SRERole addBothRelatedRole(SRERole... role) {
        for (var i : role) {
            if (i != null) {
                this.relatedRoles.add(i);
                i.addRelatedRole(this);
            }
        }
        return this;
    }
    public SRERole addRelatedRole(SRERole... role) {
        for (var i : role) {
            if (i != null)
                this.relatedRoles.add(i);
        }
        return this;
    }
    public SRERole removeRelatedRole(SRERole... role) {
        for (var i : role) {
            if (i != null)
                this.relatedRoles.remove(i);
        }
        return this;
    }
    public SRERole addBothRelatedModifier(SREModifier... modifier) {
        for (var i : modifier) {
            if (i != null) {
                this.relatedModifiers.add(i);
                i.addRelatedRole(this);
            }
        }
        return this;
    }
    public SRERole addRelatedModifier(SREModifier... modifier) {
        for (var i : modifier) {
            if (i != null)
                this.relatedModifiers.add(i);
        }
        return this;
    }
    public SRERole removeRelatedModifier(SREModifier... role) {
        for (var i : role) {
            if (i != null)
                this.relatedModifiers.remove(i);
        }
        return this;
    }
    public SRERole addFlag(String... flag) {
        for (var i : flag) { this.flags.add(i); }
        return this;
    }
    public boolean isFlag(String... flags) {
        for (var f : flags) {
            if (!this.flags.contains(f))
                return false;
        }
        return true;
    }
    public boolean isFlag(Set<String> flags) { return this.flags.containsAll(flags); }
    public boolean isFlagWithInner(Set<String> flags) {
        var test = new HashSet<>(flags);
        if (test.contains("inner.enable")) {
            test.remove("inner.enable");
            if (SREDisableManager.isRoleDisabled(this))
                return false;
        }
        if (test.contains("inner.disable")) {
            test.remove("inner.disable");
            if (!SREDisableManager.isRoleDisabled(this))
                return false;
        }
        return this.flags.containsAll(test);
    }
    public SRERole removeFlag(String... flag) {
        for (var i : flag) { this.flags.remove(i); }
        return this;
    }
    public Random getRandom() { return random; }
    public SRERole setClientGameTickEvent(BiConsumer<Player, SREGameWorldComponent> event) {
        this.clientTickEvent = event;
        return this;
    };
    public int getMoodColor() {
        if (moodColor != null)
            return moodColor.getRGB();
        if (moodType == MoodType.FAKE) { return Color.red.getRGB(); }
        if (moodType == MoodType.REAL) {
            return Color.green.getRGB();
        } else
            return Color.PINK.getRGB();
    }
    public SRERole setCanSetSpawnInfoInConfig(boolean flag) {
        this.canSetSpawnInfoInConfig = flag;
        return this;
    }
    public boolean canSetSpawnInfoInConfig() { return this.canSetSpawnInfoInConfig; }
    public boolean canBeRandomed() {
        if (SREDisableManager.isRoleDisabled(this))
            return false;
        return this.canBeRandomed;
    }
    public boolean canBeRandomedDefination() { return this.canBeRandomed; }
    public SRERole setCanBeRandomedByOtherRoles(boolean flag) {
        this.canBeRandomed = flag;
        return this;
    }
    public boolean isKillerTeam() { return !this.isInnocent && (this.isNeutralForKiller || this.canUseKiller); }
    public boolean isKiller() { return !this.isInnocent && !this.isNeutrals && !this.isNeutralForKiller && this.canUseKiller; }
    public boolean isMafiaTeam() { return mafiaTeam; }
    public SRERole setMafiaTeam(boolean flag) {
        this.mafiaTeam = flag;
        if (flag) {
            this.flags.add("mafia_team");
            if (!TMMRoles.CACHE.MAFIA_ROLES.contains(this)) {
                TMMRoles.CACHE.MAFIA_ROLES.add(this);
            }
        } else {
            this.flags.remove("mafia_team");
            TMMRoles.CACHE.MAFIA_ROLES.remove(this);
        }
        return this;
    }
    public boolean canIgnoreBlackout(Player player) { return canIgnoreBlackout; }
    public SRERole setCanIgnoreBlackout(Boolean bl) {
        this.canIgnoreBlackout = bl;
        return this;
    }
    public boolean canBePoisoned() { return canBePoisoned; }
    public SRERole setCanBePoisoned(boolean flag) {
        this.canBePoisoned = flag;
        return this;
    }
    protected final Set<SREPlayerTaskComponent.Task> unrefreshableTasks = new HashSet<>();
    protected final Set<SREPlayerTaskComponent.Task> onlyRefreshableTasks = new HashSet<>();
    public SRERole addUnrefreshableTasks(SREPlayerTaskComponent.Task... tasks) {
        this.unrefreshableTasks.addAll(Arrays.asList(tasks));
        return this;
    }
    public SRERole removeUnrefreshableTasks(SREPlayerTaskComponent.Task... tasks) {
        Arrays.asList(tasks).forEach(this.unrefreshableTasks::remove);
        return this;
    }
    public SRERole addOnlyRefreshableTasks(SREPlayerTaskComponent.Task... tasks) {
        this.onlyRefreshableTasks.addAll(Arrays.asList(tasks));
        return this;
    }
    public SRERole removeOnlyRefreshableTasks(SREPlayerTaskComponent.Task... tasks) {
        Arrays.asList(tasks).forEach(this.onlyRefreshableTasks::remove);
        return this;
    }
    public Set<SREPlayerTaskComponent.Task> getUnrefreshableTasks() {
        return Collections.unmodifiableSet(this.unrefreshableTasks);
    }
    public Set<SREPlayerTaskComponent.Task> getOnlyRefreshableTasks() {
        return Collections.unmodifiableSet(this.onlyRefreshableTasks);
    }
    public boolean canRefreshTask(Player player, SREPlayerTaskComponent.Task taskType) {
        if (!this.onlyRefreshableTasks.isEmpty() && !this.onlyRefreshableTasks.contains(taskType)) { return false; }
        return !this.unrefreshableTasks.contains(taskType);
    }
    public SRERole setCanSeeBodyItems(boolean flag) {
        canSeeBodyItems = flag;
        return this;
    }
    public SRERole setCanGetBodyItems(boolean flag) {
        canGetBodyItems = flag;
        canSeeBodyItems = flag;
        return this;
    }
    public boolean canGetBodyItems(Player player) { return canGetBodyItems; }
    public boolean canSeeBodyItems(Player player, PlayerBodyEntity body) { return canSeeBodyItems; }
    public boolean canSeeBodyRoleInfo(Player player) { return canSeeBodyRoleInfo; }
    public SRERole setCanSeeBodyRoleInfo(boolean bl) {
        this.canSeeBodyRoleInfo = bl;
        return this;
    }
    public boolean canSeeBodyDeathReason(Player player) { return canSeeBodyDeathReason; }
    public SRERole setCanSeeBodyDeathReason(boolean bl) {
        this.canSeeBodyDeathReason = bl;
        return this;
    }
    public SRERole setServerGameTickEvent(BiConsumer<ServerPlayer, SREGameWorldComponent> event) {
        this.serverTickEvent = event;
        return this;
    };
    public void autoGameTickEvent(Player player, SREGameWorldComponent gameWorldComponent) {
        if (player instanceof ServerPlayer sl) {
            this.serverGameTickEvent(sl, gameWorldComponent);
        } else { this.clientGameTickEvent(player, gameWorldComponent); }
    }
    public void clientGameTickEvent(Player player, SREGameWorldComponent gameWorldComponent) {
        if (clientTickEvent != null)
            clientTickEvent.accept(player, gameWorldComponent);
        clientTick(player);
    }
    public void serverGameTickEvent(ServerPlayer player, SREGameWorldComponent gameWorldComponent) {
        if (serverTickEvent != null)
            serverTickEvent.accept(player, gameWorldComponent);
        serverTick(player);
    }
    public int getOccupiedRoleCount() { return this.occupiedRoleCount; }
    public enum SpecialMapRoleMap {
        ALL, QIYUCUN, BIGMAP, UNDERWATER, FLY, TRAP, CAN_JUMP, MEETING, MEETING_VOTE, MINIGAME_QUEST, MAP_STATUS_BAR, HORSE
    }
    public SpecialMapRoleMap getSpecialMapRole() { return this.specialMapRole; }
    public SRERole setSpecialMapRole(SpecialMapRoleMap specialMapRole) {
        this.specialMapRole = specialMapRole == null ? SpecialMapRoleMap.ALL : specialMapRole;
        return this;
    }
    public boolean isSpecialMapRole() { return this.specialMapRole != SpecialMapRoleMap.ALL; }
    public boolean isSpecialVigilante() { return this.specialVigilante && this.isVigilanteTeam(); }
    public SRERole setSpecialVigilante(boolean specialVigilante) {
        this.specialVigilante = specialVigilante;
        return this;
    }
    public SRERole setSpecialPolice(boolean specialVigilante) { return setSpecialVigilante(specialVigilante); }
    public boolean canRefreshableSpecialVigilante() { return this.isSpecialVigilante() && this.refreshableSpecialVigilante; }
    public int getRefreshableSpecialVigilanteChance() { return this.refreshableSpecialVigilanteChance; }
    public SRERole setRefreshableSpecialVigilante(int chance, boolean refreshable) {
        this.refreshableSpecialVigilanteChance = chance;
        this.refreshableSpecialVigilante = refreshable;
        return this;
    }
    public SRERole removeOpposingRole(SRERole... role) {
        for (var r : role) {
            if (r != null) { this.opposingRoles.remove(r); }
        }
        return this;
    }
    /** Explicit priority rules are directional. Pack incompatibilities apply in either order. */
    public boolean conflictsWith(SRERole other) {
        return other != null && other != this && (opposingRoles.contains(other)
                || RolePacks.incompatible(identifier(), other.identifier()));
    }
    public Set<SRERole> getOpposingRoles() {
        Set<SRERole> result = new HashSet<>(opposingRoles);
        if (!RolePacks.loaded()) return result;
        for (var role : RolePacks.view().values()) {
            if (conflictsWith(role)) result.add(role);
        }
        return result;
    }
    public SRERole addTwoWayOpposingRole(SRERole... role) {
        for (var r : role) {
            if (r != null) {
                this.addOpposingRole(r);
                r.addOpposingRole(this);
            }
        }
        return this;
    }
    public SRERole addOpposingRole(SRERole... role) {
        for (var r : role) {
            if (r != null) { this.opposingRoles.add(r); }
        }
        return this;
    }
    public SRERole setOpposingRoles(List<SRERole> roles) {
        this.opposingRoles.clear();
        this.opposingRoles.addAll(roles);
        return this;
    }
    public SRERole setOccupiedRoleCount(int occupiedRoleCount) {
        this.occupiedRoleCount = occupiedRoleCount;
        return this;
    }
    public SRERole setInstinctNightVision(boolean flag) {
        this.instinctNightVision = flag;
        return this;
    }
    public SRERole setCanUseInstinct(boolean flag) {
        this.canUseInstinct = flag;
        return this;
    }
    public SRERole setCanUseInstinctAndNightVision(boolean canUseInstinct) {
        this.canUseInstinct = canUseInstinct;
        this.instinctNightVision = canUseInstinct;
        return this;
    }
    public boolean haveInstinctNightVision() { return this.instinctNightVision; }
    public boolean canUseInstinct() { return this.canUseInstinct; }
    public SRERole setColor(int color) {
        this.color = color;
        return this;
    }
    public SRERole setIdentifier(ResourceLocation identifier) {
        this.identifier = identifier;
        return this;
    }
    public SRERole setInnocent(boolean innocent) {
        isInnocent = innocent;
        return this;
    }
    public SRERole setCanUseKiller(boolean canUseKiller) {
        this.canUseKiller = canUseKiller;
        if (this.passiveIncomeOverride == null) {
            this.canAutoAddMoney = this.canUseKiller || this.isVigilanteTeam;
        }
        return this;
    }
    public SRERole setMoodType(MoodType moodType) {
        this.moodType = moodType;
        return this;
    }
    public ToIntFunction<Player> getMaxSprintTimeSupplier() { return this.customSprintTimeGetter; }
    public SRERole setMaxSprintTime(ToIntFunction<Player> func) {
        this.customSprintTimeGetter = func;
        return this;
    }
    public SRERole setMaxSprintTime(int maxSprintTime) {
        this.maxSprintTime = maxSprintTime;
        return this;
    }
    public SRERole setCanSeeTime(boolean canSeeTime) {
        this.canSeeTime = canSeeTime;
        return this;
    }
    protected int color;
    protected boolean isInnocent;
    protected boolean canUseKiller;
    protected MoodType moodType;
    public boolean isAutoReset() { return autoReset; }
    public SRERole setAutoReset(boolean autoReset) {
        this.autoReset = autoReset;
        return this;
    }
    protected boolean isNeutrals = false;
    protected boolean autoReset = true;
    protected boolean ableToPickUpRevolver;
    protected boolean isNeutralForKiller = false;
    protected boolean isNeutralForInnocent = false;
    protected boolean canSeeTeammateKillerRole = true;
    protected boolean canUseSabotage = false;
    protected boolean canJumpManhole = false;
    protected boolean canAcrossFog = false;
    public boolean isNeutrals() { return this.isNeutrals; }
    public boolean isVigilanteTeam() { return isVigilanteTeam; }
    public boolean isNeutralForKiller() { return this.isNeutralForKiller; }
    public boolean getNeutralForKiller() { return this.isNeutralForKiller; }
    public boolean isNeutralForInnocent() { return this.isNeutralForInnocent; }
    /** Viewer permission for teammate membership, independent of seeing a teammate's actual role. */
    public boolean canIdentifyKillerTeammates() { return true; }
    public boolean canSeeTeammateKillerRole() { return this.canSeeTeammateKillerRole; }
    public SRERole setCanSeeTeammateKillerRole(boolean canSeeKiller) {
        this.canSeeTeammateKillerRole = canSeeKiller;
        return this;
    }
    public boolean canUseSabotage() { return this.canUseSabotage; }
    public SRERole setCanUseSabotage(boolean v) {
        this.canUseSabotage = v;
        return this;
    }
    public boolean canJumpManhole() { return this.canJumpManhole; }
    public SRERole setCanJumpManhole(boolean v) {
        this.canJumpManhole = v;
        return this;
    }
    public boolean canAcrossFog() { return this.canAcrossFog; }
    public SRERole setCanAcrossFog(boolean v) {
        this.canAcrossFog = v;
        return this;
    }
    public SRERole setNeutralForKiller(boolean forKiller) {
        this.isNeutralForKiller = forKiller;
        if (forKiller) { this.isNeutrals = true; }
        return this;
    }
    public SRERole setNeutralForInnocent(boolean forInnocent) {
        this.isNeutralForInnocent = forInnocent;
        if (forInnocent) { this.isNeutrals = true; }
        return this;
    }
    public SRERole setNeutrals(boolean neutrals) {
        this.isNeutrals = neutrals;
        return this;
    }
    public SRERole setVigilanteTeam(boolean vigilanteTeam) {
        isVigilanteTeam = vigilanteTeam;
        if (this.passiveIncomeOverride == null) {
            this.canAutoAddMoney = this.canUseKiller || this.isVigilanteTeam;
        }
        return this;
    }
    public boolean isCanSeeCoin() { return canSeeCoin; }
    public boolean isAbleToPickUpRevolver() { return ableToPickUpRevolver; }
    public SRERole setAbleToPickUpRevolver(boolean ableToPickUpRevolver) {
        this.ableToPickUpRevolver = ableToPickUpRevolver;
        return this;
    }
    public ComponentKey<? extends RoleComponent> getComponentKey() { return componentKey; }
    public SparseRoleSlotKey<? extends org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent> getSparseSlotKey() {
        return sparseSlotKey;
    }
    public SRERole setComponentKey(ComponentKey<? extends RoleComponent> componentKey) {
        this.componentKey = componentKey;
        TMMRoles.addRoleComponents(componentKey);
        return this;
    }
    public SRERole setComponentKey(SparseRoleSlotKey<? extends org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent> sparseSlotKey) {
        this.sparseSlotKey = sparseSlotKey;
        TMMRoles.addRoleComponents(sparseSlotKey);
        return this;
    }
    protected boolean isVigilanteTeam;
    public int getColor() { return io.wifi.starrailexpress.api.registry.RoleAssets.color(identifier(), color); }
    public boolean isCanUseKiller() { return canUseKiller; }
    public boolean isCanSeeTime() { return canSeeTime; }
    @Environment(EnvType.CLIENT)
    public SRERole setAddChild(Consumer<LimitedInventoryScreen> addChild) {
        this.addChild = addChild;
        return this;
    }
    @Environment(EnvType.CLIENT)
    public void addChild(LimitedInventoryScreen screen) {
        Consumer<LimitedInventoryScreen> consumer = getAddChild();
        if (consumer != null) { consumer.accept(screen); }
    }
    public boolean allowDeath(Player victim, @Nullable Player killer, ResourceLocation deathReason, boolean spawnBody) {
        return true;
    }
    public boolean afterShieldAllowDeath(Player victim, @Nullable Player killer, ResourceLocation deathReason,
            boolean spawnBody) { return true; }
    public void onDeath(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason,
            boolean forceDeath) { return; }
    public void onDeathWithBody(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason,
            PlayerBodyEntity playerBodyEntity) { return; }
    public void onKill(Player victim, boolean spawnBody, @Nullable Player killer, ResourceLocation deathReason) { return; }
    public void onPsychoStart(Player player, SREPlayerPsychoComponent psychoComponent) { return; }
    public void onPsychoOver(Player player, SREPlayerPsychoComponent psychoComponent) { return; }
    protected void giveGeneralTaskAwards(Player player, String quest) {
        if (taskRewardCount > 0 && !taskRewardItems.isEmpty()) {
            UUID uuid = player.getUUID();
            int count = getTaskCount(uuid, identifier) + 1;
            taskRewardCounts.computeIfAbsent(uuid, k -> new HashMap<>()).put(identifier, count);
            if (taskRewardMaxTriggers < 0) {
                if (count >= taskRewardCount) {
                    giveTaskRewardItems(player);
                    taskRewardCounts.computeIfAbsent(uuid, k -> new HashMap<>()).put(identifier, 0);
                }
            } else {
                int triggered = 0;
                for (int i = 1; i <= taskRewardMaxTriggers; i++) {
                    if (hasTaskRewardTriggered(uuid, identifier, i))
                        triggered++;
                }
                if (count >= taskRewardCount && triggered < taskRewardMaxTriggers) {
                    int nextTrigger = triggered + 1;
                    markTaskRewardTriggered(uuid, identifier, nextTrigger);
                    giveTaskRewardItems(player);
                    taskRewardCounts.computeIfAbsent(uuid, k -> new HashMap<>()).put(identifier, 0);
                }
            }
        }
    }
    public void onFinishQuest(Player player, String quest) { giveGeneralTaskAwards(player, quest); }
    private void giveTaskRewardItems(Player player) {
        for (ItemStack item : taskRewardItems) { player.addItem(item.copy()); }
        if (!taskRewardSilent && player instanceof ServerPlayer sp) {
            sp.displayClientMessage(net.minecraft.network.chat.Component.translatable(taskRewardMessageKey)
                            .withStyle(net.minecraft.ChatFormatting.GOLD), true);
        }
    }
    public InteractionResult onPickUpItem(Player player, ItemStack item) { return InteractionResult.PASS; }
    public Predicate<Item> cantPickupItem(Player player) { return a -> false; }
    public void serverTick(ServerPlayer player) {
    }
    public void clientTick(Player player) {
    }
    public InteractionResult rightClickEntity(Player player, Entity victim) { return InteractionResult.PASS; }
    public InteractionResult leftClickEntity(Player player, Entity victim) { return InteractionResult.PASS; }
    @Nullable
    public List<ShopEntry> getShopEntries() { return RoleCatalog.active().shop(this); }
    public boolean onUseGun(Player player) { return true; }
    public boolean onUseDerringer(Player player) { return true; }
    public boolean onGunHit(Player killer, Player victim) { return true; }
    public boolean onUseKnife(Player player) { return true; }
    public boolean onUseKnifeHit(Player player, Player target) { return true; }
    public List<ItemStack> getDefaultItems() {
        var items = RoleCatalog.active().initialItems(this, null);
        return items == null ? new ArrayList<>() : items;
    }
    public void onInit(MinecraftServer server, ServerPlayer serverPlayer) { clearTaskRewardTracking(serverPlayer.getUUID()); }
    public static SREAbilityPlayerComponent getAbilityComponent(Player player) {
        return SREAbilityPlayerComponent.KEY.get(player);
    }
    public boolean onAbilityUse(ServerPlayer player) { return false; }
    public SkillExecutionService.Result onAbilityUseResult(ServerPlayer player) {
        return onAbilityUse(player) ? SkillExecutionService.Result.SUCCESS : SkillExecutionService.Result.UNHANDLED;
    }
    public InteractionResultHolder<ItemStack> onItemUse(Player player, Level world, InteractionHand hand) {
        return InteractionResultHolder.pass(ItemStack.EMPTY);
    }
    public InteractionResult onUseBlock(Player player, Level world, InteractionHand hand, BlockHitResult hitResult) {
        return InteractionResult.PASS;
    }
    protected ComponentKey<? extends RoleComponent> componentKey;
    protected SparseRoleSlotKey<? extends org.ladysnake.cca.api.v3.component.sync.AutoSyncedComponent> sparseSlotKey;
    protected int maxSprintTime;
    protected ToIntFunction<Player> customSprintTimeGetter = null;
    protected boolean canSeeTime;
    protected boolean isOtherModeRole = false;
    @SuppressWarnings("unchecked")
    @Environment(EnvType.CLIENT)
    public Consumer<LimitedInventoryScreen> getAddChild() { return (Consumer<LimitedInventoryScreen>) addChild; }
    private transient Object addChild;
    protected boolean canAutoAddMoney = false;
    private @Nullable Boolean passiveIncomeOverride = null;
    protected boolean bodyKillerVisibility = false;
    public ArrayList<String> defaultSpawnMaps = new ArrayList<>();
    protected boolean bodyNameVisibility = false;
    protected Color moodColor = null;
    public SRERole setCanSeeBodyName(boolean flag) {
        this.bodyNameVisibility = flag;
        return this;
    }
    public SRERole setCanSeeBodyKiller(boolean flag) {
        this.bodyKillerVisibility = flag;
        return this;
    }
    public SRERole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller, MoodType moodType,
            int maxSprintTime, boolean canSeeTime) {
        this.identifier = identifier;
        this.color = color;
        this.isInnocent = isInnocent;
        this.ableToPickUpRevolver = isInnocent;
        this.canUseKiller = canUseKiller;
        this.moodType = moodType;
        this.maxSprintTime = maxSprintTime;
        this.canSeeTime = canSeeTime;
        this.canUseInstinct = this.canUseKiller;
        this.instinctNightVision = this.canUseInstinct;
        this.canEarnKillerCoinAwardsFromKills = this.canUseKiller && !this.isInnocent && !this.isNeutrals;
        this.canBeXiaonao = this.canUseKiller || !this.isInnocent || this.isNeutrals;
        this.canXiaonao = this.canUseKiller || !this.isInnocent || this.isNeutrals;
    }
    public SRERole setCanAutoAddMoney(boolean bl) {
        this.canAutoAddMoney = bl;
        this.passiveIncomeOverride = bl;
        return this;
    }
    public SRERole setCanHavePassiveIncome(boolean bl) {
        return setCanAutoAddMoney(bl);
    }
    public SRERole setPassiveIncome(boolean bl) {
        return setCanAutoAddMoney(bl);
    }
    @Environment(EnvType.CLIENT)
    public SRERole addChild(Consumer<LimitedInventoryScreen> addChild) {
        this.addChild = addChild;
        return this;
    }
    @Override public ResourceLocation identifier() { return identifier; }
    @Override public int color() { return color; }
    public boolean isInnocent() { return isInnocent; }
    public boolean canUseKiller() { return canUseKiller; }
    public MoodType getMoodType() { return moodType; }
    public int getMaxSprintTime(Player player) {
        if (player != null && SREGameWorldComponent.KEY.get(player.level()).isConverted(player.getUUID())) return Integer.MAX_VALUE;
        if (this.customSprintTimeGetter != null) { return this.customSprintTimeGetter.applyAsInt(player); }
        return maxSprintTime;
    }
    public int getMaxSprintTime() { return maxSprintTime; }
    public boolean canSeeTime() { return canSeeTime; }
    public boolean canPickUpRevolver() { return this.ableToPickUpRevolver; }
    public SRERole setCanSeeCoin(boolean able) {
        this.canSeeCoin = able;
        return this;
    }
    public boolean canSeeCoin() { return this.canSeeCoin; }
    public SRERole setCanUseSkillWhileSpectator(boolean able) {
        this.canUseSkillWhileSpectator = able;
        return this;
    }
    public boolean canUseSkillWhileSpectator() { return this.canUseSkillWhileSpectator; }
    public SRERole setCanPickUpRevolver(boolean able) {
        this.ableToPickUpRevolver = able;
        return this;
    }
    public boolean isGambler() { return false; }
    public boolean canAutoAddMoney() {
        if (this.passiveIncomeOverride != null) {
            return this.passiveIncomeOverride;
        }
        return this.canUseKiller || this.isVigilanteTeam;
    }
    public boolean isPassiveIncomeDisabled() { return Boolean.FALSE.equals(this.passiveIncomeOverride); }
    public int getRoundMaxCount(ServerLevel serverLevel, SREGameWorldComponent gameWorldComponent,
            List<ServerPlayer> players, String mapName) {
        if (spawnInfo.maxSpawn == -1)
            return -1;
        int minPlayer = this.spawnInfo.minEnabledPlayer;
        if (minPlayer >= 0) {
            int playerCount = players.size();
            if (playerCount < minPlayer) { return 0; }
        }
        int maxPlayer = this.spawnInfo.maxEnabledPlayer;
        if (maxPlayer >= 0) {
            int playerCount = players.size();
            if (playerCount > maxPlayer) { return 0; }
        }
        int chance = this.spawnInfo.enableChance;
        if (chance >= 0) {
            int nchance = random.nextInt(0, 10000);
            if (nchance >= chance) { return 0; }
        }
        if (!this.spawnInfo.map.isEmpty()) {
            if (!this.spawnInfo.map.contains(mapName)) { return 0; }
        }
        return this.spawnInfo.maxSpawn;
    }
    public SRERole setDefaultMax(int count) {
        defaultMaxCount = count;
        this.spawnInfo.maxSpawn = count;
        return this;
    };
    public SRERole addDefaultSpawnMaps(String... maps) {
        return this.setDefaultSpawnMaps(maps);
    };
    public SRERole setDefaultSpawnMaps(String... maps) {
        for (String s : maps) { this.defaultSpawnMaps.add(s); }
        this.spawnInfo.addMaps(maps);
        return this;
    };
    public SRERole setDefaultEnableMaxPlayerCount(int count) {
        defaultEnableMaxPlayerCount = count;
        this.spawnInfo.maxEnabledPlayer = count;
        return this;
    };
    public SRERole setDefaultEnableNeededPlayerCount(int count) {
        defaultEnableNeedPlayerCount = count;
        this.spawnInfo.minEnabledPlayer = count;
        return this;
    };
    public SRERole setHiddenForRoleRotation(boolean flag) {
        if (flag)
            this.addFlag("inner.role_rotation.hidden");
        else
            this.removeFlag("inner.role_rotation.hidden");
        return this;
    }
    public SRERole setSpawnInfo(Function<SpawnInfo, SpawnInfo> func) {
        this.spawnInfo = func.apply(this.spawnInfo);
        return this;
    }
    public SRERole setSpawnInfo(SpawnInfo spinfo) {
        this.spawnInfo = spinfo;
        return this;
    }
    public SRERole setDefaultEnableChance(int chance) {
        defaultEnableChance = chance;
        this.spawnInfo.enableChance = chance;
        return this;
    };
    public boolean onPsychoGiveItem(Player player, SREPlayerPsychoComponent srePlayerPsychoComponent) {
        return RoleUtils.insertStackInFreeSlot(player, new ItemStack(this.getPsychoItem()));
    }
    public Item getPsychoItem() {
        return TMMItems.BAT;
    };
    public ResourceLocation getNormalSkin(Player player, boolean isSlim) {
        return RoleCatalog.active().skin(this, player, false, isSlim);
    };
    public ResourceLocation getPsychoSkin(Player player, boolean isSlim) {
        var override = RoleCatalog.active().skin(this, player, true, isSlim);
        if (override != null) return override;
        String suffix = isSlim ? "_thin" : "";
        ResourceLocation texture = SRE.watheId("textures/entity/psycho" + suffix + ".png");
        return texture;
    }
    public boolean hasCustomPsychoSkin() {
        return false;
    }
    public int getRoleType() { return PlayerRoleWeightManager.getRoleType(this); }
    public boolean canSeeBodyName() {
        return this.bodyNameVisibility;
    };
    public boolean canSeeBodyKiller() {
        return this.bodyKillerVisibility;
    };
    public boolean isOtherModeRole() { return this.isOtherModeRole; }
    public SRERole setOtherModeRole(boolean isOtherModeRole) {
        this.isOtherModeRole = isOtherModeRole;
        if (isOtherModeRole) {
            this.addFlag("inner.other_gamemode");
        } else {
            this.removeFlag("inner.other_gamemode");
        }
        return this;
    }
    public void onClosedPlayerBodyChest(Player player, PlayerBodyEntity corpseEntity, PlayerBodyEntityContainer container) {
    }
    public boolean canGetBodyContent(int slotId, int button, ClickType clickType, Player player,
            PlayerBodyEntityContainer container, int rows, NonNullList<Slot> slots) { return canGetBodyItems(player); }
    public void startOpenPlayerBody(Player player) {
    }
    public void stopOpenPlayerBody(Player player) {
    }
    public boolean canTakePlayerBodyItem(Player player, Container container, int slot, ItemStack stack) {
        return canGetBodyItems(player);
    }
    public boolean playerBodyQuickMoveStack(Player player, int index) { return true; }
    public InteractionResult onDropItem(Player player, ItemStack item) { return InteractionResult.PASS; }
    @Override public Component getName() {
        var override = RoleCatalog.active().displayName(this);
        if (override != null) return override;
        String translationKey = io.wifi.starrailexpress.api.registry.RoleAssets.key(identifier(), "name");
        return Component.translatable(translationKey);
    }
    @Override public Component getDescription() {
        var id = this.identifier();
        String path = io.wifi.starrailexpress.api.registry.RoleAssets.key(id, "intro");
        Component base = Language.getInstance().has(path) ? Component.translatable(path)
                : Component.translatable("info.screen.role.desc.error", path);
        return RoleCatalog.active().description(this, base, false);
    }
    @Override public boolean hasSimpleDescription() {
        if (RoleCatalog.active().hasSimpleDescription(this)) return true;
        var id = this.identifier();
        String path = "info.screen.roleid." + id.getPath() + ".simple";
        if (!Language.getInstance().has(path)) { return false; }
        return true;
    }
    public Component getSimpleDescription() {
        var id = this.identifier();
        String path = "info.screen.roleid." + id.getPath() + ".simple";
        Component base = !Language.getInstance().has(path) || Language.getInstance().getOrDefault(path, "").isEmpty()
                ? getDescription() : Component.translatable(path);
        return RoleCatalog.active().description(this, base, true);
    }
    public boolean hasOccupationRole() { return !this.occupationRoles.isEmpty(); }
    public boolean hasOccupationedRole() { return !this.occupationedRoles.isEmpty(); }
    public ArrayList<SRERole> getoccupationRoles() { return new ArrayList<>(this.occupationRoles); }
    public Component getGoal() { return Component.translatable("announcement.star.goals." + this.identifier().getPath()); }
    public SRERole setMoodColor(Color color) {
        this.moodColor = color;
        return this;
    }
    public SRERole setMoodColor(Function<SRERole, Color> func) {
        this.moodColor = func.apply(this);
        return this;
    }
    public InstinctType getToggledOffInstinctType() { return toggledOffInstinctType; }
    public InstinctType getToggledOffBeSeenInstinctType() { return toggledOffBeSeenInstinctType; }
    public InstinctType getToggledOnInstinctType() { return toggledOnInstinctType; }
    public InstinctType getToggledOnBeSeenInstinctType() { return toggledOnBeSeenInstinctType; }
    public SRERole setToggledOffInstinctType(@NotNull InstinctType type) {
        this.toggledOffInstinctType = type;
        return this;
    }
    public SRERole setToggledOnInstinctType(@NotNull InstinctType type) {
        this.toggledOnInstinctType = type;
        return this;
    }
    public SRERole setInstinctType(@NotNull InstinctType off, @NotNull InstinctType on) {
        this.toggledOffInstinctType = off;
        this.toggledOnInstinctType = on;
        return this;
    }
    public SRERole setAllInstinctType(@NotNull InstinctType type) {
        this.toggledOffInstinctType = type;
        this.toggledOnInstinctType = type;
        return this;
    }
    public SRERole setAllBeSeenInstinctType(@NotNull InstinctType type) {
        this.toggledOffBeSeenInstinctType = type;
        this.toggledOnBeSeenInstinctType = type;
        return this;
    }
    public SRERole setBeSeenInstinctType(@NotNull InstinctType off, @NotNull InstinctType on) {
        this.toggledOffBeSeenInstinctType = off;
        this.toggledOnBeSeenInstinctType = on;
        return this;
    }
    public SRERole setToggledOffBeSeenInstinctType(@NotNull InstinctType type) {
        this.toggledOffBeSeenInstinctType = type;
        return this;
    }
    public SRERole setToggledOnBeSeenInstinctType(@NotNull InstinctType type) {
        this.toggledOnBeSeenInstinctType = type;
        return this;
    }
    public SRERole setEnvironmentalImmunity(boolean immune) {
        this.environmentalImmunity = immune;
        return this;
    }
    public boolean hasEnvironmentalImmunity() { return environmentalImmunity; }
    public SRERole setCanKillWithBowAndCrossbow(boolean can) {
        this.canKillWithBowAndCrossbow = can;
        return this;
    }
    public boolean canKillWithBowAndCrossbow() { return canKillWithBowAndCrossbow; }
    public SRERole setCannotKnifeLeftClick(boolean cannot) {
        this.cannotKnifeLeftClick = cannot;
        return this;
    }
    public boolean cannotKnifeLeftClick() { return cannotKnifeLeftClick; }
    public SRERole setCanKillWithTrident(boolean can) {
        this.canKillWithTrident = can;
        return this;
    }
    public boolean canKillWithTrident() { return canKillWithTrident; }
    public SRERole setCanUseSpVanillaWeapon(boolean can) {
        this.canUseSpVanillaWeapon = can;
        return this;
    }
    public boolean canUseSpVanillaWeapon() { return canUseSpVanillaWeapon; }
    protected int taskRewardCount = 0;
    protected final List<ItemStack> taskRewardItems = new ArrayList<>();
    protected int taskRewardMaxTriggers = 1;
    protected String taskRewardMessageKey = "message.sre.task_reward_received";
    protected boolean taskRewardSilent = false;
    public SRERole setTaskReward(int taskCount, int maxTriggers, ItemStack... items) {
        this.taskRewardCount = taskCount;
        this.taskRewardMaxTriggers = maxTriggers;
        this.taskRewardItems.clear();
        for (ItemStack item : items) {
            if (item != null && !item.isEmpty())
                this.taskRewardItems.add(item.copy());
        }
        return this;
    }
    public SRERole setTaskRewardMessage(String translationKey) {
        this.taskRewardMessageKey = translationKey;
        return this;
    }
    public SRERole setTaskRewardSilent(boolean silent) {
        this.taskRewardSilent = silent;
        return this;
    }
    public int getTaskRewardCount() { return taskRewardCount; }
    public List<ItemStack> getTaskRewardItems() { return Collections.unmodifiableList(taskRewardItems); }
    public int getTaskRewardMaxTriggers() { return taskRewardMaxTriggers; }
    public boolean hasReceivedTaskReward(UUID playerUuid) {
        for (int i = 1; i <= taskRewardMaxTriggers; i++) {
            if (hasTaskRewardTriggered(playerUuid, identifier, i))
                return true;
        }
        return false;
    }
    protected boolean killerTeammateVisibilityOverride = false;
    protected boolean canBeSeenAsKillerTeammate = true;
    public SRERole setKillerTeammateScreenVisibility(boolean enabled, boolean canBeSeen) {
        this.killerTeammateVisibilityOverride = enabled;
        this.canBeSeenAsKillerTeammate = canBeSeen;
        return this;
    }
    public boolean hasKillerTeammateVisibilityOverride() { return killerTeammateVisibilityOverride; }
    public boolean canBeSeenAsKillerTeammate() { return canBeSeenAsKillerTeammate; }
    public boolean isVisibleKillerTeammate() {
        return hasKillerTeammateVisibilityOverride() ? canBeSeenAsKillerTeammate()
                : isKillerTeam() || isKiller() || isNeutralForKiller();
    }
    protected boolean hideRoleInfoWhenSeen = false;
    public SRERole setHideRoleInfoWhenSeen(boolean hide) {
        this.hideRoleInfoWhenSeen = hide;
        return this;
    }
    public boolean isHideRoleInfoWhenSeen() { return hideRoleInfoWhenSeen; }
    protected boolean noCoinSystem = false;
    public SRERole setNoCoinSystem(boolean noCoin) {
        this.noCoinSystem = noCoin;
        return this;
    }
    public boolean hasNoCoinSystem() { return noCoinSystem; }
    protected boolean fallDamageImmune = false;
    public SRERole setFallDamageImmune(boolean immune) {
        this.fallDamageImmune = immune;
        return this;
    }
    public boolean isFallDamageImmune() { return fallDamageImmune; }
    protected boolean darknessImmune = false;
    public SRERole setDarknessImmune(boolean immune) {
        this.darknessImmune = immune;
        return this;
    }
    public boolean isDarknessImmune() { return darknessImmune; }
    public SRERole setCanEarnKillerCoinAwardsFromKills(boolean canEarn) {
        this.canEarnKillerCoinAwardsFromKills = canEarn;
        this.canEarnKillerCoinAwardsFromKillsOverride = true;
        return this;
    }
    public boolean canEarnKillerCoinAwardsFromKills() {
        if (this.canEarnKillerCoinAwardsFromKillsOverride) {
            return this.canEarnKillerCoinAwardsFromKills;
        }
        return this.canUseKiller() && !this.isInnocent() && !this.isNeutrals();
    }
    public SRERole setKillExtraCoinAwards(int coin) {
        this.killCoin = coin;
        return this;
    }
    public int getKillCoinExtraAwards() { return killCoin; }
    public void grantKillCoin(Player killer) {
        if (killCoin > 0) { SREPlayerShopComponent.KEY.get(killer).award(killCoin, LedgerCategory.KILL_BOUNTY); }
    }
    protected int initialCoinCount = -1;
    public SRERole setInitialCoinCount(int coins) {
        this.initialCoinCount = coins;
        return this;
    }
    public int getInitialCoinCount() { return initialCoinCount; }

    /** Undo pack materialization without calling a provider's possibly failing setters again. */
    public final Runnable checkpointPackDefaults() {
        int max = defaultMaxCount, minimum = defaultEnableNeedPlayerCount, coins = initialCoinCount;
        int configuredMax = spawnInfo.maxSpawn, configuredMin = spawnInfo.minEnabledPlayer;
        boolean innocent = isInnocent, killer = canUseKiller, vigilante = isVigilanteTeam;
        boolean neutral = isNeutrals, forKiller = isNeutralForKiller, forInnocent = isNeutralForInnocent;
        boolean autoMoney = canAutoAddMoney;
        return () -> {
            defaultMaxCount = max;
            defaultEnableNeedPlayerCount = minimum;
            initialCoinCount = coins;
            spawnInfo.maxSpawn = configuredMax;
            spawnInfo.minEnabledPlayer = configuredMin;
            isInnocent = innocent;
            canUseKiller = killer;
            isVigilanteTeam = vigilante;
            isNeutrals = neutral;
            isNeutralForKiller = forKiller;
            isNeutralForInnocent = forInnocent;
            canAutoAddMoney = autoMoney;
        };
    }
    public enum MoodType {
        NONE, REAL, FAKE
    }
    public void onDrink(Player p, ItemStack item) {
    }
    public void onEat(Player p, ItemStack item) {
    }
    public boolean canBeXiaonao(Player victim, Player killer, ResourceLocation deathReason) {
        if (victim != null && SREGameWorldComponent.KEY.get(victim.level()).isConverted(victim.getUUID())) return true;
        if (this.canBeXiaonaoOverride) {
            return this.canBeXiaonao;
        }
        return this.canUseKiller() || !this.isInnocent() || this.isNeutrals();
    }
    public boolean canXiaonao(Player victim, Player killer, ResourceLocation deathReason) {
        if (killer != null && SREGameWorldComponent.KEY.get(killer.level()).isConverted(killer.getUUID())) return true;
        if (this.canXiaonaoOverride) {
            return this.canXiaonao;
        }
        return this.canUseKiller() || !this.isInnocent() || this.isNeutrals();
    }
    public SRERole setCanXiaonao(boolean flag) {
        canXiaonao = flag;
        canXiaonaoOverride = true;
        return this;
    }
    public SRERole setCanBeXiaonao(boolean flag) {
        canBeXiaonao = flag;
        canBeXiaonaoOverride = true;
        return this;
    }
    public boolean winWithKiller() { return SREGameWorldComponent.isKillerTeamRoleStatic(this) && !this.isInnocent(); }
    public boolean winWithInnocent() { return this.isNeutralForInnocent() || this.isInnocent(); }
    public boolean canIncreaseSurvivingInnocents() { return isInnocent(); }
    public boolean canIncreaseSurvivingKillers() { return isKiller(); }
}
