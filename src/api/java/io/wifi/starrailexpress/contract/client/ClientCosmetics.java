package io.wifi.starrailexpress.contract.client;

import java.util.Objects;
import java.util.UUID;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** Client-only, live appearance decisions. Consumers never need the underlying config or modifier state. */
public final class ClientCosmetics {
    private ClientCosmetics() {}

    public interface Provider {
        /** Hidden and unresolved appearances must never reveal the real wearer's equipment. */
        @Nullable UUID visibleHatOwner(AbstractClientPlayer player, @Nullable UUID viewer);
        int mainHandChargeTicks(AbstractClientPlayer player, int fallback);
        boolean disableScreenShake();
        default boolean lowMotion() { return false; }
        default @Nullable ResourceLocation cameraProfile(ResourceLocation role) { return null; }
        /** Client-cached total matches played for the given player, or 0 if unavailable. */
        default int totalGamesPlayed(@Nullable UUID playerId) { return 0; }
    }

    private static volatile Provider provider;

    public static void install(Provider value) {
        provider = Objects.requireNonNull(value);
    }

    public static Provider current() {
        return Objects.requireNonNull(provider, "Client cosmetics have not been initialized");
    }
}
