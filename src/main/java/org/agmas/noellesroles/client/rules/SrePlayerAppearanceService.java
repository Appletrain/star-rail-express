// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client.rules;

import com.mojang.blaze3d.vertex.PoseStack;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.cca.SREPlayerPsychoComponent;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.mirror.MirrorPlayerCopy;
import io.wifi.starrailexpress.client.util.ClientSkinCache;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.event.OnGettingPlayerSkin;
import io.wifi.starrailexpress.event.OnGettingPlayerSkin.PlayerSkinResult;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import io.wifi.starrailexpress.index.TMMEntities;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.noellesroles.ConfigWorldComponent;
import org.agmas.noellesroles.client.JebBuiltInSkins;
import org.agmas.noellesroles.client.LeatherPigDisguiseRenderer;
import org.agmas.noellesroles.client.NoellesrolesClient;
import org.agmas.noellesroles.content.effects.TimeStopEffect;
import org.agmas.noellesroles.game.roles.innocence.salted_fish.SaltedFishPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.morphling.MorphlingPlayerComponent;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.client.StupidExpressClient;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SkinSplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import static org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent.isPlayerBodyEntity;
import static org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent.playerBodyEntities;

final class SrePlayerAppearanceService {
    private SrePlayerAppearanceService() {}

    static PlayerSkin skin(AbstractClientPlayer self, PlayerSkin originalSkin) {
        var profile = self.getGameProfile();
        var override = OnGettingPlayerSkin.profileSkin(profile, null);
        if (override != null) return override;
        if (SRE.isLobby)
            return originalSkin;
        if (SREClient.isInLobby)
            return originalSkin;
        Minecraft client = Minecraft.getInstance();
        if (client == null || client.level == null)
            return originalSkin;
        PlayerSkinResult result = OnGettingPlayerSkin.EVENT.invoker().onGetSkin(self, originalSkin);
        if (result == null || result.type == 0 || result.type == -1) { return originalSkin; }
        if (result.type == 2 && result.playerSkin != null) { return result.playerSkin; }
        return originalSkin;
    }

    private static final ThreadLocal<Boolean> RESOLVING = ThreadLocal.withInitial(() -> false);
    private static UUID effectivePlayerUuid(AbstractClientPlayer player) {
        return player instanceof MirrorPlayerCopy mirror ? mirror.getSourceId() : player.getUUID();
    }
    private static boolean hasActiveJeb(AbstractClientPlayer player) {
        if (player == null || SRE.isLobby || SREClient.isInLobby || player.hasEffect(ModEffects.DISGUISE)) {
            return false;
        }
        final var level = player.level();
        if (level == null) { return false; }
        var worldModifiers = WorldModifierComponent.KEY.getNullable(level);
        return worldModifiers != null && worldModifiers.isModifier(effectivePlayerUuid(player), SEModifiers.JEB_);
    }
    private static UUID getShuffledTarget(AbstractClientPlayer player) {
        if (player == null || SRE.isLobby || SREClient.isInLobby) { return null; }
        final var level = player.level();
        if (level == null) { return null; }
        UUID effectiveUuid = effectivePlayerUuid(player);
        var worldModifiers = WorldModifierComponent.KEY.getNullable(level);
        if (worldModifiers != null && worldModifiers.isModifier(effectiveUuid, SEModifiers.JEB_)) {
            UUID target = NoellesrolesClient.JEB_SHUFFLED_PLAYER_ENTRIES_CACHE.get(effectiveUuid);
            return target != null && !target.equals(effectiveUuid) ? target : null;
        }
        if (SREClient.moodComponent == null) { return null; }
        if (!NoellesrolesClient.SHUFFLED_PLAYER_ENTRIES_CACHE.containsKey(effectiveUuid)) { return null; }
        var configWorld = ConfigWorldComponent.KEY.getNullable(level);
        if (configWorld != null && configWorld.insaneSeesMorphs && SREClient.moodComponent.isLowerThanDepressed()) {
            return NoellesrolesClient.SHUFFLED_PLAYER_ENTRIES_CACHE.get(effectiveUuid);
        }
        return null;
    }

    private static PlayerSkin cachedSkin(UUID id) {
        var playerInfo = id == null ? null : ClientSkinCache.getCachedPlayerInfo(id);
        return playerInfo == null ? null : playerInfo.getSkin();
    }

    private static PlayerSkin jebSkin(AbstractClientPlayer player) {
        if (!hasActiveJeb(player)) return null;
        var shuffled = cachedSkin(getShuffledTarget(player));
        return shuffled != null && shuffled.texture() != null ? shuffled : JebBuiltInSkins.getOrAssign(effectivePlayerUuid(player));
    }

    private static UUID morphTarget(AbstractClientPlayer player) {
        var morph = MorphlingPlayerComponent.KEY.getNullable(player);
        return morph != null && morph.getMorphTicks() > 0 ? morph.disguise : null;
    }

    private static UUID splitTarget(AbstractClientPlayer player) {
        var split = SkinSplitPersonalityComponent.KEY.getNullable(player);
        return split == null ? null : split.getSkinToAppearAs();
    }

    static ResourceLocation cape(AbstractClientPlayer player, ResourceLocation original) {
        if (player == null || RESOLVING.get()) return original;
        try {
            RESOLVING.set(true);
            UUID target = getShuffledTarget(player);
            if (hasActiveJeb(player)) {
                var skin = cachedSkin(target);
                return skin == null ? null : skin.capeTexture();
            }
            if (target == null) target = splitTarget(player);
            if (target != null) {
                var skin = cachedSkin(target);
                return skin == null ? original : skin.capeTexture();
            }
            var disguise = morphTarget(player);
            if (disguise != null) {
                var skin = cachedSkin(disguise);
                if (skin != null && skin.capeTexture() != null) return skin.capeTexture();
                var local = Minecraft.getInstance().player;
                if (local != null && local != player && disguise.equals(local.getUUID())) return local.getSkin().capeTexture();
            }
            return original;
        } finally {
            RESOLVING.set(false);
        }
    }

    private static boolean isLooseEndVisual(AbstractClientPlayer player) {
        if (player == null) return false;
        UUID uuid = effectivePlayerUuid(player);
        if (SREClient.gameComponent != null && SREClient.gameComponent.isPublicLooseEndVisual(uuid)) {
            return true;
        }
        return RoleUtils.isPlayerTheJob(player, TMMRoles.LOOSE_END)
                || RoleUtils.isPlayerTheJob(player, SpecialGameModeRoles.SUPER_LOOSE_END);
    }

    static ResourceLocation roleTexture(AbstractClientPlayer player) {
        if (player == null || SRE.isLobby || SREClient.isInLobby || player.hasEffect(ModEffects.DISGUISE)) return null;
        if (SREClient.gameComponent == null) return null;
        if (isLooseEndVisual(player)) {
            return SRE.id("textures/entity/custom_psycho/th_sariel.png");
        }
        UUID uuid = effectivePlayerUuid(player);
        var role = SREClient.gameComponent.getRole(uuid);
        var skinRole = role != null ? role : SREClient.gameComponent.getPublicSkinRole(uuid);
        boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
        if (skinRole != null) {
            var normal = skinRole.getNormalSkin(player, slim);
            if (normal != null) return normal;
        }
        if (!SREClient.PLAYER_PSYCHO_CACHE.getOrDefault(uuid, false)) return null;
        var psycho = SREPlayerPsychoComponent.KEY.getNullable(player);
        if (psycho != null && psycho.psychoSkinRoleId != null) {
            role = TMMRoles.ROLES.getOrDefault(psycho.psychoSkinRoleId, role);
        }
        if (role != null) {
            var texture = role.getPsychoSkin(player, slim);
            if (texture != null) return texture;
        }
        return SRE.watheId(slim ? "textures/entity/psycho_thin.png" : "textures/entity/psycho.png");
    }

    static ResourceLocation texture(AbstractClientPlayer player) {
        if (player == null || RESOLVING.get() || player.hasEffect(ModEffects.DISGUISE)) return null;
        try {
            RESOLVING.set(true);
            var texture = roleTexture(player);
            if (texture != null) return texture;
            var jeb = jebSkin(player);
            if (jeb != null) return jeb.texture();
            var target = getShuffledTarget(player);
            if (target == null) target = splitTarget(player);
            if (target == null) target = morphTarget(player);
            var skin = cachedSkin(target);
            return skin == null ? null : skin.texture();
        } finally {
            RESOLVING.set(false);
        }
    }

    static PlayerSkin handSkin(AbstractClientPlayer player) {
        if (player == null || player.level() == null) return null;
        if (player.hasEffect(ModEffects.DISGUISE) || isLooseEndVisual(player)) return null;
        var jeb = jebSkin(player);
        if (jeb != null) return jeb;
        var split = SplitPersonalityComponent.KEY.getNullable(player);
        if (split != null && split.getTemporaryRevivalStartTick() <= 0 && !split.isDeath()
                && !split.isCurrentlyActive() && split.getMainPersonality() != null) {
            return cachedSkin(split.getMainPersonality());
        }
        var skin = cachedSkin(morphTarget(player));
        return skin != null ? skin : cachedSkin(getShuffledTarget(player));
    }

    private static void clearFakeBody(UUID playerUuid, ClientLevel clientLevel) {
        isPlayerBodyEntity.remove(playerUuid);
        PlayerBodyEntity body = playerBodyEntities.remove(playerUuid);
        if (body != null) {
            if (clientLevel != null) {
                clientLevel.removeEntity(body.getId(), Entity.RemovalReason.DISCARDED);
            }
            body.discard();
        }
    }

    static boolean drawPlayer(AbstractClientPlayer player, float yaw, float partialTick,
            PoseStack poses, MultiBufferSource buffers, int light) {
        if (player == null) return false;
        updateFrozenPose(player);
        if (drawFakeBody(player)) return true;
        if (LeatherPigDisguiseRenderer.shouldDisguise(player)
                && LeatherPigDisguiseRenderer.render(player, yaw, partialTick, poses, buffers, light)) return true;
        var fish = SaltedFishPlayerComponent.KEY.getNullable(player);
        if (fish != null && fish.isActive()) return true;
        if (player == Minecraft.getInstance().player && StupidExpressClient.isSplitPerson) return true;
        var split = SplitPersonalityComponent.KEY.getNullable(player);
        return split != null && split.getMainPersonality() != null
                && split.getTemporaryRevivalStartTick() <= 0 && !split.isDeath()
                && !split.isCurrentlyActive();
    }

    private static boolean drawFakeBody(AbstractClientPlayer player) {
        ClientLevel clientLevel = player.clientLevel;
        if (clientLevel == null) {
            return false;
        }
        UUID playerUuid = player.getUUID();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(clientLevel);
        if (player.isSpectator()
                || !GameUtils.isPlayerAliveAndSurvival(player)
                || gameWorld == null
                || !gameWorld.isRunning()) {
            clearFakeBody(playerUuid, clientLevel);
            return false;
        }
        InsaneKillerPlayerComponent component = InsaneKillerPlayerComponent.KEY.getNullable(player);
        if (component != null && component.isActive) {
            isPlayerBodyEntity.put(playerUuid, true);
            PlayerBodyEntity existing = playerBodyEntities.get(playerUuid);
            if (existing == null || existing.isRemoved() || existing.level() != clientLevel
                    || clientLevel.getEntity(existing.getId()) == null) {
                if (existing != null) {
                    existing.discard();
                }
                final var body = new PlayerBodyEntity(TMMEntities.PLAYER_BODY, clientLevel);
                body.setPlayerUuid(playerUuid);
                Vec3 look = player.getLookAngle();
                Vec3 spawnOffset = look.lengthSqr() > 1.0e-6 ? look.normalize() : Vec3.ZERO;
                Vec3 spawnPos = player.position().add(spawnOffset);
                body.moveTo(spawnPos.x(), player.getY(), spawnPos.z(), 0, 0f);
                clientLevel.addEntity(body);
                playerBodyEntities.put(playerUuid, body);
                existing = body;
            }
            Entity entity = clientLevel.getEntity(existing.getId());
            if (entity != null) {
                entity.setPos(player.getX(), player.getY(), player.getZ());
                entity.setYHeadRot(0);
            }
            return true;
        }
        clearFakeBody(playerUuid, clientLevel);
        return false;
    }

    private static void updateFrozenPose(AbstractClientPlayer target) {
        var self = Minecraft.getInstance().player;
        if (self == null || !self.hasEffect(ModEffects.TIME_STOP)) return;
        if (TimeStopEffect.canMovePlayers.contains(target.getUUID())
                && TimeStopEffect.canMovePlayers.contains(self.getUUID())) return;
        var replacement = NoellesrolesClient.lastTimeStopRenderPlayer.get(target.getUUID());
        if (replacement == null && target.level() instanceof ClientLevel clientLevel) {
            replacement = NoellesrolesClient.captureFrozenPlayerSnapshotIfAbsent(clientLevel, target);
        }
        if (replacement == null) return;
        target.setPos(replacement.getX(), replacement.getY(), replacement.getZ());
        target.setYHeadRot(replacement.getYHeadRot());
        target.setXRot(replacement.getXRot());
        target.setYBodyRot(replacement.yBodyRot);
        target.setYRot(replacement.getYRot());
        target.setPose(replacement.getPose());
        target.setDeltaMovement(0, 0, 0);
    }
}
