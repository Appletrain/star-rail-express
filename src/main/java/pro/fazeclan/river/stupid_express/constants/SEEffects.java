// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.constants;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.role.arsonist.effect.BurningEffect;
public class SEEffects {
    public static final Holder<MobEffect> BURNING = register("arsonist_burning", new BurningEffect());
    private static Holder<MobEffect> register(String id, MobEffect effect) {
        return Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, StupidExpress.id(id), effect);
    }
    public static void init() {
    }
}
