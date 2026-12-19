package io.wifi.starrailexpress.api.role;

import io.wifi.starrailexpress.api.NormalRole;
import io.wifi.starrailexpress.api.SRERole;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RoleRelationsTest {
    private static SRERole role(String id) {
        return new NormalRole(ResourceLocation.parse("test:" + id), 0, false, true, SRERole.MoodType.FAKE, 20, false);
    }

    @Test void captureHoldsDirectLinksOnlyAndRestoresBothEndpointsInPlace() {
        var a = role("a");
        var b = role("b");
        a.addOccupationRoleOnce(b).addOpposingRole(b).addBothRelatedRole(b);
        var original = a.occupationRoles;
        var left = RoleRelations.capture(a);
        var right = RoleRelations.capture(b);
        assertFalse(left.opposingTwoWay());
        assertEquals(List.of(a), right.occupiedBy());
        assertThrows(UnsupportedOperationException.class, () -> left.opposing().clear());
        b.addOpposingRole(a);
        assertTrue(RoleRelations.capture(a).opposingTwoWay());
        assertFalse(left.opposingTwoWay());
        RoleRelations.unlinkOccupation(a, b.identifier(), b);
        RoleRelations.unlinkOpposition(a, b.identifier(), b);
        RoleRelations.unlinkRelated(a, b.identifier(), b);
        assertFalse(RoleRelations.capture(a).hasOutgoing());
        assertFalse(RoleRelations.capture(b).hasOutgoing());
        assertTrue(b.occupationedRoles.isEmpty());
        left.restore();
        right.restore();
        assertSame(original, a.occupationRoles);
        assertEquals(List.of(b), a.occupationRoles);
        assertTrue(b.occupationedRoles.contains(a));
        assertTrue(b.relatedRoles.contains(a));
        assertFalse(b.opposingRoles.contains(a));
    }

    @Test void staleIdsRemoveOnlyForwardLinksAndOrdinaryRollbackPreservesDuplicates() {
        var a = role("source");
        var b = role("missing");
        a.addOccupationRole(b);
        a.occupationRoles.add(b);
        var old = RoleRelations.capture(a);
        RoleRelations.unlinkOccupation(a, b.identifier(), null);
        assertTrue(a.occupationRoles.isEmpty());
        assertTrue(b.occupationedRoles.contains(a));
        old.restore();
        assertEquals(List.of(b, b), a.occupationRoles);
        old.restoreBaseline();
        assertEquals(List.of(b), a.occupationRoles);
    }
}
