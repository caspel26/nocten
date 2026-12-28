package dev.caspel.nocten.core;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShiftTest {
    @Test void resolvesPriorityThenInputOrderAndAllowsManualOverride() {
        var shift = new Shift<>("exploration", List.of(
                new Shift.Rule<Integer>("combat", 10, hp -> hp <= 15),
                new Shift.Rule<Integer>("critical", 20, hp -> hp <= 6),
                new Shift.Rule<Integer>("later", 20, hp -> hp <= 6)));
        assertEquals("exploration", shift.resolve(20));
        assertEquals("combat", shift.resolve(10));
        assertEquals("critical", shift.resolve(6));
        shift.setOverride("manual");
        assertEquals("manual", shift.resolve(4));
        shift.setOverride(null);
        assertEquals("critical", shift.resolve(4));
    }
}
