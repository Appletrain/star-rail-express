// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.util;
import net.minecraft.nbt.CompoundTag;
public interface NbtSerializable {
    void writeNbt(CompoundTag tag);
    void readNbt(CompoundTag tag);
}
