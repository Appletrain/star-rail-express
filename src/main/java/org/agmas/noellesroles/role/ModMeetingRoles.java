// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.role;
import io.wifi.starrailexpress.api.InstinctType;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import net.minecraft.resources.ResourceLocation;
import java.awt.*;
public class ModMeetingRoles {
    private static final String MOD_ID = "meetingrole";
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MOD_ID, path); }
    public static final String CANADA_GOOSE_ID = "canada_goose";
    public static final String DUMMY_BIRD_ID = "dummy_bird";
    public static final String POLITICIAN_ID = "politician";
    public static final String MISSIONARY_ID = "missionary";
    public static SRERole CANADA_GOOSE = TMMRoles.registerRole(
            new NormalRole(id(CANADA_GOOSE_ID), new Color(200, 200, 200).getRGB(), true, false, SRERole.MoodType.REAL,
                    TMMRoles.CIVILIAN.getMaxSprintTime(), false)
    ).setSpecialMapRole(SRERole.SpecialMapRoleMap.MEETING).setCanSeeCoin(true).setCanBeRandomedByOtherRoles(false).setDefaultMax(1);
    public static SRERole DUMMY_BIRD = TMMRoles.registerRole(new NormalRole(id(DUMMY_BIRD_ID), new Color(255, 215, 0).getRGB(),
                    false, false, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
    ).setSpecialMapRole(SRERole.SpecialMapRoleMap.MEETING_VOTE).setCanUseInstinctAndNightVision(true)
            .setBeSeenInstinctType(InstinctType.DEFAULT, InstinctType.NONE)
            .setNeutrals(true).setCanBeRandomedByOtherRoles(false).setDefaultMax(1);
    public static SRERole POLITICIAN = TMMRoles.registerRole(new NormalRole(id(POLITICIAN_ID), new Color(0, 128, 0).getRGB(),
                    true, false, SRERole.MoodType.REAL, TMMRoles.CIVILIAN.getMaxSprintTime(), false)
    ).setSpecialMapRole(SRERole.SpecialMapRoleMap.MEETING_VOTE).setCanSeeCoin(true).setCanBeRandomedByOtherRoles(false).setDefaultMax(1);
    public static SRERole MISSIONARY = TMMRoles.registerRole(new NormalRole(id(MISSIONARY_ID), new Color(138, 43, 226).getRGB(),
                    false, true, SRERole.MoodType.FAKE, Integer.MAX_VALUE, true)
    ).setSpecialMapRole(SRERole.SpecialMapRoleMap.MEETING_VOTE).setOtherModeRole(true)
            .setDefaultMax(0).setCanBeRandomedByOtherRoles(false);
    public static void init() {
    }
}
