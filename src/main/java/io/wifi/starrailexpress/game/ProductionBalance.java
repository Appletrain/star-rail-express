package io.wifi.starrailexpress.game;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;

import io.wifi.starrailexpress.SREConfig;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.contract.match.RoleBalancePreset;
import io.wifi.starrailexpress.contract.match.RoleBalancePreset.Role;
import net.fabricmc.fabric.api.util.TriState;
import io.wifi.starrailexpress.util.TrueFalseResult;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.game.roles.killer.executioner.ExecutionerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.executioner.ShootingFrenzyPlayerComponent;

/** A preset is selected once together with the role catalog, including on an integrated server. */
public final class ProductionBalance {
    private ProductionBalance() {}
    private static volatile RoleBalancePreset preset;
    public static boolean enabled() {
        return SREConfig.instance().balanceProfile == SREConfig.BalanceProfile.PRODUCTION_V5;
    }
    public static synchronized void install(RoleBalancePreset value) {
        if (preset != null && preset != value) throw new IllegalStateException("Duplicate role balance preset");
        preset = java.util.Objects.requireNonNull(value);
    }
    public static RoleBalancePreset preset() { return preset; }
    public static boolean assigned(Player player, Role role) {
        return preset != null && player != null && preset.assigned(player, role);
    }
    public static boolean active(Player player, Role role) {
        if (preset == null || !(player instanceof ServerPlayer)) return false;
        var game = SREGameWorldComponent.KEY.getNullable(player.level());
        return game != null && game.isRunning() && assigned(player, role);
    }
    public static boolean stalkerAttack(ServerPlayer player, Entity target) {
        return active(player, Role.STALKER) && preset.stalkerAttack(player, target);
    }
    public static boolean contractAttack(Player killer, Player victim) {
        return active(killer, Role.MERCENARY) && preset.contractAttack(killer, victim);
    }
    public static boolean frenzy(Player shooter) {
        if (!active(shooter, Role.EXECUTIONER) || !GameUtils.isPlayerAliveAndSurvival(shooter)) return false;
        var nativeState = ShootingFrenzyPlayerComponent.KEY.peek(shooter);
        var psycho = SREPlayerPsychoComponent.KEY.getNullable(shooter);
        return (nativeState != null && nativeState.inFrenzy) || (psycho != null && psycho.getPsychoTicks() > 0);
    }
    public static boolean executionTarget(Player shooter, Player victim) {
        if (!active(shooter, Role.EXECUTIONER)) return false;
        var state = ExecutionerPlayerComponent.KEY.peek(shooter);
        return victim != null && state != null && victim.getUUID().equals(state.target);
    }
    public static void checkGunDropProvider() {
        if (enabled() && (preset == null || !preset.providesGunDropRule())) {
            io.wifi.starrailexpress.SRE.LOGGER.error("PRODUCTION_V5 missing executioner gun drop rule. "
                    + "Install or update vanilla_override, or restart with CLASSIC. Keeping legacy behavior.");
        }
    }

    private static TrueFalseResult legacyGunDrop(boolean target, boolean inFrenzy) {
        return target || inFrenzy ? TrueFalseResult.FALSE : TrueFalseResult.TRUE;
    }

    public static TrueFalseResult gunDrop(Player shooter, Player victim, TrueFalseResult fallback) {
        if (!active(shooter, Role.EXECUTIONER)) return fallback;
        boolean target = executionTarget(shooter, victim);
        boolean inFrenzy = frenzy(shooter);
        if (!preset.providesGunDropRule() || Boolean.getBoolean("starrailexpress.legacyGunDrop")) {
            return legacyGunDrop(target, inFrenzy);
        }
        var original = switch (fallback) {
            case TRUE -> TriState.TRUE;
            case FALSE -> TriState.FALSE;
            case PASS -> TriState.DEFAULT;
        };
        return switch (preset.decideGunDrop(victim != null, target, inFrenzy, original)) {
            case TRUE -> TrueFalseResult.TRUE;
            case FALSE -> TrueFalseResult.FALSE;
            case DEFAULT -> TrueFalseResult.PASS;
        };
    }
    static int examFeeFor(boolean modified, @org.jetbrains.annotations.Nullable io.wifi.starrailexpress.api.SRERole role, boolean converted) {
        if (!modified) return 100;
        boolean killerSide = converted || (role != null && role.isKillerTeam());
        return killerSide ? 50 : 200;
    }

    public static boolean payExamFee(Player student, Player examiner, boolean allowClassic) {
        boolean modified = preset != null && preset.activeExampler(student, examiner);
        if (!modified && !allowClassic) return false;
        var shop = SREPlayerShopComponent.KEY.getNullable(student);
        var game = SREGameWorldComponent.KEY.get(student.level());
        int fee = examFeeFor(modified, game.getRole(student), game.isConverted(student.getUUID()));
        if (shop == null || shop.balance < fee) return false;
        shop.award(-fee, LedgerCategory.MODIFIER_EFFECT);
        student.displayClientMessage(Component.translatable("message.exampler.xiaozai", fee)
                .withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD), true);
        return true;
    }
}
