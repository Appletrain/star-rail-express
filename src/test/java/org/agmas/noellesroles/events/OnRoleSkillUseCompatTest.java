// SPDX-License-Identifier: GPL-3.0-or-later
package org.agmas.noellesroles.events;

import io.wifi.starrailexpress.api.SRERole;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class OnRoleSkillUseCompatTest {

    @Test
    void legacyOnRoleSkillUseMatchesSre4BinaryContract() throws Exception {
        Class<?> cls = OnRoleSkillUse.class;
        assertTrue(cls.isInterface(), "Legacy OnRoleSkillUse must remain an interface");

        Field before = cls.getDeclaredField("BEFORE");
        Field after = cls.getDeclaredField("AFTER");
        assertEquals(Event.class, before.getType());
        assertEquals(Event.class, after.getType());
        assertTrue(Modifier.isPublic(before.getModifiers()) && Modifier.isStatic(before.getModifiers()) && Modifier.isFinal(before.getModifiers()));
        assertTrue(Modifier.isPublic(after.getModifiers()) && Modifier.isStatic(after.getModifiers()) && Modifier.isFinal(after.getModifiers()));

        Method onUse = cls.getDeclaredMethod("onUse", ServerPlayer.class, SRERole.class);
        assertEquals(boolean.class, onUse.getReturnType());
        assertTrue(Modifier.isAbstract(onUse.getModifiers()));
    }

    @Test
    void legacyEventsCanRegisterAndInvokeDirectly() {
        AtomicInteger beforeHits = new AtomicInteger();
        AtomicInteger afterHits = new AtomicInteger();

        OnRoleSkillUse.BEFORE.register((player, role) -> {
            beforeHits.incrementAndGet();
            return true;
        });
        OnRoleSkillUse.AFTER.register((player, role) -> {
            afterHits.incrementAndGet();
            return true;
        });

        assertTrue(OnRoleSkillUse.BEFORE.invoker().onUse(null, null));
        assertTrue(OnRoleSkillUse.AFTER.invoker().onUse(null, null));
        assertEquals(1, beforeHits.get());
        assertEquals(1, afterHits.get());

        // Non-ServerPlayer / null passed via new SRE 5.0 event must safely pass through without NPE/CCE
        assertTrue(io.wifi.starrailexpress.event.OnRoleSkillUse.BEFORE.invoker().onUse(null, null));
        assertTrue(io.wifi.starrailexpress.event.OnRoleSkillUse.AFTER.invoker().onUse(null, null));
    }
}
