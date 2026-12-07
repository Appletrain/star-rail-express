// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.game.roles.innocence.great_detective;
import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.cca.AreasWorldComponent;
import io.wifi.starrailexpress.cca.SREGameWorldComponent;
import io.wifi.starrailexpress.content.entity.PlayerBodyEntity;
import io.wifi.starrailexpress.game.GameUtils;
import io.wifi.starrailexpress.game.forensic.ForensicCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.agmas.harpymodloader.component.WorldModifierComponent;
import org.agmas.harpymodloader.modifiers.SREModifier;
import org.agmas.noellesroles.game.roles.innocence.great_detective.DetectiveClue.ClueType;
import org.agmas.noellesroles.init.ModItems;
import org.agmas.noellesroles.role.ModRoles;
import org.agmas.noellesroles.utils.RoleUtils;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
public class GreatDetectiveRole extends NormalRole {
    public GreatDetectiveRole(ResourceLocation identifier, int color, boolean isInnocent, boolean canUseKiller,
            MoodType moodType, int maxSprintTime, boolean hideScoreboard) {
        super(identifier, color, isInnocent, canUseKiller, moodType, maxSprintTime, hideScoreboard);
    }
    @Override public List<ItemStack> getDefaultItems() {
        List<ItemStack> items = new ArrayList<>(super.getDefaultItems());
        return items;
    }
    @Override public InteractionResult rightClickEntity(Player player, Entity victim) {
        if (!(player instanceof ServerPlayer serverPlayer)) { return InteractionResult.PASS; }
        if (!(victim instanceof PlayerBodyEntity body)
                || org.agmas.noellesroles.content.entity.DoomedSinnerBodyEntity.isDoomedSinnerBody(victim)) {
            return InteractionResult.PASS;
        }
        Level level = serverPlayer.level();
        SREGameWorldComponent gameWorld = SREGameWorldComponent.KEY.get(level);
        if (gameWorld == null || !gameWorld.isRunning()) { return InteractionResult.PASS; }
        if (!gameWorld.isRole(serverPlayer, ModRoles.GREAT_DETECTIVE)) { return InteractionResult.PASS; }
        if (!GameUtils.isPlayerAliveAndSurvival(serverPlayer)) { return InteractionResult.PASS; }
        GreatDetectivePlayerComponent comp = GreatDetectivePlayerComponent.KEY.get(serverPlayer);
        UUID corpseUuid = body.getUUID();
        if (comp.isInCooldown()) {
            serverPlayer.displayClientMessage(
                    Component.translatable("message.noellesroles.great_detective.cooldown",
                                    String.format(Locale.ROOT, "%.1f", comp.getCooldownLeftTime() * 0.05))
                            .withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        if (comp.hasUsedCorpse(corpseUuid)) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.great_detective.corpse_used")
                            .withStyle(ChatFormatting.GRAY), true);
            return InteractionResult.SUCCESS;
        }
        UUID killerUuid = body.getKillerUuid();
        if (killerUuid == null) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.great_detective.no_killer")
                            .withStyle(ChatFormatting.GRAY), true);
            return InteractionResult.SUCCESS;
        }
        List<DetectiveClue> candidates = buildCandidates(serverPlayer, gameWorld, killerUuid, body, comp);
        candidates.removeIf(c -> comp.hasClue(killerUuid, c));
        if (candidates.isEmpty()) {
            serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.great_detective.no_new_clue")
                            .withStyle(ChatFormatting.GRAY), true);
            return InteractionResult.SUCCESS;
        }
        comp.enterCooldown();
        comp.markCorpseUsed(corpseUuid);
        DetectiveClue chosen = candidates.get(level.getRandom().nextInt(candidates.size()));
        comp.addClue(killerUuid, chosen);
        comp.sync();
        ensureBook(serverPlayer);
        serverPlayer.displayClientMessage(Component.translatable("message.noellesroles.great_detective.clue_found")
                        .withStyle(ChatFormatting.GOLD), true);
        return InteractionResult.SUCCESS;
    }
    private List<DetectiveClue> buildCandidates(ServerPlayer detective, SREGameWorldComponent gameWorld,
            UUID killerUuid, PlayerBodyEntity body, GreatDetectivePlayerComponent comp) {
        List<DetectiveClue> list = new ArrayList<>();
        Level level = detective.level();
        String rawDeathReason = body.getDeathReason();
        ResourceLocation deathReasonId = rawDeathReason != null ? ResourceLocation.tryParse(rawDeathReason) : null;
        ForensicCategory cat = ForensicCategory.fromDeathReason(deathReasonId);
        if (cat != ForensicCategory.UNKNOWN) { list.add(new DetectiveClue(ClueType.WEAPON, cat.name())); }
        SRERole role = gameWorld.getRole(killerUuid);
        if (role != null) { list.add(new DetectiveClue(ClueType.ROLE, role.identifier().toString())); }
        WorldModifierComponent wmc = WorldModifierComponent.KEY.get(level);
        if (wmc != null) {
            for (SREModifier mod : wmc.getModifiers(killerUuid)) {
                if (mod != null) { list.add(new DetectiveClue(ClueType.MODIFIER, mod.identifier().toString())); }
            }
        }
        Player killer = level.getPlayerByUUID(killerUuid);
        if (killer != null) {
            String fragment = pickUnrevealedNameFragment(killer.getName().getString(), level.getRandom(), comp, killerUuid);
            if (fragment != null && !fragment.isEmpty()) { list.add(new DetectiveClue(ClueType.NAME, fragment)); }
            int room = computeRoom(killer);
            if (room > 0) { list.add(new DetectiveClue(ClueType.ROOM, String.valueOf(room))); }
        }
        return list;
    }
    private static String pickUnrevealedNameFragment(String name, RandomSource random,
            GreatDetectivePlayerComponent comp, UUID killerUuid) {
        if (name == null) { return null; }
        name = name.trim();
        if (name.isEmpty()) { return null; }
        Set<String> unrevealed = new LinkedHashSet<>();
        for (int offset = 0; offset < name.length();) {
            int codePoint = name.codePointAt(offset);
            offset += Character.charCount(codePoint);
            String ch = new String(Character.toChars(codePoint));
            if (!comp.hasClue(killerUuid, new DetectiveClue(ClueType.NAME, ch))) {
                unrevealed.add(ch);
            }
        }
        if (unrevealed.isEmpty()) { return null; }
        int index = random.nextInt(unrevealed.size());
        int current = 0;
        for (String ch : unrevealed) {
            if (current == index) { return ch; }
            current++;
        }
        return null;
    }
    private static int computeRoom(Player killer) {
        AreasWorldComponent areas = AreasWorldComponent.KEY.get(killer.level());
        if (areas == null) { return -1; }
        AABB play = areas.getPlayArea();
        if (play == null) { return -1; }
        int roomCount = Math.max(1, areas.getRoomCount());
        double lenX = play.maxX - play.minX;
        double lenZ = play.maxZ - play.minZ;
        double pos;
        double min;
        double len;
        if (lenX >= lenZ) {
            pos = killer.getX();
            min = play.minX;
            len = lenX;
        } else {
            pos = killer.getZ();
            min = play.minZ;
            len = lenZ;
        }
        if (len <= 0) { return 1; }
        double t = (pos - min) / len;
        t = Math.max(0.0, Math.min(0.999999, t));
        return (int) (t * roomCount) + 1;
    }
    private static void ensureBook(ServerPlayer player) {
        for (var compartment : player.getInventory().compartments) {
            for (ItemStack stack : compartment) {
                if (stack.is(ModItems.DEDUCTION_BOOK)) { return; }
            }
        }
        ItemStack book = new ItemStack(ModItems.DEDUCTION_BOOK);
        RoleUtils.giveOrDropItem(player, book);
    }
}
