package dev.caspel.nocten.core;

import static org.junit.jupiter.api.Assertions.*;

import dev.caspel.nocten.core.PrismMix.Kind;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PrismMixTest {
    static final List<String> SELECTED = List.of("vanilla", "file/ember", "file/meadow", "file/rain", "file/softline", "server/abc");
    static final Set<String> LOCKED = Set.of("vanilla", "server/abc");
    static final Set<String> AVAILABLE = Set.of("vanilla", "file/ember", "file/meadow", "file/rain", "file/softline", "server/abc", "file/inkwell");
    static final Map<String, Set<Kind>> BRINGS = Map.of(
        "vanilla", Set.of(Kind.values()),
        "file/ember", Set.of(Kind.BLOCKS, Kind.ITEMS, Kind.INTERFACE),
        "file/meadow", Set.of(Kind.BLOCKS, Kind.MOBS),
        "file/rain", Set.of(Kind.SOUNDS),
        "file/softline", Set.of(Kind.BLOCKS, Kind.ITEMS, Kind.INTERFACE),
        "server/abc", Set.of(Kind.SOUNDS, Kind.TEXT),
        "file/inkwell", Set.of(Kind.INTERFACE));

    @Test void kindsByPath() {
        assertEquals(Kind.BLOCKS, Kind.of("textures/block/grass_block_top.png"));
        assertEquals(Kind.BLOCKS, Kind.of("blockstates/stone.json"));
        assertEquals(Kind.ITEMS, Kind.of("items/diamond_sword.json"));
        assertEquals(Kind.INTERFACE, Kind.of("textures/gui/sprites/hud/heart/full.png"));
        assertEquals(Kind.SOUNDS, Kind.of("sounds.json"));
        assertEquals(Kind.TEXT, Kind.of("lang/en_us.json"));
        assertNull(Kind.of("shaders/core/x.vsh"));
        assertEquals(List.of("sounds"), Kind.SOUNDS.roots());
    }

    @Test void emptyMixIsTheGamesRule() {
        PrismMix m = PrismMix.empty("Everyday");
        List<String> use = m.inUse(SELECTED, LOCKED, AVAILABLE);
        assertEquals(SELECTED, use);
        assertTrue(m.hidden(use, LOCKED).isEmpty());
        assertEquals("file/softline", m.winner(Kind.BLOCKS, use, LOCKED, BRINGS));
        assertEquals("server/abc", m.winner(Kind.SOUNDS, use, LOCKED, BRINGS));
        assertEquals("file/meadow", m.winner(Kind.MOBS, use, LOCKED, BRINGS));
    }

    @Test void choosingAPackHidesThatKindAboveIt() {
        PrismMix m = PrismMix.empty("Everyday").choose(Kind.BLOCKS, "file/meadow");
        List<String> use = m.inUse(SELECTED, LOCKED, AVAILABLE);
        var hidden = m.hidden(use, LOCKED);
        assertEquals(Set.of(Kind.BLOCKS), hidden.get("file/rain"));
        assertEquals(Set.of(Kind.BLOCKS), hidden.get("file/softline"));
        assertNull(hidden.get("server/abc"));
        assertNull(hidden.get("file/ember"));
        assertEquals("file/meadow", m.winner(Kind.BLOCKS, use, LOCKED, BRINGS));
        assertEquals("file/softline", m.winner(Kind.ITEMS, use, LOCKED, BRINGS));
        // the game itself
        PrismMix d = m.choose(Kind.ITEMS, "vanilla");
        assertEquals("vanilla", d.winner(Kind.ITEMS, use, LOCKED, BRINGS));
        // a locked server pack still wins what it brings
        PrismMix s = m.choose(Kind.SOUNDS, "file/rain");
        assertEquals("server/abc", s.winner(Kind.SOUNDS, use, LOCKED, BRINGS));
        assertEquals("file/softline", m.choose(Kind.BLOCKS, null).winner(Kind.BLOCKS, use, LOCKED, BRINGS));
    }

    @Test void takeOutPutInAndMove() {
        PrismMix m = PrismMix.empty("x").choose(Kind.ITEMS, "file/softline").takeOut("file/softline");
        assertFalse(m.choices().containsKey(Kind.ITEMS));
        List<String> use = m.inUse(SELECTED, LOCKED, AVAILABLE);
        assertFalse(use.contains("file/softline"));
        m = m.putIn("file/inkwell");
        use = m.inUse(SELECTED, LOCKED, AVAILABLE);
        assertEquals("file/inkwell", use.get(use.size() - 2)); // under the server pack
        assertEquals("server/abc", use.getLast());
        assertEquals(m, m.putIn("file/softline").takeOut("file/softline"));
        // moving keeps locked packs in place
        PrismMix moved = m.move(use, LOCKED, "file/ember", 1);
        List<String> after = moved.inUse(SELECTED, LOCKED, AVAILABLE);
        assertEquals("vanilla", after.getFirst());
        assertEquals("server/abc", after.getLast());
        assertEquals(after.indexOf("file/meadow") + 1, after.indexOf("file/ember"));
        assertSame(moved, moved.move(after, LOCKED, "vanilla", 1));
        // packs that are gone are ignored
        assertEquals(List.of("vanilla"), PrismMix.empty("x").putIn("file/gone").inUse(List.of("vanilla"), Set.of("vanilla"), Set.of("vanilla")));
    }

    @Test void compatibilityWords() {
        Map<Integer, String> k = PrismMix.KNOWN_FORMATS;
        assertNull(PrismMix.compatibility(90, 110, 104, "26.4", k));
        assertEquals("For 26.3", PrismMix.compatibility(97, 97, 104, "26.4", k));
        assertEquals("For before 26.3", PrismMix.compatibility(60, 80, 104, "26.4", k));
        assertEquals("needs 26.4", PrismMix.compatibility(104, 104, 97, "26.3", k));
        assertEquals("needs newer than 26.4", PrismMix.compatibility(120, 130, 104, "26.4", k));
    }

    @Test void storeRoundTrip(@TempDir Path dir) throws Exception {
        PrismStore s = new PrismStore();
        assertEquals("Everyday", s.activeName());
        PrismMix m = s.active().choose(Kind.BLOCKS, "file/meadow").putIn("file/inkwell").takeOut("file/rain");
        s.put(m);
        PrismMix copy = s.saveAsNew(m.choose(Kind.TEXT, "vanilla"));
        assertEquals("Mix 2", copy.name());
        assertEquals("Mix 2", s.activeName());
        s.server("Play.Example.net", "Mix 2");
        Path f = dir.resolve("nocten-prism.properties");
        s.save(f);
        PrismStore back = PrismStore.load(f);
        assertEquals(s.presets(), back.presets());
        assertEquals("Mix 2", back.activeName());
        assertEquals("Mix 2", back.server("play.example.net"));
        assertEquals(1, PrismStore.load(dir.resolve("missing")).presets().size());
    }
}
