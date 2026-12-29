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
		Ui.veil(g, W, H, (int) (0xA0 * reveal(0, 0, 0, 200)));
		Map<String, List<String>> log = Pulse.changelog();
		float left = 39, right = W - 39;
		float hp = enter(g, reveal(0, 0, 0, 240), 0, 6);
		float tw = Ui.text(g, "What's new", left, 43, Ui.H1, Ui.WHITE, Ui.TITLE);
		float x = left + tw + 10;
		x += Ui.text(g, "Nocten " + Pulse.version(), x, 45, 1f, Ui.WHITE, Ui.STRONG) + 10;
		Ui.textRight(g, "Read from the mod, never online", right, 45, 1f, Ui.dim(), Ui.STRONG);
		leave(g, hp);

		// The thread: one peak per release, oldest on the left; the running release is the tall lit one.
		float base = 123, top = 64;
		int n = versions.size();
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
			Ui.rect(g, sx, y - 0.6f, 0.5f, 2.2f, Ui.alpha(0x40, c.shadow()));
			Ui.rect(g, sx, y, 0.5f, 1, Ui.solid(c.structure()));
		}
		for (int i = 0; i < n; i++) {
			if (px[i] < edge - 5) continue;
			if (i == focus) {
				Ui.diamond(g, px[i], py[i], 12, Ui.alpha(0xA0, c.shadow()));
				Ui.diamond(g, px[i], py[i], 10, Ui.solid(c.structure()));
				Ui.diamondRing(g, px[i], py[i], 10, Ui.WHITE);
			} else {
				Ui.diamond(g, px[i], py[i], 6, Ui.solid(Ui.mix(c.deep(), c.background(), 0.4f)));
				Ui.diamondRing(g, px[i], py[i], 6, Ui.solid(c.structure()));
			}
			Ui.textCenter(g, versions.get(i), px[i], base + 9, 1f, i == focus ? Ui.WHITE : Ui.dim(), Ui.STRONG);
		}
		if (n == 0) Ui.textCenter(g, "No changelog in this build", (left + right) / 2, base + 9, 1f, Ui.dim(), Ui.STRONG);

		// The focused release.
		float fy = base + 27;
		float fp = enter(g, reveal(2, 240, 0, 260), 0, 6);
		prevBox = new Ui.Rect(left - 3, fy - 3, 16, 14);
		nextBox = new Ui.Rect(left + 16, fy - 3, 16, 14);
		Ui.text(g, "←", left, fy, 1f, focus < n - 1 ? Ui.WHITE : Ui.faint(), Ui.STRONG);
		Ui.text(g, "→", left + 19, fy, 1f, focus > 0 ? Ui.WHITE : Ui.faint(), Ui.STRONG);
		List<String> lines = n == 0 ? List.of() : log.get(versions.get(focus));
		if (n > 0) {
			float fx = left + 40;
			fx += Ui.text(g, "Nocten " + versions.get(focus), fx, fy - 1.8f, Ui.H1, Ui.WHITE, Ui.TITLE) + 8;
			fx += Ui.text(g, lines.size() + (lines.size() == 1 ? " change" : " changes"), fx, fy, 1f, Ui.WHITE, Ui.STRONG) + 8;
			if (versions.get(focus).equals(Pulse.release())) Ui.text(g, "Installed", fx, fy, 1f, Ui.dim(), Ui.STRONG);
		}
		Ui.hairline(g, left, fy + 15, right - left);
		leave(g, fp);

		float ly = fy + 27;
		int li = 0;
		for (String l : lines) {
			if (ly > H - 70) break;
			float lp = enter(g, reveal(li++, 320, 50, 260), 10, 0);
			Ui.diamondRing(g, left + 3, ly + 4, 6, Ui.alpha(0x90, 0xFFFFFF));
			ly = Ui.paragraph(g, l, left + 13, ly, 1f, right - left - 13, 10.5f, Ui.WHITE, Ui.STRONG) + 4.5f;
			leave(g, lp);
		}
		float by = Math.max(ly + 8, fy + 27 + 4 * 18 + 6);
		float bw = Ui.text(g, "Back", left, by, Ui.BODY, Ui.dim(), Ui.STRONG);
		Ui.text(g, "Esc", left + bw + 5, by, Ui.BODY, Ui.link(), Ui.STRONG);
		backBox = new Ui.Rect(left - 2, by - 3, 40, 14);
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
