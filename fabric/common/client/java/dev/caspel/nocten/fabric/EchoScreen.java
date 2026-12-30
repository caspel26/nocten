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
 * Echo in the layout of ui/06-pulse.png: your recent play sessions on a thread, the
 * focused one described underneath, and the list below. Stored in config/nocten-echo.properties, never sent anywhere.
 * Left/Right move along the thread; C (or Clear) clears the history, with Undo.
 */
public final class EchoScreen extends Canvas {
	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH).withZone(ZoneId.systemDefault());
	private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.ENGLISH).withZone(ZoneId.systemDefault());
	private static final int SHOWN = 12;
	private int focus;
	private Ui.Rect clearBox, backBox;
	private final Ui.Rect[] rows = new Ui.Rect[SHOWN];
	private final float[] nodes = new float[SHOWN];

	public EchoScreen() { this(null); }

	public EchoScreen(Screen parent) { super("Nocten Echo", parent); }

	private static long start(EchoSessions.Session e) { return e.startedAt(); }
	private static final float AXIS = 79;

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
		Ui.panel(g, left - 14, 29, right - left + 28, 298);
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
		if (W > 470) Ui.textRight(g, "Kept on this computer only", right, 45.6f, Ui.BODY, Ui.dim(), Ui.STRONG);
		leave(g, hp);

		long now = System.currentTimeMillis();
		long age = n == 0 ? 0 : Math.max(0, now - start(list.get(n - 1)));
		long span = Math.max(3600_000L, age + age / 10);
		long from = now - span, longest = 1;
		float width = right - left;
		Ui.rect(g, left, AXIS - 0.25f, width, 0.5f, HudExtras.threadInk(Ui.link()));
		// Reserve a node diameter for near-simultaneous joins, keeping the newest at its true time.
		float step = Math.min(13, width / SHOWN);
		for (int i = 0; i < n; i++) {
			var e = list.get(i);
			longest = Math.max(longest, e.durationMs());
			float x0 = left + width * ((start(e) - from) / (float) span);
			nodes[i] = Math.clamp(x0, left + step * (n - i - 1), i == 0 ? right : nodes[i - 1] - step);
			Ui.timelineNode(g, nodes[i], AXIS, i == focus);
		}
		Ui.text(g, (span < 86400000L ? WHEN : DAY).format(Instant.ofEpochMilli(from)), left, 89, Ui.BODY, Ui.dim(), Ui.STRONG);
		Ui.textRight(g, "Now", right, 89, Ui.BODY, Ui.dim(), Ui.STRONG);
		if (n == 0) Ui.paragraph(g, "Sessions appear here after you leave a world or server.", left, 118, 1, width, 12, Ui.WHITE, Ui.STRONG);
		boolean wide = width >= 360;
		float bar = wide ? Math.min(86, width * 0.16f) : 0;
		float durationEnd = right - (wide ? bar + 12 : 0);
		float dateEnd = durationEnd - 72;
		for (int i = 0; i < n; i++) {
			var e = list.get(i);
			float cy = 115 + i * 16;
			boolean on = i == focus;
			rows[i] = new Ui.Rect(left - 5, cy - 8, width + 10, 16);
			if (on || rows[i].hit(mx, my)) Ui.glassShape(g, left - 5, cy - 7, width + 10, 14,
					Ui.alpha(on ? 44 : 22, c.structure()), 0);
			boolean local = "Singleplayer".equals(e.label());
			float nameEnd = dateEnd - (wide ? 137 : 73);
			Ui.text(g, Ui.fitLabel(local && wide ? "Local world" : e.label(), Ui.STRONG, Ui.BODY, nameEnd - left),
					left, cy - 4, Ui.BODY, on ? Ui.WHITE : Ui.dim(), Ui.STRONG);
			if (wide) {
				Ui.glassShape(g, nameEnd + 5, cy - 5.5f, 53, 11, Ui.alpha(140, c.deep()), 0);
				Ui.textCenter(g, local ? "Singleplayer" : "Server", nameEnd + 31.5f, cy - 3.3f, Ui.SMALL, Ui.link(), Ui.STRONG);
				Ui.rect(g, right - bar, cy - 1, bar, 2, Ui.alpha(42, c.structure()));
				Ui.rect(g, right - bar, cy - 1, Math.max(1, bar * e.durationMs() / longest), 2, on ? Ui.WHITE : Ui.link());
			}
			Ui.textRight(g, WHEN.format(Instant.ofEpochMilli(start(e))), dateEnd, cy - 4, Ui.BODY, Ui.dim(), Ui.STRONG);
			Ui.textRight(g, duration(e), durationEnd, cy - 4, Ui.BODY, on ? Ui.link() : Ui.WHITE, Ui.STRONG);
		}
		backBox = Ui.backLink(g, left, 308, mx, my);
	}

	@Override
	protected boolean key(int key, int mods) {
		int n = Math.min(SHOWN, NoctenState.echo().size());
		switch (key) {
			case 67 -> clear();
			case 90 -> { if (ctrl(mods)) undoToast(); else return false; }
			case 263, 264 -> focus = Math.min(Math.max(0, n - 1), focus + 1);
			case 262, 265 -> focus = Math.max(0, focus - 1);
			default -> { return false; }
		}
		return true;
	}

	@Override
	protected boolean click(double x, double y, int button) {
		int n = Math.min(SHOWN, NoctenState.echo().size());
		if (clearBox != null && clearBox.hit(x, y)) { clear(); return true; }
		if (backBox != null && backBox.hit(x, y)) { onClose(); return true; }
		for (int i = 0; i < n; i++) {
			if (rows[i] != null && (rows[i].hit(x, y) || Math.abs(y - AXIS) <= 7 && Math.abs(x - nodes[i]) <= 6)) {
				focus = i;
				return true;
			}
		}
		return false;
	}
}
