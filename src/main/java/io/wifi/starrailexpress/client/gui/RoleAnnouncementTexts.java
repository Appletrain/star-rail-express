// SPDX-License-Identifier: GPL-3.0-or-later
package io.wifi.starrailexpress.client.gui;
import io.wifi.starrailexpress.api.SRERole;
import io.wifi.starrailexpress.api.TMMRoles;
import io.wifi.starrailexpress.api.registry.RoleAssets;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import java.awt.Color;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
public class RoleAnnouncementTexts {
    private static final Map<ResourceLocation, RoleAnnouncementText> ROLE_ANNOUNCEMENT_TEXTS = new HashMap<>();
    private static RoleAnnouncementText cache(ResourceLocation roleId, RoleAnnouncementText role) {
        if (roleId == null || role == null) { return role; }
        ROLE_ANNOUNCEMENT_TEXTS.put(roleId, role);
        return role;
    }
    public static @Nullable RoleAnnouncementText getOrCreate(@Nullable ResourceLocation id) {
        if (id == null) { return null; }
        RoleAnnouncementText existing = ROLE_ANNOUNCEMENT_TEXTS.get(id);
        if (existing != null) { return existing; }
        SRERole role = null;
        try {
            role = TMMRoles.getRole(id);
        } catch (Throwable ignored) {
        }
        int colour = role != null ? role.getColor() : 0xFFFFFF;
        return cache(id, new RoleAnnouncementText(id, colour, role));
    }
    public static @Nullable RoleAnnouncementText getFromId(@Nullable ResourceLocation id) {
        if (id == null) { return null; }
        RoleAnnouncementText existing = ROLE_ANNOUNCEMENT_TEXTS.get(id);
        if (existing != null) { return existing; }
        try {
            if (TMMRoles.getRole(id) != null) { return getOrCreate(id); }
        } catch (Throwable ignored) {
        }
        return null;
    }
    public static @Nullable RoleAnnouncementText getFromName(@Nullable String name) {
        if (name == null || name.isBlank()) { return null; }
        String lower = name.toLowerCase();
        for (var t : ROLE_ANNOUNCEMENT_TEXTS.entrySet()) {
            if (t.getValue() != null && t.getValue().getId().getPath().toLowerCase().equals(lower)) {
                return t.getValue();
            }
        }
        try {
            for (SRERole role : TMMRoles.ROLES.values()) {
                if (role != null && role.identifier() != null
                        && role.identifier().getPath().toLowerCase().equals(lower)) {
                    return getOrCreate(role.identifier());
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
    public static void initialize() {
        ROLE_ANNOUNCEMENT_TEXTS.clear();
        ROLE_ANNOUNCEMENT_TEXTS.put(DEFAULT.getId(), DEFAULT);
        for (SRERole role : TMMRoles.ROLES.values()) {
            cache(role.identifier(), new RoleAnnouncementText(role.identifier(), role.getColor(), role));
        }
    }
    public static final RoleAnnouncementText DEFAULT = cache(
            ResourceLocation.fromNamespaceAndPath("starrailexpress", "inner_blank"), new RoleAnnouncementText(
                    ResourceLocation.fromNamespaceAndPath("starrailexpress", "inner_blank"), 0x36E51B, null));
    public static class RoleAnnouncementText {
        public ResourceLocation getId() {
            if (id == null) { return ResourceLocation.fromNamespaceAndPath("", ""); }
            return id;
        }
        private final ResourceLocation id;
        public final int colour;
        public final Component roleText;
        public final Component welcomeText;
        public final Function<Integer, Component> premiseText;
        public final Function<Integer, Component> goalText;
        public final Component winText;
        public RoleAnnouncementText(ResourceLocation id) {
            this.id = id;
            this.colour = 0xffffff;
            this.roleText = Component.translatable("announcement.star.inner_blank");
            this.welcomeText = Component.translatable("announcement.star.welcome", this.roleText).withColor(0xF0F0F0);
            this.premiseText = (count) -> Component.translatable(
                    count == 1 ? "announcement.star.premise" : "announcement.star.premises", count);
            this.winText = Component.translatable("announcement.star.win." + this.id.getPath().toLowerCase())
                    .withColor(this.colour);
            this.goalText =(count)-> Component.translatable("announcement.star.goals.inner_blank").withColor(this.colour);
        }
        public RoleAnnouncementText(ResourceLocation id, int colour) {
            this(id, colour, findRole(id));
        }
        private static @Nullable SRERole findRole(ResourceLocation id) {
            try {
                return TMMRoles.getRole(id);
            } catch (Throwable ignored) {
                return null;
            }
        }
        private RoleAnnouncementText(ResourceLocation id, int colour, @Nullable SRERole r) {
            this.id = id;
            this.colour = colour;
            if (r == null) {
                this.roleText = id != null ? Component.translatable(RoleAssets.key(id, "announcement")) : null;
                this.welcomeText = Component.translatable("announcement.star.welcome", this.roleText).withColor(0xF0F0F0);
                this.premiseText = (count) -> Component
                        .translatable(count == 1 ? "announcement.star.premise" : "announcement.star.premises", count);
                this.goalText = (count) -> Component.translatable("announcement.star.goals." + id.getPath())
                        .withColor(this.colour);
                this.winText = Component.translatable("announcement.star.win." + this.id.getPath()).withColor(this.colour);
                return;
            }
            final SRERole matchedRole = r;
            var asset = RoleAssets.get(id);
            this.roleText = asset != null && Language.getInstance().has(asset.announcement())
                    ? Component.translatable(asset.announcement()).withColor(this.colour)
                    : matchedRole.getName().copy().withColor(this.colour);
            this.welcomeText = Component.translatable("announcement.star.welcome", this.roleText).withColor(0xF0F0F0);
            this.premiseText = (count) -> Component
                    .translatable(count == 1 ? "announcement.star.premise" : "announcement.star.premises", count);
            this.goalText = (count) -> matchedRole.getGoal().copy().withColor(this.colour);
            this.winText = Component.translatable("announcement.star.win." + this.id.getPath()).withColor(this.colour);
        }
        public RoleAnnouncementText(String name, int colour) { this(ResourceLocation.tryParse(name), colour); }
        public Component getLoseText() {
            ResourceLocation killerRoleId = ResourceLocation.fromNamespaceAndPath("starrailexpress", "killer");
            ResourceLocation civilianRoleId = ResourceLocation.fromNamespaceAndPath("starrailexpress", "civilian");
            if ("killer".equals(this.id.getPath())) {
                RoleAnnouncementText civilianText = ROLE_ANNOUNCEMENT_TEXTS.get(civilianRoleId);
                return civilianText != null ? civilianText.winText
                        : Component.literal("Passengers Win!").withColor(0xFFFFFF);
            } else {
                RoleAnnouncementText killerText = ROLE_ANNOUNCEMENT_TEXTS.get(killerRoleId);
                return killerText != null ? killerText.winText : Component.literal("Killers Win!").withColor(0xFF0000);
            }
        }
    }
    public static @Nullable RoleAnnouncementText getRoleAnnouncementText(ResourceLocation roleId) {
        return getFromId(roleId);
    }
    public static @Nullable RoleAnnouncementText getRoleAnnouncementText(String roleId) {
        return getFromId(ResourceLocation.tryParse(roleId));
    }
    public static final Component CIVILIAN_TITLE_TEXT = Component.translatable("announcement.star.title.civilian")
            .withColor(0x36E51B);
    public static final Component KILLER_TITLE_TEXT = Component.translatable("announcement.star.title.killer")
            .withColor(0xC13838);
    public static final Component LOOSE_END_TITLE_TEXT = Component.translatable("announcement.star.title.loose_end")
            .withColor(0x9F0000);
    public static final Component NEUTRAL_TITLE_TEXT = Component.translatable("announcement.star.title.neutral")
            .withColor(Color.YELLOW.getRGB());
    public static final Component VIGILANTE_TITLE_TEXT = Component.translatable("announcement.star.title.vigilante")
            .withColor(0x1B8AE5);
}
