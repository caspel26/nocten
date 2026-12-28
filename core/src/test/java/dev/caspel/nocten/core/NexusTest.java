package dev.caspel.nocten.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class NexusTest {
    @Test void mapsTheNineKeysOnlyWhileOpen() {
        var nexus = new Nexus();
        for (int slot = 1; slot <= 9; slot++) nexus.bind(slot, new Nexus.Command("command" + slot, "Command " + slot));
        assertNull(nexus.commandForHotbarKey(9));
        nexus.setOpen(true);
        for (int slot = 1; slot <= 9; slot++) assertEquals("command" + slot, nexus.commandForHotbarKey(slot).id());
        nexus.bind(5, null);
        assertNull(nexus.commandForHotbarKey(5));
        assertTrue(nexus.isOpen());
        nexus.setOpen(false);
        assertNull(nexus.commandForHotbarKey(1));
        assertThrows(IndexOutOfBoundsException.class, () -> nexus.binding(10));
    }
}
