// SPDX-License-Identifier: GPL-3.0-or-later
package pro.fazeclan.river.stupid_express.modifier.split_personality;
import io.wifi.starrailexpress.event.AllowPlayerDeath;
import io.wifi.starrailexpress.game.GameUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import pro.fazeclan.river.stupid_express.StupidExpress;
import pro.fazeclan.river.stupid_express.constants.SEModifiers;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SkinSplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent;
import pro.fazeclan.river.stupid_express.modifier.split_personality.cca.SplitPersonalityComponent.ChoiceType;
import pro.fazeclan.river.stupid_express.network.SplitBackCamera;
import java.util.UUID;
public class SplitPersonalityHandler {
    public static void init() {
        AllowPlayerDeath.EVENT.register((victim, deathReason) -> {
            if (!(victim instanceof ServerPlayer serverVictim))
                return true;
            var worldModifierComponent = WorldModifierComponent.KEY.get(victim.level());
            if (!worldModifierComponent.isModifier(serverVictim, SEModifiers.SPLIT_PERSONALITY)) { return true; }
            var component = SplitPersonalityComponent.KEY.get(serverVictim);
            if (deathReason.getPath().equals("disconnected")) {
                if (component.getMainPersonality().equals(victim.getUUID())) {
                    component.setMainPersonalityChoice(ChoiceType.SACRIFICE);
                } else { component.setSecondPersonalityChoice(ChoiceType.SACRIFICE); }
            }
            if (component.getMainPersonality() == null || component.getSecondPersonality() == null) {
                resetSplitComponent(serverVictim);
                return true;
            }
            if (component.getTemporaryRevivalStartTick() > 0) {
                ServerPlayNetworking.send(serverVictim, new SplitBackCamera());
                resetSplitComponent(serverVictim);
                return true;
            }
            component.setDeath(true);
            return handleDeathChoicesPublic(serverVictim, component);
        });
    }
    public static boolean handleDeathChoicesPublic(ServerPlayer player, SplitPersonalityComponent component) {
        UUID p_au = component.getMainPersonality();
        UUID p_bu = component.getSecondPersonality();
        Player p_a = player.level().getPlayerByUUID(p_au);
        Player p_b = player.level().getPlayerByUUID(p_bu);
        if (!(p_a instanceof ServerPlayer p_sa))
            return true;
        if (!(p_b instanceof ServerPlayer p_sb))
            return true;
        int playerType = 0;
        if (p_au.equals(player.getUUID())) {
            playerType = 1;
        } else if (p_bu.equals(player.getUUID())) { playerType = 2; }
        if (playerType == 1) {
            var nComp = SplitPersonalityComponent.KEY.get(p_sb);
            boolean needDeath = handleDeathChoices(p_sb, nComp);
            if (needDeath) {
                p_sb.setGameMode(GameType.ADVENTURE);
                nComp.init();
                resetSplitComponent(p_sb);
                GameUtils.killPlayer(p_sb, false, null, StupidExpress.id("split_personality"));
            } else {
                p_sb.teleportTo(player.getX(), player.getY(), player.getZ());
                p_sb.setGameMode(GameType.ADVENTURE);
                nComp.setDeath(false);
            }
        } else {
            var nComp = SplitPersonalityComponent.KEY.get(p_sa);
            boolean needDeath = handleDeathChoices(p_sa, nComp);
            if (needDeath) {
                p_sa.setGameMode(GameType.ADVENTURE);
                nComp.init();
                resetSplitComponent(p_sa);
                GameUtils.killPlayer(p_sa, false, null, StupidExpress.id("split_personality"));
            } else {
                p_sa.teleportTo(player.getX(), player.getY(), player.getZ());
                p_sa.setGameMode(GameType.ADVENTURE);
                nComp.setDeath(false);
            }
        }
        return handleDeathChoices(player, component);
    }
    private static void resetSplitComponent(ServerPlayer player) {
        WorldModifierComponent.KEY.get(player.level()).removeModifier(player.getUUID(), SEModifiers.SPLIT_PERSONALITY);
        SplitPersonalityComponent.KEY.remove(player);
        SkinSplitPersonalityComponent.KEY.remove(player);
    }
    private static boolean handleDeathChoices(ServerPlayer player, SplitPersonalityComponent component) {
        var mainChoice = component.getMainPersonalityChoice();
        var secondChoice = component.getSecondPersonalityChoice();
        UUID p_a = component.getMainPersonality();
        UUID p_b = component.getSecondPersonality();
        if (p_a == null || p_b == null)
            return true;
        int playerType = 0;
        if (p_a.equals(player.getUUID())) {
            playerType = 1;
        } else if (p_b.equals(player.getUUID())) { playerType = 2; }
        ServerPlayNetworking.send(player, new SplitBackCamera());
        if (mainChoice == SplitPersonalityComponent.ChoiceType.SACRIFICE &&
                secondChoice == SplitPersonalityComponent.ChoiceType.SACRIFICE) {
            revivePlayer(player, component);
            component.setDeath(false);
            component.setTemporaryRevivalStartTick(1200);
            player.setGameMode(GameType.ADVENTURE);
            MutableComponent reviveMessage = Component.translatable("msg.stupid_express.split_personality.reviveboth");
            player.displayClientMessage(reviveMessage, true);
            return false;
        }
        resetSplitComponent(player);
        if (mainChoice == SplitPersonalityComponent.ChoiceType.BETRAY &&
                secondChoice == SplitPersonalityComponent.ChoiceType.BETRAY) {
            MutableComponent deathMessage = net.minecraft.network.chat.Component
                    .translatable("msg.stupid_express.split_personality.liebothdie").withStyle(ChatFormatting.RED);
            player.displayClientMessage(deathMessage, true);
            return true;
        }
        if ((mainChoice == SplitPersonalityComponent.ChoiceType.BETRAY
                && secondChoice == SplitPersonalityComponent.ChoiceType.SACRIFICE)) {
            if (playerType == 1) {
                revivePlayer(player, component);
                player.displayClientMessage(net.minecraft.network.chat.Component
                        .translatable("msg.stupid_express.split_personality.revive").withStyle(ChatFormatting.GREEN), true);
                return false;
            } else {
                player.displayClientMessage(net.minecraft.network.chat.Component
                        .translatable("msg.stupid_express.split_personality.donatedied").withStyle(ChatFormatting.RED), true);
                return true;
            }
        }
        if (mainChoice == SplitPersonalityComponent.ChoiceType.SACRIFICE
                && secondChoice == SplitPersonalityComponent.ChoiceType.BETRAY) {
            if (playerType == 2) {
                revivePlayer(player, component);
                player.displayClientMessage(net.minecraft.network.chat.Component
                        .translatable("msg.stupid_express.split_personality.revive").withStyle(ChatFormatting.GREEN), true);
                return false;
            } else {
                player.displayClientMessage(net.minecraft.network.chat.Component
                        .translatable("msg.stupid_express.split_personality.donatedied").withStyle(ChatFormatting.RED), true);
                return true;
            }
        }
        return true;
    }
    private static void revivePlayer(ServerPlayer player, SplitPersonalityComponent component) {
        player.setHealth(player.getMaxHealth());
        component.setDeath(false);
        player.removeAllEffects();
    }
    public static ServerPlayer getOtherPersonality(ServerPlayer player) {
        var component = SplitPersonalityComponent.KEY.get(player);
        if (component == null || component.getMainPersonality() == null)
            return null;
        UUID otherPersonalityUUID;
        if (component.isMainPersonality()) {
            otherPersonalityUUID = component.getSecondPersonality();
        } else { otherPersonalityUUID = component.getMainPersonality(); }
        return (ServerPlayer) player.level().getPlayerByUUID(otherPersonalityUUID);
    }
    public static boolean isObserver(ServerPlayer player) {
        var component = SplitPersonalityComponent.KEY.get(player);
        if (component == null)
            return false;
        return !component.isCurrentlyActive();
    }
}
