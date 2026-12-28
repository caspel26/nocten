package dev.caspel.nocten.core;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PrismOrderTest {
    @Test void movesPacksAndChecksInclusiveCompatibility() {
        var first = new PrismOrder.Pack("first", 2, 5);
        var second = new PrismOrder.Pack("second", 3, 5);
        var order = new PrismOrder(List.of(first, second));
        assertTrue(order.compatible(3));
        assertTrue(order.compatible(5));
        assertFalse(order.compatible(2));
        assertEquals(PrismOrder.Compatibility.REQUIRES_NEWER_CLIENT, second.compatibility(2));
        assertEquals(PrismOrder.Compatibility.REQUIRES_OLDER_CLIENT, first.compatibility(6));
        assertEquals(List.of(second, first), order.move(0, 1).packs());
        assertEquals(first, order.packs().getFirst());
        assertThrows(IllegalArgumentException.class, () -> new PrismOrder(List.of(first, first)));
    }
}
