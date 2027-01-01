package dev.caspel.nocten.core;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ThemeStyleTest {
    @Test void contrastVerdictsAndMaterialOffsets() {
        assertEquals("Clear", new ThemeStyle.Check("Text", 7.0).verdict());
        assertEquals("Readable", new ThemeStyle.Check("Text", 6.99).verdict());
        assertEquals("Readable", new ThemeStyle.Check("Text", 4.5).verdict());
        assertEquals("Hard to read", new ThemeStyle.Check("Text", 4.49).verdict());
        assertEquals("+60%", ThemeStyle.offset(160));
        assertEquals("0%", ThemeStyle.offset(100));
        assertEquals("\u221220%", ThemeStyle.offset(80));
    }

    @Test void untouchedPresetKeepsExactColours() {
        for (Themes t : Themes.values()) {
            ThemeStyle s = ThemeStyle.of(t);
            assertEquals(t.colors(), s.colors(), t.name());
            assertFalse(s.customColours());
            assertEquals(t.displayName(), s.displayName());
        }
    }

    @Test void roleChangeIsCustomAndRelatedTonesFollow() {
        ThemeStyle s = ThemeStyle.of(Themes.LILAC_NIGHTS);
        ThemeStyle.Hsl thread = s.role(ThemeStyle.Role.THREAD);
        ThemeStyle c = s.withRole(ThemeStyle.Role.THREAD, thread.withH(thread.h() + 120));
        assertEquals("Custom", c.displayName());
        assertTrue(c.customColours());
        Themes.Colors col = c.colors();
        assertEquals(c.role(ThemeStyle.Role.THREAD).rgb(), col.structure());
        // accent and highlight turn with the thread
        double turned = ThemeStyle.hsl(col.highlight())[0], was = ThemeStyle.hsl(Themes.LILAC_NIGHTS.colors().highlight())[0];
        assertEquals(Math.floorMod((int) Math.round(was) + 120, 360), Math.floorMod((int) Math.round(turned), 360), 2);
        // untouched roles stay exact
        assertEquals(Themes.LILAC_NIGHTS.colors().selection(), col.selection());
        assertEquals(Themes.LILAC_NIGHTS.colors().danger(), col.danger());
    }

    @Test void clampKeepsRolesUsable() {
        ThemeStyle s = ThemeStyle.of(Themes.LILAC_NIGHTS)
            .withRole(ThemeStyle.Role.SHADE, new ThemeStyle.Hsl(200, 50, 100))
            .withRole(ThemeStyle.Role.THREAD, new ThemeStyle.Hsl(10, 50, 0))
            .withRole(ThemeStyle.Role.DANGER, new ThemeStyle.Hsl(0, 0, 100));
        assertEquals(22, s.role(ThemeStyle.Role.SHADE).l());
        assertEquals(40, s.role(ThemeStyle.Role.THREAD).l());
        assertEquals(35, s.role(ThemeStyle.Role.DANGER).s());
        assertEquals(82, s.role(ThemeStyle.Role.DANGER).l());
        // white text stays readable on any shade the clamp allows
        assertTrue(Contrast.ratio(0xFFFFFF, s.colors().background()) >= 4.5);
        assertEquals(new ThemeStyle.Hsl(-30, 200, -5), new ThemeStyle.Hsl(330, 100, 0));
    }

    @Test void matchHueHarmonisesAllButDanger() {
        ThemeStyle s = ThemeStyle.of(Themes.EMBER);
        ThemeStyle m = s.withRole(ThemeStyle.Role.GLASS, s.role(ThemeStyle.Role.GLASS).withH(200)).matchHue(ThemeStyle.Role.GLASS);
        for (ThemeStyle.Role r : ThemeStyle.Role.values()) {
            if (r == ThemeStyle.Role.DANGER) assertEquals(s.role(r), m.role(r));
            else assertEquals(200, m.role(r).h(), r.name());
            assertEquals(Math.clamp(s.role(r).s(), r.minColour(), 100), m.role(r).s(), r.name());
        }
    }

    @Test void resetAndBase() {
        ThemeStyle s = ThemeStyle.of(Themes.TIDE).withMaterial(new ThemeStyle.Material(150, 2, 0, 50))
            .withRole(ThemeStyle.Role.SELECTION, new ThemeStyle.Hsl(10, 10, 90));
        ThemeStyle e = s.withBase(Themes.EMBER);
        assertEquals(Themes.EMBER.colors(), e.colors());
        assertEquals(s.material(), e.material());
        assertEquals(ThemeStyle.of(Themes.TIDE), s.reset());
    }

    @Test void contrastIsMeasuredLiveAndWarnsBelowAA() {
        ThemeStyle s = ThemeStyle.of(Themes.LILAC_NIGHTS);
        ThemeStyle.Check snow = s.weakest(0xBBC3CD);
        assertTrue(snow.passes(), snow.toString());
        // no glass tint at all on a white scene: secondary text cannot reach AA
        ThemeStyle clear = s.withMaterial(new ThemeStyle.Material(0, 5, 100, 100));
        assertFalse(clear.weakest(0xFFFFFF).passes());
        assertEquals(0xFFFFFF, clear.pennantGround(0xFFFFFF));
        for (ThemeStyle.Check c : s.textChecks(0x423C27)) assertTrue(c.ratio() >= 1);
    }

    @Test void roundTripThroughSettings(@TempDir Path dir) throws Exception {
        ThemeStyle s = ThemeStyle.of(Themes.ORCHARD)
            .withRole(ThemeStyle.Role.THREAD, new ThemeStyle.Hsl(300, 41, 75))
            .withMaterial(new ThemeStyle.Material(120, 7, 60, 140))
            .withShape(new ThemeStyle.Shape(ThemeStyle.Node.SQUARE, ThemeStyle.Corners.SHARP, 150))
            .withType(new ThemeStyle.Type(ThemeStyle.Face.GRENZE, ThemeStyle.Face.MINECRAFT, ThemeStyle.Face.GRENZE, false))
            .withMotion(new ThemeStyle.Motion(170));
        Settings settings = Settings.defaults();
        var profiles = new java.util.HashMap<>(settings.profiles());
        profiles.put(Settings.EXPLORATION, settings.active().withStyle(s));
        Path file = dir.resolve("nocten.properties");
        new Settings(Settings.EXPLORATION, profiles).save(file);
        Settings back = Settings.load(file);
        assertEquals(s, back.active().style());
        assertEquals(Themes.ORCHARD, back.active().theme());
        assertEquals(ThemeStyle.of(Themes.LILAC_NIGHTS), back.profiles().get(Settings.COMBAT).style());
        assertFalse(Files.readString(file).isBlank());
    }

    @Test void malformedTokensFallBack() {
        Properties p = new Properties();
        p.setProperty("x.roles", "1,2");
        p.setProperty("x.material", "a,b,c,d");
        p.setProperty("x.shape", "TRIANGLE,ROUND,100");
        p.setProperty("x.type", "COMIC,PLEX,PLEX,true");
        p.setProperty("x.motion", "9999");
        ThemeStyle s = ThemeStyle.read(p, "x.", Themes.PAPER);
        assertEquals(Themes.PAPER.colors(), s.colors());
        assertEquals(ThemeStyle.Material.DEFAULT, s.material());
        assertEquals(ThemeStyle.Shape.DEFAULT, s.shape());
        assertEquals(ThemeStyle.Type.DEFAULT, s.type());
        assertEquals(200, s.motion().stiffness());
        // a face not allowed for a role falls back to that role's default
        assertEquals(ThemeStyle.Face.PLEX, new ThemeStyle.Type(ThemeStyle.Face.GROTESK, ThemeStyle.Face.GRENZE, ThemeStyle.Face.GROTESK, true).text());
    }

    @Test void resetRoleGivesThePresetBack() {
        ThemeStyle s = ThemeStyle.of(Themes.LILAC_NIGHTS);
        ThemeStyle c = s.withRole(ThemeStyle.Role.THREAD, s.role(ThemeStyle.Role.THREAD).withH(40))
            .withRole(ThemeStyle.Role.DANGER, s.role(ThemeStyle.Role.DANGER).withL(50));
        ThemeStyle back = c.resetRole(ThemeStyle.Role.THREAD);
        assertEquals(s.role(ThemeStyle.Role.THREAD), back.role(ThemeStyle.Role.THREAD));
        assertNotEquals(s.role(ThemeStyle.Role.DANGER), back.role(ThemeStyle.Role.DANGER), "other roles keep their edit");
        assertEquals(s.colors(), back.resetRole(ThemeStyle.Role.DANGER).colors(), "all roles reset: the preset's exact colours");
    }

    @Test void sampledContrastTakesTheWorstSample() {
        ThemeStyle s = ThemeStyle.of(Themes.LILAC_NIGHTS);
        ThemeStyle.Check dark = s.weakest(0x202020), bright = s.weakest(0xFFFFFF);
        ThemeStyle.Check sampled = s.weakestOver(new int[] {0x202020, 0xFFFFFF, 0x7B9A7F});
        assertEquals(Math.min(dark.ratio(), bright.ratio()), sampled.ratio(), 1e-9);
        assertTrue(sampled.ratio() <= s.weakest(0x7B9A7F).ratio());
        assertThrows(IllegalArgumentException.class, () -> s.weakestOver(new int[0]));
    }
}
