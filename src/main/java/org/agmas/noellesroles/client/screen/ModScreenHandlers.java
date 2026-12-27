// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.screen;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.agmas.noellesroles.Noellesroles;
import java.util.UUID;
public class ModScreenHandlers {
    public static final ExtendedScreenHandlerType<PostmanScreenHandler, PostmanScreenHandler.OpenData> POSTMAN_SCREEN_HANDLER =
        Registry.register(BuiltInRegistries.MENU, ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "postman"),
            new ExtendedScreenHandlerType<>(
                (syncId, playerInventory, data) -> new PostmanScreenHandler(syncId, playerInventory, data),
                PostmanScreenHandler.OpenData.STREAM_CODEC
            )
        );
    public static final ExtendedScreenHandlerType<DetectiveInspectScreenHandler, UUID> DETECTIVE_INSPECT_SCREEN_HANDLER =
        Registry.register(BuiltInRegistries.MENU, ResourceLocation.fromNamespaceAndPath(Noellesroles.MOD_ID, "detective_inspect"),
            new ExtendedScreenHandlerType<>(
                (syncId, playerInventory, data) -> new DetectiveInspectScreenHandler(syncId, playerInventory, data),
                UUIDUtil.STREAM_CODEC.cast()
            )
        );
    public static void init() {
    }
}
