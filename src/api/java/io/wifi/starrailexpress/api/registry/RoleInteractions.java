package io.wifi.starrailexpress.api.registry;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/** Bind handlers at role bootstrap. The active role's interaction_audit component selects them. */
public final class RoleInteractions {
    private RoleInteractions() {}

    public interface Binder {
        void registerAcceptedUse(ResourceLocation id, Predicate<ServerPlayer> recording, AcceptedUse accepted);
        void registerFishing(ResourceLocation id, Predicate<ItemStack> restricted, FishingHandler handler);
    }

    @FunctionalInterface
    public interface AcceptedUse {
        void record(ServerPlayer player, InteractionHand hand, ItemStack before, @Nullable BlockHitResult hit);
    }
    public record UseHandler(Predicate<ServerPlayer> recording, AcceptedUse accepted) {}
    public record FishingRetrieveContext(FishingHook hook, ItemStack rod, int nibble) {
        public boolean hasNibble() { return nibble > 0; }
    }
    @FunctionalInterface
    public interface FishingHandler {
        /** Return the durability cost, or null to use vanilla fishing. */
        @Nullable Integer retrieve(FishingRetrieveContext context);
    }

    private static final Map<ResourceLocation, UseHandler> USE = new HashMap<>();
    private static final Map<ResourceLocation, FishingHandler> FISHING = new HashMap<>();
    private static Predicate<ItemStack> restrictedRods = rod -> false;

    static Runnable checkpoint() {
        var uses = new HashMap<>(USE);
        var fishing = new HashMap<>(FISHING);
        var rods = restrictedRods;
        return () -> {
            USE.clear();
            USE.putAll(uses);
            FISHING.clear();
            FISHING.putAll(fishing);
            restrictedRods = rods;
        };
    }

    static void acceptedUse(ResourceLocation id, Predicate<ServerPlayer> recording, AcceptedUse accepted) {
        var handler = new UseHandler(Objects.requireNonNull(recording), Objects.requireNonNull(accepted));
        if (USE.putIfAbsent(Objects.requireNonNull(id), handler) != null)
            throw new IllegalArgumentException("Duplicate interaction handler " + id);
    }

    static void fishing(ResourceLocation id, Predicate<ItemStack> restricted, FishingHandler handler) {
        Objects.requireNonNull(restricted);
        if (FISHING.putIfAbsent(Objects.requireNonNull(id), Objects.requireNonNull(handler)) != null)
            throw new IllegalArgumentException("Duplicate fishing handler " + id);
        restrictedRods = restrictedRods.or(restricted);
    }

    public static boolean hasUse(ResourceLocation id) { return USE.containsKey(id); }
    public static boolean hasFishing(ResourceLocation id) { return FISHING.containsKey(id); }
    static @Nullable UseHandler use(ResourceLocation id) { return USE.get(id); }
    static @Nullable FishingHandler fishing(ResourceLocation id) { return FISHING.get(id); }
    static boolean restrictedRod(ItemStack rod) { return restrictedRods.test(rod); }
}
