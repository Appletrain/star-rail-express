package io.wifi.starrailexpress.contract.combat;

import net.minecraft.world.level.Explosion;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;

/** Wind charge damage scopes are paired even on exceptional or nested explosions. */
public interface WindChargeHooks {
    void begin();
    void end();
    void afterExplosion(Explosion explosion);

    Event<WindChargeHooks> EVENT = EventFactory.createArrayBacked(WindChargeHooks.class,
            listeners -> new WindChargeHooks() {
                @Override public void begin() {
                    for (var listener : listeners) listener.begin();
                }
                @Override public void end() {
                    for (int i = listeners.length - 1; i >= 0; --i) listeners[i].end();
                }
                @Override public void afterExplosion(Explosion explosion) {
                    for (var listener : listeners) listener.afterExplosion(explosion);
                }
            });
}
