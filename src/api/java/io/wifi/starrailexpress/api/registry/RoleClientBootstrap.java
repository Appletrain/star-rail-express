package io.wifi.starrailexpress.api.registry;

import net.minecraft.resources.ResourceLocation;

/** Invoked only from physical client initialization. */
@FunctionalInterface
public interface RoleClientBootstrap {
    String KEY = "sre:role_client_bootstrap";
    void register(Context context);

    /**
     * For providers with an existing Fabric client initializer. Declare the class only under
     * {@link #KEY}. The host records a successful registration only after initialization returns.
     */
    @FunctionalInterface
    interface Initializer extends RoleClientBootstrap, net.fabricmc.api.ClientModInitializer {
        @Override default void register(Context context) { onInitializeClient(); }
    }

    interface Context {
        <T> T service(Class<T> type);
        void hud(ResourceLocation id, HudWidget widget);
        void registerController(ResourceLocation id, ClientRoleController controller);
    }
    @FunctionalInterface
    interface HudWidget {
        void draw(net.minecraft.client.gui.GuiGraphics graphics, float partialTick);
    }
}
