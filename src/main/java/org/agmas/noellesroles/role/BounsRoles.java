// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.role;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.EggRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.event.AllowPlayerDeathWithKiller;
import io.wifi.starrailexpress.game.GameUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.telegrapher.TelegrapherPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.voodoo.VoodooPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.creeper.RainbowCreeperRole;
import org.agmas.noellesroles.modifier.BounsModifiers;
import org.agmas.noellesroles.role.touhou.THMagicForestRoles;
import org.agmas.noellesroles.role.touhou.THLostForestRoles;
import org.agmas.noellesroles.role.touhou.MountainRoles;
import org.agmas.noellesroles.role.touhou.RedHouseRoles;
import org.agmas.noellesroles.role.touhou.THMiscRoles;
import java.awt.*;
public class BounsRoles {
    public static final String NAMESPACE = "bouns";
    public static final ResourceLocation LENGXIAO_ID = id("lengxiao");
    public static final ResourceLocation BEST_VIGILANTE_ID = id("best_vigilante");
    public static final ResourceLocation WRITER_ID = id("writer");
    public static final ResourceLocation BASEBALL_PLAYER_ID = id("baseball_player");
    public static final ResourceLocation CREEPER_ID = id("creeper");
    public static final ResourceLocation TELEGRAPHER_ID = id("telegrapher");
    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(NAMESPACE, path); }
    public static SRERole BASEBALL_PLAYER = TMMRoles.registerBuiltin(new EggRole(BASEBALL_PLAYER_ID, new Color(139, 69, 19).getRGB(),
            true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setVigilanteTeam(true).setCanPickUpRevolver(true).setCanBeRandomedByOtherRoles(false)
            .setSpecialVigilante(true).setDefaultEnableChance(200).setCanSetSpawnInfoInConfig(true);
    public static SRERole CREEPER = TMMRoles.registerBuiltin(new RainbowCreeperRole(CREEPER_ID, new Color(0, 128, 0).getRGB(), false,
            true, SRERole.MoodType.FAKE, -1, true
    ) {
        @Override public int getMoodColor() { return ModRoles.PUPPETEER_COLOR.getOrRandomColor(); }
    }, "creator_team").setComponentKey(ModComponents.CREEPER).setCanBeRandomedByOtherRoles(false).setDefaultMax(1)
            .setDefaultEnableChance(5000).setCanSeeTime(true);
    public static SRERole WRITER = TMMRoles.registerBuiltin(new EggRole(WRITER_ID, new Color(254, 254, 254).getRGB(), true, false,
            SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setCanSeeCoin(true).setDefaultEnableChance(200);
    public static SRERole TELEGRAPHER = TMMRoles.registerBuiltin(new EggRole(TELEGRAPHER_ID, new Color(199, 155, 233).getRGB(), true,
            false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setCanSeeCoin(true).setComponentKey(TelegrapherPlayerComponent.KEY).setDefaultEnableChance(200);
    public static SRERole CAT_KILLER = TMMRoles.registerBuiltin(new EggRole(id("cat_killer"), new Color(255, 80, 140).getRGB(),
            false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
    ) {
        @Override public void onPsychoOver(Player player, SREPlayerPsychoComponent psychoComponent) {
            GameUtils.killPlayer(player, true, null, SRE.wifiId("cat_killer"));
            if (!player.isSpectator()) {
                SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(player.level());
                if (gameWorld != null && gameWorld.isRole(player, BounsRoles.CAT_KILLER)) {
                    GameUtils.forceKillPlayer(player, true, null, SRE.wifiId("cat_killer"));
                }
            }
        }
        @Override public ResourceLocation getPsychoSkin(Player player, boolean isSlim) {
            return SRE.id("textures/entity/custom_psycho/cat_killer.png");
        }
        @Override public boolean hasCustomPsychoSkin() { return true; }
    }).setCanSeeTime(true).setCanSeeCoin(true).setDefaultMax(0).setCanBeRandomedByOtherRoles(false);
    public static SRERole CAT_NECROMANCER = TMMRoles.registerBuiltin(new EggRole(SRE.wifiId("cat_necromancer"),
            new Color(255, 174, 201).getRGB(), false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true
    )).setCanSeeTime(true).setCanSeeCoin(true)
            .setDefaultMax(1).setDefaultEnableChance(4000).setDefaultEnableNeededPlayerCount(12);
    public static SRERole BEST_VIGILANTE = TMMRoles.registerBuiltin(new EggRole(BEST_VIGILANTE_ID, new Color(0, 128, 128).getRGB(),
            true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false
    )).setVigilanteTeam(true).setCanPickUpRevolver(true).setCanBeRandomedByOtherRoles(false)
            .setSpecialVigilante(true).setDefaultMax(1).setDefaultEnableChance(10).setDefaultEnableNeededPlayerCount(12);
    public static SRERole LENGXIAO = TMMRoles.registerBuiltin(new EggRole(LENGXIAO_ID, new Color(230, 178, 130).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true) {
                @Override public ResourceLocation getPsychoSkin(Player player, boolean isSlim) {
                    ResourceLocation texture = SRE.id("textures/block/plush/lengxiaocn.png");
                    return texture;
                }
                @Override public boolean hasCustomPsychoSkin() { return true; }
            }, "creator_team").setComponentKey(VoodooPlayerComponent.KEY).setDefaultEnableChance(10).addRelatedRole(ModRoles.VOODOO);
    public static void init() {
        RedHouseRoles.init();
        MountainRoles.init();
        THMagicForestRoles.init();
        THMiscRoles.init();
        BounsModifiers.init();
        THLostForestRoles.init();
        registerEvents();
    }
    private static boolean eventsRegistered = false;
    public static void registerEvents() {
        if (eventsRegistered) return;
        eventsRegistered = true;
        AllowPlayerDeathWithKiller.EVENT.register((player, killer, deathReason) -> {
            if (killer == null) return true;
            SREGameWorldComponent sreGameWorldComponent = SREGameWorldComponent.KEY.getNullable(player.level());
            if (sreGameWorldComponent != null && sreGameWorldComponent.isRole(killer, BounsRoles.CAT_KILLER)) {
                if (sreGameWorldComponent.isRole(player, BounsRoles.CAT_NECROMANCER)) { return false; }
            }
            return true;
        });
    }
}
