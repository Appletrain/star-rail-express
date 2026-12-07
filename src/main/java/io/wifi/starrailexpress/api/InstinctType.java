// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.api;
import java.util.Objects;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.entity.player.Player;
public final class InstinctType {
    @FunctionalInterface
    public interface ColorFunction {
        InstinctType getInstinct(Player self, Player target, SRERole selfRole, @Nullable SRERole targetRole);
    }
    private enum Kind {
        DEFAULT, NONE, KILLER_INSTINCT, OBSERVER_ROLE_COLOR, TARGET_ROLE_COLOR, CUSTOM, CUSTOM_WITH_FUNCTION
    }
    private final Kind kind;
    private final int fixedColor;
    private final ColorFunction colorFunction;
    private InstinctType(Kind kind, int fixedColor, ColorFunction colorFunction) {
        this.kind = kind;
        this.fixedColor = fixedColor;
        this.colorFunction = colorFunction;
    }
    public static final InstinctType DEFAULT = new InstinctType(Kind.DEFAULT, 0, null);
    public static final InstinctType NONE = new InstinctType(Kind.NONE, 0, null);
    public static final InstinctType KILLER_INSTINCT = new InstinctType(Kind.KILLER_INSTINCT, 0, null);
    public static final InstinctType OBSERVER_ROLE_COLOR = new InstinctType(Kind.OBSERVER_ROLE_COLOR, 0, null);
    public static final InstinctType TARGET_ROLE_COLOR = new InstinctType(Kind.TARGET_ROLE_COLOR, 0, null);
    public static InstinctType defaultLogic() { return DEFAULT; }
    public static InstinctType none() { return NONE; }
    public static InstinctType killerInstinct() { return KILLER_INSTINCT; }
    public static InstinctType observerRoleColor() { return OBSERVER_ROLE_COLOR; }
    public static InstinctType targetRoleColor() { return TARGET_ROLE_COLOR; }
    public static InstinctType custom(int color) { return new InstinctType(Kind.CUSTOM, color, null); }
    public static InstinctType customWithFunction(ColorFunction function) {
        Objects.requireNonNull(function, "colorFunction must not be null");
        return new InstinctType(Kind.CUSTOM_WITH_FUNCTION, 0, function);
    }
    public int getColor() {
        if (kind != Kind.CUSTOM) {
            throw new IllegalStateException("getColor() can only be called when kind is CUSTOM. But actual kind: " + kind);
        }
        return fixedColor;
    }
    public InstinctType getTrueInstinct(Player self, Player target, SRERole selfRole, SRERole targetRole) {
        return switch (kind) {
            case CUSTOM_WITH_FUNCTION -> colorFunction.getInstinct(self, target, selfRole, targetRole);
            default -> this;
        };
    }
    public boolean isDefault() { return kind == Kind.DEFAULT; }
    public boolean isNone() { return kind == Kind.NONE; }
    public boolean isKillerInstinct() { return kind == Kind.KILLER_INSTINCT; }
    public boolean isObserverRoleColor() { return kind == Kind.OBSERVER_ROLE_COLOR; }
    public boolean isTargetRoleColor() { return kind == Kind.TARGET_ROLE_COLOR; }
    public boolean isCustom() { return kind == Kind.CUSTOM; }
    public boolean isCustomWithFunction() { return kind == Kind.CUSTOM_WITH_FUNCTION; }
    public static InstinctType[] values() {
        return new InstinctType[] {
                DEFAULT, NONE, KILLER_INSTINCT, OBSERVER_ROLE_COLOR, TARGET_ROLE_COLOR
        };
    }
    public static InstinctType valueOf(String name) {
        if (name == null) { throw new NullPointerException("Name is null"); }
        return switch (name) {
            case "DEFAULT" -> DEFAULT;
            case "NONE" -> NONE;
            case "KILLER_INSTINCT" -> KILLER_INSTINCT;
            case "OBSERVER_ROLE_COLOR" -> OBSERVER_ROLE_COLOR;
            case "TARGET_ROLE_COLOR" -> TARGET_ROLE_COLOR;
            case "CUSTOM" ->
                throw new IllegalArgumentException("CUSTOM is not a constant. Use custom(int) to create.");
            case "CUSTOM_WITH_FUNCTION" ->
                throw new IllegalArgumentException(
                        "CUSTOM_WITH_FUNCTION is not a constant. Use customWithFunction(ColorFunction) to create.");
            default -> throw new IllegalArgumentException("Unknown constant: " + name);
        };
    }
    public Kind getKind() { return kind; }
    @Override public boolean equals(Object o) {
        if (this == o)
            return true;
        if (o == null || getClass() != o.getClass())
            return false;
        InstinctType that = (InstinctType) o;
        return kind == that.kind && fixedColor == that.fixedColor && Objects.equals(colorFunction, that.colorFunction);
    }
    @Override public int hashCode() { return Objects.hash(kind, fixedColor, colorFunction); }
    @Override public String toString() {
        return switch (kind) {
            case CUSTOM -> "CUSTOM(" + Integer.toHexString(fixedColor) + ")";
            case CUSTOM_WITH_FUNCTION -> "CUSTOM_WITH_FUNCTION(" + colorFunction + ")";
            default -> kind.name();
        };
    }
}
