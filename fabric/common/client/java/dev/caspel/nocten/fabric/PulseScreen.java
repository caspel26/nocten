package dev.caspel.nocten.fabric;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Pulse in the layout of ui/06-pulse.png: a header line, a thread with one peak per Nocten release (the running one
 * lit), the focused release described underneath, and its changes listed below. The text comes from the changelog
 * bundled in the mod; nothing is fetched or sent. Opening Pulse marks the running version as seen.
 * Left/Right move between releases, Esc goes back.
 */
public final class PulseScreen extends Canvas {
	private final List<String> versions;
	private int focus;
	private Ui.Rect backBox, prevBox, nextBox;

	public PulseScreen(Screen parent) {
		super("Nocten Pulse", parent);
		versions = new ArrayList<>(Pulse.changelog().keySet());
		focus = Math.max(0, versions.indexOf(Pulse.release()));
		Pulse.markSeen();
	}

	@Override
	protected boolean ownEntrance() { return true; }

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		Ui.veil(g, W, H, (int) (Ui.veilAlpha() * reveal(0, 0, 0, Ui.PANEL_MS)));
		Map<String, List<String>> log = Pulse.changelog();
		float left = Math.max(40, (W - 560) / 2), right = W - left;
		float hp = enterFrame(g);
		Ui.page(g, "Pulse", left, right, 328);
		float tw = Ui.section(g, "What's new", left, 43);
		float x = left + tw + 10;
		x += Ui.text(g, "Nocten " + Pulse.version(), x, 45, 1f, Ui.dim(), Ui.STRONG) + 10;
		// The thread: one peak per release, oldest on the left; the running release is the tall lit one.
		float base = 123, top = 64;
		int n = versions.size();
		// the note shares the header line when there is room; otherwise it takes its own line under the header (or, above
		// the timeline's peaks, is shortened), so it never runs into "What's new" and the version
		String note = "Read from the mod, never online";
		float noteW = Ui.width(note, Ui.STRONG, Ui.BODY);
		if (x + noteW <= right) Ui.textRight(g, note, right, 45.6f, Ui.BODY, Ui.dim(), Ui.STRONG);
		else if (n < 3) Ui.text(g, Ui.fitLabel(note, Ui.STRONG, Ui.BODY, right - left), left, 58, Ui.BODY, Ui.dim(), Ui.STRONG);
		else if (right - x >= 48) Ui.textRight(g, Ui.fitLabel(note, Ui.STRONG, Ui.BODY, right - x), right, 45.6f, Ui.BODY, Ui.dim(), Ui.STRONG);
		if (n >= 3) {
			float[] px = new float[n], py = new float[n];
			for (int i = 0; i < n; i++) {
				px[i] = n == 1 ? (left + right) / 2 : right - 40 - (right - left - 80) * i / (float) (n - 1);
				boolean running = versions.get(i).equals(Pulse.release());
				py[i] = running ? top : base - (base - top) * 0.55f;
			}
			// the thread draws itself from the right (newest) to the left, the peaks light as it passes
			float drawn = reveal(1, 60, 0, Fx.travel() ? 700 : 1);
			float edge = right - (right - left) * drawn;
			for (float sx = Math.max(left, edge); sx <= right; sx += 0.5f) {
				float y = base;
				for (int i = 0; i < n; i++) {
					float d = (sx - px[i]) / 9f;
					y = Math.min(y, base - (base - py[i]) * (float) Math.exp(-d * d));
				}
				Ui.rect(g, sx, y - 0.6f, Ui.hair(g, 0.5f), 2.2f, Ui.alpha(0x40, c.shadow()));
				Ui.rect(g, sx, y, Ui.hair(g, 0.5f), 1, Ui.solid(Ui.thread()));
			}
			for (int i = 0; i < n; i++) {
				if (px[i] < edge - 5) continue;
				Ui.timelineNode(g, px[i], py[i], i == focus);
				Ui.textCenter(g, versions.get(i), px[i], base + 9, 1f, i == focus ? Ui.WHITE : Ui.dim(), Ui.STRONG);
			}
		} else base = x + noteW <= right ? 56 : 66;
		if (n == 0) Ui.textCenter(g, "No changelog in this build", (left + right) / 2, base + 9, 1f, Ui.dim(), Ui.STRONG);

		// The focused release.
		float fy = base + 27;
		float fp = enter(g, reveal(2, 240, 0, 260), 0, 6);
		if (n > 1) {
			prevBox = new Ui.Rect(left - 3, fy - 3, 16, 14);
			nextBox = new Ui.Rect(left + 16, fy - 3, 16, 14);
			Ui.text(g, "←", left, fy, 1f, focus < n - 1 ? prevBox.hit(mx, my) ? Ui.WHITE : Ui.link() : Ui.faint(), Ui.STRONG);
			Ui.text(g, "→", left + 19, fy, 1f, focus > 0 ? nextBox.hit(mx, my) ? Ui.WHITE : Ui.link() : Ui.faint(), Ui.STRONG);
		}
		List<String> lines = n == 0 ? List.of() : log.get(versions.get(focus));
		if (n > 0) {
			float fx = n == 1 ? left + 8 : left + 40;
			if (n == 1) Ui.card(g, left, fy - 5, right - left, 19, false);
			// the running release reads exactly as in the header (0.1.0-dev, not 0.1.0)
			boolean running = versions.get(focus).equals(Pulse.release());
			fx += Ui.section(g, "Nocten " + (running ? Pulse.version() : versions.get(focus)), fx, fy - 1) + Ui.PAD;
			fx += Ui.text(g, lines.size() + (lines.size() == 1 ? " change" : " changes"), fx, fy, 1f, Ui.WHITE, Ui.STRONG) + 8;
			if (running) Ui.text(g, "Installed", fx, fy, 1f, Ui.dim(), Ui.STRONG);
		}
		if (n != 1) Ui.hairline(g, left, fy + 17, right - left); // a single release sits in its own card: no second rule under it
		leave(g, fp);

		float ly = fy + 27;
		int li = 0;
		for (String l : lines) {
			if (ly > H - 70) break;
			float lp = enter(g, reveal(li++, 320, 50, 260), 10, 0);
			Ui.marker(g, left + 3, ly + 4, false);
			ly = Ui.paragraph(g, l, left + 13, ly, 1f, right - left - 13, 10.5f, Ui.WHITE, Ui.STRONG) + 4.5f;
			leave(g, lp);
		}
		float by = Math.max(ly + 8, fy + 27 + 4 * 18 + 6);
		backBox = Ui.backLink(g, left, by, mx, my);
		leave(g, hp);
	}

	@Override
	protected boolean key(int key, int mods) {
		int n = versions.size();
		switch (key) {
			case 263 -> focus = Math.min(Math.max(0, n - 1), focus + 1);
			case 262 -> focus = Math.max(0, focus - 1);
			default -> { return false; }
		}
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		int n = versions.size();
		if (backBox != null && backBox.hit(x, y)) { onClose(); return true; }
		if (prevBox != null && prevBox.hit(x, y)) { focus = Math.min(Math.max(0, n - 1), focus + 1); return true; }
		if (nextBox != null && nextBox.hit(x, y)) { focus = Math.max(0, focus - 1); return true; }
		return false;
	}
}
