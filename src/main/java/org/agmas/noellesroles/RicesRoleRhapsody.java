// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.api.ModInitializer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.agmas.noellesroles.client.screen.ModScreenHandlers;
import org.agmas.noellesroles.component.ModComponents;
import org.agmas.noellesroles.game.roles.innocence.athlete.AthletePlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.boxer.BoxerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.detective.AgentPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.psychologist.PsychologistPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.singer.SingerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.super_star.SuperStarPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.telegrapher.TelegrapherPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.conspirator.ConspiratorPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.trapper.TrapperPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.admirer.AdmirerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.puppeteer.PuppeteerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.slippery_ghost.SlipperyGhostPlayerComponent;
import org.agmas.noellesroles.init.FunnyItems;
import org.agmas.noellesroles.init.ModEffects;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.init.ModMenus;
import org.agmas.noellesroles.packet.*;
import org.agmas.noellesroles.register.RiceEventRegister;
import org.agmas.noellesroles.register.RicePacketTypeRegister;
import org.agmas.noellesroles.register.RiceReceiverRegister;
import org.agmas.noellesroles.role.BounsRoles;
import org.agmas.noellesroles.role.ModRoles;
import java.util.ArrayList;
import static org.agmas.noellesroles.Noellesroles.LOGGER;
import static org.agmas.noellesroles.Noellesroles.MOD_ID;
public class RicesRoleRhapsody implements ModInitializer {
    public static final ArrayList<SRERole> VANILLA_ROLES = new ArrayList<>();
    public static final ArrayList<ResourceLocation> VANILLA_ROLE_IDS = new ArrayList<>();
    public static final CustomPacketPayload.Type<ConspiratorC2SPacket> CONSPIRATOR_PACKET = ConspiratorC2SPacket.ID;
    public static final CustomPacketPayload.Type<TelegrapherC2SPacket> TELEGRAPHER_PACKET = TelegrapherC2SPacket.ID;
    public static final CustomPacketPayload.Type<PostmanC2SPacket> POSTMAN_PACKET = PostmanC2SPacket.ID;
    public static final CustomPacketPayload.Type<DetectiveC2SPacket> DETECTIVE_PACKET = DetectiveC2SPacket.ID;
    public static final CustomPacketPayload.Type<BoxerAbilityC2SPacket> BOXER_ABILITY_PACKET = BoxerAbilityC2SPacket.ID;
    public static final CustomPacketPayload.Type<StalkerGazeC2SPacket> STALKER_GAZE_PACKET = StalkerGazeC2SPacket.ID;
    public static final CustomPacketPayload.Type<StalkerDashC2SPacket> STALKER_DASH_PACKET = StalkerDashC2SPacket.ID;
    public static final CustomPacketPayload.Type<AthleteAbilityC2SPacket> ATHLETE_ABILITY_PACKET = AthleteAbilityC2SPacket.ID;
    public static final CustomPacketPayload.Type<AdmirerGazeC2SPacket> ADMIRER_GAZE_PACKET = AdmirerGazeC2SPacket.ID;
    public static final CustomPacketPayload.Type<TrapperC2SPacket> TRAPPER_PACKET = TrapperC2SPacket.ID;
    public static final CustomPacketPayload.Type<TrapperSwitchC2SPacket> TRAPPER_SWITCH_PACKET = TrapperSwitchC2SPacket.ID;
    public static final CustomPacketPayload.Type<StarAbilityC2SPacket> STAR_ABILITY_PACKET = StarAbilityC2SPacket.ID;
    public static final CustomPacketPayload.Type<SingerAbilityC2SPacket> SINGER_ABILITY_PACKET = SingerAbilityC2SPacket.ID;
    public static final CustomPacketPayload.Type<VeteranDashC2SPacket> VETERAN_DASH_PACKET = VeteranDashC2SPacket.ID;
    public static final CustomPacketPayload.Type<PsychologistC2SPacket> PSYCHOLOGIST_PACKET = PsychologistC2SPacket.ID;
    public static final CustomPacketPayload.Type<PuppeteerC2SPacket> PUPPETEER_PACKET = PuppeteerC2SPacket.ID;
    public static final CustomPacketPayload.Type<CreeperAbilityC2SPacket> CREEPER_ABILITY_PACKET = CreeperAbilityC2SPacket.ID;
    public static final CustomPacketPayload.Type<ShadowFalconAbilityC2SPacket> SHADOW_FALCON_ABILITY_PACKET = ShadowFalconAbilityC2SPacket.ID;
    public static final CustomPacketPayload.Type<PilotRemoveJetpackC2SPacket> PILOT_REMOVE_JETPACK_PACKET = PilotRemoveJetpackC2SPacket.ID;
    public static final CustomPacketPayload.Type<BuilderAbilityC2SPacket> BUILDER_ABILITY_PACKET = BuilderAbilityC2SPacket.ID;
    public static final CustomPacketPayload.Type<LockGameC2Packet> LOCK_GAME_PACKET = LockGameC2Packet.ID;
    public static final CustomPacketPayload.Type<KeyForgeGameC2Packet> KEY_FORGE_GAME_PACKET = KeyForgeGameC2Packet.ID;
    @Override public void onInitialize() {
    }
    public static void onInitialize1() {
        initVanillaRoles();
        ModEffects.init();
        FunnyItems.init();
        ModEntities.init();
        ModMenus.initialize();
        ModScreenHandlers.init();
        registerPackets();
        registerEvents();
        org.agmas.noellesroles.scene.SceneRuntimeEvents.register();
        org.agmas.noellesroles.game.roles.killer.imitator.ImitatorSkillRegistry.registerAll();
        RiceEventRegister.registerPuppeteerBodyCollect();
    }
    private static void initVanillaRoles() {
        VANILLA_ROLES.add(TMMRoles.KILLER);
        VANILLA_ROLES.add(TMMRoles.VIGILANTE);
        VANILLA_ROLES.add(TMMRoles.CIVILIAN);
        VANILLA_ROLES.add(TMMRoles.LOOSE_END);
        VANILLA_ROLE_IDS.add(TMMRoles.KILLER.identifier());
        VANILLA_ROLE_IDS.add(TMMRoles.VIGILANTE.identifier());
        VANILLA_ROLE_IDS.add(TMMRoles.CIVILIAN.identifier());
        VANILLA_ROLE_IDS.add(TMMRoles.LOOSE_END.identifier());
    }
    private static void registerPackets() {
        RicePacketTypeRegister.registerPayloadTypes();
        RiceReceiverRegister.registerReceivers();
    }
    private static void registerEvents() {
    }
    public static Player findAttackerWithWeapon(Player victim, boolean isKnife) {
        for (Player player : victim.level().players()) {
            if (player.equals(victim))
                continue;
            if (!GameUtils.isPlayerAliveAndSurvival(player))
                continue;
            if (player.distanceToSqr(victim) > 25)
                continue;
            ItemStack mainHand = player.getMainHandItem();
            if (isKnife && mainHand.is(io.wifi.starrailexpress.index.TMMItems.KNIFE)) { return player; }
            if (!isKnife && mainHand.is(io.wifi.starrailexpress.index.TMMItems.BAT)) { return player; }
        }
        return null;
    }
    public static void onRoleAssigned(Player player, SRERole role) {
        if (!role.equals(ModRoles.STALKER)) {
            StalkerPlayerComponent stalkerComp = ModComponents.STALKER.getNullable(player);
            if (stalkerComp != null && stalkerComp.isActiveStalker()) { stalkerComp.clearAll(); }
        }
        if (!role.equals(ModRoles.ADMIRER)) {
            AdmirerPlayerComponent admirerComp = ModComponents.ADMIRER.getNullable(player);
            if (admirerComp != null && admirerComp.isActiveAdmirer()) { admirerComp.clearAll(); }
        }
        if (!role.equals(ModRoles.PUPPETEER)) {
            PuppeteerPlayerComponent puppeteerComp = ModComponents.PUPPETEER.getNullable(player);
            if (puppeteerComp != null && puppeteerComp.isActivePuppeteer() && !puppeteerComp.isControllingPuppet) {
                puppeteerComp.clearAll();
            }
        }
        if (role.equals(ModRoles.AVENGER)) {
        }
        if (role.equals(ModRoles.CONSPIRATOR)) {
            ConspiratorPlayerComponent conspiratorComponent = ModComponents.CONSPIRATOR.get(player);
            conspiratorComponent.init();
        }
        if (role.equals(ModRoles.PRANKSTER)) {
            SlipperyGhostPlayerComponent slipperyGhostComponent = ModComponents.PRANKSTER.get(player);
            slipperyGhostComponent.init();
        }
        if (role.equals(ModRoles.ENGINEER)) {
        }
        if (role.equals(ModRoles.FIGHTER)) {
            BoxerPlayerComponent boxerComponent = ModComponents.FIGHTER.get(player);
            boxerComponent.init();
        }
        if (role.equals(ModRoles.SILENCER)) {
            org.agmas.noellesroles.game.roles.killer.silencer.SilencerPlayerComponent silencerComponent =
                org.agmas.noellesroles.game.roles.killer.silencer.SilencerPlayerComponent.KEY.get(player);
            silencerComponent.init();
        }
        if (role.equals(ModRoles.AGENT)) {
            AgentPlayerComponent detectiveComponent = ModComponents.AGENT.get(player);
            detectiveComponent.init();
        }
        if (role.equals(BounsRoles.TELEGRAPHER)) {
            TelegrapherPlayerComponent telegrapherComponent = ModComponents.TELEGRAPHER.get(player);
            telegrapherComponent.init();
        }
        if (role.equals(ModRoles.STALKER)) {
            StalkerPlayerComponent stalkerComponent = ModComponents.STALKER.get(player);
            stalkerComponent.init();
        }
        if (role.equals(ModRoles.ATHLETE)) {
            AthletePlayerComponent athleteComponent = ModComponents.ATHLETE.get(player);
            athleteComponent.init();
        }
        if (role.equals(ModRoles.ADMIRER)) {
            AdmirerPlayerComponent admirerComponent = ModComponents.ADMIRER.get(player);
            admirerComponent.init();
        }
        if (role.equals(ModRoles.TRAPPER)) {
            TrapperPlayerComponent trapperComponent = ModComponents.TRAPPER.get(player);
            trapperComponent.init();
        }
        if (role.equals(ModRoles.SUPERSTAR)) {
            SuperStarPlayerComponent starComponent = ModComponents.STAR.get(player);
            starComponent.init();
        }
        if (role.equals(ModRoles.VETERAN)) {
        }
        if (role.equals(ModRoles.SINGER)) {
            SingerPlayerComponent singerComponent = ModComponents.SINGER.get(player);
            singerComponent.init();
        }
        if (role.equals(ModRoles.PSYCHOLOGIST)) {
            PsychologistPlayerComponent psychComponent = ModComponents.PSYCHOLOGIST.get(player);
            psychComponent.init();
        }
        if (role.equals(ModRoles.PUPPETEER)) {
            PuppeteerPlayerComponent puppeteerComponent = ModComponents.PUPPETEER.get(player);
            SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(player.level());
            boolean isGameRunning = gameWorld != null && gameWorld.isRunning();
            if (isGameRunning && puppeteerComponent.isPuppeteerMarked) {
                LOGGER.info("Puppeteer returned to body - keeping existing state");
            } else {
                LOGGER.info("Puppeteer reset - new game or new puppeteer assignment");
                puppeteerComponent.init();
            }
        }
        if (role.equals(ModRoles.BUILDER)) {
            org.agmas.noellesroles.game.roles.innocence.builder.BuilderPlayerComponent builderComponent = org.agmas.noellesroles.component.ModComponents.BUILDER.get(player);
            builderComponent.init();
        }
    }
    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MOD_ID, path); }
    public static boolean isVanillaRole(SRERole role) { return VANILLA_ROLES.contains(role); }
    public static boolean isVanillaRole(ResourceLocation roleId) { return VANILLA_ROLE_IDS.contains(roleId); }
}
