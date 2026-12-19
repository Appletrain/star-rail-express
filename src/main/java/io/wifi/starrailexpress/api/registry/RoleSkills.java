package io.wifi.starrailexpress.api.registry;

import io.wifi.starrailexpress.api.RoleSkill;
import io.wifi.starrailexpress.api.RoleSkill.Definition;
import net.minecraft.resources.ResourceLocation;
import java.util.*;

import static io.wifi.starrailexpress.api.registry.SreRoleRegistries.*;

/** Adapts existing item, hold and toggle handlers while letting packs select slots and tuning. */
public final class RoleSkills {
    private RoleSkills() {}
    private record Bound(ResourceLocation owner, Definition code) implements RoleBootstrap.RoleSkillHandler {
        @Override public boolean execute(RoleActionContext context) {
            if (!owner.equals(context.roleId()) || !(context instanceof RoleActions action) || action.input() == null)
                return false;
            return code.handler().use(action.input());
        }
    }

    public static void capture(ResourceLocation role, List<Definition> skills) {
        for (var def : skills) {
            if (!ROLE_SKILL_HANDLER.containsKey(def.id()))
                add(ROLE_SKILL_HANDLER, def.id(), new Bound(role, def), RolePacks.provider(role));
        }
    }

    static List<Definition> compile(ResourceLocation role, List<RoleFileDefinition.Skill> skills) {
        List<Definition> out = new ArrayList<>();
        for (var skill : skills) {
            var handler = resolve(ROLE_SKILL_HANDLER, skill.handler());
            if (handler == null) throw new IllegalArgumentException("Unavailable skill " + skill.handler());
            if (handler instanceof Bound bound && !bound.owner().equals(role))
                throw new IllegalArgumentException("skills.handler " + skill.handler() + " belongs to " + bound.owner());
            boolean shifted = skill.slot().equals("secondary_shift_g");
            if (!shifted && !skill.slot().equals("primary_g")) {
                if (handler instanceof Bound) throw new IllegalArgumentException("Expected active slot for " + skill.handler());
                continue;
            }
            RoleSkill.Handler callback = input -> handler.execute(new RoleActions(input.player(), role, input));
            var id = skill.handler();
            var d = handler instanceof Bound bound ? bound.code()
                    : RoleSkill.skill(id, "skill." + id.getNamespace() + "." + id.getPath() + ".name", callback).build();
            out.add(new Definition(id, d.nameKey(), skill.cooldown(), skill.charges(), d.continuous(),
                    d.holdIntervalTicks(), d.noCastCCA(), d.announceInfo(), d.toggleable(), shifted,
                    d.modeSwitch(), skill.hud(), d.withTarget(), callback));
        }
        return List.copyOf(out);
    }
}
