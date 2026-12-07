// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.content.item;
import java.util.List;
public final class DisguiseVariants {
    public record Variant(String skinPath, boolean slim) {
    }
    public static final List<Variant> VARIANTS = List.of(new Variant("textures/entity/disguise/disguise_skin_1.png", false),
            new Variant("textures/entity/disguise/disguise_skin_2.png", false),
            new Variant("textures/entity/disguise/disguise_skin_3.png", true),
            new Variant("textures/entity/disguise/disguise_skin_black.png", false),
            new Variant("textures/entity/disguise/disguise_skin_white.png", false));
    public static Variant byAmplifier(int amplifier) {
        if (amplifier < 0 || amplifier >= VARIANTS.size()) { return null; }
        return VARIANTS.get(amplifier);
    }
    private DisguiseVariants() {
    }
}
