// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.cca;
import org.ladysnake.cca.api.v3.entity.EntityComponentFactoryRegistry;
import org.ladysnake.cca.api.v3.entity.EntityComponentInitializer;
import org.ladysnake.cca.api.v3.world.WorldComponentFactoryRegistry;
import org.ladysnake.cca.api.v3.world.WorldComponentInitializer;
public class NRComponents implements EntityComponentInitializer, WorldComponentInitializer {
    public NRComponents() {}
    @Override public void registerEntityComponentFactories(EntityComponentFactoryRegistry registry) {
    }
    @Override public void registerWorldComponentFactories(WorldComponentFactoryRegistry registry) {
        registry.register(C4BackComponent.KEY, C4BackComponent::new);
    }
}
