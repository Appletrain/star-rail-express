// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.game.forensic;
import io.wifi.starrailexpress.game.GameConstants;
import net.minecraft.resources.ResourceLocation;
public enum ForensicCategory {
    BLADE("forensic.category.blade"), FIREARM("forensic.category.firearm"), BLUNT("forensic.category.blunt"),
    PROJECTILE("forensic.category.projectile"), POISON("forensic.category.poison"), EXPLOSIVE("forensic.category.explosive"),
    ENVIRONMENT("forensic.category.environment"), UNKNOWN("forensic.category.unknown");
    public final String langKey;
    ForensicCategory(String langKey) { this.langKey = langKey; }
    public static ForensicCategory fromDeathReason(ResourceLocation reason) {
        if (reason == null) { return UNKNOWN; }
        if (reason.equals(GameConstants.DeathReasons.KNIFE)) { return BLADE; }
        if (reason.equals(GameConstants.DeathReasons.REVOLVER) || reason.equals(GameConstants.DeathReasons.DERRINGER)
                || reason.equals(GameConstants.DeathReasons.SNIPER_RIFLE)
                || reason.equals(GameConstants.DeathReasons.SNIPER_RIFLE_BACKFIRE)
                || reason.equals(GameConstants.DeathReasons.ZERO_ONE_FIVE)
                || reason.equals(GameConstants.DeathReasons.BACKFIRE)) { return FIREARM; }
        if (reason.equals(GameConstants.DeathReasons.BAT) || reason.equals(GameConstants.DeathReasons.NUNCHUCK)) {
            return BLUNT;
        }
        if (reason.equals(GameConstants.DeathReasons.ARROW) || reason.equals(GameConstants.DeathReasons.TRIDENT)) {
            return PROJECTILE;
        }
        if (reason.equals(GameConstants.DeathReasons.POISON)) { return POISON; }
        if (reason.equals(GameConstants.DeathReasons.GRENADE) || reason.equals(GameConstants.DeathReasons.SELF_EXPLOSION)) {
            return EXPLOSIVE;
        }
        if (reason.equals(GameConstants.DeathReasons.FELL_OUT_OF_TRAIN) || reason.equals(GameConstants.DeathReasons.FALL_DAMAGE)
                || reason.equals(GameConstants.DeathReasons.CANNOT_SWIM) || reason.equals(GameConstants.DeathReasons.LAVA)
                || reason.equals(GameConstants.DeathReasons.DROWNED)
                || reason.equals(GameConstants.DeathReasons.MANHOLE_SUFFOCATION)
                || reason.equals(GameConstants.DeathReasons.STALACTITE_IMPALE)
                || reason.equals(GameConstants.DeathReasons.FLAMETHROWER_BURNED)
                || reason.equals(GameConstants.DeathReasons.BOULDER_CRUSH)
                || reason.equals(GameConstants.DeathReasons.INCINERATOR_PUSHED)) { return ENVIRONMENT; }
        String p = reason.getPath();
        if (p.contains("knife") || p.contains("blade") || p.contains("dagger") || p.contains("sword")) { return BLADE; }
        if (p.contains("revolver") || p.contains("derringer") || p.contains("rifle")
                || p.contains("gun") || p.contains("shot") || p.contains("pistol") || p.contains("sniper")) { return FIREARM; }
        if (p.contains("bat") || p.contains("nunchuck") || p.contains("baton") || p.contains("club") || p.contains("hammer")) {
            return BLUNT;
        }
        if (p.contains("arrow") || p.contains("bow") || p.contains("trident") || p.contains("kunai") || p.contains("shuriken")) {
            return PROJECTILE;
        }
        if (p.contains("poison") || p.contains("infect") || p.contains("venom")) { return POISON; }
        if (p.contains("grenade") || p.contains("explos") || p.contains("c4") || p.contains("bomb") || p.contains("tnt")) {
            return EXPLOSIVE;
        }
        if (p.contains("fell") || p.contains("fire") || p.contains("burn") || p.contains("crush")
                || p.contains("suffocat") || p.contains("incinerat") || p.contains("impale")
                || p.contains("boulder") || p.contains("manhole") || p.contains("stalactite")) { return ENVIRONMENT; }
        return UNKNOWN;
    }
}
