// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.great_detective;
import net.minecraft.nbt.CompoundTag;
public record DetectiveClue(ClueType type, String value) {
    public enum ClueType {
        MODIFIER, WEAPON, ROLE, NAME, ROOM;
        public static ClueType byName(String name) {
            for (ClueType t : values()) {
                if (t.name().equals(name)) { return t; }
            }
            return WEAPON;
        }
    }
    public CompoundTag toNbt() {
        CompoundTag tag = new CompoundTag();
        tag.putString("type", type.name());
        tag.putString("value", value);
        return tag;
    }
    public static DetectiveClue fromNbt(CompoundTag tag) {
        return new DetectiveClue(ClueType.byName(tag.getString("type")), tag.getString("value"));
    }
    public boolean sameAs(DetectiveClue other) {
        return other != null && other.type == this.type && other.value.equals(this.value);
    }
}
