// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.init;

import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import org.agmas.noellesroles.Noellesroles;

public final class ModParticles {
    public static final SimpleParticleType BLOOD_PARTICLE = FabricParticleTypes.simple();

    private ModParticles() {
    }

    public static void register() {
        Registry.register(BuiltInRegistries.PARTICLE_TYPE, Noellesroles.id("deathblood"), BLOOD_PARTICLE);
    }
}
