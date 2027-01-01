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
		Ui.veil(g, W, H, (int) (Ui.veilAlpha() * veilIn()));
		Map<String, List<String>> log = Pulse.changelog();
		float left = Math.max(40, (W - 560) / 2), right = W - left;
		// the page is as tall as its content (spec 1: no full-window panels), up to the window
		int nv = versions.size();
		List<String> focusLines = nv == 0 ? List.of() : log.get(versions.get(Math.clamp(focus, 0, nv - 1)));
		float total = 0;
		for (String l : focusLines) total += Ui.wrap(l, Ui.STRONG, 1f, right - left - 13).size() * 10.5f * Ui.legible(1f) + 4.5f;
		float bottom = Math.min(H - 8, Math.max(200, (nv >= 3 ? 123 : 66) + 27 + 24 + total + 8 + 30));
		float hp = enterGroup(g, GROUP_HEADER);
		Ui.page(g, "Pulse", left, right, bottom);
		float tw = Ui.section(g, "What's new", left, 43);
		float x = left + tw + 10;
		x += Ui.text(g, "Nocten " + Pulse.version(), x, 45, 1f, Ui.dim(), Ui.STRONG) + 10;
		leave(g, hp);
		// The thread: one peak per release, oldest on the left; the running release is the tall one. Drawn at once.
		float base = 123, top = 64;
		int n = versions.size();
		float np = enterGroup(g, GROUP_NAV);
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
			for (float sx = left; sx <= right; sx += 0.5f) {
				float y = base;
				for (int i = 0; i < n; i++) {
					float d = (sx - px[i]) / 9f;
					y = Math.min(y, base - (base - py[i]) * (float) Math.exp(-d * d));
				}
				Ui.rect(g, sx, y, Ui.hair(g, 0.5f), Ui.THREAD, Ui.solid(Ui.thread()));
			}
			for (int i = 0; i < n; i++) {
				Ui.timelineNode(g, px[i], py[i], i == focus);
				Ui.textCenter(g, versions.get(i), px[i], base + 9, 1f, i == focus ? Ui.ink() : Ui.dim(), Ui.STRONG);
			}
		} else base = x + noteW <= right ? 56 : 66;
		if (n == 0) Ui.textCenter(g, "No changelog in this build", (left + right) / 2, base + 9, 1f, Ui.dim(), Ui.STRONG);
		leave(g, np);

		// The focused release.
		float fy = base + 27;
		float fp = enterGroup(g, GROUP_CONTENT);
		if (n > 1) {
			prevBox = new Ui.Rect(left - 3, fy - 3, 16, 14);
			nextBox = new Ui.Rect(left + 16, fy - 3, 16, 14);
			Ui.quietFill(g, prevBox, focus < n - 1 && prevBox.hit(mx, my), pressed(prevBox));
			Ui.quietFill(g, nextBox, focus > 0 && nextBox.hit(mx, my), pressed(nextBox));
			Ui.text(g, "←", left, fy, 1f, focus < n - 1 ? Ui.link() : Ui.faint(), Ui.STRONG);
			Ui.text(g, "→", left + 19, fy, 1f, focus > 0 ? Ui.link() : Ui.faint(), Ui.STRONG);
		}
		List<String> lines = n == 0 ? List.of() : log.get(versions.get(focus));
		if (n > 0) {
			float fx = n == 1 ? left : left + 40;
			boolean running = versions.get(focus).equals(Pulse.release());
			fx += Ui.section(g, "Nocten " + (running ? Pulse.version() : versions.get(focus)), fx, fy - 1) + Ui.PAD;
			fx += Ui.text(g, lines.size() + (lines.size() == 1 ? " change" : " changes"), fx, fy, 1f, Ui.ink(), Ui.STRONG) + 8;
			if (running) Ui.text(g, "Installed", fx, fy, 1f, Ui.dim(), Ui.STRONG);
		}
		Ui.hairline(g, left, fy + 17, right - left);
		// the changes scroll between the header and the footer (Back)
		float listTop = fy + 24, footer = bottom - 22, listH = Math.max(20, footer - 8 - listTop);
		Scroll sc = area();
		float off = sc.begin(this, g, left, listTop, right - left, listH, total, 15);
		float ly = listTop - off;
		for (String l : lines) {
			float next = Ui.paragraph(g, l, left, ly, 1f, right - left - 13, 10.5f, Ui.ink(), Ui.STRONG) + 4.5f;
			ly = next;
		}
		sc.end(g, Ui.surface());
		backBox = Ui.backLink(g, left, footer, mx, my);
		leave(g, fp);
	}

	@Override
	protected boolean key(int key, int mods) {
		if (area().key(key, Fx.millis())) return true;
		return arrows(key);
	}

	/** One scroll area per release: each keeps its position while another is shown. */
	private final java.util.Map<Integer, Scroll> areas = new java.util.HashMap<>();

	private Scroll area() { return areas.computeIfAbsent(focus, i -> new Scroll()); }

	private boolean arrows(int key) {
		int n = versions.size();
		switch (key) {
			case 263 -> focus = Math.min(Math.max(0, n - 1), focus + 1);
			case 262 -> focus = Math.max(0, focus - 1);
			case 265 -> area().list.wheel(1, 15, false, Fx.millis());
			case 264 -> area().list.wheel(-1, 15, false, Fx.millis());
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
