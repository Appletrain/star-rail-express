// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.blood;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * Event-maintained client index of blood-relevant entities ({@code PlayerBodyEntity} and {@code GrenadeEntity}).
 * Eliminates scanning every renderable entity in {@code ClientLevel} on each client tick.
 */
@Environment(EnvType.CLIENT)
final class BloodEntityIndex<B, G> {
    record TickSummary(boolean hasBodies, boolean hasGrenades, int checkedEntities) {}

    private final Class<B> bodyType;
    private final Class<G> grenadeType;
    private final ToIntFunction<Object> idExtractor;
    private final Int2ObjectOpenHashMap<B> trackedBodies = new Int2ObjectOpenHashMap<>();
    private final Int2ObjectOpenHashMap<G> trackedGrenades = new Int2ObjectOpenHashMap<>();

    private @Nullable Object boundWorld;
    private boolean seeded;

    private long totalEntitiesChecked;
    private int lastTickEntitiesChecked;
    private long seedScanCount;

    BloodEntityIndex(Class<B> bodyType, Class<G> grenadeType, ToIntFunction<Object> idExtractor) {
        this.bodyType = bodyType;
        this.grenadeType = grenadeType;
        this.idExtractor = idExtractor;
    }

    boolean isBound() {
        return this.boundWorld != null;
    }

    boolean isBoundTo(@Nullable Object world) {
        return world != null && this.boundWorld == world;
    }

    void onEntityLoad(@Nullable Object world, @Nullable Object entity) {
        if (world == null || entity == null) {
            return;
        }
        if (this.boundWorld != world) {
            bindWorld(world);
        }
        trackIfRelevant(entity);
    }

    void onEntityUnload(@Nullable Object world, int entityId) {
        if (world == null || this.boundWorld != world) {
            return;
        }
        this.trackedBodies.remove(entityId);
        this.trackedGrenades.remove(entityId);
    }

    void ensureSeeded(Object world, Iterable<?> seedEntities) {
        if (this.boundWorld != world) {
            bindWorld(world);
        }
        if (this.seeded) {
            return;
        }
        int scanned = 0;
        if (seedEntities != null) {
            for (Object entity : seedEntities) {
                scanned++;
                trackIfRelevant(entity);
            }
        }
        this.seeded = true;
        this.seedScanCount++;
        this.totalEntitiesChecked += scanned;
        this.lastTickEntitiesChecked = scanned;
    }

    TickSummary tickTracked(
            Object world,
            Predicate<B> bodyAlive,
            Predicate<G> grenadeAlive,
            Consumer<B> bodyVisitor
    ) {
        if (this.boundWorld != world) {
            return new TickSummary(false, false, 0);
        }
        int checked = 0;
        boolean hasGrenades = false;
        if (!this.trackedGrenades.isEmpty()) {
            Iterator<Int2ObjectMap.Entry<G>> it = this.trackedGrenades.int2ObjectEntrySet().fastIterator();
            while (it.hasNext()) {
                G grenade = it.next().getValue();
                checked++;
                if (grenade == null || !grenadeAlive.test(grenade)) {
                    it.remove();
                } else {
                    hasGrenades = true;
                }
            }
        }
        boolean hasBodies = false;
        if (!this.trackedBodies.isEmpty()) {
            Iterator<Int2ObjectMap.Entry<B>> it = this.trackedBodies.int2ObjectEntrySet().fastIterator();
            while (it.hasNext()) {
                B body = it.next().getValue();
                checked++;
                if (body == null || !bodyAlive.test(body)) {
                    it.remove();
                } else {
                    hasBodies = true;
                    bodyVisitor.accept(body);
                }
            }
        }
        this.totalEntitiesChecked += checked;
        this.lastTickEntitiesChecked = checked;
        return new TickSummary(hasBodies, hasGrenades, checked);
    }

    void reset() {
        this.trackedBodies.clear();
        this.trackedGrenades.clear();
        this.boundWorld = null;
        this.seeded = false;
        this.lastTickEntitiesChecked = 0;
    }

    void resetMetrics() {
        this.totalEntitiesChecked = 0L;
        this.lastTickEntitiesChecked = 0;
        this.seedScanCount = 0L;
    }

    long getTotalEntitiesChecked() {
        return this.totalEntitiesChecked;
    }

    int getLastTickEntitiesChecked() {
        return this.lastTickEntitiesChecked;
    }

    long getSeedScanCount() {
        return this.seedScanCount;
    }

    int getTrackedBodyCount() {
        return this.trackedBodies.size();
    }

    int getTrackedGrenadeCount() {
        return this.trackedGrenades.size();
    }

    private void bindWorld(Object world) {
        this.trackedBodies.clear();
        this.trackedGrenades.clear();
        this.boundWorld = world;
        this.seeded = false;
    }

    private void trackIfRelevant(Object entity) {
        if (this.bodyType.isInstance(entity)) {
            this.trackedBodies.put(this.idExtractor.applyAsInt(entity), this.bodyType.cast(entity));
        } else if (this.grenadeType.isInstance(entity)) {
            this.trackedGrenades.put(this.idExtractor.applyAsInt(entity), this.grenadeType.cast(entity));
        }
    }
}
