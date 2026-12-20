// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;

import io.wifi.starrailexpress.internal.BuiltinSeatHooks;

import io.wifi.starrailexpress.contract.client.PlayerSeat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import io.wifi.starrailexpress.api.CoinDisplayApi;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import org.agmas.noellesroles.client.widget.AmonPlayerWidget;
import org.agmas.noellesroles.client.widget.BodymakerDeathReasonWidget;
import org.agmas.noellesroles.client.widget.BodymakerPlayerWidget;
import org.agmas.noellesroles.client.widget.ExamplerPlayerWidget;
import org.agmas.noellesroles.client.widget.ExecutionerPlayerWidget;
import org.agmas.noellesroles.client.widget.LengxiaoPlayerWidget;
import org.agmas.noellesroles.client.widget.ManipulatorPlayerWidget;
import org.agmas.noellesroles.client.widget.MorphlingPlayerWidget;
import org.agmas.noellesroles.client.widget.PartyKillerPlayerWidget;
import org.agmas.noellesroles.client.widget.ShikieikiPlayerWidget;
import org.agmas.noellesroles.client.widget.SilencerPlayerWidget;
import org.agmas.noellesroles.client.widget.SwapperPlayerWidget;
import org.agmas.noellesroles.client.widget.VoodooPlayerWidget;
import org.agmas.noellesroles.client.widget.WarlockDomainWidget;
import org.agmas.noellesroles.client.widget.WizardShieldWidget;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.game.roles.innocence.voodoo.VoodooPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.executioner.ExecutionerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.silencer.SilencerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.warlock.WarlockPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.wizard.WizardPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.amon.AmonPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.mortician.MorticianBodyMakerPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.jetbrains.annotations.Nullable;
import java.util.UUID;
import java.util.function.Predicate;

/** Project native target widgets into the visible client's seat data without handling input. */
@Environment(EnvType.CLIENT)
final class NativeRoleSeats implements BuiltinSeatHooks {

    @Override
    public PlayerSeat.Kind kind(Object btn) {
        if (btn instanceof BodymakerDeathReasonWidget) return PlayerSeat.Kind.DEATH_REASON;
        if (btn instanceof ExecutionerPlayerWidget) return PlayerSeat.Kind.EXECUTION_TARGET;
        return btn instanceof MorphlingPlayerWidget
                || btn instanceof SilencerPlayerWidget
                || btn instanceof SwapperPlayerWidget
                || btn instanceof VoodooPlayerWidget
                || btn instanceof LengxiaoPlayerWidget
                || btn instanceof BodymakerPlayerWidget
                || btn instanceof AmonPlayerWidget
                || btn instanceof ExamplerPlayerWidget
                || btn instanceof ManipulatorPlayerWidget
                || btn instanceof PartyKillerPlayerWidget
                || btn instanceof ShikieikiPlayerWidget
                || btn instanceof WarlockDomainWidget
                || btn instanceof WizardShieldWidget ? PlayerSeat.Kind.PLAYER : PlayerSeat.Kind.UNKNOWN;
    }

    @Override
    public @Nullable PlayerSeat.View inspect(Button widget, @Nullable AbstractClientPlayer self,
                                                    Predicate<UUID> resting) {
        if (widget instanceof BodymakerDeathReasonWidget dr) {
            String key = "death_reason." + dr.deathReasonId.replace(':', '.');
            Component label = Component.translatable(key);
            return new PlayerSeat.Plaque(null, dr.deathReasonStack, label.getString(), label, !dr.active);
        }
        if (widget instanceof ExecutionerPlayerWidget ex) {
            ExecutionerPlayerComponent exComp = self != null ? ExecutionerPlayerComponent.KEY.getNullable(self) : null;
            boolean alreadySelected = exComp != null && exComp.targetSelected;
            return new PlayerSeat.Plaque(ex.targetCandidate.getSkin().texture(), null,
                    ex.targetCandidate.getName().getString(), null, alreadySelected);
        }
        if (widget instanceof MorphlingPlayerWidget mw && self != null) {
            MorphlingPlayerComponent mComp = MorphlingPlayerComponent.KEY.getNullable(self);
            int ticks = mComp != null ? mComp.getMorphTicks() : 0;
            boolean safe = self.hasEffect(ModEffects.SAFE_TIME);
            int cdSec = ticks < 0 ? (-ticks / 20) : 0;
            return new PlayerSeat.Target(mw.disguiseTarget, mw.seatLabel(),
                    false, false, cdSec, 0, ticks != 0 || safe, null);
        }
        if (widget instanceof SilencerPlayerWidget sw && self != null) {
            SilencerPlayerComponent comp = SilencerPlayerComponent.KEY.getNullable(self);
            int cdSec = comp != null && comp.skillCooldownTicks < 0 ? (-comp.skillCooldownTicks / 20) : 0;
            boolean dimmed = comp == null || comp.skillCooldownTicks != 0 || comp.phase != 0;
            return new PlayerSeat.Target(sw.skillTarget, sw.seatLabel(),
                    false, false, cdSec, 0, dimmed, null);
        }
        if (widget instanceof SwapperPlayerWidget swp && self != null) {
            SREAbilityPlayerComponent ab = SREAbilityPlayerComponent.KEY.getNullable(self);
            int cdSec = ab != null && ab.cooldown > 0 ? ab.cooldown / 20 : 0;
            boolean pickedFirst = SwapperPlayerWidget.playerChoiceOne != null
                    && SwapperPlayerWidget.playerChoiceOne.equals(swp.disguiseTarget.getProfile().getId());
            boolean dimmed = (ab != null && ab.cooldown > 0) || self.hasEffect(ModEffects.SAFE_TIME);
            return new PlayerSeat.Target(swp.disguiseTarget, swp.seatLabel(),
                    false, pickedFirst, cdSec, 0, dimmed, null);
        }
        if (widget instanceof VoodooPlayerWidget vw && self != null) {
            VoodooPlayerComponent vc = VoodooPlayerComponent.KEY.getNullable(self);
            SREAbilityPlayerComponent ab = SREAbilityPlayerComponent.KEY.getNullable(self);
            int cdSec = ab != null && ab.cooldown > 0 ? ab.cooldown / 20 : 0;
            boolean selected = vc != null && vc.target != null && vc.target.equals(vw.targetUUID);
            boolean dimmed = (ab != null && ab.cooldown > 0) || self.hasEffect(ModEffects.SAFE_TIME);
            return new PlayerSeat.Target(vw.targetPlayerEntry, null,
                    false, selected, cdSec, 0, dimmed, null);
        }
        if (widget instanceof LengxiaoPlayerWidget lw && self != null) {
            VoodooPlayerComponent vc = VoodooPlayerComponent.KEY.getNullable(self);
            SREAbilityPlayerComponent ab = SREAbilityPlayerComponent.KEY.getNullable(self);
            int cdSec = ab != null && ab.cooldown > 0 ? ab.cooldown / 20 : 0;
            boolean selected = vc != null && vc.target != null && vc.target.equals(lw.targetUUID);
            boolean dimmed = (ab != null && ab.cooldown > 0) || self.hasEffect(ModEffects.SAFE_TIME);
            return new PlayerSeat.Target(lw.targetPlayer, lw.seatLabel(),
                    false, selected, cdSec, 0, dimmed, null);
        }
        if (widget instanceof BodymakerPlayerWidget bw && self != null) {
            MorticianBodyMakerPlayerComponent comp = ModComponents.MORTICIAN_BODYMAKER.getNullable(self);
            int cdSec = comp != null && comp.bodyCreationCooldown > 0 ? comp.bodyCreationCooldown / 20 : 0;
            return new PlayerSeat.Target(bw.targetPlayerInfo, null,
                    false, false, cdSec, 0, cdSec > 0, null);
        }
        if (widget instanceof AmonPlayerWidget aw && self != null) {
            AmonPlayerComponent comp = AmonPlayerComponent.KEY.getNullable(self);
            boolean possessed = comp != null && comp.clientPossessTarget != null
                    && comp.clientPossessTarget.equals(aw.targetPlayer.getProfile().getId());
            return new PlayerSeat.Target(aw.targetPlayer, null,
                    possessed, false, 0, 0, self.hasEffect(ModEffects.SAFE_TIME), null);
        }
        if (widget instanceof ExamplerPlayerWidget ew && self != null) {
            PlayerInfo target = ew.seatInfo();
            SREAbilityPlayerComponent ab = SREAbilityPlayerComponent.KEY.get(self);
            SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(self);
            int cdSec = ab.cooldown > 0 ? ab.cooldown / 20 : 0;
            int deficit = shop.balance < 100 ? (100 - shop.balance) : 0;
            boolean dimmed = cdSec > 0 || deficit > 0 || self.hasEffect(ModEffects.SAFE_TIME);
            return new PlayerSeat.Target(target, ew.seatLabel(),
                    false, false, cdSec, CoinDisplayApi.isMasked(self) ? 0 : deficit, dimmed, null);
        }
        if (widget instanceof ManipulatorPlayerWidget mpw && self != null) {
            SREAbilityPlayerComponent ab = SREAbilityPlayerComponent.KEY.get(self);
            int cdSec = ab.cooldown > 0 ? ab.cooldown / 20 : 0;
            boolean dimmed = cdSec > 0 || self.hasEffect(ModEffects.SAFE_TIME);
            return new PlayerSeat.Target(mpw.targetPlayer, mpw.seatLabel(),
                    false, false, cdSec, 0, dimmed, null);
        }
        if (widget instanceof PartyKillerPlayerWidget pkw && self != null) {
            SREAbilityPlayerComponent ab = SREAbilityPlayerComponent.KEY.get(self);
            int cdSec = ab.cooldown > 0 ? ab.cooldown / 20 : 0;
            boolean dimmed = !ab.canUseAbility() || self.hasEffect(ModEffects.SAFE_TIME);
            return new PlayerSeat.Target(pkw.targetInfo, pkw.seatLabel(),
                    false, false, cdSec, 0, dimmed, null);
        }
        if (widget instanceof ShikieikiPlayerWidget skw && self != null) {
            SREAbilityPlayerComponent ab = SREAbilityPlayerComponent.KEY.getNullable(self);
            boolean selected = ab != null && ab.duration > 0 && skw.targetUUID.equals(ab.targetUUID);
            int cdSec = ab != null && ab.cooldown > 0 ? ab.cooldown / 20 : 0;
            boolean alive = skw.targetPlayer != null && skw.targetPlayer.getGameMode() == GameType.ADVENTURE
                    && !resting.test(skw.targetUUID);
            boolean dimmed = !alive || cdSec > 0 || self.hasEffect(ModEffects.SAFE_TIME);
            return new PlayerSeat.Target(skw.targetPlayer, skw.seatLabel(),
                    false, selected, cdSec, 0, dimmed, null);
        }
        if (widget instanceof WarlockDomainWidget wdw && self != null) {
            WarlockPlayerComponent wc = WarlockPlayerComponent.KEY.getNullable(self);
            long gt = self.level().getGameTime();
            int cdSec = wc != null && gt < wc.domainCooldownEndTick
                    ? (int) ((wc.domainCooldownEndTick - gt + 19) / 20) : 0;
            return new PlayerSeat.Target(wdw.targetPlayer, null,
                    false, false, cdSec, 0, cdSec > 0, null);
        }
        if (widget instanceof WizardShieldWidget wsw && self != null) {
            WizardPlayerComponent wc = WizardPlayerComponent.KEY.getNullable(self);
            NoellesRolesConfig cfg = NoellesRolesConfig.HANDLER.instance();
            boolean usable = wc != null && !wc.armorUsed && wc.mana >= cfg.wizardArmorMinMana
                    && !self.getCooldowns().isOnCooldown(ModItems.WIZARD_STAFF);
            Component reason = null;
            if (wc != null) {
                if (wc.armorUsed) {
                    reason = Component.translatable("hud.wizard.armor_used");
                } else if (wc.mana < cfg.wizardArmorMinMana) {
                    reason = Component.translatable("hud.wizard.armor_no_mana");
                }
            }
            return new PlayerSeat.Target(wsw.targetPlayer, null,
                    false, false, 0, 0, !usable, reason);
        }
        return null;
    }
}
