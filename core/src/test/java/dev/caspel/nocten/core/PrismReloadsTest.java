package dev.caspel.nocten.core;

import static org.junit.jupiter.api.Assertions.*;

import dev.caspel.nocten.core.PrismMix.Kind;
import org.junit.jupiter.api.Test;

/** Audit #04 and #05: server transitions always end with the right mix, failed reloads never count as applied. */
class PrismReloadsTest {
    private static PrismStore store() {
        PrismStore s = new PrismStore();
        s.put(PrismMix.empty("Everyday").choose(Kind.BLOCKS, "file/meadow"));
        s.put(PrismMix.empty("PvP").takeOut("file/meadow"));
        s.server("pvp.example.net", "PvP");
        return s;
    }

    @Test void assignedThenUnassignedThenSinglePlayerThenAssigned() {
        PrismStore s = store();
        PrismReloads r = new PrismReloads();
        r.appliedDirectly(s.effective(null)); // start-up loaded Everyday
        PrismMix next = r.onServer(s, "pvp.example.net");
        assertEquals("PvP", next.name(), "joining the assigned server reloads with its mix");
        assertNull(r.finished(true, null));
        assertEquals("PvP", r.applied().name());
        next = r.onServer(s, "other.example.net");
        assertNotNull(next, "leaving for an unassigned server must not keep the server mix");
        assertEquals("Everyday", next.name());
        r.finished(true, null);
        assertNull(r.onServer(s, null), "single player uses Everyday too: nothing to reload");
        assertEquals("PvP", r.onServer(s, "PVP.example.net").name(), "server addresses ignore case");
        r.finished(true, null);
        assertTrue(PrismMix.sameEffect(r.applied(), s.preset("PvP")));
    }

    @Test void leavingToTheGamesOwnListReloadsToo() {
        PrismStore s = new PrismStore();
        s.put(PrismMix.empty("Server").takeOut("file/a"));
        s.server("a.net", "Server");
        PrismReloads r = new PrismReloads();
        assertEquals("Server", r.onServer(s, "a.net").name());
        r.finished(true, null);
        PrismMix back = r.onServer(s, null);
        assertNotNull(back, "the empty global preset differs from the server mix");
        assertTrue(back.isEmpty());
    }

    @Test void failedReloadIsNeverApplied() {
        PrismReloads r = new PrismReloads();
        PrismMix a = PrismMix.empty("A").takeOut("x");
        assertTrue(r.request(a));
        assertTrue(r.running());
        assertNull(r.finished(false, "boom"));
        assertNull(r.applied(), "a failed reload leaves the previous mix applied");
        assertFalse(r.running(), "and releases the loading state");
        assertEquals("boom", r.lastError());
        assertTrue(r.needsReload(a));
        assertTrue(r.request(a), "retry is possible");
        r.finished(true, null);
        assertNull(r.lastError());
        assertFalse(r.needsReload(a));
    }

    @Test void overlappingRequestsAreCoalesced() {
        PrismReloads r = new PrismReloads();
        PrismMix a = PrismMix.empty("A").takeOut("x"), b = PrismMix.empty("B").takeOut("y"), c = PrismMix.empty("C").takeOut("z");
        assertTrue(r.request(a));
        assertFalse(r.request(b), "a second request waits");
        assertFalse(r.request(c), "and a third replaces it");
        PrismMix next = r.finished(true, null);
        assertSame(c, next, "one more reload, with the newest request");
        assertNull(r.finished(true, null));
        assertSame(c, r.applied());
        assertTrue(r.request(a));
        assertFalse(r.request(PrismMix.empty("A2").takeOut("x")));
        assertNull(r.finished(true, null), "a waiting request with the same effect as the result needs no reload");
    }

    @Test void sameEffectIgnoresNamesAndTreatsNullAsEmpty() {
        assertTrue(PrismMix.sameEffect(null, PrismMix.empty("Everyday")));
        assertTrue(PrismMix.sameEffect(PrismMix.empty("A").takeOut("x"), PrismMix.empty("B").takeOut("x")));
        assertFalse(PrismMix.sameEffect(null, PrismMix.empty("A").takeOut("x")));
        assertEquals(2, PrismMix.empty("A").takeOut("x").choose(Kind.ITEMS, "y").changesFrom(PrismMix.empty("A")));
    }

    @Test void removingAPresetFallsBack() {
        PrismStore s = store();
        s.activate("PvP");
        assertTrue(s.remove("PvP"));
        assertEquals("Everyday", s.activeName());
        assertNull(s.server("pvp.example.net"));
        assertFalse(s.remove("Everyday"), "the last preset stays");
    }
}
