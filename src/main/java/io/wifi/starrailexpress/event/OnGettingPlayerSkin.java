// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.event;
import io.wifi.starrailexpress.client.util.SREClientUtils;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.PlayerSkin.Model;
import net.minecraft.resources.ResourceLocation;
import static net.fabricmc.fabric.api.event.EventFactory.createArrayBacked;
@Environment(EnvType.CLIENT)
public interface OnGettingPlayerSkin {
    public static class PlayerSkinResult {
        public static PlayerSkinResult DEFAULT = new PlayerSkinResult(null, 0, false);
        public static PlayerSkinResult SKIP = new PlayerSkinResult(null, -1, false);
        public final ResourceLocation texture;
        public final PlayerSkin playerSkin;
        public final int type;
        public final boolean isSlim;
        public static PlayerSkinResult alexSlim() {
            return new PlayerSkinResult(ResourceLocation.withDefaultNamespace("textures/entity/player/slim/alex.png"), true);
        }
        public static PlayerSkinResult steveWide() {
            return new PlayerSkinResult(ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png"), false);
        }
        public PlayerSkinResult(PlayerSkin playerSkin) {
            this.texture = null;
            this.type = 2;
            this.playerSkin = playerSkin;
            this.isSlim = false;
        }
        public static PlayerSkinResult texture(ResourceLocation texture, boolean isSlim) {
            return new PlayerSkinResult(texture, isSlim);
        }
        public static PlayerSkinResult playerSkin(PlayerSkin playerSkin) { return new PlayerSkinResult(playerSkin); }
        public static PlayerSkinResult playerSkin(ResourceLocation texture, Model model) {
            return playerSkin(new PlayerSkin(texture, null, null, null, model, true));
        }
        public PlayerSkinResult(ResourceLocation texture, boolean isSlim) {
            this.texture = texture;
            this.type = 1;
            this.isSlim = isSlim;
            this.playerSkin = null;
        }
        public PlayerSkinResult original() { return DEFAULT; }
        public PlayerSkinResult skip() { return SKIP; }
        private PlayerSkinResult(ResourceLocation texture, int type, boolean isSlim) {
            this.texture = texture;
            this.type = type;
            this.playerSkin = null;
            this.isSlim = isSlim;
        }
    }
    Event<OnGettingPlayerSkin> EVENT = createArrayBacked(OnGettingPlayerSkin.class, listeners -> (player, originalSkin) -> {
                for (OnGettingPlayerSkin listener : listeners) {
                    var a = listener.onGetSkin(player, originalSkin);
                    if (a != null && a != PlayerSkinResult.SKIP) { return a; }
                }
                return null;
            });
    PlayerSkinResult onGetSkin(AbstractClientPlayer abstractClientPlayerEntity, PlayerSkin originalSkin);

    java.util.List<java.util.function.Function<com.mojang.authlib.GameProfile, PlayerSkin>> PROFILE_SKINS =
            new java.util.concurrent.CopyOnWriteArrayList<>();
    static PlayerSkin profileSkin(com.mojang.authlib.GameProfile profile, PlayerSkin original) {
        for (var source : PROFILE_SKINS) {
            PlayerSkin replacement = source.apply(profile);
            if (replacement != null) return replacement;
        }
        return original;
    }
}
