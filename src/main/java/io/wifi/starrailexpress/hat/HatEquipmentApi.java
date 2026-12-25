// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.hat;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.SREClientConfig;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.mirror.MirrorPlayerCopy;
import io.wifi.starrailexpress.event.OnResolveDisplayedSkinOwner;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.player.Player;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.client.ClientAmonState;
import org.agmas.noellesroles.client.ClientEmbalmerState;
import org.agmas.noellesroles.client.ClientSkincrawlerState;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SkinSplitPersonalityComponent;
import java.util.UUID;
public final class HatEquipmentApi {
    /** Sentinel owner UUID for players concealed by fixed/anonymous/built-in skins so downstream wearables hide instead of leaking self. */
    public static final UUID ANONYMOUS_OWNER_UUID = new UUID(0L, 0L);

    private HatEquipmentApi() {}
    @Environment(EnvType.CLIENT)
    public static void registerDefaultOwnerResolvers() {
        OnResolveDisplayedSkinOwner.EVENT.register(player -> {
            if (SRE.isLobby || SREClient.isInLobby) return null;
            if (player.hasEffect(ModEffects.DISGUISE) || isConcealedByFixedSkin(player)) {
                return ANONYMOUS_OWNER_UUID;
            }
            UUID shuffled = resolveShuffledTarget(player);
            if (shuffled != null) return shuffled;
            var split = SkinSplitPersonalityComponent.KEY.getNullable(player);
            if (split != null && split.getSkinToAppearAs() != null) return split.getSkinToAppearAs();
            var morph = MorphlingPlayerComponent.KEY.getNullable(player);
            if (morph != null && morph.getMorphTicks() > 0 && morph.disguise != null) return morph.disguise;
            UUID replacement = ClientEmbalmerState.replacement(player.getUUID());
            if (replacement != null) return replacement;
            UUID stolen = ClientSkincrawlerState.stolenSkinFor(player.getUUID());
            if (stolen != null) return stolen;
            return ClientAmonState.disguiseTargetFor(player.getUUID());
        });
    }
    @Environment(EnvType.CLIENT)
    public static boolean isConcealedByFixedSkin(AbstractClientPlayer player) {
        if (SRE.isLobby || SREClient.isInLobby) return false;
        UUID uuid = player instanceof MirrorPlayerCopy mirror ? mirror.getSourceId() : player.getUUID();
        if (SREClient.PLAYER_PSYCHO_CACHE.getOrDefault(uuid, false)) return true;
        if (SREClient.getLooseEndPenalty()) return true;
        if (SREClient.gameComponent != null
                && (SREClient.gameComponent.isPublicLooseEndVisual(uuid)
                || SREClient.gameComponent.getPublicSkinRole(uuid) != null)) return true;
        if (RoleUtils.isPlayerTheJob(player, TMMRoles.LOOSE_END)
                || RoleUtils.isPlayerTheJob(player, SpecialGameModeRoles.SUPER_LOOSE_END)) return true;
        if (SREClient.gameComponent != null) {
            SRERole role = SREClient.gameComponent.getRole(uuid);
            if (role != null) {
                boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
                if (role.getNormalSkin(player, slim) != null) return true;
            }
        }
        return false;
    }
    @Environment(EnvType.CLIENT)
    private static UUID resolveShuffledTarget(AbstractClientPlayer player) {
        final var level = player.level();
        if (level == null) return null;
        var worldModifiers = WorldModifierComponent.KEY.getNullable(level);
        if (worldModifiers != null && worldModifiers.isModifier(player, SEModifiers.JEB_)) {
            UUID target = NoellesrolesClient.JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.get(player.getUUID());
            if (target != null && !target.equals(player.getUUID())) {
                return target;
            }
            return ANONYMOUS_OWNER_UUID;
        }
        if (SREClient.moodComponent == null) return null;
        if (!NoellesrolesClient.SHUFFLED_PLAYER_ENTRIES_CACHE.containsKey(player.getUUID())) return null;
        var config = ConfigWorldComponent.KEY.getNullable(level);
        if (config != null && config.insaneSeesMorphs && SREClient.moodComponent.isLowerThanDepressed()) {
            return NoellesrolesClient.SHUFFLED_PLAYER_ENTRIES_CACHE.get(player.getUUID());
        }
        return null;
    }
    @Environment(EnvType.CLIENT)
    public static UUID resolveDisplayedOwnerUuid(AbstractClientPlayer player) {
        UUID resolved = OnResolveDisplayedSkinOwner.EVENT.invoker().resolveDisplayedOwner(player);
        return resolved != null ? resolved : player.getUUID();
    }
    @Environment(EnvType.CLIENT)
    public static String getDisplayedHatSkinName(AbstractClientPlayer player) {
        SREClientConfig config = SREClientConfig.instance();
        if (config.hideAllHats) return "default";
        if (config.showOwnHatOnly && Minecraft.getInstance().player != null
                && !player.getUUID().equals(Minecraft.getInstance().player.getUUID())) return "default";
        if (player.hasEffect(ModEffects.DISGUISE) || isConcealedByFixedSkin(player)) return "default";
        return "default";
    }
    public static String getServerHatSkinName(Player player) { return "default"; }
}
