// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.client;
import dev.doctor4t.ratatouille.client.util.ambience.AmbienceUtil;
import dev.doctor4t.ratatouille.client.util.ambience.BackgroundAmbience;
import dev.doctor4t.ratatouille.util.TextUtils;
import io.wifi.starrailexpress.SRE;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.client.SREClient;
import io.wifi.starrailexpress.client.mirror.MirrorPlayerCopy;
import io.wifi.starrailexpress.client.StatusInit;
import io.wifi.starrailexpress.client.StatusInit.StatusBar;
import io.wifi.starrailexpress.client.util.ClientKeyEdgeGuard;
import io.wifi.starrailexpress.event.AllowOtherCameraType;
import io.wifi.starrailexpress.event.OnGettingPlayerSkin;
import io.wifi.starrailexpress.game.roles.SpecialGameModeRoles;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.PlayerSkin.Model;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.agmas.noellesroles.client.event.RoleHudRenderCallback;
import static org.agmas.noellesroles.client.hud.SkillHudPanel.SKILLS;
import org.agmas.noellesroles.utils.RoleUtils;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.client.keybinds.SplitPersonalityKeybinds;
import pro.fazeclan.river.stupid_express.constants.SEItems;
import pro.fazeclan.river.stupid_express.constants.SERoles;
import pro.fazeclan.river.stupid_express.modifier.refugee.cca.RefugeeComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.network.SplitBackCamera;
import pro.fazeclan.river.stupid_express.role.arsonist.cca.DousedPlayerComponent;
import java.util.*;
public class StupidExpressClient implements ClientModInitializer {
    public static boolean isSplitPerson = false;
    static boolean isUsedRefugee = false;
    private static final Random WEAVING_RANDOM = new Random();
    private static final Map<BlockPos, BlockState> WEAVING_ORIGINAL_BLOCKS = new LinkedHashMap<>();
    private static final List<Map.Entry<BlockPos, BlockState>> WEAVING_RESTORE_QUEUE = new ArrayList<>();
    private static final int WEAVING_NORMAL_XZ_RADIUS = 10;
    private static final int WEAVING_START_XZ_RADIUS = 22;
    private static final int WEAVING_MIN_Y = -2;
    private static final int WEAVING_MAX_Y = 8;
    private static final int WEAVING_RESTORE_PER_TICK = 120;
    private static final float WEAVING_START_WART_CHANCE = 0.32f;
    private static final float WEAVING_START_NETHERRACK_CHANCE = 0.42f;
    private static final float WEAVING_NORMAL_WART_CHANCE = 0.15f;
    private static final float WEAVING_NORMAL_NETHERRACK_CHANCE = 0.20f;
    private static final float WEAVING_SHADER_FADE_IN_SPEED = 0.08f;
    private static final float WEAVING_SHADER_FADE_OUT_SPEED = 0.025f;
    private static boolean weavingActiveLastTick = false;
    private static float weavingShaderStrength = 0.0f;
    private static final ClientKeyEdgeGuard.KeyLatch SWITCH_PERSONALITY_KEY_LATCH = new ClientKeyEdgeGuard.KeyLatch();
    public static float getWeavingShaderStrength() { return weavingShaderStrength; }
    @Override public void onInitializeClient() {
        AmbienceUtil.registerBackgroundAmbience(new BackgroundAmbience(StupidExpress.SOUND_REGUGEE, player -> {
                            if (SREClient.gameComponent == null)
                                return false;
                            var refugeeC = RefugeeComponent.KEY.get(player.level());
                            if (refugeeC.isAnyRevivals) { return true; }
                            return false;
                        }, 1));
        ItemTooltipCallback.EVENT.register((itemStack, tooltipContext, tooltipFlag, list) -> {
            if (itemStack.is(SEItems.JERRY_CAN))
                list.addAll(TextUtils.getTooltipForItem(itemStack.getItem(), Style.EMPTY.withColor(8421504)));
            if (itemStack.is(SEItems.LIGHTER))
                list.addAll(TextUtils.getTooltipForItem(itemStack.getItem(), Style.EMPTY.withColor(8421504)));
        });
        SplitPersonalityKeybinds.registerKeyPressCallbacks();
        registerKeyEvents();
        registerClientNetworkReceivers();
        registerInventoryEvents();
        ClientPlayNetworking.registerGlobalReceiver(SplitBackCamera.TYPE, (payload, context) -> {
            context.client().execute(() -> {
                isSplitPerson = false;
                Minecraft client = context.client();
                if (client.player != null) {
                    client.setCameraEntity(client.player);
                }
            });
        });
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            LocalPlayer player = client.player;
            if (SREClient.gameComponent == null)
                return;
            if (player != null) {
                var component = SplitPersonalityComponent.KEY.getNullable(player);
                if (component != null && component.getMainPersonality() != null && !component.isDeath()
                        && component.getTemporaryRevivalStartTick() <= 0 && !component.isCurrentlyActive()) {
                    UUID activeUuid = component.getCurrentActivePerson();
                    var activeCandidate = activeUuid == null ? null : player.level().getPlayerByUUID(activeUuid);
                    if (activeCandidate instanceof AbstractClientPlayer activePlayer && activePlayer != player) {
                        isSplitPerson = true;
                        if (client.getCameraEntity() != activePlayer) {
                            client.setCameraEntity(activePlayer);
                        }
                    } else {
                        isSplitPerson = false;
                    }
                } else {
                    isSplitPerson = false;
                    if (component != null && component.getMainPersonality() != null
                            && component.getSecondPersonality() != null && component.isCurrentlyActive()) {
                        UUID otherUuid = component.isMainPersonality()
                                ? component.getSecondPersonality()
                                : component.getMainPersonality();
                        if (client.getCameraEntity() != null && client.getCameraEntity().getUUID().equals(otherUuid)) {
                            client.setCameraEntity(player);
                        }
                    }
                }
                boolean weavingActive = player.hasEffect(MobEffects.WEAVING);
                if (weavingActive) {
                    isUsedRefugee = true;
                    BlockPos playerPos = player.blockPosition();
                    Level level = client.level;
                    if (!weavingActiveLastTick) {
                        applyWeavingPollution(level, playerPos, WEAVING_START_XZ_RADIUS, WEAVING_START_WART_CHANCE,
                                WEAVING_START_NETHERRACK_CHANCE);
                    }
                    if (client.level.getGameTime() % 20 == 0) {
                        applyWeavingPollution(level, playerPos, WEAVING_NORMAL_XZ_RADIUS, WEAVING_NORMAL_WART_CHANCE,
                                WEAVING_NORMAL_NETHERRACK_CHANCE);
                    }
                    weavingShaderStrength = Math.min(1.0f, weavingShaderStrength + WEAVING_SHADER_FADE_IN_SPEED);
                } else {
                    if (weavingActiveLastTick) { beginWeavingRestore(); }
                    tickWeavingRestore(client.level);
                    weavingShaderStrength = Math.max(0.0f, weavingShaderStrength - WEAVING_SHADER_FADE_OUT_SPEED);
                }
                weavingActiveLastTick = weavingActive;
            }
        });
        AllowOtherCameraType.EVENT.register((original, localPlayer) -> {
            final var splitPersonalityComponent = SplitPersonalityComponent.KEY.getNullable(Minecraft.getInstance().player);
            if (splitPersonalityComponent != null && splitPersonalityComponent.getMainPersonality() != null
                    && splitPersonalityComponent.getSecondPersonality() != null
                    && !splitPersonalityComponent.isDeath()
                    && splitPersonalityComponent.getTemporaryRevivalStartTick() <= 0) {
                UUID currentActive = splitPersonalityComponent.getCurrentActivePerson();
                if (currentActive != null && !currentActive.equals(localPlayer.getUUID())) {
                    switch (original) {
                        case FIRST_PERSON:
                            return AllowOtherCameraType.ReturnCameraType.FIRST_PERSON;
                        case THIRD_PERSON_BACK:
                            return AllowOtherCameraType.ReturnCameraType.THIRD_PERSON_BACK;
                        case THIRD_PERSON_FRONT:
                            return AllowOtherCameraType.ReturnCameraType.THIRD_PERSON_FRONT;
                        default:
                            break;
                    }
                }
            }
            return AllowOtherCameraType.ReturnCameraType.NO_CHANGE;
        });
        RoleHudRenderCallback.EVENT.register(SERoles.ARSONIST.identifier(), (context, tickCounter) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null)
                return;
            if (SREClient.gameComponent == null)
                return;
            if (!SREClient.isRole(SERoles.ARSONIST))
                return;
            if (!SREClient.isPlayerAliveAndInSurvival())
                return;
            DousedPlayerComponent ownComp = DousedPlayerComponent.KEY.getNullable(client.player);
            int dousedCount = ownComp == null ? 0 : ownComp.dousedCount;
            int requiredCount = ownComp == null ? 1 : ownComp.requiredCount;
            if (dousedCount >= requiredCount) {
                Component readyText = Component.translatable("hud.stupid_express.arsonist.ignition_ready");
                SKILLS.line(readyText, 0xfc9526);
            } else {
                Component douseText = Component.translatable("hud.stupid_express.arsonist.douse_progress",
                        dousedCount, requiredCount);
                SKILLS.line(douseText, 0xfc9526);
            }
        });
    }
    static {
    }
    private static void registerKeyEvents() {
        OnGettingPlayerSkin.EVENT.register((player, originalSkin) -> {
            if (player.hasEffect(org.agmas.noellesroles.init.ModEffects.DISGUISE)) {
                var instance = player.getEffect(org.agmas.noellesroles.init.ModEffects.DISGUISE);
                if (instance != null) {
                    var variant = io.wifi.starrailexpress.content.item.DisguiseVariants.byAmplifier(instance.getAmplifier());
                    if (variant != null) {
                        return OnGettingPlayerSkin.PlayerSkinResult.playerSkin(SRE.id(variant.skinPath()),
                                variant.slim() ? Model.SLIM : Model.WIDE);
                    }
                }
            }
            return null;
        });
        OnGettingPlayerSkin.EVENT.register((player, originalSkin) -> {
            if (isLooseEndVisual(player)) {
                return OnGettingPlayerSkin.PlayerSkinResult
                        .playerSkin(SRE.id("textures/entity/custom_psycho/th_sariel.png"), Model.SLIM);
            }
            if (SREClient.getLooseEndPenalty()) {
                PlayerSkin.Model model = originalSkin.model();
                boolean isSLIM = (model == PlayerSkin.Model.SLIM);
                if (isSLIM) {
                    return OnGettingPlayerSkin.PlayerSkinResult.alexSlim();
                } else { return OnGettingPlayerSkin.PlayerSkinResult.steveWide(); }
            }
            return null;
        });
        final ArrayList<StatusBar> LOOSE_END_BARs = new ArrayList<>();
        ClientTickEvents.END_WORLD_TICK.register(clientWorld -> {
            var instance = Minecraft.getInstance();
            if (instance == null)
                return;
            var player = instance.player;
            if (player == null || SREClient.gameComponent == null) {
                SWITCH_PERSONALITY_KEY_LATCH.reset();
                return;
            }
            if (LOOSE_END_BARs.size() == 0) {
                String loose_end_bar_name = Component.translatable("gui.stupid_express.refugee.loose_end_time").getString();
                LOOSE_END_BARs.add(StatusInit.statusBars.put("loose_end", new StatusInit.StatusBar("loose_end",
                                loose_end_bar_name, () -> {
                                    final var level = Minecraft.getInstance().player.level();
                                    var refugeeC = RefugeeComponent.KEY.get(level);
                                    var refugeeList = refugeeC.getPendingRevivals();
                                    if (refugeeList.size() > 0) {
                                        var data = refugeeList.get(0);
                                        return (float) (level.getGameTime() - data.getRevivalTime()) / 3000f;
                                    } else { return 0f; }
                                })));
            }
            if (SWITCH_PERSONALITY_KEY_LATCH.consumeRisingEdge(instance, SplitPersonalityKeybinds.SWITCH_PERSONALITY_KEY)) {
                SplitPersonalityKeybinds.handleSwitchPersonalityKey(player);
            }
        });
    }
    private static boolean isLooseEndVisual(AbstractClientPlayer player) {
        if (player == null) { return false; }
        UUID effectiveUuid = player instanceof MirrorPlayerCopy mirror ? mirror.getSourceId() : player.getUUID();
        if (SREClient.gameComponent != null && SREClient.gameComponent.isPublicLooseEndVisual(effectiveUuid)) {
            return true;
        }
        return RoleUtils.isPlayerTheJob(player, TMMRoles.LOOSE_END)
                || RoleUtils.isPlayerTheJob(player, SpecialGameModeRoles.SUPER_LOOSE_END);
    }
    private static void registerClientNetworkReceivers() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            WEAVING_ORIGINAL_BLOCKS.clear();
            WEAVING_RESTORE_QUEUE.clear();
            weavingActiveLastTick = false;
            weavingShaderStrength = 0.0f;
            isSplitPerson = false;
            isUsedRefugee = false;
            SWITCH_PERSONALITY_KEY_LATCH.reset();
        });
    }
    private static void registerInventoryEvents() {
    }
    private static void applyWeavingPollution(Level level, BlockPos playerPos, int xzRadius,
            float wartChance, float netherrackChance) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = -xzRadius; x <= xzRadius; x++) {
            for (int y = WEAVING_MIN_Y; y <= WEAVING_MAX_Y; y++) {
                for (int z = -xzRadius; z <= xzRadius; z++) {
                    BlockPos targetPos = cursor.setWithOffset(playerPos, x, y, z);
                    BlockState state = level.getBlockState(targetPos);
                    if (state.isAir() || !state.isSolidRender(level, targetPos)) { continue; }
                    float rand = WEAVING_RANDOM.nextFloat();
                    BlockState replacement = null;
                    if (rand < wartChance) {
                        replacement = Blocks.NETHER_WART_BLOCK.defaultBlockState();
                    } else if (rand < netherrackChance) { replacement = Blocks.NETHERRACK.defaultBlockState(); }
                    if (replacement == null || state.is(replacement.getBlock())) { continue; }
                    targetPos = targetPos.immutable();
                    WEAVING_ORIGINAL_BLOCKS.putIfAbsent(targetPos, state);
                    level.setBlock(targetPos, replacement, 3);
                }
            }
        }
    }
    private static void beginWeavingRestore() {
        if (WEAVING_ORIGINAL_BLOCKS.isEmpty()) { return; }
        WEAVING_RESTORE_QUEUE.clear();
        WEAVING_RESTORE_QUEUE.addAll(WEAVING_ORIGINAL_BLOCKS.entrySet());
    }
    private static void tickWeavingRestore(Level level) {
        if (level == null || WEAVING_RESTORE_QUEUE.isEmpty()) {
            if (WEAVING_RESTORE_QUEUE.isEmpty()) { WEAVING_ORIGINAL_BLOCKS.clear(); }
            return;
        }
        int restoreCount = Math.min(WEAVING_RESTORE_PER_TICK, WEAVING_RESTORE_QUEUE.size());
        for (int i = 0; i < restoreCount; i++) {
            Map.Entry<BlockPos, BlockState> entry = WEAVING_RESTORE_QUEUE.remove(WEAVING_RESTORE_QUEUE.size() - 1);
            level.setBlock(entry.getKey(), entry.getValue(), 3);
            WEAVING_ORIGINAL_BLOCKS.remove(entry.getKey());
        }
    }
}
