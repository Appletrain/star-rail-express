package io.wifi.starrailexpress.contract.client;

/** Client entrypoints may replace the built-in inventory introduction independently of other panels. */
public final class ClientUiFeatureFlags {
    private static volatile boolean builtinIntroOverlayEnabled = true;

    private ClientUiFeatureFlags() {}

    public static boolean isBuiltinIntroOverlayEnabled() {
        return builtinIntroOverlayEnabled;
    }

    public static void setBuiltinIntroOverlayEnabled(boolean enabled) {
        builtinIntroOverlayEnabled = enabled;
    }
}
