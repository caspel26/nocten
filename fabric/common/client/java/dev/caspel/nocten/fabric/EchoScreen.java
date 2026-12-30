package dev.caspel.nocten.fabric;

import dev.caspel.nocten.core.EchoSessions;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/**
 * Echo in the layout of ui/06-pulse.png: your recent play sessions as peaks on a thread (taller = longer), the
 * focused one described underneath, and the list below. Stored in config/nocten-echo.properties, never sent anywhere.
 * Left/Right move along the thread; C (or Clear) clears the history, with Undo.
 */
public final class EchoScreen extends Canvas {
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH).withZone(ZoneId.systemDefault());
	private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH).withZone(ZoneId.systemDefault());
	private static final int SHOWN = 12;
	private int focus;
	private Ui.Rect clearBox, backBox, prevBox, nextBox;

	public EchoScreen() { this(null); }

	public EchoScreen(Screen parent) { super("Nocten Echo", parent); }

	private static long start(EchoSessions.Session e) { return e.startedAt(); }
	private static long end(EchoSessions.Session e) { return e.endedAt(); }

	private static String duration(EchoSessions.Session e) {
		long min = Math.max(0, e.durationMs() / 60000);
		return min < 1 ? "under a minute" : min >= 60 ? (min / 60) + " h " + (min % 60) + " min" : min + " min";
	}

	/** Clears the history with an Undo toast (Ctrl+Z or a click), so one key press is never final. */
	private void clear() {
		var before = List.copyOf(NoctenState.echo());
		if (before.isEmpty()) return;
		NoctenState.echoClear();
		toast("History cleared", () -> NoctenState.echoRestore(before));
	}

	@Override
	protected boolean ownEntrance() { return true; }

	@Override
	protected void paint(GuiGraphicsExtractor g) {
		var c = Ui.colors();
		Ui.veil(g, W, H, (int) (Ui.veilAlpha() * reveal(0, 0, 0, Ui.PANEL_MS)));
		List<EchoSessions.Session> list = NoctenState.echo();
		int n = Math.min(SHOWN, list.size());
		focus = Math.clamp(focus, 0, Math.max(0, n - 1));
		float left = 39, right = W - left;
		float hp = enter(g, reveal(0, 0, 0, 240), 0, 6);
		float tw = Ui.header(g, n == 0 ? "No sessions yet" : "Last sessions", left, 43);
		float x = left + tw + 10;
		if (!list.isEmpty()) {
			x += Ui.text(g, list.size() + (list.size() == 1 ? " session" : " sessions"), x, 45, 1f, Ui.dim(), Ui.STRONG) + 10;
			float cw = Ui.width("Clear", Ui.STRONG, Ui.BODY);
			clearBox = new Ui.Rect(x - 3, 41, cw + 11 + Ui.width("C", Ui.STRONG, Ui.BODY), 14);
			Ui.actionLink(g, "Clear", x, 45.6f, Ui.BODY, clearBox.hit(mx, my));
			Ui.text(g, "C", x + cw + 5, 45.6f, Ui.BODY, Ui.dim(), Ui.STRONG);
		} else clearBox = null;
		Ui.textRight(g, "Kept on this computer only", right, 45.6f, Ui.BODY, Ui.dim(), Ui.STRONG);
		leave(g, hp);

		// The thread with one peak per session, oldest on the left.
		float base = 123, top = 60;
		long now = System.currentTimeMillis();
		long t0 = n == 0 ? now - 3600_000L : start(list.get(n - 1)) - 600_000L, span = Math.max(1, now - t0);
		long longest = 1;
		for (int i = 0; i < n; i++) longest = Math.max(longest, end(list.get(i)) - start(list.get(i)));
		float[] px = new float[n], py = new float[n];
		for (int i = 0; i < n; i++) {
			EchoSessions.Session e = list.get(i);
			px[i] = left + (right - left) * (float) ((start(e) + end(e)) / 2 - t0) / span;
			py[i] = base - (base - top) * (0.35f + 0.65f * (float) (end(e) - start(e)) / longest);
		}
		int steps = Math.round(right - left);
		float drawn = reveal(1, 60, 0, Fx.travel() ? 700 : 1); // the thread draws itself from the newest session back
		float edge = right - (right - left) * drawn;
		for (int s = 0; s <= steps; s++) {
			float sx = left + s, y = base;
			if (sx < edge) continue;
			for (int i = 0; i < n; i++) {
				float d = (sx - px[i]) / 9f;
				y = Math.min(y, base - (base - py[i]) * (float) Math.exp(-d * d));
			}
			Ui.rect(g, sx, y - 0.6f, 1, 2.2f, Ui.alpha(0x40, c.shadow()));
			Ui.rect(g, sx, y, 1, 1, Ui.solid(c.structure()));
		}
		for (int i = 0; i < n; i++) {
			if (px[i] < edge - 5) continue;
			Ui.timelineNode(g, px[i], py[i], i == focus);
		}
		Ui.diamond(g, right, base + 0.5f, 3, Ui.solid(c.structure()));
		Ui.textCenter(g, DAY.format(Instant.ofEpochMilli(t0)), left + 20, base + 9, 1f, Ui.dim(), Ui.STRONG);
		Ui.textRight(g, "Now", right, base + 9, 1f, Ui.dim(), Ui.STRONG);

		// The focused session.
		float fy = base + 27;
		float fp = enter(g, reveal(2, 240, 0, 260), 0, 6);
		prevBox = new Ui.Rect(left - 3, fy - 3, 16, 14);
		nextBox = new Ui.Rect(left + 16, fy - 3, 16, 14);
		Ui.text(g, "←", left, fy, 1f, focus < n - 1 ? prevBox.hit(mx, my) ? Ui.WHITE : Ui.link() : Ui.faint(), Ui.STRONG);
		Ui.text(g, "→", left + 19, fy, 1f, focus > 0 ? nextBox.hit(mx, my) ? Ui.WHITE : Ui.link() : Ui.faint(), Ui.STRONG);
		if (n == 0) Ui.text(g, "Sessions appear here after you leave a world or server.", left + 40, fy, 1f, Ui.WHITE, Ui.STRONG);
		else {
			EchoSessions.Session e = list.get(focus);
			float fx = left + 40;
			String d = duration(e), when = WHEN.format(Instant.ofEpochMilli(start(e)));
			float room = right - fx - Ui.width(d, Ui.STRONG) - Ui.width(when, Ui.STRONG) - 2 * Ui.PAD;
			fx += Ui.section(g, Ui.fitLabel(e.label(), Ui.TITLE, Ui.H2, room), fx, fy - 1) + Ui.PAD;
			fx += Ui.text(g, d, fx, fy, 1f, Ui.WHITE, Ui.STRONG) + Ui.PAD;
			Ui.text(g, when, fx, fy, 1f, Ui.dim(), Ui.STRONG);
		}
		Ui.hairline(g, left, fy + 15, right - left);
		leave(g, fp);

		// The list, two columns.
		float colW = (right - left - 20) / 2;
		for (int i = 0; i < Math.min(n, 8); i++) {
			EchoSessions.Session e = list.get(i);
			float cx = left + (i % 2) * (colW + 20), cy = fy + 27 + (i / 2) * 18;
			boolean on = i == focus;
			float lp = enter(g, reveal(i, 320, 45, 260), 10, 0);
			String d = duration(e), when = WHEN.format(Instant.ofEpochMilli(start(e)));
			float room = colW - Ui.width(d, Ui.STRONG) - Ui.width(when, Ui.STRONG) - Ui.GUTTER - Ui.PAD;
			String label = Ui.fitLabel(e.label(), Ui.STRONG, 1f, room);
			float labelWidth = Ui.text(g, label, cx, cy, 1f, on ? Ui.WHITE : Ui.dim(), Ui.STRONG);
			Ui.textRight(g, d, cx + colW, cy, 1f, on ? Ui.link() : Ui.WHITE, Ui.STRONG);
			Ui.textRight(g, when, cx + colW - Ui.width(d, Ui.STRONG) - 12, cy, 1f, Ui.dim(), Ui.STRONG);
			if (on) Ui.rect(g, cx, cy + 10.4f, labelWidth, 1, Ui.solid(c.structure()));
			leave(g, lp);
		}
		float by = fy + 27 + 4 * 18 + 6;
		backBox = Ui.backLink(g, left, by, mx, my);
	}

	@Override
	protected boolean key(int key, int mods) {
		int n = Math.min(SHOWN, NoctenState.echo().size());
		switch (key) {
			case 67 -> clear();
			case 90 -> { if (ctrl(mods)) undoToast(); else return false; }
			case 263 -> focus = Math.min(Math.max(0, n - 1), focus + 1);
			case 262 -> focus = Math.max(0, focus - 1);
			default -> { return false; }
		}
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		int n = Math.min(SHOWN, NoctenState.echo().size());
		if (clearBox != null && clearBox.hit(x, y)) { clear(); return true; }
		if (backBox != null && backBox.hit(x, y)) { onClose(); return true; }
		if (prevBox != null && prevBox.hit(x, y)) { focus = Math.min(Math.max(0, n - 1), focus + 1); return true; }
		if (nextBox != null && nextBox.hit(x, y)) { focus = Math.max(0, focus - 1); return true; }
		return false;
	}
}
