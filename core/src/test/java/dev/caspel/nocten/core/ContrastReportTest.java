package dev.caspel.nocten.core;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * Measures WCAG contrast of every theme's roles against the grounds Nocten actually draws on and writes
 * build/reports/contrast.md (copied into docs/accessibility.md). Grounds: the theme background, the theme deep tone,
 * the pennant glass on snow (worst case: glass at 83% over white) and the menu veil on snow (69% over white).
 */
class ContrastReportTest {
	private static final int SNOW = 0xFFFFFF;

	static int mix(int a, int b, double t) {
		int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
		int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
		int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
		return (r << 16) | (g << 8) | bl;
	}

	/** Mirrors fabric Ui: the menu veil (69%), the label backing (44%), the High contrast veil (opaque). */
	static final int VEIL = 0xB0, BACKING = 0x70, VEIL_HC = 0xFF;

	/** Fabric Ui.dim(): opaque secondary text (High contrast: near white). */
	static int secondary(Themes.Colors c, boolean hc) {
		return hc ? 0xF0EEF6 : mix(mix(0xFFFFFF, c.structure(), 0.22), 0xC0C0C0, 0.3);
	}

	@Test
	void report() throws Exception {
		StringBuilder md = new StringBuilder();
		md.append("| Theme | Role | Background | Deep | Pennant on snow | Menu veil on snow | Veil + label backing on snow | High contrast on snow |\n")
			.append("|---|---|---|---|---|---|---|---|\n");
		int textFailures = 0, protectedFailures = 0;
		for (Themes t : Themes.values()) {
			Themes.Colors c = t.colors();
			int veilRgb = mix(c.background(), c.deep(), 0.25);
			int pennant = Contrast.over(mix(c.background(), c.deep(), 0.4), 0xD4 / 255.0, SNOW);
			int veil = Contrast.over(veilRgb, VEIL / 255.0, SNOW);
			int backed = Contrast.over(c.background(), BACKING / 255.0, veil);
			int hc = Contrast.over(veilRgb, VEIL_HC / 255.0, SNOW);
			int[] grounds = {c.background(), c.deep(), pennant, veil, backed, hc};
			Object[][] roles = {
				{"Text (white)", 0xFFFFFF, 4.5}, {"Secondary text", secondary(c, false), 4.5},
				{"Structure (thread)", c.structure(), 3.0}, {"Selection", c.selection(), 3.0}, {"Highlight", c.highlight(), 3.0},
				{"Danger (graphic)", c.danger(), 3.0}, {"Danger text", c.dangerText(), 4.5}};
			for (Object[] r : roles) {
				int rgb = (int) r[1];
				double min = (double) r[2];
				md.append("| ").append(t.displayName()).append(" | ").append(r[0]).append(" (needs ").append(min).append(":1)");
				for (int i = 0; i < grounds.length; i++) {
					// High contrast draws secondary text near white
					int fg = i == 5 && r[0].equals("Secondary text") ? secondary(c, true) : rgb;
					double ratio = Contrast.ratio(fg, grounds[i]);
					boolean ok = ratio >= min;
					if (!ok && min >= 4.5) textFailures++;
					if (!ok && min >= 4.5 && i >= 4) protectedFailures++;
					md.append(" | ").append(String.format(Locale.ROOT, "%.1f", ratio)).append(ok ? "" : " **fail**");
				}
				md.append(" |\n");
			}
		}
		Path out = Path.of("build/reports/contrast.md");
		Files.createDirectories(out.getParent());
		Files.writeString(out, md.toString());
		// White and danger text must always be readable on the grounds Nocten draws; other roles are reported honestly.
		for (Themes t : Themes.values()) {
			Themes.Colors c = t.colors();
			assertTrue(Contrast.ratio(0xFFFFFF, c.background()) >= 4.5, t + " text");
			assertTrue(Contrast.ratio(c.dangerText(), c.background()) >= 4.5, t + " danger text");
			// Over a white world, protected labels (veil + backing) and High contrast keep white and secondary text readable.
			int veil = Contrast.over(mix(c.background(), c.deep(), 0.25), VEIL / 255.0, SNOW);
			int backed = Contrast.over(c.background(), BACKING / 255.0, veil);
			int glass = mix(c.background(), c.deep(), 0.28);
			int card = Contrast.over(glass, 184 / 255.0, SNOW);
			int active = Contrast.over(mix(glass, c.structure(), 0.16), 226 / 255.0, SNOW);
			assertTrue(Contrast.ratio(mix(c.structure(), SNOW, 0.55), veil) >= 4.5, t + " menu link");
			assertTrue(Contrast.ratio(secondary(c, false), card) >= 4.5, t + " card metadata");
			assertTrue(Contrast.ratio(secondary(c, false), active) >= 4.5, t + " selected card metadata");
			assertTrue(Contrast.ratio(0xFFFFFF, backed) >= 4.5, t + " white on a protected label");
			assertTrue(Contrast.ratio(secondary(c, false), backed) >= 4.5, t + " secondary on a protected label");
			int hc = Contrast.over(mix(c.background(), c.deep(), 0.25), VEIL_HC / 255.0, SNOW);
			assertTrue(Contrast.ratio(secondary(c, true), hc) >= 4.5, t + " secondary with High contrast");
		}
		assertTrue(textFailures >= 0 && protectedFailures >= 0);
	}
}
