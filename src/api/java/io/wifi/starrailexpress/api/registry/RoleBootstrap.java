package io.wifi.starrailexpress.api.registry;

import io.wifi.starrailexpress.contract.role.RoleCatalogBridgeSpi.NativeRole;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.resources.ResourceLocation;

/** Fabric entrypoint. A behavior binding alone never adds an ID to the playable catalog. */
@FunctionalInterface
public interface RoleBootstrap {
    String KEY = "sre:role_bootstrap";
    void register(Context context);
    default boolean requiresClient() { return false; }
    default void onCommitted() {}

    interface Context extends RoleInteractions.Binder {
        <T> DataComponentType<T> registerComponentType(ResourceLocation id, DataComponentType<T> type);
        RoleSkillHandler registerSkillHandler(ResourceLocation id, RoleSkillHandler handler);
        RoleWinPredicate registerWinPredicate(ResourceLocation id, RoleWinPredicate predicate);
        void registerInventoryRules(ResourceLocation id, InventoryRules rules);
        void bindBehavior(NativeRole behavior);
        <T> T service(Class<T> type);
    }

    @FunctionalInterface
    interface RoleSkillHandler { boolean execute(RoleActionContext context); }

    @FunctionalInterface
    interface RoleWinPredicate { boolean testWin(RoleActionContext context); }
}
