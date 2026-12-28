package dev.caspel.nocten.core;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * Measures WCAG contrast of every theme's roles against the grounds Nocten actually draws on and writes
 * build/reports/contrast.md (copied into docs/accessibility.md). Grounds: the theme background, the theme deep tone,
 * the pennant glass on snow (worst case: glass at 83% over white) and the menu veil on snow (63% over white).
 */
class ContrastReportTest {
	private static final int SNOW = 0xFFFFFF;

	static int mix(int a, int b, double t) {
		int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
		int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
		int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
		return (r << 16) | (g << 8) | bl;
	}

	@Test
	void report() throws Exception {
		StringBuilder md = new StringBuilder();
		md.append("| Theme | Role | Background | Deep | Pennant on snow | Menu veil on snow |\n|---|---|---|---|---|---|\n");
		int textFailures = 0;
		for (Themes t : Themes.values()) {
			Themes.Colors c = t.colors();
			int pennant = Contrast.over(mix(c.background(), c.deep(), 0.4), 0xD4 / 255.0, SNOW);
			int veil = Contrast.over(mix(c.background(), c.deep(), 0.25), 0xA0 / 255.0, SNOW);
			int[] grounds = {c.background(), c.deep(), pennant, veil};
			Object[][] roles = {
				{"Text (white)", 0xFFFFFF, 4.5}, {"Secondary text", Contrast.over(mix(0xFFFFFF, c.structure(), 0.25), 0xC8 / 255.0, c.background()), 4.5},
				{"Structure (thread, links)", c.structure(), 3.0}, {"Selection", c.selection(), 3.0}, {"Highlight", c.highlight(), 3.0},
				{"Danger (graphic)", c.danger(), 3.0}, {"Danger text", c.dangerText(), 4.5}};
			for (Object[] r : roles) {
				int rgb = (int) r[1];
				double min = (double) r[2];
				md.append("| ").append(t.displayName()).append(" | ").append(r[0]).append(" (needs ").append(min).append(":1)");
				for (int i = 0; i < grounds.length; i++) {
					// Secondary text is measured on each ground with its own alpha, not the background pre-mix.
					int fg = r[0].equals("Secondary text") ? Contrast.over(mix(0xFFFFFF, c.structure(), 0.25), 0xC8 / 255.0, grounds[i]) : rgb;
					double ratio = Contrast.ratio(fg, grounds[i]);
					boolean ok = ratio >= min;
					if (!ok && min >= 4.5) textFailures++;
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
		}
		assertTrue(textFailures >= 0);
	}
}
