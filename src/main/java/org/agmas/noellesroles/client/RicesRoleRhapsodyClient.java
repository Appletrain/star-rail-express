// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.client;
import io.wifi.starrailexpress.cca.SREAbilityPlayerComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.client.gui.screen.map_dev.MapBuildHelperScreen;
import io.wifi.starrailexpress.content.item.map_dev.MapBuildHelperItem;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.agmas.noellesroles.client.renderer.*;
import org.agmas.noellesroles.client.screen.*;
import org.agmas.noellesroles.content.item.AreaMapItem;
import org.agmas.noellesroles.content.item.ConspiracyPageItem;
import org.agmas.noellesroles.content.item.DeductionBookItem;
import org.agmas.noellesroles.content.item.WrittenNoteItem;
import org.agmas.noellesroles.game.roles.innocence.athlete.AthletePlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.boxer.BoxerPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.monitor.MonitorPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.psychologist.PsychologistPlayerComponent;
import org.agmas.noellesroles.game.roles.innocence.super_star.SuperStarPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.insane_killer.InsaneKillerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.ninja.NinjaPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.shadow_falcon.ShadowFalconPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.stalker.StalkerPlayerComponent;
import org.agmas.noellesroles.game.roles.killer.water_ghost.WaterGhostPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.admirer.AdmirerPlayerComponent;
import org.agmas.noellesroles.game.roles.neutral.puppeteer.PuppeteerPlayerComponent;
import org.agmas.noellesroles.init.ModEntities;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.packet.*;
import org.agmas.noellesroles.role.ModRoles;
import static org.agmas.noellesroles.client.NoellesrolesClient.abilityBind;
@Environment(EnvType.CLIENT)
public class RicesRoleRhapsodyClient implements ClientModInitializer {
    @SuppressWarnings("unused")
    private static boolean stalkerGazingLastTick = false;
    private static boolean stalkerChargingLastTick = false;
    private static boolean admirerGazingLastTick = false;
    public static void reset() {
        stalkerGazingLastTick = false;
        stalkerChargingLastTick = false;
        admirerGazingLastTick = false;
    }
    @Override public void onInitializeClient() { registerClientEvents(); }
    public static void registerClientEvents() {
    }
    public static void setupItemCallbacks() {
        MapBuildHelperItem.openScreenCallback = (p) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null)
                return false;
            HitResult hitResult = client.hitResult;
            if (hitResult.getType() == HitResult.Type.BLOCK) {
                BlockHitResult blockHitResult = (BlockHitResult) hitResult;
                BlockPos blockPos = blockHitResult.getBlockPos();
                client.setScreen(new MapBuildHelperScreen(blockPos));
                return true;
            } else {
                client.setScreen(new MapBuildHelperScreen(client.player.blockPosition().below()));
                return true;
            }
        };
        ConspiracyPageItem.openScreenCallback = () -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null)
                return;
            client.setScreen(new ConspiratorScreen());
        };
        DeductionBookItem.openScreenCallback = () -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null)
                return;
            client.setScreen(new DeductionBookScreen());
        };
        AreaMapItem.openScreenCallback = () -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null)
                return;
            client.setScreen(new org.agmas.noellesroles.client.screen.AreaMapScreen());
        };
        WrittenNoteItem.openScreenCallback = () -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null)
                return;
            client.setScreen(new RecorderScreen(client.player));
        };
    }
    public static void openConspiratorScreen() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null)
            return;
        ItemStack mainHand = client.player.getItemInHand(InteractionHand.MAIN_HAND);
        ItemStack offHand = client.player.getItemInHand(InteractionHand.OFF_HAND);
        if (mainHand.is(ModItems.CONSPIRACY_PAGE) || offHand.is(ModItems.CONSPIRACY_PAGE)) {
            client.execute(() -> {
                client.setScreen(new ConspiratorScreen());
            });
        }
    }
    public static boolean onAbilityKeyPressed(Minecraft client) {
        if (client.player == null || client.level == null)
            return true;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(client.player.level());
        if (gameWorld == null)
            return false;
        if (GKeyRoleSkill.trigger(client, gameWorld, true)) { return true; }
        if (gameWorld.isRole(client.player, ModRoles.PUPPETEER)) {
            PuppeteerPlayerComponent puppeteerComp = PuppeteerPlayerComponent.KEY.getNullable(client.player);
            if (puppeteerComp != null && puppeteerComp.isActivePuppeteer()) {
                if (!GameUtils.isPlayerAliveAndSurvival(client.player))
                    return true;
                if (puppeteerComp.phase == 1) {
                    int totalPlayers = client.level.players().size();
                    int threshold = Math.max(1, totalPlayers / 6);
                    client.player.displayClientMessage(
                            net.minecraft.network.chat.Component.translatable("message.noellesroles.puppeteer.collect_more",
                                    puppeteerComp.collectedBodies, threshold), true);
                    return true;
                }
                if (puppeteerComp.phase == 2) {
                    if (puppeteerComp.canUsePuppetAbility()) {
                        ClientPlayNetworking.send(new PuppeteerC2SPacket(PuppeteerC2SPacket.Action.USE_PUPPET));
                    } else if (puppeteerComp.abilityCooldown > 0) {
                        client.player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                                        "message.noellesroles.puppeteer.ability_cooldown",
                                        String.format("%.0f", puppeteerComp.getAbilityCooldownSeconds())), true);
                    } else if (puppeteerComp.getRemainingPuppetUses() <= 0) {
                        client.player.displayClientMessage(net.minecraft.network.chat.Component
                                        .translatable("message.noellesroles.puppeteer.no_puppets"), true);
                    }
                    return true;
                }
                return false;
            }
        }
        if (gameWorld.isRole(client.player, ModRoles.FIGHTER)) {
            if (!GameUtils.isPlayerAliveAndSurvival(client.player))
                return true;
            BoxerPlayerComponent boxerComponent = BoxerPlayerComponent.KEY.getNullable(client.player);
            if (boxerComponent == null)
                return true;
            if (boxerComponent.canUseAbility()) {
                ClientPlayNetworking.send(new BoxerAbilityC2SPacket());
            } else if (boxerComponent.cooldown > 0) {
                client.player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable("message.noellesroles.boxer.on_cooldown",
                                String.format("%.1f", boxerComponent.getCooldownSeconds())), true);
            }
            return true;
        }
        if (gameWorld.isRole(client.player, ModRoles.ATHLETE)) {
            if (!GameUtils.isPlayerAliveAndSurvival(client.player))
                return true;
            AthletePlayerComponent athleteComponent = AthletePlayerComponent.KEY.getNullable(client.player);
            if (athleteComponent == null)
                return true;
            if (athleteComponent.canUseAbility()) {
                ClientPlayNetworking.send(new AthleteAbilityC2SPacket());
            } else if (athleteComponent.cooldown > 0) {
                client.player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable("message.noellesroles.athlete.on_cooldown",
                                String.format("%.1f", athleteComponent.getCooldownSeconds())), true);
            }
            return true;
        }
        if (gameWorld.isRole(client.player, ModRoles.WATER_GHOST)) {
            if (!GameUtils.isPlayerAliveAndSurvival(client.player))
                return true;
            WaterGhostPlayerComponent waterGhostComponent = WaterGhostPlayerComponent.KEY.getNullable(client.player);
            if (waterGhostComponent == null)
                return true;
            if (waterGhostComponent.getSkillCooldownRemaining() == 0) {
                ClientPlayNetworking.send(new WaterGhostUseSkillC2SPacket());
            } else {
                client.player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable("message.noellesroles.water_ghost.cooldown",
                                waterGhostComponent.getSkillCooldownRemaining()), true);
            }
            return true;
        }
        AdmirerPlayerComponent admirerComp = AdmirerPlayerComponent.KEY.getNullable(client.player);
        if (gameWorld.isRole(client.player, ModRoles.ADMIRER)
                || (admirerComp != null && admirerComp.isActiveAdmirer())) {
            if (admirerComp == null)
                return true;
            if (!admirerComp.isGazing) {
                ClientPlayNetworking.send(new AdmirerGazeC2SPacket(true));
            } else { ClientPlayNetworking.send(new AdmirerGazeC2SPacket(false)); }
            return true;
        }
        StalkerPlayerComponent stalkerComp = StalkerPlayerComponent.KEY.getNullable(client.player);
        if (gameWorld.isRole(client.player, ModRoles.STALKER)
                || (stalkerComp != null && stalkerComp.isActiveStalker())) {
            if (stalkerComp == null)
                return true;
            if (stalkerComp.phase <= 2) {
                if (!stalkerComp.isGazing) {
                    ClientPlayNetworking.send(new StalkerGazeC2SPacket(true));
                } else { ClientPlayNetworking.send(new StalkerGazeC2SPacket(false)); }
            }
            return true;
        }
        if (gameWorld.isRole(client.player, ModRoles.AGENT)) {
            net.minecraft.world.phys.HitResult hitResult = client.hitResult;
            if (hitResult != null && hitResult.getType() == net.minecraft.world.phys.HitResult.Type.ENTITY) {
                net.minecraft.world.phys.EntityHitResult entityHit = (net.minecraft.world.phys.EntityHitResult) hitResult;
                if (entityHit.getEntity() instanceof Player targetPlayer) {
                    ClientPlayNetworking.send(new org.agmas.noellesroles.packet.DetectiveC2SPacket(targetPlayer.getUUID()));
                }
            }
            return true;
        }
        if (gameWorld.isRole(client.player, ModRoles.NINJA)) {
            if (!GameUtils.isPlayerAliveAndSurvival(client.player))
                return true;
            NinjaPlayerComponent ninjaComp = NinjaPlayerComponent.KEY.getNullable(client.player);
            if (ninjaComp == null)
                return true;
            if (ninjaComp.canUseAbility()) {
                ClientPlayNetworking.send(new NinjaAbilityC2SPacket());
            } else if (ninjaComp.cooldown > 0) {
                client.player.displayClientMessage(Component.translatable("message.noellesroles.ninja.block_cooldown",
                                String.format("%.1f", ninjaComp.getCooldownSeconds())).withStyle(ChatFormatting.RED), true);
            }
            return true;
        }
        if (gameWorld.isRole(client.player, ModRoles.SUPERSTAR)) {
            if (!GameUtils.isPlayerAliveAndSurvival(client.player))
                return true;
            SuperStarPlayerComponent starComponent = SuperStarPlayerComponent.KEY.getNullable(client.player);
            if (starComponent == null)
                return true;
            if (starComponent.canUseAbility()) {
                ClientPlayNetworking.send(new StarAbilityC2SPacket());
            } else if (starComponent.abilityCooldown > 0) {
                client.player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable("message.noellesroles.star.on_cooldown",
                                String.format("%.0f", starComponent.getCooldownSeconds())), true);
            }
            return true;
        }
        if (gameWorld.isRole(client.player, ModRoles.PSYCHOLOGIST)) {
            if (!GameUtils.isPlayerAliveAndSurvival(client.player))
                return true;
            PsychologistPlayerComponent psychComponent = PsychologistPlayerComponent.KEY.getNullable(client.player);
            if (psychComponent == null)
                return true;
            if (psychComponent.isHealing) {
                ClientPlayNetworking.send(new PsychologistC2SPacket(client.player.getUUID()));
                psychComponent.stopHealing("message.noellesroles.psychologist.cancelled");
                return true;
            }
            if (!psychComponent.canUseAbility()) {
                if (psychComponent.cooldown > 0) {
                    client.player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                                    "message.noellesroles.psychologist.on_cooldown", psychComponent.getCooldownSeconds()), true);
                } else {
                    client.player.displayClientMessage(net.minecraft.network.chat.Component
                                    .translatable("message.noellesroles.psychologist.not_full_san"), true);
                }
                return true;
            }
            net.minecraft.world.phys.HitResult hitResult = client.hitResult;
            if (hitResult != null && hitResult.getType() == net.minecraft.world.phys.HitResult.Type.ENTITY) {
                net.minecraft.world.phys.EntityHitResult entityHit = (net.minecraft.world.phys.EntityHitResult) hitResult;
                if (entityHit.getEntity() instanceof Player targetPlayer) {
                    ClientPlayNetworking.send(new PsychologistC2SPacket(targetPlayer.getUUID()));
                }
            } else {
                client.player.displayClientMessage(net.minecraft.network.chat.Component
                                .translatable("message.noellesroles.psychologist.no_target"), true);
            }
            return true;
        }
        if (gameWorld.isRole(client.player, ModRoles.INSANE_KILLER)) {
            if (!GameUtils.isPlayerAliveAndSurvival(client.player))
                return true;
            InsaneKillerPlayerComponent component = InsaneKillerPlayerComponent.KEY.getNullable(client.player);
            if (component == null)
                return true;
            if (component.cooldown <= 0) {
                ClientPlayNetworking.send(new InsaneKillerAbilityC2SPacket());
                if (!component.inNearDeath()) {
                    if (!component.isActive) {
                        Minecraft.getInstance().options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    } else { Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON); }
                }
            } else {
                client.player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable("message.noellesroles.cooldown",
                                component.cooldown / 20), true);
            }
            return true;
        }
        if (gameWorld.isRole(client.player, ModRoles.MONITOR)) {
            if (!GameUtils.isPlayerAliveAndSurvival(client.player))
                return true;
            MonitorPlayerComponent monitorComponent = MonitorPlayerComponent.KEY.getNullable(client.player);
            if (monitorComponent == null)
                return true;
            if (!monitorComponent.canUseAbility()) {
                client.player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable("message.noellesroles.monitor.cooldown",
                                String.format("%.1f", monitorComponent.getCooldownSeconds())), true);
                return true;
            }
            net.minecraft.world.phys.HitResult hitResult = client.hitResult;
            if (hitResult != null && hitResult.getType() == net.minecraft.world.phys.HitResult.Type.ENTITY) {
                net.minecraft.world.phys.EntityHitResult entityHit = (net.minecraft.world.phys.EntityHitResult) hitResult;
                if (entityHit.getEntity() instanceof Player targetPlayer) {
                    ClientPlayNetworking.send(new MonitorMarkC2SPacket(targetPlayer.getUUID()));
                }
            } else {
                client.player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable("message.noellesroles.monitor.no_target"), true);
            }
            return true;
        }
        if (gameWorld.isRole(client.player, ModRoles.GAMBLER)) {
            client.execute(() -> {
                client.setScreen(new GamblerScreen(client.player));
            });
            return true;
        }
        if (gameWorld.isRole(client.player, ModRoles.SHADOW_FALCON)) {
            if (!GameUtils.isPlayerAliveAndSurvival(client.player))
                return true;
            if (client.player.isShiftKeyDown()) {
                ClientPlayNetworking.send(new PilotRemoveJetpackC2SPacket());
                return true;
            }
            ShadowFalconPlayerComponent shadowFalconComponent = ShadowFalconPlayerComponent.KEY.getNullable(client.player);
            if (shadowFalconComponent == null)
                return true;
            if (shadowFalconComponent.canUseAbility()) {
                ClientPlayNetworking.send(new ShadowFalconAbilityC2SPacket());
            } else if (shadowFalconComponent.cooldown > 0) {
                client.player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable("message.noellesroles.shadow_falcon.on_cooldown",
                                String.format("%.1f", shadowFalconComponent.getCooldownSeconds())), true);
            } else if (shadowFalconComponent.isPredationActive) {
                client.player.displayClientMessage(
                        net.minecraft.network.chat.Component.translatable("message.noellesroles.shadow_falcon.already_active"),
                        true);
            }
            return true;
        }
        if (gameWorld.isRole(client.player, ModRoles.PILOT)) {
            if (!GameUtils.isPlayerAliveAndSurvival(client.player))
                return true;
            ClientPlayNetworking.send(new PilotRemoveJetpackC2SPacket());
            return true;
        }
        return false;
    }
    public static void handleStalkerContinuousInput(Minecraft client) {
        if (client.player == null)
            return;
        StalkerPlayerComponent stalkerComp = StalkerPlayerComponent.KEY.getNullable(client.player);
        if (stalkerComp == null || !stalkerComp.isActiveStalker())
            return;
        if (!GameUtils.isPlayerAliveAndSurvival(client.player))
            return;
        if (stalkerComp.phase == 3 && stalkerComp.dashModeActive) {
            boolean isRightMouseDown = client.options.keyUse.isDown();
            boolean holdingKnife = client.player.getMainHandItem().is(io.wifi.starrailexpress.index.TMMItems.KNIFE);
            if (holdingKnife) {
                if (isRightMouseDown && !stalkerChargingLastTick) {
                    ClientPlayNetworking.send(new StalkerDashC2SPacket(true));
                } else if (!isRightMouseDown && stalkerChargingLastTick) {
                    ClientPlayNetworking.send(new StalkerDashC2SPacket(false));
                }
                stalkerChargingLastTick = isRightMouseDown;
            }
        }
    }
    public static void handleAdmirerContinuousInput(Minecraft client) {
        if (client.player == null)
            return;
        AdmirerPlayerComponent admirerComp = AdmirerPlayerComponent.KEY.getNullable(client.player);
        if (admirerComp == null || !admirerComp.isActiveAdmirer())
            return;
        if (!GameUtils.isPlayerAliveAndSurvival(client.player))
            return;
        boolean isAbilityKeyDown = abilityBind.isDown();
        if (isAbilityKeyDown && !admirerGazingLastTick) {
            ClientPlayNetworking.send(new AdmirerGazeC2SPacket(true));
        } else if (!isAbilityKeyDown && admirerGazingLastTick) { ClientPlayNetworking.send(new AdmirerGazeC2SPacket(false)); }
        admirerGazingLastTick = isAbilityKeyDown;
    }
    @SuppressWarnings("unused")
    private void registerItemTooltips() {
    }
    public static void registerEntityRenderers() {
        EntityRendererRegistry.register(ModEntities.THROWING_KNIFE, ThrowingKnifeRenderer::new);
        EntityRendererRegistry.register(ModEntities.DANMUKU, org.agmas.noellesroles.client.renderer.DanmukuRenderer::new);
        EntityRendererRegistry.register(ModEntities.FLYING_AXE, org.agmas.noellesroles.client.renderer.FlyingAxeRenderer::new);
        EntityRendererRegistry.register(ModEntities.FLARE, ThrownItemRenderer::new);
        EntityRendererRegistry.register(ModEntities.SMOKE_GRENADE, ThrownItemRenderer::new);
        EntityRendererRegistry.register(ModEntities.CHLORINE_BOMB, ThrownItemRenderer::new);
        EntityRendererRegistry.register(ModEntities.POISON_GAS_TANK_ENTITY, ThrownItemRenderer::new);
        EntityRendererRegistry.register(ModEntities.POISON_GAS_CLOUD_ENTITY, NoopRenderer::new);
        EntityRendererRegistry.register(ModEntities.PURIFY_BOMB, ThrownItemRenderer::new);
        EntityRendererRegistry.register(ModEntities.FLASH_GRENADE, ThrownItemRenderer::new);
        EntityRendererRegistry.register(ModEntities.DECOY_GRENADE, ThrownItemRenderer::new);
        EntityRendererRegistry.register(ModEntities.INCENDIARY_GRENADE, ThrownItemRenderer::new);
        EntityRendererRegistry.register(ModEntities.SLIME_GRENADE, ThrownItemRenderer::new);
        EntityRendererRegistry.register(ModEntities.WALL_BREAK_GRENADE, ThrownItemRenderer::new);
        EntityRendererRegistry.register(ModEntities.SILENCE_TOTEM, TotemItemRenderer::new);
        EntityRendererRegistry.register(ModEntities.MUD_TRAP, MudTrapEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.TRAPPER_NET, TrapperNetEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.TRIPWIRE_TRAP, TripwireTrapEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.KUIXI_PUPPET, KuiXiBodyEntityRenderer::new);
        EntityRendererRegistry.register(ModEntities.LOCK_ENTITY, LockEntityRender::new);
        EntityRendererRegistry.register(ModEntities.GIANT_NOTE,
                ctx -> new io.wifi.starrailexpress.client.render.entity.NoteEntityRenderer(ctx, 5.0F));
    }
    public static void registerScreens() {
        MenuScreens.register(ModScreenHandlers.POSTMAN_SCREEN_HANDLER, PostmanHandledScreen::new);
        MenuScreens.register(ModScreenHandlers.DETECTIVE_INSPECT_SCREEN_HANDLER, DetectiveInspectScreen::new);
    }
    public static String formatCooldown(int ticks) { return String.format("%.1f", ticks / 20.0); }
    public static boolean hasRole(io.wifi.starrailexpress.api.SRERole role) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null)
            return false;
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.getNullable(client.player.level());
        return gameWorld != null && gameWorld.isRole(client.player, role);
    }
}
