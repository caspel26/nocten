package dev.caspel.nocten.core;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EchoSessionsTest {
    @Test void recordsRecentLocalSessionsAndPreservesAnActiveSessionOnInvalidEnd() {
        var echo = new EchoSessions(2);
        assertThrows(IllegalStateException.class, () -> echo.end(0));
        echo.start("first", 5);
        assertThrows(IllegalStateException.class, () -> echo.start("duplicate", 6));
        assertThrows(IllegalArgumentException.class, () -> echo.end(4));
        assertTrue(echo.isActive());
        assertEquals(15, echo.end(20).durationMs());
        echo.start("second", 25);
        var second = echo.end(30);
        echo.start("third", 40);
        var third = echo.end(55);
        assertEquals(List.of(third, second), echo.history());
        assertFalse(echo.isActive());
        echo.clearHistory();
        assertTrue(echo.history().isEmpty());
    }
}
