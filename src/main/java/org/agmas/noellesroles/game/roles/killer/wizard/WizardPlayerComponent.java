// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.killer.wizard;

import io.wifi.starrailexpress.contract.economy.EconomyEvents.LedgerCategory;
import io.wifi.starrailexpress.api.RoleComponent;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.SREArmorPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerShopComponent;
import io.wifi.starrailexpress.cca.SREWorldBlackoutComponent;
import io.wifi.starrailexpress.game.GameConstants;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.network.TriggerScreenEdgeEffectPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.config.NoellesRolesConfig;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import org.jetbrains.annotations.NotNull;
import io.wifi.starrailexpress.api.SparseRoleSlotKey;
import org.ladysnake.cca.api.v3.component.tick.ClientTickingComponent;
import org.ladysnake.cca.api.v3.component.tick.ServerTickingComponent;
import java.util.*;
public class WizardPlayerComponent implements RoleComponent, ServerTickingComponent, ClientTickingComponent {
    public static final io.wifi.starrailexpress.api.SparseRoleSlotKey<WizardPlayerComponent> KEY = ModComponents.WIZARD;
    public enum Spell {
        ARMOR, FROST, SHADOW, EXPLOSION, BLINK
    }
    private final Player player;
    public float mana = 0f;
    public Spell selectedSpell = Spell.ARMOR;
    public boolean explosionArmed = false;
    public int potionShieldTicks = 0;
    public boolean armorUsed = false;
    public int frostCooldownTicks = 0;
    public int shadowCooldownTicks = 0;
    public int explosionCooldownTicks = 0;
    public int blinkCooldownTicks = 0;
    public int fireballKills = 0;
    private boolean gaveStartingItems = false;
    private boolean potionKilledPlayer = false;
    private final Map<UUID, FireArrowMark> fireArrowMarks = new HashMap<>();
    public WizardPlayerComponent(Player player) { this.player = player; }
    @Override public Player getPlayer() { return player; }
    @Override public boolean shouldSyncWith(ServerPlayer player) { return this.player == player; }
    @Override public void init() {
        removeActivePotionArmor();
        this.mana = 0f;
        this.selectedSpell = Spell.ARMOR;
        this.explosionArmed = false;
        this.potionShieldTicks = 0;
        this.armorUsed = false;
        this.frostCooldownTicks = 0;
        this.shadowCooldownTicks = 0;
        this.explosionCooldownTicks = 0;
        this.blinkCooldownTicks = 0;
        this.fireballKills = 0;
        this.gaveStartingItems = false;
        this.potionKilledPlayer = false;
        this.fireArrowMarks.clear();
        sync();
    }
    @Override public void clear() {
        init();
    }
    private void removeActivePotionArmor() {
        if (this.potionShieldTicks > 0 && !player.level().isClientSide()) {
            SREArmorPlayerComponent armor = SREArmorPlayerComponent.KEY.getNullable(player);
            if (armor != null && armor.getArmor() > 0) { armor.removeArmor(); }
        }
    }
    public void sync() { KEY.sync(this.player); }
    private NoellesRolesConfig config() { return NoellesRolesConfig.HANDLER.instance(); }
    public float maxMana() { return 500f; }
    @Override public void clientTick() {
        if (!SREGameWorldComponent.KEY.get(player.level()).isRunning()) { return; }
        if (potionShieldTicks > 0) { potionShieldTicks--; }
        if (frostCooldownTicks > 0) { frostCooldownTicks--; }
        if (shadowCooldownTicks > 0) { shadowCooldownTicks--; }
        if (explosionCooldownTicks > 0) { explosionCooldownTicks--; }
        if (blinkCooldownTicks > 0) { blinkCooldownTicks--; }
    }
    @Override public void serverTick() {
        if (!(player instanceof ServerPlayer sp)) { return; }
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        if (gameWorld == null || !gameWorld.isRunning()) {
            if (potionShieldTicks > 0 || !fireArrowMarks.isEmpty()) {
                removeActivePotionArmor();
                potionShieldTicks = 0;
                fireArrowMarks.clear();
                sync();
            }
            return;
        }
        if (!GameUtils.isPlayerAliveAndSurvival(sp)) {
            if (potionShieldTicks > 0 || !fireArrowMarks.isEmpty()) {
                removeActivePotionArmor();
                potionShieldTicks = 0;
                fireArrowMarks.clear();
                sync();
            }
            return;
        }
        if (!gameWorld.isRole(sp, ModRoles.WIZARD)) {
            if (potionShieldTicks > 0) {
                removeActivePotionArmor();
                potionShieldTicks = 0;
                sync();
            }
            if (!fireArrowMarks.isEmpty()) {
                tickFireArrowMarks(sp);
            }
            return;
        }
        if (!gaveStartingItems) {
            grantStartingItems(sp);
            this.mana = Math.min(maxMana(), config().wizardStartingMana);
            clearCoins(sp);
            gaveStartingItems = true;
            sync();
        }
        boolean shouldSync = false;
        if (potionShieldTicks > 0) {
            potionShieldTicks--;
            if (potionShieldTicks == 0) { expirePotionShield(sp); }
        }
        if (frostCooldownTicks > 0 && --frostCooldownTicks == 0) { shouldSync = true; }
        if (shadowCooldownTicks > 0 && --shadowCooldownTicks == 0) { shouldSync = true; }
        if (explosionCooldownTicks > 0 && --explosionCooldownTicks == 0) { shouldSync = true; }
        if (blinkCooldownTicks > 0 && --blinkCooldownTicks == 0) { shouldSync = true; }
        boolean anyCooldownActive = frostCooldownTicks > 0 || shadowCooldownTicks > 0 || explosionCooldownTicks > 0
                || blinkCooldownTicks > 0;
        if (shouldSync || (anyCooldownActive && sp.level().getGameTime() % 200 == 0)) { sync(); }
        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(sp);
        if (shop.balance != 0) {
            if (shop.balance > 0) { addMana(shop.balance * config().wizardManaPerCoin); }
            clearCoins(sp);
        }
        tickFireArrowMarks(sp);
    }
    public void addMana(float amount) {
        this.mana = Mth.clamp(this.mana + amount, 0f, maxMana());
        sync();
    }
    public boolean hasMana(float amount) { return this.mana >= amount; }
    public void spendMana(float amount) {
        this.mana = Math.max(0f, this.mana - amount);
        sync();
    }
    private void clearCoins(ServerPlayer sp) {
        SREPlayerShopComponent shop = SREPlayerShopComponent.KEY.get(sp);
        if (shop.balance != 0) {
            shop.replaceBalance(0, LedgerCategory.MODIFIER_EFFECT);
        }
    }
    public void cycleSpell() {
        Spell[] all = Spell.values();
        selectedSpell = all[(selectedSpell.ordinal() + 1) % all.length];
        sync();
        if (player instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.switch_spell",
                    Component.translatable("hud.noellesroles.wizard.spell." + selectedSpell.name().toLowerCase()))
                    .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        }
    }
    private boolean canUseWizardAction(ServerPlayer sp, boolean checkItemBan) {
        if (sp == null || !GameUtils.isPlayerAliveAndSurvival(sp)) { return false; }
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(sp.level());
        if (gw == null || !gw.isRunning() || !gw.isRole(sp, ModRoles.WIZARD)) { return false; }
        if (sp.hasEffect(ModEffects.SAFE_TIME)
                || sp.hasEffect(ModEffects.SKILL_BANED)
                || sp.hasEffect(ModEffects.SKILL_FREEZED)) {
            return false;
        }
        if (checkItemBan && sp.hasEffect(ModEffects.USED_BANED)) { return false; }
        return true;
    }
    public void castSelectedSpell() {
        if (!(player instanceof ServerPlayer sp) || !canUseWizardAction(sp, false)) { return; }
        switch (selectedSpell) {
            case ARMOR -> castArmorPrompt(sp);
            case FROST -> castFrost(sp);
            case SHADOW -> castShadow(sp);
            case EXPLOSION -> castExplosion(sp);
            case BLINK -> castBlink(sp);
        }
    }
    public boolean quickCast(Spell spell) {
        if (!(player instanceof ServerPlayer sp) || !canUseWizardAction(sp, false)) { return false; }
        return switch (spell) {
            case ARMOR -> castArmorPrompt(sp);
            case FROST -> castFrost(sp);
            case SHADOW -> castShadow(sp);
            case EXPLOSION -> castExplosion(sp);
            case BLINK -> castBlink(sp);
        };
    }
    private boolean castArmorPrompt(ServerPlayer sp) {
        if (armorUsed) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.armor_used")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!hasMana(config().wizardArmorMinMana)) {
            notEnoughMana(sp);
            return false;
        }
        selectedSpell = Spell.ARMOR;
        sync();
        sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.armor_prompt")
                .withStyle(ChatFormatting.AQUA), true);
        return true;
    }
    public boolean grantShieldTo(ServerPlayer caster, ServerPlayer target) {
        if (!canUseWizardAction(caster, false)) { return false; }
        if (armorUsed || !hasMana(config().wizardArmorMinMana) || target == null || target == caster
                || !GameUtils.isPlayerAliveAndSurvival(target)) { return false; }
        armorUsed = true;
        spendMana(mana);
        SREArmorPlayerComponent.KEY.get(target).addTimedArmor(
                1, GameConstants.getInTicks(0, config().wizardShieldDurationSeconds), false);
        spawnAura(target, ParticleTypes.ENCHANT);
        target.level().playSound(null, target.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.6f, 1.6f);
        caster.displayClientMessage(Component.translatable("message.noellesroles.wizard.armor_done",
                target.getDisplayName()).withStyle(ChatFormatting.AQUA), true);
        caster.getCooldowns().addCooldown(ModItems.WIZARD_STAFF, io.wifi.starrailexpress.game.GameConstants.ITEM_COOLDOWNS.get(
                        io.wifi.starrailexpress.index.TMMItems.KNIFE));
        sync();
        return true;
    }
    private boolean castFrost(ServerPlayer sp) {
        if (frostCooldownTicks > 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.spell_cooldown",
                    Math.max(1, (frostCooldownTicks + 19) / 20)).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!hasMana(config().wizardFrostMinMana)) {
            notEnoughMana(sp);
            return false;
        }
        spendMana(mana / 2f);
        frostCooldownTicks = GameConstants.getInTicks(0, config().wizardFrostCooldownSeconds);
        sync();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        int duration = GameConstants.getInTicks(0, config().wizardFrostSeconds);
        double range = config().wizardFrostRange;
        int affected = 0;
        for (Player p : sp.level().players()) {
            if (p == sp || !GameUtils.isPlayerAliveAndSurvival(p)) { continue; }
            if (gameWorld != null && gameWorld.isKillerTeam(p)) { continue; }
            if (p.distanceTo(sp) > range || !sp.hasLineOfSight(p)) { continue; }
            p.addEffect(new MobEffectInstance(ModEffects.MOVE_BANED, duration, 0, false, false, true));
            p.addEffect(new MobEffectInstance(ModEffects.TURN_BANED, duration, 0, false, false, true));
            spawnAura(p, ParticleTypes.SNOWFLAKE);
            affected++;
        }
        castFx(sp, SoundEvents.GLASS_BREAK, ParticleTypes.SNOWFLAKE);
        sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.frost_cast", affected)
                .withStyle(ChatFormatting.AQUA), true);
        return true;
    }
    private boolean castShadow(ServerPlayer sp) {
        SREWorldBlackoutComponent blackout = SREWorldBlackoutComponent.KEY.get(sp.level());
        if (!blackout.isBlackoutActive()) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.shadow_blackout_only")
                    .withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (shadowCooldownTicks > 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.spell_cooldown",
                    Math.max(1, (shadowCooldownTicks + 19) / 20)).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!hasMana(config().wizardShadowCost)) {
            notEnoughMana(sp);
            return false;
        }
        spendMana(config().wizardShadowCost);
        shadowCooldownTicks = GameConstants.getInTicks(0, config().wizardShadowCooldownSeconds);
        sync();
        extendShadowDarkness(sp, GameConstants.getInTicks(0, config().wizardShadowSeconds));
        castFx(sp, SoundEvents.WITHER_AMBIENT, ParticleTypes.SMOKE);
        sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.shadow_cast")
                .withStyle(ChatFormatting.DARK_PURPLE), true);
        return true;
    }
    private void extendShadowDarkness(ServerPlayer sp, int extension) {
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(sp.level());
        for (Player p : sp.level().players()) {
            if (!GameUtils.isPlayerAliveAndSurvival(p)) { continue; }
            SRERole role = gameWorld.getRole(p);
            if (role != null && role.canUseKiller()) { continue; }
            int blindness = p.hasEffect(MobEffects.BLINDNESS) ? p.getEffect(MobEffects.BLINDNESS).getDuration() : 0;
            int darkness = p.hasEffect(MobEffects.DARKNESS) ? p.getEffect(MobEffects.DARKNESS).getDuration() : 0;
            p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, blindness + extension, 0, false, false, false));
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, darkness + extension, 0, false, false, false));
        }
    }
    private boolean castExplosion(ServerPlayer sp) {
        if (fireballKills >= config().wizardFireballMaxKills) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.fireball_kill_limit",
                    config().wizardFireballMaxKills).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (explosionArmed) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.explosion_already")
                    .withStyle(ChatFormatting.GOLD), true);
            return false;
        }
        if (explosionCooldownTicks > 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.spell_cooldown",
                    Math.max(1, (explosionCooldownTicks + 19) / 20)).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!hasMana(config().wizardExplosionMinMana)) {
            notEnoughMana(sp);
            return false;
        }
        spendMana(mana * Math.max(0, Math.min(100, config().wizardExplosionManaPercentCost)) / 100f);
        explosionArmed = true;
        explosionCooldownTicks = GameConstants.getInTicks(0, config().wizardExplosionCooldownSeconds);
        sync();
        castFx(sp, SoundEvents.FIRECHARGE_USE, ParticleTypes.LAVA);
        sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.explosion_armed")
                .withStyle(ChatFormatting.RED), true);
        return true;
    }
    private boolean castBlink(ServerPlayer sp) {
        if (blinkCooldownTicks > 0) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.spell_cooldown",
                    Math.max(1, (blinkCooldownTicks + 19) / 20)).withStyle(ChatFormatting.RED), true);
            return false;
        }
        if (!hasMana(config().wizardBlinkCost)) {
            notEnoughMana(sp);
            return false;
        }
        if (!(sp.level() instanceof ServerLevel sl)) { return false; }
        Vec3 eye = sp.getEyePosition();
        Vec3 look = sp.getLookAngle();
        Vec3 dir = new Vec3(look.x, 0, look.z);
        dir = dir.lengthSqr() < 1.0e-4
                ? Vec3.directionFromRotation(0, sp.getYRot())
                : dir.normalize();
        double maxDist = Math.max(2.0, config().wizardBlinkDistance);
        Vec3 wanted = eye.add(dir.scale(maxDist));
        var hit = sl.clip(new net.minecraft.world.level.ClipContext(eye, wanted,
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, sp));
        Vec3 target = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS
                ? wanted
                : hit.getLocation().subtract(dir.scale(0.6));
        Vec3 feet = new Vec3(target.x, target.y - sp.getEyeHeight(), target.z);
        if (feet.y < sp.getY() - 6) { feet = new Vec3(feet.x, sp.getY(), feet.z); }
        spendMana(config().wizardBlinkCost);
        blinkCooldownTicks = GameConstants.getInTicks(0, config().wizardBlinkCooldownSeconds);
        sync();
        Vec3 from = sp.position();
        sp.teleportTo(sl, feet.x, feet.y, feet.z, Set.of(), sp.getYRot(), sp.getXRot());
        sp.setDeltaMovement(Vec3.ZERO);
        sp.fallDistance = 0.0F;
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, from.x, from.y + 1.0, from.z, 16, 0.3, 0.6, 0.3, 0.02);
        sl.sendParticles(ParticleTypes.WITCH, feet.x, feet.y + 1.0, feet.z, 10, 0.3, 0.6, 0.3, 0.02);
        sl.playSound(null, sp.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.7f, 1.3f);
        sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.blink_cast")
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return true;
    }
    private boolean canUseWizardStaff(ServerPlayer sp) {
        if (sp == null || !GameUtils.isPlayerAliveAndSurvival(sp)) { return false; }
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(sp.level());
        if (gw == null || !gw.isRunning()) { return false; }
        if (sp.hasEffect(ModEffects.SAFE_TIME) || sp.hasEffect(ModEffects.USED_BANED)) { return false; }
        return true;
    }
    public void castStaff(ServerPlayer sp) {
        if (!canUseWizardStaff(sp)) { return; }
        if (sp.getCooldowns().isOnCooldown(ModItems.WIZARD_STAFF)) { return; }
        SREGameWorldComponent gw = SREGameWorldComponent.KEY.get(sp.level());
        if (explosionArmed && gw != null && gw.isRole(sp, ModRoles.WIZARD)
                && !sp.hasEffect(ModEffects.SKILL_BANED) && !sp.hasEffect(ModEffects.SKILL_FREEZED)) {
            explosionArmed = false;
            sync();
            WizardSpells.castNineRingFireball(this, sp);
        } else {
            if (sp.level() instanceof ServerLevel sl) {
                sl.playSound(null, sp.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.8f, 1.2f);
            }
            WizardSpells.castFireArrow(this, sp);
        }
    }
    public void onFireArrowHit(ServerPlayer caster, ServerPlayer target) {
        FireArrowMark mark = fireArrowMarks.computeIfAbsent(target.getUUID(), ignored -> new FireArrowMark());
        if (mark.deathTicks > 0) { return; }
        mark.hits++;
        int needed = 3;
        if (mark.hits >= needed) {
            mark.deathTicks = GameConstants.getInTicks(0, config().wizardFireArrowDeathDelaySeconds);
            target.displayClientMessage(Component.translatable("message.noellesroles.wizard.fire_arrow_hit")
                    .withStyle(ChatFormatting.RED), true);
            sendScreenEdge(target, 0.85f);
            caster.displayClientMessage(Component.translatable("message.noellesroles.wizard.fire_arrow_kill_caster",
                    target.getDisplayName(),
                    Math.max(1, config().wizardFireArrowDeathDelaySeconds)).withStyle(ChatFormatting.DARK_RED), true);
        } else {
            target.displayClientMessage(Component.translatable("message.noellesroles.wizard.fire_arrow_stack",
                    mark.hits, needed).withStyle(ChatFormatting.GOLD), true);
            sendScreenEdge(target, 0.45f);
            caster.displayClientMessage(Component.translatable("message.noellesroles.wizard.fire_arrow_hit_caster",
                    target.getDisplayName(), mark.hits, needed).withStyle(ChatFormatting.GOLD), true);
        }
        sync();
    }
    private void sendScreenEdge(ServerPlayer target, float intensity) {
        ServerPlayNetworking.send(target, new TriggerScreenEdgeEffectPayload(0x780000, 700L, intensity));
    }
    private void tickFireArrowMarks(ServerPlayer caster) {
        if (fireArrowMarks.isEmpty()) { return; }
        Iterator<Map.Entry<UUID, FireArrowMark>> it = fireArrowMarks.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, FireArrowMark> entry = it.next();
            Player target = caster.level().getPlayerByUUID(entry.getKey());
            if (!(target instanceof ServerPlayer serverTarget) || !GameUtils.isPlayerAliveAndSurvival(target)) {
                it.remove();
                continue;
            }
            FireArrowMark mark = entry.getValue();
            if (mark.deathTicks <= 0) { continue; }
            mark.deathTicks--;
            if (mark.deathTicks <= 0) {
                GameUtils.killPlayer(serverTarget, true, caster, Noellesroles.id("wizard_fire_arrow"));
                onKillWhileShielded();
                caster.getCooldowns().addCooldown(ModItems.WIZARD_STAFF,
                        io.wifi.starrailexpress.game.GameConstants.ITEM_COOLDOWNS.get(
                                io.wifi.starrailexpress.index.TMMItems.KNIFE));
                it.remove();
            }
        }
    }
    public boolean usePotion(ServerPlayer sp) {
        if (!canUseWizardAction(sp, true)) { return false; }
        if (sp.getCooldowns().isOnCooldown(ModItems.WIZARD_POTION)) {
            sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.potion_cd",
                    Math.max(1, Math.round(sp.getCooldowns().getCooldownPercent(ModItems.WIZARD_POTION, 0f)
                            * 160))).withStyle(ChatFormatting.RED), true);
            return false;
        }
        sp.getCooldowns().addCooldown(ModItems.WIZARD_POTION, GameConstants.getInTicks(0, 160));
        addMana(config().wizardPotionManaGain);
        SREArmorPlayerComponent.KEY.get(sp).addArmor();
        potionShieldTicks = GameConstants.getInTicks(0, config().wizardPotionImmuneSeconds);
        potionKilledPlayer = false;
        sync();
        castFx(sp, SoundEvents.BREWING_STAND_BREW, ParticleTypes.WITCH);
        sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.potion_used")
                .withStyle(ChatFormatting.LIGHT_PURPLE), true);
        return true;
    }
    public void onPotionShieldBroken() {
        if (potionShieldTicks <= 0) { return; }
        potionShieldTicks = 0;
        spendMana(config().wizardPotionManaGain);
        applyPotionKillPenalty();
        sync();
    }
    private void expirePotionShield(ServerPlayer sp) {
        io.wifi.starrailexpress.cca.SREArmorPlayerComponent armor =
                io.wifi.starrailexpress.cca.SREArmorPlayerComponent.KEY.get(sp);
        if (armor.getArmor() > 0) { armor.removeArmor(); }
        applyPotionKillPenalty();
        sync();
    }
    private void applyPotionKillPenalty() {
        if (potionKilledPlayer) return;
        float penalty = this.mana / 2f;
        if (penalty > 0) {
            spendMana(penalty);
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.potion_no_kill_penalty",
                                Math.round(penalty)).withStyle(ChatFormatting.RED), true);
            }
        }
    }
    public void onKillWhileShielded() {
        if (potionShieldTicks > 0) { potionKilledPlayer = true; }
    }
    private void grantStartingItems(ServerPlayer sp) {
        RoleUtils.giveOrDropItem(sp, ModItems.WIZARD_STAFF.getDefaultInstance());
        RoleUtils.giveOrDropItem(sp, ModItems.WIZARD_POTION.getDefaultInstance());
    }
    private void notEnoughMana(ServerPlayer sp) {
        sp.displayClientMessage(Component.translatable("message.noellesroles.wizard.no_mana")
                .withStyle(ChatFormatting.RED), true);
    }
    private void castFx(ServerPlayer sp, net.minecraft.sounds.SoundEvent sound,
            net.minecraft.core.particles.ParticleOptions particle) {
        if (sp.level() instanceof ServerLevel sl) {
            sl.playSound(null, sp.blockPosition(), sound, SoundSource.PLAYERS, 1.2f, 1.0f);
            Vec3 eye = sp.getEyePosition();
            sl.sendParticles(particle, eye.x, eye.y, eye.z, 40, 0.6, 0.6, 0.6, 0.1);
        }
    }
    private void spawnAura(Player target, net.minecraft.core.particles.ParticleOptions particle) {
        if (target.level() instanceof ServerLevel sl) {
            sl.sendParticles(particle, target.getX(), target.getY() + 1.0, target.getZ(), 20, 0.4, 0.8, 0.4, 0.05);
        }
    }
    @Override public void writeToSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        tag.putFloat("mana", this.mana);
        tag.putInt("selectedSpell", this.selectedSpell.ordinal());
        tag.putBoolean("explosionArmed", this.explosionArmed);
        tag.putInt("potionShieldTicks", this.potionShieldTicks);
        tag.putBoolean("armorUsed", this.armorUsed);
        tag.putInt("frostCooldownTicks", this.frostCooldownTicks);
        tag.putInt("shadowCooldownTicks", this.shadowCooldownTicks);
        tag.putInt("explosionCooldownTicks", this.explosionCooldownTicks);
        tag.putInt("blinkCooldownTicks", this.blinkCooldownTicks);
        tag.putInt("fireballKills", this.fireballKills);
    }
    @Override public void readFromSyncNbt(@NotNull CompoundTag tag, HolderLookup.Provider registryLookup) {
        this.mana = tag.getFloat("mana");
        this.selectedSpell = Spell.values()[Math.floorMod(tag.getInt("selectedSpell"), Spell.values().length)];
        this.explosionArmed = tag.getBoolean("explosionArmed");
        this.potionShieldTicks = tag.getInt("potionShieldTicks");
        this.armorUsed = tag.getBoolean("armorUsed");
        this.frostCooldownTicks = tag.getInt("frostCooldownTicks");
        this.shadowCooldownTicks = tag.getInt("shadowCooldownTicks");
        this.explosionCooldownTicks = tag.getInt("explosionCooldownTicks");
        this.blinkCooldownTicks = tag.getInt("blinkCooldownTicks");
        this.fireballKills = tag.getInt("fireballKills");
    }
    @Override public void writeToNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    @Override public void readFromNbt(CompoundTag tag, HolderLookup.Provider registryLookup) {
    }
    private static final class FireArrowMark {
        int hits;
        int deathTicks;
    }
}
