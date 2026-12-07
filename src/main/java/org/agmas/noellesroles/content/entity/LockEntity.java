// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.content.entity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import java.util.ArrayList;
public class LockEntity extends Entity {
    public LockEntity(EntityType<?> entityType, Level level) {
        super(entityType, level);
        this.length = 2;
        this.resistance = 0.1f;
        resetSeries();
    }
    public LockEntity(EntityType<?> entityType, Level level, int length) {
        super(entityType, level);
        this.length = length;
        this.resistance = 0.1f;
        resetSeries();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }
    @Override protected void readAdditionalSaveData(CompoundTag compoundTag) {
    }
    @Override protected void addAdditionalSaveData(CompoundTag compoundTag) {
    }
    public void resetSeries() {
        series = new ArrayList<>(length);
        for (int i = 0; i < length; ++i)
            series.add(-1);
        RandomSource entityRandom = this.getRandom();
        for (int i = 0, randomIdx = entityRandom.nextInt(length); i < length; ++i) {
            while (series.get(randomIdx) != -1)
                randomIdx = entityRandom.nextInt(length);
            series.set(randomIdx, i);
        }
    }
    public int getSeriesUnlockIdx(int idx) { return series.get(idx); }
    public int getLength() { return length; }
    public void setLength(int length) {
        if (length < 2)
            return;
        this.length = length;
        resetSeries();
    }
    public float getResistance() { return resistance; }
    public void setResistance(float resistance) {
        if (resistance < 0)
            this.resistance = 0.01f;
        this.resistance = resistance;
    }
    private ArrayList<Integer> series;
    private int length;
    private float resistance;
}
